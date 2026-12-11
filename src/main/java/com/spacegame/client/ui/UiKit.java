package com.spacegame.client.ui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;

/** Style commun des écrans du menu : couleurs, polices, boutons lumineux, champs de saisie. */
public final class UiKit {

    public static final Color BG = new Color(5, 8, 22);
    public static final Color PANEL = new Color(12, 20, 44, 210);
    public static final Color BORDER = new Color(90, 160, 255, 110);
    public static final Color CYAN = new Color(90, 220, 255);
    public static final Color GOLD = new Color(255, 205, 80);
    public static final Color GREEN = new Color(110, 240, 140);
    public static final Color RED = new Color(255, 100, 90);
    public static final Color TEXT = new Color(228, 236, 255);
    public static final Color MUTED = new Color(150, 165, 200);

    public static final Font TITLE = new Font(Font.SANS_SERIF, Font.BOLD, 54);
    public static final Font H1 = new Font(Font.SANS_SERIF, Font.BOLD, 30);
    public static final Font H2 = new Font(Font.SANS_SERIF, Font.BOLD, 20);
    public static final Font BODY = new Font(Font.SANS_SERIF, Font.PLAIN, 15);
    public static final Font BODY_BOLD = new Font(Font.SANS_SERIF, Font.BOLD, 15);
    public static final Font SMALL = new Font(Font.SANS_SERIF, Font.PLAIN, 13);

    private UiKit() {
    }

    public static JLabel label(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    public static JLabel centered(String text, Font font, Color color) {
        JLabel l = label(text, font, color);
        l.setHorizontalAlignment(SwingConstants.CENTER);
        l.setAlignmentX(JComponent.CENTER_ALIGNMENT);
        return l;
    }

    public static JTextField field(String text, int columns) {
        JTextField f = new JTextField(text, columns);
        f.setFont(BODY);
        f.setForeground(TEXT);
        f.setCaretColor(CYAN);
        f.setBackground(new Color(20, 30, 60));
        f.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(BORDER),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)));
        return f;
    }

    /** Bouton principal (bleu lumineux) ou secondaire (transparent). */
    public static NeonButton button(String text, boolean primary) {
        return new NeonButton(text, primary);
    }

    /** Dessine un panneau arrondi semi-transparent. */
    public static void panel(Graphics2D g, double x, double y, double w, double h) {
        RoundRectangle2D.Double r = new RoundRectangle2D.Double(x, y, w, h, 18, 18);
        g.setColor(PANEL);
        g.fill(r);
        g.setColor(BORDER);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(r);
    }

    public static void smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    /** Bouton arrondi avec halo au survol, dessiné en Java 2D. */
    @SuppressWarnings("serial")
    public static final class NeonButton extends JButton {
        private final boolean primary;
        private boolean hover;
        private String badge;
        private Color accent = CYAN;

        NeonButton(String text, boolean primary) {
            super(text);
            this.primary = primary;
            addActionListener(e -> com.spacegame.client.audio.Sound.play(com.spacegame.client.audio.Sfx.UI_CLICK, 0.6, 0));
            setFont(primary ? H2 : BODY_BOLD);
            setForeground(Color.WHITE);
            setContentAreaFilled(false);
            setFocusPainted(false);
            setBorderPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(primary ? 320 : 220, primary ? 52 : 42));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    if (isEnabled()) {
                        com.spacegame.client.audio.Sound.play(com.spacegame.client.audio.Sfx.UI_HOVER, 0.25, 0);
                    }
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        /** Pastille (ex. nombre de récompenses à récupérer) ; {@code null} pour la masquer. */
        public void setBadge(String value) {
            badge = value;
            repaint();
        }

        public void setAccent(Color color) {
            accent = color;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            smooth(g2);
            int w = getWidth();
            int h = getHeight();
            RoundRectangle2D.Double r = new RoundRectangle2D.Double(2, 2, w - 4, h - 4, h - 8, h - 8);
            boolean enabled = isEnabled();
            if (primary && enabled) {
                g2.setPaint(new GradientPaint(0, 0, hover ? new Color(70, 170, 255) : new Color(40, 120, 210),
                        0, h, hover ? new Color(30, 100, 200) : new Color(20, 70, 150)));
            } else {
                g2.setColor(enabled ? new Color(255, 255, 255, hover ? 45 : 18) : new Color(255, 255, 255, 8));
            }
            g2.fill(r);
            if (hover && enabled) {
                g2.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 60));
                g2.setStroke(new BasicStroke(5f));
                g2.draw(r);
            }
            g2.setStroke(new BasicStroke(1.4f));
            g2.setColor(enabled ? (primary || hover ? accent : BORDER) : new Color(255, 255, 255, 30));
            g2.draw(r);

            g2.setFont(getFont());
            FontMetrics fm = g2.getFontMetrics();
            g2.setColor(enabled ? getForeground() : new Color(255, 255, 255, 80));
            String t = getText();
            g2.drawString(t, (w - fm.stringWidth(t)) / 2, (h + fm.getAscent() - fm.getDescent()) / 2);

            if (badge != null) {
                g2.setFont(SMALL.deriveFont(Font.BOLD));
                FontMetrics bm = g2.getFontMetrics();
                int bw = Math.max(22, bm.stringWidth(badge) + 12);
                g2.setColor(RED);
                g2.fill(new RoundRectangle2D.Double(w - bw - 6, 4, bw, 20, 20, 20));
                g2.setColor(Color.WHITE);
                g2.drawString(badge, w - bw - 6 + (bw - bm.stringWidth(badge)) / 2, 19);
            }
            g2.dispose();
        }
    }
}
