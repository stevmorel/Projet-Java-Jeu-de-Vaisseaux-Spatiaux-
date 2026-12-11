package com.spacegame.client;

import javax.swing.JComponent;
import javax.swing.JFrame;
import java.awt.Dimension;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * Fenêtre principale : affiche un écran à la fois (menu, garage, jeu…) et assure l'arrêt propre à la fermeture.
 * Gère aussi le mode plein écran.
 */
@SuppressWarnings("serial")
public final class GameWindow extends JFrame {

    private JComponent content;
    private boolean fullscreen;

    /**
     * @param title   titre de la fenêtre
     * @param content premier écran affiché
     * @param onClose exécuté à la fermeture (arrêt de la boucle de simulation, fermeture des sockets…) ; peut être {@code null}
     */
    public GameWindow(String title, JComponent content, Runnable onClose) {
        super(title);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setContent(content);
        pack();
        setMinimumSize(new Dimension(960, 600));
        setLocationRelativeTo(null);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                if (GameWindow.this.content != null) {
                    GameWindow.this.content.requestFocusInWindow();
                }
            }

            @Override
            public void windowClosing(WindowEvent e) {
                if (GameWindow.this.content instanceof GamePanel panel) {
                    panel.stop();
                }
                if (onClose != null) {
                    onClose.run();
                }
            }
        });
    }

    /** Remplace l'écran affiché et lui donne le focus clavier. */
    public void setContent(JComponent newContent) {
        if (content != null) {
            getContentPane().remove(content);
        }
        content = newContent;
        getContentPane().add(newContent);
        revalidate();
        repaint();
        newContent.requestFocusInWindow();
    }

    /** Active ou quitte le plein écran (fenêtre sans bordure couvrant l'écran). */
    public void setFullscreen(boolean value) {
        if (value == fullscreen) {
            return;
        }
        fullscreen = value;
        GraphicsDevice device = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
        boolean visible = isVisible();
        dispose();
        setUndecorated(value);
        if (value) {
            setExtendedState(MAXIMIZED_BOTH);
            setBounds(device.getDefaultConfiguration().getBounds());
        } else {
            setExtendedState(NORMAL);
            setSize(1280, 760);
            setLocationRelativeTo(null);
        }
        if (visible) {
            setVisible(true);
        }
        if (content != null) {
            content.requestFocusInWindow();
        }
    }
}
