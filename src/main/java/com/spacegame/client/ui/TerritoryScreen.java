package com.spacegame.client.ui;

import com.spacegame.client.GameApp;
import com.spacegame.client.profile.PlayerProfile;
import com.spacegame.client.profile.TerritoryRules;
import com.spacegame.client.render.SpaceBackground;
import com.spacegame.model.Region;
import com.spacegame.model.TerritoryState;
import com.spacegame.simulation.RegionMap;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;

/**
 * Territoire du joueur : carte de son empire, revenus à récolter et amélioration de chaque secteur.
 * <p>
 * La conquête se fait en jeu (touche B) ; ici on gère ce que l'on possède.
 */
@SuppressWarnings("serial")
public final class TerritoryScreen extends Screen {

    private final JLabel summary = UiKit.label(" ", UiKit.H2, UiKit.TEXT);
    private final JLabel income = UiKit.label(" ", UiKit.BODY, UiKit.MUTED);
    private final JLabel info = UiKit.label(" ", UiKit.BODY_BOLD, UiKit.GOLD);
    private final UiKit.NeonButton harvest = UiKit.button("Récolter", false);
    private final JPanel list = new JPanel();
    private final EmpireMap map = new EmpireMap();

    public TerritoryScreen(GameApp app) {
        super(app, "Territoire", true);
        JPanel wrap = new JPanel(new GridBagLayout());
        wrap.setOpaque(false);
        JPanel inner = new JPanel(new BorderLayout(20, 12));
        inner.setOpaque(false);

        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row.setOpaque(false);
        row.add(summary);
        row.add(Box.createHorizontalStrut(24));
        harvest.setPreferredSize(new Dimension(220, 38));
        harvest.addActionListener(e -> {
            int won = app.profile().collectIncome();
            info.setText(won > 0 ? "+" + won + " jetons récoltés !" : "Rien à récolter pour l'instant.");
            refresh();
        });
        row.add(harvest);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        income.setAlignmentX(Component.LEFT_ALIGNMENT);
        info.setAlignmentX(Component.LEFT_ALIGNMENT);
        head.add(row);
        head.add(Box.createVerticalStrut(4));
        head.add(income);
        head.add(info);
        inner.add(head, BorderLayout.NORTH);

        map.setPreferredSize(new Dimension(460, 440));
        inner.add(map, BorderLayout.WEST);

        list.setOpaque(false);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        JScrollPane scroll = new JScrollPane(list);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setPreferredSize(new Dimension(560, 440));
        inner.add(scroll, BorderLayout.CENTER);
        wrap.add(inner);
        add(wrap);
    }

    @Override
    public void onShow() {
        info.setText(" ");
        refresh();
    }

    private void refresh() {
        PlayerProfile p = app.profile();
        List<PlayerProfile.Sector> sectors = p.territory();
        double perHour = 0;
        for (PlayerProfile.Sector s : sectors) {
            perHour += TerritoryRules.hourlyIncome(s.sx(), s.sy(), s.level());
        }
        summary.setText("Empire de " + p.name() + " · " + sectors.size() + " secteur" + (sectors.size() > 1 ? "s" : ""));
        income.setText(sectors.isEmpty()
                ? "Aucun territoire pour l'instant."
                : String.format("Revenus : %.0f jetons / heure (stockage max %d h)", perHour,
                TerritoryRules.MAX_STORAGE_HOURS));
        int pending = p.pendingIncome();
        harvest.setText("Récolter " + pending + " jetons");
        harvest.setEnabled(pending > 0);
        if (pending > 0) {
            harvest.setAccent(UiKit.GOLD);
        }

        list.removeAll();
        if (sectors.isEmpty()) {
            JLabel help = UiKit.label("<html><div style='width:500px'>"
                    + "<b>Fonde ta base</b> : en jeu, va dans le secteur de ton choix (sauf la Station Origine et les "
                    + "zones de raid) et appuie sur <b>B</b>. Une balise apparaît : reste près d'elle jusqu'à 100 % "
                    + "en repoussant les créatures qui défendent le secteur. La première base est offerte.<br><br>"
                    + "<b>Étends ton empire</b> : chaque nouveau secteur doit toucher ton territoire (haut, bas, gauche "
                    + "ou droite) et coûte des jetons, d'autant plus qu'il est difficile. Tu peux aussi prendre le "
                    + "secteur d'un autre joueur en ligne.<br><br>"
                    + "<b>Améliore-le</b> ici : réparation automatique, moins de rochers, drones de défense dès le "
                    + "niveau 3, et des revenus en jetons qui tombent même quand tu ne joues pas."
                    + "</div></html>", UiKit.BODY, UiKit.TEXT);
            list.add(help);
        }
        for (PlayerProfile.Sector s : sectors) {
            JComponent card = card(s);
            card.setAlignmentX(Component.LEFT_ALIGNMENT);
            list.add(card);
            list.add(Box.createVerticalStrut(8));
        }
        list.revalidate();
        map.repaint();
        repaint();
    }

