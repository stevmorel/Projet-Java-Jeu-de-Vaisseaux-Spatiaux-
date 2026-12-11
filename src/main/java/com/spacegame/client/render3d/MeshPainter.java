package com.spacegame.client.render3d;

import java.awt.Color;
import java.awt.Graphics2D;

/**
 * Dessine un {@link Mesh} posé dans le monde : rotation (roulis puis cap), mise à l'échelle, projection par la
 * {@link Camera3D}, élimination des faces arrière, éclairage plat (lumière directionnelle + ambiance) et tri des
 * faces de la plus lointaine à la plus proche (algorithme du peintre). Réutilise ses tampons : une instance par
 * fil de dessin.
 */
public final class MeshPainter {

    /** Direction de la lumière (vers la source) : en haut, au nord-ouest. */
    private static final double LX;
    private static final double LY;
    private static final double LZ;

    static {
        double x = -0.35;
        double y = -0.55;
        double z = 0.85;
        double l = Math.sqrt(x * x + y * y + z * z);
        LX = x / l;
        LY = y / l;
        LZ = z / l;
    }

    private double[] wx = new double[64];
    private double[] wy = new double[64];
    private double[] wz = new double[64];
    private double[] sx = new double[64];
    private double[] sy = new double[64];
    private double[] keys = new double[64];
    private int[] order = new int[64];
    private int[] shadedColor = new int[64];
    private final int[] px = new int[64];
    private final int[] py = new int[64];
    private final double[] out = new double[3];

    /**
     * @param yaw   cap (rotation autour de z, même sens que l'angle du jeu)
     * @param roll  roulis (rotation autour de l'axe avant du modèle)
     * @param alpha opacité globale (1 = opaque)
     */
    public void draw(Graphics2D g, Camera3D cam, Mesh m, double x, double y, double z, double yaw, double roll,
                     double scale, float alpha) {
        int nv = m.vertexCount();
        ensureVertices(nv);
        double cy = Math.cos(yaw);
        double sy0 = Math.sin(yaw);
        double cr = Math.cos(roll);
        double sr = Math.sin(roll);
        double[] v = m.vertices;
        for (int i = 0; i < nv; i++) {
            double lx = v[i * 3];
            double ly = v[i * 3 + 1];
            double lz = v[i * 3 + 2];
            double ry = ly * cr - lz * sr;
            double rz = ly * sr + lz * cr;
            double gx = (lx * cy - ry * sy0) * scale + x;
            double gy = (lx * sy0 + ry * cy) * scale + y;
            double gz = rz * scale + z;
            wx[i] = gx;
            wy[i] = gy;
            wz[i] = gz;
            if (!cam.project(gx, gy, gz, out)) {
                return;
            }
            sx[i] = out[0];
            sy[i] = out[1];
        }

        int nf = m.faceCount();
        ensureFaces(nf);
        int visible = 0;
        double ex = cam.eyeX();
        double ey = cam.eyeY();
        double ez = cam.eyeZ();
        int alphaByte = Math.max(0, Math.min(255, Math.round(alpha * 255)));
        for (int f = 0; f < nf; f++) {
            double nx0 = m.normals[f * 3];
            double ny0 = m.normals[f * 3 + 1];
            double nz0 = m.normals[f * 3 + 2];
            double ny1 = ny0 * cr - nz0 * sr;
            double nz = ny0 * sr + nz0 * cr;
            double nx = nx0 * cy - ny1 * sy0;
            double ny = nx0 * sy0 + ny1 * cy;
            int[] face = m.faces[f];
            double mx = 0;
            double my = 0;
            double mz = 0;
            for (int idx : face) {
                mx += wx[idx];
                my += wy[idx];
                mz += wz[idx];
            }
            mx /= face.length;
            my /= face.length;
            mz /= face.length;
            if (nx * (ex - mx) + ny * (ey - my) + nz * (ez - mz) <= 0) {
                continue; // face tournée vers l'arrière
            }
            int base = m.colors[f];
            int c;
            if (m.emissive[f]) {
                c = base;
            } else {
                double lambert = Math.max(0, nx * LX + ny * LY + nz * LZ);
                c = Shapes3D.shade(base, 0.34 + 0.86 * lambert);
                if (lambert > 0.93) {
                    c = Shapes3D.shade(c, 1 + (lambert - 0.93) * 4); // reflet
                }
            }
            int a = ((base >>> 24) * alphaByte) / 255;
            shadedColor[visible] = (a << 24) | (c & 0xFFFFFF);
            keys[visible] = cam.depth(mx, my, mz);
            order[visible] = f;
            visible++;
        }
        sortDescending(visible);
        for (int k = 0; k < visible; k++) {
            int[] face = m.faces[order[k]];
            int n = Math.min(face.length, px.length);
            for (int i = 0; i < n; i++) {
                px[i] = (int) Math.round(sx[face[i]]);
                py[i] = (int) Math.round(sy[face[i]]);
            }
            Color color = new Color(shadedColor[k], true);
            g.setColor(color);
            g.fillPolygon(px, py, n);
            if (color.getAlpha() == 255) {
                g.drawPolygon(px, py, n); // masque les fentes entre facettes voisines
            }
        }
    }

    /** Position dans le monde d'un point du repère local (mêmes paramètres que {@link #draw}). */
    public static void toWorld(double lx, double ly, double lz, double x, double y, double z, double yaw, double roll,
                               double scale, double[] result) {
        double cr = Math.cos(roll);
        double sr = Math.sin(roll);
        double ry = ly * cr - lz * sr;
        double rz = ly * sr + lz * cr;
        double cy = Math.cos(yaw);
        double sy = Math.sin(yaw);
        result[0] = (lx * cy - ry * sy) * scale + x;
        result[1] = (lx * sy + ry * cy) * scale + y;
        result[2] = rz * scale + z;
    }

    private void sortDescending(int n) {
        for (int i = 1; i < n; i++) {
            double k = keys[i];
            int o = order[i];
            int c = shadedColor[i];
            int j = i - 1;
            while (j >= 0 && keys[j] < k) {
                keys[j + 1] = keys[j];
                order[j + 1] = order[j];
                shadedColor[j + 1] = shadedColor[j];
                j--;
            }
            keys[j + 1] = k;
            order[j + 1] = o;
            shadedColor[j + 1] = c;
        }
    }

    private void ensureVertices(int n) {
        if (wx.length < n) {
            wx = new double[n];
            wy = new double[n];
            wz = new double[n];
            sx = new double[n];
            sy = new double[n];
        }
    }

    private void ensureFaces(int n) {
        if (keys.length < n) {
            keys = new double[n];
            order = new int[n];
            shadedColor = new int[n];
        }
    }
}
