package com.spacegame;

import com.spacegame.client.GamePanel;
import com.spacegame.client.GameWindow;
import com.spacegame.client.SoloSession;
import com.spacegame.model.ShipCatalog;

import javax.swing.SwingUtilities;
import java.awt.event.WindowEvent;

/**
 * Jalon 1 : prototype solo, sans menu. Simulation et affichage tournent dans le même processus.
 * <p>
 * Lancement : {@code java -cp out com.spacegame.MainSolo [vaisseau]} (0 = Faucon … 6 = Phénix).
 * Le jeu complet avec menu se lance avec {@code MainApp}.
 */
public final class MainSolo {

    private MainSolo() {
    }

    public static void main(String[] args) {
        int model = ShipCatalog.FAUCON;
        if (args.length > 0) {
            try {
                int value = Integer.parseInt(args[0]);
                model = ShipCatalog.isPlayable(value) ? value : ShipCatalog.FAUCON;
            } catch (NumberFormatException e) {
                System.err.println("Vaisseau invalide « " + args[0] + " », utilisation du Faucon.");
            }
        }
        final int ship = model;
        SwingUtilities.invokeLater(() -> {
            SoloSession session = new SoloSession("Joueur", ship);
            GameWindow[] window = new GameWindow[1];
            GamePanel panel = new GamePanel(session, null,
                    () -> window[0].dispatchEvent(new WindowEvent(window[0], WindowEvent.WINDOW_CLOSING)));
            window[0] = new GameWindow("Vaisseaux spatiaux — solo", panel, session::close);
            window[0].setVisible(true);
        });
    }
}
