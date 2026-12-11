package com.spacegame.simulation;

import com.spacegame.model.CreatureSpecies;
import com.spacegame.model.CreatureState;
import com.spacegame.model.GameEvent;
import com.spacegame.model.PointOfInterest;
import com.spacegame.model.ProjectileState;
import com.spacegame.model.Region;
import com.spacegame.model.ShipState;
import com.spacegame.model.ThreatClass;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Créatures extraterrestres : apparition selon la région et la galaxie, intelligence artificielle par
 * comportement, collisions avec les vaisseaux et les tirs, primes (créatures nommées de la carte) et reliques.
 * <p>
 * Utilisée uniquement par le thread de simulation de {@link SimulationEngine}.
 */
final class CreatureSystem {

    /** Accès aux services du moteur (identifiants, événements). */
    interface Host {
        int newEntityId();

        void emit(GameEvent.Type type, double x, double y, double size, int actor, int tag);
    }

    private static final double TWO_PI = Math.PI * 2;
    private static final double CHECK_INTERVAL = 1.0;
    private static final double COUNT_RADIUS = 2000;
    private static final double SPAWN_MIN = 950;
    private static final double SPAWN_MAX = 1350;
    private static final double AGGRO_RANGE = 1100;
    private static final double DESPAWN = GameConfig.DESPAWN_DISTANCE + 400;
    private static final double BOUNTY_TRIGGER = 1600;
    private static final double RELIC_PICKUP = 90;
    private static final double CONTACT_COOLDOWN = 0.8;
    private static final double KNOCKBACK = 240;
    private static final double CREATURE_SHOT_RADIUS = 5;
    private static final double CREATURE_SHOT_LIFE = 1.8;
    private static final int MAX_CREATURES = 48;

    private final List<CreatureState> creatures = new ArrayList<>();
    private final Set<String> defeatedBounties = new HashSet<>();
    private final Set<String> collectedRelics = new HashSet<>();
    private final RegionMap regions;
    private final Random random;
    private final Host host;
    private double checkTimer;

    CreatureSystem(RegionMap regions, Random random, Host host) {
        this.regions = regions;
        this.random = random;
        this.host = host;
    }

    List<CreatureState> creatures() {
        return creatures;
    }

    /** Un tick complet : apparition, IA, tirs, collisions, primes et reliques. */
    void update(double dt, Map<Integer, ShipState> ships, List<ProjectileState> projectiles) {
        checkTimer -= dt;
        if (checkTimer <= 0) {
            checkTimer = CHECK_INTERVAL;
            long day = RegionMap.currentDay();
            despawnFar(ships);
            spawnAroundPlayers(ships);
            spawnBounties(ships, day);
        }
        collectRelics(ships, RegionMap.currentDay());
        for (CreatureState c : creatures) {
            think(c, dt, ships, projectiles);
        }
        hitByProjectiles(ships, projectiles);
        touchShips(ships);
        creatures.removeIf(c -> !c.alive);
    }

    /** Crée directement une créature (tests et démonstration). */
    CreatureState spawn(CreatureSpecies species, ThreatClass threat, double x, double y, int bountyId) {
        CreatureState c = CreatureState.spawn(host.newEntityId(), species, threat, x, y, bountyId);
        c.angle = range(0, TWO_PI);
        c.attackTimer = range(0.5, 1.5);
        creatures.add(c);
        return c;
    }

    // ------------------------------------------------------------------------------------------
    // Apparition / disparition
    // ------------------------------------------------------------------------------------------

    private void despawnFar(Map<Integer, ShipState> ships) {
        creatures.removeIf(c -> farFromPlayers(ships, c.x, c.y, DESPAWN));
    }

