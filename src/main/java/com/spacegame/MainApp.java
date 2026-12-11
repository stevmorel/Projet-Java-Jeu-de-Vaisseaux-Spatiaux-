package com.spacegame;

import com.spacegame.client.GameApp;

import javax.swing.SwingUtilities;

/**
 * Point d'entrée principal du jeu complet (Jalon 4) : écran d'accueil avec Solo, Multijoueur, Garage,
 * Missions, Profil, Options et Comment jouer.
 * <p>
 * Lancement : {@code java -cp out com.spacegame.MainApp}
 */
public final class MainApp {

    private MainApp() {
    }

    public static void main(String[] args) {
        System.setProperty("sun.java2d.opengl", System.getProperty("sun.java2d.opengl", "false"));
        SwingUtilities.invokeLater(() -> new GameApp().start());
    }
}
