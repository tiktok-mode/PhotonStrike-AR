package com.photonstrike.ar;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;

/**
 * Procedural mesh builder: boxes, rotated boxes, tapered cylinders, spheres.
 * Produces interleaved [px,py,pz, nx,ny,nz, r,g,b] meshes (stride 9 floats).
 * Face culling is disabled in the renderer, so winding order is not critical.
 */
public final class MeshBuilder {

    private final ArrayList<Float> d = new ArrayList<>();
    private int count = 0;

    private void v(float px, float py, float pz, float nx, float ny, float nz, float[] c) {
        d.add(px); d.add(py); d.add(pz);
        d.add(nx); d.add(ny); d.add(nz);
        d.add(c[0]); d.add(c[1]); d.add(c[2]);
        count++;
    }

    private void tri(float[] a, float[] b, float[] c3, float[] n, float[] col) {
        v(a[0], a[1], a[2], n[0], n[1], n[2], col);
        v(b[0], b[1], b[2], n[0], n[1], n[2], col);
        v(c3[0], c3[1], c3[2], n[0], n[1], n[2], col);
    }

    private void quad(float[] p, float[] n, float[] col) {
        tri(new float[]{p[0], p[1], p[2]}, new float[]{p[3], p[4], p[5]}, new float[]{p[6], p[7], p[8]}, n, col);
        tri(new float[]{p[0], p[1], p[2]}, new float[]{p[6], p[7], p[8]}, new float[]{p[9], p[10], p[11]}, n, col);
    }

    /** Axis-aligned box centered at (cx,cy,cz) with full sizes (sx,sy,sz). */
    public void addBox(float cx, float cy, float cz, float sx, float sy, float sz, float[] col) {
        boxImpl(cx, cy, cz, sx, sy, sz, 0f, col);
    }

    /** Box rotated around the Y axis by angleDeg (degrees). */
    public void addBoxRotY(float cx, float cy, float cz, float sx, float sy, float sz, float angleDeg, float[] col) {
        boxImpl(cx, cy, cz, sx, sy, sz, angleDeg, col);
    }

    private void boxImpl(float cx, float cy, float cz, float sx, float sy, float sz, float aDeg, float[] col) {
        float a = (float) Math.toRadians(aDeg);
        float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
        float hx = sx * 0.5f, hy = sy * 0.5f, hz = sz * 0.5f;
        float[][] c = {
            {cx - hx, cy - hy, cz + hz}, {cx + hx, cy - hy, cz + hz}, {cx + hx, cy + hy, cz + hz}, {cx - hx, cy + hy, cz + hz},
            {cx - hx, cy - hy, cz - hz}, {cx + hx, cy - hy, cz - hz}, {cx + hx, cy + hy, cz - hz}, {cx - hx, cy + hy, cz - hz},
        };
        if (aDeg != 0f) {
            for (float[] p : c) {
                float x = p[0] - cx, z = p[2] - cz;
                float rx = x * ca + z * sa;
                float rz = -x * sa + z * ca;
                p[0] = cx + rx; p[2] = cz + rz;
            }
        }
        int[][] faces = {
            {0, 1, 2, 3}, {4, 7, 6, 5}, {1, 5, 6, 2}, {0, 3, 7, 4}, {3, 2, 6, 7}, {0, 4, 5, 1}
        };
        float[][] norms = {{0, 0, 1}, {0, 0, -1}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};
        for (int f = 0; f < 6; f++) {
            float n0 = norms[f][0], n1 = norms[f][1], n2 = norms[f][2];
            if (aDeg != 0f) {
                float rx = n0 * ca + n2 * sa;
                float rz = -n0 * sa + n2 * ca;
                n0 = rx; n2 = rz;
            }
            int[] q = faces[f];
            float[] p = new float[12];
            for (int i = 0; i < 4; i++) {
                p[i * 3] = c[q[i]][0]; p[i * 3 + 1] = c[q[i]][1]; p[i * 3 + 2] = c[q[i]][2];
            }
            quad(p, new float[]{n0, n1, n2}, col);
        }
    }