    private void spawnAroundPlayers(Map<Integer, ShipState> ships) {
        for (ShipState player : ships.values()) {
            if (player.bot || !player.alive || creatures.size() >= MAX_CREATURES) {
                continue;
            }
            Region region = regions.regionAt(player.x, player.y);
            if (region.creatures() <= 0 || region.species().isEmpty()) {
                continue;
            }
            double near = 0;
            for (CreatureState c : creatures) {
                if (c.bountyId == 0 && dist2(c.x, c.y, player.x, player.y) < COUNT_RADIUS * COUNT_RADIUS) {
                    near += c.species == CreatureSpecies.LUCIOLES ? 0.25 : 1.0;
                }
            }
            if (near >= region.creatures()) {
                continue;
            }
            double a = range(0, TWO_PI);
            double r = range(SPAWN_MIN, SPAWN_MAX);
            double x = player.x + Math.cos(a) * r;
            double y = player.y + Math.sin(a) * r;
            if (tooCloseToAnyPlayer(ships, x, y)) {
                continue;
            }
            Region spawnRegion = regions.regionAt(x, y);
            if (spawnRegion.creatures() <= 0 || spawnRegion.species().isEmpty()) {
                continue;
            }
            CreatureSpecies species = pickSpecies(spawnRegion);
            ThreatClass threat = ThreatClass.forDifficulty(spawnRegion.difficulty(), random.nextDouble());
            if (species == CreatureSpecies.LUCIOLES) {
                for (int i = 0; i < 4; i++) {
                    spawn(species, threat, x + range(-40, 40), y + range(-40, 40), 0);
                }
            } else {
                spawn(species, threat, x, y, 0);
            }
        }
    }

    /** Les premières espèces d'une galaxie sont les plus communes ; la dernière domine dans les zones dures. */
    CreatureSpecies pickSpecies(Region region) {
        List<CreatureSpecies> fauna = region.species();
        double[] weights = region.difficulty() <= 3 ? new double[]{0.6, 0.3, 0.1}
                : region.difficulty() <= 6 ? new double[]{0.35, 0.4, 0.25}
                : new double[]{0.2, 0.35, 0.45};
        double roll = random.nextDouble();
        double acc = 0;
        for (int i = 0; i < fauna.size(); i++) {
            acc += i < weights.length ? weights[i] : 0;
            if (roll < acc) {
                return fauna.get(i);
            }
        }
        return fauna.get(fauna.size() - 1);
    }

    /** Une prime apparaît à son emplacement dès qu'un joueur s'en approche, tant qu'elle n'a pas été abattue. */
    private void spawnBounties(Map<Integer, ShipState> ships, long day) {
        for (ShipState player : ships.values()) {
            if (player.bot || !player.alive) {
                continue;
            }
            for (PointOfInterest poi : regions.pointsOfInterestAround(player.x, player.y, 1, day)) {
                if (poi.type() != PointOfInterest.Type.BOUNTY
                        || defeatedBounties.contains(day + ":" + poi.id())
                        || dist2(poi.x(), poi.y(), player.x, player.y) > BOUNTY_TRIGGER * BOUNTY_TRIGGER
                        || bountyAlive(poi.id())) {
                    continue;
                }
                spawn(poi.species(), poi.threat(), poi.x(), poi.y(), poi.id());
            }
        }
    }

    private boolean bountyAlive(int bountyId) {
        for (CreatureState c : creatures) {
            if (c.bountyId == bountyId) {
                return true;
            }
        }
        return false;
    }

