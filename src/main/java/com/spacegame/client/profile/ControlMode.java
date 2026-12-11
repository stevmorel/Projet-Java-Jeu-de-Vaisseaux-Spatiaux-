package com.spacegame.client.profile;

/** Les trois façons de piloter. Le clavier reste toujours actif en plus du mode choisi. */
public enum ControlMode {
    /** Touches uniquement (rotation gauche/droite). */
    KEYBOARD("Clavier"),
    /** Le vaisseau vise le pointeur de la souris ; clic gauche : tir, clic droit : propulsion. */
    KEYBOARD_MOUSE("Clavier + souris"),
    /** Manette Xbox ou compatible : le stick gauche oriente le vaisseau. */
    GAMEPAD("Manette");

    public final String label;

    ControlMode(String label) {
        this.label = label;
    }

    public static ControlMode parse(String s) {
        for (ControlMode m : values()) {
            if (m.name().equals(s)) {
                return m;
            }
        }
        return KEYBOARD;
    }
}
