package com.spacegame.client;

import com.spacegame.client.audio.Sound;
import com.spacegame.client.input.MenuNavigator;
import com.spacegame.client.profile.ControlMode;
import com.spacegame.client.profile.PlayerProfile;
import com.spacegame.client.ui.GarageScreen;
import com.spacegame.client.ui.HelpScreen;
import com.spacegame.client.ui.MenuScreen;
import com.spacegame.client.ui.MissionsScreen;
import com.spacegame.client.ui.MultiplayerScreen;
import com.spacegame.client.ui.OptionsScreen;
import com.spacegame.client.ui.ProfileScreen;
import com.spacegame.client.ui.Screen;
import com.spacegame.client.ui.ShopScreen;
import com.spacegame.client.ui.TerritoryScreen;
import com.spacegame.network.GameServer;
import com.spacegame.network.TcpLobbyClient;

import javax.swing.SwingUtilities;
import java.io.IOException;
import java.util.List;

/**
 * Application complète : écran d'accueil, navigation entre les écrans du menu, lancement des parties solo et
 * multijoueur (héberger / rejoindre) et retour au menu. Tous les appels se font sur le thread Swing, sauf les
 * connexions réseau qui tournent dans un thread à part pour ne pas figer l'interface.
 */
public final class GameApp implements NetworkSession.Callbacks {

    private final PlayerProfile profile;
    private final GameWindow window;
    private final MenuScreen menu;
    private final GarageScreen garage;
    private final MissionsScreen missions;
    private final OptionsScreen options;
    private final ProfileScreen profileScreen;
    private final HelpScreen help;
    private final MultiplayerScreen multiplayer;
    private final ShopScreen shop;
    private final TerritoryScreen territory;

    private GameSession session;
    private GamePanel gamePanel;
    private boolean leaving;

    public GameApp() {
        profile = PlayerProfile.load();
        menu = new MenuScreen(this);
        garage = new GarageScreen(this);
        missions = new MissionsScreen(this);
        options = new OptionsScreen(this);
        profileScreen = new ProfileScreen(this);
        help = new HelpScreen(this);
        multiplayer = new MultiplayerScreen(this);
        shop = new ShopScreen(this);
        territory = new TerritoryScreen(this);
        menu.onShow();
        window = new GameWindow("Odyssée Stellaire — Jeu de vaisseaux spatiaux", menu, this::shutdown);
        window.setSize(1280, 760);
        window.setLocationRelativeTo(null);
    }

    /** Affiche la fenêtre (à appeler sur le thread Swing). */
    public void start() {
        window.setVisible(true);
        applyDisplaySettings();
        Sound.init();
        Sound.music(Sound.Music.MENU);
        new MenuNavigator(window, profile::bindings, () -> gamePanel != null, () -> {
            if (profile.controlMode() != ControlMode.GAMEPAD) {
                profile.setControlMode(ControlMode.GAMEPAD);
                profile.save();
            }
        }).start();
    }

    public PlayerProfile profile() {
        return profile;
    }

    // ------------------------------------------------------------------------------------------
    // Navigation
    // ------------------------------------------------------------------------------------------

    public void showMenu() {
        show(menu);
    }

    public void showGarage() {
        show(garage);
    }

    public void showMissions() {
        show(missions);
    }

    public void showOptions() {
        show(options);
    }

    public void showProfile() {
        show(profileScreen);
    }

    public void showHelp() {
        show(help);
    }

    public void showMultiplayer() {
        show(multiplayer);
    }

    public void showShop() {
        show(shop);
    }

    public void showTerritory() {
        show(territory);
    }

    private void show(Screen screen) {
        Sound.music(Sound.Music.MENU);
        screen.onShow();
        window.setContent(screen);
    }

    /** Applique le plein écran choisi dans les options. */
    public void applyDisplaySettings() {
        window.setFullscreen(profile.fullscreen());
        int[] v = profile.volumes();
        Sound.setVolumes(v[0] / 100.0, v[1] / 100.0, v[2] / 100.0);
    }

    public void quit() {
        shutdown();
        window.dispose();
        System.exit(0);
    }

    // ------------------------------------------------------------------------------------------
    // Parties
    // ------------------------------------------------------------------------------------------

    public void startSolo() {
        enterGame(new SoloSession(profile.name(), profile.selectedShip()));
    }

    /** Héberge une partie : lance un serveur dans ce processus, puis s'y connecte comme premier joueur. */
    public void hostGame(int tcpPort) {
        String name = profile.name();
        int ship = profile.selectedShip();
        Thread t = new Thread(() -> {
            GameServer server = new GameServer(tcpPort, tcpPort + 1);
            try {
                server.start();
            } catch (IOException e) {
                server.close();
                SwingUtilities.invokeLater(() -> multiplayer.setBusy(false,
                        "Impossible d'ouvrir les ports " + tcpPort + "/" + (tcpPort + 1) + " (déjà utilisés ?)"));
                return;
            }
            try {
                NetworkSession s = NetworkSession.connect("localhost", tcpPort, name, ship, this, server);
                SwingUtilities.invokeLater(() -> enterGame(s));
            } catch (IOException e) {
                server.close();
                SwingUtilities.invokeLater(() -> multiplayer.setBusy(false, "Erreur : " + e.getMessage()));
            }
        }, "host-game");
        t.setDaemon(true);
        t.start();
    }

    /** Rejoint une partie hébergée ailleurs. */
    public void joinGame(String host, int tcpPort) {
        profile.setLastServer(host, tcpPort);
        profile.save();
        String name = profile.name();
        int ship = profile.selectedShip();
        Thread t = new Thread(() -> {
            try {
                NetworkSession s = NetworkSession.connect(host, tcpPort, name, ship, this, null);
                SwingUtilities.invokeLater(() -> {
                    enterGame(s);
                    if (!s.playerName().equals(name)) {
                        gamePanel.toast("Le pseudo « " + name + " » était pris : tu joues sous « " + s.playerName() + " »");
                    }
                });
            } catch (IOException e) {
                SwingUtilities.invokeLater(() -> multiplayer.setBusy(false,
                        "Connexion impossible à " + host + ":" + tcpPort + " — " + e.getMessage()));
            }
        }, "join-game");
        t.setDaemon(true);
        t.start();
    }

    private void enterGame(GameSession newSession) {
        session = newSession;
        leaving = false;
        gamePanel = new GamePanel(newSession, profile, this::leaveGame);
        window.setContent(gamePanel);
    }

    /** Quitte la partie en cours et revient au menu. */
    public void leaveGame() {
        leaving = true;
        closeGame();
        showMenu();
    }

    private void closeGame() {
        if (gamePanel != null) {
            gamePanel.stop();
            gamePanel = null;
        }
        if (session != null) {
            session.close();
            session = null;
        }
    }

    // Événements réseau (thread Swing) ---------------------------------------------------------------

    @Override
    public void onGameEnd(List<TcpLobbyClient.Score> ranking) {
        if (gamePanel != null) {
            gamePanel.showRanking(ranking);
        }
    }

    @Override
    public void onDisconnected(String reason) {
        if (leaving || gamePanel == null) {
            return;
        }
        closeGame();
        show(multiplayer);
        multiplayer.setBusy(false, "Déconnecté : " + reason);
    }

    /** Fermeture de la fenêtre : on termine proprement la partie et on sauvegarde le profil. */
    private void shutdown() {
        leaving = true;
        closeGame();
        profile.save();
    }
}
