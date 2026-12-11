package com.spacegame.client.render;

import com.spacegame.model.Region;
import com.spacegame.simulation.RegionMap;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

/**
 * Décor de l'espace pour le monde continu : couleur de fond selon la galaxie et la région, nébuleuses,
 * planètes lointaines et trois couches d'étoiles en parallaxe (les plus proches défilent plus vite), ce qui
 * donne la sensation d'avancer. Les limites des secteurs sont tracées discrètement pour voir le passage d'une
 * région à l'autre.
 * <p>
 * Tout est déterministe (calculé à partir des coordonnées) : rien n'est stocké, le décor est infini.
 */
public final class SpaceBackground {

    private static final double[] LAYER_PARALLAX = {0.15, 0.35, 0.65};
    private static final int[] LAYER_STARS = {26, 14, 6};
    private static final double TILE = 512;

    private final RegionMap regions = RegionMap.shared();
    private Color currentTint;

    /**
     * Dessine le fond pour une caméra centrée en (camX, camY) montrant {@code viewW × viewH} unités du monde.
     * Le contexte doit déjà être dans le repère du monde (translation de la caméra appliquée).
     *
     * @param dt temps écoulé depuis l'image précédente (transition douce de la couleur entre régions)
     */
    public void draw(Graphics2D g, double camX, double camY, double viewW, double viewH, double dt) {
        Region region = regions.regionAt(camX, camY);
        Color target = tintFor(region);
        if (currentTint == null) {
            currentTint = target;
        } else {
            currentTint = lerp(currentTint, target, Math.min(1, dt * 1.5));
        }

        double left = camX - viewW / 2;
        double top = camY - viewH / 2;
        Rectangle2D.Double view = new Rectangle2D.Double(left - 2, top - 2, viewW + 4, viewH + 4);
        g.setPaint(new RadialGradientPaint(new Point2D.Double(camX, camY), (float) Math.max(viewW, viewH),
                new float[]{0f, 1f}, new Color[]{currentTint, shade(currentTint, 0.35)}));
        g.fill(view);

        drawNebulae(g, camX, camY, viewW, viewH);
        drawPlanets(g, camX, camY, viewW, viewH);
        for (int layer = 0; layer < LAYER_PARALLAX.length; layer++) {
            drawStars(g, camX, camY, viewW, viewH, layer);
        }
        drawSectorBorders(g, left, top, viewW, viewH);
    }

    /** Couleur de fond d'une région : teinte de la galaxie, plus rouge et plus sombre si la région est dangereuse. */
    public static Color tintFor(Region region) {
        float danger = (region.difficulty() - 1) / 9f;
        float hue = region.hue();
        if (region.kind() == Region.Kind.PIRATE) {
            hue = 0.99f;
        }
        Color base = Color.getHSBColor(hue, 0.65f + 0.25f * danger, 0.24f - 0.05f * danger);
        return base;
    }

    /** Couleur vive associée à une difficulté (minicarte, HUD). */
    public static Color difficultyColor(int difficulty) {
        float t = (Math.max(1, Math.min(10, difficulty)) - 1) / 9f;
        return Color.getHSBColor(0.33f * (1 - t), 0.75f, 0.95f);
    }

    private void drawNebulae(Graphics2D g, double camX, double camY, double viewW, double viewH) {
        double parallax = 0.25;
        double cell = 1400;
        double px = camX * parallax;
        double py = camY * parallax;
        int x0 = (int) Math.floor((px - viewW) / cell);
        int x1 = (int) Math.floor((px + viewW) / cell);
        int y0 = (int) Math.floor((py - viewH) / cell);
        int y1 = (int) Math.floor((py + viewH) / cell);
        for (int cx = x0; cx <= x1; cx++) {
            for (int cy = y0; cy <= y1; cy++) {
                long h = hash(cx, cy, 99);
                if (unit(h) > 0.7) {
                    continue;
                }
                double nx = (cx + unit(h >>> 3)) * cell;
                double ny = (cy + unit(h >>> 9)) * cell;
                double r = 350 + unit(h >>> 15) * 500;
                // Position à l'écran = position de la nébuleuse - caméra * parallaxe, reportée dans le repère monde
                double wx = camX + (nx - px);
                double wy = camY + (ny - py);
                Region reg = regions.regionAt(wx / parallax, wy / parallax);
                float hue = (float) ((reg.hue() + (unit(h >>> 21) - 0.5) * 0.15 + 1) % 1);
                Color c = Color.getHSBColor(hue, 0.7f, 0.55f);
                g.setPaint(new RadialGradientPaint(new Point2D.Double(wx, wy), (float) r, new float[]{0f, 1f},
                        new Color[]{new Color(c.getRed(), c.getGreen(), c.getBlue(), 85),
                                new Color(c.getRed(), c.getGreen(), c.getBlue(), 0)}));
                g.fill(new Ellipse2D.Double(wx - r, wy - r, r * 2, r * 2));
            }
        }
    }

