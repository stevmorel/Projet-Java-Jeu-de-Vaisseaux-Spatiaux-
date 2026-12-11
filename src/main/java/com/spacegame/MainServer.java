package com.spacegame;

import com.spacegame.network.GameServer;
import com.spacegame.network.NetworkConfig;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

/**
 * Point d'entrée du serveur (sans fenêtre).
 * <p>
 * Lancement : {@code java -cp out com.spacegame.MainServer [portTcp] [portUdp] [--autostart]}
 * <p>
 * Commandes console : {@code start} (lance la partie), {@code stop} (la termine), {@code players}, {@code help},
 * {@code quit}. Avec {@code --autostart}, la partie démarre dès le lancement et les joueurs rejoignent en cours de route.
 */
public final class MainServer {

    private MainServer() {
    }

    public static void main(String[] args) throws IOException {
        int tcpPort = NetworkConfig.DEFAULT_TCP_PORT;
        int udpPort = NetworkConfig.DEFAULT_UDP_PORT;
        boolean autostart = false;
        int numbers = 0;
        for (String a : args) {
            if (a.equals("--autostart")) {
                autostart = true;
            } else {
                try {
                    int value = Integer.parseInt(a);
                    if (numbers++ == 0) {
                        tcpPort = value;
                    } else {
                        udpPort = value;
                    }
                } catch (NumberFormatException e) {
                    System.err.println("Argument ignoré : " + a);
                }
            }
        }

        GameServer server = new GameServer(tcpPort, udpPort);
        try {
            server.start();
        } catch (IOException e) {
            System.err.println("Impossible de démarrer le serveur (ports " + tcpPort + "/" + udpPort
                    + " déjà utilisés ?) : " + e.getMessage());
            return;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(server::close, "server-shutdown"));

        System.out.println("Serveur prêt (TCP " + tcpPort + ", UDP " + udpPort + "). Tapez « help » pour les commandes.");
        if (autostart) {
            server.startGame();
        }

        BufferedReader console = new BufferedReader(new InputStreamReader(System.in));
        String line;
        while ((line = console.readLine()) != null) {
            switch (line.trim().toLowerCase()) {
                case "start" -> {
                    if (!server.startGame()) {
                        System.out.println("Une partie est déjà en cours.");
                    }
                }
                case "stop" -> {
                    if (!server.stopGame()) {
                        System.out.println("Aucune partie en cours.");
                    }
                }
                case "players" -> System.out.println("Joueurs connectés :\n" + server.describePlayers());
                case "quit", "exit" -> {
                    server.close();
                    return;
                }
                case "help" -> System.out.println("Commandes : start | stop | players | quit");
                case "" -> { }
                default -> System.out.println("Commande inconnue (help pour l'aide).");
            }
        }
        // Entrée standard fermée (lancement sans console) : le serveur continue de tourner jusqu'à l'arrêt du processus.
        try {
            Thread.currentThread().join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
