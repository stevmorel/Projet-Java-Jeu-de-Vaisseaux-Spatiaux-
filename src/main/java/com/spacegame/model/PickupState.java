package com.spacegame.model;

import java.io.Serializable;

/**
 * Orbe de soin laissé par un pirate ou une créature abattus : le premier joueur qui passe dessus récupère
 * {@link #heal} % de ses PV maximum. Il disparaît au bout de quelques secondes.
 */
public final class PickupState implements Serializable {
    private static final long serialVersionUID = 1L;

    public final int id;
    public final double x;
    public final double y;
    /** Pourcentage des PV maximum rendus. */
    public final int heal;
    /** Durée de vie restante (s). */
    public double life;

    public PickupState(int id, double x, double y, int heal, double life) {
        this.id = id;
        this.x = x;
        this.y = y;
        this.heal = heal;
        this.life = life;
    }

    public PickupState copy() {
        return new PickupState(id, x, y, heal, life);
    }
}
