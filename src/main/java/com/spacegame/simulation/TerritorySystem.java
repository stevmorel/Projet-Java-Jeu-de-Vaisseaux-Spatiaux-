package com.spacegame.simulation;

import com.spacegame.model.GameEvent;
import com.spacegame.model.Region;
import com.spacegame.model.ShipState;
import com.spacegame.model.TerritoryState;
import com.spacegame.model.ThreatClass;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Territoires des joueurs : secteurs possédés (avec leur niveau) et conquêtes en cours.
 * <p>
 * <b>Conquête</b> : le joueur pose une balise dans le secteur où il se trouve ; il doit rester près d'elle
 * (≤ {@link #BEACON_RANGE} px) pendant toute la durée de la conquête, pendant que des vagues de créatures
 * défendent le secteur. S'il s'éloigne, la progression redescend ; s'il est détruit ou part trop longtemps, la
 * conquête échoue. Le premier territoire (la base) peut être fondé n'importe où ; les suivants doivent toucher
 * un secteur déjà possédé (agrandissement de proche en proche). On peut aussi conquérir le secteur d'un autre
 * joueur : c'est plus long, et il perd un niveau dans l'opération.
 * <p>
 * Utilisée uniquement par le thread de simulation.
 */
final class TerritorySystem {

    /** Raisons d'un refus de conquête ({@code tag} de l'événement REFUSED). */
    static final int REFUSED_ORIGIN = 1;
    static final int REFUSED_RAID = 2;
    static final int REFUSED_ALREADY_OWNED = 3;
    static final int REFUSED_NOT_ADJACENT = 4;
    static final int REFUSED_BUSY = 5;

    static final double BEACON_RANGE = 700;
    private static final double MAX_ABSENCE = 20;

    /** Accès aux services du moteur. */
    interface Host {
        void emit(GameEvent.Type type, double x, double y, double size, int actor, int tag);

        void spawnDefender(Region region, double x, double y, Random random);
    }

    private final Map<Long, TerritoryState> territories = new LinkedHashMap<>();
    private final RegionMap regions;
    private final Random random;
    private final Host host;

    TerritorySystem(RegionMap regions, Random random, Host host) {
        this.regions = regions;
        this.random = random;
        this.host = host;
    }

    /** Copie des territoires pour le snapshot. */
    List<TerritoryState> snapshot() {
        List<TerritoryState> list = new ArrayList<>(territories.size());
        for (TerritoryState t : territories.values()) {
            list.add(t.copy());
        }
        return list;
    }

    /** Territoire du secteur, ou {@code null}. */
    TerritoryState at(int sx, int sy) {
        return territories.get(TerritoryState.key(sx, sy));
    }

    /** Territoire possédé par le joueur au point (x, y), ou {@code null}. */
    TerritoryState ownedAt(int playerId, double x, double y) {
        TerritoryState t = at(RegionMap.sectorIndex(x), RegionMap.sectorIndex(y));
        return t != null && t.ownerId == playerId ? t : null;
    }

    /**
     * Enregistre un secteur déjà possédé (profil du joueur), sauf si un autre joueur de la partie l'a déjà.
     */
    void register(int playerId, int sx, int sy, int level) {
        Region r = regions.sector(sx, sy);
        if (r.kind() == Region.Kind.ORIGIN || r.isRaid()) {
            return;
        }
        TerritoryState existing = at(sx, sy);
        if (existing == null) {
            territories.put(TerritoryState.key(sx, sy), new TerritoryState(sx, sy, playerId, level));
        } else if (existing.ownerId == playerId) {
            existing.level = Math.max(1, Math.min(TerritoryState.MAX_LEVEL, level));
        }
    }

    /** Un joueur quitte la partie : ses territoires et ses conquêtes disparaissent de la session. */
    void forget(int playerId) {
        Iterator<TerritoryState> it = territories.values().iterator();
        while (it.hasNext()) {
            TerritoryState t = it.next();
            if (t.capturerId == playerId) {
                cancel(t);
            }
            if (t.ownerId == playerId || t.ownerId == 0 && !t.capturing()) {
                it.remove();
            }
        }
    }

    /**
     * Demande de conquête du secteur où se trouve le vaisseau.
     *
     * @return 0 si la conquête commence, sinon le code du refus
     */
    int requestCapture(ShipState ship) {
        int sx = RegionMap.sectorIndex(ship.x);
        int sy = RegionMap.sectorIndex(ship.y);
        Region region = regions.sector(sx, sy);
        if (region.kind() == Region.Kind.ORIGIN) {
            return REFUSED_ORIGIN;
        }
        if (region.isRaid()) {
            return REFUSED_RAID;
        }
        TerritoryState t = at(sx, sy);
        if (t != null && t.ownerId == ship.id) {
            return REFUSED_ALREADY_OWNED;
        }
        if (t != null && t.capturing()) {
            return REFUSED_BUSY;
        }
        if (ownsAny(ship.id) && !touchesOwned(ship.id, sx, sy)) {
            return REFUSED_NOT_ADJACENT;
        }
        if (t == null) {
            t = new TerritoryState(sx, sy, 0, 1);
            territories.put(t.key(), t);
        }
        t.capturerId = ship.id;
        t.captureProgress = 0;
        t.beaconX = ship.x;
        t.beaconY = ship.y;
        t.absentTime = 0;
        t.secondWave = false;
        t.captureDuration = 25 + 4 * region.difficulty() + (t.ownerId != 0 ? 10 * t.level : 0);
        host.emit(GameEvent.Type.CAPTURE_STARTED, t.beaconX, t.beaconY, 60, ship.id, 0);
        spawnWave(region, t);
        return 0;
    }

    /** Avance les conquêtes en cours. */
    void update(double dt, Map<Integer, ShipState> ships) {
        for (TerritoryState t : new ArrayList<>(territories.values())) {
            if (!t.capturing()) {
                continue;
            }
            ShipState c = ships.get(t.capturerId);
            if (c == null || !c.alive) {
                fail(t);
                continue;
            }
            boolean present = Math.hypot(c.x - t.beaconX, c.y - t.beaconY) <= BEACON_RANGE;
            if (present) {
                t.absentTime = 0;
                t.captureProgress += dt / t.captureDuration;
            } else {
                t.absentTime += dt;
                t.captureProgress = Math.max(0, t.captureProgress - dt / (t.captureDuration * 2));
                if (t.absentTime > MAX_ABSENCE) {
                    fail(t);
                    continue;
                }
            }
            if (!t.secondWave && t.captureProgress >= 0.5) {
                t.secondWave = true;
                spawnWave(regions.sector(t.sectorX, t.sectorY), t);
            }
            if (t.captureProgress >= 1) {
                int previous = t.ownerId;
                t.ownerId = t.capturerId;
                t.level = previous != 0 ? Math.max(1, t.level - 1) : 1;
                t.capturerId = 0;
                t.captureProgress = 0;
                host.emit(GameEvent.Type.CAPTURE_DONE, t.beaconX, t.beaconY, 120, t.ownerId, previous);
            }
        }
    }

    private void spawnWave(Region region, TerritoryState t) {
        int count = 2 + region.difficulty() / 3 + (t.ownerId != 0 ? t.level : 0);
        for (int i = 0; i < count; i++) {
            double a = random.nextDouble() * Math.PI * 2;
            double d = 550 + random.nextDouble() * 250;
            host.spawnDefender(region, t.beaconX + Math.cos(a) * d, t.beaconY + Math.sin(a) * d, random);
        }
    }

    private void fail(TerritoryState t) {
        host.emit(GameEvent.Type.CAPTURE_FAILED, t.beaconX, t.beaconY, 60, t.capturerId, 0);
        cancel(t);
        if (t.ownerId == 0) {
            territories.remove(t.key());
        }
    }

    private static void cancel(TerritoryState t) {
        t.capturerId = 0;
        t.captureProgress = 0;
    }

    private boolean ownsAny(int playerId) {
        for (TerritoryState t : territories.values()) {
            if (t.ownerId == playerId) {
                return true;
            }
        }
        return false;
    }

    private boolean touchesOwned(int playerId, int sx, int sy) {
        int[][] around = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : around) {
            TerritoryState n = at(sx + d[0], sy + d[1]);
            if (n != null && n.ownerId == playerId) {
                return true;
            }
        }
        return false;
    }

    /** Classe des défenseurs d'une vague : celle de la région, parfois une de plus. */
    static ThreatClass defenderClass(Region region, Random random) {
        return ThreatClass.forDifficulty(region.difficulty(), random.nextDouble());
    }
}