    /**
     * Tapered cylinder centered at (cx,cy,cz). axis: 0=X, 1=Y, 2=Z.
     * r1 = radius at the negative end, r2 = radius at the positive end.
     */
    public void addCylinder(float cx, float cy, float cz, float r1, float r2, float len, int axis, int seg, float[] col) {
        float h = len * 0.5f;
        for (int s = 0; s < seg; s++) {
            float a0 = (float) (Math.PI * 2.0 * s / seg);
            float a1 = (float) (Math.PI * 2.0 * (s + 1) / seg);
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float[] A = cylPt(cx, cy, cz, c0 * r1, -h, s0 * r1, axis);
            float[] B = cylPt(cx, cy, cz, c0 * r2, +h, s0 * r2, axis);
            float[] C = cylPt(cx, cy, cz, c1 * r2, +h, s1 * r2, axis);
            float[] D = cylPt(cx, cy, cz, c1 * r1, -h, s1 * r1, axis);
            float am = (a0 + a1) * 0.5f;
            float[] rn = radialN(am, axis);
            quad(new float[]{A[0], A[1], A[2], B[0], B[1], B[2], C[0], C[1], C[2], D[0], D[1], D[2]}, rn, col);
        }
        // caps
        float[] nPos = capN(axis, 1), nNeg = capN(axis, -1);
        float[] cPos = cylPt(cx, cy, cz, 0, h, 0, axis);
        float[] cNeg = cylPt(cx, cy, cz, 0, -h, 0, axis);
        for (int s = 0; s < seg; s++) {
            float a0 = (float) (Math.PI * 2.0 * s / seg);
            float a1 = (float) (Math.PI * 2.0 * (s + 1) / seg);
            float[] t0 = cylPt(cx, cy, cz, (float) Math.cos(a0) * r2, h, (float) Math.sin(a0) * r2, axis);
            float[] t1 = cylPt(cx, cy, cz, (float) Math.cos(a1) * r2, h, (float) Math.sin(a1) * r2, axis);
            float[] b0 = cylPt(cx, cy, cz, (float) Math.cos(a0) * r1, -h, (float) Math.sin(a0) * r1, axis);
            float[] b1 = cylPt(cx, cy, cz, (float) Math.cos(a1) * r1, -h, (float) Math.sin(a1) * r1, axis);
            tri(cPos, t0, t1, nPos, col);
            tri(cNeg, b0, b1, nNeg, col);
        }
    }

    private float[] cylPt(float cx, float cy, float cz, float u, float a, float w, int axis) {
        if (axis == 0) return new float[]{cx + a, cy + u, cz + w};
        if (axis == 2) return new float[]{cx + u, cy + w, cz + a};
        return new float[]{cx + u, cy + a, cz + w};
    }

    private float[] radialN(float am, int axis) {
        float c = (float) Math.cos(am), s = (float) Math.sin(am);
        if (axis == 0) return new float[]{0, c, s};
        if (axis == 2) return new float[]{c, s, 0};
        return new float[]{c, 0, s};
    }

    private float[] capN(int axis, int sign) {
        if (axis == 0) return new float[]{sign, 0, 0};
        if (axis == 2) return new float[]{0, 0, sign};
        return new float[]{0, sign, 0};
    }

    /** UV sphere centered at (cx,cy,cz). */
    public void addSphere(float cx, float cy, float cz, float radius, int rings, int sectors, float[] col) {
        for (int i = 0; i < rings; i++) {
            double la0 = Math.PI * (-0.5 + (double) i / rings);
            double la1 = Math.PI * (-0.5 + (double) (i + 1) / rings);
            for (int j = 0; j < sectors; j++) {
                double lo0 = Math.PI * 2.0 * j / sectors;
                double lo1 = Math.PI * 2.0 * (j + 1) / sectors;
                float[] p00 = sphPt(cx, cy, cz, radius, la0, lo0);
                float[] p10 = sphPt(cx, cy, cz, radius, la1, lo0);
                float[] p11 = sphPt(cx, cy, cz, radius, la1, lo1);
                float[] p01 = sphPt(cx, cy, cz, radius, la0, lo1);
                float mx = (p00[0] + p11[0]) * 0.5f - cx;
                float my = (p00[1] + p11[1]) * 0.5f - cy;
                float mz = (p00[2] + p11[2]) * 0.5f - cz;
                float ml = (float) Math.sqrt(mx * mx + my * my + mz * mz);
                if (ml < 1e-6f) ml = 1f;
                quad(new float[]{p00[0], p00[1], p00[2], p10[0], p10[1], p10[2], p11[0], p11[1], p11[2], p01[0], p01[1], p01[2]},
                        new float[]{mx / ml, my / ml, mz / ml}, col);
            }
        }
    }

    private float[] sphPt(float cx, float cy, float cz, float r, double lat, double lon) {
        return new float[]{
            cx + r * (float) (Math.cos(lat) * Math.cos(lon)),
            cy + r * (float) Math.sin(lat),
            cz + r * (float) (Math.cos(lat) * Math.sin(lon))
        };
    }

    public int vertexCount() {
        return count;
    }

    public Mesh build() {
        FloatBuffer fb = ByteBuffer.allocateDirect(d.size() * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        for (float f : d) fb.put(f);
        fb.position(0);
        return new Mesh(fb, count);
    }
}
