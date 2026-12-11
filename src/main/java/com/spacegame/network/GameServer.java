package com.spacegame.network;

import com.spacegame.model.GameSnapshot;
import com.spacegame.model.ItemType;
import com.spacegame.model.PlayerInput;
import com.spacegame.model.ShipCatalog;
import com.spacegame.model.ShipState;
import com.spacegame.simulation.FixedTimestepLoop;
import com.spacegame.simulation.SimulationEngine;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Serveur de jeu autoritaire, sans aucune interface graphique (« headless »).
 * <p>
 * Il orchestre les trois briques : le lobby TCP ({@link TcpLobbyServer}), les échanges UDP
 * ({@link UdpGameServer}) et la simulation ({@link SimulationEngine} + {@link FixedTimestepLoop}, la même logique
 * que le mode solo). Phases : <b>LOBBY</b> (les joueurs se connectent) puis <b>EN PARTIE</b> (la simulation
 * tourne et les snapshots sont diffusés). Un joueur qui arrive en cours de partie est ajouté immédiatement ;
 * un joueur qui part en est retiré sans interrompre la boucle.
 * <p>
 * Utilisé par {@code MainServer} (serveur dédié en console) et par le menu du jeu (« Héberger une partie »).
 */
public final class GameServer implements TcpLobbyServer.Listener, AutoCloseable {

    private final TcpLobbyServer tcp;
    private final UdpGameServer udp;

    private SimulationEngine engine;              // protégé par "this" pour les changements de phase
    private FixedTimestepLoop loop;
    private volatile boolean running;
    private volatile SimulationEngine activeEngine; // lecture sans verrou par le thread UDP
    private volatile GameSnapshot lastSnapshot;
    private long lastBroadcastTick;                // uniquement lu/écrit par le thread de simulation
    /** Territoires déclarés par chaque joueur (ligne TERRITORY), réappliqués à chaque nouvelle partie. */
    private final Map<Integer, String> declaredTerritories = new ConcurrentHashMap<>();

    public GameServer(int tcpPort, int udpPort) {
        this.tcp = new TcpLobbyServer(tcpPort, udpPort, this);
        this.udp = new UdpGameServer(udpPort, tcp::isAuthentic, this::onInput);
    }

    public void start() throws IOException {
        udp.start();
        try {
            tcp.start();
        } catch (IOException e) {
            udp.close();
            throw e;
        }
    }

    public boolean isGameRunning() {
        return running;
    }

    public List<PlayerInfo> players() {
        return tcp.players();
    }

    /** Lance une partie avec tous les joueurs connectés. @return {@code false} si une partie est déjà en cours */
    public synchronized boolean startGame() {
        if (running) {
            return false;
        }
        engine = new SimulationEngine();
        for (PlayerInfo p : tcp.players()) {
            engine.addShip(p.id(), p.name(), p.modelId());
            applyTerritories(engine, p.id(), declaredTerritories.get(p.id()));
        }
        lastBroadcastTick = 0;
        lastSnapshot = null;
        loop = new FixedTimestepLoop(engine, this::onSnapshot);
        activeEngine = engine;
        running = true;
        loop.start();
        tcp.broadcast("GAME_START");
        System.out.println("[JEU] Partie démarrée avec " + tcp.players().size() + " joueur(s)");
        return true;
    }

    /** Termine la partie : classement envoyé à tous, retour au lobby. @return {@code false} si aucune partie */
    public synchronized boolean stopGame() {
        if (!running) {
            return false;
        }
        running = false;
        activeEngine = null;
        loop.stop();
        GameSnapshot last = loop.latestSnapshot();
        StringBuilder ranking = new StringBuilder();
        if (last != null) {
            for (ShipState s : humans(last)) {
                if (ranking.length() > 0) {
                    ranking.append(';');
                }
                ranking.append(s.id).append(':').append(s.name).append(':').append(s.score).append(':').append(s.kills);
            }
        }
        tcp.broadcast("GAME_END " + ranking);
        System.out.println("[JEU] Partie terminée : " + ranking);
        engine = null;
        loop = null;
        lastSnapshot = null;
        return true;
    }

    // ------------------------------------------------------------------------------------------
    // Callbacks
    // ------------------------------------------------------------------------------------------

