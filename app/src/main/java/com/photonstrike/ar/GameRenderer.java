package com.photonstrike.ar;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** OpenGL renderer: weapon + drones in a gyro-anchored AR world over the camera feed. */
public final class GameRenderer implements GLSurfaceView.Renderer {

    private static final String VS_MAIN =
            "uniform mat4 uMVP;\n" +
            "uniform mat4 uMV;\n" +
            "attribute vec4 aPos;\n" +
            "attribute vec3 aNormal;\n" +
            "attribute vec3 aColor;\n" +
            "varying vec3 vN;\n" +
            "varying vec3 vC;\n" +
            "varying vec3 vP;\n" +
            "void main() {\n" +
            "    gl_Position = uMVP * aPos;\n" +
            "    vN = (uMV * vec4(aNormal, 0.0)).xyz;\n" +
            "    vP = (uMV * aPos).xyz;\n" +
            "    vC = aColor;\n" +
            "}\n";

    private static final String FS_MAIN =
            "precision mediump float;\n" +
            "uniform vec3 uLightDir;\n" +
            "uniform float uEmissive;\n" +
            "uniform float uAlpha;\n" +
            "varying vec3 vN;\n" +
            "varying vec3 vC;\n" +
            "varying vec3 vP;\n" +
            "void main() {\n" +
            "    vec3 col;\n" +
            "    if (uEmissive > 0.98) {\n" +
            "        col = vC;\n" +
            "    } else {\n" +
            "        vec3 N = normalize(vN);\n" +
            "        vec3 L = normalize(uLightDir);\n" +
            "        vec3 V = normalize(-vP);\n" +
            "        vec3 H = normalize(L + V);\n" +
            "        float diff = max(dot(N, L), 0.0);\n" +
            "        float spec = pow(max(dot(N, H), 0.0), 26.0);\n" +
            "        float rim = pow(1.0 - max(dot(N, V), 0.0), 2.5);\n" +
            "        vec3 lit = vC * (0.16 + diff * 0.95) + vec3(0.9, 0.95, 1.0) * spec * 0.4 + vec3(0.2, 0.7, 1.0) * rim * 0.35;\n" +
            "        col = mix(lit, vC * 1.7, clamp(uEmissive, 0.0, 1.0));\n" +
            "    }\n" +
            "    gl_FragColor = vec4(col, uAlpha);\n" +
            "}\n";

    private static final String VS_PTS =
            "uniform mat4 uVPW;\n" +
            "uniform mat4 uVPD;\n" +
            "uniform float uPtScale;\n" +
            "attribute vec3 aP;\n" +
            "attribute float aS;\n" +
            "attribute vec3 aC;\n" +
            "attribute float aDisp;\n" +
            "varying vec3 vC;\n" +
            "void main() {\n" +
            "    vec4 cp;\n" +
            "    if (aDisp > 0.5) {\n" +
            "        cp = uVPD * vec4(aP, 1.0);\n" +
            "    } else {\n" +
            "        cp = uVPW * vec4(aP, 1.0);\n" +
            "    }\n" +
            "    gl_Position = cp;\n" +
            "    gl_PointSize = clamp(aS * uPtScale / max(cp.w, 0.001), 1.0, 128.0);\n" +
            "    vC = aC;\n" +
            "}\n";

    private static final String FS_PTS =
            "precision mediump float;\n" +
            "varying vec3 vC;\n" +
            "void main() {\n" +
            "    vec2 d = gl_PointCoord - vec2(0.5);\n" +
            "    float a = 1.0 - smoothstep(0.05, 0.5, length(d));\n" +
            "    gl_FragColor = vec4(vC * a, 1.0);\n" +
            "}\n";

    private static final int MAX_TRACERS = 16;
    private static final int MAX_PUFFS = 380;

    private final GameWorld world;
    private final SensorEngine sensors;

    private int progMain, progPts;
    private int uMVP, uMV, uLightDir, uEmissive, uAlpha;
    private int aPosL, aNormalL, aColorL;
    private int uVPW, uVPD, uPtScale;
    private int aPL, aSL, aCL, aDispL;

