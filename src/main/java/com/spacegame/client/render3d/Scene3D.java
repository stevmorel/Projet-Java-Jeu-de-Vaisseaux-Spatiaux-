package com.spacegame.client.render3d;

import com.spacegame.client.render.CreatureRenderer;
import com.spacegame.client.render.ShipRenderer;
import com.spacegame.client.render.TerritoryRenderer;
import com.spacegame.model.AsteroidState;
import com.spacegame.model.CreatureSpecies;
import com.spacegame.model.CreatureState;
import com.spacegame.model.GameSnapshot;
import com.spacegame.model.ShipState;
import com.spacegame.model.TerritoryState;
import com.spacegame.simulation.GameConfig;
import com.spacegame.simulation.RegionMap;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.HashMap;
import java.util.Map;

/**
 * Rendu 3D du monde de jeu en Java pur : sol quadrillé avec les territoires, ombres portées, vaisseaux, rochers et
 * créatures en volume, colonnes de lumière. La partie se joue toujours sur le plan z = 0 (physique 2D inchangée) :
 * seule la façon de la montrer change.
 */
public final class Scene3D {

    /** Hauteur du sol (grille et territoires), sous le plan de jeu. */
    public static final double GROUND_Z = -170;
    private static final double GRID_STEP = 500;
    private static final double BEACON_RANGE = 700;
    /** Les vaisseaux sont un peu grossis en 3D pour rester lisibles malgré la perspective. */
    private static final double SHIP_SCALE_3D = 1.15;
    private static final Font LABEL = new Font(Font.SANS_SERIF, Font.BOLD, 13);

    private final MeshPainter painter = new MeshPainter();
    private final Models3D models = new Models3D();
    /** Inclinaison des vaisseaux en virage : id -> {dernier angle, roulis, dernier temps}. */
    private final Map<Integer, double[]> banking = new HashMap<>();
    private final double[] p = new double[3];
    private final double[] q = new double[3];

    public Models3D models() {
        return models;
    }

    // ------------------------------------------------------------------------------------------
    // Sol
    // ------------------------------------------------------------------------------------------

    /** Grille du sol, frontières des secteurs et territoires des joueurs, balises de conquête. */
    public void drawGround(Graphics2D g, Camera3D cam, GameSnapshot snap, int localId, double time) {
        double[] b = cam.planeBounds(GROUND_Z);
        double minX = b[0] - GRID_STEP;
        double minY = b[1] - GRID_STEP;
        double maxX = b[2] + GRID_STEP;
        double maxY = b[3] + GRID_STEP;
        Graphics2D gg = (Graphics2D) g.create();
        try {
            if (snap != null) {
                drawTerritories(gg, cam, snap, localId, time, minX, minY, maxX, maxY);
            }
            gg.setStroke(new BasicStroke(1f));
            for (double x = Math.floor(minX / GRID_STEP) * GRID_STEP; x <= maxX; x += GRID_STEP) {
                boolean sector = Math.abs(Math.IEEEremainder(x, GameConfig.SECTOR_SIZE)) < 1;
                gg.setColor(sector ? new Color(90, 150, 230, 85) : new Color(70, 110, 180, 34));
                gg.setStroke(new BasicStroke(sector ? 2f : 1f));
                groundLine(gg, cam, x, minY, x, maxY);
            }
            for (double y = Math.floor(minY / GRID_STEP) * GRID_STEP; y <= maxY; y += GRID_STEP) {
                boolean sector = Math.abs(Math.IEEEremainder(y, GameConfig.SECTOR_SIZE)) < 1;
                gg.setColor(sector ? new Color(90, 150, 230, 85) : new Color(70, 110, 180, 34));
                gg.setStroke(new BasicStroke(sector ? 2f : 1f));
                groundLine(gg, cam, minX, y, maxX, y);
            }
        } finally {
            gg.dispose();
        }
    }

    private void groundLine(Graphics2D g, Camera3D cam, double x0, double y0, double x1, double y1) {
        if (cam.project(x0, y0, GROUND_Z, p) && cam.project(x1, y1, GROUND_Z, q)) {
            g.draw(new Line2D.Double(p[0], p[1], q[0], q[1]));
        }
    }

