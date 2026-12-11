package com.spacegame.client.render;

import com.spacegame.model.GameSnapshot;
import com.spacegame.model.PickupState;
import com.spacegame.model.ShipState;
import com.spacegame.model.TerritoryState;
import com.spacegame.simulation.GameConfig;
import com.spacegame.simulation.RegionMap;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;

/**
 * Éléments du monde liés aux joueurs : frontières des territoires, balises de conquête, orbes de soin et effets
 * des objets actifs sur les vaisseaux (bouclier, surcharge, postcombustion, nanorobots).
 */
public final class TerritoryRenderer {

    private static final Font LABEL = new Font(Font.SANS_SERIF, Font.BOLD, 13);
    /** Portée de la balise (identique à la règle du serveur). */
    private static final double BEACON_RANGE = 700;

    private TerritoryRenderer() {
    }

    /** Couleur d'un empire : cyan pour le joueur local, une teinte stable par joueur pour les autres. */
    public static Color ownerColor(int ownerId, int localId) {
        if (ownerId == localId) {
            return new Color(90, 220, 255);
        }
        float hue = (float) ((ownerId * 0.61803398875) % 1.0);
        return Color.getHSBColor(hue, 0.65f, 1f);
    }

    /** Frontières et nom des territoires visibles, et balises de conquête. */
    public static void drawTerritories(Graphics2D g, GameSnapshot snap, int localId, double camX, double camY,
                                       double viewW, double viewH, double time) {
        double s = GameConfig.SECTOR_SIZE;
        Rectangle2D.Double view = new Rectangle2D.Double(camX - viewW / 2, camY - viewH / 2, viewW, viewH);
        for (TerritoryState t : snap.territories()) {
            Rectangle2D.Double r = new Rectangle2D.Double(RegionMap.sectorStart(t.sectorX),
                    RegionMap.sectorStart(t.sectorY), s, s);
            if (t.ownerId != 0 && r.intersects(view)) {
                Color c = ownerColor(t.ownerId, localId);
                g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 14 + 4 * t.level));
                g.fill(r);
                g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 150));
                g.setStroke(new BasicStroke(5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f,
                        new float[]{40f, 16f}, (float) (time * 30 % 56)));
                g.draw(r);
                String owner = ownerName(snap, t.ownerId, localId);
                String label = (t.ownerId == localId ? "TON TERRITOIRE" : "TERRITOIRE DE " + owner.toUpperCase())
                        + " · NIVEAU " + t.level;
                g.setFont(LABEL);
                // Le nom suit la caméra le long du bord haut du secteur, pour rester lisible
                double lx = Math.max(r.x + 14, Math.min(r.getMaxX() - 300, camX - 150));
                double ly = r.y + 26;
                if (ly > view.y && ly < view.getMaxY()) {
                    g.drawString(label, (float) lx, (float) ly);
                }
            }
            if (t.capturing() && view.intersects(t.beaconX - BEACON_RANGE, t.beaconY - BEACON_RANGE,
                    BEACON_RANGE * 2, BEACON_RANGE * 2)) {
                drawBeacon(g, t, ownerColor(t.capturerId, localId), time);
            }
        }
    }

    private static String ownerName(GameSnapshot snap, int ownerId, int localId) {
        ShipState s = snap.findShip(ownerId);
        if (s != null) {
            return s.name;
        }
        return ownerId == localId ? "toi" : "joueur " + ownerId;
    }

    private static void drawBeacon(Graphics2D g, TerritoryState t, Color c, double time) {
        double x = t.beaconX;
        double y = t.beaconY;
        g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 70));
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[]{18f, 14f},
                (float) (time * 40 % 32)));
        g.draw(new Ellipse2D.Double(x - BEACON_RANGE, y - BEACON_RANGE, BEACON_RANGE * 2, BEACON_RANGE * 2));
        double pulse = (time * 0.8) % 1.0;
        double pr = 30 + pulse * 140;
        g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) (160 * (1 - pulse))));
        g.setStroke(new BasicStroke(3f));
        g.draw(new Ellipse2D.Double(x - pr, y - pr, pr * 2, pr * 2));
        g.setPaint(new RadialGradientPaint((float) x, (float) y, 60f, new float[]{0f, 1f},
                new Color[]{new Color(255, 255, 255, 230), new Color(c.getRed(), c.getGreen(), c.getBlue(), 0)}));
        g.fill(new Ellipse2D.Double(x - 60, y - 60, 120, 120));
        g.setColor(new Color(255, 255, 255, 60));
        g.setStroke(new BasicStroke(8f));
        g.draw(new Ellipse2D.Double(x - 44, y - 44, 88, 88));
        g.setColor(c);
        g.setStroke(new BasicStroke(8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(x - 44, y - 44, 88, 88, 90, -360 * Math.max(0, Math.min(1, t.captureProgress)),
                Arc2D.OPEN));
    }

    /** Orbes de soin : sphère verte pulsante marquée d'une croix. */
    public static void drawPickups(Graphics2D g, GameSnapshot snap, double time) {
        for (PickupState p : snap.pickups()) {
            drawPickup(g, p, time);
        }
    }

    /** Un orbe de soin (repère du monde). */
    public static void drawPickup(Graphics2D g, PickupState p, double time) {
        {
            double pulse = 0.5 + 0.5 * Math.sin(time * 5 + p.id);
            double r = 11 + 2 * pulse;
            g.setPaint(new RadialGradientPaint((float) p.x, (float) p.y, (float) (r * 2.6), new float[]{0f, 1f},
                    new Color[]{new Color(110, 255, 150, 150), new Color(110, 255, 150, 0)}));
            g.fill(new Ellipse2D.Double(p.x - r * 2.6, p.y - r * 2.6, r * 5.2, r * 5.2));
            g.setColor(new Color(60, 200, 110));
            g.fill(new Ellipse2D.Double(p.x - r, p.y - r, r * 2, r * 2));
            g.setColor(Color.WHITE);
            g.fill(new Rectangle2D.Double(p.x - 2.5, p.y - 7, 5, 14));
            g.fill(new Rectangle2D.Double(p.x - 7, p.y - 2.5, 14, 5));
        }
    }

    /** Effets des objets actifs autour d'un vaisseau. */
    public static void drawShipEffects(Graphics2D g, ShipState s, double time) {
        double r = s.model().radius() * 2.1;
        if (s.overdriveTimer > 0) {
            double pr = r * (0.9 + 0.1 * Math.sin(time * 14));
            g.setPaint(new RadialGradientPaint((float) s.x, (float) s.y, (float) pr, new float[]{0.4f, 1f},
                    new Color[]{new Color(255, 120, 40, 0), new Color(255, 120, 40, 120)}));
            g.fill(new Ellipse2D.Double(s.x - pr, s.y - pr, pr * 2, pr * 2));
        }
        if (s.afterburnerTimer > 0) {
            double bx = s.x - Math.cos(s.angle) * s.model().radius() * 2.2;
            double by = s.y - Math.sin(s.angle) * s.model().radius() * 2.2;
            for (int i = 0; i < 4; i++) {
                double k = 1 + i * 0.9;
                double fr = 9 - i * 1.8 + Math.sin(time * 30 + i) * 1.5;
                double fx = bx - Math.cos(s.angle) * fr * k;
                double fy = by - Math.sin(s.angle) * fr * k;
                g.setColor(new Color(255, 170 - i * 30, 60, 200 - i * 40));
                g.fill(new Ellipse2D.Double(fx - fr, fy - fr, fr * 2, fr * 2));
            }
        }
        if (s.nanoTimer > 0) {
            g.setColor(new Color(110, 255, 160, 200));
            for (int i = 0; i < 6; i++) {
                double a = time * 2.5 + i * Math.PI / 3;
                double d = r * (0.8 + 0.15 * Math.sin(time * 6 + i));
                g.fill(new Ellipse2D.Double(s.x + Math.cos(a) * d - 2.5, s.y + Math.sin(a) * d - 2.5, 5, 5));
            }
        }
        if (s.shieldTimer > 0) {
            double sr = r * 1.05;
            g.setPaint(new RadialGradientPaint((float) s.x, (float) s.y, (float) sr, new float[]{0.55f, 0.95f, 1f},
                    new Color[]{new Color(90, 200, 255, 0), new Color(90, 200, 255, 90), new Color(200, 240, 255, 200)}));
            g.fill(new Ellipse2D.Double(s.x - sr, s.y - sr, sr * 2, sr * 2));
            g.setColor(new Color(200, 240, 255, (int) (140 + 80 * Math.sin(time * 8))));
            g.setStroke(new BasicStroke(1.6f));
            g.draw(new Ellipse2D.Double(s.x - sr, s.y - sr, sr * 2, sr * 2));
        }
    }

    /** Texte de la jauge de conquête affichée en haut de l'écran. */
    public static String captureLabel(TerritoryState t) {
        return "CONQUÊTE · " + RegionMap.shared().sector(t.sectorX, t.sectorY).name() + " · "
                + (int) Math.floor(t.captureProgress * 100) + " %";
    }

    static int textWidth(Graphics2D g, String s) {
        FontMetrics fm = g.getFontMetrics();
        return fm.stringWidth(s);
    }
}
