package com.spacegame.client.profile;

import com.spacegame.model.Region;
import com.spacegame.model.TerritoryState;
import com.spacegame.simulation.RegionMap;

/**
 * Règles économiques des territoires (côté profil) : coût de conquête, coût d'amélioration et revenus.
 * Un secteur difficile coûte plus cher mais rapporte davantage.
 */
public final class TerritoryRules {

    /** Accumulation maximale des revenus (au-delà, il faut venir récolter). */
    public static final long MAX_STORAGE_HOURS = 24;

    private TerritoryRules() {
    }

    /** Jetons payés à la fin d'une conquête (la toute première base est offerte). */
    public static int claimCost(int sx, int sy) {
        Region r = RegionMap.shared().sector(sx, sy);
        return 100 + 40 * r.difficulty();
    }

    /** Prix pour passer du niveau {@code level} au suivant ; 0 si le niveau est déjà maximal. */
    public static int upgradeCost(int sx, int sy, int level) {
        if (level >= TerritoryState.MAX_LEVEL) {
            return 0;
        }
        Region r = RegionMap.shared().sector(sx, sy);
        return (int) Math.round(150 * level * (1 + r.difficulty() / 4.0));
    }

    /** Jetons produits par heure par un secteur de ce niveau. */
    public static double hourlyIncome(int sx, int sy, int level) {
        Region r = RegionMap.shared().sector(sx, sy);
        return 10 * level * (1 + r.difficulty() / 5.0);
    }

    /** Bonus du niveau, pour l'affichage. */
    public static String perks(int level) {
        StringBuilder sb = new StringBuilder();
        sb.append("Réparation ").append(level).append(" %/s");
        sb.append(" · rochers −").append(12 * level).append(" %");
        if (level >= 3) {
            sb.append(" · drones de défense");
        }
        return sb.toString();
    }
}
