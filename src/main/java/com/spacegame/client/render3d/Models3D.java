package com.spacegame.client.render3d;

import com.spacegame.client.render.ShipRenderer;
import com.spacegame.model.CreatureSpecies;
import com.spacegame.model.ShipCatalog;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Modèles 3D du jeu, construits par programme (aucun fichier externe) et mis en cache : vaisseaux (à partir des
 * plans 2D du garage), rochers (une forme par graine, identique chez tous les joueurs) et corps des créatures.
 * Tous les modèles sont dans un repère normalisé, nez vers +x, à mettre à l'échelle au dessin.
 */
public final class Models3D {

    /** Hauteur du fuselage (repère normalisé). */
    private static final double HULL_HEIGHT = 0.2;

    private final Map<Integer, Mesh> ships = new HashMap<>();
    private final Map<CreatureSpecies, Mesh> creatures = new HashMap<>();
    private final Map<Long, Mesh> rocks = new LinkedHashMap<>(256, 0.75f, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Mesh> eldest) {
            return size() > 400;
        }
    };
    private Mesh sphere;

    /** Vaisseau du modèle donné (repère normalisé de {@link ShipRenderer}). */
    public Mesh ship(int modelId) {
        return ships.computeIfAbsent(Math.max(0, Math.min(ShipCatalog.PIRATE, modelId)), Models3D::buildShip);
    }

    /** Rocher de rayon moyen 1. */
    public Mesh rock(long seed) {
        return rocks.computeIfAbsent(seed, s -> Shapes3D.rock(s, 0xFF7A6E62));
    }

    /** Corps d'une créature, au rayon 1. */
    public Mesh creature(CreatureSpecies species) {
        return creatures.computeIfAbsent(species, Models3D::buildCreature);
    }

    /** Sphère blanche de rayon 1 (anneaux du wyrm, teintée au dessin). */
    public Mesh sphere(int color) {
        if (sphere == null || sphere.colors[0] != color) {
            Mesh.Builder b = new Mesh.Builder();
            Shapes3D.ellipsoid(b, 0, 0, 0, 1, 1, 1, 5, 8, color, false);
            sphere = b.build();
        }
        return sphere;
    }

    // ------------------------------------------------------------------------------------------
    // Vaisseaux
    // ------------------------------------------------------------------------------------------

    private static Mesh buildShip(int modelId) {
        Mesh.Builder b = new Mesh.Builder();
        List<ShipRenderer.Shape3D> shapes = ShipRenderer.shapes(modelId);
        double[] hull = null;
        int hullColor = 0xFF808080;
        for (ShipRenderer.Shape3D s : shapes) {
            if (s.fuselage()) {
                hull = s.polygon();
                hullColor = s.color();
            }
        }
        double wMax = 0.05;
        if (hull != null) {
            for (int i = 1; i < hull.length; i += 2) {
                wMax = Math.max(wMax, Math.abs(hull[i]));
            }
        }
        for (ShipRenderer.Shape3D s : shapes) {
            if (s.fuselage()) {
                continue;
            }
            boolean centerStripe = !s.fuselage() && s.role() == 2 && Math.abs(polygonMeanY(s.polygon())) < 0.01;
            if (centerStripe) {
                continue; // bande peinte sur le fuselage : remplacée par l'arête dorsale
            }
            switch (s.role()) {
                case 0 -> Shapes3D.extrude(b, s.polygon(), -0.07, 0.06, 0.05, Shapes3D.shade(s.color(), 0.85), s.color());
                case 1 -> Shapes3D.extrude(b, s.polygon(), -0.045, 0.02, 0.02, Shapes3D.shade(s.color(), 0.8), s.color());
                case 4 -> extrudeGlow(b, s.polygon(), s.color());
                default -> Shapes3D.extrude(b, s.polygon(), 0.0, 0.04, 0, Shapes3D.shade(s.color(), 0.8), s.color());
            }
        }
        if (hull != null) {
            loftHull(b, hull, wMax, hullColor);
        }
        double[] c = ShipRenderer.canopy(modelId);
        double canopyBase = hullTop(hull, wMax, c[0]) * 0.55;
        Shapes3D.dome(b, c[0], c[1], canopyBase, c[2] / 2, c[3] / 2, 0.13, 10, 0xFF4FA8DC, false);
        int accent = ShipCatalog.get(modelId).accentColor() | 0xFF000000;
        for (double[] e : ShipRenderer.engines(modelId)) {
            Shapes3D.cylinderX(b, e[0] - 0.05, e[0] + 0.22, e[1], 0, e[2] * 0.95, 8, 0xFF383A44,
                    Shapes3D.shade(accent, 0.85), true);
        }
        return b.build();
    }

    private static void extrudeGlow(Mesh.Builder b, double[] pts, int color) {
        int n = pts.length / 2;
        int[] top = new int[n];
        for (int i = 0; i < n; i++) {
            top[i] = b.vertex(pts[i * 2], pts[i * 2 + 1], 0.03);
        }
        if (Shapes3D.signedArea(pts) < 0) {
            int[] rev = new int[n];
            for (int i = 0; i < n; i++) {
                rev[i] = top[n - 1 - i];
            }
            top = rev;
        }
        b.face(color, true, top);
    }

    private static double polygonMeanY(double[] pts) {
        double s = 0;
        for (int i = 1; i < pts.length; i += 2) {
            s += pts[i];
        }
        return s / (pts.length / 2.0);
    }

    /** Fuselage : sections elliptiques le long du demi-contour (du nez à la queue). */
    private static void loftHull(Mesh.Builder b, double[] half, double wMax, int color) {
        int n = half.length / 2;
        int seg = 8;
        int[][] sections = new int[n][seg];
        for (int i = 0; i < n; i++) {
            double x = half[i * 2];
            double w = Math.abs(half[i * 2 + 1]);
            double hTop = HULL_HEIGHT * Math.pow(w / wMax, 0.6);
            double hBottom = hTop * 0.55;
            for (int k = 0; k < seg; k++) {
                double a = 2 * Math.PI * k / seg;
                double z = Math.sin(a) >= 0 ? hTop * Math.sin(a) : hBottom * Math.sin(a);
                sections[i][k] = b.vertex(x, w * Math.cos(a), z);
            }
        }
        int light = Shapes3D.shade(color, 1.08);
        for (int i = 0; i + 1 < n; i++) {
            double mx = (half[i * 2] + half[(i + 1) * 2]) / 2;
            for (int k = 0; k < seg; k++) {
                int k2 = (k + 1) % seg;
                boolean upper = k < seg / 2;
                b.faceAwayFrom(mx, 0, 0, upper ? light : Shapes3D.shade(color, 0.7), false,
                        sections[i][k], sections[i][k2], sections[i + 1][k2], sections[i + 1][k]);
            }
        }
        // Fermetures si le contour ne se termine pas en pointe
        b.faceAwayFrom(half[0] + 1, 0, 0, color, false, sections[0]);
        b.faceAwayFrom(half[(n - 1) * 2] - 1, 0, 0, Shapes3D.shade(color, 0.6), false, sections[n - 1]);
    }

    /** Hauteur du dessus du fuselage à l'abscisse x (interpolée sur le demi-contour). */
    private static double hullTop(double[] half, double wMax, double x) {
        if (half == null) {
            return 0.1;
        }
        double best = 0;
        for (int i = 0; i + 2 < half.length; i += 2) {
            double x0 = half[i];
            double x1 = half[i + 2];
            if ((x - x0) * (x - x1) <= 0 && x0 != x1) {
                double t = (x - x0) / (x1 - x0);
                double w = Math.abs(half[i + 1] + (half[i + 3] - half[i + 1]) * t);
                best = Math.max(best, HULL_HEIGHT * Math.pow(w / wMax, 0.6));
            }
        }
        return best;
    }

    // ------------------------------------------------------------------------------------------
    // Créatures
    // ------------------------------------------------------------------------------------------

    private static Mesh buildCreature(CreatureSpecies s) {
        Mesh.Builder b = new Mesh.Builder();
        int body = s.bodyColor | 0xFF000000;
        int glow = s.glowColor | 0xFF000000;
        switch (s) {
            case LUCIOLES -> Shapes3D.ellipsoid(b, 0, 0, 0.1, 0.9, 0.7, 0.6, 4, 8, Shapes3D.shade(body, 1.2), true);
            case RODEUR -> {
                double[] pts = {1.5, 0, 0.3, 0.45, -0.2, 1.1, -0.4, 0.4, -0.9, 0.25, -0.9, -0.25, -0.4, -0.4,
                        -0.2, -1.1, 0.3, -0.45};
                Shapes3D.extrude(b, pts, -0.2, 0.08, 0.38, Shapes3D.shade(body, 0.8), Shapes3D.shade(body, 1.25));
                Shapes3D.ellipsoid(b, 0.68, -0.15, 0.2, 0.12, 0.07, 0.06, 3, 6, glow, true);
                Shapes3D.ellipsoid(b, 0.68, 0.15, 0.2, 0.12, 0.07, 0.06, 3, 6, glow, true);
            }
            case MEDUSE -> {
                Shapes3D.dome(b, 0.25, 0, -0.1, 1.05, 1.0, 1.0, 14, (0xD0 << 24) | (body & 0xFFFFFF), false);
                Shapes3D.ellipsoid(b, 0.3, 0, 0.35, 0.25, 0.25, 0.25, 4, 8, glow, true);
            }
            case SCARABEE -> {
                Shapes3D.dome(b, -0.05, 0, -0.1, 1.05, 0.78, 0.75, 12, Shapes3D.shade(body, 1.15), false);
                Shapes3D.dome(b, 0.85, 0, -0.05, 0.34, 0.42, 0.38, 8, Shapes3D.shade(body, 0.6), false);
                Shapes3D.ellipsoid(b, -0.35, -0.38, 0.42, 0.16, 0.12, 0.08, 3, 6, glow, true);
                Shapes3D.ellipsoid(b, -0.35, 0.38, 0.42, 0.16, 0.12, 0.08, 3, 6, glow, true);
            }
            case WYRM -> {
                double[] head = {1.25, 0, 0.5, 0.55, -0.3, 0.6, -0.3, -0.6, 0.5, -0.55};
                Shapes3D.extrude(b, head, -0.25, 0.12, 0.3, Shapes3D.shade(body, 0.75), Shapes3D.shade(body, 1.2));
                Shapes3D.ellipsoid(b, 0.55, -0.24, 0.3, 0.1, 0.07, 0.06, 3, 6, 0xFFFFFFFF, true);
                Shapes3D.ellipsoid(b, 0.55, 0.24, 0.3, 0.1, 0.07, 0.06, 3, 6, 0xFFFFFFFF, true);
            }
            case KRAKEN -> {
                Shapes3D.dome(b, 0.25, 0, -0.15, 0.98, 0.88, 0.95, 14, Shapes3D.shade(body, 1.3), false);
                Shapes3D.ellipsoid(b, 0.86, -0.36, 0.28, 0.13, 0.11, 0.1, 3, 6, 0xFFFFF078, true);
                Shapes3D.ellipsoid(b, 0.86, 0.36, 0.28, 0.13, 0.11, 0.1, 3, 6, 0xFFFFF078, true);
            }
            default -> Shapes3D.ellipsoid(b, 0, 0, 0, 1, 1, 1, 5, 8, body, false);
        }
        return b.build();
    }
}
