package com.spacegame.model;

import java.io.Serializable;

/**
 * Événement ponctuel du monde, destiné aux effets visuels côté client.
 * Les identifiants sont croissants : un client mémorise le dernier id vu pour ne jouer chaque effet qu'une fois.
 */
public record GameEvent(long id, Type type, double x, double y, double size, long tick, int actor, int tag)
        implements Serializable {

    /** Événement purement visuel (sans acteur ni étiquette). */
    public GameEvent(long id, Type type, double x, double y, double size, long tick) {
        this(id, type, x, y, size, tick, 0, 0);
    }

    public enum Type {
        /** Un rocher éclate (collision vaisseau ou projectile). */
        ASTEROID_BURST,
        /** Un vaisseau est détruit (PV à 0). */
        SHIP_DESTROYED,
        /** Un vaisseau se téléporte (émis au départ et à l'arrivée). */
        TELEPORT,
        /** Un projectile touche un vaisseau ou une créature (étincelles). */
        SHIP_HIT,
        /** Une créature est abattue : {@code actor} = tireur, {@code tag} = classe de menace (ordinal). */
        CREATURE_KILLED,
        /** Une prime de la carte est abattue : {@code actor} = tireur, {@code tag} = identifiant de la prime. */
        BOUNTY_KILLED,
        /** Une relique est récupérée : {@code actor} = joueur, {@code tag} = identifiant de la relique. */
        RELIC_COLLECTED,
        /** Un objet de l'inventaire est activé : {@code actor} = joueur, {@code tag} = {@link ItemType} (ordinal). */
        ITEM_USED,
        /** Un orbe de soin est ramassé : {@code actor} = joueur, {@code tag} = PV rendus. */
        HEAL_PICKED,
        /** Une conquête commence : {@code actor} = conquérant, (x, y) = balise. */
        CAPTURE_STARTED,
        /** Un secteur est conquis : {@code actor} = nouveau propriétaire, {@code tag} = ancien (0 si libre). */
        CAPTURE_DONE,
        /** Une conquête échoue : {@code actor} = conquérant. */
        CAPTURE_FAILED,
        /** Une demande refusée par le serveur : {@code actor} = joueur, {@code tag} = raison (voir SimulationEngine). */
        REFUSED
    }
}