    /** Un joueur qui passe sur une relique la récupère (une fois par partie ; la récompense est gérée par son profil). */
    private void collectRelics(Map<Integer, ShipState> ships, long day) {
        for (ShipState player : ships.values()) {
            if (player.bot || !player.alive) {
                continue;
            }
            for (PointOfInterest poi : regions.pointsOfInterestAround(player.x, player.y, 1, day)) {
                if (poi.type() == PointOfInterest.Type.RELIC
                        && dist2(poi.x(), poi.y(), player.x, player.y) <= RELIC_PICKUP * RELIC_PICKUP
                        && collectedRelics.add(day + ":" + poi.id() + ":" + player.id)) {
                    host.emit(GameEvent.Type.RELIC_COLLECTED, poi.x(), poi.y(), 40, player.id, poi.id());
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Intelligence artificielle
    // ------------------------------------------------------------------------------------------

    private void think(CreatureState c, double dt, Map<Integer, ShipState> ships, List<ProjectileState> projectiles) {
        c.age += dt;
        c.contactCooldown = Math.max(0, c.contactCooldown - dt);
        c.attackTimer -= dt;
        ShipState target = nearestPlayer(ships, c.x, c.y, AGGRO_RANGE + c.radius * 4);
        double speed = c.species.speed * (1.0 + 0.04 * c.threat.ordinal());
        double desiredX = 0;
        double desiredY = 0;
        double steering = 2.5;

        if (target == null) {
            // Errance lente
            double wander = Math.sin(c.age * 0.7 + c.id) * 0.8;
            double heading = c.angle + wander * dt;
            desiredX = Math.cos(heading) * speed * 0.25;
            desiredY = Math.sin(heading) * speed * 0.25;
            c.phase = 0;
        } else {
            double dx = target.x - c.x;
            double dy = target.y - c.y;
            double d = Math.max(1e-6, Math.hypot(dx, dy));
            double ux = dx / d;
            double uy = dy / d;
            switch (c.species.behavior) {
                case SWARM -> {
                    // Fonce sur la cible en ondulant ; explose au contact
                    double wobble = Math.sin(c.age * 6 + c.id * 1.7) * 0.6;
                    double cos = Math.cos(wobble);
                    double sin = Math.sin(wobble);
                    desiredX = (ux * cos - uy * sin) * speed;
                    desiredY = (ux * sin + uy * cos) * speed;
                    steering = 3.5;
                }
                case CHARGER -> {
                    // 0 : approche ; 1 : se ramasse (immobile) ; 2 : charge ; 3 : récupère
                    switch (c.phase) {
                        case 1 -> {
                            desiredX = -ux * 30;
                            desiredY = -uy * 30;
                            c.angle = Math.atan2(uy, ux);
                            if (c.attackTimer <= 0) {
                                c.phase = 2;
                                c.attackTimer = 0.9;
                                c.vx = ux * speed * 1.6;
                                c.vy = uy * speed * 1.6;
                            }
                        }
                        case 2 -> {
                            desiredX = c.vx;
                            desiredY = c.vy;
                            if (c.attackTimer <= 0) {
                                c.phase = 3;
                                c.attackTimer = 1.2;
                            }
                        }
                        case 3 -> {
                            desiredX = c.vx * 0.3;
                            desiredY = c.vy * 0.3;
                            if (c.attackTimer <= 0) {
                                c.phase = 0;
                            }
                        }
                        default -> {
                            desiredX = ux * speed * 0.55;
                            desiredY = uy * speed * 0.55;
                            if (d < 520 && c.attackTimer <= 0) {
                                c.phase = 1;
                                c.attackTimer = 0.6;
                            }
                        }
                    }
                }
                case PULSAR -> {
                    // Dérive vers la cible en gardant ses distances, puis lâche un anneau de projectiles
                    double keep = d > 320 ? 1 : d < 220 ? -0.6 : 0;
                    desiredX = ux * speed * keep;
                    desiredY = uy * speed * keep;
                    steering = 1.2;
                    if (c.attackTimer <= 0 && d < 700) {
                        int n = c.species == CreatureSpecies.KRAKEN ? 12 : 8;
                        double offset = range(0, TWO_PI);
                        for (int i = 0; i < n; i++) {
                            double a = offset + i * TWO_PI / n;
                            shoot(c, projectiles, a, 250);
                        }
                        c.attackTimer = c.species == CreatureSpecies.KRAKEN ? 2.6 : 2.2;
                    }
                }
                case SPITTER -> {
                    // Garde une distance de tir, tourne autour de la cible et crache de l'acide en visant
                    double radial = d > 460 ? 1 : d < 300 ? -1 : 0;
                    double side = (c.id % 2 == 0) ? 1 : -1;
                    desiredX = (ux * radial - uy * side * 0.7) * speed;
                    desiredY = (uy * radial + ux * side * 0.7) * speed;
                    if (c.attackTimer <= 0 && d < 650) {
                        double lead = d / 420.0;
                        double aim = Math.atan2(target.y + target.vy * lead - c.y, target.x + target.vx * lead - c.x);
                        shoot(c, projectiles, aim, 420);
                        c.attackTimer = 1.4;
                    }
                }
                case BREATHER -> {
                    // Tourne autour de la cible puis souffle une gerbe de feu en cône
                    double radial = d > 380 ? 1 : d < 240 ? -0.8 : 0.1;
                    desiredX = (ux * radial - uy * 0.8) * speed;
                    desiredY = (uy * radial + ux * 0.8) * speed;
                    if (c.attackTimer <= 0 && d < 560) {
                        double aim = Math.atan2(dy, dx);
                        for (int i = -2; i <= 2; i++) {
                            shoot(c, projectiles, aim + i * 0.17, 380);
                        }
                        c.attackTimer = 3.0;
                    }
                }
                default -> {
                }
            }
        }

        double k = Math.min(1, steering * dt);
        c.vx += (desiredX - c.vx) * k;
        c.vy += (desiredY - c.vy) * k;
        c.x += c.vx * dt;
        c.y += c.vy * dt;
        if (c.phase != 1 && Math.hypot(c.vx, c.vy) > 8) {
            c.angle = Math.atan2(c.vy, c.vx);
        }
    }

    private void shoot(CreatureState c, List<ProjectileState> projectiles, double angle, double speed) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double muzzle = c.radius + CREATURE_SHOT_RADIUS + 2;
        // Les tirs de créatures ont un identifiant de tireur négatif (aucun vaisseau ne correspond).
        projectiles.add(new ProjectileState(host.newEntityId(), -c.id,
                c.x + cos * muzzle, c.y + sin * muzzle, cos * speed, sin * speed,
                CREATURE_SHOT_RADIUS, CREATURE_SHOT_LIFE, c.shotDamage(), true));
    }

    // ------------------------------------------------------------------------------------------
    // Collisions
    // ------------------------------------------------------------------------------------------

    /** Tirs des joueurs (non hostiles) contre les créatures. */
    private void hitByProjectiles(Map<Integer, ShipState> ships, List<ProjectileState> projectiles) {
        Iterator<ProjectileState> it = projectiles.iterator();
        while (it.hasNext()) {
            ProjectileState p = it.next();
            if (p.hostile) {
                continue;
            }
            for (CreatureState c : creatures) {
                if (!c.alive || !CollisionSystem.circlesOverlap(p.x, p.y, p.radius, c.x, c.y, c.radius)) {
                    continue;
                }
                it.remove();
                host.emit(GameEvent.Type.SHIP_HIT, p.x, p.y, 6, 0, 0);
                c.hp -= p.damage;
                if (c.hp <= 0) {
                    kill(c, ships.get(p.ownerId));
                }
                break;
            }
        }
    }

    /** Dégâts de zone (onde de choc) : toutes les créatures dans le rayon sont touchées et repoussées. */
    void damageArea(double x, double y, double radius, int damage, ShipState attacker) {
        for (CreatureState c : creatures) {
            double dx = c.x - x;
            double dy = c.y - y;
            double d = Math.hypot(dx, dy);
            if (!c.alive || d > radius + c.radius) {
                continue;
            }
            double k = d > 1e-6 ? 1 / d : 0;
            c.vx += dx * k * 320;
            c.vy += dy * k * 320;
            c.hp -= damage;
            if (c.hp <= 0) {
                kill(c, attacker);
            }
        }
    }

    /** Créature la plus proche du point dans le rayon donné (drones de défense), ou {@code null}. */
    CreatureState nearest(double x, double y, double range) {
        CreatureState best = null;
        double bestD2 = range * range;
        for (CreatureState c : creatures) {
            double d2 = dist2(c.x, c.y, x, y);
            if (c.alive && d2 < bestD2) {
                bestD2 = d2;
                best = c;
            }
        }
        return best;
    }

    private void kill(CreatureState c, ShipState killer) {
        c.alive = false;
        c.hp = 0;
        int actor = killer != null && !killer.bot ? killer.id : 0;
        if (actor != 0) {
            killer.score += c.threat.score * (c.bountyId != 0 ? 2 : 1);
        }
        host.emit(GameEvent.Type.CREATURE_KILLED, c.x, c.y, c.radius * 2.5, actor, c.threat.ordinal());
        if (c.bountyId != 0) {
            defeatedBounties.add(RegionMap.currentDay() + ":" + c.bountyId);
            host.emit(GameEvent.Type.BOUNTY_KILLED, c.x, c.y, c.radius * 3, actor, c.bountyId);
        }
    }

    /** Contact créature ↔ vaisseau de joueur : dégâts, recul ; les lucioles explosent. */
    private void touchShips(Map<Integer, ShipState> ships) {
        for (CreatureState c : creatures) {
            if (!c.alive || c.contactCooldown > 0) {
                continue;
            }
            for (ShipState ship : ships.values()) {
                if (ship.bot || !ship.alive
                        || !CollisionSystem.circlesOverlap(c.x, c.y, c.radius, ship.x, ship.y, ship.model().radius())) {
                    continue;
                }
                double dx = ship.x - c.x;
                double dy = ship.y - c.y;
                double d = Math.max(1e-6, Math.hypot(dx, dy));
                ship.vx += dx / d * KNOCKBACK;
                ship.vy += dy / d * KNOCKBACK;
                c.vx -= dx / d * KNOCKBACK * 0.5;
                c.vy -= dy / d * KNOCKBACK * 0.5;
                c.contactCooldown = CONTACT_COOLDOWN;
                if (ship.invulnerableTimer <= 0) {
                    int damage = DamageRules.damageToShip(c.contactDamage(), ship.level);
                    CollisionSystem.applyDamage(ship, damage, null,
                            (type, x, y, size) -> host.emit(type, x, y, size, 0, 0));
                }
                if (c.species.behavior == CreatureSpecies.Behavior.SWARM) {
                    c.alive = false; // explose au contact, sans récompense
                    host.emit(GameEvent.Type.ASTEROID_BURST, c.x, c.y, c.radius * 1.5, 0, 0);
                } else if (c.phase == 2) {
                    c.phase = 3;
                    c.attackTimer = 1.2;
                }
                break;
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Utilitaires
    // ------------------------------------------------------------------------------------------

    private static ShipState nearestPlayer(Map<Integer, ShipState> ships, double x, double y, double range) {
        ShipState best = null;
        double bestD2 = range * range;
        for (ShipState s : ships.values()) {
            if (s.bot || !s.alive) {
                continue;
            }
            double d2 = dist2(s.x, s.y, x, y);
            if (d2 < bestD2) {
                bestD2 = d2;
                best = s;
            }
        }
        return best;
    }

    private static boolean farFromPlayers(Map<Integer, ShipState> ships, double x, double y, double distance) {
        for (ShipState s : ships.values()) {
            if (!s.bot && dist2(x, y, s.x, s.y) <= distance * distance) {
                return false;
            }
        }
        return true;
    }

    private static boolean tooCloseToAnyPlayer(Map<Integer, ShipState> ships, double x, double y) {
        for (ShipState s : ships.values()) {
            if (!s.bot && dist2(x, y, s.x, s.y) < 750 * 750) {
                return true;
            }
        }
        return false;
    }

    private double range(double min, double max) {
        return min + random.nextDouble() * (max - min);
    }

    private static double dist2(double x1, double y1, double x2, double y2) {
        double dx = x1 - x2;
        double dy = y1 - y2;
        return dx * dx + dy * dy;
    }
}
