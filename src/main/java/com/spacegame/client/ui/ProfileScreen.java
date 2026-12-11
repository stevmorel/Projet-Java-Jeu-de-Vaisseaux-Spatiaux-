package com.spacegame.client.ui;

import com.spacegame.client.GameApp;
import com.spacegame.client.profile.PlayerProfile;
import com.spacegame.client.profile.Stat;
import com.spacegame.model.ShipCatalog;
import com.spacegame.model.ShipModel;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;

/** Profil : carte du pilote, rang, statistiques cumulées et hangar. */
@SuppressWarnings("serial")
public final class ProfileScreen extends Screen {

    private static final String[] RANKS = {
            "Cadet", "Pilote", "Lieutenant", "Capitaine", "Commandant", "Amiral", "Légende de la galaxie"
    };
    private static final long[] RANK_SCORES = {0, 2_000, 8_000, 20_000, 50_000, 120_000, 300_000};

    private final ShipPreview preview = new ShipPreview(ShipCatalog.FAUCON, 220, true);

    public ProfileScreen(GameApp app) {
        super(app, "Profil", true);
        JPanel wrap = new JPanel(new GridBagLayout());
        wrap.setOpaque(false);
        JPanel card = new JPanel(new BorderLayout(20, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                UiKit.smooth(g2);
                UiKit.panel(g2, 0, 0, getWidth() - 1, getHeight() - 1);
                paintStats(g2, 270, 24);
                g2.dispose();
            }
        };
        card.setOpaque(false);
        card.setPreferredSize(new Dimension(900, 520));
        card.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        JPanel leftCol = new JPanel(new BorderLayout());
        leftCol.setOpaque(false);
        leftCol.add(preview, BorderLayout.NORTH);
        card.add(leftCol, BorderLayout.WEST);
        wrap.add(card);
        add(wrap);
    }

    @Override
    public void onShow() {
        preview.setModel(app.profile().selectedShip());
        repaint();
    }

    private void paintStats(Graphics2D g, int x, int y) {
        PlayerProfile p = app.profile();
        long score = p.lifetime(Stat.SCORE);
        int rank = 0;
        for (int i = 0; i < RANK_SCORES.length; i++) {
            if (score >= RANK_SCORES[i]) {
                rank = i;
            }
        }
        g.setFont(UiKit.H1);
        g.setColor(UiKit.TEXT);
        g.drawString(p.name(), x, y + 30);
        g.setFont(UiKit.H2);
        g.setColor(UiKit.GOLD);
        g.drawString(RANKS[rank], x, y + 60);

        // Progression vers le rang suivant
        if (rank < RANK_SCORES.length - 1) {
            double t = (double) (score - RANK_SCORES[rank]) / (RANK_SCORES[rank + 1] - RANK_SCORES[rank]);
            g.setColor(new Color(255, 255, 255, 25));
            g.fillRoundRect(x, y + 72, 360, 10, 10, 10);
            g.setColor(UiKit.GOLD);
            g.fillRoundRect(x, y + 72, (int) (360 * Math.max(0, Math.min(1, t))), 10, 10, 10);
            g.setFont(UiKit.SMALL);
            g.setColor(UiKit.MUTED);
            g.drawString("Prochain rang : " + RANKS[rank + 1] + " à " + RANK_SCORES[rank + 1] + " points cumulés",
                    x, y + 100);
        }

        Object[][] rows = {
                {"Meilleur score", p.bestScore()},
                {Stat.SCORE.label, p.lifetime(Stat.SCORE)},
                {Stat.GAMES.label, p.lifetime(Stat.GAMES)},
                {Stat.CREATURES.label, p.lifetime(Stat.CREATURES)},
                {Stat.ROCKS.label, p.lifetime(Stat.ROCKS)},
                {Stat.PIRATES.label, p.lifetime(Stat.PIRATES)},
                {Stat.ONLINE_KILLS.label, p.lifetime(Stat.ONLINE_KILLS)},
                {Stat.DEATHS.label, p.lifetime(Stat.DEATHS)},
                {Stat.DISTANCE.label, p.lifetime(Stat.DISTANCE)},
                {Stat.REGIONS.label, p.lifetime(Stat.REGIONS)},
                {Stat.MAX_DIFFICULTY.label, p.lifetime(Stat.MAX_DIFFICULTY) + " / 10"},
                {Stat.BOUNTIES.label, p.lifetime(Stat.BOUNTIES)},
                {Stat.RELICS.label, p.lifetime(Stat.RELICS)},
                {Stat.RAID_KILLS.label, p.lifetime(Stat.RAID_KILLS)},
        };
        int ry = y + 140;
        int col = 0;
        for (Object[] r : rows) {
            int cx = x + col * 300;
            g.setFont(UiKit.SMALL);
            g.setColor(UiKit.MUTED);
            g.drawString((String) r[0], cx, ry);
            g.setFont(UiKit.H2);
            g.setColor(UiKit.TEXT);
            String v = r[1] instanceof Number n ? String.format("%,d", n.longValue()).replace(',', ' ') : r[1].toString();
            g.drawString(v, cx, ry + 24);
            col++;
            if (col == 2) {
                col = 0;
                ry += 54;
            }
        }

        // Hangar
        int hy = y + 140;
        int hx = 30;
        g.setFont(UiKit.BODY_BOLD);
        g.setColor(UiKit.CYAN);
        g.drawString("Hangar", hx, hy + 120);
        int iy = hy + 146;
        g.setFont(UiKit.SMALL);
        for (ShipModel m : ShipCatalog.purchasable()) {
            boolean owned = p.owns(m.id());
            g.setColor(owned ? (p.selectedShip() == m.id() ? UiKit.GREEN : UiKit.TEXT) : new Color(255, 255, 255, 60));
            String label = (owned ? "✓ " : "· ") + m.name() + (owned ? "" : "  (" + m.price() + " jetons)");
            g.drawString(label, hx, iy);
            iy += 20;
        }
    }
}
