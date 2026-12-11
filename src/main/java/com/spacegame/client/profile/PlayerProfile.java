package com.spacegame.client.profile;

import com.spacegame.model.ItemType;
import com.spacegame.model.ShipCatalog;
import com.spacegame.model.ShipModel;
import com.spacegame.model.TerritoryState;
import com.spacegame.simulation.RegionMap;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

/**
 * Profil local du joueur, sauvegardé dans {@code ~/.spacegame/profil.properties} : pseudo, jetons, vaisseaux
 * achetés, vaisseau équipé, touches, réglages d'affichage, statistiques et missions récupérées.
 * <p>
 * Les statistiques sont comptées trois fois : depuis toujours (page Profil), pour la journée en cours
 * (missions quotidiennes et en ligne) et pour la semaine en cours (missions hebdomadaires). Les compteurs
 * du jour et de la semaine repartent à zéro automatiquement au changement de période.
 * <p>
 * Toutes les méthodes sont synchronisées : le profil peut être lu par l'interface et mis à jour par le jeu.
 */
public final class PlayerProfile {

    /** Jetons offerts à la création du profil (de quoi acheter le premier vaisseau après une ou deux missions). */
    public static final int WELCOME_TOKENS = 300;

    private final Path file;
    private String name = "Pilote";
    private int tokens = WELCOME_TOKENS;
    private final Set<Integer> owned = new TreeSet<>();
    private int selectedShip = ShipCatalog.FAUCON;
    private final KeyBindings bindings = new KeyBindings();
    private boolean fullscreen;
    private boolean showMinimap = true;
    private boolean render3d = true;
    private ControlMode controlMode = ControlMode.KEYBOARD;
    private int masterVolume = 80;
    private int musicVolume = 60;
    private int sfxVolume = 80;
    private boolean showFps;
    private String lastHost = "localhost";
    private int lastPort = 5000;

    private final Map<Stat, Long> lifetime = new EnumMap<>(Stat.class);
    private String dayKey = "";
    private final Map<Stat, Long> daily = new EnumMap<>(Stat.class);
    private String weekKey = "";
    private final Map<Stat, Long> weekly = new EnumMap<>(Stat.class);
    private final Set<String> claimed = new HashSet<>();
    private int bestScore;
    /** Cibles de la carte déjà obtenues (« jourUTC:identifiant »), uniquement pour le jour en cours. */
    private final Set<String> targetsDone = new HashSet<>();
    /** Inventaire : nombre de boosts, 1 pour une compétence achetée. */
    private final Map<ItemType, Integer> inventory = new EnumMap<>(ItemType.class);
    /** Territoire : secteurs possédés (clé « sx:sy ») et leur niveau. */
    private final Map<String, Integer> territory = new LinkedHashMap<>();
    /** Dernière récolte des revenus du territoire (millisecondes epoch). */
    private long lastHarvest;

    private PlayerProfile(Path file) {
        this.file = file;
        owned.add(ShipCatalog.FAUCON);
    }

