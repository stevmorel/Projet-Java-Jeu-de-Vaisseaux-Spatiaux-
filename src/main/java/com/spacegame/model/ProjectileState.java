package com.spacegame.model;

import java.io.Serializable;

/** État d'un projectile tiré par un vaisseau. */
public final class ProjectileState implements Serializable {
    private static final long serialVersionUID = 2L;

    public final int id;
    /** Identifiant du vaisseau tireur (le score lui est attribué). */
    public final int ownerId;
    public double x;
    public double y;
    public double vx;
    public double vy;
    public final double radius;
    /** Durée de vie restante en secondes (non transmise au client). */
    public double remainingLife;
    /** Dégâts bruts infligés à un vaisseau touché (non transmis au client). */
    public final int damage;
    /** Vrai si le tireur est un pirate (couleur différente à l'écran). */
    public final boolean hostile;

    public ProjectileState(int id, int ownerId, double x, double y, double vx, double vy,
                           double radius, double remainingLife, int damage, boolean hostile) {
        this.id = id;
        this.ownerId = ownerId;
        this.x = x;
        this.y = y;
        this.vx = vx;
        this.vy = vy;
        this.radius = radius;
        this.remainingLife = remainingLife;
        this.damage = damage;
        this.hostile = hostile;
    }

    public ProjectileState copy() {
        return new ProjectileState(id, ownerId, x, y, vx, vy, radius, remainingLife, damage, hostile);
    }
}
