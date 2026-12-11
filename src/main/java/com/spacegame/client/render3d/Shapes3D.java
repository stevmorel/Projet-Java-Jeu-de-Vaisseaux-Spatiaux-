package com.spacegame.client.render3d;

/**
 * Primitives géométriques ajoutées à un {@link Mesh.Builder} : prisme extrudé à dessus bombé, ellipsoïde,
 * dôme, cylindre et sphère cabossée.
 */
public final class Shapes3D {

    private Shapes3D() {
    }

    /**
     * Extrude un polygone (x, y alternés) entre {@code z0} et {@code z1}. Le dessus est relevé de {@code bulge}
     * au centre (forme en pointe de diamant), ce qui donne du volume aux pièces plates.
     */
    public static void extrude(Mesh.Builder b, double[] pts, double z0, double z1, double bulge, int color,
                               int topColor) {
        int n = pts.length / 2;
        double[] p = pts;
        if (signedArea(pts) < 0) {
            p = new double[pts.length];
            for (int i = 0; i < n; i++) {
                p[i * 2] = pts[(n - 1 - i) * 2];
                p[i * 2 + 1] = pts[(n - 1 - i) * 2 + 1];
            }
        }
        double cx = 0;
        double cy = 0;
        for (int i = 0; i < n; i++) {
            cx += p[i * 2];
            cy += p[i * 2 + 1];
        }
        cx /= n;
        cy /= n;
        int[] bottom = new int[n];
        int[] top = new int[n];
        for (int i = 0; i < n; i++) {
            bottom[i] = b.vertex(p[i * 2], p[i * 2 + 1], z0);
            top[i] = b.vertex(p[i * 2], p[i * 2 + 1], z1);
        }
        // Dessous (normale vers le bas : ordre inversé)
        int[] rev = new int[n];
        for (int i = 0; i < n; i++) {
            rev[i] = bottom[n - 1 - i];
        }
        b.face(shade(color, 0.6), false, rev);
        // Flancs
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            b.face(color, false, bottom[i], bottom[j], top[j], top[i]);
        }
        // Dessus
        if (bulge <= 0) {
            b.face(topColor, false, top);
        } else {
            int apex = b.vertex(cx, cy, z1 + bulge);
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                b.face(topColor, false, top[i], top[j], apex);
            }
        }
    }

    /** Ellipsoïde complet centré en (x, y, z), de demi-axes (a, bb, c). */
    public static void ellipsoid(Mesh.Builder b, double x, double y, double z, double a, double bb, double c,
                                 int rings, int segments, int color, boolean glow) {
        int top = b.vertex(x, y, z + c);
        int bottom = b.vertex(x, y, z - c);
        int[][] grid = new int[rings][segments];
        for (int i = 1; i < rings; i++) {
            double phi = Math.PI * i / rings;
            for (int j = 0; j < segments; j++) {
                double th = 2 * Math.PI * j / segments;
                grid[i][j] = b.vertex(x + a * Math.sin(phi) * Math.cos(th), y + bb * Math.sin(phi) * Math.sin(th),
                        z + c * Math.cos(phi));
            }
        }
        for (int j = 0; j < segments; j++) {
            int k = (j + 1) % segments;
            b.faceAwayFrom(x, y, z, color, glow, top, grid[1][j], grid[1][k]);
            for (int i = 1; i < rings - 1; i++) {
                b.faceAwayFrom(x, y, z, color, glow, grid[i][j], grid[i + 1][j], grid[i + 1][k], grid[i][k]);
            }
            b.faceAwayFrom(x, y, z, color, glow, grid[rings - 1][j], bottom, grid[rings - 1][k]);
        }
    }

    /** Dôme : moitié haute d'un ellipsoïde posée sur le plan z. */
    public static void dome(Mesh.Builder b, double x, double y, double z, double a, double bb, double h,
                            int segments, int color, boolean glow) {
        int rings = 4;
        int top = b.vertex(x, y, z + h);
        int[][] ring = new int[rings][segments];
        for (int i = 1; i <= rings; i++) {
            double phi = Math.PI / 2 * i / rings;
            for (int j = 0; j < segments; j++) {
                double th = 2 * Math.PI * j / segments;
                ring[i - 1][j] = b.vertex(x + a * Math.sin(phi) * Math.cos(th), y + bb * Math.sin(phi) * Math.sin(th),
                        z + h * Math.cos(phi));
            }
        }
        double ref = z + h * 0.2;
        for (int j = 0; j < segments; j++) {
            int k = (j + 1) % segments;
            b.faceAwayFrom(x, y, ref, color, glow, top, ring[0][j], ring[0][k]);
            for (int i = 0; i < rings - 1; i++) {
                b.faceAwayFrom(x, y, ref, color, glow, ring[i][j], ring[i + 1][j], ring[i + 1][k], ring[i][k]);
            }
        }
        b.faceAwayFrom(x, y, z + h, shade(color, 0.5), glow, ring[rings - 1]);
    }

    /** Cylindre d'axe x (tuyère), de x0 à x1, centré en (y, z). */
    public static void cylinderX(Mesh.Builder b, double x0, double x1, double y, double z, double r, int segments,
                                 int color, int capColor, boolean capGlow) {
        int[] a = new int[segments];
        int[] c = new int[segments];
        for (int j = 0; j < segments; j++) {
            double th = 2 * Math.PI * j / segments;
            a[j] = b.vertex(x0, y + r * Math.cos(th), z + r * Math.sin(th));
            c[j] = b.vertex(x1, y + r * Math.cos(th), z + r * Math.sin(th));
        }
        double mx = (x0 + x1) / 2;
        for (int j = 0; j < segments; j++) {
            int k = (j + 1) % segments;
            b.faceAwayFrom(mx, y, z, color, false, a[j], a[k], c[k], c[j]);
        }
        b.faceAwayFrom(mx, y, z, capColor, capGlow, a);
        b.faceAwayFrom(mx, y, z, color, false, c);
    }

    /** Sphère cabossée (rocher) de rayon moyen 1 : icosaèdre subdivisé dont chaque sommet est déplacé. */
    public static Mesh rock(long seed, int baseColor) {
        java.util.Random r = new java.util.Random(seed * 7919 + 13);
        double t = (1 + Math.sqrt(5)) / 2;
        double[][] v0 = {{-1, t, 0}, {1, t, 0}, {-1, -t, 0}, {1, -t, 0}, {0, -1, t}, {0, 1, t}, {0, -1, -t}, {0, 1, -t},
                {t, 0, -1}, {t, 0, 1}, {-t, 0, -1}, {-t, 0, 1}};
        int[][] f0 = {{0, 11, 5}, {0, 5, 1}, {0, 1, 7}, {0, 7, 10}, {0, 10, 11}, {1, 5, 9}, {5, 11, 4}, {11, 10, 2},
                {10, 7, 6}, {7, 1, 8}, {3, 9, 4}, {3, 4, 2}, {3, 2, 6}, {3, 6, 8}, {3, 8, 9}, {4, 9, 5}, {2, 4, 11},
                {6, 2, 10}, {8, 6, 7}, {9, 8, 1}};
        java.util.List<double[]> verts = new java.util.ArrayList<>();
        for (double[] v : v0) {
            verts.add(normalize(v));
        }
        java.util.Map<Long, Integer> mid = new java.util.HashMap<>();
        java.util.List<int[]> faces = new java.util.ArrayList<>();
        for (int[] f : f0) {
            int a = midpoint(verts, mid, f[0], f[1]);
            int bIdx = midpoint(verts, mid, f[1], f[2]);
            int c = midpoint(verts, mid, f[2], f[0]);
            faces.add(new int[]{f[0], a, c});
            faces.add(new int[]{f[1], bIdx, a});
            faces.add(new int[]{f[2], c, bIdx});
            faces.add(new int[]{a, bIdx, c});
        }
        Mesh.Builder b = new Mesh.Builder();
        for (double[] v : verts) {
            double k = 0.78 + 0.34 * r.nextDouble();
            b.vertex(v[0] * k, v[1] * k, v[2] * k * 0.88);
        }
        for (int[] f : faces) {
            double k = 0.82 + 0.3 * r.nextDouble();
            b.faceAwayFrom(0, 0, 0, shade(baseColor, k), false, f);
        }
        return b.build();
    }

    private static int midpoint(java.util.List<double[]> verts, java.util.Map<Long, Integer> cache, int i, int j) {
        long key = Math.min(i, j) * 100000L + Math.max(i, j);
        Integer hit = cache.get(key);
        if (hit != null) {
            return hit;
        }
        double[] a = verts.get(i);
        double[] c = verts.get(j);
        verts.add(normalize(new double[]{(a[0] + c[0]) / 2, (a[1] + c[1]) / 2, (a[2] + c[2]) / 2}));
        cache.put(key, verts.size() - 1);
        return verts.size() - 1;
    }

    private static double[] normalize(double[] v) {
        double l = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        return new double[]{v[0] / l, v[1] / l, v[2] / l};
    }

    static double signedArea(double[] pts) {
        double s = 0;
        int n = pts.length / 2;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            s += pts[i * 2] * pts[j * 2 + 1] - pts[j * 2] * pts[i * 2 + 1];
        }
        return s / 2;
    }

    /** Éclaircit (k > 1) ou assombrit (k < 1) une couleur ARGB. */
    public static int shade(int argb, double k) {
        int a = argb >>> 24;
        int rr = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int bl = argb & 0xFF;
        if (k >= 1) {
            double t = Math.min(1, k - 1);
            rr = (int) (rr + (255 - rr) * t);
            g = (int) (g + (255 - g) * t);
            bl = (int) (bl + (255 - bl) * t);
        } else {
            rr = (int) (rr * k);
            g = (int) (g * k);
            bl = (int) (bl * k);
        }
        return (a << 24) | (clamp(rr) << 16) | (clamp(g) << 8) | clamp(bl);
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }
}
