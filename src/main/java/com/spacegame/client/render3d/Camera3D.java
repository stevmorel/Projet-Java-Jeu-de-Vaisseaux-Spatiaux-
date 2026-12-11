package com.spacegame.client.render3d;

import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.FlatteningPathIterator;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;

/**
 * Caméra perspective inclinée qui suit le vaisseau : elle se place au sud du point visé et le regarde en
 * plongée. Le monde garde ses coordonnées de jeu (x vers l'est, y vers le sud) ; l'axe z est la hauteur
 * (le jeu se déroule sur le plan z = 0, comme l'impose la physique 2D).
 * <p>
 * Le point visé apparaît au centre de l'écran avec la même échelle que l'ancienne vue 2D, pour que la
 * jouabilité (distance de vue, taille des objets) ne change pas.
 */
public final class Camera3D {

    /** Inclinaison par rapport à la verticale. */
    public static final double DEFAULT_TILT = Math.toRadians(42);
    /** Champ de vision vertical. */
    private static final double FOV = Math.toRadians(50);
    private static final double NEAR = 5;

    private final double ex;
    private final double ey;
    private final double ez;
    private final double uy;
    private final double uz;
    private final double fy;
    private final double fz;
    private final double focal;
    private final double cx;
    private final double cy;
    private final int width;
    private final int height;
    private final double[] tmp = new double[3];
    private final double[] tmp2 = new double[3];
    private final double[] tmp3 = new double[3];

    /**
     * @param targetX point visé (au centre de l'écran)
     * @param targetY point visé
     * @param width   largeur de l'écran (pixels)
     * @param height  hauteur de l'écran (pixels)
     * @param scale   pixels par unité du monde au point visé
     * @param tilt    inclinaison (radians, 0 = vue de dessus)
     */
    public Camera3D(double targetX, double targetY, int width, int height, double scale, double tilt) {
        this.width = width;
        this.height = height;
        this.cx = width / 2.0;
        this.cy = height / 2.0;
        this.focal = (height / 2.0) / Math.tan(FOV / 2);
        double dist = focal / Math.max(1e-6, scale);
        double s = Math.sin(tilt);
        double c = Math.cos(tilt);
        this.ex = targetX;
        this.ey = targetY + dist * s;
        this.ez = dist * c;
        this.fy = -s;
        this.fz = -c;
        this.uy = -c;
        this.uz = s;
    }

