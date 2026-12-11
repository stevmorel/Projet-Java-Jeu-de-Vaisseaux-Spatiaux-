package com.spacegame.network;

import com.spacegame.model.AsteroidState;
import com.spacegame.model.CreatureState;
import com.spacegame.model.GameSnapshot;
import com.spacegame.model.PlayerInput;
import com.spacegame.model.ProjectileState;
import com.spacegame.model.ShipState;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/**
 * Côté client des échanges UDP :
 * <ul>
 *   <li>envoie l'état des touches au serveur toutes les 33 ms (réémission régulière : un paquet perdu est
 *       aussitôt remplacé, et le serveur apprend ainsi notre adresse UDP) ;</li>
 *   <li>reçoit les snapshots, ignore ceux qui arrivent en retard (numéro de séquence) et conserve le dernier.</li>
 * </ul>
 * Pour un affichage fluide à 60 FPS malgré des snapshots à ~30 Hz, {@link #renderSnapshot()} extrapole les
 * positions à partir des vitesses (estimation de trajectoire, « dead reckoning »).
 */
public final class UdpGameClient implements AutoCloseable {

    private record Received(GameSnapshot snapshot, long receivedNanos) {
    }

    private final DatagramSocket socket;
    private final int playerId;
    private final long token;
    private final IntFunction<String> names;

    private volatile PlayerInput input = PlayerInput.NONE;
    private volatile Received latest;
    private volatile boolean running;
    private volatile long lastReceiveNanos;
    private volatile int snapshotRate;

    // Uniquement manipulés par le thread de réception
    private int lastSeq;
    private boolean hasSeq;
    private int windowCount;
    private long windowStart = System.nanoTime();
    // Uniquement manipulé par le thread d'envoi
    private int inputSeq;

    public UdpGameClient(InetAddress serverHost, int serverUdpPort, int playerId, long token,
                         IntFunction<String> names) throws SocketException {
        this.socket = new DatagramSocket();
        this.socket.connect(serverHost, serverUdpPort);
        this.playerId = playerId;
        this.token = token;
        this.names = names;
    }

    public void start() {
        running = true;
        Thread rx = new Thread(this::receiveLoop, "udp-client-receive");
        rx.setDaemon(true);
        rx.start();
        Thread tx = new Thread(this::sendLoop, "udp-client-send");
        tx.setDaemon(true);
        tx.start();
    }

    /** Définit les commandes courantes (envoyées à la prochaine émission). */
    public void setInput(PlayerInput newInput) {
        this.input = newInput == null ? PlayerInput.NONE : newInput;
    }

    /** Oublie le dernier snapshot (début / fin de partie) : l'affichage repasse en attente. */
    public void clearSnapshot() {
        latest = null;
    }

    /** Snapshots reçus par seconde (0 si plus rien n'arrive). */
    public int snapshotsPerSecond() {
        return System.nanoTime() - lastReceiveNanos > 1_500_000_000L ? 0 : snapshotRate;
    }

    /**
     * Dernier snapshot, avancé jusqu'à l'instant présent par extrapolation linéaire (au plus
     * {@link NetworkConfig#MAX_EXTRAPOLATION} s). Retourne {@code null} tant qu'aucun snapshot n'a été reçu.
     */
    public GameSnapshot renderSnapshot() {
        Received r = latest;
        if (r == null) {
            return null;
        }
        double dt = Math.min(NetworkConfig.MAX_EXTRAPOLATION, (System.nanoTime() - r.receivedNanos()) / 1e9);
        if (dt <= 0.001) {
            return r.snapshot();
        }
        GameSnapshot s = r.snapshot();

        List<ShipState> ships = new ArrayList<>(s.ships().size());
        for (ShipState src : s.ships()) {
            ShipState c = src.copy();
            if (c.alive) {
                c.x += c.vx * dt;
                c.y += c.vy * dt;
            }
            c.invulnerableTimer = Math.max(0, c.invulnerableTimer - dt);
            c.teleportCooldown = Math.max(0, c.teleportCooldown - dt);
            c.respawnTimer = Math.max(0, c.respawnTimer - dt);
            ships.add(c);
        }
        List<AsteroidState> asteroids = new ArrayList<>(s.asteroids().size());
        for (AsteroidState src : s.asteroids()) {
            AsteroidState c = src.copy();
            c.x += c.vx * dt;
            c.y += c.vy * dt;
            c.angle += c.angularVelocity * dt;
            asteroids.add(c);
        }
        List<ProjectileState> projectiles = new ArrayList<>(s.projectiles().size());
        for (ProjectileState src : s.projectiles()) {
            ProjectileState c = src.copy();
            c.x += c.vx * dt;
            c.y += c.vy * dt;
            projectiles.add(c);
        }
        List<CreatureState> creatures = new ArrayList<>(s.creatures().size());
        for (CreatureState src : s.creatures()) {
            CreatureState c = src.copy();
            c.x += c.vx * dt;
            c.y += c.vy * dt;
            creatures.add(c);
        }
        return new GameSnapshot(s.tick(), ships, asteroids, projectiles, creatures, s.pickups(), s.territories(),
                s.events());
    }

    private void receiveLoop() {
        byte[] buffer = new byte[NetworkConfig.RECEIVE_BUFFER_SIZE];
        DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
        while (running && !socket.isClosed()) {
            try {
                packet.setLength(buffer.length);
                socket.receive(packet);
                PacketCodec.SnapshotPacket sp = PacketCodec.decodeSnapshot(packet.getData(), packet.getLength(), names);
                if (sp == null) {
                    continue;
                }
                if (hasSeq && sp.seq() - lastSeq <= 0) {
                    continue; // snapshot en retard ou dupliqué : on garde le plus récent déjà reçu
                }
                lastSeq = sp.seq();
                hasSeq = true;
                long now = System.nanoTime();
                latest = new Received(sp.snapshot(), now);
                lastReceiveNanos = now;

                windowCount++;
                if (now - windowStart >= 1_000_000_000L) {
                    snapshotRate = windowCount;
                    windowCount = 0;
                    windowStart = now;
                }
            } catch (IOException e) {
                // Serveur momentanément injoignable (ICMP « port unreachable ») ou socket fermée : on réessaie
                // tant que le client tourne.
                if (!running || socket.isClosed()) {
                    return;
                }
                try {
                    Thread.sleep(50);
                } catch (InterruptedException ie) {
                    return;
                }
            } catch (RuntimeException e) {
                // paquet invalide : ignoré
            }
        }
    }

    private void sendLoop() {
        while (running && !socket.isClosed()) {
            try {
                byte[] data = PacketCodec.encodeInput(playerId, token, ++inputSeq, input);
                socket.send(new DatagramPacket(data, data.length));
            } catch (IOException e) {
                // perte d'un paquet : le prochain partira dans 33 ms
            }
            try {
                Thread.sleep(NetworkConfig.INPUT_SEND_INTERVAL_MS);
            } catch (InterruptedException e) {
                return;
            }
        }
    }


    @Override
    public void close() {
        running = false;
        socket.close();
    }
}
