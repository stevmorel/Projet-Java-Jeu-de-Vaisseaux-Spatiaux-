package com.spacegame.client.hud;

import com.spacegame.client.profile.PlayerProfile;
import com.spacegame.model.ItemType;
import com.spacegame.model.ShipState;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

/**
 * Barre d'inventaire du HUD (touches 1 à 6) : icône de chaque objet, quantité, recharge et effet actif.
 */
public final class Hotbar {

    private static final int SLOT = 52;
    private static final int GAP = 8;
    private static final Font KEY = new Font(Font.SANS_SERIF, Font.BOLD, 11);
    private static final Font COUNT = new Font(Font.SANS_SERIF, Font.BOLD, 13);

    private final double[] cooldowns = new double[ItemType.values().length];
    /** Touche ou bouton affiché sur chaque case (selon le mode de commande). */
    private final String[] keyLabels = {"1", "2", "3", "4", "5", "6"};

    /** Libellés des touches des cases 1 à 6. */
    public void setKeyLabels(String[] labels) {
        for (int i = 0; i < keyLabels.length && i < labels.length; i++) {
            keyLabels[i] = labels[i];
        }
    }

    /** Le serveur a confirmé l'activation : démarre l'affichage de la recharge. */
    public void onUsed(ItemType item) {
        cooldowns[item.ordinal()] = item.cooldown;
    }

    public void update(double dt) {
        for (int i = 0; i < cooldowns.length; i++) {
            cooldowns[i] = Math.max(0, cooldowns[i] - dt);
        }
    }

    public boolean ready(ItemType item) {
        return cooldowns[item.ordinal()] <= 0;
    }

    /** Largeur totale de la barre. */
    public static int width() {
        int n = ItemType.values().length;
        return n * SLOT + (n - 1) * GAP;
    }

    public void draw(Graphics2D g, int x, int y, PlayerProfile profile, ShipState me) {
        for (ItemType item : ItemType.values()) {
            int sx = x + item.ordinal() * (SLOT + GAP);
            int count = profile == null ? 0 : profile.itemCount(item);
            boolean owned = count > 0;
            boolean active = me != null && isActive(item, me);
            RoundRectangle2D.Double box = new RoundRectangle2D.Double(sx, y, SLOT, SLOT, 12, 12);
            g.setColor(new Color(8, 14, 32, 200));
            g.fill(box);
            Color c = new Color(item.color);
            g.setStroke(new BasicStroke(active ? 2.6f : 1.3f));
            g.setColor(active ? c : owned ? new Color(c.getRed(), c.getGreen(), c.getBlue(), 160)
                    : new Color(255, 255, 255, 40));
            g.draw(box);

            Graphics2D ig = (Graphics2D) g.create();
            if (!owned) {
                ig.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 0.3f));
            }
            drawIcon(ig, item, sx + SLOT / 2.0, y + SLOT / 2.0 + 2, 15);
            ig.dispose();

            double cd = cooldowns[item.ordinal()];
            if (cd > 0 && item.cooldown > 0) {
                double ratio = cd / item.cooldown;
                g.setColor(new Color(0, 0, 0, 150));
                Graphics2D cg = (Graphics2D) g.create();
                cg.clip(box);
                cg.fill(new Arc2D.Double(sx - 10, y - 10, SLOT + 20, SLOT + 20, 90, 360 * ratio, Arc2D.PIE));
                cg.dispose();
                if (item.skill) {
                    g.setFont(COUNT);
                    g.setColor(Color.WHITE);
                    String t = String.valueOf((int) Math.ceil(cd));
                    FontMetrics fm = g.getFontMetrics();
                    g.drawString(t, sx + (SLOT - fm.stringWidth(t)) / 2f, y + SLOT / 2f + 5);
                }
            }

