package com.spacegame.model;

import java.io.Serializable;
import java.util.List;

/**
 * Région de l'espace (un secteur carré du monde continu). Chaque région appartient à une galaxie et possède
 * une difficulté qui règle la densité, la vitesse, la taille et les dégâts des rochers ainsi que la présence
 * de pirates. Générée de façon déterministe : le serveur et tous les clients voient la même carte.
 *
 * @param sectorX      coordonnée du secteur (colonne)
 * @param sectorY      coordonnée du secteur (ligne)
 * @param galaxyIndex  numéro de la galaxie (0 = galaxie de départ)
 * @param galaxyName   nom de la galaxie
 * @param name         nom de la région
 * @param kind         type de région
 * @param difficulty   difficulté de 1 (calme) à 10 (extrême)
 * @param hue          teinte dominante du décor (0..1, modèle HSB)
 * @param density      multiplicateur du nombre de rochers
 * @param speedFactor  multiplicateur de vitesse des rochers
 * @param sizeFactor   multiplicateur de taille des rochers
 * @param damageFactor multiplicateur des dégâts des rochers
 * @param pirates      nombre maximum de pirates autour de chaque joueur
 * @param creatures    nombre maximum de créatures autour de chaque joueur
 * @param species      espèces de créatures qui vivent dans cette galaxie
 */
public record Region(int sectorX, int sectorY, int galaxyIndex, String galaxyName, String name, Kind kind,
                     int difficulty, float hue, double density, double speedFactor, double sizeFactor,
                     double damageFactor, int pirates, int creatures, List<CreatureSpecies> species)
        implements Serializable {

    /** Types de régions. */
    public enum Kind {
        ORIGIN("Station Origine"),
        CALM("Zone calme"),
        FIELD("Champ d'astéroïdes"),
        DENSE("Ceinture dense"),
        STORM("Tempête de météores"),
        PIRATE("Territoire pirate"),
        NEST("Nid de créatures"),
        /** Zone de raid sans aucune météorite : combat pur. */
        RAID_ARENA("Arène de raid"),
        /** Zone de raid avec quelques gros rochers lents qui servent de couvert. */
        RAID_RUINS("Ruines de raid"),
        /** Zone de raid traversée par une fine ceinture de petits rochers. */
        RAID_BELT("Ceinture de raid");

        public final String label;

        Kind(String label) {
            this.label = label;
        }

        /** Vrai pour les zones de raid (peu de météorites, points de combat doublés). */
        public boolean isRaid() {
            return this == RAID_ARENA || this == RAID_RUINS || this == RAID_BELT;
        }
    }

    public boolean isRaid() {
        return kind.isRaid();
    }

    /** Libellé de difficulté pour le HUD. */
    public String difficultyLabel() {
        if (difficulty <= 2) {
            return "Facile";
        }
        if (difficulty <= 4) {
            return "Modéré";
        }
        if (difficulty <= 6) {
            return "Difficile";
        }
        if (difficulty <= 8) {
            return "Très difficile";
        }
        return "Extrême";
    }

    /** Clé unique du secteur (pour compter les régions découvertes). */
    public long key() {
        return ((long) sectorX << 32) ^ (sectorY & 0xFFFFFFFFL);
    }
}
