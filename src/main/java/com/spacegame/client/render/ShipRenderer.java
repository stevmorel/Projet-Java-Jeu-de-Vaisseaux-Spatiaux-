package com.spacegame.client.render;

import com.spacegame.model.ShipCatalog;
import com.spacegame.model.ShipModel;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Dessin vectoriel des vaisseaux, vus de dessus, nez vers la droite (angle 0) : fuselage, ailes, dérives,
 * cockpit, réacteurs et bandes de couleur, avec un dégradé pour donner du volume. Chaque modèle du garage a sa
 * propre silhouette d'avion. Tout est en Java 2D, sans image externe.
 * <p>
 * Les formes sont décrites dans un repère normalisé (nez ≈ +1,2 ; queue ≈ −1,1) puis mises à l'échelle selon
 * le rayon de collision du modèle.
 */
public final class ShipRenderer {

    private enum Role { BODY, WING, ACCENT, DARK, GLOW }

    /** Une pièce du vaisseau : polygone (x, y alternés), rôle de couleur, et symétrie gauche/droite. */
    private record Part(double[] pts, Role role, boolean mirrored, boolean halfOutline) {
    }

    /** Description complète d'un modèle. */
    private record Design(List<Part> parts, double[] canopy, double[][] engines, double scale) {
    }

    private static final Design[] DESIGNS = new Design[ShipCatalog.PIRATE + 1];
    /** Le dessin déborde un peu du cercle de collision (ailes), pour des vaisseaux bien lisibles. */
    private static final double VISUAL_SCALE = 1.2;

