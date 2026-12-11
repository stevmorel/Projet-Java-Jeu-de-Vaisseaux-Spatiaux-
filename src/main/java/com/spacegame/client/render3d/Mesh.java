package com.spacegame.client.render3d;

import java.util.ArrayList;
import java.util.List;

/**
 * Maillage 3D à facettes planes (repère local, unités libres) : sommets, faces (polygones convexes), couleur de
 * chaque face et normale sortante précalculée. Construit avec les méthodes de {@link Builder}.
 */
public final class Mesh {

    final double[] vertices;
    final int[][] faces;
    final int[] colors;
    final boolean[] emissive;
    final double[] normals;

    private Mesh(double[] vertices, int[][] faces, int[] colors, boolean[] emissive) {
        this.vertices = vertices;
        this.faces = faces;
        this.colors = colors;
        this.emissive = emissive;
        this.normals = new double[faces.length * 3];
        for (int f = 0; f < faces.length; f++) {
            double[] n = newell(vertices, faces[f]);
            normals[f * 3] = n[0];
            normals[f * 3 + 1] = n[1];
            normals[f * 3 + 2] = n[2];
        }
    }

    public int faceCount() {
        return faces.length;
    }

    public int vertexCount() {
        return vertices.length / 3;
    }

    /** Normale unitaire d'un polygone (méthode de Newell, robuste aux sommets presque alignés). */
    static double[] newell(double[] v, int[] face) {
        double nx = 0;
        double ny = 0;
        double nz = 0;
        for (int i = 0; i < face.length; i++) {
            int a = face[i] * 3;
            int b = face[(i + 1) % face.length] * 3;
            nx += (v[a + 1] - v[b + 1]) * (v[a + 2] + v[b + 2]);
            ny += (v[a + 2] - v[b + 2]) * (v[a] + v[b]);
            nz += (v[a] - v[b]) * (v[a + 1] + v[b + 1]);
        }
        double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-12) {
            return new double[]{0, 0, 1};
        }
        return new double[]{nx / len, ny / len, nz / len};
    }

    /** Assemble un maillage face par face. */
    public static final class Builder {

        private final List<double[]> verts = new ArrayList<>();
        private final List<int[]> faceList = new ArrayList<>();
        private final List<Integer> colorList = new ArrayList<>();
        private final List<Boolean> emissiveList = new ArrayList<>();

        public int vertex(double x, double y, double z) {
            verts.add(new double[]{x, y, z});
            return verts.size() - 1;
        }

        /** Ajoute une face dans l'ordre donné (sens trigonométrique vu de l'extérieur). */
        public Builder face(int color, boolean glow, int... idx) {
            if (area(idx) > 1e-10) {
                faceList.add(idx);
                colorList.add(color);
                emissiveList.add(glow);
            }
            return this;
        }

        /** Ajoute une face en l'orientant pour que sa normale s'éloigne du point de référence. */
        public Builder faceAwayFrom(double rx, double ry, double rz, int color, boolean glow, int... idx) {
            double[] flat = flat();
            double[] n = newell(flat, idx);
            double cx = 0;
            double cy = 0;
            double cz = 0;
            for (int i : idx) {
                cx += flat[i * 3];
                cy += flat[i * 3 + 1];
                cz += flat[i * 3 + 2];
            }
            cx /= idx.length;
            cy /= idx.length;
            cz /= idx.length;
            if (n[0] * (cx - rx) + n[1] * (cy - ry) + n[2] * (cz - rz) < 0) {
                int[] rev = new int[idx.length];
                for (int i = 0; i < idx.length; i++) {
                    rev[i] = idx[idx.length - 1 - i];
                }
                idx = rev;
            }
            return face(color, glow, idx);
        }

        private double area(int[] idx) {
            double ax = 0;
            double ay = 0;
            double az = 0;
            double[] o = verts.get(idx[0]);
            for (int i = 1; i + 1 < idx.length; i++) {
                double[] a = verts.get(idx[i]);
                double[] b = verts.get(idx[i + 1]);
                double ux = a[0] - o[0];
                double uy = a[1] - o[1];
                double uz = a[2] - o[2];
                double vx = b[0] - o[0];
                double vy = b[1] - o[1];
                double vz = b[2] - o[2];
                ax += uy * vz - uz * vy;
                ay += uz * vx - ux * vz;
                az += ux * vy - uy * vx;
            }
            return Math.sqrt(ax * ax + ay * ay + az * az) / 2;
        }

        private double[] flat() {
            double[] flat = new double[verts.size() * 3];
            for (int i = 0; i < verts.size(); i++) {
                double[] v = verts.get(i);
                flat[i * 3] = v[0];
                flat[i * 3 + 1] = v[1];
                flat[i * 3 + 2] = v[2];
            }
            return flat;
        }

        public Mesh build() {
            int[][] f = faceList.toArray(new int[0][]);
            int[] c = new int[colorList.size()];
            boolean[] e = new boolean[emissiveList.size()];
            for (int i = 0; i < c.length; i++) {
                c[i] = colorList.get(i);
                e[i] = emissiveList.get(i);
            }
            return new Mesh(flat(), f, c, e);
        }
    }
}
