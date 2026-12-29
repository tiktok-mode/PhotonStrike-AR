package com.photonstrike.ar;

/** Enemy drone: runtime state + procedural mesh builders. */
public final class Drone {

    public final float[] pos = new float[3];
    public float hp;
    public float maxHp;
    public float speed;
    public float scale = 1f;
    public float phase;
    public float rotor;
    public float hitFlash;
    public boolean alive = true;

    public void update(float dt) {
        phase += dt * 2.2f;
        rotor += dt * 22f;
        if (hitFlash > 0) hitFlash = Math.max(0f, hitFlash - dt * 5f);
        float d = len(pos);
        if (d > 1e-4f) {
            float ux = -pos[0] / d, uy = -pos[1] / d, uz = -pos[2] / d;
            // lateral wobble (horizontal perpendicular)
            float px = -uz, pz = ux;
            float pl = (float) Math.sqrt(px * px + pz * pz);
            if (pl > 1e-4f) {
                float w = (float) Math.sin(phase * 1.9) * 0.5f;
                ux += px / pl * w;
                uz += pz / pl * w;
                float ul = (float) Math.sqrt(ux * ux + uz * uz + uy * uy);
                ux /= ul; uy /= ul; uz /= ul;
            }
            pos[0] += ux * speed * dt;
            pos[1] += uy * speed * dt;
            pos[2] += uz * speed * dt;
        }
    }

    public static float len(float[] p) {
        return (float) Math.sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]);
    }

    // ---------- meshes ----------

    public static void buildBody(MeshBuilder m) {
        m.addSphere(0f, 0f, 0f, 0.17f, 7, 12, new float[]{0.17f, 0.19f, 0.22f});
        // rotor hubs at the four diagonal arm tips
        for (int i = 0; i < 4; i++) {
            float sx = (i == 0 || i == 3) ? 0.205f : -0.205f;
            float sz = (i < 2) ? -0.205f : 0.205f;
            m.addCylinder(sx, 0.065f, sz, 0.012f, 0.012f, 0.030f, 1, 8, Weapons.SILVER);
        }
        // arms
        m.addBoxRotY(0.17f, 0.05f, 0f, 0.24f, 0.014f, 0.030f, 45f, Weapons.DARK);
        m.addBoxRotY(0.17f, 0.05f, 0f, 0.24f, 0.014f, 0.030f, 135f, Weapons.DARK);
        m.addBoxRotY(0.17f, 0.05f, 0f, 0.24f, 0.014f, 0.030f, 225f, Weapons.DARK);
        m.addBoxRotY(0.17f, 0.05f, 0f, 0.24f, 0.014f, 0.030f, 315f, Weapons.DARK);
        // belly sensor pod
        m.addBox(0f, -0.16f, 0.02f, 0.06f, 0.05f, 0.08f, Weapons.DARK);
    }

    public static void buildGlow(MeshBuilder g) {
        g.addSphere(0f, 0.03f, -0.165f, 0.055f, 4, 8, new float[]{1.0f, 0.25f, 0.15f});
        g.addCylinder(0f, -0.10f, 0f, 0.20f, 0.20f, 0.016f, 1, 18, new float[]{0.2f, 0.8f, 1.0f});
    }

    /** Rotor disc centered at origin (drawn 4x, spun around Y). */
    public static void buildRotor(MeshBuilder r) {
        r.addBoxRotY(0f, 0f, 0f, 0.26f, 0.005f, 0.020f, 0f, new float[]{0.24f, 0.26f, 0.30f});
        r.addBoxRotY(0f, 0f, 0f, 0.26f, 0.005f, 0.020f, 90f, new float[]{0.24f, 0.26f, 0.30f});
        r.addCylinder(0f, 0f, 0f, 0.011f, 0.011f, 0.014f, 1, 6, Weapons.DARK);
    }
}
