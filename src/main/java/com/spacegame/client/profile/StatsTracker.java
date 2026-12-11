package com.spacegame.client.profile;

import com.spacegame.model.GameEvent;
import com.spacegame.model.GameSnapshot;
import com.spacegame.model.ItemType;
import com.spacegame.model.PointOfInterest;
import com.spacegame.model.Region;
import com.spacegame.model.ShipState;
import com.spacegame.model.TerritoryState;
import com.spacegame.model.ThreatClass;
import com.spacegame.simulation.RegionMap;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Observe les snapshots affichés et met à jour les statistiques du profil (et donc les missions) :
 * rochers, pirates, joueurs abattus, créatures, primes et reliques, combats en zone de raid, distance, régions
 * explorées, téléportations, score… Verse aussi les jetons des primes et reliques obtenues par le joueur.
 * <p>
 * Fonctionne de la même façon en solo et en ligne, puisqu'il ne lit que l'état de son propre vaisseau.
 * Appelé sur le thread de l'interface (EDT), une fois par image.
 */
public final class StatsTracker {

    private final PlayerProfile profile;
    private final int playerId;
    private final boolean online;
    private final Consumer<String> notifier;

    private ShipState previous;
    private final Set<Long> visitedRegions = new HashSet<>();
    private final Set<String> alreadyComplete = new HashSet<>();
    private boolean gameCounted;
    private double pendingDistance;
    private int sessionBestScore;
    private long lastSave = System.nanoTime();
    private long lastEventId;
    /** Secteurs vus comme nous appartenant dans cette partie (pour détecter une perte). */
    private final Set<Long> confirmedMine = new HashSet<>();

    /**
     * @param notifier reçoit un message à afficher quand une mission vient d'être accomplie (peut être {@code null})
     */
    public StatsTracker(PlayerProfile profile, int playerId, boolean online, Consumer<String> notifier) {
        this.profile = profile;
        this.playerId = playerId;
        this.online = online;
        this.notifier = notifier;
        for (Mission m : MissionBoard.all(LocalDate.now())) {
            if (profile.isComplete(m)) {
                alreadyComplete.add(m.id());
            }
        }
    }

    /** Analyse un snapshot ({@code null} = pas de partie en cours). */
    public void observe(GameSnapshot snap) {
        ShipState me = snap == null ? null : snap.findShip(playerId);
        if (me == null) {
            previous = null; // nouvelle partie : les compteurs du serveur repartiront de zéro
            lastEventId = 0;
            return;
        }
        observeEvents(snap);
        syncTerritory(snap);
        if (!gameCounted) {
            gameCounted = true;
            profile.record(Stat.GAMES, 1);
            if (online) {
                profile.record(Stat.ONLINE_GAMES, 1);
            }
        }
        ShipState prev = previous;
        previous = me;
        sessionBestScore = Math.max(sessionBestScore, me.score);
        if (prev == null) {
            enterRegion(me);
            checkMissions();
            return;
        }

        add(Stat.ROCKS, me.rocks - prev.rocks, Stat.ONLINE_ROCKS);
        add(Stat.PIRATES, me.pirates - prev.pirates, null);
        add(null, me.kills - prev.kills, Stat.ONLINE_KILLS);
        add(Stat.SCORE, me.score - prev.score, Stat.ONLINE_SCORE);
        add(Stat.DEATHS, me.deaths - prev.deaths, null);
        int victories = Math.max(0, me.kills - prev.kills) + Math.max(0, me.pirates - prev.pirates);
        if (victories > 0 && RegionMap.shared().regionAt(me.x, me.y).isRaid()) {
            add(Stat.RAID_KILLS, victories, Stat.ONLINE_RAID_KILLS);
        }

        if (me.teleportCooldown > prev.teleportCooldown + 0.5) {
            profile.record(Stat.TELEPORTS, 1);
        }
        if (me.alive && prev.alive) {
            double step = Math.hypot(me.x - prev.x, me.y - prev.y);
            if (step < 150) { // un saut plus grand = téléportation ou réapparition, pas un déplacement
                pendingDistance += step;
                if (pendingDistance >= 100) {
                    profile.record(Stat.DISTANCE, (long) pendingDistance);
                    pendingDistance -= (long) pendingDistance;
                }
            }
        }
        enterRegion(me);
        checkMissions();

        if (System.nanoTime() - lastSave > 20_000_000_000L) {
            lastSave = System.nanoTime();
            profile.save();
        }
    }

