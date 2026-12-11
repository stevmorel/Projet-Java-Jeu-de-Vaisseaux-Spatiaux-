package com.spacegame.model;

import java.io.Serializable;

/**
 * Cible visible sur la carte : une <b>prime</b> (créature nommée à abattre) ou une <b>relique</b> (objet à
 * récupérer en passant dessus). Les cibles changent chaque jour (UTC) et sont générées de façon déterministe :
 * tous les joueurs voient les mêmes.
 *
 * @param id      identifiant (unique pour la journée)
 * @param type    prime ou relique
 * @param x       position dans le monde
 * @param y       position dans le monde
 * @param name    nom affiché
 * @param species espèce de la créature (primes)
 * @param threat  classe de la créature (primes)
 * @param reward  jetons gagnés
 */
public record PointOfInterest(int id, Type type, double x, double y, String name, CreatureSpecies species,
                              ThreatClass threat, int reward) implements Serializable {

    public enum Type {
        BOUNTY("Prime"),
        RELIC("Relique");

        public final String label;

        Type(String label) {
            this.label = label;
        }
    }
}