    private final Mesh[] gunMetal = new Mesh[3];
    private final Mesh[] gunGlow = new Mesh[3];
    private Mesh droneBody, droneGlow, droneRotor;

    private final float[] proj = new float[16];
    private final float[] view = new float[16];
    private final float[] vp = new float[16];
    private final float[] mv = new float[16];
    private final float[] mvp = new float[16];
    private final float[] model = new float[16];
    private final float[] weaponModel = new float[16];
    private final float[] tmpM = new float[16];
    private final float[] ident = new float[16];
    private final float[] tmpIn = new float[4];
    private final float[] tmpOut = new float[4];
    private final float[] muzzleLocal = new float[4];
    private final float[] muzzleView = new float[3];
    private final float[] showcasePos = new float[3];

    private FloatBuffer tracerBuf;
    private FloatBuffer ptBuf;
    private int surfaceW = 1, surfaceH = 1;
    private long lastNanos = 0;
    private boolean glReady = false;
    private String glErrorMessage = null;

    public GameRenderer(GameWorld world, SensorEngine sensors) {
        this.world = world;
        this.sensors = sensors;
        Matrix.setIdentityM(ident, 0);
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        try {
            GLES20.glClearColor(0f, 0f, 0f, 0f);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthFunc(GLES20.GL_LEQUAL);
        GLES20.glDisable(GLES20.GL_CULL_FACE);

        progMain = buildProgram(VS_MAIN, FS_MAIN);
        progPts = buildProgram(VS_PTS, FS_PTS);
        uMVP = GLES20.glGetUniformLocation(progMain, "uMVP");
        uMV = GLES20.glGetUniformLocation(progMain, "uMV");
        uLightDir = GLES20.glGetUniformLocation(progMain, "uLightDir");
        uEmissive = GLES20.glGetUniformLocation(progMain, "uEmissive");
        uAlpha = GLES20.glGetUniformLocation(progMain, "uAlpha");
        aPosL = GLES20.glGetAttribLocation(progMain, "aPos");
        aNormalL = GLES20.glGetAttribLocation(progMain, "aNormal");
        aColorL = GLES20.glGetAttribLocation(progMain, "aColor");
        uVPW = GLES20.glGetUniformLocation(progPts, "uVPW");
        uVPD = GLES20.glGetUniformLocation(progPts, "uVPD");
        uPtScale = GLES20.glGetUniformLocation(progPts, "uPtScale");
        aPL = GLES20.glGetAttribLocation(progPts, "aP");
        aSL = GLES20.glGetAttribLocation(progPts, "aS");
        aCL = GLES20.glGetAttribLocation(progPts, "aC");
        aDispL = GLES20.glGetAttribLocation(progPts, "aDisp");

        buildMeshes();
        tracerBuf = ByteBuffer.allocateDirect(MAX_TRACERS * 6 * 9 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        ptBuf = ByteBuffer.allocateDirect(MAX_PUFFS * 8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        lastNanos = System.nanoTime();
            glReady = true;
            glErrorMessage = null;
        } catch (Throwable t) {
            glReady = false;
            glErrorMessage = t.getClass().getSimpleName() + ": " + t.getMessage();
            android.util.Log.e("GameRenderer", "GL init failed", t);
        }
    }

    public synchronized String getGlError() {
        return glErrorMessage;
    }

    private void buildMeshes() {
        for (int i = 0; i < 3; i++) {
            MeshBuilder m = new MeshBuilder();
            MeshBuilder g = new MeshBuilder();
            if (i == 0) Weapons.buildRifle(m, g);
            else if (i == 1) Weapons.buildPistol(m, g);
            else Weapons.buildSmg(m, g);
            gunMetal[i] = m.build();
            gunGlow[i] = g.build();
        }
        MeshBuilder b = new MeshBuilder();
        Drone.buildBody(b);
        droneBody = b.build();
        MeshBuilder glb = new MeshBuilder();
        Drone.buildGlow(glb);
        droneGlow = glb.build();
        MeshBuilder r = new MeshBuilder();
        Drone.buildRotor(r);
        droneRotor = r.build();
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        try {
            surfaceW = Math.max(1, width);
            surfaceH = Math.max(1, height);
            GLES20.glViewport(0, 0, width, height);
            float aspect = (float) surfaceW / (float) surfaceH;
            Matrix.perspectiveM(proj, 0, 55f, aspect, 0.05f, 200f);
        } catch (Throwable t) {
            glReady = false;
            glErrorMessage = t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        if (!glReady) {
            GLES20.glClearColor(0f, 0f, 0f, 0f);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
            return;
        }
        try {
            drawFrameInner(gl);
        } catch (Throwable t) {
            glReady = false;
            glErrorMessage = t.getClass().getSimpleName() + ": " + t.getMessage();
            android.util.Log.e("GameRenderer", "GL frame failed", t);
        }
    }

    private void drawFrameInner(GL10 gl) {
        long now = System.nanoTime();
        float dt = (now - lastNanos) / 1e9f;
        lastNanos = now;
        dt = Math.max(0.001f, Math.min(0.05f, dt));

        sensors.getView(view);
        int st = world.state;
        if (st == GameWorld.STATE_PLAYING) {
            world.update(dt, sensors);
        }

        computeWeaponModel();

        ArrayList<float[]> pend = world.drainPendingShots();
        if (!pend.isEmpty()) {
            GameWorld.Weapon w = world.getWeapon();
            for (float[] endWorld : pend) {
                float ex = view[0] * endWorld[0] + view[4] * endWorld[1] + view[8] * endWorld[2] + view[12];
                float ey = view[1] * endWorld[0] + view[5] * endWorld[1] + view[9] * endWorld[2] + view[13];
                float ez = view[2] * endWorld[0] + view[6] * endWorld[1] + view[10] * endWorld[2] + view[14];
                world.shots.add(new GameWorld.Shot(
                        new float[]{muzzleView[0], muzzleView[1], muzzleView[2]},
                        new float[]{ex, ey, ez}, w.beam));
                world.addMuzzlePuff(muzzleView, w.beam);
            }
        }

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);

        if (st == GameWorld.STATE_PLAYING || st == GameWorld.STATE_PAUSED) {
            drawEnemies();
            drawWeapon();
        } else {
            drawShowcase();
        }
        drawTracers();
        drawPuffs();
    }

    // ---------- weapon ----------

    private void computeWeaponModel() {
        GameWorld.Weapon w = world.getWeapon();
        float t = world.time;
        float rec = world.recoil;
        float swayX = (float) Math.sin(t * 1.7) * 0.006f;
        float swayY = (float) Math.sin(t * 2.3) * 0.005f;
        Matrix.setIdentityM(weaponModel, 0);
        Matrix.translateM(weaponModel, 0, w.pos[0] + swayX, w.pos[1] + swayY - rec * 0.008f, w.pos[2] + rec * 0.045f);
        Matrix.rotateM(weaponModel, 0, w.yaw + rec * 2.5f, 0, 1, 0);
        Matrix.rotateM(weaponModel, 0, 6f - rec * 5f, 1, 0, 0);
        Matrix.scaleM(weaponModel, 0, w.scale, w.scale, w.scale);
        muzzleLocal[0] = w.muzzle[0];
        muzzleLocal[1] = w.muzzle[1];
        muzzleLocal[2] = w.muzzle[2];
        muzzleLocal[3] = 1f;
        Matrix.multiplyMV(tmpOut, 0, weaponModel, 0, muzzleLocal, 0);
        muzzleView[0] = tmpOut[0];
        muzzleView[1] = tmpOut[1];
        muzzleView[2] = tmpOut[2];
    }

    private void drawWeapon() {
        int idx = world.weaponIdx;
        if (gunMetal[idx] == null) return;
        Matrix.multiplyMM(mvp, 0, proj, 0, weaponModel, 0);
        drawMesh(gunMetal[idx], weaponModel, mvp, 0f, 1f);
        drawMesh(gunGlow[idx], weaponModel, mvp, 1f, 1f);
    }

    // ---------- drones ----------

    private void drawEnemies() {
        synchronized (world) {
            ArrayList<Drone> ds = world.drones;
            for (int i = 0; i < ds.size(); i++) {
                Drone d = ds.get(i);
                if (!d.alive) continue;
                tmpIn[0] = d.pos[0];
                tmpIn[1] = d.pos[1];
                tmpIn[2] = d.pos[2];
                tmpIn[3] = 1f;
                Matrix.multiplyMV(tmpOut, 0, view, 0, tmpIn, 0);
                float yawDeg = (float) Math.toDegrees(Math.atan2(tmpOut[0], tmpOut[2]));
                float bob = (float) Math.sin(d.phase) * 0.06f;
                drawDrone(d.pos, true, yawDeg, bob, d.scale, d.rotor, d.hitFlash);
            }
        }
    }

    private void drawShowcase() {
        float t = world.time;
        showcasePos[0] = 0f;
        showcasePos[1] = -0.02f;
        showcasePos[2] = -2.6f;
        drawDrone(showcasePos, false, t * 40f, (float) Math.sin(t * 1.5) * 0.05f, 1.7f, t * 120f, 0f);
    }

    /** pos is world-space (worldSpace=true) or display-space (false). */
    private void drawDrone(float[] pos, boolean worldSpace, float yawDeg, float bobY,
                           float scale, float rotorAngle, float hitFlash) {
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, pos[0], pos[1] + bobY, pos[2]);
        Matrix.rotateM(model, 0, yawDeg, 0, 1, 0);
        Matrix.scaleM(model, 0, scale, scale, scale);
        if (worldSpace) {
            Matrix.multiplyMM(mv, 0, view, 0, model, 0);
        } else {
            System.arraycopy(model, 0, mv, 0, 16);
        }
        Matrix.multiplyMM(mvp, 0, proj, 0, mv, 0);
        drawMesh(droneBody, mv, mvp, hitFlash * 0.8f, 1f);
        drawMesh(droneGlow, mv, mvp, 1f, 1f);
        for (int i = 0; i < 4; i++) {
            System.arraycopy(model, 0, tmpM, 0, 16);
            float sx = (i == 0 || i == 3) ? 0.205f : -0.205f;
            float sz = (i < 2) ? -0.205f : 0.205f;
            Matrix.translateM(tmpM, 0, sx, 0.085f, sz);
            Matrix.rotateM(tmpM, 0, (i % 2 == 0) ? rotorAngle : -rotorAngle, 0, 1, 0);
            if (worldSpace) {
                Matrix.multiplyMM(mv, 0, view, 0, tmpM, 0);
            } else {
                System.arraycopy(tmpM, 0, mv, 0, 16);
            }
            Matrix.multiplyMM(mvp, 0, proj, 0, mv, 0);
            drawMesh(droneRotor, mv, mvp, 0f, 1f);
        }
    }

    // ---------- tracers + particles ----------

    private void drawTracers() {
        ArrayList<GameWorld.Shot> list;
        synchronized (world) {
            list = new ArrayList<>(world.shots);
        }
        if (list.isEmpty()) return;
        tracerBuf.clear();
        int n = 0;
        for (GameWorld.Shot s : list) {
            if (n >= MAX_TRACERS) break;
            float[] a = s.a, b = s.b;
            float dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 0.01f) continue;
            dx /= len; dy /= len; dz /= len;
            float rx, ry, rz;
            if (Math.abs(dz) > 0.9f) { rx = 1f; ry = 0f; rz = 0f; } else { rx = 0f; ry = 1f; rz = 0f; }
            float cx = dy * rz - dz * ry;
            float cy = dz * rx - dx * rz;
            float cz = dx * ry - dy * rx;
            float cl = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
            if (cl < 1e-4f) { cx = 0f; cy = 1f; cz = 0f; cl = 1f; }
            cx /= cl; cy /= cl; cz /= cl;
            float wd = 0.010f;
            float lifeK = Math.max(0f, s.life / 0.12f) * 0.9f;
            float r = s.color[0] * lifeK, g = s.color[1] * lifeK, bl = s.color[2] * lifeK;
            float nx = 0f, ny = 1f, nz = 0f;
            putTracer(a[0] - cx * wd, a[1] - cy * wd, a[2] - cz * wd, nx, ny, nz, r, g, bl);
            putTracer(a[0] + cx * wd, a[1] + cy * wd, a[2] + cz * wd, nx, ny, nz, r, g, bl);
            putTracer(b[0] + cx * wd, b[1] + cy * wd, b[2] + cz * wd, nx, ny, nz, r, g, bl);
            putTracer(a[0] - cx * wd, a[1] - cy * wd, a[2] - cz * wd, nx, ny, nz, r, g, bl);
            putTracer(b[0] + cx * wd, b[1] + cy * wd, b[2] + cz * wd, nx, ny, nz, r, g, bl);
            putTracer(b[0] - cx * wd, b[1] - cy * wd, b[2] - cz * wd, nx, ny, nz, r, g, bl);
            n++;
        }
        if (n == 0) return;
        tracerBuf.position(0);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE);
        GLES20.glDepthMask(false);
        GLES20.glColorMask(true, true, true, false);
        GLES20.glUseProgram(progMain);
        GLES20.glUniformMatrix4fv(uMVP, 1, false, proj, 0);
        GLES20.glUniformMatrix4fv(uMV, 1, false, ident, 0);
        GLES20.glUniform3f(uLightDir, 0.35f, 0.75f, 0.45f);
        GLES20.glUniform1f(uEmissive, 1f);
        GLES20.glUniform1f(uAlpha, 1f);
        tracerBuf.position(0);
        GLES20.glVertexAttribPointer(aPosL, 3, GLES20.GL_FLOAT, false, 36, tracerBuf);
        tracerBuf.position(3);
        GLES20.glVertexAttribPointer(aNormalL, 3, GLES20.GL_FLOAT, false, 36, tracerBuf);
        tracerBuf.position(6);
        GLES20.glVertexAttribPointer(aColorL, 3, GLES20.GL_FLOAT, false, 36, tracerBuf);
        GLES20.glEnableVertexAttribArray(aPosL);
        GLES20.glEnableVertexAttribArray(aNormalL);
        GLES20.glEnableVertexAttribArray(aColorL);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, n * 6);
        GLES20.glDisableVertexAttribArray(aPosL);
        GLES20.glDisableVertexAttribArray(aNormalL);
        GLES20.glDisableVertexAttribArray(aColorL);
        GLES20.glColorMask(true, true, true, true);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private void putTracer(float x, float y, float z, float nx, float ny, float nz, float r, float g, float b) {
        tracerBuf.put(x).put(y).put(z).put(nx).put(ny).put(nz).put(r).put(g).put(b);
    }

    private void drawPuffs() {
        int n;
        synchronized (world) {
            n = Math.min(world.puffs.size(), MAX_PUFFS);
            if (n == 0) return;
            ptBuf.clear();
            for (int i = 0; i < n; i++) {
                GameWorld.Puff p = world.puffs.get(i);
                float x, y, z, disp;
                if (p.display) {
                    x = p.p[0]; y = p.p[1]; z = p.p[2];
                    disp = 1f;
                } else {
                    x = view[0] * p.p[0] + view[4] * p.p[1] + view[8] * p.p[2] + view[12];
                    y = view[1] * p.p[0] + view[5] * p.p[1] + view[9] * p.p[2] + view[13];
                    z = view[2] * p.p[0] + view[6] * p.p[1] + view[10] * p.p[2] + view[14];
                    disp = 0f;
                }
                float k = p.life / p.maxLife;
                if (k < 0f) k = 0f;
                ptBuf.put(x).put(y).put(z).put(p.size)
                        .put(p.c[0] * k).put(p.c[1] * k).put(p.c[2] * k).put(disp);
            }
        }
        ptBuf.position(0);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE);
        GLES20.glDepthMask(false);
        GLES20.glColorMask(true, true, true, false);
        GLES20.glUseProgram(progPts);
        GLES20.glUniformMatrix4fv(uVPW, 1, false, vp, 0);
        GLES20.glUniformMatrix4fv(uVPD, 1, false, proj, 0);
        GLES20.glUniform1f(uPtScale, surfaceH * 0.96f);
        ptBuf.position(0);
        GLES20.glVertexAttribPointer(aPL, 3, GLES20.GL_FLOAT, false, 32, ptBuf);
        ptBuf.position(3);
        GLES20.glVertexAttribPointer(aSL, 1, GLES20.GL_FLOAT, false, 32, ptBuf);
        ptBuf.position(4);
        GLES20.glVertexAttribPointer(aCL, 3, GLES20.GL_FLOAT, false, 32, ptBuf);
        ptBuf.position(7);
        GLES20.glVertexAttribPointer(aDispL, 1, GLES20.GL_FLOAT, false, 32, ptBuf);
        GLES20.glEnableVertexAttribArray(aPL);
        GLES20.glEnableVertexAttribArray(aSL);
        GLES20.glEnableVertexAttribArray(aCL);
        GLES20.glEnableVertexAttribArray(aDispL);
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, n);
        GLES20.glDisableVertexAttribArray(aPL);
        GLES20.glDisableVertexAttribArray(aSL);
        GLES20.glDisableVertexAttribArray(aCL);
        GLES20.glDisableVertexAttribArray(aDispL);
        GLES20.glColorMask(true, true, true, true);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    // ---------- shared mesh draw ----------

    private void drawMesh(Mesh m, float[] mvM, float[] mvpM, float emissive, float alpha) {
        GLES20.glUseProgram(progMain);
        m.buffer.position(0);
        GLES20.glVertexAttribPointer(aPosL, 3, GLES20.GL_FLOAT, false, 36, m.buffer);
        m.buffer.position(3);
        GLES20.glVertexAttribPointer(aNormalL, 3, GLES20.GL_FLOAT, false, 36, m.buffer);
        m.buffer.position(6);
        GLES20.glVertexAttribPointer(aColorL, 3, GLES20.GL_FLOAT, false, 36, m.buffer);
        GLES20.glEnableVertexAttribArray(aPosL);
        GLES20.glEnableVertexAttribArray(aNormalL);
        GLES20.glEnableVertexAttribArray(aColorL);
        GLES20.glUniformMatrix4fv(uMVP, 1, false, mvpM, 0);
        GLES20.glUniformMatrix4fv(uMV, 1, false, mvM, 0);
        GLES20.glUniform3f(uLightDir, 0.35f, 0.75f, 0.45f);
        GLES20.glUniform1f(uEmissive, emissive);
        GLES20.glUniform1f(uAlpha, alpha);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, m.vertices);
        GLES20.glDisableVertexAttribArray(aPosL);
        GLES20.glDisableVertexAttribArray(aNormalL);
        GLES20.glDisableVertexAttribArray(aColorL);
    }

    // ---------- GL helpers ----------

    private int loadShader(int type, String src) {
        int sh = GLES20.glCreateShader(type);
        GLES20.glShaderSource(sh, src);
        GLES20.glCompileShader(sh);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(sh, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) {
            throw new RuntimeException("Shader compile error: " + GLES20.glGetShaderInfoLog(sh));
        }
        return sh;
    }

    private int buildProgram(String vs, String fs) {
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, loadShader(GLES20.GL_VERTEX_SHADER, vs));
        GLES20.glAttachShader(p, loadShader(GLES20.GL_FRAGMENT_SHADER, fs));
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) {
            throw new RuntimeException("Program link error: " + GLES20.glGetProgramInfoLog(p));
        }
        return p;
    }
}
