package com.spacegame.model;

import java.io.Serializable;

/**
 * Vecteur 2D immuable (coordonnées en pixels du monde de jeu).
 * Utilisé comme petit utilitaire géométrique par la simulation.
 */
public record Vec2(double x, double y) implements Serializable {

    public static final Vec2 ZERO = new Vec2(0, 0);

    /** Vecteur de longueur {@code length} orienté selon {@code angle} (radians, 0 = vers la droite). */
    public static Vec2 fromAngle(double angle, double length) {
        return new Vec2(Math.cos(angle) * length, Math.sin(angle) * length);
    }

    public Vec2 plus(Vec2 o) {
        return new Vec2(x + o.x, y + o.y);
    }

    public Vec2 minus(Vec2 o) {
        return new Vec2(x - o.x, y - o.y);
    }

    public Vec2 times(double k) {
        return new Vec2(x * k, y * k);
    }

    public double lengthSquared() {
        return x * x + y * y;
    }

    public double length() {
        return Math.sqrt(lengthSquared());
    }

    public double distanceSquaredTo(double ox, double oy) {
        double dx = x - ox;
        double dy = y - oy;
        return dx * dx + dy * dy;
    }
}