    /**
     * Charge le profil (ou en crée un nouveau). La propriété système {@code spacegame.profile} permet de choisir
     * un autre fichier ; la valeur {@code none} donne un profil en mémoire seulement (démo multi-fenêtres).
     */
    public static PlayerProfile load() {
        String custom = System.getProperty("spacegame.profile");
        if ("none".equalsIgnoreCase(custom)) {
            return new PlayerProfile(null);
        }
        Path path = custom != null && !custom.isBlank()
                ? Paths.get(custom)
                : Paths.get(System.getProperty("user.home"), ".spacegame", "profil.properties");
        PlayerProfile profile = new PlayerProfile(path);
        if (Files.isRegularFile(path)) {
            Properties p = new Properties();
            try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                p.load(r);
                profile.read(p);
            } catch (IOException | RuntimeException e) {
                System.err.println("Profil illisible, un nouveau profil est créé : " + e.getMessage());
            }
        }
        profile.rollPeriods();
        return profile;
    }

    /** Écrit le profil sur le disque (sans effet pour un profil en mémoire). */
    public synchronized void save() {
        if (file == null) {
            return;
        }
        Properties p = new Properties();
        p.setProperty("name", name);
        p.setProperty("tokens", Integer.toString(tokens));
        p.setProperty("owned", joinInts(owned));
        p.setProperty("selected", Integer.toString(selectedShip));
        for (Action a : Action.values()) {
            p.setProperty("keys." + a.name(), bindings.encode(a));
            p.setProperty("pad." + a.name(), bindings.encodePad(a));
        }
        p.setProperty("fullscreen", Boolean.toString(fullscreen));
        p.setProperty("minimap", Boolean.toString(showMinimap));
        p.setProperty("render3d", Boolean.toString(render3d));
        p.setProperty("controls", controlMode.name());
        p.setProperty("volumeMaster", Integer.toString(masterVolume));
        p.setProperty("volumeMusic", Integer.toString(musicVolume));
        p.setProperty("volumeSfx", Integer.toString(sfxVolume));
        p.setProperty("fps", Boolean.toString(showFps));
        p.setProperty("lastHost", lastHost);
        p.setProperty("lastPort", Integer.toString(lastPort));
        p.setProperty("bestScore", Integer.toString(bestScore));
        p.setProperty("day", dayKey);
        p.setProperty("week", weekKey);
        writeStats(p, "life.", lifetime);
        writeStats(p, "daily.", daily);
        writeStats(p, "weekly.", weekly);
        p.setProperty("claimed", String.join(";", claimed));
        p.setProperty("targets", String.join(";", targetsDone));
        StringBuilder inv = new StringBuilder();
        for (Map.Entry<ItemType, Integer> e : inventory.entrySet()) {
            inv.append(inv.length() > 0 ? ";" : "").append(e.getKey().name()).append(':').append(e.getValue());
        }
        p.setProperty("inventory", inv.toString());
        p.setProperty("territory", territoryList());
        p.setProperty("lastHarvest", Long.toString(lastHarvest));
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                p.store(w, "Profil du jeu de vaisseaux spatiaux");
            }
        } catch (IOException e) {
            System.err.println("Impossible d'enregistrer le profil : " + e.getMessage());
        }
    }

    private void read(Properties p) {
        name = sanitizeName(p.getProperty("name", name));
        tokens = Math.max(0, parseInt(p.getProperty("tokens"), tokens));
        for (String s : p.getProperty("owned", "0").split(",")) {
            int id = parseInt(s.trim(), -1);
            if (ShipCatalog.isPlayable(id)) {
                owned.add(id);
            }
        }
        int sel = parseInt(p.getProperty("selected"), ShipCatalog.FAUCON);
        selectedShip = owned.contains(sel) ? sel : ShipCatalog.FAUCON;
        for (Action a : Action.values()) {
            bindings.decode(a, p.getProperty("keys." + a.name()));
            bindings.decodePad(a, p.getProperty("pad." + a.name()));
        }
        fullscreen = Boolean.parseBoolean(p.getProperty("fullscreen", "false"));
        showMinimap = Boolean.parseBoolean(p.getProperty("minimap", "true"));
        render3d = Boolean.parseBoolean(p.getProperty("render3d", "true"));
        controlMode = ControlMode.parse(p.getProperty("controls", "KEYBOARD"));
        masterVolume = Math.max(0, Math.min(100, parseInt(p.getProperty("volumeMaster"), 80)));
        musicVolume = Math.max(0, Math.min(100, parseInt(p.getProperty("volumeMusic"), 60)));
        sfxVolume = Math.max(0, Math.min(100, parseInt(p.getProperty("volumeSfx"), 80)));
        showFps = Boolean.parseBoolean(p.getProperty("fps", "false"));
        lastHost = p.getProperty("lastHost", lastHost);
        lastPort = parseInt(p.getProperty("lastPort"), lastPort);
        bestScore = parseInt(p.getProperty("bestScore"), 0);
        dayKey = p.getProperty("day", "");
        weekKey = p.getProperty("week", "");
        readStats(p, "life.", lifetime);
        readStats(p, "daily.", daily);
        readStats(p, "weekly.", weekly);
        String c = p.getProperty("claimed", "");
        if (!c.isBlank()) {
            for (String s : c.split(";")) {
                claimed.add(s);
            }
        }
        for (String entry : p.getProperty("inventory", "").split(";")) {
            String[] f = entry.split(":");
            if (f.length == 2) {
                try {
                    ItemType item = ItemType.valueOf(f[0]);
                    int n = Math.max(0, parseInt(f[1], 0));
                    if (n > 0) {
                        inventory.put(item, item.skill ? 1 : n);
                    }
                } catch (IllegalArgumentException e) {
                    // objet inconnu (ancienne version) : ignoré
                }
            }
        }
        for (String entry : p.getProperty("territory", "").split(";")) {
            String[] f = entry.split(":");
            if (f.length == 3) {
                int sx = parseInt(f[0], Integer.MIN_VALUE);
                int sy = parseInt(f[1], Integer.MIN_VALUE);
                int lvl = parseInt(f[2], 1);
                if (sx != Integer.MIN_VALUE && sy != Integer.MIN_VALUE) {
                    territory.put(sx + ":" + sy, Math.max(1, Math.min(TerritoryState.MAX_LEVEL, lvl)));
                }
            }
        }
        lastHarvest = parseLong(p.getProperty("lastHarvest"), 0);
        String t = p.getProperty("targets", "");
        if (!t.isBlank()) {
            for (String s : t.split(";")) {
                targetsDone.add(s);
            }
        }
    }

    /** Remet à zéro les compteurs du jour / de la semaine si la période a changé. */
    private void rollPeriods() {
        LocalDate today = LocalDate.now();
        String d = MissionBoard.dayKey(today);
        String w = MissionBoard.weekKey(today);
        if (!d.equals(dayKey)) {
            dayKey = d;
            daily.clear();
        }
        if (!w.equals(weekKey)) {
            weekKey = w;
            weekly.clear();
        }
        claimed.removeIf(k -> !k.startsWith(dayKey + ":") && !k.startsWith(weekKey + ":"));
        String currentTargetDay = RegionMap.currentDay() + ":";
        targetsDone.removeIf(k -> !k.startsWith(currentTargetDay));
    }

    // ------------------------------------------------------------------------------------------
    // Inventaire (boutique)
    // ------------------------------------------------------------------------------------------

    /** Nombre d'exemplaires d'un boost, ou 1 / 0 pour une compétence. */
    public synchronized int itemCount(ItemType item) {
        return inventory.getOrDefault(item, 0);
    }

    /** Vrai si l'objet peut être activé (boost en stock ou compétence achetée). */
    public synchronized boolean canUse(ItemType item) {
        return itemCount(item) > 0;
    }

    /** Achète un exemplaire (une seule fois pour une compétence). @return vrai si l'achat a eu lieu */
    public synchronized boolean buyItem(ItemType item) {
        if (tokens < item.price || (item.skill && itemCount(item) > 0)) {
            return false;
        }
        tokens -= item.price;
        inventory.merge(item, 1, Integer::sum);
        save();
        return true;
    }

    /** Le serveur a confirmé l'activation : un boost est consommé (une compétence reste). */
    public synchronized void consumeItem(ItemType item) {
        if (!item.skill) {
            int n = itemCount(item) - 1;
            if (n > 0) {
                inventory.put(item, n);
            } else {
                inventory.remove(item);
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Territoire
    // ------------------------------------------------------------------------------------------

    /** Secteur possédé : coordonnées et niveau. */
    public record Sector(int sx, int sy, int level) {
    }

    public synchronized List<Sector> territory() {
        List<Sector> list = new ArrayList<>();
        for (Map.Entry<String, Integer> e : territory.entrySet()) {
            String[] f = e.getKey().split(":");
            list.add(new Sector(Integer.parseInt(f[0]), Integer.parseInt(f[1]), e.getValue()));
        }
        return list;
    }

    /** Territoire au format du protocole : {@code sx:sy:niveau;...}. */
    public synchronized String territoryList() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : territory.entrySet()) {
            sb.append(sb.length() > 0 ? ";" : "").append(e.getKey()).append(':').append(e.getValue());
        }
        return sb.toString();
    }

    public synchronized boolean ownsSector(int sx, int sy) {
        return territory.containsKey(sx + ":" + sy);
    }

    public synchronized int sectorLevel(int sx, int sy) {
        return territory.getOrDefault(sx + ":" + sy, 0);
    }

    public synchronized boolean hasTerritory() {
        return !territory.isEmpty();
    }

    /**
     * Ajoute un secteur conquis et paie la conquête (la première base est offerte). Les revenus en attente des
     * autres secteurs sont conservés.
     *
     * @return les jetons payés
     */
    public synchronized int addConqueredSector(int sx, int sy, int level) {
        if (ownsSector(sx, sy)) {
            return 0;
        }
        int cost = territory.isEmpty() ? 0 : Math.min(tokens, TerritoryRules.claimCost(sx, sy));
        if (territory.isEmpty()) {
            lastHarvest = System.currentTimeMillis();
        }
        tokens -= cost;
        territory.put(sx + ":" + sy, Math.max(1, level));
        save();
        return cost;
    }

    /** Un autre joueur a pris ce secteur. */
    public synchronized void loseSector(int sx, int sy) {
        if (territory.remove(sx + ":" + sy) != null) {
            save();
        }
    }

    /** Améliore un secteur d'un niveau. @return vrai si l'amélioration a eu lieu */
    public synchronized boolean upgradeSector(int sx, int sy) {
        int level = sectorLevel(sx, sy);
        int cost = TerritoryRules.upgradeCost(sx, sy, level);
        if (level <= 0 || cost <= 0 || tokens < cost) {
            return false;
        }
        collectIncome(); // les revenus déjà produits sont versés à l'ancien taux
        tokens -= cost;
        territory.put(sx + ":" + sy, level + 1);
        save();
        return true;
    }

    /** Revenus produits depuis la dernière récolte (au plus 24 h). */
    public synchronized int pendingIncome() {
        if (territory.isEmpty() || lastHarvest <= 0) {
            return 0;
        }
        double hours = Math.min(TerritoryRules.MAX_STORAGE_HOURS,
                Math.max(0, System.currentTimeMillis() - lastHarvest) / 3_600_000.0);
        double perHour = 0;
        for (Sector s : territory()) {
            perHour += TerritoryRules.hourlyIncome(s.sx(), s.sy(), s.level());
        }
        return (int) Math.floor(perHour * hours);
    }

    /** Verse les revenus du territoire. @return les jetons récoltés */
    public synchronized int collectIncome() {
        int income = pendingIncome();
        if (income > 0 || lastHarvest <= 0) {
            lastHarvest = System.currentTimeMillis();
        }
        tokens += income;
        save();
        return income;
    }

    // ------------------------------------------------------------------------------------------
    // Cibles de la carte (primes et reliques du jour)
    // ------------------------------------------------------------------------------------------

    /** Vrai si la cible a déjà été obtenue ce jour-là (sa récompense est déjà versée). */
    public synchronized boolean isTargetDone(long day, int targetId) {
        return targetsDone.contains(day + ":" + targetId);
    }

    /**
     * Marque une cible comme obtenue et verse sa récompense.
     *
     * @return vrai si c'est la première fois aujourd'hui (jetons versés), faux si elle l'était déjà
     */
    public synchronized boolean completeTarget(long day, int targetId, int reward) {
        if (!targetsDone.add(day + ":" + targetId)) {
            return false;
        }
        tokens += Math.max(0, reward);
        save();
        return true;
    }

    // ------------------------------------------------------------------------------------------
    // Statistiques et missions
    // ------------------------------------------------------------------------------------------

    /** Ajoute {@code amount} à une statistique (ou retient le maximum pour une statistique « record »). */
    public synchronized void record(Stat stat, long amount) {
        rollPeriods();
        for (Map<Stat, Long> m : java.util.List.of(lifetime, daily, weekly)) {
            long old = m.getOrDefault(stat, 0L);
            m.put(stat, stat.isMaximum() ? Math.max(old, amount) : old + amount);
        }
    }

    public synchronized long lifetime(Stat stat) {
        return lifetime.getOrDefault(stat, 0L);
    }

    /** Avancement d'une mission sur sa période. */
    public synchronized long progress(Mission m) {
        rollPeriods();
        Map<Stat, Long> bucket = m.category() == Mission.Category.WEEKLY ? weekly : daily;
        return Math.min(m.target(), bucket.getOrDefault(m.stat(), 0L));
    }

    public synchronized boolean isComplete(Mission m) {
        return progress(m) >= m.target();
    }

    public synchronized boolean isClaimed(Mission m) {
        return claimed.contains(claimKey(m));
    }

    /** Récupère la récompense d'une mission accomplie. @return les jetons gagnés (0 si impossible) */
    public synchronized int claim(Mission m) {
        if (!isComplete(m) || isClaimed(m)) {
            return 0;
        }
        claimed.add(claimKey(m));
        tokens += m.reward();
        save();
        return m.reward();
    }

    /** Nombre de missions accomplies dont la récompense attend d'être récupérée (pastille du menu). */
    public synchronized int claimableCount() {
        int n = 0;
        for (Mission m : MissionBoard.all(LocalDate.now())) {
            if (isComplete(m) && !isClaimed(m)) {
                n++;
            }
        }
        return n;
    }

    private String claimKey(Mission m) {
        return (m.category() == Mission.Category.WEEKLY ? weekKey : dayKey) + ":" + m.id();
    }

    public synchronized void submitScore(int score) {
        bestScore = Math.max(bestScore, score);
    }

    public synchronized int bestScore() {
        return bestScore;
    }

    // ------------------------------------------------------------------------------------------
    // Garage
    // ------------------------------------------------------------------------------------------

    public synchronized boolean owns(int modelId) {
        return owned.contains(modelId);
    }

    /** Achète un vaisseau. @return faux si déjà possédé, non achetable ou jetons insuffisants */
    public synchronized boolean buy(int modelId) {
        ShipModel m = ShipCatalog.get(modelId);
        if (!ShipCatalog.isPlayable(modelId) || owned.contains(modelId) || tokens < m.price()) {
            return false;
        }
        tokens -= m.price();
        owned.add(modelId);
        selectedShip = modelId;
        save();
        return true;
    }

    public synchronized void select(int modelId) {
        if (owned.contains(modelId)) {
            selectedShip = modelId;
        }
    }

    public synchronized int selectedShip() {
        return selectedShip;
    }

    public synchronized int tokens() {
        return tokens;
    }

    public synchronized int ownedCount() {
        return owned.size();
    }

    // ------------------------------------------------------------------------------------------
    // Réglages
    // ------------------------------------------------------------------------------------------

    public synchronized String name() {
        return name;
    }

    public synchronized void setName(String newName) {
        name = sanitizeName(newName);
    }

    public KeyBindings bindings() {
        return bindings;
    }

    public synchronized boolean fullscreen() {
        return fullscreen;
    }

    public synchronized void setFullscreen(boolean value) {
        fullscreen = value;
    }

    public synchronized boolean showMinimap() {
        return showMinimap;
    }

    public synchronized void setShowMinimap(boolean value) {
        showMinimap = value;
    }

    /** Rendu 3D du monde (sinon vue de dessus 2D). */
    public synchronized boolean render3d() {
        return render3d;
    }

    public synchronized void setRender3d(boolean value) {
        render3d = value;
    }

    public synchronized ControlMode controlMode() {
        return controlMode;
    }

    public synchronized void setControlMode(ControlMode mode) {
        controlMode = mode == null ? ControlMode.KEYBOARD : mode;
    }

    /** Volumes de 0 à 100 : {général, musique, effets}. */
    public synchronized int[] volumes() {
        return new int[]{masterVolume, musicVolume, sfxVolume};
    }

    public synchronized void setVolumes(int master, int music, int sfx) {
        masterVolume = Math.max(0, Math.min(100, master));
        musicVolume = Math.max(0, Math.min(100, music));
        sfxVolume = Math.max(0, Math.min(100, sfx));
    }

    public synchronized boolean showFps() {
        return showFps;
    }

    public synchronized void setShowFps(boolean value) {
        showFps = value;
    }

    public synchronized String lastHost() {
        return lastHost;
    }

    public synchronized int lastPort() {
        return lastPort;
    }

    public synchronized void setLastServer(String host, int port) {
        lastHost = host;
        lastPort = port;
    }

    /** Pseudo valide pour le serveur : lettres, chiffres, « _ » et « - », 16 caractères maximum. */
    public static String sanitizeName(String raw) {
        String clean = raw == null ? "" : raw.trim().replaceAll("[^A-Za-z0-9_\\-]", "_");
        if (clean.length() > 16) {
            clean = clean.substring(0, 16);
        }
        return clean.isEmpty() ? "Pilote" : clean;
    }

    // ------------------------------------------------------------------------------------------

    private static void writeStats(Properties p, String prefix, Map<Stat, Long> stats) {
        for (Map.Entry<Stat, Long> e : stats.entrySet()) {
            p.setProperty(prefix + e.getKey().name(), Long.toString(e.getValue()));
        }
    }

    private static void readStats(Properties p, String prefix, Map<Stat, Long> stats) {
        for (Stat s : Stat.values()) {
            String v = p.getProperty(prefix + s.name());
            if (v != null) {
                try {
                    stats.put(s, Long.parseLong(v.trim()));
                } catch (NumberFormatException ignored) {
                    // valeur corrompue ignorée
                }
            }
        }
    }

    private static int parseInt(String s, int fallback) {
        if (s == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static long parseLong(String s, long fallback) {
        if (s == null) {
            return fallback;
        }
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String joinInts(Set<Integer> values) {
        StringBuilder sb = new StringBuilder();
        for (int v : values) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(v);
        }
        return sb.toString();
    }
}
