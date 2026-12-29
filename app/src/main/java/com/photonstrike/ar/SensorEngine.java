package com.photonstrike.ar;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.opengl.Matrix;
import android.view.Surface;

/**
 * Rotation-vector sensor → view/world matrices in the DISPLAY frame.
 * view maps world → display; worldMatrix maps display → world.
 */
public final class SensorEngine implements SensorEventListener {

    private final SensorManager sm;
    private final float[] smoothed = new float[3];
    private boolean hasSample = false;
    private final float[] mRDisp = new float[16];
    private final float[] view = new float[16];
    private final float[] tmpM = new float[16];
    private int displayRotation = Surface.ROTATION_0;

    public SensorEngine(Context ctx) {
        sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        Matrix.setIdentityM(mRDisp, 0);
        Matrix.setIdentityM(view, 0);
    }

    public void setDisplayRotation(int r) {
        synchronized (this) {
            displayRotation = r;
        }
    }

    public void start() {
        Sensor rv = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (rv != null) {
            sm.registerListener(this, rv, SensorManager.SENSOR_DELAY_GAME);
        }
    }

    public void stop() {
        sm.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (e.sensor.getType() != Sensor.TYPE_ROTATION_VECTOR) return;
        synchronized (this) {
            float x = e.values[0], y = e.values[1], z = e.values[2];
            if (hasSample) {
                // low-pass, with sign-flip guard (quaternion q == -q)
                float dot = x * smoothed[0] + y * smoothed[1] + z * smoothed[2];
                if (dot < 0) {
                    x = -x; y = -y; z = -z;
                }
                float k = 0.55f;
                smoothed[0] += (x - smoothed[0]) * k;
                smoothed[1] += (y - smoothed[1]) * k;
                smoothed[2] += (z - smoothed[2]) * k;
            } else {
                smoothed[0] = x;
                smoothed[1] = y;
                smoothed[2] = z;
                hasSample = true;
            }
            SensorManager.getRotationMatrixFromVector(tmpM, smoothed);
            int rot = displayRotation;
            switch (rot) {
                case Surface.ROTATION_90:
                    SensorManager.remapCoordinateSystem(tmpM, SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X, mRDisp);
                    break;
                case Surface.ROTATION_180:
                    SensorManager.remapCoordinateSystem(tmpM, SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y, mRDisp);
                    break;
                case Surface.ROTATION_270:
                    SensorManager.remapCoordinateSystem(tmpM, SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X, mRDisp);
                    break;
                default:
                    SensorManager.remapCoordinateSystem(tmpM, SensorManager.AXIS_X, SensorManager.AXIS_Y, mRDisp);
                    break;
            }
            Matrix.transposeM(view, 0, mRDisp, 0);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    /** Copy the current view matrix (world → display) into out[16]. */
    public void getView(float[] out) {
        synchronized (this) {
            System.arraycopy(view, 0, out, 0, 16);
        }
    }

    /** Copy the current world matrix (display → world) into out[16]. */
    public void getWorld(float[] out) {
        synchronized (this) {
            System.arraycopy(mRDisp, 0, out, 0, 16);
        }
    }

    /** Current aiming direction (unit vector, world frame) = where the screen center points. */
    public void getForward(float[] out3) {
        synchronized (this) {
            out3[0] = -mRDisp[8];
            out3[1] = -mRDisp[9];
            out3[2] = -mRDisp[10];
        }
    }

    /** Transform a display-frame direction into the world frame. */
    public void toWorldDir(float dx, float dy, float dz, float[] out3) {
        synchronized (this) {
            out3[0] = mRDisp[0] * dx + mRDisp[4] * dy + mRDisp[8] * dz;
            out3[1] = mRDisp[1] * dx + mRDisp[5] * dy + mRDisp[9] * dz;
            out3[2] = mRDisp[2] * dx + mRDisp[6] * dy + mRDisp[10] * dz;
        }
    }
}
