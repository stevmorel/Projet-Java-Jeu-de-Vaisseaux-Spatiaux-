package com.spacegame.client.ui;

import com.spacegame.client.GameApp;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Random;
import javax.swing.KeyStroke;
import javax.swing.AbstractAction;

/**
 * Base des écrans du menu : fond spatial animé (étoiles en parallaxe et nébuleuses), barre du haut avec bouton
 * Retour, titre de l'écran et solde de jetons. Échap revient au menu principal.
 */
@SuppressWarnings("serial")
public abstract class Screen extends JPanel {

    protected final GameApp app;
    private final Timer animation;
    private final double[][] stars;
    private double time;
    private final String title;

    protected Screen(GameApp app, String title, boolean withBackButton) {
        super(new BorderLayout());
        this.app = app;
        this.title = title;
        setBackground(UiKit.BG);
        setFocusable(true);

        Random r = new Random(7);
        stars = new double[220][4];
        for (double[] s : stars) {
            s[0] = r.nextDouble();
            s[1] = r.nextDouble();
            s[2] = 0.15 + r.nextDouble() * 0.85; // profondeur (vitesse de défilement)
            s[3] = r.nextDouble();
        }

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(16, 20, 0, 20));
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.setOpaque(false);
        if (withBackButton) {
            UiKit.NeonButton back = UiKit.button("← Retour", false);
            back.setPreferredSize(new java.awt.Dimension(130, 38));
            back.addActionListener(e -> app.showMenu());
            left.add(back);
            getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "back");
            getActionMap().put("back", new AbstractAction() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    app.showMenu();
                }
            });
        }
        header.add(left, BorderLayout.WEST);
        if (title != null) {
            header.add(UiKit.centered(title, UiKit.H1, UiKit.TEXT), BorderLayout.CENTER);
        }
        JComponent tokens = new TokenBadge();
        header.add(tokens, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        animation = new Timer(33, e -> {
            time += 0.033;
            repaint();
        });
    }

    /** Appelé à chaque affichage de l'écran : rafraîchir les données (jetons, missions…). */
    public void onShow() {
    }

    @Override
    public void addNotify() {
        super.addNotify();
        animation.start();
    }

    @Override
    public void removeNotify() {
        animation.stop();
        super.removeNotify();
    }

    protected double time() {
        return time;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        UiKit.smooth(g2);
        int w = getWidth();
        int h = getHeight();
        g2.setColor(UiKit.BG);
        g2.fillRect(0, 0, w, h);
        paintNebula(g2, w * 0.22, h * 0.30, Math.max(w, h) * 0.45, new Color(80, 40, 160));
        paintNebula(g2, w * 0.80, h * 0.75, Math.max(w, h) * 0.50, new Color(20, 90, 150));
        paintNebula(g2, w * 0.65, h * 0.15, Math.max(w, h) * 0.30, new Color(150, 40, 90));
        for (double[] s : stars) {
            double x = ((s[0] - time * 0.012 * s[2]) % 1 + 1) % 1 * w;
            double y = s[1] * h;
            double size = 0.8 + s[2] * 2.2;
            int a = (int) (80 + 150 * s[2] * (0.75 + 0.25 * Math.sin(time * 2 + s[3] * 10)));
            g2.setColor(new Color(220, 230, 255, Math.min(255, a)));
            g2.fill(new Ellipse2D.Double(x, y, size, size));
        }
        g2.dispose();
    }

    private static void paintNebula(Graphics2D g, double x, double y, double r, Color c) {
        g.setPaint(new RadialGradientPaint(new Point2D.Double(x, y), (float) r, new float[]{0f, 1f},
                new Color[]{new Color(c.getRed(), c.getGreen(), c.getBlue(), 70), new Color(0, 0, 0, 0)}));
        g.fill(new Ellipse2D.Double(x - r, y - r, r * 2, r * 2));
    }

    /** Solde de jetons en haut à droite. */
    private final class TokenBadge extends JComponent {
        TokenBadge() {
            setPreferredSize(new java.awt.Dimension(170, 38));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            UiKit.smooth(g2);
            String text = String.format("%,d", app.profile().tokens()).replace(',', ' ');
            g2.setColor(new Color(255, 255, 255, 18));
            g2.fill(new RoundRectangle2D.Double(1, 1, getWidth() - 2, getHeight() - 2, 36, 36));
            g2.setColor(new Color(255, 205, 80, 140));
            g2.draw(new RoundRectangle2D.Double(1, 1, getWidth() - 2, getHeight() - 2, 36, 36));
            drawToken(g2, 22, getHeight() / 2.0, 11);
            g2.setFont(UiKit.H2);
            g2.setColor(UiKit.GOLD);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(text, getWidth() - 16 - fm.stringWidth(text), (getHeight() + fm.getAscent()) / 2 - 3);
            g2.dispose();
        }
    }

    /** Dessine l'icône de jeton (pièce dorée). */
    public static void drawToken(Graphics2D g, double cx, double cy, double r) {
        g.setPaint(new RadialGradientPaint(new Point2D.Double(cx - r * 0.3, cy - r * 0.3), (float) (r * 1.4),
                new float[]{0f, 1f}, new Color[]{new Color(255, 240, 160), new Color(200, 130, 20)}));
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        g.setColor(new Color(130, 80, 10));
        g.draw(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, (int) (r * 1.2)));
        FontMetrics fm = g.getFontMetrics();
        g.drawString("J", (float) (cx - fm.stringWidth("J") / 2.0), (float) (cy + fm.getAscent() / 2.0 - 2));
    }

    /** Titre de l'écran (pour les sous-classes). */
    protected String title() {
        return title;
    }
}
