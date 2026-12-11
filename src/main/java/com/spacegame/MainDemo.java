package com.spacegame;

import com.spacegame.model.ShipCatalog;
import com.spacegame.network.GameServer;
import com.spacegame.network.NetworkConfig;

import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.io.IOException;

/**
 * Démonstration multi-fenêtres en une seule commande : lance un serveur (sans fenêtre) puis N fenêtres de
 * joueurs côte à côte, chacune avec un vaisseau différent, qui communiquent par le vrai réseau (TCP + UDP sur
 * localhost). La partie démarre automatiquement ; la fenêtre 1 est l'hôte (F10 : fin de partie et classement,
 * Entrée : relancer).
 * <p>
 * Lancement : {@code java -cp out com.spacegame.MainDemo [nombreDeJoueurs]} (2 par défaut, 2 à 8).
 */
public final class MainDemo {

    private static final String[] NAMES = {"Alice", "Bob", "Chloe", "David", "Emma", "Farid", "Gaelle", "Hugo"};

    private MainDemo() {
    }

    public static void main(String[] args) throws Exception {
        int count = 2;
        if (args.length > 0) {
            try {
                count = Math.max(2, Math.min(NetworkConfig.MAX_PLAYERS, Integer.parseInt(args[0])));
            } catch (NumberFormatException e) {
                System.err.println("Nombre de joueurs invalide, 2 par défaut.");
            }
        }
        int tcp = NetworkConfig.DEFAULT_TCP_PORT;
        GameServer server = new GameServer(tcp, tcp + 1);
        try {
            server.start();
        } catch (IOException e) {
            System.err.println("Ports " + tcp + "/" + (tcp + 1) + " occupés (un serveur tourne déjà ?) : " + e.getMessage());
            return;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(server::close, "demo-shutdown"));

        Rectangle screen = GraphicsEnvironment.isHeadless()
                ? new Rectangle(0, 0, 1600, 900)
                : GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        Dimension win = new Dimension(800, 520);
        int perRow = Math.max(1, screen.width / win.width);
        int[] ships = {ShipCatalog.FAUCON, ShipCatalog.ORQUE, ShipCatalog.AIGUILLE, ShipCatalog.SPECTRE,
                ShipCatalog.TITAN, ShipCatalog.NOVA, ShipCatalog.PHENIX, ShipCatalog.FAUCON};
        for (int i = 0; i < count; i++) {
            int x = screen.x + (i % perRow) * win.width;
            int y = screen.y + (i / perRow) * Math.min(win.height, screen.height / 2);
            MainClient.launch("localhost", tcp, NAMES[i], ships[i], i == 0 ? server : null, x, y);
        }
        Thread.sleep(800);
        server.startGame();
        System.out.println("Démo lancée avec " + count + " joueurs. Clique dans une fenêtre pour piloter son vaisseau.");
    }
}
