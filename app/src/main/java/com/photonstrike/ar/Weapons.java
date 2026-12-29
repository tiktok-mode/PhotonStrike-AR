package com.photonstrike.ar;

/** Procedural 3D weapon models (sci-fi photon guns, metallic + emissive parts). */
public final class Weapons {

    // Metal palette
    public static final float[] GUNMETAL = {0.13f, 0.14f, 0.17f};
    public static final float[] DARK     = {0.07f, 0.075f, 0.09f};
    public static final float[] SILVER   = {0.36f, 0.38f, 0.42f};
    public static final float[] GRIP     = {0.10f, 0.11f, 0.125f};
    // Emissive palette (also used as beam colors)
    public static final float[] CYAN     = {0.15f, 0.85f, 1.0f};
    public static final float[] BLUE     = {0.45f, 0.70f, 1.0f};
    public static final float[] VIOLET   = {0.75f, 0.40f, 1.0f};

    private Weapons() {
    }

    /** Rifle "AR-7 PHOTON" — barrel points toward -Z. */
    public static void buildRifle(MeshBuilder m, MeshBuilder g) {
        m.addBox(0f, 0.02f, -0.06f, 0.05f, 0.075f, 0.30f, GUNMETAL);
        m.addBox(0f, 0.068f, -0.10f, 0.03f, 0.018f, 0.22f, DARK);
        m.addCylinder(0f, 0.02f, -0.245f, 0.014f, 0.012f, 0.14f, 2, 10, SILVER);
        m.addCylinder(0f, 0.02f, -0.322f, 0.020f, 0.020f, 0.030f, 2, 10, DARK);
        m.addBox(0f, 0.005f, 0.16f, 0.045f, 0.06f, 0.14f, DARK);
        m.addBox(0f, -0.06f, 0.055f, 0.032f, 0.10f, 0.04f, GRIP);
        m.addBox(0f, -0.07f, -0.05f, 0.03f, 0.10f, 0.05f, DARK);
        m.addBox(0f, 0.088f, -0.18f, 0.022f, 0.022f, 0.05f, DARK);
        m.addBox(0f, -0.045f, -0.15f, 0.028f, 0.07f, 0.035f, GRIP);
        g.addBox(0f, 0.052f, -0.02f, 0.012f, 0.008f, 0.20f, CYAN);
        g.addBox(0f, 0.02f, 0.09f, 0.054f, 0.03f, 0.03f, CYAN);
        g.addCylinder(0f, 0.02f, -0.338f, 0.023f, 0.023f, 0.012f, 2, 10, CYAN);
        g.addBox(0f, 0.088f, -0.206f, 0.016f, 0.014f, 0.006f, CYAN);
    }

    /** Pistol "VEGA-9". */
    public static void buildPistol(MeshBuilder m, MeshBuilder g) {
        m.addBox(0f, 0.02f, -0.04f, 0.038f, 0.055f, 0.16f, GUNMETAL);
        m.addBox(0f, 0.055f, -0.04f, 0.042f, 0.025f, 0.17f, SILVER);
        m.addCylinder(0f, 0.02f, -0.13f, 0.011f, 0.011f, 0.04f, 2, 10, DARK);
        m.addBox(0f, -0.045f, 0.035f, 0.034f, 0.095f, 0.04f, GRIP);
        m.addBox(0f, -0.02f, 0.0f, 0.010f, 0.018f, 0.05f, DARK);
        g.addBox(0f, 0.045f, -0.03f, 0.010f, 0.006f, 0.10f, BLUE);
        g.addCylinder(0f, 0.02f, -0.152f, 0.014f, 0.014f, 0.010f, 2, 10, BLUE);
    }

    /** SMG "NOVA". */
    public static void buildSmg(MeshBuilder m, MeshBuilder g) {
        m.addBox(0f, 0.02f, -0.05f, 0.046f, 0.065f, 0.22f, GUNMETAL);
        m.addCylinder(0f, 0.02f, -0.195f, 0.012f, 0.010f, 0.12f, 2, 10, SILVER);
        m.addCylinder(0f, 0.02f, -0.258f, 0.018f, 0.018f, 0.025f, 2, 10, DARK);
        m.addBox(0f, 0.062f, -0.08f, 0.028f, 0.016f, 0.16f, DARK);
        m.addBox(0f, -0.05f, 0.045f, 0.03f, 0.09f, 0.038f, GRIP);
        m.addBox(0f, -0.085f, -0.06f, 0.026f, 0.13f, 0.04f, DARK);
        m.addCylinder(0f, 0.02f, 0.13f, 0.010f, 0.010f, 0.10f, 2, 8, SILVER);
        g.addBox(0f, 0.048f, -0.03f, 0.010f, 0.007f, 0.14f, VIOLET);
        g.addCylinder(0f, 0.02f, -0.272f, 0.020f, 0.020f, 0.010f, 2, 10, VIOLET);
    }
}
