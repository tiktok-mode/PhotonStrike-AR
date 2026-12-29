package com.photonstrike.ar;

import android.content.Context;
import android.graphics.PixelFormat;
import android.opengl.GLSurfaceView;
import android.util.AttributeSet;

import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.egl.EGLDisplay;

/**
 * Translucent GL surface layered on top of the camera preview (below the window UI).
 * NOTE: both constructors are required — the (Context, AttributeSet) one is used by
 * XML layout inflation; missing it crashes the app at startup.
 */
public final class GameView extends GLSurfaceView {

    public GameView(Context context) {
        this(context, null);
    }

    public GameView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setEGLConfigChooser((egl, display) -> {
            // {r, g, b, a, depth, stencil} — try common configs, fall back gracefully
            int[][] specs = {
                {8, 8, 8, 8, 24, 8}, {8, 8, 8, 8, 16, 8}, {8, 8, 8, 0, 24, 8},
                {8, 8, 8, 0, 16, 8}, {5, 6, 5, 0, 16, 0}, {4, 4, 4, 0, 16, 0},
            };
            for (int[] s : specs) {
                int[] attrs2 = {
                    EGL10.EGL_RED_SIZE, s[0],
                    EGL10.EGL_GREEN_SIZE, s[1],
                    EGL10.EGL_BLUE_SIZE, s[2],
                    EGL10.EGL_ALPHA_SIZE, s[3],
                    EGL10.EGL_DEPTH_SIZE, s[4],
                    EGL10.EGL_STENCIL_SIZE, s[5],
                    EGL10.EGL_RENDERABLE_TYPE, 4, // ES2
                    EGL10.EGL_NONE
                };
                int[] num = new int[1];
                if (egl.eglChooseConfig(display, attrs2, null, 0, num) && num[0] > 0) {
                    EGLConfig[] cfgs = new EGLConfig[num[0]];
                    egl.eglChooseConfig(display, attrs2, cfgs, num[0], num);
                    return cfgs[0];
                }
            }
            throw new RuntimeException("No suitable EGL config found");
        });
        getHolder().setFormat(PixelFormat.TRANSLUCENT);
        setZOrderMediaOverlay(true);
        setPreserveEGLContextOnPause(true);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setClickable(false);
    }
}
