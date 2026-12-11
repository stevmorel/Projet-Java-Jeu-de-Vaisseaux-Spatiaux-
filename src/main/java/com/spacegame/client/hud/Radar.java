package com.spacegame.client.hud;

import com.spacegame.client.render.CreatureRenderer;
import com.spacegame.client.render.SpaceBackground;
import com.spacegame.model.CreatureState;
import com.spacegame.model.GameSnapshot;
import com.spacegame.model.PointOfInterest;
import com.spacegame.model.Region;
import com.spacegame.model.ShipState;
import com.spacegame.model.ThreatClass;
import com.spacegame.simulation.GameConfig;
import com.spacegame.simulation.RegionMap;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.Shape;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.function.IntPredicate;

/**
 * Radar circulaire du HUD, inspiré des jeux en monde ouvert : nord en haut, régions colorées selon leur
 * difficulté (zones de raid en violet), points pour les joueurs, pirates et créatures (couleur de leur classe),
 * icônes des primes et reliques à portée, point de passage (ramené au bord du cercle quand il est loin)
 * et, autour du cercle, les jauges de vie et de téléportation.
 */
public final class Radar {

    /** Rayon couvert par le radar, en pixels du monde. */
    public static final double RANGE = 2600;

    private static final Font LABEL = new Font(Font.SANS_SERIF, Font.BOLD, 11);
    private static final Font SMALL = new Font(Font.SANS_SERIF, Font.BOLD, 9);
    private static final Color RAID = new Color(200, 70, 255);
    private static final Color WAYPOINT = new Color(255, 215, 60);

    private final RegionMap regions = RegionMap.shared();

