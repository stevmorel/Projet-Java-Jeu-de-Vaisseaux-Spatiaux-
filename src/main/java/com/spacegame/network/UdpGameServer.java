package com.spacegame.network;

import com.spacegame.model.GameSnapshot;
import com.spacegame.model.PlayerInput;
import com.spacegame.model.ShipState;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.SocketAddress;
import java.net.SocketException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/**
 * Côté serveur des échanges haute fréquence en UDP :
 * <ul>
 *   <li>réception des inputs des clients (authentifiés par {@code playerId} + jeton reçus en TCP) ;</li>
 *   <li>diffusion des snapshots du monde à tous les clients connus.</li>
 * </ul>
 * L'adresse UDP d'un client est apprise à la réception de son premier paquet valide. Chaque paquet porte un
 * numéro de séquence : un paquet plus ancien que le dernier reçu (arrivé en retard ou dupliqué) est ignoré.
 */
public final class UdpGameServer implements AutoCloseable {

    /** Vérifie l'identité annoncée par un paquet. */
    public interface Authenticator {
        boolean isAuthentic(int playerId, long token);
    }

    private static final class Endpoint {
        volatile SocketAddress address;
        int lastSeq;          // uniquement lu/écrit par le thread de réception
        boolean hasSeq;
    }

    private final int port;
    private final Authenticator authenticator;
    private final BiConsumer<Integer, PlayerInput> inputSink;
    private final Map<Integer, Endpoint> endpoints = new ConcurrentHashMap<>();
    private final AtomicInteger snapshotSeq = new AtomicInteger();

    private DatagramSocket socket;
    private Thread receiver;
    private volatile boolean running;

    public UdpGameServer(int port, Authenticator authenticator, BiConsumer<Integer, PlayerInput> inputSink) {
        this.port = port;
        this.authenticator = authenticator;
        this.inputSink = inputSink;
    }

    public void start() throws SocketException {
        socket = new DatagramSocket(port);
        running = true;
        receiver = new Thread(this::receiveLoop, "udp-server-receive");
        receiver.setDaemon(true);
        receiver.start();
        System.out.println("[UDP] Jeu en écoute sur le port " + port);
    }

    private void receiveLoop() {
        byte[] buffer = new byte[256];
        DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
        while (running) {
            try {
                packet.setLength(buffer.length);
                socket.receive(packet);
                handle(packet);
            } catch (SocketException e) {
                if (!running) {
                    return;
                }
            } catch (IOException e) {
                if (running) {
                    System.out.println("[UDP] Erreur de réception : " + e.getMessage());
                }
            } catch (RuntimeException e) {
                System.out.println("[UDP] Paquet ignoré : " + e); // un paquet invalide ne doit jamais arrêter le serveur
            }
        }
    }

    private void handle(DatagramPacket packet) {
        PacketCodec.InputPacket in = PacketCodec.decodeInput(packet.getData(), packet.getLength());
        if (in == null || !authenticator.isAuthentic(in.playerId(), in.token())) {
            return;
        }
        Endpoint ep = endpoints.get(in.playerId());
        if (ep == null) {
            ep = new Endpoint();
            endpoints.put(in.playerId(), ep);
        }
        ep.address = packet.getSocketAddress();
        if (ep.hasSeq && in.seq() - ep.lastSeq <= 0) {
            return; // paquet en retard ou dupliqué
        }
        ep.lastSeq = in.seq();
        ep.hasSeq = true;
        inputSink.accept(in.playerId(), in.input());
    }

    /**
     * Envoie le snapshot à tous les clients dont l'adresse UDP est connue. Chaque client reçoit une version
     * filtrée autour de son propre vaisseau (zone d'intérêt). Appelable depuis n'importe quel thread.
     */
    public void broadcast(GameSnapshot snapshot) {
        int seq = snapshotSeq.incrementAndGet();
        for (Map.Entry<Integer, Endpoint> entry : endpoints.entrySet()) {
            SocketAddress address = entry.getValue().address;
            if (address == null) {
                continue;
            }
            ShipState own = snapshot.findShip(entry.getKey());
            byte[] data = own != null
                    ? PacketCodec.encodeSnapshot(seq, snapshot, own.x, own.y)
                    : PacketCodec.encodeSnapshot(seq, snapshot);
            try {
                socket.send(new DatagramPacket(data, data.length, address));
            } catch (IOException e) {
                // paquet perdu : sans importance en UDP, le suivant arrive dans 33 ms
            }
        }
    }

    /** Oublie un joueur (déconnexion) : il ne reçoit plus de snapshots. */
    public void forget(int playerId) {
        endpoints.remove(playerId);
    }

    @Override
    public void close() {
        running = false;
        if (socket != null) {
            socket.close();
        }
    }
}