    static {
        DESIGNS[ShipCatalog.FAUCON] = new Design(List.of(
                wing(Role.WING, 0.35, 0.14, -0.45, 0.95, -0.72, 0.95, -0.62, 0.15),
                wing(Role.ACCENT, -0.30, 0.66, -0.45, 0.95, -0.72, 0.95, -0.60, 0.66),
                wing(Role.WING, -0.72, 0.14, -1.00, 0.48, -1.12, 0.48, -1.02, 0.12),
                hull(1.25, 0, 0.95, 0.10, 0.30, 0.17, -0.80, 0.17, -1.02, 0.12, -1.02, 0),
                stripe(0.2, -0.6, 0.035)),
                new double[]{0.55, 0, 0.46, 0.16}, new double[][]{{-1.02, 0, 0.11}}, 1.25);

        DESIGNS[ShipCatalog.AIGUILLE] = new Design(List.of(
                wing(Role.WING, 0.10, 0.10, -0.55, 0.78, -0.75, 0.78, -0.45, 0.10),
                wing(Role.ACCENT, -0.42, 0.62, -0.55, 0.78, -0.75, 0.78, -0.62, 0.62),
                wing(Role.WING, 0.72, 0.07, 0.48, 0.32, 0.40, 0.32, 0.50, 0.07),
                wing(Role.WING, -0.85, 0.08, -1.05, 0.34, -1.14, 0.34, -1.08, 0.07),
                hull(1.45, 0, 1.10, 0.06, 0.40, 0.11, -0.90, 0.11, -1.08, 0.08, -1.08, 0),
                stripe(0.8, 0.1, 0.03)),
                new double[]{0.78, 0, 0.42, 0.11}, new double[][]{{-1.08, 0, 0.08}}, 1.25);

        DESIGNS[ShipCatalog.ORQUE] = new Design(List.of(
                wing(Role.WING, 0.40, 0.20, -0.10, 1.00, -0.55, 1.00, -0.55, 0.20),
                wing(Role.DARK, 0.15, 0.92, 0.45, 0.92, 0.45, 0.98, 0.15, 0.98),
                wing(Role.ACCENT, -0.05, 0.85, -0.10, 1.00, -0.55, 1.00, -0.55, 0.85),
                wing(Role.BODY, 0.20, 0.30, -1.05, 0.30, -1.05, 0.50, 0.05, 0.50),
                wing(Role.WING, -0.75, 0.45, -1.05, 0.75, -1.15, 0.75, -1.08, 0.45),
                hull(1.15, 0, 0.90, 0.16, 0.30, 0.26, -0.80, 0.26, -0.95, 0.15, -0.95, 0),
                stripe(0.6, -0.5, 0.05)),
                new double[]{0.55, 0, 0.42, 0.20}, new double[][]{{-1.06, 0.40, 0.11}, {-1.06, -0.40, 0.11}}, 1.15);

        DESIGNS[ShipCatalog.SPECTRE] = new Design(List.of(
                hull(1.05, 0, 0.55, 0.30, -0.15, 1.10, -0.45, 1.05, -0.35, 0.70, -0.62, 0.55,
                        -0.48, 0.28, -0.70, 0.12, -0.60, 0),
                wing(Role.ACCENT, -0.15, 1.10, -0.45, 1.05, -0.40, 0.92, -0.10, 0.98),
                wing(Role.DARK, 0.05, 0.20, -0.30, 0.20, -0.30, 0.23, 0.05, 0.23)),
                new double[]{0.45, 0, 0.36, 0.17}, new double[][]{{-0.55, 0.16, 0.07}, {-0.55, -0.16, 0.07}}, 1.2);

        DESIGNS[ShipCatalog.TITAN] = new Design(List.of(
                wing(Role.WING, 0.30, 0.15, -0.15, 1.10, -0.40, 1.10, -0.35, 0.15),
                wing(Role.ACCENT, -0.10, 0.98, -0.15, 1.10, -0.40, 1.10, -0.38, 0.98),
                wing(Role.DARK, 0.30, 0.39, -0.12, 0.39, -0.12, 0.51, 0.30, 0.51),
                wing(Role.DARK, 0.14, 0.71, -0.22, 0.71, -0.22, 0.83, 0.14, 0.83),
                wing(Role.WING, -0.80, 0.12, -1.05, 0.55, -1.15, 0.55, -1.08, 0.10),
                hull(1.20, 0, 1.00, 0.14, 0.50, 0.20, -0.90, 0.20, -1.10, 0.10, -1.10, 0),
                stripe(0.9, -0.8, 0.04)),
                new double[]{0.85, 0, 0.30, 0.15},
                new double[][]{{-0.13, 0.45, 0.06}, {-0.13, -0.45, 0.06}, {-0.23, 0.77, 0.06}, {-0.23, -0.77, 0.06}}, 1.05);

        DESIGNS[ShipCatalog.NOVA] = new Design(List.of(
                wing(Role.WING, -0.55, 0.16, -0.05, 0.95, 0.12, 0.95, -0.10, 0.16),
                wing(Role.ACCENT, -0.12, 0.80, -0.05, 0.95, 0.12, 0.95, 0.02, 0.80),
                wing(Role.WING, 0.75, 0.10, 0.55, 0.40, 0.45, 0.40, 0.50, 0.10),
                wing(Role.BODY, -0.70, 0.14, -0.95, 0.42, -1.05, 0.42, -1.00, 0.12),
                hull(1.30, 0, 1.00, 0.10, 0.40, 0.17, -0.85, 0.17, -1.02, 0.14, -1.02, 0),
                stripe(1.0, -0.7, 0.035)),
                new double[]{0.65, 0, 0.44, 0.15}, new double[][]{{-1.04, 0.08, 0.08}, {-1.04, -0.08, 0.08}}, 1.25);

        DESIGNS[ShipCatalog.PHENIX] = new Design(List.of(
                wing(Role.WING, 0.30, 0.12, -0.20, 1.05, -0.48, 1.05, -0.40, 0.12),
                wing(Role.GLOW, -0.12, 0.90, -0.20, 1.05, -0.48, 1.05, -0.45, 0.90),
                wing(Role.BODY, 0.80, 0.30, 0.55, 0.42, -1.10, 0.42, -1.10, 0.30),
                wing(Role.ACCENT, 0.70, 0.33, 0.55, 0.39, -0.90, 0.39, -0.90, 0.33),
                wing(Role.WING, -0.85, 0.40, -1.10, 0.75, -1.18, 0.75, -1.10, 0.40),
                hull(1.10, 0, 0.85, 0.12, 0.20, 0.16, -0.55, 0.14, -0.70, 0)),
                new double[]{0.50, 0, 0.42, 0.14},
                new double[][]{{-1.12, 0.36, 0.09}, {-1.12, -0.36, 0.09}, {-0.72, 0, 0.07}}, 1.2);

        DESIGNS[ShipCatalog.PIRATE] = new Design(List.of(
                wing(Role.WING, 0.25, 0.12, -0.20, 0.70, -0.05, 0.95, -0.55, 0.85, -0.62, 0.14),
                wing(Role.DARK, -0.20, 0.70, -0.05, 0.95, -0.30, 0.90),
                wing(Role.ACCENT, 0.55, 0.10, 0.85, 0.30, 0.40, 0.18),
                hull(1.10, 0, 0.70, 0.18, 0.10, 0.22, -0.70, 0.20, -0.95, 0.30, -0.85, 0.08, -0.95, 0)),
                new double[]{0.45, 0, 0.34, 0.15}, new double[][]{{-0.92, 0, 0.10}}, 1.2);
    }

