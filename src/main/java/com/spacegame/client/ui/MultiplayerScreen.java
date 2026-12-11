package com.spacegame.client.ui;

import com.spacegame.client.GameApp;
import com.spacegame.client.profile.PlayerProfile;
import com.spacegame.model.ShipCatalog;
import com.spacegame.network.NetworkConfig;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Multijoueur : héberger une partie (le serveur tourne dans ce jeu, les amis s'y connectent avec l'adresse
 * affichée) ou rejoindre une partie existante (adresse IP + port).
 */
@SuppressWarnings("serial")
public final class MultiplayerScreen extends Screen {

    private final JTextField hostPort = UiKit.field(Integer.toString(NetworkConfig.DEFAULT_TCP_PORT), 6);
    private final JTextField joinAddress = UiKit.field("localhost", 16);
    private final JTextField joinPort = UiKit.field(Integer.toString(NetworkConfig.DEFAULT_TCP_PORT), 6);
    private final JLabel status = UiKit.centered(" ", UiKit.BODY_BOLD, UiKit.MUTED);
    private final JLabel pilot = UiKit.centered(" ", UiKit.BODY, UiKit.MUTED);
    private final JLabel addresses = UiKit.label(" ", UiKit.SMALL, UiKit.MUTED);
    private final UiKit.NeonButton hostButton = UiKit.button("Héberger", true);
    private final UiKit.NeonButton joinButton = UiKit.button("Rejoindre", true);

    public MultiplayerScreen(GameApp app) {
        super(app, "Multijoueur", true);

        JPanel content = new JPanel(new GridBagLayout());
        content.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(10, 18, 10, 18);
        c.gridy = 0;
        c.gridwidth = 2;
        content.add(pilot, c);
        c.gridwidth = 1;
        c.gridy = 1;
        c.anchor = GridBagConstraints.NORTH;

        JPanel host = card();
        host.add(title("Héberger une partie"));
        host.add(text("Ton ordinateur devient le serveur. Tes amis rejoignent avec une de ces adresses :"));
        host.add(Box.createVerticalStrut(6));
        addresses.setAlignmentX(Component.LEFT_ALIGNMENT);
        host.add(addresses);
        host.add(Box.createVerticalStrut(12));
        host.add(labeled("Port TCP (UDP = port + 1)", hostPort));
        host.add(Box.createVerticalStrut(16));
        hostButton.addActionListener(e -> onHost());
        host.add(left(hostButton));
        c.gridx = 0;
        content.add(host, c);

        JPanel join = card();
        join.add(title("Rejoindre une partie"));
        join.add(text("Entre l'adresse IP de l'hôte (localhost si c'est sur ce PC)."));
        join.add(Box.createVerticalStrut(12));
        join.add(labeled("Adresse du serveur", joinAddress));
        join.add(Box.createVerticalStrut(8));
        join.add(labeled("Port TCP", joinPort));
        join.add(Box.createVerticalStrut(16));
        joinButton.addActionListener(e -> onJoin());
        join.add(left(joinButton));
        c.gridx = 1;
        content.add(join, c);

        c.gridx = 0;
        c.gridy = 2;
        c.gridwidth = 2;
        content.add(status, c);
        c.gridy = 3;
        content.add(UiKit.centered("Pare-feu : autoriser le port TCP choisi et le port UDP suivant (5000 et 5001 par défaut).",
                UiKit.SMALL, UiKit.MUTED), c);
        add(content);
    }

    @Override
    public void onShow() {
        PlayerProfile p = app.profile();
        pilot.setText("Pilote : " + p.name() + "   ·   Vaisseau : " + ShipCatalog.get(p.selectedShip()).name()
                + "  (modifiable dans Options et Garage)");
        joinAddress.setText(p.lastHost());
        joinPort.setText(Integer.toString(p.lastPort()));
        addresses.setText("<html>" + String.join("<br>", localAddresses()) + "</html>");
        setBusy(false, " ");
    }

    /** Affiche l'état de la connexion (appelé par l'application). */
    public void setBusy(boolean busy, String message) {
        hostButton.setEnabled(!busy);
        joinButton.setEnabled(!busy);
        status.setForeground(busy ? UiKit.CYAN : UiKit.RED);
        status.setText(message);
    }

    private void onHost() {
        Integer port = parsePort(hostPort.getText());
        if (port == null) {
            setBusy(false, "Port invalide (1024 à 65534).");
            return;
        }
        setBusy(true, "Démarrage du serveur…");
        app.hostGame(port);
    }

    private void onJoin() {
        Integer port = parsePort(joinPort.getText());
        String address = joinAddress.getText().trim();
        if (port == null || address.isEmpty()) {
            setBusy(false, "Adresse ou port invalide.");
            return;
        }
        setBusy(true, "Connexion à " + address + ":" + port + "…");
        app.joinGame(address, port);
    }

    private static Integer parsePort(String s) {
        try {
            int p = Integer.parseInt(s.trim());
            return p >= 1024 && p <= 65534 ? p : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Adresses IPv4 de ce PC sur le réseau local. */
    private static List<String> localAddresses() {
        List<String> list = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) {
                    continue;
                }
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address) {
                        list.add("• " + a.getHostAddress() + "  (" + ni.getDisplayName() + ")");
                    }
                }
            }
        } catch (SocketException ignored) {
            // pas d'information réseau : on affiche seulement localhost
        }
        if (list.isEmpty()) {
            list.add("• localhost (aucune carte réseau détectée)");
        }
        return list.size() > 4 ? list.subList(0, 4) : list;
    }

    // Construction ------------------------------------------------------------------------------------

    private static JPanel card() {
        JPanel p = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                UiKit.smooth(g2);
                UiKit.panel(g2, 0, 0, getWidth() - 1, getHeight() - 1);
                g2.dispose();
            }
        };
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));
        p.setPreferredSize(new Dimension(430, 360));
        return p;
    }

    private static JComponent title(String s) {
        JLabel l = UiKit.label(s, UiKit.H2, UiKit.CYAN);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        l.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
        return l;
    }

    private static JComponent text(String s) {
        JLabel l = UiKit.label("<html><body style='width:330px'>" + s + "</body></html>", UiKit.SMALL, UiKit.MUTED);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    private static JComponent labeled(String label, JTextField field) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        p.add(UiKit.label(label, UiKit.SMALL, UiKit.TEXT), BorderLayout.NORTH);
        p.add(field, BorderLayout.CENTER);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.setMaximumSize(new Dimension(380, 62));
        return p;
    }

    private static JComponent left(JComponent c) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        c.setMaximumSize(new Dimension(380, 52));
        return c;
    }
}
