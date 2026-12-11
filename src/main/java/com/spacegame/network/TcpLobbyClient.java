package com.spacegame.network;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Client TCP du lobby : rejoint le serveur, reçoit son {@code playerId} et son jeton UDP, puis écoute
 * les messages du serveur (joueurs, début / fin de partie, erreurs) dans un thread dédié. Un second thread
 * envoie un PING horodaté chaque seconde : le serveur détecte ainsi une déconnexion brutale, et la réponse PONG
 * permet de mesurer le ping (temps aller-retour) affiché dans le HUD.
 */
public final class TcpLobbyClient implements AutoCloseable {

    /** Réponse du serveur à JOIN. */
    public record Welcome(int playerId, long token, int udpPort, int tickRate, String name) {
    }

    /** Une ligne du classement de fin de partie. */
    public record Score(int playerId, String name, int score, int kills) {
    }

    /** Un joueur présent dans le lobby. */
    public record LobbyPlayer(int playerId, String name) {
    }

    /** Événements du lobby. Appelés depuis le thread de lecture : ne pas y bloquer. */
    public interface Listener {
        default void onPlayerJoined(int playerId, String name) {
        }

        default void onPlayerLeft(int playerId) {
        }

        default void onGameStart() {
        }

        default void onGameEnd(List<Score> ranking) {
        }

        /** Message d'erreur envoyé par le serveur. */
        default void onServerMessage(String message) {
        }

        /** Appelé une seule fois quand la connexion se termine sans que le client l'ait demandé. */
        default void onDisconnected(String reason) {
        }
    }

    private final Socket socket;
    private final BufferedReader in;
    private final BufferedWriter out;
    private final Listener listener;
    private final Object writeLock = new Object();
    private final Map<Integer, String> players = new ConcurrentHashMap<>();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicBoolean disconnectNotified = new AtomicBoolean();
    private Welcome welcome;
    private volatile long pingMs = -1;

    private TcpLobbyClient(Socket socket, BufferedReader in, BufferedWriter out, Listener listener) {
        this.socket = socket;
        this.in = in;
        this.out = out;
        this.listener = listener;
    }

