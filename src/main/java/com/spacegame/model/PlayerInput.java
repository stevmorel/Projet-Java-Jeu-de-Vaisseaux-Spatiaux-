package com.spacegame.model;

import java.io.Serializable;

/**
 * Commandes d'un joueur à un instant donné (état des touches).
 * C'est la seule chose que le client transmet au serveur en mode réseau.
 */
public record PlayerInput(boolean rotateLeft,
                          boolean rotateRight,
                          boolean thrust,
                          boolean brake,
                          boolean fire,
                          boolean teleport) implements Serializable {

    /** Aucune touche enfoncée. */
    public static final PlayerInput NONE = new PlayerInput(false, false, false, false, false, false);
}