    private ShipRenderer() {
    }

    // Fabriques de pièces ------------------------------------------------------------------------------

    /** Fuselage : demi-contour supérieur du nez à la queue, complété par symétrie. */
    private static Part hull(double... upperHalf) {
        return new Part(upperHalf, Role.BODY, false, true);
    }

    private static Part wing(Role role, double... pts) {
        return new Part(pts, role, true, false);
    }

    /** Bande de couleur le long du fuselage, de x1 à x2. */
    private static Part stripe(double x1, double x2, double halfWidth) {
        return new Part(new double[]{x1, -halfWidth, x1, halfWidth, x2, halfWidth, x2, -halfWidth},
                Role.ACCENT, false, false);
    }

    // Données pour le rendu 3D -----------------------------------------------------------------------

    /**
     * Pièce d'un vaisseau exportée pour le rendu 3D : polygone fermé (x, y alternés, repère normalisé), rôle
     * ({@code 0} fuselage, {@code 1} aile, {@code 2} accent, {@code 3} sombre, {@code 4} lumineux) et couleur.
     */
    public record Shape3D(double[] polygon, int role, int color, boolean fuselage) {
    }

    /** Facteur d'échelle entre le repère normalisé du dessin et les unités du monde. */
    public static double designScale(int modelId) {
        return ShipCatalog.get(modelId).radius() * design(modelId).scale() * VISUAL_SCALE;
    }

    /** Pièces du modèle (les ailes symétriques sont dédoublées ; le fuselage est donné en demi-contour). */
    public static List<Shape3D> shapes(int modelId) {
        ShipModel model = ShipCatalog.get(modelId);
        Color primary = new Color(model.primaryColor());
        Color accent = new Color(model.accentColor());
        List<Shape3D> list = new ArrayList<>();
        for (Part p : design(modelId).parts()) {
            Color c = switch (p.role()) {
                case BODY -> primary;
                case WING -> shade(primary, 0.82);
                case ACCENT, GLOW -> accent;
                case DARK -> shade(primary, 0.45);
            };
            if (p.halfOutline()) {
                list.add(new Shape3D(p.pts().clone(), p.role().ordinal(), c.getRGB(), true));
                continue;
            }
            list.add(new Shape3D(mirror(p.pts(), 1), p.role().ordinal(), c.getRGB(), false));
            if (p.mirrored()) {
                list.add(new Shape3D(mirror(p.pts(), -1), p.role().ordinal(), c.getRGB(), false));
            }
        }
        return list;
    }

    /** Verrière : {x, y, largeur, hauteur} dans le repère normalisé. */
    public static double[] canopy(int modelId) {
        return design(modelId).canopy().clone();
    }

