package com.spacegame.network;

import com.spacegame.model.AsteroidState;
import com.spacegame.model.CreatureSpecies;
import com.spacegame.model.CreatureState;
import com.spacegame.model.GameEvent;
import com.spacegame.model.GameSnapshot;
import com.spacegame.model.PickupState;
import com.spacegame.model.PlayerInput;
import com.spacegame.model.ProjectileState;
import com.spacegame.model.ShipState;
import com.spacegame.model.TerritoryState;
import com.spacegame.model.ThreatClass;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/**
 * Encodage binaire compact des paquets UDP (big-endian, via {@link ByteBuffer}).
 * <p>
 * Pas de sérialisation Java : plus compact, plus rapide, et sans risque de désérialiser des données
 * arbitraires venues du réseau. Tout paquet mal formé est simplement ignoré ({@code null}).
 *
 * <pre>
 * INPUT    (client -> serveur, 18 octets) : type=1 | playerId int | token long | seq int | flags byte
 * SNAPSHOT (serveur -> client)            : type=2 | seq int | tick int |
 *                                           nbVaisseaux short | nbRochers short | nbProjectiles short |
 *                                           nbCréatures short | nbOrbes short | nbTerritoires short | nbEvents short |
 *                                           vaisseaux (55 o) | rochers (38 o) | projectiles (26 o) | créatures (39 o) |
 *                                           orbes de soin (13 o) | territoires (29 o) | événements (29 o)
 * </pre>
 * Le snapshot est filtré par zone d'intérêt autour du vaisseau du destinataire
 * ({@link NetworkConfig#INTEREST_RADIUS}).
 */
public final class PacketCodec {

    public static final byte TYPE_INPUT = 1;
    public static final byte TYPE_SNAPSHOT = 2;

    private static final int INPUT_SIZE = 18;
    private static final int HEADER_SIZE = 23;
    private static final int SHIP_SIZE = 55;
    private static final int ASTEROID_SIZE = 38;
    private static final int PROJECTILE_SIZE = 26;
    private static final int CREATURE_SIZE = 39;
    private static final int PICKUP_SIZE = 13;
    private static final int TERRITORY_SIZE = 29;
    private static final int EVENT_SIZE = 29;

    private static final int FLAG_LEFT = 1;
    private static final int FLAG_RIGHT = 2;
    private static final int FLAG_THRUST = 4;
    private static final int FLAG_FIRE = 8;
    private static final int FLAG_TELEPORT = 16;
    private static final int FLAG_BRAKE = 32;

    private static final int SHIP_ALIVE = 1;
    private static final int SHIP_THRUSTING = 2;
    private static final int SHIP_BOT = 4;
    private static final int SHIP_SHIELD = 8;
    private static final int SHIP_OVERDRIVE = 16;
    private static final int SHIP_AFTERBURNER = 32;
    private static final int SHIP_NANO = 64;

    private PacketCodec() {
    }

    public record InputPacket(int playerId, long token, int seq, PlayerInput input) {
    }

    public record SnapshotPacket(int seq, GameSnapshot snapshot) {
    }

    // ------------------------------------------------------------------------------------------
    // Inputs
    // ------------------------------------------------------------------------------------------

    public static byte[] encodeInput(int playerId, long token, int seq, PlayerInput in) {
        int flags = (in.rotateLeft() ? FLAG_LEFT : 0)
                | (in.rotateRight() ? FLAG_RIGHT : 0)
                | (in.thrust() ? FLAG_THRUST : 0)
                | (in.fire() ? FLAG_FIRE : 0)
                | (in.teleport() ? FLAG_TELEPORT : 0)
                | (in.brake() ? FLAG_BRAKE : 0);
        ByteBuffer b = ByteBuffer.allocate(INPUT_SIZE);
        b.put(TYPE_INPUT).putInt(playerId).putLong(token).putInt(seq).put((byte) flags);
        return b.array();
    }

    /** @return le paquet décodé, ou {@code null} s'il est invalide */
    public static InputPacket decodeInput(byte[] data, int length) {
        if (length < INPUT_SIZE || data[0] != TYPE_INPUT) {
            return null;
        }
        ByteBuffer b = ByteBuffer.wrap(data, 0, length);
        b.get();
        int playerId = b.getInt();
        long token = b.getLong();
        int seq = b.getInt();
        int f = b.get() & 0xFF;
        PlayerInput input = new PlayerInput((f & FLAG_LEFT) != 0, (f & FLAG_RIGHT) != 0,
                (f & FLAG_THRUST) != 0, (f & FLAG_BRAKE) != 0, (f & FLAG_FIRE) != 0, (f & FLAG_TELEPORT) != 0);
        return new InputPacket(playerId, token, seq, input);
    }