    public Camera3D(double targetX, double targetY, int width, int height, double scale) {
        this(targetX, targetY, width, height, scale, DEFAULT_TILT);
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public double eyeX() {
        return ex;
    }

    public double eyeY() {
        return ey;
    }

    public double eyeZ() {
        return ez;
    }

    /** Profondeur d'un point le long de l'axe de visée (plus grand = plus loin). */
    public double depth(double x, double y, double z) {
        return (y - ey) * fy + (z - ez) * fz;
    }

    /**
     * Projette un point du monde. {@code out} reçoit {sx, sy, profondeur}.
     *
     * @return {@code false} si le point est derrière la caméra
     */
    public boolean project(double x, double y, double z, double[] out) {
        double dy = y - ey;
        double dz = z - ez;
        double depth = dy * fy + dz * fz;
        if (depth < NEAR) {
            return false;
        }
        double xc = x - ex;
        double yc = dy * uy + dz * uz;
        out[0] = cx + focal * xc / depth;
        out[1] = cy - focal * yc / depth;
        out[2] = depth;
        return true;
    }

    /** Pixels par unité du monde à cet endroit. */
    public double scaleAt(double x, double y, double z) {
        return focal / Math.max(NEAR, depth(x, y, z));
    }

    /** Pixels par unité du monde pour une profondeur donnée (troisième valeur de {@link #project}). */
    public double focalScale(double depth) {
        return focal / Math.max(NEAR, depth);
    }

    /** Vrai si une sphère de ce rayon autour du point peut être visible. */
    public boolean visible(double x, double y, double z, double radius) {
        if (!project(x, y, z, tmp)) {
            return false;
        }
        double m = radius * focal / tmp[2];
        return tmp[0] >= -m && tmp[0] <= width + m && tmp[1] >= -m && tmp[1] <= height + m;
    }

    /**
     * Contexte graphique « collé » au plan horizontal de hauteur {@code z} autour du point (x, y) : on y dessine
     * en coordonnées du monde, comme en 2D, et le dessin apparaît couché sur le plan, en perspective (approximation
     * locale, très bonne pour les petits objets).
     */
    public Graphics2D decal(Graphics2D g, double x, double y, double z) {
        Graphics2D dg = (Graphics2D) g.create();
        dg.transform(planeTransform(x, y, z));
        return dg;
    }

    /** Transformation affine locale du plan z vers l'écran autour de (x, y). */
    public AffineTransform planeTransform(double x, double y, double z) {
        double e = 1.0;
        if (!project(x, y, z, tmp) || !project(x + e, y, z, tmp2) || !project(x, y + e, z, tmp3)) {
            return new AffineTransform(0, 0, 0, 0, -10000, -10000);
        }
        double m00 = (tmp2[0] - tmp[0]) / e;
        double m10 = (tmp2[1] - tmp[1]) / e;
        double m01 = (tmp3[0] - tmp[0]) / e;
        double m11 = (tmp3[1] - tmp[1]) / e;
        return new AffineTransform(m00, m10, m01, m11, tmp[0] - m00 * x - m01 * y, tmp[1] - m10 * x - m11 * y);
    }

    /** Projette exactement une forme posée sur le plan de hauteur {@code z} (les courbes sont aplaties). */
    public Path2D.Double projectShape(Shape shape, double z) {
        Path2D.Double out = new Path2D.Double();
        PathIterator it = new FlatteningPathIterator(shape.getPathIterator(null), 1.5);
        double[] c = new double[6];
        boolean open = false;
        while (!it.isDone()) {
            int type = it.currentSegment(c);
            if (type == PathIterator.SEG_CLOSE) {
                if (open) {
                    out.closePath();
                }
                open = false;
            } else if (project(c[0], c[1], z, tmp)) {
                if (type == PathIterator.SEG_MOVETO || !open) {
                    out.moveTo(tmp[0], tmp[1]);
                    open = true;
                } else {
                    out.lineTo(tmp[0], tmp[1]);
                }
            } else {
                open = false;
            }
            it.next();
        }
        return out;
    }

    /**
     * Point du plan de hauteur {@code z} vu à la position (sx, sy) de l'écran (visée à la souris).
     *
     * @return {@code false} si ce pixel regarde au-dessus de l'horizon
     */
    public boolean unproject(double sx, double sy, double z, double[] out) {
        double rx = (sx - cx) / focal;
        double ru = -(sy - cy) / focal;
        double dy = fy + uy * ru;
        double dz = fz + uz * ru;
        if (dz > -1e-4) {
            return false;
        }
        double t = (z - ez) / dz;
        out[0] = ex + rx * t;
        out[1] = ey + dy * t;
        return true;
    }

    /**
     * Zone du plan de hauteur {@code z} vue par la caméra : {minX, minY, maxX, maxY}.
     */
    public double[] planeBounds(double z) {
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        double[][] corners = {{0, 0}, {width, 0}, {0, height}, {width, height}};
        for (double[] corner : corners) {
            double rx = (corner[0] - cx) / focal;
            double ru = -(corner[1] - cy) / focal;
            // direction = f + r * rx + u * ru, avec r = (1, 0, 0)
            double dx = rx;
            double dy = fy + uy * ru;
            double dz = fz + uz * ru;
            if (dz > -1e-3) {
                dz = -1e-3; // rayon presque horizontal : on borne la distance
            }
            double t = Math.min((z - ez) / dz, 40000);
            double px = ex + dx * t;
            double py = ey + dy * t;
            minX = Math.min(minX, px);
            minY = Math.min(minY, py);
            maxX = Math.max(maxX, px);
            maxY = Math.max(maxY, py);
        }
        return new double[]{minX, minY, maxX, maxY};
    }
}
