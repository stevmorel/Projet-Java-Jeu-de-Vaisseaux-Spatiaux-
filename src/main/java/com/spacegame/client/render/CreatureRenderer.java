package com.spacegame.client.render;

import com.spacegame.model.CreatureSpecies;
import com.spacegame.model.CreatureState;
import com.spacegame.model.ThreatClass;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.QuadCurve2D;

/**
 * Dessin vectoriel animé des créatures extraterrestres (Java 2D, sans image). Chaque espèce a sa silhouette ;
 * les créatures de classe B et plus sont entourées d'une aura de la couleur de leur classe.
 * <p>
 * Les formes sont décrites dans un repère local, tête vers la droite (angle 0), à l'échelle du rayon de collision.
 */
public final class CreatureRenderer {

    private CreatureRenderer() {
    }

    /** Dessine la créature à sa position du monde. {@code time} anime les ailes, tentacules, etc. */
    public static void draw(Graphics2D g, CreatureState c, double time) {
        double t = time + c.id * 0.37;
        Color body = new Color(c.species.bodyColor);
        Color glow = new Color(c.species.glowColor);
        Graphics2D cg = (Graphics2D) g.create();
        cg.translate(c.x, c.y);

        if (c.threat.ordinal() >= ThreatClass.B.ordinal()) {
            drawAura(cg, c, t);
        }
        if (c.bountyId != 0) {
            float pulse = (float) (0.5 + 0.5 * Math.sin(t * 3));
            cg.setColor(new Color(255, 210, 60, (int) (60 + 80 * pulse)));
            cg.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f,
                    new float[]{6f, 6f}, (float) (t * 20)));
            double rr = c.radius * 1.9;
            cg.draw(new Ellipse2D.Double(-rr, -rr, rr * 2, rr * 2));
        }

        cg.rotate(c.angle);
        double r = c.radius;
        switch (c.species) {
            case LUCIOLES -> drawFirefly(cg, r, t, body, glow);
            case RODEUR -> drawStalker(cg, r, t, body, glow, c.phase);
            case MEDUSE -> drawJelly(cg, r, t, body, glow);
            case SCARABEE -> drawBeetle(cg, r, t, body, glow);
            case WYRM -> drawWyrm(cg, r, t, body, glow);
            case KRAKEN -> drawKraken(cg, r, t, body, glow);
            default -> {
            }
        }
        cg.dispose();
    }

    /** Couleur Java de la classe de menace. */
    public static Color classColor(ThreatClass threat) {
        return new Color(threat.color);
    }

    // ------------------------------------------------------------------------------------------
    // Espèces
    // ------------------------------------------------------------------------------------------

    private static void drawFirefly(Graphics2D g, double r, double t, Color body, Color glow) {
        glowDisc(g, 0, 0, r * 2.6, glow, 120);
        double flap = 0.5 + 0.5 * Math.sin(t * 28);
        g.setColor(withAlpha(Color.WHITE, 110));
        for (int side = -1; side <= 1; side += 2) {
            Graphics2D w = (Graphics2D) g.create();
            w.rotate(side * (0.9 + flap * 0.5));
            w.fill(new Ellipse2D.Double(-r * 0.2, -r * 0.35, r * 1.4, r * 0.7));
            w.dispose();
        }
        g.setPaint(new RadialGradientPaint(0f, 0f, (float) r, new float[]{0f, 0.6f, 1f},
                new Color[]{Color.WHITE, body, body.darker()}));
        g.fill(new Ellipse2D.Double(-r, -r * 0.8, r * 2, r * 1.6));
    }

    private static void drawStalker(Graphics2D g, double r, double t, Color body, Color glow, int phase) {
        if (phase == 1 || phase == 2) {
            glowDisc(g, 0, 0, r * 2.4, new Color(255, 60, 60), phase == 1 ? 150 : 90);
        }
        // Tentacules de traîne
        g.setStroke(new BasicStroke((float) (r * 0.14), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(withAlpha(glow, 160));
        for (int i = -1; i <= 1; i++) {
            double wave = Math.sin(t * 7 + i) * r * 0.35;
            g.draw(new QuadCurve2D.Double(-r * 0.6, i * r * 0.25, -r * 1.4, i * r * 0.5 + wave,
                    -r * 2.1, i * r * 0.7 - wave));
        }
        Path2D.Double p = new Path2D.Double();
        p.moveTo(r * 1.5, 0);
        p.lineTo(r * 0.3, r * 0.45);
        p.lineTo(-r * 0.2, r * 1.1);
        p.lineTo(-r * 0.4, r * 0.4);
        p.lineTo(-r * 0.9, r * 0.25);
        p.lineTo(-r * 0.9, -r * 0.25);
        p.lineTo(-r * 0.4, -r * 0.4);
        p.lineTo(-r * 0.2, -r * 1.1);
        p.lineTo(r * 0.3, -r * 0.45);
        p.closePath();
        g.setPaint(new java.awt.GradientPaint(0f, (float) -r, body.brighter(), 0f, (float) r, body.darker()));
        g.fill(p);
        g.setStroke(new BasicStroke(1.4f));
        g.setColor(glow);
        g.draw(p);
        // Yeux
        g.setColor(phase == 1 ? Color.WHITE : glow);
        g.fill(new Ellipse2D.Double(r * 0.55, -r * 0.22, r * 0.22, r * 0.14));
        g.fill(new Ellipse2D.Double(r * 0.55, r * 0.08, r * 0.22, r * 0.14));
    }

    private static void drawJelly(Graphics2D g, double r, double t, Color body, Color glow) {
        glowDisc(g, 0, 0, r * 2.2, glow, 70);
        // Tentacules vers l'arrière
        g.setStroke(new BasicStroke((float) Math.max(1.5, r * 0.08), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 6; i++) {
            double y0 = (i - 2.5) * r * 0.28;
            double wave = Math.sin(t * 4 + i * 0.9) * r * 0.35;
            g.setColor(withAlpha(i % 2 == 0 ? glow : body, 170));
            g.draw(new QuadCurve2D.Double(-r * 0.2, y0, -r * 1.2, y0 + wave, -r * 2.2, y0 * 1.3 - wave));
        }
        // Ombrelle (pulse)
        double pulse = 1 + 0.08 * Math.sin(t * 5);
        double w = r * 1.1 * pulse;
        double h = r * 1.0 / pulse;
        Path2D.Double dome = new Path2D.Double();
        dome.moveTo(-r * 0.3, -h);
        dome.curveTo(r * 1.3 * pulse, -h * 1.1, r * 1.3 * pulse, h * 1.1, -r * 0.3, h);
        dome.quadTo(-r * 0.05, 0, -r * 0.3, -h);
        dome.closePath();
        g.setPaint(new RadialGradientPaint((float) (w * 0.3), 0f, (float) (r * 1.2), new float[]{0f, 0.7f, 1f},
                new Color[]{withAlpha(Color.WHITE, 230), withAlpha(body, 200), withAlpha(glow, 160)}));
        g.fill(dome);
        g.setColor(withAlpha(Color.WHITE, 150));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(dome);
        // Noyau lumineux
        g.setColor(withAlpha(glow, 220));
        g.fill(new Ellipse2D.Double(r * 0.15, -r * 0.18, r * 0.36, r * 0.36));
    }

    private static void drawBeetle(Graphics2D g, double r, double t, Color body, Color glow) {
        // Pattes (animées)
        g.setStroke(new BasicStroke((float) Math.max(1.5, r * 0.1), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(body.darker());
        for (int i = -1; i <= 1; i++) {
            double step = Math.sin(t * 10 + i * 2) * r * 0.25;
            for (int side = -1; side <= 1; side += 2) {
                double x0 = i * r * 0.45;
                g.draw(new QuadCurve2D.Double(x0, side * r * 0.5, x0 + step, side * r * 1.1,
                        x0 + step * 1.5 - r * 0.15, side * r * 1.3));
            }
        }
        // Mandibules
        g.setColor(glow.darker());
        double open = 0.25 + 0.2 * Math.sin(t * 6);
        for (int side = -1; side <= 1; side += 2) {
            g.draw(new QuadCurve2D.Double(r * 0.9, side * r * 0.2, r * 1.4, side * r * (0.2 + open),
                    r * 1.55, side * r * 0.05));
        }
        // Carapace
        g.setPaint(new RadialGradientPaint((float) (r * 0.2), (float) (-r * 0.3), (float) (r * 1.3),
                new float[]{0f, 1f}, new Color[]{body.brighter().brighter(), body.darker()}));
        g.fill(new Ellipse2D.Double(-r * 1.0, -r * 0.75, r * 2.0, r * 1.5));
        g.setColor(new Color(20, 25, 15));
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new java.awt.geom.Line2D.Double(-r * 0.95, 0, r * 0.55, 0));
        g.fill(new Ellipse2D.Double(r * 0.55, -r * 0.42, r * 0.6, r * 0.84));
        // Taches d'acide lumineuses
        g.setColor(withAlpha(glow, 200));
        g.fill(new Ellipse2D.Double(-r * 0.5, -r * 0.5, r * 0.3, r * 0.25));
        g.fill(new Ellipse2D.Double(-r * 0.5, r * 0.25, r * 0.3, r * 0.25));
        g.fill(new Ellipse2D.Double(r * 0.75, -r * 0.15, r * 0.18, r * 0.12));
        g.fill(new Ellipse2D.Double(r * 0.75, r * 0.03, r * 0.18, r * 0.12));
    }

    private static void drawWyrm(Graphics2D g, double r, double t, Color body, Color glow) {
        // Corps de serpent : segments sur une sinusoïde derrière la tête
        int segments = 9;
        for (int i = segments; i >= 1; i--) {
            double x = -i * r * 0.55;
            double y = Math.sin(t * 5 - i * 0.7) * r * 0.22 * i * 0.35;
            double s = r * (0.85 - i * 0.06);
            Color c = i % 2 == 0 ? body : body.darker();
            g.setColor(c);
            g.fill(new Ellipse2D.Double(x - s, y - s, s * 2, s * 2));
            g.setColor(withAlpha(glow, 120));
            g.fill(new Ellipse2D.Double(x - s * 0.35, y - s * 0.35, s * 0.7, s * 0.7));
        }
        // Ailes membraneuses
        double flap = Math.sin(t * 6);
        for (int side = -1; side <= 1; side += 2) {
            Path2D.Double wing = new Path2D.Double();
            wing.moveTo(-r * 0.2, side * r * 0.3);
            wing.quadTo(-r * 0.6, side * r * (1.8 + flap * 0.4), -r * 1.8, side * r * (2.0 + flap * 0.5));
            wing.quadTo(-r * 1.3, side * r * 1.0, -r * 1.4, side * r * 0.4);
            wing.closePath();
            g.setColor(withAlpha(glow, 140));
            g.fill(wing);
            g.setColor(body.darker());
            g.setStroke(new BasicStroke(1.4f));
            g.draw(wing);
        }
        // Tête cornue
        Path2D.Double head = new Path2D.Double();
        head.moveTo(r * 1.25, 0);
        head.lineTo(r * 0.5, r * 0.55);
        head.lineTo(-r * 0.3, r * 0.6);
        head.lineTo(-r * 0.3, -r * 0.6);
        head.lineTo(r * 0.5, -r * 0.55);
        head.closePath();
        g.setPaint(new java.awt.GradientPaint(0f, (float) -r, body.brighter(), 0f, (float) r, body.darker()));
        g.fill(head);
        g.setColor(glow);
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int side = -1; side <= 1; side += 2) {
            g.draw(new QuadCurve2D.Double(-r * 0.1, side * r * 0.5, -r * 0.4, side * r * 0.95,
                    -r * 0.8, side * r * 0.9));
        }
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(r * 0.45, -r * 0.3, r * 0.18, r * 0.12));
        g.fill(new Ellipse2D.Double(r * 0.45, r * 0.18, r * 0.18, r * 0.12));
        // Flamme au bord de la gueule
        glowDisc(g, r * 1.35, 0, r * 0.6, glow, 160);
    }

    private static void drawKraken(Graphics2D g, double r, double t, Color body, Color glow) {
        glowDisc(g, 0, 0, r * 2.4, glow, 60);
        // Tentacules
        int n = 8;
        for (int i = 0; i < n; i++) {
            double spread = (i - (n - 1) / 2.0) / ((n - 1) / 2.0); // -1..1
            double baseAngle = Math.PI + spread * 1.1;
            double wave = Math.sin(t * 3 + i * 0.8);
            double len = r * (1.9 + 0.3 * Math.sin(t * 2 + i));
            double bx = Math.cos(baseAngle) * r * 0.5;
            double by = Math.sin(baseAngle) * r * 0.5;
            double ex = Math.cos(baseAngle + wave * 0.35) * len;
            double ey = Math.sin(baseAngle + wave * 0.35) * len;
            double mx = Math.cos(baseAngle - wave * 0.4) * len * 0.6;
            double my = Math.sin(baseAngle - wave * 0.4) * len * 0.6;
            g.setStroke(new BasicStroke((float) (r * 0.18), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(body.brighter());
            g.draw(new QuadCurve2D.Double(bx, by, mx, my, ex, ey));
            g.setStroke(new BasicStroke((float) (r * 0.06), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(withAlpha(glow, 170));
            g.draw(new QuadCurve2D.Double(bx, by, mx, my, ex, ey));
        }
        // Manteau
        g.setPaint(new RadialGradientPaint((float) (r * 0.3), (float) (-r * 0.2), (float) (r * 1.3),
                new float[]{0f, 0.6f, 1f}, new Color[]{body.brighter().brighter(), body, body.darker()}));
        g.fill(new Ellipse2D.Double(-r * 0.7, -r * 0.85, r * 1.9, r * 1.7));
        // Ventouses lumineuses
        g.setColor(withAlpha(glow, 180));
        for (int i = 0; i < 5; i++) {
            double a = -1.0 + i * 0.5;
            g.fill(new Ellipse2D.Double(Math.cos(a) * r * 0.6 - r * 0.07, Math.sin(a) * r * 0.6 - r * 0.07,
                    r * 0.14, r * 0.14));
        }
        // Yeux
        double blink = Math.sin(t * 0.9) > 0.97 ? 0.2 : 1;
        for (int side = -1; side <= 1; side += 2) {
            g.setColor(new Color(255, 240, 120));
            g.fill(new Ellipse2D.Double(r * 0.65, side * r * 0.35 - r * 0.12 * blink, r * 0.3, r * 0.24 * blink));
            g.setColor(Color.BLACK);
            g.fill(new Ellipse2D.Double(r * 0.78, side * r * 0.35 - r * 0.05 * blink, r * 0.08, r * 0.1 * blink));
        }
    }

    // ------------------------------------------------------------------------------------------
    // Effets
    // ------------------------------------------------------------------------------------------

    private static void drawAura(Graphics2D g, CreatureState c, double t) {
        Color cc = classColor(c.threat);
        int strength = c.threat.ordinal() - ThreatClass.B.ordinal(); // 0 (B) à 4 (Ω)
        double pulse = 0.5 + 0.5 * Math.sin(t * (2 + strength));
        glowDisc(g, 0, 0, c.radius * (2.0 + 0.25 * strength + 0.2 * pulse), cc, 70 + 25 * strength);
        if (c.threat.ordinal() >= ThreatClass.S.ordinal()) {
            // Classes S et Ω : couronne d'éclairs tournante
            g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(withAlpha(cc, 200));
            int spikes = 10;
            Path2D.Double ring = new Path2D.Double();
            for (int i = 0; i <= spikes * 2; i++) {
                double a = t * 0.8 + i * Math.PI / spikes;
                double rr = c.radius * (i % 2 == 0 ? 1.55 : 1.8 + 0.15 * Math.sin(t * 9 + i));
                if (i == 0) {
                    ring.moveTo(Math.cos(a) * rr, Math.sin(a) * rr);
                } else {
                    ring.lineTo(Math.cos(a) * rr, Math.sin(a) * rr);
                }
            }
            g.draw(ring);
        }
    }

    private static void glowDisc(Graphics2D g, double x, double y, double radius, Color c, int alpha) {
        if (radius <= 0) {
            return;
        }
        g.setPaint(new RadialGradientPaint((float) x, (float) y, (float) radius, new float[]{0f, 1f},
                new Color[]{withAlpha(c, Math.min(255, alpha)), withAlpha(c, 0)}));
        g.fill(new Ellipse2D.Double(x - radius, y - radius, radius * 2, radius * 2));
    }

    /** Petite icône d'espèce (radar, carte, listes) : un disque à la couleur de l'espèce. */
    public static void drawIcon(Graphics2D g, CreatureSpecies species, double x, double y, double size) {
        g.setColor(new Color(species.glowColor));
        g.fill(new Ellipse2D.Double(x - size / 2, y - size / 2, size, size));
        g.setColor(new Color(species.bodyColor));
        g.fill(new Ellipse2D.Double(x - size / 4, y - size / 4, size / 2, size / 2));
    }

    static Color withAlpha(Color c, int alpha) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, alpha)));
    }
}