    private JComponent card(PlayerProfile.Sector s) {
        PlayerProfile p = app.profile();
        Region r = RegionMap.shared().sector(s.sx(), s.sy());
        JPanel card = new JPanel(new BorderLayout(10, 2)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                UiKit.smooth(g2);
                RoundRectangle2D.Double rr = new RoundRectangle2D.Double(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                g2.setColor(UiKit.PANEL);
                g2.fill(rr);
                g2.setColor(UiKit.BORDER);
                g2.draw(rr);
                g2.dispose();
            }
        };
        card.setOpaque(false);
        card.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        Dimension d = new Dimension(540, 84);
        card.setPreferredSize(d);
        card.setMaximumSize(d);

        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.add(UiKit.label(r.name() + "   " + "★".repeat(s.level()) + "☆".repeat(TerritoryState.MAX_LEVEL - s.level()),
                UiKit.BODY_BOLD, UiKit.TEXT));
        text.add(UiKit.label(r.galaxyName() + " · difficulté " + r.difficulty() + "/10 · "
                + String.format("%.0f jetons/h", TerritoryRules.hourlyIncome(s.sx(), s.sy(), s.level())),
                UiKit.SMALL, UiKit.MUTED));
        text.add(UiKit.label(TerritoryRules.perks(s.level()), UiKit.SMALL, UiKit.CYAN));
        card.add(text, BorderLayout.CENTER);

        int cost = TerritoryRules.upgradeCost(s.sx(), s.sy(), s.level());
        UiKit.NeonButton up = UiKit.button(cost > 0 ? "Niveau " + (s.level() + 1) + " · " + cost : "Niveau max", false);
        up.setPreferredSize(new Dimension(170, 36));
        up.setEnabled(cost > 0);
        if (cost > 0 && p.tokens() >= cost) {
            up.setAccent(UiKit.GOLD);
        }
        up.addActionListener(e -> {
            if (p.upgradeSector(s.sx(), s.sy())) {
                info.setText(r.name() + " passe au niveau " + (s.level() + 1) + " !");
            } else {
                info.setText("Pas assez de jetons (" + cost + " nécessaires).");
            }
            refresh();
        });
        JPanel east = new JPanel(new GridBagLayout());
        east.setOpaque(false);
        east.add(up);
        card.add(east, BorderLayout.EAST);
        return card;
    }

    /** Carte de l'empire : les secteurs possédés et leurs voisins (zones d'expansion possibles). */
    private final class EmpireMap extends JComponent {
        private final Font small = new Font(Font.SANS_SERIF, Font.BOLD, 11);

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            UiKit.smooth(g2);
            UiKit.panel(g2, 0, 0, getWidth() - 1, getHeight() - 1);
            List<PlayerProfile.Sector> sectors = app.profile().territory();
            int minX = 0;
            int maxX = 0;
            int minY = 0;
            int maxY = 0;
            boolean first = true;
            for (PlayerProfile.Sector s : sectors) {
                minX = first ? s.sx() : Math.min(minX, s.sx());
                maxX = first ? s.sx() : Math.max(maxX, s.sx());
                minY = first ? s.sy() : Math.min(minY, s.sy());
                maxY = first ? s.sy() : Math.max(maxY, s.sy());
                first = false;
            }
            minX -= 2;
            maxX += 2;
            minY -= 2;
            maxY += 2;
            int cols = maxX - minX + 1;
            int rows = maxY - minY + 1;
            double cell = Math.min((getWidth() - 30.0) / cols, (getHeight() - 50.0) / rows);
            double ox = (getWidth() - cell * cols) / 2;
            double oy = 34 + (getHeight() - 34 - cell * rows) / 2;
            g2.setFont(UiKit.BODY_BOLD);
            g2.setColor(UiKit.MUTED);
            g2.drawString("CARTE DE L'EMPIRE", 16, 24);
            for (int sx = minX; sx <= maxX; sx++) {
                for (int sy = minY; sy <= maxY; sy++) {
                    Region r = RegionMap.shared().sector(sx, sy);
                    double x = ox + (sx - minX) * cell;
                    double y = oy + (sy - minY) * cell;
                    Rectangle2D.Double tile = new Rectangle2D.Double(x + 1, y + 1, cell - 2, cell - 2);
                    int level = app.profile().sectorLevel(sx, sy);
                    Color dc = r.isRaid() ? new Color(200, 70, 255) : SpaceBackground.difficultyColor(r.difficulty());
                    if (level > 0) {
                        g2.setColor(new Color(90, 220, 255, 70 + 25 * level));
                        g2.fill(tile);
                        g2.setColor(UiKit.CYAN);
                        g2.setStroke(new BasicStroke(2f));
                        g2.draw(tile);
                    } else {
                        g2.setColor(SpaceBackground.withAlpha(dc, 30));
                        g2.fill(tile);
                        g2.setColor(SpaceBackground.withAlpha(dc, 70));
                        g2.setStroke(new BasicStroke(1f));
                        g2.draw(tile);
                    }
                    g2.setFont(small);
                    String label = r.kind() == Region.Kind.ORIGIN ? "BASE" : r.isRaid() ? "RAID"
                            : level > 0 ? "★" + level : Integer.toString(r.difficulty());
                    FontMetrics fm = g2.getFontMetrics();
                    g2.setColor(level > 0 ? Color.WHITE : SpaceBackground.withAlpha(dc, 200));
                    if (cell > 22) {
                        g2.drawString(label, (float) (x + (cell - fm.stringWidth(label)) / 2), (float) (y + cell / 2 + 4));
                    }
                }
            }
            g2.dispose();
        }
    }
}
