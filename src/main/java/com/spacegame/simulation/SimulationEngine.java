package com.spacegame.simulation;

import com.spacegame.model.AsteroidState;
import com.spacegame.model.CreatureSpecies;
import com.spacegame.model.CreatureState;
import com.spacegame.model.GameEvent;
import com.spacegame.model.GameSnapshot;
import com.spacegame.model.ItemType;
import com.spacegame.model.PickupState;
import com.spacegame.model.PlayerInput;
import com.spacegame.model.ProjectileState;
import com.spacegame.model.Region;
import com.spacegame.model.ShipCatalog;
import com.spacegame.model.ShipModel;
import com.spacegame.model.ShipState;
import com.spacegame.model.TerritoryState;
import com.spacegame.model.ThreatClass;
import com.spacegame.model.Vec2;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Monde de jeu : toute la logique (physique, tirs, téléportation, rochers, pirates, créatures, collisions, dégâts).
 * <p>
 * <b>Monde continu</b> : il n'y a plus de bords ni de « rebouclage ». Les vaisseaux avancent librement et
 * traversent des régions ({@link RegionMap}) plus ou moins dangereuses. Les rochers et les pirates sont créés
 * autour de chaque joueur selon la région où il se trouve, puis supprimés quand plus aucun joueur n'est proche.
 * <p>
 * Cette classe n'a aucune dépendance graphique ni réseau : le serveur la réutilise telle quelle.
 * <p>
 * Modèle de threads : {@link #step(double)} et {@link #snapshot()} sont appelés par un seul thread
 * (la boucle de simulation). Les autres threads (clavier, réseau) n'agissent que via {@link #setInput},
 * {@link #addShip}, {@link #removeShip}, {@link #adjustShipLevel} ou {@link #enqueue}, qui sont thread-safe :
 * les modifications structurelles sont placées dans une file et appliquées au début du tick suivant.
 */
public final class SimulationEngine {

    private static final double TWO_PI = Math.PI * 2;

    private final Map<Integer, ShipState> ships = new ConcurrentHashMap<>();
    private final Map<Integer, PlayerInput> inputs = new ConcurrentHashMap<>();
    private final Queue<Runnable> commands = new ConcurrentLinkedQueue<>();

    // Uniquement manipulés par le thread de simulation.
    private final List<AsteroidState> asteroids = new ArrayList<>();
    private final List<ProjectileState> projectiles = new ArrayList<>();
    private final List<GameEvent> events = new ArrayList<>();

    private final CollisionSystem collisions = new CollisionSystem();
    private final BotPilot botPilot = new BotPilot();
    private final RegionMap regions = RegionMap.shared();
    private final Random random;
    private final CreatureSystem creatureSystem;
    private final TerritorySystem territorySystem;
    private final List<PickupState> pickups = new ArrayList<>();
    private long tick;
    private int nextEntityId = 1;
    private int nextBotId = GameConfig.BOT_ID_BASE;
    private long nextEventId = 1;
    private double rockTimer;
    private double pirateTimer = GameConfig.PIRATE_CHECK_INTERVAL;

    public SimulationEngine() {
        this(System.nanoTime());
    }

    public SimulationEngine(long seed) {
        this.random = new Random(seed);
        this.creatureSystem = new CreatureSystem(regions, random, new CreatureSystem.Host() {
            @Override
            public int newEntityId() {
                return nextEntityId++;
            }

            @Override
            public void emit(GameEvent.Type type, double x, double y, double size, int actor, int tag) {
                events.add(new GameEvent(nextEventId++, type, x, y, size, tick, actor, tag));
            }
        });
        this.territorySystem = new TerritorySystem(regions, random, new TerritorySystem.Host() {
            @Override
            public void emit(GameEvent.Type type, double x, double y, double size, int actor, int tag) {
                events.add(new GameEvent(nextEventId++, type, x, y, size, tick, actor, tag));
            }

            @Override
            public void spawnDefender(Region region, double x, double y, Random rnd) {
                CreatureSpecies species = creatureSystem.pickSpecies(region);
                ThreatClass threat = TerritorySystem.defenderClass(region, rnd);
                int n = species == CreatureSpecies.LUCIOLES ? 3 : 1;
                for (int i = 0; i < n; i++) {
                    creatureSystem.spawn(species, threat, x + i * 30, y + i * 20, 0);
                }
            }
        });
    }

    // ------------------------------------------------------------------------------------------
    // API thread-safe (appelable depuis le clavier / le réseau)
    // ------------------------------------------------------------------------------------------

    /** Ajoute le vaisseau d'un joueur, du modèle donné, près du point de départ (position sûre). */
    public void addShip(int id, String name, int modelId) {
        enqueue(() -> {
            if (ships.containsKey(id)) {
                return;
            }
            int playable = ShipCatalog.isPlayable(modelId) ? modelId : ShipCatalog.FAUCON;
            ShipModel model = ShipCatalog.get(playable);
            ShipState ship = new ShipState(id, name, Math.min(model.level(), GameConfig.MAX_LEVEL), playable, false);
            Vec2 p = findSafePosition(0, 0, 0, GameConfig.SPAWN_RADIUS, id);
            ship.x = p != null ? p.x() : 0;
            ship.y = p != null ? p.y() : 0;
            ship.angle = -Math.PI / 2;
            ship.invulnerableTimer = GameConfig.RESPAWN_INVULNERABILITY;
            ships.put(id, ship);
        });
    }

    /** Retire un vaisseau (déconnexion d'un joueur) sans perturber la boucle. */
    public void removeShip(int id) {
        enqueue(() -> {
            ships.remove(id);
            inputs.remove(id);
            territorySystem.forget(id);
        });
    }

    // ------------------------------------------------------------------------------------------
    // Inventaire et territoires (thread-safe : appliqués au prochain tick)
    // ------------------------------------------------------------------------------------------

    /**
     * Active un objet de l'inventaire pour ce joueur. Le serveur vérifie que le vaisseau est en vie et que l'objet
     * n'est pas en recharge ; en cas de succès, un événement {@code ITEM_USED} est émis (le client décompte alors
     * l'objet de son inventaire).
     */
    public void useItem(int shipId, ItemType item) {
        if (item == null) {
            return;
        }
        enqueue(() -> {
            ShipState ship = ships.get(shipId);
            if (ship == null || ship.bot || !ship.alive || ship.itemCooldowns[item.ordinal()] > 0) {
                return;
            }
            applyItem(ship, item);
            ship.itemCooldowns[item.ordinal()] = item.cooldown;
            events.add(new GameEvent(nextEventId++, GameEvent.Type.ITEM_USED, ship.x, ship.y,
                    item == ItemType.SHOCKWAVE ? GameConfig.SHOCKWAVE_RADIUS : 40, tick, ship.id, item.ordinal()));
        });
    }

    /** Déclare un secteur appartenant déjà à ce joueur (territoire sauvegardé dans son profil). */
    public void registerTerritory(int playerId, int sectorX, int sectorY, int level) {
        enqueue(() -> territorySystem.register(playerId, sectorX, sectorY, level));
    }

    /** Le joueur lance la conquête du secteur où il se trouve (refus éventuel : événement {@code REFUSED}). */
    public void requestCapture(int playerId) {
        enqueue(() -> {
            ShipState ship = ships.get(playerId);
            if (ship == null || ship.bot || !ship.alive) {
                return;
            }
            int refusal = territorySystem.requestCapture(ship);
            if (refusal != 0) {
                events.add(new GameEvent(nextEventId++, GameEvent.Type.REFUSED, ship.x, ship.y, 0, tick,
                        ship.id, refusal));
            }
        });
    }

    /** Enregistre les dernières commandes d'un joueur. */
    public void setInput(int shipId, PlayerInput input) {
        if (input == null) {
            inputs.remove(shipId);
        } else {
            inputs.put(shipId, input);
        }
    }

    /** Modifie le niveau d'un vaisseau (borné à [1, MAX_LEVEL]) ; ses PV sont remis au maximum du nouveau niveau. */
    public void adjustShipLevel(int shipId, int delta) {
        enqueue(() -> {
            ShipState ship = ships.get(shipId);
            if (ship != null) {
                int newLevel = Math.max(1, Math.min(GameConfig.MAX_LEVEL, ship.level + delta));
                ship.setLevel(newLevel);
            }
        });
    }

    /** Planifie une action à exécuter par le thread de simulation au début du prochain tick. */
    public void enqueue(Runnable command) {
        commands.add(command);
    }

    // ------------------------------------------------------------------------------------------
    // Boucle de simulation
    // ------------------------------------------------------------------------------------------

    /** Avance la simulation d'un pas de temps fixe {@code dt} (secondes). */
    public void step(double dt) {
        tick++;
        Runnable command;
        while ((command = commands.poll()) != null) {
            command.run();
        }
        botPilot.drive(ships.values(), asteroids, inputs);
        updateShips(dt);
        manageAsteroids(dt);
        managePirates(dt);
        updateAsteroids(dt);
        updateProjectiles(dt);
        collisions.resolve(ships, asteroids, projectiles, this::addEvent, this::fragment);
        creatureSystem.update(dt, ships, projectiles);
        territorySystem.update(dt, ships);
        dropPickupsFromCreatures();
        removeDestroyedBots();
        updatePickups(dt);
        pruneEvents();
    }

    /** Construit une copie immuable de l'état courant (à appeler depuis le thread de simulation). */
    public GameSnapshot snapshot() {
        List<ShipState> shipCopies = new ArrayList<>();
        for (ShipState s : ships.values()) {
            shipCopies.add(s.copy());
        }
        shipCopies.sort(Comparator.comparingInt(s -> s.id));
        List<AsteroidState> asteroidCopies = new ArrayList<>(asteroids.size());
        for (AsteroidState a : asteroids) {
            asteroidCopies.add(a.copy());
        }
        List<ProjectileState> projectileCopies = new ArrayList<>(projectiles.size());
        for (ProjectileState p : projectiles) {
            projectileCopies.add(p.copy());
        }
        List<CreatureState> creatureCopies = new ArrayList<>(creatureSystem.creatures().size());
        for (CreatureState c : creatureSystem.creatures()) {
            creatureCopies.add(c.copy());
        }
        List<PickupState> pickupCopies = new ArrayList<>(pickups.size());
        for (PickupState p : pickups) {
            pickupCopies.add(p.copy());
        }
        return new GameSnapshot(tick, shipCopies, asteroidCopies, projectileCopies, creatureCopies, pickupCopies,
                territorySystem.snapshot(), new ArrayList<>(events));
    }

    /** Déplace instantanément un vaisseau (tests et démonstration). Appliqué au prochain tick. */
    public void moveShip(int id, double x, double y) {
        enqueue(() -> {
            ShipState ship = ships.get(id);
            if (ship != null) {
                ship.x = x;
                ship.y = y;
                ship.vx = 0;
                ship.vy = 0;
            }
        });
    }

    /**
     * Fait apparaître une créature à la position donnée (tests, démonstration). Appliqué au prochain tick.
     */
    public void spawnCreature(CreatureSpecies species, ThreatClass threat, double x, double y) {
        enqueue(() -> creatureSystem.spawn(species, threat, x, y, 0));
    }

    // ------------------------------------------------------------------------------------------
    // Vaisseaux
    // ------------------------------------------------------------------------------------------

    private void updateShips(double dt) {
        for (ShipState ship : ships.values()) {
            if (!ship.alive) {
                if (!ship.bot) {
                    ship.respawnTimer -= dt;
                    if (ship.respawnTimer <= 0) {
                        respawn(ship);
                    }
                }
                continue;
            }
            ShipModel model = ship.model();
            PlayerInput in = inputs.getOrDefault(ship.id, PlayerInput.NONE);

            ship.invulnerableTimer = Math.max(0, ship.invulnerableTimer - dt);
            ship.fireCooldown = Math.max(0, ship.fireCooldown - dt);
            ship.teleportCooldown = Math.max(0, ship.teleportCooldown - dt);
            if (!ship.bot) {
                updateEffects(ship, dt);
            }
            double boost = ship.afterburnerTimer > 0 ? GameConfig.AFTERBURNER_FACTOR : 1.0;

            // Rotation
            double turn = 0;
            if (in.rotateLeft()) {
                turn -= 1;
            }
            if (in.rotateRight()) {
                turn += 1;
            }
            ship.angle = wrapAngle(ship.angle + turn * model.rotationSpeed() * dt);

            // Propulsion dans l'axe du vaisseau : vx += cos(angle) * poussée * dt
            ship.thrusting = in.thrust();
            if (ship.thrusting) {
                ship.vx += Math.cos(ship.angle) * model.thrust() * boost * dt;
                ship.vy += Math.sin(ship.angle) * model.thrust() * boost * dt;
            }

            // Inertie avec légère traînée (plus forte si on freine), puis limitation de vitesse
            double drag = GameConfig.DRAG + (in.brake() ? GameConfig.BRAKE_DRAG : 0);
            double damping = Math.exp(-drag * dt);
            ship.vx *= damping;
            ship.vy *= damping;
            double speed = Math.hypot(ship.vx, ship.vy);
            if (speed > model.maxSpeed() * boost) {
                double k = model.maxSpeed() * boost / speed;
                ship.vx *= k;
                ship.vy *= k;
            }

            // Déplacement libre : le monde est continu, aucun rebouclage
            ship.x += ship.vx * dt;
            ship.y += ship.vy * dt;

            if (in.fire() && ship.fireCooldown <= 0) {
                fire(ship, model);
            }
            if (in.teleport() && ship.teleportCooldown <= 0 && model.teleportCooldown() > 0) {
                teleport(ship, model);
            }
        }
    }

    /** Tire un projectile par canon, dans l'axe du vaisseau. */
    private void fire(ShipState ship, ShipModel model) {
        double dirX = Math.cos(ship.angle);
        double dirY = Math.sin(ship.angle);
        double perpX = -dirY;
        double perpY = dirX;
        double muzzle = model.radius() + GameConfig.PROJECTILE_RADIUS + 1;
        double spread = model.radius() * 0.55;
        int guns = Math.max(1, Math.min(3, model.guns()));
        for (int g = 0; g < guns; g++) {
            double offset = guns == 1 ? 0 : (g - (guns - 1) / 2.0) * (2 * spread / (guns - 1));
            projectiles.add(new ProjectileState(
                    nextEntityId++,
                    ship.id,
                    ship.x + dirX * muzzle + perpX * offset,
                    ship.y + dirY * muzzle + perpY * offset,
                    ship.vx + dirX * model.projectileSpeed(),
                    ship.vy + dirY * model.projectileSpeed(),
                    GameConfig.PROJECTILE_RADIUS,
                    GameConfig.PROJECTILE_LIFE,
                    ship.overdriveTimer > 0
                            ? (int) Math.round(model.projectileDamage() * GameConfig.OVERDRIVE_DAMAGE)
                            : model.projectileDamage(),
                    ship.bot));
        }
        ship.fireCooldown = model.fireCooldown() / (ship.overdriveTimer > 0 ? GameConfig.OVERDRIVE_FIRE_RATE : 1.0);
    }

    /**
     * Téléportation : saut instantané vers une position dégagée à quelques centaines de pixels (jamais sur un
     * rocher). Si aucune position sûre n'est trouvée, rien ne se passe et la recharge n'est pas consommée.
     */
    private void teleport(ShipState ship, ShipModel model) {
        Vec2 target = findSafePosition(ship.x, ship.y, GameConfig.TELEPORT_MIN_JUMP, GameConfig.TELEPORT_MAX_JUMP, ship.id);
        if (target == null) {
            return;
        }
        addEvent(GameEvent.Type.TELEPORT, ship.x, ship.y, model.radius() * 2);
        ship.x = target.x();
        ship.y = target.y();
        addEvent(GameEvent.Type.TELEPORT, ship.x, ship.y, model.radius() * 2);
        ship.teleportCooldown = model.teleportCooldown();
    }

    /** Réapparition près du lieu de destruction (le joueur ne perd pas sa progression dans le monde). */
    private void respawn(ShipState ship) {
        Vec2 p = findSafePosition(ship.x, ship.y, 0, 500, ship.id);
        if (p == null) {
            p = findSafePosition(ship.x, ship.y, 500, 1500, ship.id);
        }
        if (p != null) {
            ship.x = p.x();
            ship.y = p.y();
        }
        ship.vx = 0;
        ship.vy = 0;
        ship.hp = ship.maxHp;
        ship.alive = true;
        ship.thrusting = false;
        ship.invulnerableTimer = GameConfig.RESPAWN_INVULNERABILITY;
        ship.fireCooldown = 0;
        ship.teleportCooldown = 0;
    }

    /**
     * Cherche une position aléatoire dans l'anneau [minR, maxR] autour de (cx, cy), éloignée de tous les rochers
     * et des autres vaisseaux vivants.
     *
     * @return la position, ou {@code null} si aucune n'a été trouvée après plusieurs essais
     */
    private Vec2 findSafePosition(double cx, double cy, double minR, double maxR, int shipId) {
        for (int attempt = 0; attempt < GameConfig.SAFE_POSITION_ATTEMPTS; attempt++) {
            double a = range(0, TWO_PI);
            double r = range(minR, maxR);
            double x = cx + Math.cos(a) * r;
            double y = cy + Math.sin(a) * r;
            if (isPositionSafe(x, y, shipId)) {
                return new Vec2(x, y);
            }
        }
        return null;
    }

    private boolean isPositionSafe(double x, double y, int shipId) {
        double shipRadius = 20;
        for (AsteroidState a : asteroids) {
            double min = a.radius + shipRadius + GameConfig.TELEPORT_SAFE_MARGIN;
            if (distanceSquared(x, y, a.x, a.y) <= min * min) {
                return false;
            }
        }
        double minShipDistance = shipRadius * 5;
        for (ShipState other : ships.values()) {
            if (other.id != shipId && other.alive
                    && distanceSquared(x, y, other.x, other.y) <= minShipDistance * minShipDistance) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------
    // Rochers : apparition autour des joueurs selon la région, défilement, disparition
    // ------------------------------------------------------------------------------------------

    private void manageAsteroids(double dt) {
        rockTimer -= dt;
        if (rockTimer > 0) {
            return;
        }
        rockTimer = GameConfig.ROCK_CHECK_INTERVAL;
        double countR2 = GameConfig.ROCK_COUNT_RADIUS * GameConfig.ROCK_COUNT_RADIUS;
        for (ShipState ship : ships.values()) {
            if (ship.bot) {
                continue;
            }
            Region region = regions.regionAt(ship.x, ship.y);
            double density = region.density();
            TerritoryState own = territorySystem.ownedAt(ship.id, ship.x, ship.y);
            if (own != null) {
                density *= 1.0 - 0.12 * own.level; // un territoire amélioré est mieux dégagé
            }
            int target = (int) Math.round(GameConfig.ROCKS_PER_PLAYER * density);
            int count = 0;
            for (AsteroidState a : asteroids) {
                if (distanceSquared(a.x, a.y, ship.x, ship.y) <= countR2) {
                    count++;
                }
            }
            int toSpawn = Math.min(2, target - count);
            for (int i = 0; i < toSpawn; i++) {
                spawnRockNear(ship);
            }
        }
    }

    /**
     * Fait apparaître un rocher hors de l'écran du joueur, de préférence devant lui, lancé pour traverser sa zone :
     * c'est le « défilement » des rochers dans un monde sans bords.
     */
    private void spawnRockNear(ShipState ship) {
        double speedNow = Math.hypot(ship.vx, ship.vy);
        double heading = speedNow > 60 && random.nextDouble() < 0.6
                ? Math.atan2(ship.vy, ship.vx) + range(-0.9, 0.9)
                : range(0, TWO_PI);
        double dist = range(GameConfig.ROCK_SPAWN_MIN_DIST, GameConfig.ROCK_SPAWN_MAX_DIST);
        double x = ship.x + Math.cos(heading) * dist;
        double y = ship.y + Math.sin(heading) * dist;
        for (ShipState other : ships.values()) {
            if (!other.bot && distanceSquared(x, y, other.x, other.y) < 700 * 700) {
                return; // trop près de l'écran d'un autre joueur : il apparaîtrait sous ses yeux
            }
        }
        Region region = regions.regionAt(x, y);
        double radius = range(GameConfig.ASTEROID_MIN_RADIUS, GameConfig.ASTEROID_MAX_RADIUS) * region.sizeFactor();
        // Cible : un point autour de la position future du joueur, pour que le rocher traverse sa zone.
        double tx = ship.x + ship.vx * 1.5 + range(-450, 450);
        double ty = ship.y + ship.vy * 1.5 + range(-450, 450);
        double len = Math.max(1e-6, Math.hypot(tx - x, ty - y));
        double speed = range(GameConfig.ASTEROID_MIN_SPEED, GameConfig.ASTEROID_MAX_SPEED) * region.speedFactor();
        asteroids.add(new AsteroidState(nextEntityId++, x, y, (tx - x) / len * speed, (ty - y) / len * speed, radius,
                DamageRules.rockDamageForRadius(radius, region.damageFactor()),
                range(0, TWO_PI), range(-1.2, 1.2), random.nextLong()));
    }

    /** Éclatement d'un rocher touché par un tir : deux fragments plus petits s'écartent, ou de la poussière. */
    private List<AsteroidState> fragment(AsteroidState a, ProjectileState hitBy) {
        List<AsteroidState> parts = new ArrayList<>(2);
        if (a.radius < GameConfig.ASTEROID_SPLIT_RADIUS) {
            return parts;
        }
        double len = Math.max(1e-6, Math.hypot(hitBy.vx, hitBy.vy));
        double px = -hitBy.vy / len;
        double py = hitBy.vx / len;
        double r = a.radius * 0.6;
        int damage = Math.max(1, (int) Math.round(a.damage * 0.6));
        for (int side = -1; side <= 1; side += 2) {
            double kick = range(45, 95);
            parts.add(new AsteroidState(nextEntityId++,
                    a.x + px * side * r * 0.9, a.y + py * side * r * 0.9,
                    a.vx + px * side * kick + hitBy.vx / len * 20, a.vy + py * side * kick + hitBy.vy / len * 20,
                    r, damage, range(0, TWO_PI), range(-2.0, 2.0), random.nextLong()));
        }
        return parts;
    }

    private void updateAsteroids(double dt) {
        Iterator<AsteroidState> it = asteroids.iterator();
        while (it.hasNext()) {
            AsteroidState a = it.next();
            a.x += a.vx * dt;
            a.y += a.vy * dt;
            a.angle = wrapAngle(a.angle + a.angularVelocity * dt);
            if (isFarFromPlayers(a.x, a.y, GameConfig.DESPAWN_DISTANCE)) {
                it.remove();
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Pirates
    // ------------------------------------------------------------------------------------------

    private void managePirates(double dt) {
        pirateTimer -= dt;
        if (pirateTimer > 0) {
            return;
        }
        pirateTimer = GameConfig.PIRATE_CHECK_INTERVAL;

        // Disparition des pirates semés loin derrière
        for (ShipState s : ships.values()) {
            if (s.bot && isFarFromPlayers(s.x, s.y, GameConfig.DESPAWN_DISTANCE + 400)) {
                ships.remove(s.id);
                inputs.remove(s.id);
            }
        }

        int total = 0;
        for (ShipState s : ships.values()) {
            if (s.bot) {
                total++;
            }
        }
        for (ShipState player : new ArrayList<>(ships.values())) {
            if (player.bot || !player.alive || total >= GameConfig.MAX_PIRATES_TOTAL) {
                continue;
            }
            Region region = regions.regionAt(player.x, player.y);
            if (region.pirates() <= 0) {
                continue;
            }
            int near = 0;
            for (ShipState s : ships.values()) {
                if (s.bot && distanceSquared(s.x, s.y, player.x, player.y) < 2000.0 * 2000.0) {
                    near++;
                }
            }
            if (near < region.pirates()) {
                Vec2 p = findSafePosition(player.x, player.y, GameConfig.PIRATE_SPAWN_DIST - 100,
                        GameConfig.PIRATE_SPAWN_DIST + 150, -1);
                if (p != null) {
                    int id = nextBotId++;
                    ShipState bot = new ShipState(id, "Pirate", region.difficulty(), ShipCatalog.PIRATE, true);
                    bot.x = p.x();
                    bot.y = p.y();
                    bot.angle = Math.atan2(player.y - p.y(), player.x - p.x());
                    ships.put(id, bot);
                    total++;
                }
            }
        }
    }

    private void removeDestroyedBots() {
        for (ShipState s : ships.values()) {
            if (s.bot && !s.alive) {
                ships.remove(s.id);
                inputs.remove(s.id);
                if (random.nextDouble() < GameConfig.PIRATE_HEAL_DROP_CHANCE) {
                    pickups.add(new PickupState(nextEntityId++, s.x, s.y, 20, GameConfig.PICKUP_LIFE));
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Soins, objets et territoire
    // ------------------------------------------------------------------------------------------

    /**
     * Effets en cours sur un vaisseau de joueur : durées des objets, régénération (naturelle après quelques
     * secondes sans dégâts, renforcée dans son territoire et par les nanorobots) et drones de défense.
     */
    private void updateEffects(ShipState ship, double dt) {
        ship.shieldTimer = Math.max(0, ship.shieldTimer - dt);
        ship.overdriveTimer = Math.max(0, ship.overdriveTimer - dt);
        ship.afterburnerTimer = Math.max(0, ship.afterburnerTimer - dt);
        ship.nanoTimer = Math.max(0, ship.nanoTimer - dt);
        for (int i = 0; i < ship.itemCooldowns.length; i++) {
            ship.itemCooldowns[i] = Math.max(0, ship.itemCooldowns[i] - dt);
        }
        ship.calmTime += dt;

        TerritoryState own = territorySystem.ownedAt(ship.id, ship.x, ship.y);
        double rate = 0; // fraction des PV max par seconde
        if (ship.calmTime >= GameConfig.REGEN_DELAY) {
            rate += GameConfig.REGEN_RATE;
        }
        if (own != null) {
            rate += GameConfig.TERRITORY_REGEN_PER_LEVEL * own.level;
        }
        if (ship.nanoTimer > 0) {
            rate += GameConfig.NANO_REGEN_RATE;
        }
        if (rate > 0 && ship.hp < ship.maxHp) {
            ship.regenAccumulator += ship.maxHp * rate * dt;
            int gain = (int) ship.regenAccumulator;
            if (gain > 0) {
                ship.hp = Math.min(ship.maxHp, ship.hp + gain);
                ship.regenAccumulator -= gain;
            }
        } else {
            ship.regenAccumulator = 0;
        }

        // Drones de défense du territoire (niveau 3 et plus) : tirent sur les pirates et créatures proches
        if (own != null && own.level >= 3) {
            ship.droneTimer -= dt;
            if (ship.droneTimer <= 0) {
                double tx = Double.NaN;
                double ty = Double.NaN;
                double best = GameConfig.DRONE_RANGE * GameConfig.DRONE_RANGE;
                for (ShipState other : ships.values()) {
                    double d2 = distanceSquared(other.x, other.y, ship.x, ship.y);
                    if (other.bot && other.alive && d2 < best) {
                        best = d2;
                        tx = other.x;
                        ty = other.y;
                    }
                }
                CreatureState c = creatureSystem.nearest(ship.x, ship.y, Math.sqrt(best));
                if (c != null) {
                    tx = c.x;
                    ty = c.y;
                }
                if (!Double.isNaN(tx)) {
                    double a = Math.atan2(ty - ship.y, tx - ship.x);
                    double speed = 700;
                    projectiles.add(new ProjectileState(nextEntityId++, ship.id,
                            ship.x + Math.cos(a) * 30, ship.y + Math.sin(a) * 30,
                            Math.cos(a) * speed, Math.sin(a) * speed, GameConfig.PROJECTILE_RADIUS,
                            GameConfig.PROJECTILE_LIFE, 8 + 4 * own.level, false));
                    ship.droneTimer = Math.max(0.6, 1.6 - 0.3 * (own.level - 3));
                }
            }
        }
    }

    private void applyItem(ShipState ship, ItemType item) {
        switch (item) {
            case REPAIR_KIT -> ship.hp = Math.min(ship.maxHp, ship.hp + ship.maxHp / 2);
            case SHIELD -> ship.shieldTimer = item.duration;
            case OVERDRIVE -> ship.overdriveTimer = item.duration;
            case AFTERBURNER -> ship.afterburnerTimer = item.duration;
            case NANO_REPAIR -> ship.nanoTimer = item.duration;
            case SHOCKWAVE -> shockwave(ship);
            default -> {
            }
        }
    }

    /** Onde de choc : fait éclater les rochers proches, blesse et repousse pirates, créatures et autres joueurs. */
    private void shockwave(ShipState ship) {
        double radius = GameConfig.SHOCKWAVE_RADIUS;
        Iterator<AsteroidState> it = asteroids.iterator();
        while (it.hasNext()) {
            AsteroidState a = it.next();
            if (distanceSquared(a.x, a.y, ship.x, ship.y) <= (radius + a.radius) * (radius + a.radius)) {
                it.remove();
                ship.score += DamageRules.scoreForAsteroid(a);
                ship.rocks++;
                addEvent(GameEvent.Type.ASTEROID_BURST, a.x, a.y, a.radius);
            }
        }
        for (ShipState other : ships.values()) {
            if (other.id == ship.id || !other.alive) {
                continue;
            }
            double dx = other.x - ship.x;
            double dy = other.y - ship.y;
            double d = Math.hypot(dx, dy);
            if (d <= radius) {
                double k = d > 1e-6 ? 1 / d : 0;
                other.vx += dx * k * 380;
                other.vy += dy * k * 380;
                if (other.invulnerableTimer <= 0) {
                    CollisionSystem.applyDamage(other,
                            DamageRules.damageToShip(GameConfig.SHOCKWAVE_DAMAGE, other.level), ship, this::addEvent);
                }
            }
        }
        creatureSystem.damageArea(ship.x, ship.y, radius, GameConfig.SHOCKWAVE_DAMAGE * 2, ship);
    }

    /** Orbes de soin : certaines créatures abattues en laissent un (plus souvent les grosses). */
    private void dropPickupsFromCreatures() {
        for (GameEvent e : events) {
            if (e.tick() == tick && e.type() == GameEvent.Type.CREATURE_KILLED
                    && random.nextDouble() < 0.2 + 0.1 * e.tag()) {
                pickups.add(new PickupState(nextEntityId++, e.x(), e.y(), 15 + 5 * Math.min(4, e.tag()),
                        GameConfig.PICKUP_LIFE));
            }
        }
    }

    private void updatePickups(double dt) {
        Iterator<PickupState> it = pickups.iterator();
        while (it.hasNext()) {
            PickupState p = it.next();
            p.life -= dt;
            if (p.life <= 0) {
                it.remove();
                continue;
            }
            for (ShipState s : ships.values()) {
                double r = s.model().radius() + GameConfig.PICKUP_RADIUS;
                if (!s.bot && s.alive && s.hp < s.maxHp && distanceSquared(p.x, p.y, s.x, s.y) <= r * r) {
                    int before = s.hp;
                    s.hp = Math.min(s.maxHp, s.hp + (int) Math.round(s.maxHp * p.heal / 100.0));
                    events.add(new GameEvent(nextEventId++, GameEvent.Type.HEAL_PICKED, p.x, p.y, 30, tick, s.id,
                            s.hp - before));
                    it.remove();
                    break;
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Projectiles
    // ------------------------------------------------------------------------------------------

    private void updateProjectiles(double dt) {
        Iterator<ProjectileState> it = projectiles.iterator();
        while (it.hasNext()) {
            ProjectileState p = it.next();
            p.remainingLife -= dt;
            if (p.remainingLife <= 0) {
                it.remove();
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
        }
    }

    // ------------------------------------------------------------------------------------------
    // Utilitaires
    // ------------------------------------------------------------------------------------------

    /** Vrai si aucun vaisseau de joueur n'est à moins de {@code distance} du point. */
    private boolean isFarFromPlayers(double x, double y, double distance) {
        double d2 = distance * distance;
        for (ShipState s : ships.values()) {
            if (!s.bot && distanceSquared(x, y, s.x, s.y) <= d2) {
                return false;
            }
        }
        return true;
    }

    private void addEvent(GameEvent.Type type, double x, double y, double size) {
        events.add(new GameEvent(nextEventId++, type, x, y, size, tick));
    }

    private void pruneEvents() {
        events.removeIf(e -> tick - e.tick() > GameConfig.EVENT_RETENTION_TICKS);
    }

    private double range(double min, double max) {
        return min + random.nextDouble() * (max - min);
    }

    private static double distanceSquared(double x1, double y1, double x2, double y2) {
        double dx = x1 - x2;
        double dy = y1 - y2;
        return dx * dx + dy * dy;
    }

    private static double wrapAngle(double value) {
        double v = value % TWO_PI;
        return v < 0 ? v + TWO_PI : v;
    }
}