    /** Réacteurs : {x, y, rayon} dans le repère normalisé. */
    public static double[][] engines(int modelId) {
        double[][] e = design(modelId).engines();
        double[][] copy = new double[e.length][];
        for (int i = 0; i < e.length; i++) {
            copy[i] = e[i].clone();
        }
        return copy;
    }

    private static Design design(int modelId) {
        return DESIGNS[Math.max(0, Math.min(DESIGNS.length - 1, modelId))];
    }

    private static double[] mirror(double[] pts, int ySign) {
        double[] out = pts.clone();
        for (int i = 1; i < out.length; i += 2) {
            out[i] *= ySign;
        }
        return out;
    }

    // Dessin ------------------------------------------------------------------------------------------

    /**
     * Dessine un vaisseau.
     *
     * @param g         contexte (repère du monde)
     * @param modelId   modèle ({@link ShipCatalog})
     * @param x         position
     * @param y         position
     * @param angle     orientation (radians, 0 = vers la droite)
     * @param thrusting affiche les flammes des réacteurs
     * @param alpha     opacité (clignotement d'invulnérabilité)
     * @param time      temps (s) pour animer les flammes
     */
    public static void draw(Graphics2D g, int modelId, double x, double y, double angle, boolean thrusting,
                            float alpha, double time) {
        ShipModel model = ShipCatalog.get(modelId);
        Design d = DESIGNS[Math.max(0, Math.min(DESIGNS.length - 1, modelId))];
        double s = model.radius() * d.scale() * VISUAL_SCALE;

        Graphics2D sg = (Graphics2D) g.create();
        try {
            if (alpha < 1f) {
                sg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            }
            sg.translate(x, y);
            sg.rotate(angle);
            sg.scale(s, s);

            Color primary = new Color(model.primaryColor());
            Color accent = new Color(model.accentColor());

            // Ombre portée discrète
            sg.setColor(new Color(0, 0, 0, 70));
            for (Part p : d.parts()) {
                if (p.role() != Role.GLOW) {
                    sg.translate(0.06, 0.08);
                    fillPart(sg, p);
                    sg.translate(-0.06, -0.08);
                }
            }

            // Flammes des réacteurs (sous la carlingue)
            for (double[] e : d.engines()) {
                drawEngine(sg, e, thrusting, accent, time);
            }

            BasicStroke outline = new BasicStroke((float) (1.4 / s));
            for (Part p : d.parts()) {
                Color base = switch (p.role()) {
                    case BODY -> primary;
                    case WING -> shade(primary, 0.82);
                    case ACCENT -> accent;
                    case DARK -> shade(primary, 0.45);
                    case GLOW -> accent;
                };
                if (p.role() == Role.GLOW) {
                    float pulse = (float) (0.65 + 0.35 * Math.sin(time * 6));
                    sg.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), (int) (200 * pulse)));
                    fillPart(sg, p);
                    continue;
                }
                sg.setPaint(new GradientPaint(0, -1.1f, shade(base, 1.35), 0, 1.1f, shade(base, 0.7)));
                fillPart(sg, p);
                sg.setColor(shade(base, 0.45));
                sg.setStroke(outline);
                drawPart(sg, p);
            }

            // Lignes de structure sur le fuselage
            sg.setColor(new Color(0, 0, 0, 60));
            sg.setStroke(new BasicStroke((float) (0.8 / s)));
            sg.draw(new java.awt.geom.Line2D.Double(0.25, 0, -0.85, 0));

            // Cockpit (verrière en dégradé)
            double[] c = d.canopy();
            Ellipse2D.Double canopy = new Ellipse2D.Double(c[0] - c[2] / 2, c[1] - c[3] / 2, c[2], c[3]);
            sg.setPaint(new RadialGradientPaint(new java.awt.geom.Point2D.Double(c[0] + c[2] * 0.15, c[1] - c[3] * 0.2),
                    (float) c[2] * 0.6f, new float[]{0f, 0.5f, 1f},
                    new Color[]{new Color(220, 250, 255), new Color(80, 170, 230), new Color(20, 50, 90)}));
            sg.fill(canopy);
            sg.setColor(new Color(10, 25, 45));
            sg.setStroke(outline);
            sg.draw(canopy);
        } finally {
            sg.dispose();
        }
    }

    private static void drawEngine(Graphics2D g, double[] e, boolean thrusting, Color accent, double time) {
        double ex = e[0];
        double ey = e[1];
        double r = e[2];
        if (thrusting) {
            double flicker = 0.75 + 0.25 * Math.sin(time * 40 + ey * 13) + 0.15 * Math.sin(time * 23 + ex);
            double len = (0.55 + 0.25 * flicker) * (r / 0.1);
            Path2D.Double outer = new Path2D.Double();
            outer.moveTo(ex, ey - r * 1.1);
            outer.quadTo(ex - len * 0.6, ey - r * 1.2, ex - len, ey);
            outer.quadTo(ex - len * 0.6, ey + r * 1.2, ex, ey + r * 1.1);
            outer.closePath();
            g.setPaint(new GradientPaint((float) ex, 0, new Color(255, 170, 60, 230),
                    (float) (ex - len), 0, new Color(255, 60, 20, 0)));
            g.fill(outer);
            Path2D.Double inner = new Path2D.Double();
            inner.moveTo(ex, ey - r * 0.55);
            inner.quadTo(ex - len * 0.35, ey, ex, ey + r * 0.55);
            inner.closePath();
            g.setColor(new Color(255, 245, 210, 230));
            g.fill(inner);
        }
        // Tuyère
        g.setColor(new Color(40, 40, 48));
        g.fill(new Ellipse2D.Double(ex - r * 0.6, ey - r, r * 1.2, r * 2));
        Color glow = thrusting ? new Color(255, 200, 120) : shade(accent, 0.6);
        g.setColor(glow);
        g.fill(new Ellipse2D.Double(ex - r * 0.45, ey - r * 0.6, r * 0.7, r * 1.2));
    }

    private static void fillPart(Graphics2D g, Part p) {
        for (Path2D.Double path : paths(p)) {
            g.fill(path);
        }
    }

    private static void drawPart(Graphics2D g, Part p) {
        for (Path2D.Double path : paths(p)) {
            g.draw(path);
        }
    }

    private static List<Path2D.Double> paths(Part p) {
        List<Path2D.Double> list = new ArrayList<>(2);
        double[] pts = p.pts();
        if (p.halfOutline()) {
            // Contour supérieur puis retour par le contour inférieur (symétrique)
            Path2D.Double path = new Path2D.Double();
            path.moveTo(pts[0], pts[1]);
            for (int i = 2; i < pts.length; i += 2) {
                path.lineTo(pts[i], pts[i + 1]);
            }
            for (int i = pts.length - 2; i >= 0; i -= 2) {
                path.lineTo(pts[i], -pts[i + 1]);
            }
            path.closePath();
            list.add(path);
            return list;
        }
        list.add(polygon(pts, 1));
        if (p.mirrored()) {
            list.add(polygon(pts, -1));
        }
        return list;
    }

    private static Path2D.Double polygon(double[] pts, int ySign) {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(pts[0], pts[1] * ySign);
        for (int i = 2; i < pts.length; i += 2) {
            path.lineTo(pts[i], pts[i + 1] * ySign);
        }
        path.closePath();
        return path;
    }

    /** Éclaircit (k > 1) ou assombrit (k < 1) une couleur. */
    public static Color shade(Color c, double k) {
        if (k >= 1) {
            double t = k - 1;
            return new Color(clamp(c.getRed() + (255 - c.getRed()) * t), clamp(c.getGreen() + (255 - c.getGreen()) * t),
                    clamp(c.getBlue() + (255 - c.getBlue()) * t), c.getAlpha());
        }
        return new Color(clamp(c.getRed() * k), clamp(c.getGreen() * k), clamp(c.getBlue() * k), c.getAlpha());
    }

    private static int clamp(double v) {
        return (int) Math.max(0, Math.min(255, Math.round(v)));
    }
}