    // ------------------------------------------------------------------------------------------
    // Snapshots
    // ------------------------------------------------------------------------------------------

    /** Encode le snapshot complet (aucun filtrage). */
    public static byte[] encodeSnapshot(int seq, GameSnapshot snap) {
        return encodeSnapshot(seq, snap, Double.NaN, Double.NaN);
    }

    /**
     * Encode le snapshot pour un destinataire situé en (cx, cy) : seuls les rochers, projectiles, pirates et
     * événements proches sont inclus. Avec des coordonnées NaN, tout est envoyé.
     */
    public static byte[] encodeSnapshot(int seq, GameSnapshot snap, double cx, double cy) {
        boolean filter = !Double.isNaN(cx) && !Double.isNaN(cy);
        double r2 = NetworkConfig.INTEREST_RADIUS * NetworkConfig.INTEREST_RADIUS;

        List<ShipState> ships = new ArrayList<>();
        for (ShipState s : snap.ships()) {
            if (!s.bot || !filter || near(s.x, s.y, cx, cy, r2)) {
                ships.add(s);
            }
        }
        List<AsteroidState> asteroids = new ArrayList<>();
        for (AsteroidState a : snap.asteroids()) {
            if (!filter || near(a.x, a.y, cx, cy, r2)) {
                asteroids.add(a);
            }
        }
        List<ProjectileState> projectiles = new ArrayList<>();
        for (ProjectileState p : snap.projectiles()) {
            if (!filter || near(p.x, p.y, cx, cy, r2)) {
                projectiles.add(p);
            }
        }
        List<CreatureState> creatures = new ArrayList<>();
        for (CreatureState c : snap.creatures()) {
            if (!filter || near(c.x, c.y, cx, cy, r2)) {
                creatures.add(c);
            }
        }
        List<PickupState> pickups = new ArrayList<>();
        for (PickupState p : snap.pickups()) {
            if (!filter || near(p.x, p.y, cx, cy, r2)) {
                pickups.add(p);
            }
        }
        // Les territoires sont envoyés en entier (peu nombreux) : chacun voit la carte des empires.
        List<TerritoryState> territories = snap.territories().size() > 400
                ? snap.territories().subList(0, 400) : snap.territories();
        List<GameEvent> events = new ArrayList<>();
        for (GameEvent e : snap.events()) {
            if (snap.tick() - e.tick() < NetworkConfig.EVENT_REDUNDANCY_TICKS
                    && (!filter || near(e.x(), e.y(), cx, cy, r2))) {
                events.add(e);
            }
        }

        int size = HEADER_SIZE + ships.size() * SHIP_SIZE + asteroids.size() * ASTEROID_SIZE
                + projectiles.size() * PROJECTILE_SIZE + creatures.size() * CREATURE_SIZE
                + pickups.size() * PICKUP_SIZE + territories.size() * TERRITORY_SIZE + events.size() * EVENT_SIZE;
        ByteBuffer b = ByteBuffer.allocate(size);

        b.put(TYPE_SNAPSHOT).putInt(seq).putInt((int) snap.tick());
        b.putShort((short) ships.size());
        b.putShort((short) asteroids.size());
        b.putShort((short) projectiles.size());
        b.putShort((short) creatures.size());
        b.putShort((short) pickups.size());
        b.putShort((short) territories.size());
        b.putShort((short) events.size());

        for (ShipState s : ships) {
            b.putInt(s.id).put((byte) s.modelId);
            b.putFloat((float) s.x).putFloat((float) s.y).putFloat((float) s.vx).putFloat((float) s.vy);
            b.putFloat((float) s.angle);
            b.put((byte) s.level).putShort((short) s.hp).putShort((short) s.maxHp).putInt(s.score);
            b.putShort((short) s.kills).putShort((short) s.pirates).putShort((short) s.deaths).putShort((short) s.rocks);
            b.putFloat((float) s.invulnerableTimer).putFloat((float) s.teleportCooldown)
                    .putFloat((float) s.respawnTimer);
            b.put((byte) ((s.alive ? SHIP_ALIVE : 0) | (s.thrusting ? SHIP_THRUSTING : 0) | (s.bot ? SHIP_BOT : 0)
                    | (s.shieldTimer > 0 ? SHIP_SHIELD : 0) | (s.overdriveTimer > 0 ? SHIP_OVERDRIVE : 0)
                    | (s.afterburnerTimer > 0 ? SHIP_AFTERBURNER : 0) | (s.nanoTimer > 0 ? SHIP_NANO : 0)));
        }
        for (AsteroidState a : asteroids) {
            b.putInt(a.id);
            b.putFloat((float) a.x).putFloat((float) a.y).putFloat((float) a.vx).putFloat((float) a.vy);
            b.putFloat((float) a.radius).putShort((short) a.damage);
            b.putFloat((float) a.angle).putFloat((float) a.angularVelocity).putInt((int) a.shapeSeed);
        }
        for (ProjectileState p : projectiles) {
            b.putInt(p.id).putInt(p.ownerId);
            b.putFloat((float) p.x).putFloat((float) p.y).putFloat((float) p.vx).putFloat((float) p.vy);
            b.put((byte) Math.round(p.radius)).put((byte) (p.hostile ? 1 : 0));
        }
        for (CreatureState c : creatures) {
            b.putInt(c.id).put((byte) c.species.ordinal()).put((byte) c.threat.ordinal());
            b.putFloat((float) c.x).putFloat((float) c.y).putFloat((float) c.vx).putFloat((float) c.vy);
            b.putFloat((float) c.angle);
            b.putShort((short) Math.min(0xFFFF, Math.max(0, c.hp))).putShort((short) Math.min(0xFFFF, c.maxHp));
            b.putFloat((float) c.radius).put((byte) c.phase).putInt(c.bountyId);
        }
        for (PickupState p : pickups) {
            b.putInt(p.id).putFloat((float) p.x).putFloat((float) p.y).put((byte) p.heal);
        }
        for (TerritoryState t : territories) {
            b.putInt(t.sectorX).putInt(t.sectorY).putInt(t.ownerId).put((byte) t.level).putInt(t.capturerId);
            b.putFloat((float) t.captureProgress).putFloat((float) t.beaconX).putFloat((float) t.beaconY);
        }
        for (GameEvent e : events) {
            b.putInt((int) e.id()).put((byte) e.type().ordinal());
            b.putFloat((float) e.x()).putFloat((float) e.y()).putFloat((float) e.size());
            b.putInt((int) e.tick()).putInt(e.actor()).putInt(e.tag());
        }
        return b.array();
    }

