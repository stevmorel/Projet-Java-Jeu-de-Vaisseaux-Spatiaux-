package com.spacegame.client;

import com.spacegame.model.GameSnapshot;
import com.spacegame.model.PlayerInput;
import com.spacegame.network.GameServer;
import com.spacegame.network.TcpLobbyClient;
import com.spacegame.network.UdpGameClient;

import javax.swing.SwingUtilities;
import java.io.IOException;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Partie en réseau : connexion TCP au lobby, échanges UDP pendant le jeu. Si le joueur héberge la partie,
 * la session possède aussi le {@link GameServer} lancé dans le même processus et peut démarrer / terminer
 * la partie.
 */
public final class NetworkSession implements GameSession, TcpLobbyClient.Listener {

    /** Événements remontés à l'interface (appelés sur le thread Swing). */
    public interface Callbacks {
        void onGameEnd(List<TcpLobbyClient.Score> ranking);

        void onDisconnected(String reason);
    }

    private final Callbacks callbacks;
    private final GameServer hostedServer;
    private final AtomicBoolean closed = new AtomicBoolean();
    private volatile TcpLobbyClient lobby;
    private volatile UdpGameClient udp;
    private volatile boolean gameRunning;
    private final String host;

    private NetworkSession(String host, Callbacks callbacks, GameServer hostedServer) {
        this.host = host;
        this.callbacks = callbacks;
        this.hostedServer = hostedServer;
    }

    /**
     * Se connecte à un serveur (bloquant : à appeler hors du thread Swing).
     *
     * @param hostedServer serveur lancé par ce joueur (il devient l'hôte), ou {@code null}
     */
    public static NetworkSession connect(String host, int tcpPort, String name, int modelId, Callbacks callbacks,
                                         GameServer hostedServer) throws IOException {
        NetworkSession s = new NetworkSession(host, callbacks, hostedServer);
        s.lobby = TcpLobbyClient.connect(host, tcpPort, name, modelId, s);
        TcpLobbyClient.Welcome w = s.lobby.welcome();
        try {
            s.udp = new UdpGameClient(InetAddress.getByName(host), w.udpPort(), w.playerId(), w.token(),
                    s.lobby::playerName);
        } catch (IOException e) {
            s.lobby.close();
            throw e;
        }
        s.udp.start();
        return s;
    }

    /** Nom attribué par le serveur (peut différer du nom demandé s'il était déjà pris). */
    public String playerName() {
        return lobby.welcome().name();
    }

    @Override
    public GameSnapshot snapshot() {
        UdpGameClient u = udp;
        return u == null || !gameRunning ? null : u.renderSnapshot();
    }

    @Override
    public int localPlayerId() {
        return lobby.welcome().playerId();
    }

    @Override
    public void setInput(PlayerInput input) {
        UdpGameClient u = udp;
        if (u != null) {
            u.setInput(input);
        }
    }

    @Override
    public boolean isOnline() {
        return true;
    }

    @Override
    public String statusLine() {
        TcpLobbyClient l = lobby;
        UdpGameClient u = udp;
        if (l == null || u == null) {
            return "Connexion…";
        }
        long ping = l.pingMs();
        String role = hostedServer != null ? "Hôte" : "En ligne";
        return role + " @ " + host + "  |  ping " + (ping < 0 ? "…" : ping + " ms") + "  |  "
                + u.snapshotsPerSecond() + " états/s  |  " + l.playerCount() + " joueur(s)";
    }

    @Override
    public List<String> lobbyPlayers() {
        List<String> names = new ArrayList<>();
        for (TcpLobbyClient.LobbyPlayer p : lobby.lobbyPlayers()) {
            names.add(p.name());
        }
        return names;
    }

    @Override
    public boolean canControlMatch() {
        return hostedServer != null;
    }

    @Override
    public void startMatch() {
        if (hostedServer != null) {
            hostedServer.startGame();
        }
    }

    @Override
    public void endMatch() {
        if (hostedServer != null) {
            hostedServer.stopGame();
        }
    }

    // ------------------------------------------------------------------------------------------
    // Événements du lobby (thread de lecture TCP)
    // ------------------------------------------------------------------------------------------

    @Override
    public void onGameStart() {
        UdpGameClient u = udp;
        if (u != null) {
            u.clearSnapshot();
        }
        gameRunning = true;
    }

    @Override
    public void onGameEnd(List<TcpLobbyClient.Score> ranking) {
        gameRunning = false;
        UdpGameClient u = udp;
        if (u != null) {
            u.clearSnapshot();
        }
        SwingUtilities.invokeLater(() -> callbacks.onGameEnd(ranking));
    }

    @Override
    public void onServerMessage(String message) {
        System.err.println("Message du serveur : " + message);
    }

    @Override
    public void onDisconnected(String reason) {
        close();
        SwingUtilities.invokeLater(() -> callbacks.onDisconnected(reason));
    }

    @Override
    public void useItem(com.spacegame.model.ItemType item) {
        TcpLobbyClient l = lobby;
        if (l != null && item != null) {
            l.sendCommand("USE " + item.ordinal());
        }
    }

    @Override
    public void requestCapture() {
        TcpLobbyClient l = lobby;
        if (l != null) {
            l.sendCommand("CLAIM");
        }
    }

    @Override
    public void declareTerritories(String list) {
        TcpLobbyClient l = lobby;
        if (l != null) {
            l.sendCommand("TERRITORY " + (list == null ? "" : list));
        }
    }

    /** Fermeture propre (idempotente) : quitte le lobby, ferme l'UDP et arrête le serveur hébergé. */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        TcpLobbyClient l = lobby;
        if (l != null) {
            l.close();
        }
        UdpGameClient u = udp;
        if (u != null) {
            u.close();
        }
        if (hostedServer != null) {
            hostedServer.close();
        }
    }
}