    /**
     * Se connecte, envoie JOIN et attend WELCOME (bloquant, 5 s maximum).
     *
     * @throws IOException si le serveur est injoignable, plein ou répond de façon inattendue
     */
    public static TcpLobbyClient connect(String host, int port, String name, int modelId, Listener listener)
            throws IOException {
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, port), NetworkConfig.CONNECT_TIMEOUT_MS);
            socket.setTcpNoDelay(true);
            socket.setKeepAlive(true);
            socket.setSoTimeout(NetworkConfig.CONNECT_TIMEOUT_MS);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            BufferedWriter out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
            TcpLobbyClient client = new TcpLobbyClient(socket, in, out, listener);

            client.send("JOIN " + name + " " + modelId);
            String line = in.readLine();
            if (line == null) {
                throw new IOException("Le serveur a fermé la connexion");
            }
            String[] p = line.trim().split("\\s+", 2);
            if (p[0].equals("ERROR")) {
                throw new IOException("Refusé par le serveur : " + (p.length > 1 ? p[1] : "?"));
            }
            if (!p[0].equals("WELCOME")) {
                throw new IOException("Réponse inattendue du serveur : " + line);
            }
            String[] w = line.trim().split("\\s+");
            if (w.length < 5) {
                throw new IOException("Message WELCOME invalide : " + line);
            }
            // Le serveur renvoie le nom final (rendu unique : « Alice_2 » si « Alice » est déjà pris)
            String finalName = w.length > 5 ? w[5] : name;
            client.welcome = new Welcome(Integer.parseInt(w[1]), Long.parseLong(w[2]),
                    Integer.parseInt(w[3]), Integer.parseInt(w[4]), finalName);
            client.players.put(client.welcome.playerId(), finalName);
            socket.setSoTimeout(0); // lecture bloquante ensuite : le serveur n'envoie que des événements

            client.startThreads();
            return client;
        } catch (IOException | RuntimeException e) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // rien
            }
            if (e instanceof NumberFormatException) {
                throw new IOException("Message WELCOME invalide", e);
            }
            throw e;
        }
    }

    public Welcome welcome() {
        return welcome;
    }

    /** Nom d'un joueur connu (celui du serveur, ou « J&lt;id&gt; » par défaut). */
    public String playerName(int id) {
        return players.getOrDefault(id, "J" + id);
    }

    public int playerCount() {
        return players.size();
    }

    /** Joueurs présents, triés par identifiant (salle d'attente). */
    public List<LobbyPlayer> lobbyPlayers() {
        List<LobbyPlayer> list = new ArrayList<>();
        for (Map.Entry<Integer, String> e : players.entrySet()) {
            list.add(new LobbyPlayer(e.getKey(), e.getValue()));
        }
        list.sort(Comparator.comparingInt(LobbyPlayer::playerId));
        return list;
    }

    /** Dernier ping mesuré en millisecondes (-1 tant qu'aucune mesure). */
    public long pingMs() {
        return pingMs;
    }

    private void startThreads() {
        Thread reader = new Thread(this::readLoop, "tcp-client-reader");
        reader.setDaemon(true);
        reader.start();
        Thread pinger = new Thread(this::pingLoop, "tcp-client-ping");
        pinger.setDaemon(true);
        pinger.start();
    }

    private void readLoop() {
        String reason = "Connexion au serveur perdue";
        try {
            String line;
            while ((line = in.readLine()) != null) {
                String[] p = line.trim().split("\\s+", 3);
                switch (p[0]) {
                    case "PLAYER", "JOINED" -> {
                        if (p.length >= 3) {
                            int id = Integer.parseInt(p[1]);
                            players.put(id, p[2]);
                            if (p[0].equals("JOINED")) {
                                listener.onPlayerJoined(id, p[2]);
                            }
                        }
                    }
                    case "LEFT" -> {
                        int id = Integer.parseInt(p[1]);
                        players.remove(id);
                        listener.onPlayerLeft(id);
                    }
                    case "PONG" -> {
                        if (p.length > 1) {
                            long sent = Long.parseLong(p[1]);
                            pingMs = Math.max(0, (System.nanoTime() - sent) / 1_000_000L);
                        }
                    }
                    case "GAME_START" -> listener.onGameStart();
                    case "GAME_END" -> listener.onGameEnd(parseRanking(p.length > 1 ? line.trim().substring(9) : ""));
                    case "ERROR" -> listener.onServerMessage(line.trim().length() > 6 ? line.trim().substring(6) : "");
                    case "SERVER_CLOSING" -> reason = "Le serveur a été arrêté";
                    default -> { }
                }
            }
        } catch (IOException | RuntimeException e) {
            // connexion coupée : traité ci-dessous
        }
        if (!closed.get() && disconnectNotified.compareAndSet(false, true)) {
            listener.onDisconnected(reason);
        }
    }

    private static List<Score> parseRanking(String payload) {
        List<Score> ranking = new ArrayList<>();
        for (String entry : payload.trim().split(";")) {
            String[] f = entry.split(":");
            if (f.length >= 3) {
                try {
                    int kills = f.length > 3 ? Integer.parseInt(f[3]) : 0;
                    ranking.add(new Score(Integer.parseInt(f[0]), f[1], Integer.parseInt(f[2]), kills));
                } catch (NumberFormatException ignored) {
                    // entrée ignorée
                }
            }
        }
        ranking.sort(Comparator.comparingInt(Score::score).reversed());
        return ranking;
    }

    private void pingLoop() {
        while (!closed.get()) {
            try {
                Thread.sleep(NetworkConfig.PING_INTERVAL_MS);
            } catch (InterruptedException e) {
                return;
            }
            try {
                send("PING " + System.nanoTime());
            } catch (IOException e) {
                return; // le thread de lecture signalera la déconnexion
            }
        }
    }

    /**
     * Envoie une commande de jeu au serveur ({@code USE n}, {@code CLAIM}, {@code TERRITORY ...}).
     * Sans effet si la connexion est fermée.
     */
    public void sendCommand(String line) {
        if (closed.get()) {
            return;
        }
        try {
            send(line);
        } catch (IOException e) {
            // la déconnexion sera signalée par le thread de lecture
        }
    }

    private void send(String line) throws IOException {
        synchronized (writeLock) {
            out.write(line);
            out.write('\n');
            out.flush();
        }
    }

    /** Quitte proprement (envoie LEAVE) et ferme la connexion. Sans effet si déjà fermé. */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        try {
            send("LEAVE");
        } catch (IOException ignored) {
            // serveur déjà parti
        }
        try {
            socket.close();
        } catch (IOException ignored) {
            // rien
        }
    }
}