    /** Événements dont ce joueur est l'auteur : créatures abattues, primes, reliques. */
    private void observeEvents(GameSnapshot snap) {
        long maxId = lastEventId;
        for (GameEvent e : snap.events()) {
            if (e.id() <= lastEventId) {
                continue;
            }
            maxId = Math.max(maxId, e.id());
            if (e.actor() != playerId) {
                continue;
            }
            switch (e.type()) {
                case CREATURE_KILLED -> {
                    profile.record(Stat.CREATURES, 1);
                    if (e.tag() >= ThreatClass.B.ordinal()) {
                        profile.record(Stat.ELITE_CREATURES, 1);
                    }
                }
                case BOUNTY_KILLED -> reward(e, "Prime remportée", Stat.BOUNTIES);
                case RELIC_COLLECTED -> reward(e, "Relique récupérée", Stat.RELICS);
                case ITEM_USED -> {
                    ItemType item = ItemType.of(e.tag());
                    if (item != null) {
                        profile.consumeItem(item);
                        profile.record(Stat.ITEMS_USED, 1);
                    }
                }
                case HEAL_PICKED -> profile.record(Stat.HEALS, 1);
                default -> {
                }
            }
        }
        lastEventId = maxId;
    }

    /**
     * Le territoire du profil suit celui du serveur : un secteur que le serveur nous attribue (conquête) est
     * ajouté et payé ; un secteur qui était à nous dans cette partie et qu'un autre joueur possède désormais
     * est retiré.
     */
    private void syncTerritory(GameSnapshot snap) {
        for (TerritoryState t : snap.territories()) {
            if (t.ownerId == playerId) {
                confirmedMine.add(t.key());
                if (!profile.ownsSector(t.sectorX, t.sectorY)) {
                    int paid = profile.addConqueredSector(t.sectorX, t.sectorY, t.level);
                    profile.record(Stat.CAPTURES, 1);
                    if (notifier != null) {
                        notifier.accept("Secteur conquis : " + RegionMap.shared().sector(t.sectorX, t.sectorY).name()
                                + (paid > 0 ? "  (−" + paid + " jetons)" : "  (ta base, offerte)"));
                    }
                }
            } else if (t.ownerId != 0 && confirmedMine.remove(t.key())
                    && profile.ownsSector(t.sectorX, t.sectorY)) {
                profile.loseSector(t.sectorX, t.sectorY);
                if (notifier != null) {
                    notifier.accept("Tu as perdu le secteur " + RegionMap.shared().sector(t.sectorX, t.sectorY).name());
                }
            }
        }
    }

    private void reward(GameEvent e, String title, Stat stat) {
        long day = RegionMap.currentDay();
        PointOfInterest poi = RegionMap.shared().findPoi(e.tag(), e.x(), e.y(), day);
        int reward = poi != null ? poi.reward() : 0;
        String name = poi != null ? poi.name() : "";
        if (profile.completeTarget(day, e.tag(), reward)) {
            profile.record(stat, 1);
            if (notifier != null) {
                notifier.accept(title + " : " + name + "  (+" + reward + " jetons)");
            }
        } else if (notifier != null) {
            notifier.accept(title + " : " + name + " (déjà obtenue aujourd'hui)");
        }
    }

    /** Fin de session : enregistre le meilleur score et sauvegarde. */
    public void finish() {
        profile.submitScore(sessionBestScore);
        profile.save();
    }

    private void add(Stat stat, int delta, Stat onlineStat) {
        if (delta <= 0) {
            return;
        }
        if (stat != null) {
            profile.record(stat, delta);
        }
        if (online && onlineStat != null) {
            profile.record(onlineStat, delta);
        }
    }

    private void enterRegion(ShipState me) {
        Region r = RegionMap.shared().regionAt(me.x, me.y);
        if (visitedRegions.add(r.key())) {
            if (visitedRegions.size() > 1) {
                profile.record(Stat.REGIONS, 1);
            }
            profile.record(Stat.MAX_DIFFICULTY, r.difficulty());
        }
    }

    private void checkMissions() {
        List<Mission> done = new ArrayList<>();
        for (Mission m : MissionBoard.all(LocalDate.now())) {
            if (!alreadyComplete.contains(m.id()) && profile.isComplete(m)) {
                alreadyComplete.add(m.id());
                done.add(m);
            }
        }
        if (notifier != null) {
            for (Mission m : done) {
                notifier.accept("Mission accomplie : " + m.text() + "  (+" + m.reward() + " jetons à récupérer)");
            }
        }
    }
}
