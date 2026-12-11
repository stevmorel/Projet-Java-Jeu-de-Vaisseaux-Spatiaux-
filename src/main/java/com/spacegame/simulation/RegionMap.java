package com.spacegame.simulation;

import com.spacegame.model.CreatureSpecies;
import com.spacegame.model.PointOfInterest;
import com.spacegame.model.Region;
import com.spacegame.model.ThreatClass;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Carte des régions du monde continu, générée de façon déterministe à partir de {@link GameConfig#WORLD_SEED}.
 * <p>
 * Le monde est découpé en secteurs carrés de {@link GameConfig#SECTOR_SIZE} pixels ; le secteur (0, 0) est
 * centré sur le point de départ (il couvre de −S/2 à +S/2 sur chaque axe). Plus on s'éloigne du point
 * de départ, plus la difficulté de base monte, avec des variations locales : on peut tomber sur une zone calme
 * au milieu d'une galaxie dangereuse, ou sur un territoire pirate près du départ. Tous les 4 secteurs environ,
 * on change de galaxie (nouveau décor, nouvelles espèces de créatures, difficulté de base plus élevée).
 * <p>
 * La carte fournit aussi les <b>cibles du jour</b> ({@link PointOfInterest}) : primes et reliques.
 * <p>
 * Thread-safe (caches concurrents) : utilisée par la simulation et par l'affichage.
 */
public final class RegionMap {

    private static final String[] GALAXIES = {
            "Voie Lactée", "Andromède", "Nébuleuse d'Orion", "Grand Nuage de Magellan",
            "Galaxie du Sombrero", "Galaxie du Triangle", "Centaurus A", "Galaxie du Tourbillon"
    };
    private static final float[] GALAXY_HUES = {0.62f, 0.78f, 0.95f, 0.47f, 0.08f, 0.30f, 0.55f, 0.86f};
    /** Faune de chaque galaxie : trois espèces, de plus en plus redoutables en s'éloignant. */
    private static final CreatureSpecies[][] GALAXY_SPECIES = {
            {CreatureSpecies.LUCIOLES, CreatureSpecies.RODEUR, CreatureSpecies.MEDUSE},
            {CreatureSpecies.MEDUSE, CreatureSpecies.SCARABEE, CreatureSpecies.WYRM},
            {CreatureSpecies.RODEUR, CreatureSpecies.WYRM, CreatureSpecies.KRAKEN},
            {CreatureSpecies.LUCIOLES, CreatureSpecies.SCARABEE, CreatureSpecies.KRAKEN},
            {CreatureSpecies.WYRM, CreatureSpecies.SCARABEE, CreatureSpecies.RODEUR},
            {CreatureSpecies.MEDUSE, CreatureSpecies.KRAKEN, CreatureSpecies.LUCIOLES},
            {CreatureSpecies.RODEUR, CreatureSpecies.KRAKEN, CreatureSpecies.WYRM},
            {CreatureSpecies.WYRM, CreatureSpecies.KRAKEN, CreatureSpecies.SCARABEE},
    };
    private static final String[] GREEK = {
            "Alpha", "Bêta", "Gamma", "Delta", "Epsilon", "Zêta", "Êta", "Thêta", "Iota", "Kappa", "Lambda", "Mu",
            "Nu", "Xi", "Omicron", "Pi", "Rhô", "Sigma", "Tau", "Upsilon", "Phi", "Chi", "Psi", "Oméga"
    };
    private static final String[] MONSTER_NAMES = {
            "Ignar", "Vorlath", "Skarnix", "Oumbra", "Khalzeth", "Nyxara", "Grolm", "Azhur", "Thessk", "Morvane",
            "Ulgrith", "Zephyx", "Karnoth", "Ishvel", "Draxis", "Vel'Shar", "Orkhan", "Sylith", "Brakk", "Xenthos"
    };
    private static final String[] RELIC_NAMES = {
            "Cristal stellaire", "Fragment d'étoile", "Balise ancienne", "Noyau de comète", "Artefact précurseur",
            "Capsule perdue", "Œuf cosmique", "Boîte noire"
    };
    /** Distance (en secteurs) entre deux galaxies. */
    private static final double GALAXY_SPAN = 4.0;

    private static final RegionMap INSTANCE = new RegionMap(GameConfig.WORLD_SEED);

    private final long seed;
    private final Map<Long, Region> cache = new ConcurrentHashMap<>();
    private final Map<String, List<PointOfInterest>> poiCache = new ConcurrentHashMap<>();

    public RegionMap(long seed) {
        this.seed = seed;
    }

    /** Carte partagée du jeu. */
    public static RegionMap shared() {
        return INSTANCE;
    }

    /** Jour courant (UTC) : les cibles de la carte changent chaque jour, à la même heure pour tous. */
    public static long currentDay() {
        return LocalDate.now(ZoneOffset.UTC).toEpochDay();
    }

    /** Région contenant le point (x, y) du monde. */
    public Region regionAt(double x, double y) {
        return sector(sectorIndex(x), sectorIndex(y));
    }

    /** Indice du secteur contenant la coordonnée (secteurs centrés sur l'origine). */
    public static int sectorIndex(double coordinate) {
        return (int) Math.floor(coordinate / GameConfig.SECTOR_SIZE + 0.5);
    }

    /** Coordonnée du bord gauche (ou haut) du secteur d'indice donné. */
    public static double sectorStart(int index) {
        return (index - 0.5) * GameConfig.SECTOR_SIZE;
    }

    /** Région du secteur (sx, sy). */
    public Region sector(int sx, int sy) {
        long key = ((long) sx << 32) ^ (sy & 0xFFFFFFFFL);
        return cache.computeIfAbsent(key, k -> generate(sx, sy));
    }

    /** Distance au point de départ, en secteurs (le centre du secteur 0,0 est l'origine). */
    private static double sectorDistance(int sx, int sy) {
        return Math.hypot(sx, sy);
    }

    private Region generate(int sx, int sy) {
        double dist = sectorDistance(sx, sy);
        int galaxy = (int) (dist / GALAXY_SPAN);
        String galaxyName = galaxy < GALAXIES.length ? GALAXIES[galaxy] : "Amas lointain n°" + (galaxy - GALAXIES.length + 1);
        float hue = galaxy < GALAXY_HUES.length ? GALAXY_HUES[galaxy] : (float) ((galaxy * 0.137) % 1.0);
        List<CreatureSpecies> fauna = List.of(GALAXY_SPECIES[galaxy % GALAXY_SPECIES.length]);

        if (sx == 0 && sy == 0) {
            return new Region(sx, sy, 0, galaxyName, "Station Origine", Region.Kind.ORIGIN, 1, hue,
                    0.55, 0.8, 0.9, 0.8, 0, 0, fauna);
        }

        long h = mix(seed ^ (sx * 0x9E3779B97F4A7C15L) ^ (sy * 0xC2B2AE3D27D4EB4FL));
        double noise = unit(h) * 3.0 - 1.4;                       // variation locale : -1,4 à +1,6
        double base = 1.0 + dist * 0.75 + galaxy * 0.5;           // monte avec la distance
        int difficulty = (int) Math.max(1, Math.min(10, Math.round(base + noise)));

        double roll = unit(mix(h + 1));
        Region.Kind kind;
        if (dist >= 2 && roll < 0.10) {
            double sub = unit(mix(h + 5));
            kind = sub < 0.34 ? Region.Kind.RAID_ARENA : sub < 0.67 ? Region.Kind.RAID_RUINS : Region.Kind.RAID_BELT;
        } else if (roll < 0.26 - Math.min(0.10, difficulty * 0.01)) {
            kind = Region.Kind.CALM;
            difficulty = Math.max(1, difficulty - 2);
        } else if (roll < 0.52) {
            kind = Region.Kind.FIELD;
        } else if (roll < 0.66) {
            kind = Region.Kind.DENSE;
        } else if (roll < 0.78) {
            kind = Region.Kind.STORM;
        } else if (roll < 0.89) {
            kind = Region.Kind.PIRATE;
        } else {
            kind = Region.Kind.NEST;
        }

        double d = difficulty - 1;
        double density;
        double speed;
        double size;
        int pirates;
        int creatures;
        switch (kind) {
            case CALM -> { density = 0.45; speed = 0.8; size = 0.9; pirates = 0; creatures = difficulty >= 3 ? 1 : 0; }
            case DENSE -> { density = 1.6; speed = 0.95; size = 1.1; pirates = difficulty >= 6 ? 1 : 0; creatures = 1; }
            case STORM -> { density = 1.1; speed = 1.6; size = 0.8; pirates = difficulty >= 7 ? 1 : 0; creatures = 0; }
            case PIRATE -> { density = 0.8; speed = 1.0; size = 1.0; pirates = 1 + difficulty / 3; creatures = 0; }
            case NEST -> { density = 0.6; speed = 0.9; size = 1.0; pirates = 0; creatures = 3 + difficulty / 3; }
            // Zones de raid : météorites très limitées, et différentes selon la zone ; des escouades pirates
            case RAID_ARENA -> { density = 0.0; speed = 1.0; size = 1.0; pirates = 2 + difficulty / 4; creatures = 0; }
            case RAID_RUINS -> { density = 0.25; speed = 0.25; size = 1.9; pirates = 2 + difficulty / 4; creatures = 0; }
            case RAID_BELT -> { density = 0.4; speed = 0.8; size = 0.55; pirates = 2 + difficulty / 4; creatures = 0; }
            default -> { density = 1.0; speed = 1.0; size = 1.0; pirates = difficulty >= 6 ? 1 : 0; creatures = 1 + difficulty / 5; }
        }
        if (!kind.isRaid()) {
            density *= 1.0 + 0.05 * d;
            size *= 1.0 + 0.03 * d;
        }
        speed *= 1.0 + 0.06 * d;
        double damage = 1.0 + 0.10 * d;

        String name = kind.label + " " + GREEK[(int) Math.floorMod(h >>> 7, (long) GREEK.length)] + "-"
                + (Math.abs(sx) + Math.abs(sy));
        return new Region(sx, sy, galaxy, galaxyName, name, kind, difficulty, hue,
                density, speed, size, damage, pirates, creatures, fauna);
    }

    // ------------------------------------------------------------------------------------------
    // Cibles du jour : primes et reliques
    // ------------------------------------------------------------------------------------------

    /** Cibles du secteur (sx, sy) pour le jour donné (0, 1 ou 2 cibles ; une région sur sept environ a une prime). */
    public List<PointOfInterest> pointsOfInterest(int sx, int sy, long day) {
        String key = sx + ":" + sy + ":" + day;
        return poiCache.computeIfAbsent(key, k -> generatePois(sx, sy, day));
    }

    /** Cibles des secteurs situés à {@code range} secteurs ou moins autour de (x, y). */
    public List<PointOfInterest> pointsOfInterestAround(double x, double y, int range, long day) {
        List<PointOfInterest> list = new ArrayList<>();
        int cx = sectorIndex(x);
        int cy = sectorIndex(y);
        for (int sx = cx - range; sx <= cx + range; sx++) {
            for (int sy = cy - range; sy <= cy + range; sy++) {
                list.addAll(pointsOfInterest(sx, sy, day));
            }
        }
        return list;
    }

    /** Retrouve une cible par son identifiant, à partir d'une position proche (événements réseau). */
    public PointOfInterest findPoi(int id, double x, double y, long day) {
        for (PointOfInterest p : pointsOfInterestAround(x, y, 1, day)) {
            if (p.id() == id) {
                return p;
            }
        }
        return null;
    }

    private List<PointOfInterest> generatePois(int sx, int sy, long day) {
        List<PointOfInterest> list = new ArrayList<>(2);
        Region r = sector(sx, sy);
        if (r.kind() == Region.Kind.ORIGIN || r.isRaid()) {
            return list;
        }
        long h = mix(seed ^ (sx * 0x632BE59BD9B4E019L) ^ (sy * 0x85157AF5L) ^ (day * 0x2545F4914F6CDD1DL));
        double s = GameConfig.SECTOR_SIZE;
        if (unit(h) < 0.14) {
            List<CreatureSpecies> fauna = r.species();
            CreatureSpecies species = fauna.get((int) Math.floorMod(h >>> 13, (long) fauna.size()));
            if (species == CreatureSpecies.LUCIOLES) {
                species = fauna.get(fauna.size() - 1); // une prime vise un monstre isolé, pas un essaim
            }
            int cls = ThreatClass.forDifficulty(r.difficulty(), 0).ordinal() + 2;
            if (r.difficulty() >= 9 && unit(mix(h + 9)) < 0.35) {
                cls++;
            }
            ThreatClass threat = ThreatClass.of(Math.max(ThreatClass.C.ordinal(), cls));
            int reward = switch (threat) {
                case C -> 120;
                case B -> 200;
                case A -> 350;
                case S -> 700;
                case CATACLYSM -> 1500;
                default -> 100;
            };
            String nick = MONSTER_NAMES[(int) Math.floorMod(h >>> 21, (long) MONSTER_NAMES.length)];
            double px = sectorStart(sx) + s * (0.2 + 0.6 * unit(mix(h + 2)));
            double py = sectorStart(sy) + s * (0.2 + 0.6 * unit(mix(h + 3)));
            list.add(new PointOfInterest(poiId(h, 1), PointOfInterest.Type.BOUNTY, px, py,
                    species.label + " « " + nick + " »", species, threat, reward));
        }
        long h2 = mix(h + 77);
        if (unit(h2) < 0.16) {
            double px = sectorStart(sx) + s * (0.15 + 0.7 * unit(mix(h2 + 2)));
            double py = sectorStart(sy) + s * (0.15 + 0.7 * unit(mix(h2 + 3)));
            String name = RELIC_NAMES[(int) Math.floorMod(h2 >>> 17, (long) RELIC_NAMES.length)];
            list.add(new PointOfInterest(poiId(h2, 2), PointOfInterest.Type.RELIC, px, py, name, null, null,
                    40 + 15 * r.difficulty()));
        }
        return list;
    }

    private static int poiId(long h, int salt) {
        int id = (int) (mix(h ^ salt) >>> 33);
        return id == 0 ? 1 : id;
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 33)) * 0xFF51AFD7ED558CCDL;
        z = (z ^ (z >>> 33)) * 0xC4CEB9FE1A85EC53L;
        return z ^ (z >>> 33);
    }

    private static double unit(long h) {
        return (h >>> 11) * 0x1.0p-53;
    }
}