    /**
     * @param cx      centre du radar à l'écran
     * @param cy      centre du radar à l'écran
     * @param radius  rayon du radar à l'écran (pixels)
     * @param isDone  vrai si la cible d'identifiant donné a déjà été obtenue aujourd'hui
     */
    public void draw(Graphics2D g, int cx, int cy, int radius, GameSnapshot snap, ShipState me, Waypoint waypoint,
                     IntPredicate isDone, double time) {
        double k = radius / RANGE;
        Ellipse2D.Double disc = new Ellipse2D.Double(cx - radius, cy - radius, radius * 2.0, radius * 2.0);

        // Fond
        g.setPaint(new RadialGradientPaint(cx, cy, radius, new float[]{0f, 1f},
                new Color[]{new Color(10, 24, 44, 235), new Color(4, 10, 22, 235)}));
        g.fill(disc);

        Graphics2D rg = (Graphics2D) g.create();
        rg.clip(disc);
        drawSectors(rg, cx, cy, k, me, snap);
        // Anneaux de distance et réticule
        rg.setStroke(new BasicStroke(1f));
        rg.setColor(new Color(120, 200, 255, 45));
        for (int i = 1; i <= 2; i++) {
            double rr = radius * i / 3.0;
            rg.draw(new Ellipse2D.Double(cx - rr, cy - rr, rr * 2, rr * 2));
        }
        rg.draw(new Line2D.Double(cx - radius, cy, cx + radius, cy));
        rg.draw(new Line2D.Double(cx, cy - radius, cx, cy + radius));
        // Balayage
        double sweep = (time * 1.4) % (Math.PI * 2);
        rg.setColor(new Color(90, 220, 255, 28));
        rg.fill(new Arc2D.Double(cx - radius, cy - radius, radius * 2.0, radius * 2.0,
                -Math.toDegrees(sweep), 40, Arc2D.PIE));

        // Origine (station)
        blipSquare(rg, cx + (0 - me.x) * k, cy + (0 - me.y) * k, 6, Color.WHITE);

        java.util.Set<Integer> liveBounties = new java.util.HashSet<>();
        for (CreatureState c : snap.creatures()) {
            double px = cx + (c.x - me.x) * k;
            double py = cy + (c.y - me.y) * k;
            if (c.bountyId != 0) {
                liveBounties.add(c.bountyId); // la prime est dessinée à la position réelle de la créature
                drawBountyIcon(rg, px, py, 11, CreatureRenderer.classColor(c.threat), c.threat.letter);
                continue;
            }
            double size = 3 + c.threat.ordinal() * 0.9;
            Color cc = CreatureRenderer.classColor(c.threat);
            rg.setColor(cc);
            rg.fill(new Ellipse2D.Double(px - size / 2, py - size / 2, size, size));
            if (c.threat.ordinal() >= ThreatClass.A.ordinal()) {
                rg.setColor(new Color(cc.getRed(), cc.getGreen(), cc.getBlue(),
                        (int) (120 + 100 * Math.sin(time * 6))));
                rg.draw(new Ellipse2D.Double(px - size, py - size, size * 2, size * 2));
            }
        }
        for (ShipState s : snap.ships()) {
            if (!s.alive || s.id == me.id) {
                continue;
            }
            double px = cx + (s.x - me.x) * k;
            double py = cy + (s.y - me.y) * k;
            if (s.bot) {
                blipTriangle(rg, px, py, 5, new Color(255, 80, 60));
            }
        }
        rg.dispose();

        // Éléments ramenés au bord : joueurs, primes, reliques, point de passage
        long day = RegionMap.currentDay();
        for (PointOfInterest poi : regions.pointsOfInterestAround(me.x, me.y, 1, day)) {
            boolean target = waypoint != null && waypoint.poiId() == poi.id();
            if (isDone.test(poi.id()) || target || liveBounties.contains(poi.id())) {
                continue; // la cible du point de passage est représentée par l'épingle
            }
            double[] p = clamp(cx, cy, radius, (poi.x() - me.x) * k, (poi.y() - me.y) * k, 7);
            boolean edge = p[2] > 0;
            if (edge) {
                continue; // seules les cibles à portée apparaissent ; la carte (Tab) montre les autres
            }
            if (poi.type() == PointOfInterest.Type.BOUNTY) {
                drawBountyIcon(g, p[0], p[1], edge ? 9 : 12, CreatureRenderer.classColor(poi.threat()),
                        poi.threat().letter);
            } else {
                drawRelicIcon(g, p[0], p[1], edge ? 7 : 9);
            }
        }
        for (ShipState s : snap.ships()) {
            if (!s.alive || s.bot || s.id == me.id) {
                continue;
            }
            double[] p = clamp(cx, cy, radius, (s.x - me.x) * k, (s.y - me.y) * k, 5);
            g.setColor(new Color(160, 255, 170));
            g.fill(new Ellipse2D.Double(p[0] - 4, p[1] - 4, 8, 8));
            g.setColor(Color.BLACK);
            g.draw(new Ellipse2D.Double(p[0] - 4, p[1] - 4, 8, 8));
        }
        if (waypoint != null) {
            double[] p = clamp(cx, cy, radius, (waypoint.x() - me.x) * k, (waypoint.y() - me.y) * k, 6);
            Graphics2D lg = (Graphics2D) g.create();
            lg.clip(disc);
            lg.setColor(new Color(255, 215, 60, 130));
            lg.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f,
                    new float[]{5f, 5f}, (float) (10 - (time * 20) % 10)));
            lg.draw(new Line2D.Double(cx, cy, p[0], p[1]));
            lg.dispose();
            drawWaypointIcon(g, p[0], p[1], 8);
        }

        // Joueur au centre (flèche orientée)
        Path2D.Double arrow = new Path2D.Double();
        double a = me.angle;
        arrow.moveTo(cx + Math.cos(a) * 9, cy + Math.sin(a) * 9);
        arrow.lineTo(cx + Math.cos(a + 2.5) * 7, cy + Math.sin(a + 2.5) * 7);
        arrow.lineTo(cx + Math.cos(a + Math.PI) * 3, cy + Math.sin(a + Math.PI) * 3);
        arrow.lineTo(cx + Math.cos(a - 2.5) * 7, cy + Math.sin(a - 2.5) * 7);
        arrow.closePath();
        g.setColor(Color.WHITE);
        g.fill(arrow);
        g.setColor(new Color(0, 0, 0, 160));
        g.setStroke(new BasicStroke(1f));
        g.draw(arrow);

        // Bordure, jauges de vie (gauche) et de téléportation (droite)
        g.setStroke(new BasicStroke(2f));
        g.setColor(new Color(20, 30, 50, 230));
        g.draw(disc);
        drawGauges(g, cx, cy, radius, me);

        // Nord et zone actuelle
        g.setFont(LABEL);
        g.setColor(new Color(15, 20, 35, 230));
        g.fill(new Ellipse2D.Double(cx - 9, cy - radius - 9, 18, 18));
        g.setColor(Color.WHITE);
        FontMetrics fm = g.getFontMetrics();
        g.drawString("N", cx - fm.stringWidth("N") / 2f, cy - radius + 4);

        Region r = regions.regionAt(me.x, me.y);
        String zone = r.isRaid() ? "ZONE DE RAID" : r.kind().label;
        g.setFont(SMALL);
        fm = g.getFontMetrics();
        int zw = fm.stringWidth(zone) + 14;
        Color zc = r.isRaid() ? RAID : SpaceBackground.difficultyColor(r.difficulty());
        g.setColor(new Color(10, 15, 30, 220));
        g.fill(new java.awt.geom.RoundRectangle2D.Double(cx - zw / 2.0, cy + radius + 8, zw, 15, 8, 8));
        g.setColor(zc);
        g.drawString(zone, cx - fm.stringWidth(zone) / 2f, cy + radius + 19);
    }

    private void drawSectors(Graphics2D g, int cx, int cy, double k, ShipState me, GameSnapshot snap) {
        int s0x = RegionMap.sectorIndex(me.x - RANGE);
        int s1x = RegionMap.sectorIndex(me.x + RANGE);
        int s0y = RegionMap.sectorIndex(me.y - RANGE);
        int s1y = RegionMap.sectorIndex(me.y + RANGE);
        double size = GameConfig.SECTOR_SIZE * k;
        for (int sx = s0x; sx <= s1x; sx++) {
            for (int sy = s0y; sy <= s1y; sy++) {
                Region r = regions.sector(sx, sy);
                double px = cx + (RegionMap.sectorStart(sx) - me.x) * k;
                double py = cy + (RegionMap.sectorStart(sy) - me.y) * k;
                Rectangle2D.Double tile = new Rectangle2D.Double(px, py, size, size);
                Color c = r.isRaid() ? RAID : SpaceBackground.difficultyColor(r.difficulty());
                g.setColor(SpaceBackground.withAlpha(c, r.isRaid() ? 70 : 38));
                g.fill(tile);
                if (r.isRaid()) {
                    hatch(g, tile, SpaceBackground.withAlpha(RAID, 70), 7);
                }
                g.setColor(SpaceBackground.withAlpha(c, 90));
                g.setStroke(new BasicStroke(1f));
                g.draw(tile);
                com.spacegame.model.TerritoryState t = snap.territoryAt(sx, sy);
                if (t != null && t.ownerId != 0) {
                    Color oc = com.spacegame.client.render.TerritoryRenderer.ownerColor(t.ownerId, me.id);
                    g.setColor(SpaceBackground.withAlpha(oc, 60));
                    g.fill(tile);
                    g.setColor(oc);
                    g.setStroke(new BasicStroke(2f));
                    g.draw(new Rectangle2D.Double(tile.x + 1, tile.y + 1, tile.width - 2, tile.height - 2));
                }
            }
        }
    }

    private void drawGauges(Graphics2D g, int cx, int cy, int radius, ShipState me) {
        double rr = radius + 5;
        Arc2D.Double base = new Arc2D.Double();
        g.setStroke(new BasicStroke(5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        // Vie : arc gauche, de bas en haut
        double hp = me.maxHp <= 0 ? 0 : Math.max(0, Math.min(1, (double) me.hp / me.maxHp));
        base.setArcByCenter(cx, cy, rr, 100, 160, Arc2D.OPEN);
        g.setColor(new Color(255, 255, 255, 30));
        g.draw(base);
        Color hc = hp > 0.5 ? new Color(70, 210, 90) : hp > 0.25 ? new Color(240, 170, 50) : new Color(230, 60, 60);
        g.setColor(hc);
        g.draw(new Arc2D.Double(cx - rr, cy - rr, rr * 2, rr * 2, 260 - 160 * hp, 160 * hp, Arc2D.OPEN));
        // Téléportation : arc droit
        double maxCd = me.model().teleportCooldown();
        double tp = maxCd <= 0 ? 0 : 1 - Math.max(0, Math.min(1, me.teleportCooldown / maxCd));
        g.setColor(new Color(255, 255, 255, 30));
        g.draw(new Arc2D.Double(cx - rr, cy - rr, rr * 2, rr * 2, -80, 160, Arc2D.OPEN));
        g.setColor(tp >= 1 ? new Color(90, 220, 255) : new Color(60, 120, 190));
        g.draw(new Arc2D.Double(cx - rr, cy - rr, rr * 2, rr * 2, -80, 160 * tp, Arc2D.OPEN));
    }

    /**
     * Ramène un point relatif (dx, dy) à l'intérieur du cercle.
     * @return {x, y, 1 si ramené au bord sinon 0}
     */
    private static double[] clamp(int cx, int cy, int radius, double dx, double dy, double inset) {
        double d = Math.hypot(dx, dy);
        double max = radius - inset;
        if (d <= max) {
            return new double[]{cx + dx, cy + dy, 0};
        }
        return new double[]{cx + dx / d * max, cy + dy / d * max, 1};
    }

    // ------------------------------------------------------------------------------------------
    // Icônes partagées avec la carte
    // ------------------------------------------------------------------------------------------

    /** Icône de prime : écusson rouge cerclé de la couleur de la classe, avec la lettre de la classe. */
    public static void drawBountyIcon(Graphics2D g, double x, double y, double size, Color classColor, String letter) {
        Path2D.Double shield = new Path2D.Double();
        shield.moveTo(x, y - size);
        shield.lineTo(x + size * 0.85, y - size * 0.55);
        shield.lineTo(x + size * 0.7, y + size * 0.45);
        shield.lineTo(x, y + size);
        shield.lineTo(x - size * 0.7, y + size * 0.45);
        shield.lineTo(x - size * 0.85, y - size * 0.55);
        shield.closePath();
        g.setColor(new Color(150, 20, 30));
        g.fill(shield);
        g.setStroke(new BasicStroke(1.8f));
        g.setColor(classColor);
        g.draw(shield);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, (int) Math.max(8, size * 1.1)));
        FontMetrics fm = g.getFontMetrics();
        g.setColor(Color.WHITE);
        g.drawString(letter, (float) (x - fm.stringWidth(letter) / 2.0), (float) (y + fm.getAscent() * 0.38));
    }

    /** Icône de relique : losange cyan lumineux. */
    public static void drawRelicIcon(Graphics2D g, double x, double y, double size) {
        Path2D.Double d = new Path2D.Double();
        d.moveTo(x, y - size);
        d.lineTo(x + size * 0.75, y);
        d.lineTo(x, y + size);
        d.lineTo(x - size * 0.75, y);
        d.closePath();
        g.setColor(new Color(80, 230, 255));
        g.fill(d);
        g.setStroke(new BasicStroke(1.4f));
        g.setColor(Color.WHITE);
        g.draw(d);
    }

    /** Icône du point de passage : épingle jaune. */
    public static void drawWaypointIcon(Graphics2D g, double x, double y, double size) {
        Path2D.Double pin = new Path2D.Double();
        pin.moveTo(x, y + size);
        pin.curveTo(x - size * 1.2, y - size * 0.2, x - size * 0.6, y - size * 1.3, x, y - size * 1.3);
        pin.curveTo(x + size * 0.6, y - size * 1.3, x + size * 1.2, y - size * 0.2, x, y + size);
        pin.closePath();
        g.setColor(WAYPOINT);
        g.fill(pin);
        g.setStroke(new BasicStroke(1.4f));
        g.setColor(new Color(60, 40, 0));
        g.draw(pin);
        g.fill(new Ellipse2D.Double(x - size * 0.3, y - size * 0.75, size * 0.6, size * 0.6));
    }

    static void hatch(Graphics2D g, Shape area, Color color, double step) {
        Graphics2D hg = (Graphics2D) g.create();
        hg.clip(area);
        hg.setColor(color);
        hg.setStroke(new BasicStroke(1f));
        Rectangle2D b = area.getBounds2D();
        for (double off = -b.getHeight(); off < b.getWidth(); off += step) {
            hg.draw(new Line2D.Double(b.getX() + off, b.getMaxY(), b.getX() + off + b.getHeight(), b.getY()));
        }
        hg.dispose();
    }

    private static void blipSquare(Graphics2D g, double x, double y, double size, Color c) {
        g.setColor(c);
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new Rectangle2D.Double(x - size / 2, y - size / 2, size, size));
    }

    private static void blipTriangle(Graphics2D g, double x, double y, double size, Color c) {
        Path2D.Double t = new Path2D.Double();
        t.moveTo(x, y - size);
        t.lineTo(x + size, y + size * 0.8);
        t.lineTo(x - size, y + size * 0.8);
        t.closePath();
        g.setColor(c);
        g.fill(t);
    }
}
