package com.spacegame.model;

import java.io.Serializable;

/**
 * Secteur du monde appartenant à un joueur (son territoire), avec son niveau d'amélioration (1 à 5).
 * Pendant une conquête, {@link #captureProgress} va de 0 à 1 et {@link #capturerId} désigne le conquérant.
 */
public final class TerritoryState implements Serializable {
    private static final long serialVersionUID = 1L;

    public static final int MAX_LEVEL = 5;

    public final int sectorX;
    public final int sectorY;
    /** Propriétaire (identifiant de joueur), 0 si le secteur n'est pas encore à quelqu'un (conquête en cours). */
    public int ownerId;
    public int level;
    /** Joueur en train de conquérir le secteur, 0 sinon. */
    public int capturerId;
    /** Progression de la conquête (0 à 1). */
    public double captureProgress;
    /** Position de la balise de conquête. */
    public double beaconX;
    public double beaconY;

    // Uniquement côté serveur
    public double captureDuration;
    public double absentTime;
    public boolean secondWave;

    public TerritoryState(int sectorX, int sectorY, int ownerId, int level) {
        this.sectorX = sectorX;
        this.sectorY = sectorY;
        this.ownerId = ownerId;
        this.level = Math.max(1, Math.min(MAX_LEVEL, level));
    }

    public long key() {
        return key(sectorX, sectorY);
    }

    public static long key(int sx, int sy) {
        return ((long) sx << 32) ^ (sy & 0xFFFFFFFFL);
    }

    public boolean capturing() {
        return capturerId != 0;
    }

    public TerritoryState copy() {
        TerritoryState t = new TerritoryState(sectorX, sectorY, ownerId, level);
        t.capturerId = capturerId;
        t.captureProgress = captureProgress;
        t.beaconX = beaconX;
        t.beaconY = beaconY;
        t.captureDuration = captureDuration;
        t.absentTime = absentTime;
        t.secondWave = secondWave;
        return t;
    }
}