    private void drawPlanets(Graphics2D g, double camX, double camY, double viewW, double viewH) {
        double parallax = 0.1;
        double cell = 2600;
        double px = camX * parallax;
        double py = camY * parallax;
        int x0 = (int) Math.floor((px - viewW) / cell);
        int x1 = (int) Math.floor((px + viewW) / cell);
        int y0 = (int) Math.floor((py - viewH) / cell);
        int y1 = (int) Math.floor((py + viewH) / cell);
        for (int cx = x0; cx <= x1; cx++) {
            for (int cy = y0; cy <= y1; cy++) {
                long h = hash(cx, cy, 7);
                if (unit(h) > 0.6) {
                    continue;
                }
                double r = 40 + unit(h >>> 5) * 110;
                double wx = camX + ((cx + unit(h >>> 11)) * cell - px);
                double wy = camY + ((cy + unit(h >>> 17)) * cell - py);
                float hue = (float) unit(h >>> 23);
                Color light = Color.getHSBColor(hue, 0.45f, 0.75f);
                Color dark = Color.getHSBColor(hue, 0.6f, 0.12f);
                g.setPaint(new RadialGradientPaint(new Point2D.Double(wx - r * 0.35, wy - r * 0.35), (float) (r * 1.3),
                        new float[]{0f, 0.7f, 1f}, new Color[]{light, shade(light, 0.4), dark}));
                g.fill(new Ellipse2D.Double(wx - r, wy - r, r * 2, r * 2));
                if (unit(h >>> 29) < 0.35) { // anneaux
                    g.setColor(new Color(light.getRed(), light.getGreen(), light.getBlue(), 90));
                    g.setStroke(new BasicStroke((float) (r * 0.08)));
                    g.draw(new Ellipse2D.Double(wx - r * 1.7, wy - r * 0.35, r * 3.4, r * 0.7));
                }
            }
        }
    }

    private void drawStars(Graphics2D g, double camX, double camY, double viewW, double viewH, int layer) {
        double parallax = LAYER_PARALLAX[layer];
        double px = camX * parallax;
        double py = camY * parallax;
        int x0 = (int) Math.floor((px - viewW / 2) / TILE);
        int x1 = (int) Math.floor((px + viewW / 2) / TILE);
        int y0 = (int) Math.floor((py - viewH / 2) / TILE);
        int y1 = (int) Math.floor((py + viewH / 2) / TILE);
        for (int tx = x0; tx <= x1; tx++) {
            for (int ty = y0; ty <= y1; ty++) {
                long h = hash(tx, ty, layer);
                for (int i = 0; i < LAYER_STARS[layer]; i++) {
                    h = mix(h + i);
                    double sx = camX + ((tx + unit(h)) * TILE - px);
                    double sy = camY + ((ty + unit(h >>> 20)) * TILE - py);
                    double size = 0.8 + layer * 0.6 + unit(h >>> 40) * 1.2;
                    int alpha = (int) (90 + layer * 50 + unit(h >>> 30) * 60);
                    g.setColor(new Color(220, 230, 255, Math.min(255, alpha)));
                    g.fill(new Ellipse2D.Double(sx, sy, size, size));
                }
            }
        }
    }

    /** Limites de secteurs : une fine ligne colorée qui signale le passage dans une nouvelle région. */
    private void drawSectorBorders(Graphics2D g, double left, double top, double viewW, double viewH) {
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{18f, 22f}, 0f));
        int ix0 = RegionMap.sectorIndex(left);
        int ix1 = RegionMap.sectorIndex(left + viewW);
        for (int i = ix0 + 1; i <= ix1; i++) {
            double x = RegionMap.sectorStart(i);
            g.setColor(withAlpha(difficultyColor(regions.regionAt(x + 1, top + viewH / 2).difficulty()), 70));
            g.draw(new Line2D.Double(x, top, x, top + viewH));
        }
        int iy0 = RegionMap.sectorIndex(top);
        int iy1 = RegionMap.sectorIndex(top + viewH);
        for (int i = iy0 + 1; i <= iy1; i++) {
            double y = RegionMap.sectorStart(i);
            g.setColor(withAlpha(difficultyColor(regions.regionAt(left + viewW / 2, y + 1).difficulty()), 70));
            g.draw(new Line2D.Double(left, y, left + viewW, y));
        }
    }

    // Utilitaires ------------------------------------------------------------------------------------

    public static Color withAlpha(Color c, int alpha) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, alpha)));
    }

    private static Color shade(Color c, double k) {
        return new Color((int) (c.getRed() * k), (int) (c.getGreen() * k), (int) (c.getBlue() * k));
    }

    private static Color lerp(Color a, Color b, double t) {
        return new Color((int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    private static long hash(int x, int y, int salt) {
        return mix(((long) x * 0x9E3779B97F4A7C15L) ^ ((long) y * 0xC2B2AE3D27D4EB4FL) ^ (salt * 0x165667B19E3779F9L));
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 33)) * 0xFF51AFD7ED558CCDL;
        z = (z ^ (z >>> 33)) * 0xC4CEB9FE1A85EC53L;
        return z ^ (z >>> 33);
    }

    private static double unit(long h) {
        return ((h ^ (h >>> 29)) & 0xFFFFFFL) / (double) 0x1000000L;
    }
}
