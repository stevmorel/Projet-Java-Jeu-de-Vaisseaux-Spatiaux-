package com.spacegame.network;

import com.spacegame.model.ShipCatalog;
import com.spacegame.simulation.GameConfig;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Serveur TCP de lobby : connexion des joueurs, attribution du {@code playerId} et du jeton UDP,
 * liste des joueurs, annonces de début / fin de partie et autres messages critiques.
 * <p>
 * Protocole texte, une ligne UTF-8 par message, champs séparés par des espaces :
 * <pre>
 * client -> serveur : JOIN &lt;nom&gt; [modèle]   |   PING [horodatage]   |   LEAVE
 *                     USE &lt;objet&gt;   |   CLAIM   |   TERRITORY &lt;sx:sy:niveau;...&gt;   (commandes de jeu)
 * serveur -> client : WELCOME &lt;id&gt; &lt;jeton&gt; &lt;portUdp&gt; &lt;tickRate&gt; &lt;nomFinal&gt;
 *                     PONG [horodatage]         (réponse à PING : le client mesure son ping)
 *                     PLAYER &lt;id&gt; &lt;nom&gt;        (liste des joueurs déjà présents)
 *                     JOINED &lt;id&gt; &lt;nom&gt;        LEFT &lt;id&gt;
 *                     GAME_START                GAME_END &lt;id:nom:score:victoires;...&gt;
 *                     ERROR &lt;message&gt;           SERVER_CLOSING
 * </pre>
 * Les noms sont rendus uniques (« Alice », « Alice_2 »…) et le nom final est renvoyé dans WELCOME.
 * Un thread par client lit ses messages ; une lecture sans activité pendant
 * {@link NetworkConfig#TCP_READ_TIMEOUT_MS} (le client envoie PING toutes les 2 s) déconnecte le joueur.
 */
public final class TcpLobbyServer implements AutoCloseable {

    /** Callbacks du lobby (appelés depuis les threads de connexion). */
    public interface Listener {
        void onPlayerJoined(PlayerInfo player);

        void onPlayerLeft(PlayerInfo player);

        /** Commande de jeu envoyée par un joueur (objet, conquête, territoires). */
        default void onPlayerCommand(PlayerInfo player, String command) {
        }
    }

    private final int port;
    private final int udpPort;
    private final Listener listener;
    private final Map<Integer, Connection> connections = new ConcurrentHashMap<>();
    private final Object registrationLock = new Object();
    private final AtomicInteger nextId = new AtomicInteger(1);
    private final SecureRandom random = new SecureRandom();
    private final ExecutorService pool = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "tcp-lobby-client");
        t.setDaemon(true);
        return t;
    });

    private ServerSocket serverSocket;
    private volatile boolean running;

    public TcpLobbyServer(int port, int udpPort, Listener listener) {
        this.port = port;
        this.udpPort = udpPort;
        this.listener = listener;
    }

    public void start() throws IOException {
        serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress(port));
        running = true;
        Thread accept = new Thread(this::acceptLoop, "tcp-lobby-accept");
        accept.setDaemon(true);
        accept.start();
        log("Lobby TCP en écoute sur le port " + port);
    }

    // ------------------------------------------------------------------------------------------
    // API pour GameServer / UdpGameServer
    // ------------------------------------------------------------------------------------------

    /** Vérifie qu'un couple (id, jeton) correspond à un joueur connecté (authentification des paquets UDP). */
    public boolean isAuthentic(int playerId, long token) {
        Connection c = connections.get(playerId);
        return c != null && c.info.token() == token;
    }

    public List<PlayerInfo> players() {
        List<PlayerInfo> list = new ArrayList<>();
        for (Connection c : connections.values()) {
            list.add(c.info);
        }
        list.sort((a, b) -> Integer.compare(a.id(), b.id()));
        return list;
    }

    public void sendTo(int playerId, String line) {
        Connection c = connections.get(playerId);
        if (c != null) {
            c.send(line);
        }
    }

    public void broadcast(String line) {
        for (Connection c : connections.values()) {
            c.send(line);
        }
    }

    /** Expulse un joueur (message d'erreur puis fermeture de sa connexion). */
    public void disconnect(int playerId, String reason) {
        Connection c = connections.get(playerId);
        if (c != null) {
            c.send("ERROR " + reason);
            c.close();
        }
    }

    @Override
    public void close() {
        running = false;
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
            // fermeture silencieuse
        }
        for (Connection c : connections.values()) {
            c.send("SERVER_CLOSING");
            c.close();
        }
        pool.shutdownNow();
    }

    // ------------------------------------------------------------------------------------------
    // Implémentation
    // ------------------------------------------------------------------------------------------

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                pool.execute(() -> handleClient(socket));
            } catch (SocketException e) {
                if (running) {
                    log("Erreur d'acceptation : " + e.getMessage());
                }
                return; // socket serveur fermée
            } catch (IOException e) {
                log("Erreur d'acceptation : " + e.getMessage());
            }
        }
    }

    private void handleClient(Socket socket) {
        Connection conn = null;
        try (socket) {
            socket.setTcpNoDelay(true);
            socket.setKeepAlive(true);
            socket.setSoTimeout(NetworkConfig.TCP_READ_TIMEOUT_MS);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            BufferedWriter out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

            String first = in.readLine();
            if (first == null) {
                return;
            }
            String[] parts = first.trim().split("\\s+");
            if (!parts[0].equals("JOIN")) {
                rejectRaw(out, "Message JOIN attendu");
                return;
            }
            String name = sanitizeName(parts.length > 1 ? parts[1] : "");
            int modelId = parseModel(parts.length > 2 ? parts[2] : "0");

            synchronized (registrationLock) {
                if (connections.size() >= NetworkConfig.MAX_PLAYERS) {
                    rejectRaw(out, "Serveur plein");
                    return;
                }
                int id = nextId.getAndIncrement();
                conn = new Connection(new PlayerInfo(id, uniqueName(name), modelId, random.nextLong()), socket, out);
                connections.put(id, conn);
            }
            PlayerInfo me = conn.info;

            conn.send("WELCOME " + me.id() + " " + me.token() + " " + udpPort + " " + GameConfig.TICK_RATE
                    + " " + me.name());
            for (Connection other : connections.values()) {
                if (other != conn) {
                    conn.send("PLAYER " + other.info.id() + " " + other.info.name());
                    other.send("JOINED " + me.id() + " " + me.name());
                }
            }
            log("Joueur connecté : #" + me.id() + " " + me.name() + " (vaisseau " + ShipCatalog.get(me.modelId()).name() + ") depuis "
                    + socket.getRemoteSocketAddress());
            listener.onPlayerJoined(me);

            String line;
            while (running && (line = in.readLine()) != null) {
                String msg = line.trim();
                if (msg.equals("LEAVE")) {
                    break;
                }
                if (msg.startsWith("PING")) {
                    // Écho de l'horodatage : le client calcule son temps aller-retour (ping)
                    conn.send("PONG" + msg.substring(4));
                } else if (msg.startsWith("USE ") || msg.equals("CLAIM") || msg.startsWith("TERRITORY")) {
                    listener.onPlayerCommand(conn.info, msg);
                }
                // Messages inconnus : ignorés (ils prouvent seulement que le client est vivant)
            }
        } catch (SocketTimeoutException e) {
            log("Délai dépassé, déconnexion du joueur" + (conn != null ? " #" + conn.info.id() : ""));
        } catch (IOException e) {
            if (running) {
                log("Connexion interrompue" + (conn != null ? " (joueur #" + conn.info.id() + ")" : "")
                        + " : " + e.getMessage());
            }
        } finally {
            if (conn != null) {
                removeConnection(conn);
            }
        }
    }

    private void removeConnection(Connection conn) {
        conn.close();
        if (connections.remove(conn.info.id(), conn)) {
            log("Joueur déconnecté : #" + conn.info.id() + " " + conn.info.name());
            broadcast("LEFT " + conn.info.id());
            listener.onPlayerLeft(conn.info);
        }
    }

    private static void rejectRaw(BufferedWriter out, String reason) throws IOException {
        out.write("ERROR " + reason + "\n");
        out.flush();
    }

    private static String sanitizeName(String raw) {
        String clean = raw.replaceAll("[^A-Za-z0-9_\\-]", "_");
        if (clean.length() > NetworkConfig.MAX_NAME_LENGTH) {
            clean = clean.substring(0, NetworkConfig.MAX_NAME_LENGTH);
        }
        return clean.isEmpty() ? "Joueur" : clean;
    }

    /** Modèle de vaisseau demandé ; un modèle inconnu ou réservé (pirate) est remplacé par le Faucon. */
    private static int parseModel(String raw) {
        try {
            int id = Integer.parseInt(raw);
            return ShipCatalog.isPlayable(id) ? id : ShipCatalog.FAUCON;
        } catch (NumberFormatException e) {
            return ShipCatalog.FAUCON;
        }
    }

    /** Rend un nom unique dans la partie : « Alice », puis « Alice_2 », « Alice_3 »… (appelé sous verrou). */
    private String uniqueName(String base) {
        String candidate = base;
        int n = 2;
        while (nameTaken(candidate)) {
            String suffix = "_" + n++;
            int keep = Math.min(base.length(), NetworkConfig.MAX_NAME_LENGTH - suffix.length());
            candidate = base.substring(0, keep) + suffix;
        }
        return candidate;
    }

    private boolean nameTaken(String name) {
        for (Connection c : connections.values()) {
            if (c.info.name().equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    static void log(String message) {
        System.out.println("[TCP] " + message);
    }

    /** Un client connecté : écriture sérialisée (plusieurs threads peuvent envoyer des messages). */
    private static final class Connection {
        final PlayerInfo info;
        private final Socket socket;
        private final BufferedWriter writer;
        private final Object writeLock = new Object();

        Connection(PlayerInfo info, Socket socket, BufferedWriter writer) {
            this.info = info;
            this.socket = socket;
            this.writer = writer;
        }

        void send(String line) {
            try {
                synchronized (writeLock) {
                    writer.write(line);
                    writer.write('\n');
                    writer.flush();
                }
            } catch (IOException e) {
                close(); // le thread de lecture verra l'erreur et nettoiera
            }
        }

        void close() {
            try {
                socket.close();
            } catch (IOException ignored) {
                // déjà fermée
            }
        }
    }
}
