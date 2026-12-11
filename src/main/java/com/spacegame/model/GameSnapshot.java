package com.spacegame.model;

import java.io.Serializable;
import java.util.List;

/**
 * Instantané immuable du monde à un tick donné. Contient des copies des entités : il peut donc être
 * lu sans risque depuis n'importe quel thread (affichage, réseau).
 * <p>
 * Le monde est continu (pas de bords) : les coordonnées ne sont pas bornées.
 */
public record GameSnapshot(long tick,
                           List<ShipState> ships,
                           List<AsteroidState> asteroids,
                           List<ProjectileState> projectiles,
                           List<CreatureState> creatures,
                           List<PickupState> pickups,
                           List<TerritoryState> territories,
                           List<GameEvent> events) implements Serializable {

    public GameSnapshot {
        ships = List.copyOf(ships);
        creatures = List.copyOf(creatures);
        pickups = List.copyOf(pickups);
        territories = List.copyOf(territories);
        asteroids = List.copyOf(asteroids);
        projectiles = List.copyOf(projectiles);
        events = List.copyOf(events);
    }

    /** Territoire du secteur (sx, sy), ou {@code null} s'il n'appartient à personne. */
    public TerritoryState territoryAt(int sx, int sy) {
        for (TerritoryState t : territories) {
            if (t.sectorX == sx && t.sectorY == sy) {
                return t;
            }
        }
        return null;
    }

    /** Retourne le vaisseau d'identifiant donné, ou {@code null} s'il n'existe pas. */
    public ShipState findShip(int id) {
        for (ShipState s : ships) {
            if (s.id == id) {
                return s;
            }
        }
        return null;
    }
}
