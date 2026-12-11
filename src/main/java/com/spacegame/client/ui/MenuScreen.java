package com.spacegame.client.ui;

import com.spacegame.client.GameApp;
import com.spacegame.client.profile.PlayerProfile;
import com.spacegame.model.ShipCatalog;
import com.spacegame.model.ShipModel;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

/** Écran d'accueil : titre du jeu, menu principal et fiche du pilote avec son vaisseau équipé. */
@SuppressWarnings("serial")
public final class MenuScreen extends Screen {

    private final UiKit.NeonButton missionsButton;
    private final ShipPreview preview;
    private final JLabel pilotName = UiKit.centered("", UiKit.H2, UiKit.TEXT);
    private final JLabel shipName = UiKit.centered("", UiKit.BODY_BOLD, UiKit.CYAN);
    private final JLabel shipRole = UiKit.centered("", UiKit.SMALL, UiKit.MUTED);
    private final JLabel record = UiKit.centered("", UiKit.SMALL, UiKit.MUTED);

    public MenuScreen(GameApp app) {
        super(app, null, false);

        JPanel center = new JPanel(new GridBagLayout());
        center.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(0, 40, 0, 40);

        // Colonne gauche : titre + boutons
        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        JLabel title = UiKit.label("ODYSSÉE STELLAIRE", UiKit.TITLE, UiKit.TEXT);
        JLabel subtitle = UiKit.label("Combat spatial · Exploration · Multijoueur", UiKit.BODY, UiKit.MUTED);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        left.add(title);
        left.add(subtitle);
        left.add(Box.createVerticalStrut(34));

        UiKit.NeonButton solo = UiKit.button("Jouer en solo", true);
        solo.putClientProperty(com.spacegame.client.input.MenuNavigator.DEFAULT, Boolean.TRUE);
        solo.addActionListener(e -> app.startSolo());
        UiKit.NeonButton multi = UiKit.button("Multijoueur", true);
        multi.addActionListener(e -> app.showMultiplayer());
        UiKit.NeonButton garage = UiKit.button("Garage", false);
        garage.addActionListener(e -> app.showGarage());
        missionsButton = UiKit.button("Missions", false);
        missionsButton.addActionListener(e -> app.showMissions());
        UiKit.NeonButton shopBtn = UiKit.button("Boutique", false);
        shopBtn.addActionListener(e -> app.showShop());
        UiKit.NeonButton territoryBtn = UiKit.button("Territoire", false);
        territoryBtn.addActionListener(e -> app.showTerritory());
        UiKit.NeonButton profileBtn = UiKit.button("Profil", false);
        profileBtn.addActionListener(e -> app.showProfile());
        UiKit.NeonButton options = UiKit.button("Options", false);
        options.addActionListener(e -> app.showOptions());
        UiKit.NeonButton help = UiKit.button("Comment jouer", false);
        help.addActionListener(e -> app.showHelp());
        UiKit.NeonButton quit = UiKit.button("Quitter", false);
        quit.setAccent(UiKit.RED);
        quit.addActionListener(e -> app.quit());

        addRow(left, solo);
        addRow(left, multi);
        left.add(Box.createVerticalStrut(10));
        addPair(left, garage, missionsButton);
        addPair(left, shopBtn, territoryBtn);
        addPair(left, profileBtn, options);
        addPair(left, help, quit);

        c.gridx = 0;
        c.anchor = GridBagConstraints.WEST;
        center.add(left, c);

        // Colonne droite : fiche pilote
        JPanel card = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                UiKit.smooth(g2);
                UiKit.panel(g2, 0, 0, getWidth() - 1, getHeight() - 1);
                g2.dispose();
            }
        };
        card.setOpaque(false);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(javax.swing.BorderFactory.createEmptyBorder(18, 24, 18, 24));
        card.add(UiKit.centered("PILOTE", UiKit.SMALL, UiKit.MUTED));
        card.add(pilotName);
        preview = new ShipPreview(ShipCatalog.FAUCON, 260, true);
        preview.setAlignmentX(Component.CENTER_ALIGNMENT);
        card.add(preview);
        card.add(shipName);
        card.add(shipRole);
        card.add(Box.createVerticalStrut(10));
        card.add(record);
        card.add(Box.createVerticalStrut(12));
        UiKit.NeonButton change = UiKit.button("Changer de vaisseau", false);
        change.setAlignmentX(Component.CENTER_ALIGNMENT);
        change.addActionListener(e -> app.showGarage());
        card.add(change);

        c.gridx = 1;
        c.anchor = GridBagConstraints.CENTER;
        center.add(card, c);
        add(center);

        JLabel footer = UiKit.centered("Projet Java n°7 · 100 % Java SE (Swing / Java 2D) · TCP + UDP", UiKit.SMALL,
                UiKit.MUTED);
        footer.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 14, 0));
        add(footer, java.awt.BorderLayout.SOUTH);
    }

    private static void addRow(JPanel parent, JComponent button) {
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        button.setMaximumSize(new Dimension(452, 52));
        button.setPreferredSize(new Dimension(452, 52));
        parent.add(button);
        parent.add(Box.createVerticalStrut(10));
    }

    private static void addPair(JPanel parent, JComponent a, JComponent b) {
        JPanel row = new JPanel(new java.awt.GridLayout(1, 2, 12, 0));
        row.setOpaque(false);
        row.add(a);
        row.add(b);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(452, 42));
        parent.add(row);
        parent.add(Box.createVerticalStrut(10));
    }

    @Override
    public void onShow() {
        PlayerProfile p = app.profile();
        ShipModel m = ShipCatalog.get(p.selectedShip());
        preview.setModel(m.id());
        pilotName.setText(p.name());
        shipName.setText(m.name() + "  ·  Niveau " + m.level());
        shipRole.setText(m.role());
        record.setText("Meilleur score : " + p.bestScore() + "   ·   Vaisseaux : " + p.ownedCount() + "/"
                + ShipCatalog.purchasable().size());
        int claimable = p.claimableCount();
        missionsButton.setBadge(claimable > 0 ? Integer.toString(claimable) : null);
    }
}
