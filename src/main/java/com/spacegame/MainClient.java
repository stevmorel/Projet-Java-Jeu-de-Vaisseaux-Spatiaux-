package com.spacegame;

import com.spacegame.client.GamePanel;
import com.spacegame.client.GameWindow;
import com.spacegame.client.NetworkSession;
import com.spacegame.model.ShipCatalog;
import com.spacegame.network.NetworkConfig;
import com.spacegame.network.TcpLobbyClient;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.List;

/**
 * Client réseau direct, sans menu : rejoint un serveur ({@code MainServer}) et ouvre la fenêtre de jeu.
 * <p>
 * Lancement : {@code java -cp out com.spacegame.MainClient [hôte] [nom] [vaisseau] [portTcp]}
 * (défauts : localhost, Joueur, 0 = Faucon, 5000). Plusieurs clients peuvent être lancés sur la même machine.
 * Pour jouer avec le menu, le garage et les missions, utiliser plutôt {@code MainApp}.
 */
public final class MainClient {

    private MainClient() {
    }

    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : "localhost";
        String name = args.length > 1 ? args[1] : "Joueur";
        int ship = intArg(args, 2, ShipCatalog.FAUCON);
        int tcpPort = intArg(args, 3, NetworkConfig.DEFAULT_TCP_PORT);
        launch(host, tcpPort, name, ship, null, -1, -1);
    }

    /**
     * Connecte un client et ouvre sa fenêtre (utilisé aussi par {@code MainDemo}).
     *
     * @param hostedServer serveur à contrôler depuis cette fenêtre (Entrée / F10), ou {@code null}
     * @param x            position de la fenêtre (-1 = centrée)
     */
    static void launch(String host, int tcpPort, String name, int ship,
                       com.spacegame.network.GameServer hostedServer, int x, int y) {
        GamePanel[] panel = new GamePanel[1];
        GameWindow[] window = new GameWindow[1];
        NetworkSession.Callbacks callbacks = new NetworkSession.Callbacks() {
            @Override
            public void onGameEnd(List<TcpLobbyClient.Score> ranking) {
                if (panel[0] != null) {
                    panel[0].showRanking(ranking);
                }
            }

            @Override
            public void onDisconnected(String reason) {
                if (window[0] != null && window[0].isDisplayable()) {
                    JOptionPane.showMessageDialog(window[0], reason, "Déconnecté", JOptionPane.WARNING_MESSAGE);
                    window[0].dispatchEvent(new WindowEvent(window[0], WindowEvent.WINDOW_CLOSING));
                }
            }
        };
        NetworkSession session;
        try {
            session = NetworkSession.connect(host, tcpPort, name, ship, callbacks, hostedServer);
        } catch (IOException e) {
            String message = "Connexion impossible à " + host + ":" + tcpPort + "\n" + e.getMessage();
            System.err.println(message);
            try {
                JOptionPane.showMessageDialog(null, message, "Erreur", JOptionPane.ERROR_MESSAGE);
            } catch (java.awt.HeadlessException ignored) {
                // pas d'écran : le message console suffit
            }
            return;
        }
        SwingUtilities.invokeLater(() -> {
            panel[0] = new GamePanel(session, null,
                    () -> window[0].dispatchEvent(new WindowEvent(window[0], WindowEvent.WINDOW_CLOSING)));
            window[0] = new GameWindow("Vaisseaux spatiaux — " + session.playerName() + " @ " + host
                    + (hostedServer != null ? " (hôte)" : ""), panel[0], session::close);
            if (x >= 0) {
                window[0].setSize(800, 520);
                window[0].setMinimumSize(new java.awt.Dimension(640, 420));
                window[0].setLocation(x, y);
            }
            window[0].setVisible(true);
        });
    }

    private static int intArg(String[] args, int index, int fallback) {
        if (args.length <= index) {
            return fallback;
        }
        try {
            return Integer.parseInt(args[index]);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
