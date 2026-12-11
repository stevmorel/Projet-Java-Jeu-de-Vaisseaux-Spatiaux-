package com.spacegame.simulation;

import com.spacegame.model.AsteroidState;
import com.spacegame.model.ShipState;

/** Règles de calcul des dégâts et du score. */
public final class DamageRules {

    private DamageRules() {
    }

    /** Dégâts bruts d'un rocher, proportionnels à sa taille et à la dangerosité de la région. */
    public static int rockDamageForRadius(double radius, double regionFactor) {
        double base = GameConfig.ROCK_BASE_DAMAGE + radius * GameConfig.ROCK_DAMAGE_PER_RADIUS;
        return (int) Math.min(250, Math.round(base * regionFactor));
    }

    /**
     * Dégâts réellement subis par un vaisseau : les dégâts bruts sont atténués selon son niveau
     * (niveau 1 : 100 %, niveau 5 : ≈ 71 %, niveau 11 : 50 %). Au moins 1 point est toujours infligé.
     */
    public static int damageToShip(int rawDamage, int level) {
        double divisor = 1.0 + GameConfig.LEVEL_ARMOR * (Math.max(1, level) - 1);
        return Math.max(1, (int) Math.round(rawDamage / divisor));
    }

    /** Points gagnés en détruisant un rocher au tir : plus il est gros, plus il rapporte. */
    public static int scoreForAsteroid(AsteroidState asteroid) {
        return (int) Math.round(asteroid.radius * 2);
    }

    /** Points gagnés en détruisant un vaisseau (pirate : selon son niveau). */
    public static int scoreForKill(ShipState victim) {
        if (victim.bot) {
            return GameConfig.SCORE_PIRATE_BASE + GameConfig.SCORE_PIRATE_PER_LEVEL * victim.level;
        }
        return GameConfig.SCORE_PLAYER_KILL;
    }
}