            g.setFont(KEY);
            g.setColor(new Color(200, 210, 235));
            String key = keyLabels[Math.min(keyLabels.length - 1, item.slot() - 1)];
            if (key.length() > 7) {
                key = key.substring(0, 7);
            }
            g.drawString(key, sx + 5, y + 13);
            if (owned) {
                String n = item.skill ? "∞" : "x" + count;
                g.setFont(COUNT);
                FontMetrics fm = g.getFontMetrics();
                g.setColor(Color.WHITE);
                g.drawString(n, sx + SLOT - fm.stringWidth(n) - 5, y + SLOT - 5);
            }
        }
    }

    private static boolean isActive(ItemType item, ShipState me) {
        return switch (item) {
            case SHIELD -> me.shieldTimer > 0;
            case OVERDRIVE -> me.overdriveTimer > 0;
            case AFTERBURNER -> me.afterburnerTimer > 0;
            case NANO_REPAIR -> me.nanoTimer > 0;
            default -> false;
        };
    }

    /** Icône vectorielle d'un objet (barre d'inventaire, boutique). */
    public static void drawIcon(Graphics2D g, ItemType item, double cx, double cy, double r) {
        Color c = new Color(item.color);
        g.setStroke(new BasicStroke((float) Math.max(2, r * 0.18), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (item) {
            case REPAIR_KIT -> {
                g.setColor(Color.WHITE);
                g.fill(new RoundRectangle2D.Double(cx - r, cy - r * 0.8, r * 2, r * 1.6, r * 0.5, r * 0.5));
                g.setColor(c);
                g.fill(new Rectangle2D.Double(cx - r * 0.18, cy - r * 0.6, r * 0.36, r * 1.2));
                g.fill(new Rectangle2D.Double(cx - r * 0.6, cy - r * 0.18, r * 1.2, r * 0.36));
            }
            case SHIELD -> {
                Path2D.Double p = new Path2D.Double();
                p.moveTo(cx, cy - r);
                p.lineTo(cx + r * 0.85, cy - r * 0.6);
                p.quadTo(cx + r * 0.8, cy + r * 0.5, cx, cy + r);
                p.quadTo(cx - r * 0.8, cy + r * 0.5, cx - r * 0.85, cy - r * 0.6);
                p.closePath();
                g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 120));
                g.fill(p);
                g.setColor(c);
                g.draw(p);
            }
            case OVERDRIVE -> {
                Path2D.Double bolt = new Path2D.Double();
                bolt.moveTo(cx + r * 0.2, cy - r);
                bolt.lineTo(cx - r * 0.6, cy + r * 0.1);
                bolt.lineTo(cx - r * 0.05, cy + r * 0.1);
                bolt.lineTo(cx - r * 0.25, cy + r);
                bolt.lineTo(cx + r * 0.6, cy - r * 0.15);
                bolt.lineTo(cx + r * 0.05, cy - r * 0.15);
                bolt.closePath();
                g.setColor(c);
                g.fill(bolt);
            }
            case AFTERBURNER -> {
                g.setColor(c);
                for (int i = 0; i < 3; i++) {
                    double ox = cx - r * 0.7 + i * r * 0.55;
                    Path2D.Double chevron = new Path2D.Double();
                    chevron.moveTo(ox, cy - r * 0.7);
                    chevron.lineTo(ox + r * 0.45, cy);
                    chevron.lineTo(ox, cy + r * 0.7);
                    g.draw(chevron);
                }
            }
            case SHOCKWAVE -> {
                g.setColor(c);
                g.fill(new Ellipse2D.Double(cx - r * 0.3, cy - r * 0.3, r * 0.6, r * 0.6));
                g.draw(new Ellipse2D.Double(cx - r * 0.65, cy - r * 0.65, r * 1.3, r * 1.3));
                g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 140));
                g.draw(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
            }
            case NANO_REPAIR -> {
                g.setColor(c);
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3;
                    g.draw(new Line2D.Double(cx, cy, cx + Math.cos(a) * r * 0.9, cy + Math.sin(a) * r * 0.9));
                    g.fill(new Ellipse2D.Double(cx + Math.cos(a) * r * 0.9 - r * 0.15, cy + Math.sin(a) * r * 0.9 - r * 0.15,
                            r * 0.3, r * 0.3));
                }
                g.setColor(Color.WHITE);
                g.fill(new Ellipse2D.Double(cx - r * 0.25, cy - r * 0.25, r * 0.5, r * 0.5));
            }
            default -> {
            }
        }
    }
}
