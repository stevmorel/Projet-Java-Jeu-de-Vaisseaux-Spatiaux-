package com.spacegame.model;

import java.io.Serializable;

/** État d'un rocher. {@code shapeSeed} permet au client de redessiner la même silhouette irrégulière. */
public final class AsteroidState implements Serializable {
    private static final long serialVersionUID = 1L;

    public final int id;
    public double x;
    public double y;
    public double vx;
    public double vy;
    public final double radius;
    /** Dégâts bruts infligés à un vaisseau lors d'un impact (avant réduction par le niveau). */
    public final int damage;
    /** Rotation visuelle (radians) et sa vitesse (rad/s). */
    public double angle;
    public final double angularVelocity;
    public final long shapeSeed;

    public AsteroidState(int id, double x, double y, double vx, double vy, double radius,
                         int damage, double angle, double angularVelocity, long shapeSeed) {
        this.id = id;
        this.x = x;
        this.y = y;
        this.vx = vx;
        this.vy = vy;
        this.radius = radius;
        this.damage = damage;
        this.angle = angle;
        this.angularVelocity = angularVelocity;
        this.shapeSeed = shapeSeed;
    }

    public AsteroidState copy() {
        return new AsteroidState(id, x, y, vx, vy, radius, damage, angle, angularVelocity, shapeSeed);
    }
}