    private void drawTerritories(Graphics2D g, Camera3D cam, GameSnapshot snap, int localId, double time,
                                 double minX, double minY, double maxX, double maxY) {
        double s = GameConfig.SECTOR_SIZE;
        Rectangle2D.Double view = new Rectangle2D.Double(minX, minY, maxX - minX, maxY - minY);
        for (TerritoryState t : snap.territories()) {
            Rectangle2D.Double r = new Rectangle2D.Double(RegionMap.sectorStart(t.sectorX),
                    RegionMap.sectorStart(t.sectorY), s, s);
            if (t.ownerId != 0 && r.intersects(view)) {
                Color c = TerritoryRenderer.ownerColor(t.ownerId, localId);
                Rectangle2D clip = r.createIntersection(view);
                g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 22 + 6 * t.level));
                g.fill(cam.projectShape(clip, GROUND_Z));
                g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 170));
                g.setStroke(new BasicStroke(4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f,
                        new float[]{26f, 12f}, (float) (time * 30 % 38)));
                // Chaque bord n'est tracé que sur sa partie visible (pas de faux bord au bord de l'écran)
                edge(g, cam, r.x, r.y, r.getMaxX(), r.y, view);
                edge(g, cam, r.x, r.getMaxY(), r.getMaxX(), r.getMaxY(), view);
                edge(g, cam, r.x, r.y, r.x, r.getMaxY(), view);
                edge(g, cam, r.getMaxX(), r.y, r.getMaxX(), r.getMaxY(), view);
                String owner = ownerName(snap, t.ownerId, localId);
                String label = (t.ownerId == localId ? "TON TERRITOIRE" : "TERRITOIRE DE " + owner.toUpperCase())
                        + " · NIVEAU " + t.level;
                double lx = Math.max(r.x + 200, Math.min(r.getMaxX() - 200, (minX + maxX) / 2));
                if (cam.project(lx, r.y + 70, GROUND_Z, p) && p[1] > 60 && p[1] < cam.height() - 40) {
                    g.setFont(LABEL);
                    FontMetrics fm = g.getFontMetrics();
                    g.drawString(label, (float) (p[0] - fm.stringWidth(label) / 2.0), (float) p[1]);
                }
            }
            if (t.capturing() && view.intersects(t.beaconX - BEACON_RANGE, t.beaconY - BEACON_RANGE,
                    BEACON_RANGE * 2, BEACON_RANGE * 2)) {
                drawBeacon(g, cam, t, TerritoryRenderer.ownerColor(t.capturerId, localId), time);
            }
        }
    }

    private void edge(Graphics2D g, Camera3D cam, double x0, double y0, double x1, double y1, Rectangle2D view) {
        double ax = Math.max(Math.min(x0, x1), view.getMinX());
        double bx = Math.min(Math.max(x0, x1), view.getMaxX());
        double ay = Math.max(Math.min(y0, y1), view.getMinY());
        double by = Math.min(Math.max(y0, y1), view.getMaxY());
        if (ax > bx || ay > by) {
            return;
        }
        groundLine(g, cam, ax, ay, bx, by);
    }

    private static String ownerName(GameSnapshot snap, int ownerId, int localId) {
        ShipState s = snap.findShip(ownerId);
        if (s != null) {
            return s.name;
        }
        return ownerId == localId ? "toi" : "joueur " + ownerId;
    }

    /** Balise de conquête : zone au sol, colonne de lumière et anneau de progression au niveau du jeu. */
    private void drawBeacon(Graphics2D g, Camera3D cam, TerritoryState t, Color c, double time) {
        double x = t.beaconX;
        double y = t.beaconY;
        g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 90));
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[]{18f, 14f},
                (float) (time * 40 % 32)));
        g.draw(cam.projectShape(new Ellipse2D.Double(x - BEACON_RANGE, y - BEACON_RANGE, BEACON_RANGE * 2,
                BEACON_RANGE * 2), GROUND_Z));
        double pulse = (time * 0.8) % 1.0;
        double pr = 30 + pulse * 160;
        g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) (170 * (1 - pulse))));
        g.setStroke(new BasicStroke(3f));
        g.draw(cam.projectShape(new Ellipse2D.Double(x - pr, y - pr, pr * 2, pr * 2), GROUND_Z));
        drawPillar(g, cam, x, y, c, 140, time);
        Graphics2D dg = cam.decal(g, x, y, 0);
        try {
            dg.setPaint(new RadialGradientPaint((float) x, (float) y, 60f, new float[]{0f, 1f},
                    new Color[]{new Color(255, 255, 255, 230), new Color(c.getRed(), c.getGreen(), c.getBlue(), 0)}));
            dg.fill(new Ellipse2D.Double(x - 60, y - 60, 120, 120));
            dg.setColor(new Color(255, 255, 255, 70));
            dg.setStroke(new BasicStroke(8f));
            dg.draw(new Ellipse2D.Double(x - 44, y - 44, 88, 88));
            dg.setColor(c);
            dg.setStroke(new BasicStroke(8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            dg.draw(new Arc2D.Double(x - 44, y - 44, 88, 88, 90, -360 * Math.max(0, Math.min(1, t.captureProgress)),
                    Arc2D.OPEN));
        } finally {
            dg.dispose();
        }
    }

    /** Colonne de lumière verticale, du sol jusqu'à {@code height} au-dessus du plan de jeu. */
    public void drawPillar(Graphics2D g, Camera3D cam, double x, double y, Color c, double height, double time) {
        if (!cam.project(x, y, GROUND_Z, p) || !cam.project(x, y, height, q)) {
            return;
        }
        double w = Math.max(3, 9 * cam.scaleAt(x, y, 0));
        double flicker = 0.85 + 0.15 * Math.sin(time * 7 + x);
        Graphics2D pg = (Graphics2D) g.create();
        try {
            pg.setPaint(new GradientPaint((float) p[0], (float) p[1],
                    new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) (150 * flicker)),
                    (float) q[0], (float) q[1], new Color(c.getRed(), c.getGreen(), c.getBlue(), 0)));
            pg.setStroke(new BasicStroke((float) (w * 2.4), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
            pg.draw(new Line2D.Double(p[0], p[1], q[0], q[1]));
            pg.setPaint(new GradientPaint((float) p[0], (float) p[1], new Color(255, 255, 255, (int) (190 * flicker)),
                    (float) q[0], (float) q[1], new Color(255, 255, 255, 0)));
            pg.setStroke(new BasicStroke((float) (w * 0.6), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
            pg.draw(new Line2D.Double(p[0], p[1], q[0], q[1]));
            // Tache lumineuse au sol
            pg.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 60));
            pg.fill(cam.projectShape(new Ellipse2D.Double(x - 40, y - 40, 80, 80), GROUND_Z));
        } finally {
            pg.dispose();
        }
    }

    // ------------------------------------------------------------------------------------------
    // Ombres et lueurs
    // ------------------------------------------------------------------------------------------

    /** Ombre portée sur le sol (légèrement décalée par la lumière). */
    public void drawShadow(Graphics2D g, Camera3D cam, double x, double y, double radius) {
        double sx = x + 0.28 * (-GROUND_Z) * 0.35;
        double sy = y + 0.45 * (-GROUND_Z) * 0.35;
        Path2D.Double shadow = cam.projectShape(new Ellipse2D.Double(sx - radius, sy - radius * 0.85, radius * 2,
                radius * 1.7), GROUND_Z);
        g.setColor(new Color(0, 0, 0, 95));
        g.fill(shadow);
    }

    /** Halo lumineux (projectiles, réacteurs, étincelles) : disque dégradé à l'écran. */
    public void glow(Graphics2D g, Camera3D cam, double x, double y, double z, double radius, Color c, int alpha) {
        if (!cam.project(x, y, z, p)) {
            return;
        }
        double r = Math.max(1, radius * cam.focalScale(p[2]));
        g.setPaint(new RadialGradientPaint((float) p[0], (float) p[1], (float) r, new float[]{0f, 0.35f, 1f},
                new Color[]{new Color(255, 255, 255, Math.min(255, alpha)),
                        new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.min(255, alpha * 3 / 4)),
                        new Color(c.getRed(), c.getGreen(), c.getBlue(), 0)}));
        g.fill(new Ellipse2D.Double(p[0] - r, p[1] - r, r * 2, r * 2));
    }

    // ------------------------------------------------------------------------------------------
    // Vaisseaux
    // ------------------------------------------------------------------------------------------

    /** Vaisseau en jeu : effets au sol, modèle 3D incliné dans les virages, flammes et bouclier. */
    public void drawShip(Graphics2D g, Camera3D cam, ShipState s, float alpha, double time) {
        double roll = bank(s, time);
        double hover = Math.sin(time * 2.2 + s.id) * 2.5;
        if (s.afterburnerTimer > 0 || s.overdriveTimer > 0) {
            Graphics2D dg = cam.decal(g, s.x, s.y, hover);
            TerritoryRenderer.drawShipEffects(dg, withoutShield(s), time);
            dg.dispose();
        }
        drawShipModel(g, cam, s.modelId, s.x, s.y, hover, s.angle, roll, alpha, s.thrusting, time + s.id);
        if (s.shieldTimer > 0) {
            double r = s.model().radius() * 2.2;
            glowBubble(g, cam, s.x, s.y, hover, r, new Color(110, 210, 255), time);
        }
        if (s.nanoTimer > 0) {
            Graphics2D dg = cam.decal(g, s.x, s.y, hover + 6);
            ShipState only = withoutShield(s);
            only.overdriveTimer = 0;
            only.afterburnerTimer = 0;
            TerritoryRenderer.drawShipEffects(dg, only, time);
            dg.dispose();
        }
    }

    private static ShipState withoutShield(ShipState s) {
        ShipState c = s.copy();
        c.shieldTimer = 0;
        c.nanoTimer = 0;
        return c;
    }

    /** Bulle de bouclier : sphère translucide (disque dégradé + liseré). */
    private void glowBubble(Graphics2D g, Camera3D cam, double x, double y, double z, double radius, Color c,
                            double time) {
        if (!cam.project(x, y, z, p)) {
            return;
        }
        double r = radius * cam.focalScale(p[2]);
        g.setPaint(new RadialGradientPaint((float) (p[0] - r * 0.25), (float) (p[1] - r * 0.3), (float) (r * 1.25),
                new float[]{0f, 0.6f, 1f}, new Color[]{new Color(255, 255, 255, 70),
                        new Color(c.getRed(), c.getGreen(), c.getBlue(), 45),
                        new Color(c.getRed(), c.getGreen(), c.getBlue(), 150)}));
        g.fill(new Ellipse2D.Double(p[0] - r, p[1] - r, r * 2, r * 2));
        g.setColor(new Color(210, 245, 255, (int) (150 + 70 * Math.sin(time * 8))));
        g.setStroke(new BasicStroke(1.6f));
        g.draw(new Ellipse2D.Double(p[0] - r, p[1] - r, r * 2, r * 2));
    }

    /** Roulis visuel proportionnel à la vitesse de rotation (lissé). */
    private double bank(ShipState s, double time) {
        double[] st = banking.computeIfAbsent(s.id, k -> new double[]{s.angle, 0, time});
        double dt = time - st[2];
        if (dt > 0) {
            double d = Math.atan2(Math.sin(s.angle - st[0]), Math.cos(s.angle - st[0]));
            double rate = d / dt;
            double target = Math.max(-0.6, Math.min(0.6, rate * 0.16));
            st[1] += (target - st[1]) * Math.min(1, dt * 6);
            st[0] = s.angle;
            st[2] = time;
        }
        if (banking.size() > 256) {
            banking.clear();
        }
        return st[1];
    }

    /** Modèle 3D d'un vaisseau (utilisé aussi par l'aperçu du garage). */
    public void drawShipModel(Graphics2D g, Camera3D cam, int modelId, double x, double y, double z, double yaw,
                              double roll, float alpha, boolean thrusting, double time) {
        double scale = ShipRenderer.designScale(modelId) * SHIP_SCALE_3D;
        Mesh mesh = models.ship(modelId);
        double centerDepth = cam.depth(x, y, z);
        double[][] engines = ShipRenderer.engines(modelId);
        Color accent = new Color(com.spacegame.model.ShipCatalog.get(modelId).accentColor());
        Graphics2D sg = g;
        if (alpha < 1f) {
            sg = (Graphics2D) g.create();
            sg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        }
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 1) {
                painter.draw(sg, cam, mesh, x, y, z, yaw, roll, scale, 1f);
            }
            for (double[] e : engines) {
                MeshPainter.toWorld(e[0] - 0.05, e[1], 0, x, y, z, yaw, roll, scale, q);
                boolean behind = cam.depth(q[0], q[1], q[2]) > centerDepth;
                if (behind == (pass == 0)) {
                    drawFlame(sg, cam, e, x, y, z, yaw, roll, scale, thrusting, accent, time);
                }
            }
        }
        if (sg != g) {
            sg.dispose();
        }
    }

    private void drawFlame(Graphics2D g, Camera3D cam, double[] e, double x, double y, double z, double yaw,
                           double roll, double scale, boolean thrusting, Color accent, double time) {
        double r = e[2];
        if (!thrusting) {
            MeshPainter.toWorld(e[0] - 0.07, e[1], 0, x, y, z, yaw, roll, scale, q);
            glow(g, cam, q[0], q[1], q[2], r * scale * 1.6, accent, 110);
            return;
        }
        double flicker = 0.75 + 0.25 * Math.sin(time * 40 + e[1] * 13) + 0.15 * Math.sin(time * 23 + e[0]);
        double len = (0.55 + 0.25 * flicker) * (r / 0.1);
        for (int i = 4; i >= 0; i--) {
            double k = i / 4.0;
            MeshPainter.toWorld(e[0] - 0.06 - len * k, e[1], 0, x, y, z, yaw, roll, scale, q);
            double rr = r * scale * (1.7 - k * 1.1);
            Color c = i == 0 ? new Color(255, 240, 200) : new Color(255, 150 - i * 20, 50);
            glow(g, cam, q[0], q[1], q[2], rr, c, (int) (230 - k * 150));
        }
    }

    // ------------------------------------------------------------------------------------------
    // Rochers et créatures
    // ------------------------------------------------------------------------------------------

    /** Rocher : forme 3D propre à sa graine, qui roule sur lui-même. */
    public void drawAsteroid(Graphics2D g, Camera3D cam, AsteroidState a) {
        double heading = (a.shapeSeed % 628) / 100.0;
        painter.draw(g, cam, models.rock(a.shapeSeed), a.x, a.y, 0, heading, a.angle, a.radius, 1f);
    }

    /** Créature : membres animés (ailes, tentacules, pattes) couchés sur son plan, et corps en volume. */
    public void drawCreature(Graphics2D g, Camera3D cam, CreatureState c, double time) {
        double t = time + c.id * 0.37;
        double z = Math.sin(t * 1.7) * c.radius * 0.15;
        Graphics2D dg = cam.decal(g, c.x, c.y, z);
        try {
            CreatureRenderer.draw(dg, c, time);
        } finally {
            dg.dispose();
        }
        if (c.species == CreatureSpecies.WYRM) {
            drawWyrmBody(g, cam, c, t, z);
        }
        double pulse = c.species == CreatureSpecies.MEDUSE ? 1 + 0.06 * Math.sin(t * 5) : 1;
        painter.draw(g, cam, models.creature(c.species), c.x, c.y, z, c.angle, 0, c.radius * pulse, 1f);
    }

    /** Anneaux du wyrm : sphères le long de sa queue ondulante. */
    private void drawWyrmBody(Graphics2D g, Camera3D cam, CreatureState c, double t, double z) {
        double r = c.radius;
        double cos = Math.cos(c.angle);
        double sin = Math.sin(c.angle);
        int body = c.species.bodyColor | 0xFF000000;
        Mesh sphere = models.sphere(body);
        // de la queue (i = 9) à la tête : la caméra regarde le plus souvent la queue en dernier si elle est devant
        int segments = 9;
        double[][] pos = new double[segments][4];
        for (int i = 1; i <= segments; i++) {
            double lx = -i * r * 0.55;
            double ly = Math.sin(t * 5 - i * 0.7) * r * 0.22 * i * 0.35;
            double wx = c.x + lx * cos - ly * sin;
            double wy = c.y + lx * sin + ly * cos;
            pos[i - 1] = new double[]{wx, wy, r * (0.85 - i * 0.06) * 0.8, cam.depth(wx, wy, z)};
        }
        java.util.Arrays.sort(pos, (a, b) -> Double.compare(b[3], a[3]));
        for (double[] s : pos) {
            painter.draw(g, cam, sphere, s[0], s[1], z, 0, 0, s[2], 1f);
        }
    }
}
