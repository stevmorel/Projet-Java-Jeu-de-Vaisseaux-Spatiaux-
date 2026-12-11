package com.spacegame.client.ui;

import com.spacegame.client.GameApp;
import com.spacegame.client.profile.Mission;
import com.spacegame.client.profile.MissionBoard;
import com.spacegame.client.profile.PlayerProfile;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.geom.RoundRectangle2D;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;

/**
 * Missions : objectifs quotidiens, hebdomadaires et en ligne. Une mission accomplie se récupère ici et
 * rapporte des jetons, qui servent à acheter des vaisseaux au garage.
 */
@SuppressWarnings("serial")
public final class MissionsScreen extends Screen {

    private final JPanel columns = new JPanel(new GridLayout(1, 3, 18, 0));
    private final JLabel info = UiKit.centered(" ", UiKit.BODY_BOLD, UiKit.GOLD);

    public MissionsScreen(GameApp app) {
        super(app, "Missions", true);
        columns.setOpaque(false);
        JPanel wrap = new JPanel(new GridBagLayout());
        wrap.setOpaque(false);
        JPanel inner = new JPanel(new BorderLayout(0, 12));
        inner.setOpaque(false);
        inner.add(info, BorderLayout.NORTH);
        inner.add(columns, BorderLayout.CENTER);
        wrap.add(inner);
        add(wrap);
    }

    @Override
    public void onShow() {
        info.setText(" ");
        rebuild();
    }

    private void rebuild() {
        columns.removeAll();
        LocalDate today = LocalDate.now();
        for (Mission.Category cat : Mission.Category.values()) {
            columns.add(column(cat, today));
        }
        int claimable = app.profile().claimableCount();
        if (info.getText().isBlank() || info.getForeground() != UiKit.GOLD) {
            info.setForeground(UiKit.MUTED);
            info.setText(claimable > 0
                    ? claimable + " récompense(s) à récupérer !"
                    : "Joue en solo ou en ligne pour faire avancer tes missions.");
        }
        columns.revalidate();
        repaint();
    }

    private JComponent column(Mission.Category cat, LocalDate today) {
        JPanel col = new JPanel();
        col.setOpaque(false);
        col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
        JLabel title = UiKit.label(cat.label, UiKit.H2, UiKit.TEXT);
        JLabel sub = UiKit.label(cat.subtitle + " · " + resetIn(cat), UiKit.SMALL, UiKit.MUTED);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);
        col.add(title);
        col.add(sub);
        col.add(Box.createVerticalStrut(10));
        for (Mission m : MissionBoard.missions(cat, today)) {
            JComponent card = card(m);
            card.setAlignmentX(Component.LEFT_ALIGNMENT);
            col.add(card);
            col.add(Box.createVerticalStrut(10));
        }
        return col;
    }

    private JComponent card(Mission m) {
        PlayerProfile p = app.profile();
        long progress = p.progress(m);
        boolean complete = progress >= m.target();
        boolean claimed = p.isClaimed(m);
        double ratio = m.target() <= 0 ? 1 : (double) progress / m.target();

        JPanel card = new JPanel(new BorderLayout(0, 8)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                UiKit.smooth(g2);
                RoundRectangle2D.Double r = new RoundRectangle2D.Double(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                g2.setColor(complete && !claimed ? new Color(20, 60, 35, 220) : UiKit.PANEL);
                g2.fill(r);
                g2.setColor(complete && !claimed ? UiKit.GREEN : UiKit.BORDER);
                g2.draw(r);
                // Barre de progression
                int bx = 16;
                int by = 46;
                int bw = getWidth() - 32;
                g2.setColor(new Color(255, 255, 255, 25));
                g2.fill(new RoundRectangle2D.Double(bx, by, bw, 10, 10, 10));
                g2.setColor(complete ? UiKit.GREEN : UiKit.CYAN);
                g2.fill(new RoundRectangle2D.Double(bx, by, bw * ratio, 10, 10, 10));
                g2.dispose();
            }
        };
        card.setOpaque(false);
        card.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        Dimension d = new Dimension(330, 120);
        card.setPreferredSize(d);
        card.setMaximumSize(d);

        card.add(UiKit.label(m.text(), UiKit.BODY_BOLD, UiKit.TEXT), BorderLayout.NORTH);
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setOpaque(false);
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.setOpaque(false);
        left.add(UiKit.label(format(progress) + " / " + format(m.target()) + "     ", UiKit.SMALL, UiKit.MUTED));
        left.add(UiKit.label("+" + m.reward() + " jetons", UiKit.BODY_BOLD, UiKit.GOLD));
        bottom.add(left, BorderLayout.WEST);

        UiKit.NeonButton claim = UiKit.button(claimed ? "Récupéré ✓" : complete ? "Récupérer" : "En cours", false);
        claim.setPreferredSize(new Dimension(120, 34));
        claim.setEnabled(complete && !claimed);
        if (complete && !claimed) {
            claim.setAccent(UiKit.GREEN);
        }
        claim.addActionListener(e -> {
            int won = p.claim(m);
            if (won > 0) {
                info.setForeground(UiKit.GOLD);
                info.setText("+" + won + " jetons ! Solde : " + p.tokens() + " jetons");
                rebuild();
            }
        });
        bottom.add(claim, BorderLayout.EAST);
        card.add(bottom, BorderLayout.SOUTH);
        return card;
    }

    private static String format(long v) {
        return String.format("%,d", v).replace(',', ' ').replace(' ', ' ');
    }

    private static String resetIn(Mission.Category cat) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime next = cat == Mission.Category.WEEKLY
                ? now.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atStartOfDay()
                : now.toLocalDate().plusDays(1).atStartOfDay();
        Duration d = Duration.between(now, next);
        long h = d.toHours();
        return h >= 24 ? "encore " + (h / 24) + " j " + (h % 24) + " h" : "encore " + h + " h " + d.toMinutesPart() + " min";
    }
}