    /** Appelé par le thread de simulation (et par lui seul) : diffuse un snapshot à 30 Hz. */
    private void onSnapshot(GameSnapshot snapshot) {
        lastSnapshot = snapshot;
        if (snapshot.tick() - lastBroadcastTick >= NetworkConfig.BROADCAST_INTERVAL_TICKS) {
            lastBroadcastTick = snapshot.tick();
            udp.broadcast(snapshot);
        }
    }

    /** Appelé par le thread de réception UDP. */
    private void onInput(int playerId, PlayerInput input) {
        SimulationEngine e = activeEngine;
        if (e != null) {
            e.setInput(playerId, input);
        }
    }

    @Override
    public synchronized void onPlayerJoined(PlayerInfo player) {
        if (running) {
            engine.addShip(player.id(), player.name(), player.modelId());
            applyTerritories(engine, player.id(), declaredTerritories.get(player.id()));
            tcp.sendTo(player.id(), "GAME_START");
        }
    }

    /**
     * Commandes de jeu : {@code USE n} (objet de l'inventaire), {@code CLAIM} (conquête du secteur courant),
     * {@code TERRITORY sx:sy:niveau;...} (territoires du profil, envoyés à la connexion).
     */
    @Override
    public synchronized void onPlayerCommand(PlayerInfo player, String command) {
        if (command.startsWith("TERRITORY")) {
            String list = command.length() > 9 ? command.substring(9).trim() : "";
            declaredTerritories.put(player.id(), list);
            if (running) {
                applyTerritories(engine, player.id(), list);
            }
            return;
        }
        if (!running) {
            return;
        }
        if (command.equals("CLAIM")) {
            engine.requestCapture(player.id());
        } else if (command.startsWith("USE ")) {
            try {
                engine.useItem(player.id(), ItemType.of(Integer.parseInt(command.substring(4).trim())));
            } catch (NumberFormatException e) {
                // commande invalide : ignorée
            }
        }
    }

    /** Déclare au moteur les secteurs d'un joueur ; les entrées mal formées sont ignorées. */
    public static void applyTerritories(SimulationEngine target, int playerId, String list) {
        if (list == null || list.isBlank()) {
            return;
        }
        String[] entries = list.split(";");
        for (int i = 0; i < entries.length && i < 200; i++) {
            String[] f = entries[i].split(":");
            if (f.length != 3) {
                continue;
            }
            try {
                target.registerTerritory(playerId, Integer.parseInt(f[0]), Integer.parseInt(f[1]),
                        Integer.parseInt(f[2]));
            } catch (NumberFormatException e) {
                // entrée ignorée
            }
        }
    }

    @Override
    public synchronized void onPlayerLeft(PlayerInfo player) {
        udp.forget(player.id());
        declaredTerritories.remove(player.id());
        if (running) {
            engine.removeShip(player.id());
        }
    }

    @Override
    public void close() {
        stopGame();
        tcp.close();
        udp.close();
    }

    /** Résumé lisible des joueurs connectés (commande console « players ») : PV et score pendant la partie. */
    public String describePlayers() {
        GameSnapshot snap = lastSnapshot;
        List<String> lines = new ArrayList<>();
        for (PlayerInfo p : tcp.players()) {
            String line = "  #" + p.id() + "  " + p.name() + "  (" + ShipCatalog.get(p.modelId()).name() + ")";
            ShipState s = snap != null ? snap.findShip(p.id()) : null;
            if (s != null) {
                line += s.alive ? "  PV " + s.hp + "/" + s.maxHp : "  détruit";
                line += "  score " + s.score + "  victoires " + s.kills + String.format("  pos (%.0f, %.0f)", s.x, s.y);
            }
            lines.add(line);
        }
        if (snap != null) {
            long pirates = snap.ships().stream().filter(s -> s.bot).count();
            lines.add("  Pirates actifs : " + pirates + "   Rochers : " + snap.asteroids().size());
        }
        return lines.isEmpty() ? "  (aucun joueur)" : String.join("\n", lines);
    }

    private static List<ShipState> humans(GameSnapshot snap) {
        List<ShipState> list = new ArrayList<>();
        for (ShipState s : snap.ships()) {
            if (!s.bot) {
                list.add(s);
            }
        }
        list.sort(Comparator.comparingInt((ShipState s) -> s.score).reversed());
        return list;
    }
}