    private static boolean near(double x, double y, double cx, double cy, double r2) {
        double dx = x - cx;
        double dy = y - cy;
        return dx * dx + dy * dy <= r2;
    }

    /**
     * @param names fournit le nom d'un joueur à partir de son id (le nom voyage par TCP, pas dans chaque snapshot)
     * @return le snapshot décodé, ou {@code null} si le paquet est invalide
     */
    public static SnapshotPacket decodeSnapshot(byte[] data, int length, IntFunction<String> names) {
        if (length < HEADER_SIZE || data[0] != TYPE_SNAPSHOT) {
            return null;
        }
        ByteBuffer b = ByteBuffer.wrap(data, 0, length);
        b.get();
        int seq = b.getInt();
        long tick = b.getInt() & 0xFFFFFFFFL;
        int nShips = b.getShort() & 0xFFFF;
        int nAsteroids = b.getShort() & 0xFFFF;
        int nProjectiles = b.getShort() & 0xFFFF;
        int nCreatures = b.getShort() & 0xFFFF;
        int nPickups = b.getShort() & 0xFFFF;
        int nTerritories = b.getShort() & 0xFFFF;
        int nEvents = b.getShort() & 0xFFFF;

        long expected = (long) HEADER_SIZE + (long) nShips * SHIP_SIZE + (long) nAsteroids * ASTEROID_SIZE
                + (long) nProjectiles * PROJECTILE_SIZE + (long) nCreatures * CREATURE_SIZE
                + (long) nPickups * PICKUP_SIZE + (long) nTerritories * TERRITORY_SIZE + (long) nEvents * EVENT_SIZE;
        if (expected > length) {
            return null; // paquet tronqué ou corrompu
        }

        List<ShipState> ships = new ArrayList<>(nShips);
        for (int i = 0; i < nShips; i++) {
            int id = b.getInt();
            int modelId = b.get() & 0xFF;
            double x = b.getFloat();
            double y = b.getFloat();
            double vx = b.getFloat();
            double vy = b.getFloat();
            double angle = b.getFloat();
            int level = b.get() & 0xFF;
            int hp = b.getShort();
            int maxHp = b.getShort();
            int score = b.getInt();
            int kills = b.getShort() & 0xFFFF;
            int pirates = b.getShort() & 0xFFFF;
            int deaths = b.getShort() & 0xFFFF;
            int rocks = b.getShort() & 0xFFFF;
            double invulnerable = b.getFloat();
            double teleportCd = b.getFloat();
            double respawn = b.getFloat();
            int flags = b.get() & 0xFF;
            boolean bot = (flags & SHIP_BOT) != 0;

            ShipState s = new ShipState(id, bot ? "Pirate" : names.apply(id), level, modelId, bot);
            s.x = x;
            s.y = y;
            s.vx = vx;
            s.vy = vy;
            s.angle = angle;
            s.hp = hp;
            s.maxHp = maxHp;
            s.score = score;
            s.kills = kills;
            s.pirates = pirates;
            s.deaths = deaths;
            s.rocks = rocks;
            s.invulnerableTimer = invulnerable;
            s.teleportCooldown = teleportCd;
            s.respawnTimer = respawn;
            s.alive = (flags & SHIP_ALIVE) != 0;
            s.thrusting = (flags & SHIP_THRUSTING) != 0;
            // Seul l'état actif est transmis : une valeur positive suffit à l'affichage.
            s.shieldTimer = (flags & SHIP_SHIELD) != 0 ? 1 : 0;
            s.overdriveTimer = (flags & SHIP_OVERDRIVE) != 0 ? 1 : 0;
            s.afterburnerTimer = (flags & SHIP_AFTERBURNER) != 0 ? 1 : 0;
            s.nanoTimer = (flags & SHIP_NANO) != 0 ? 1 : 0;
            ships.add(s);
        }

        List<AsteroidState> asteroids = new ArrayList<>(nAsteroids);
        for (int i = 0; i < nAsteroids; i++) {
            int id = b.getInt();
            double x = b.getFloat();
            double y = b.getFloat();
            double vx = b.getFloat();
            double vy = b.getFloat();
            double radius = b.getFloat();
            int damage = b.getShort() & 0xFFFF;
            double angle = b.getFloat();
            double angularVelocity = b.getFloat();
            long seed = b.getInt();
            asteroids.add(new AsteroidState(id, x, y, vx, vy, radius, damage, angle, angularVelocity, seed));
        }

        List<ProjectileState> projectiles = new ArrayList<>(nProjectiles);
        for (int i = 0; i < nProjectiles; i++) {
            int id = b.getInt();
            int owner = b.getInt();
            double x = b.getFloat();
            double y = b.getFloat();
            double vx = b.getFloat();
            double vy = b.getFloat();
            double radius = b.get() & 0xFF;
            boolean hostile = b.get() != 0;
            projectiles.add(new ProjectileState(id, owner, x, y, vx, vy, radius, 0, 0, hostile));
        }

        List<CreatureState> creatures = new ArrayList<>(nCreatures);
        for (int i = 0; i < nCreatures; i++) {
            int id = b.getInt();
            CreatureSpecies species = CreatureSpecies.of(b.get() & 0xFF);
            ThreatClass threat = ThreatClass.of(b.get() & 0xFF);
            double x = b.getFloat();
            double y = b.getFloat();
            double vx = b.getFloat();
            double vy = b.getFloat();
            double angle = b.getFloat();
            int hp = b.getShort() & 0xFFFF;
            int maxHp = b.getShort() & 0xFFFF;
            double radius = b.getFloat();
            int phase = b.get();
            int bountyId = b.getInt();
            CreatureState c = new CreatureState(id, species, threat, x, y, hp, maxHp, radius, bountyId);
            c.vx = vx;
            c.vy = vy;
            c.angle = angle;
            c.phase = phase;
            creatures.add(c);
        }

        List<PickupState> pickups = new ArrayList<>(nPickups);
        for (int i = 0; i < nPickups; i++) {
            int id = b.getInt();
            double x = b.getFloat();
            double y = b.getFloat();
            int heal = b.get() & 0xFF;
            pickups.add(new PickupState(id, x, y, heal, 1));
        }
        List<TerritoryState> territories = new ArrayList<>(nTerritories);
        for (int i = 0; i < nTerritories; i++) {
            TerritoryState t = new TerritoryState(b.getInt(), b.getInt(), b.getInt(), b.get() & 0xFF);
            t.capturerId = b.getInt();
            t.captureProgress = b.getFloat();
            t.beaconX = b.getFloat();
            t.beaconY = b.getFloat();
            territories.add(t);
        }

        GameEvent.Type[] types = GameEvent.Type.values();
        List<GameEvent> events = new ArrayList<>(nEvents);
        for (int i = 0; i < nEvents; i++) {
            long id = b.getInt() & 0xFFFFFFFFL;
            int typeIndex = b.get() & 0xFF;
            double x = b.getFloat();
            double y = b.getFloat();
            double size = b.getFloat();
            long eventTick = b.getInt() & 0xFFFFFFFFL;
            int actor = b.getInt();
            int tag = b.getInt();
            if (typeIndex < types.length) {
                events.add(new GameEvent(id, types[typeIndex], x, y, size, eventTick, actor, tag));
            }
        }
        return new SnapshotPacket(seq, new GameSnapshot(tick, ships, asteroids, projectiles, creatures, pickups, territories, events));
    }
}
