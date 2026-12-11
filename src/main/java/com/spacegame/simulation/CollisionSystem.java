package com.spacegame.simulation;

import com.spacegame.model.AsteroidState;
import com.spacegame.model.GameEvent;
import com.spacegame.model.ProjectileState;
import com.spacegame.model.ShipState;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Détection et résolution des collisions circulaires (dx² + dy² <= (r1 + r2)²) :
 * <ul>
 *   <li>vaisseau ↔ rocher : le rocher éclate toujours, le vaisseau encaisse des dégâts selon son niveau
 *       (sauf période d'invulnérabilité) ;</li>
 *   <li>projectile ↔ rocher : le projectile disparaît, le rocher éclate (les gros se fragmentent en deux
 *       morceaux plus petits) et le tireur marque des points ;</li>
 *   <li>projectile ↔ vaisseau : combat entre joueurs et contre les pirates. Le tireur ne peut pas se toucher
 *       lui-même, et les pirates ne se tirent pas dessus entre eux. En zone de raid, les victoires
 *       rapportent deux fois plus de points.</li>
 * </ul>
 * Sans état propre : toutes les données sont fournies à chaque appel par {@link SimulationEngine}.
 */
public final class CollisionSystem {

    /** Réception des événements générés (éclatement, destruction de vaisseau…) pour les effets visuels. */
    @FunctionalInterface
    public interface EventSink {
        void emit(GameEvent.Type type, double x, double y, double size);
    }

    /** Fabrique les fragments d'un rocher touché par un tir (liste vide : il part en poussière). */
    @FunctionalInterface
    public interface Fragmenter {
        List<AsteroidState> split(AsteroidState asteroid, ProjectileState hitBy);
    }

    /**
     * Résout toutes les collisions du tick courant. Les rochers touchés sont retirés de {@code asteroids}
     * (et remplacés par leurs fragments), les projectiles utilisés sont retirés de {@code projectiles}.
     */
    public void resolve(Map<Integer, ShipState> ships,
                        List<AsteroidState> asteroids,
                        List<ProjectileState> projectiles,
                        EventSink events,
                        Fragmenter fragmenter) {
        Collection<ShipState> shipList = ships.values();
        List<AsteroidState> fragments = new ArrayList<>();

        Iterator<AsteroidState> asteroidIt = asteroids.iterator();
        while (asteroidIt.hasNext()) {
            AsteroidState asteroid = asteroidIt.next();
            boolean burst = false;

            // Vaisseau <-> rocher : éclatement complet
            for (ShipState ship : shipList) {
                if (ship.alive && circlesOverlap(ship.x, ship.y, ship.model().radius(),
                        asteroid.x, asteroid.y, asteroid.radius)) {
                    burst = true;
                    if (ship.invulnerableTimer <= 0) {
                        int damage = DamageRules.damageToShip(asteroid.damage, ship.level);
                        applyDamage(ship, damage, null, events);
                    }
                }
            }

            // Projectile <-> rocher : fragmentation
            if (!burst) {
                Iterator<ProjectileState> projectileIt = projectiles.iterator();
                while (projectileIt.hasNext()) {
                    ProjectileState p = projectileIt.next();
                    if (circlesOverlap(p.x, p.y, p.radius, asteroid.x, asteroid.y, asteroid.radius)) {
                        projectileIt.remove();
                        ShipState owner = ships.get(p.ownerId);
                        if (owner != null && !owner.bot) {
                            owner.score += DamageRules.scoreForAsteroid(asteroid);
                            owner.rocks++;
                        }
                        fragments.addAll(fragmenter.split(asteroid, p));
                        burst = true;
                        break;
                    }
                }
            }

            if (burst) {
                asteroidIt.remove();
                events.emit(GameEvent.Type.ASTEROID_BURST, asteroid.x, asteroid.y, asteroid.radius);
            }
        }
        asteroids.addAll(fragments);

        // Projectile <-> vaisseau
        Iterator<ProjectileState> projectileIt = projectiles.iterator();
        while (projectileIt.hasNext()) {
            ProjectileState p = projectileIt.next();
            ShipState shooter = ships.get(p.ownerId);
            for (ShipState target : shipList) {
                if (!target.alive || target.id == p.ownerId || (p.hostile && target.bot)) {
                    continue;
                }
                if (circlesOverlap(p.x, p.y, p.radius, target.x, target.y, target.model().radius())) {
                    projectileIt.remove();
                    events.emit(GameEvent.Type.SHIP_HIT, p.x, p.y, 6);
                    if (target.invulnerableTimer <= 0) {
                        int damage = DamageRules.damageToShip(p.damage, target.level);
                        applyDamage(target, damage, shooter, events);
                    }
                    break;
                }
            }
        }
    }

    /** Retire des PV ; à 0, le vaisseau est détruit et le tireur éventuel est récompensé. */
    static void applyDamage(ShipState ship, int damage, ShipState attacker, EventSink events) {
        if (ship.shieldTimer > 0) {
            return; // bouclier actif : aucun dégât
        }
        ship.calmTime = 0;
        ship.hp = Math.max(0, ship.hp - damage);
        ship.invulnerableTimer = Math.max(ship.invulnerableTimer, ship.bot ? 0.1 : GameConfig.HIT_INVULNERABILITY);
        if (ship.hp > 0) {
            return;
        }
        ship.alive = false;
        ship.thrusting = false;
        ship.deaths++;
        ship.respawnTimer = GameConfig.RESPAWN_DELAY;
        events.emit(GameEvent.Type.SHIP_DESTROYED, ship.x, ship.y, ship.model().radius() * 3);
        ship.vx = 0;
        ship.vy = 0;
        if (attacker != null && attacker != ship && !attacker.bot) {
            if (ship.bot) {
                attacker.pirates++;
            } else {
                attacker.kills++;
            }
            int gain = DamageRules.scoreForKill(ship);
            if (RegionMap.shared().regionAt(ship.x, ship.y).isRaid()) {
                gain *= 2; // zone de raid : les combats rapportent double
            }
            attacker.score += gain;
        }
    }

    static boolean circlesOverlap(double x1, double y1, double r1, double x2, double y2, double r2) {
        double dx = x1 - x2;
        double dy = y1 - y2;
        double r = r1 + r2;
        return dx * dx + dy * dy <= r * r;
    }
}
