package com.spacegame.client.profile;

/** Actions de pilotage que le joueur peut associer à des touches (écran Options). */
public enum Action {
    ROTATE_LEFT("Tourner à gauche"),
    ROTATE_RIGHT("Tourner à droite"),
    THRUST("Propulsion"),
    BRAKE("Frein"),
    FIRE("Tir"),
    TELEPORT("Téléportation");

    public final String label;

    Action(String label) {
        this.label = label;
    }
}
