package com.photonstrike.ar;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

/** Sound effects (generated WAVs in res/raw) + haptic feedback. */
public final class SoundFx {

    public static final int SHOOT_RIFLE = 0;
    public static final int SHOOT_PISTOL = 1;
    public static final int SHOOT_SMG = 2;
    public static final int RELOAD = 3;
    public static final int HIT = 4;
    public static final int EXPLODE = 5;
    public static final int HURT = 6;
    public static final int WAVE = 7;
    public static final int GAMEOVER = 8;
    public static final int CLICK = 9;
    public static final int EMPTY = 10;

    public boolean enabled = true;

    private SoundPool pool;
    private final int[] ids = new int[11];
    private final Vibrator vibrator;

    public SoundFx(Context ctx) {
        SoundPool p = null;
        try {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            p = new SoundPool.Builder().setMaxStreams(8).setAudioAttributes(attrs).build();
            ids[SHOOT_RIFLE] = p.load(ctx, R.raw.shoot_rifle, 1);
            ids[SHOOT_PISTOL] = p.load(ctx, R.raw.shoot_pistol, 1);
            ids[SHOOT_SMG] = p.load(ctx, R.raw.shoot_smg, 1);
            ids[RELOAD] = p.load(ctx, R.raw.reload, 1);
            ids[HIT] = p.load(ctx, R.raw.hit, 1);
            ids[EXPLODE] = p.load(ctx, R.raw.explode, 1);
            ids[HURT] = p.load(ctx, R.raw.hurt, 1);
            ids[WAVE] = p.load(ctx, R.raw.wave, 1);
            ids[GAMEOVER] = p.load(ctx, R.raw.gameover, 1);
            ids[CLICK] = p.load(ctx, R.raw.click, 1);
            ids[EMPTY] = p.load(ctx, R.raw.empty, 1);
        } catch (Throwable t) {
            p = null;
        }
        pool = p;
        Vibrator v = null;
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                Object m = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                v = (m instanceof VibratorManager) ? ((VibratorManager) m).getDefaultVibrator() : null;
            } else {
                v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            }
        } catch (Throwable t) {
            v = null;
        }
        vibrator = v;
    }

    public void play(int idx, float vol) {
        if (!enabled || pool == null) return;
        try {
            pool.play(ids[idx], vol, vol, 1, 0, 1f);
        } catch (Exception ignored) {
        }
    }

    public void vibrate(int ms) {
        if (!enabled || vibrator == null) return;
        try {
            vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
        } catch (Exception ignored) {
        }
    }

    public void release() {
        if (pool == null) return;
        try {
            pool.release();
        } catch (Exception ignored) {
        }
    }
}
