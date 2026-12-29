package com.photonstrike.ar;

import java.nio.FloatBuffer;

/** A static interleaved vertex mesh: [pos3, normal3, color3], stride 9 floats. */
public final class Mesh {
    public final FloatBuffer buffer;
    public final int vertices;

    public Mesh(FloatBuffer buffer, int vertices) {
        this.buffer = buffer;
        this.vertices = vertices;
    }
}
