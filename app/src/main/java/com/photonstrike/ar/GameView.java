package com.photonstrike.ar;

import android.content.Context;
import android.graphics.PixelFormat;
import android.opengl.GLSurfaceView;

/** Translucent GL surface layered on top of the camera preview (below the window UI). */
public final class GameView extends GLSurfaceView {

    public GameView(Context context) {
        super(context);
        setEGLConfigChooser(8, 8, 8, 0, 16, 8);
        getHolder().setFormat(PixelFormat.TRANSLUCENT);
        setZOrderMediaOverlay(true);
        setPreserveEGLContextOnPause(true);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setClickable(false);
    }
}
