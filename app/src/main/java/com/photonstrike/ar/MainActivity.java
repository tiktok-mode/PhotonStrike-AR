package com.photonstrike.ar;

import android.Manifest;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.ArrayList;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_CAMERA = 1001;

    private GameWorld world;
    private SensorEngine sensors;
    private SoundFx sfx;
    private GameView glView;
    private PreviewView cameraView;
    private boolean cameraBound = false;

    private TextView scoreTv, waveTv, ammoTv, btnWeapon, waveBanner, menuBest, overScore, overBest, btnSound;
    private TextView versionTv, glErrorTv;
    private GameRenderer renderer;
    private android.widget.ProgressBar healthBar;
    private View flashView, menuPanel, overPanel, pausePanel;

    private SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            onTick();
            if (!isFinishing()) ui.postDelayed(this, 110L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Full crash reporting: toast on screen + Downloads/crash file
        installCrashReporter();

        try {
            normalInit();
        } catch (Throwable t) {
            // Never close the app: show the error inside the app itself
            showFatalScreen(t);
        }
    }

    private void normalInit() {
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences("photonstrike", MODE_PRIVATE);
        sfx = new SoundFx(this);
        sfx.enabled = prefs.getBoolean("sound", true);
        sensors = new SensorEngine(this);
        world = new GameWorld(sfx);
        world.best = prefs.getInt("best", 0);

        cameraView = findViewById(R.id.cameraView);
        cameraView.setImplementationMode(PreviewView.ImplementationMode.PERFORMANCE);
        glView = findViewById(R.id.glView);
        glView.setPreserveEGLContextOnPause(true);
        renderer = new GameRenderer(world, sensors);
        glView.setRenderer(renderer);
        glView.setRenderMode(GameView.RENDERMODE_CONTINUOUSLY);

        scoreTv = findViewById(R.id.scoreTv);
        waveTv = findViewById(R.id.waveTv);
        ammoTv = findViewById(R.id.ammoTv);
        btnWeapon = findViewById(R.id.btnWeapon);
        waveBanner = findViewById(R.id.waveBanner);
        menuBest = findViewById(R.id.menuBest);
        overScore = findViewById(R.id.overScore);
        overBest = findViewById(R.id.overBest);
        btnSound = findViewById(R.id.btnSound);
        versionTv = findViewById(R.id.versionTv);
        glErrorTv = findViewById(R.id.glErrorTv);
        try {
            versionTv.setText("v" + getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName);
        } catch (Exception ignored) {
        }
        healthBar = findViewById(R.id.healthBar);
        flashView = findViewById(R.id.flashView);
        menuPanel = findViewById(R.id.menuPanel);
        overPanel = findViewById(R.id.overPanel);
        pausePanel = findViewById(R.id.pausePanel);

        // immersive fullscreen
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat ctrl =
                new WindowInsetsControllerCompat(getWindow(), getWindow().getDecorView());
        ctrl.hide(WindowInsetsCompat.Type.systemBars());
        ctrl.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);

        findViewById(R.id.btnStart).setOnClickListener(v -> tryStart());
        findViewById(R.id.btnRetry).setOnClickListener(v -> tryStart());
        findViewById(R.id.btnPause).setOnClickListener(v -> {
            world.pauseGame();
            pausePanel.setVisibility(View.VISIBLE);
        });
        findViewById(R.id.btnResume).setOnClickListener(v -> {
            world.resumeGame();
            hidePanels();
        });
        findViewById(R.id.btnMenu1).setOnClickListener(v -> goMenu());
        findViewById(R.id.btnMenu2).setOnClickListener(v -> goMenu());
        findViewById(R.id.btnReload).setOnClickListener(v -> world.reload());
        findViewById(R.id.btnWeapon).setOnClickListener(v -> {
            world.switchWeapon();
            updateWeaponLabel();
        });
        findViewById(R.id.btnSound).setOnClickListener(v -> {
            sfx.enabled = !sfx.enabled;
            prefs.edit().putBoolean("sound", sfx.enabled).apply();
            updateSoundLabel();
        });
        findViewById(R.id.btnFire).setOnTouchListener((v, ev) -> {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    world.setFiring(true);
                    v.setPressed(true);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    world.setFiring(false);
                    v.setPressed(false);
                    return true;
                default:
                    return false;
            }
        });

        updateSoundLabel();
        updateWeaponLabel();
        menuBest.setText(getString(R.string.best_fmt, world.best));

        ui.removeCallbacks(ticker);
        ui.post(ticker);
    }

    // ---------- crash reporting ----------

    private void installCrashReporter() {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            String report = buildCrashReport(t, e);
            saveCrashReport(report);
            showCrashToast(report);
            if (prev != null) prev.uncaughtException(t, e);
        });
    }

    private String buildCrashReport(Thread thread, Throwable e) {
        StringBuilder sb = new StringBuilder("Photon Strike AR - crash report\n");
        sb.append("Device: ").append(android.os.Build.MANUFACTURER).append(' ')
                .append(android.os.Build.MODEL)
                .append(" (Android ").append(android.os.Build.VERSION.RELEASE).append(")\n");
        try {
            sb.append("Version: ").append(getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName).append('\n');
        } catch (Exception ignored) {
        }
        sb.append("Thread: ").append(thread.getName()).append('\n');
        sb.append("Exception: ").append(e.getClass().getName());
        if (e.getMessage() != null) sb.append(": ").append(e.getMessage());
        sb.append('\n');
        StackTraceElement[] st = e.getStackTrace();
        for (int i = 0; i < Math.min(st.length, 16); i++) {
            sb.append("  at ").append(st[i].toString()).append('\n');
        }
        return sb.toString();
    }

    private void showCrashToast(final String report) {
        final String shown = report.length() > 480 ? report.substring(0, 480) + "..." : report;
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                Toast.makeText(getApplicationContext(), shown, Toast.LENGTH_LONG).show();
            } catch (Exception ignored) {
            }
        });
    }

    private void saveCrashReport(String report) {
        try {
            java.io.File dir = getExternalFilesDir(null);
            if (dir != null) {
                java.io.FileWriter fw = new java.io.FileWriter(new java.io.File(dir, "crash.txt"));
                fw.write(report);
                fw.close();
            }
        } catch (Exception ignored) {
        }
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            try {
                android.content.ContentValues cv = new android.content.ContentValues();
                cv.put(android.provider.MediaStore.Downloads.DISPLAY_NAME, "photon-strike-crash.txt");
                cv.put(android.provider.MediaStore.Downloads.MIME_TYPE, "text/plain");
                android.net.Uri uri = getContentResolver().insert(
                        android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri != null) {
                    java.io.OutputStream os = getContentResolver().openOutputStream(uri);
                    if (os != null) {
                        os.write(report.getBytes());
                        os.close();
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }

    // ---------- game flow ----------

    private void tryStart() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
            return;
        }
        bindCameraIfNeeded();
        hidePanels();
        world.startGame();
    }

    private void goMenu() {
        world.toMenu();
        hidePanels();
        menuPanel.setVisibility(View.VISIBLE);
        menuBest.setText(getString(R.string.best_fmt, world.best));
    }

    private void hidePanels() {
        menuPanel.setVisibility(View.GONE);
        overPanel.setVisibility(View.GONE);
        pausePanel.setVisibility(View.GONE);
    }

    // ---------- camera ----------

    private void bindCameraIfNeeded() {
        if (cameraBound) return;
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                ProcessCameraProvider provider = future.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(cameraView.getSurfaceProvider());
                provider.unbindAll();
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview);
                cameraBound = true;
            } catch (Exception e) {
                Toast.makeText(this, "Camera error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_CAMERA) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                bindCameraIfNeeded();
                hidePanels();
                world.startGame();
            } else {
                Toast.makeText(this, R.string.camera_rationale, Toast.LENGTH_LONG).show();
            }
        }
    }

    // ---------- fatal error screen (never close the app) ----------

    private void showFatalScreen(Throwable t) {
        try {
            final String report = buildCrashReport(Thread.currentThread(), t);
            saveCrashReport(report);
            android.util.Log.e("MainActivity", "FATAL", t);

            android.widget.ScrollView sv = new android.widget.ScrollView(this);
            android.widget.LinearLayout ll = new android.widget.LinearLayout(this);
            ll.setOrientation(android.widget.LinearLayout.VERTICAL);
            ll.setPadding(dp(16), dp(20), dp(16), dp(20));
            ll.setBackgroundColor(0xFF0A0F16);

            android.widget.TextView title = new android.widget.TextView(this);
            title.setText("حدث خطأ — اضغط \"نسخ النص\" ثم أرسل النص هنا في المحادثة");
            title.setTextColor(0xFFFF7B7B);
            title.setTextSize(15);
            title.setPadding(0, 0, 0, dp(10));

            android.widget.Button copy = new android.widget.Button(this);
            copy.setText("نسخ النص");
            copy.setOnClickListener(v -> {
                try {
                    android.content.ClipboardManager cm =
                            (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("crash", report));
                    Toast.makeText(this, "تم النسخ — الصقه في المحادثة", Toast.LENGTH_LONG).show();
                } catch (Exception ignored) {
                }
            });

            android.widget.TextView tv = new android.widget.TextView(this);
            tv.setText(report);
            tv.setTextColor(0xFFCFE8FF);
            tv.setTextSize(11);
            tv.setTypeface(android.graphics.Typeface.MONOSPACE);
            tv.setPadding(0, dp(10), 0, dp(30));

            ll.addView(title);
            ll.addView(copy);
            ll.addView(tv);
            sv.addView(ll);
            setContentView(sv);
        } catch (Throwable ignore) {
            android.util.Log.e("MainActivity", "fatal screen failed", ignore);
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ---------- HUD ----------

    private void onTick() {
        try {
            String ge = renderer == null ? null : renderer.getGlError();
            if (ge != null) {
                glErrorTv.setVisibility(View.VISIBLE);
                glErrorTv.setText("3D ERROR: " + ge);
            }
            ArrayList<int[]> evs = world.drainEvents();
            for (int[] ev : evs) {
            int type = ev[0];
            if (type == GameWorld.EV_HURT) {
                flashView.animate().cancel();
                flashView.setAlpha(0.85f);
                flashView.animate().alpha(0f).setDuration(260L).start();
            } else if (type == GameWorld.EV_WAVE) {
                waveBanner.animate().cancel();
                waveBanner.setText(getString(R.string.wave_incoming, ev[1]));
                waveBanner.setAlpha(0f);
                waveBanner.animate().alpha(1f).setDuration(180L).withEndAction(
                        () -> waveBanner.animate().alpha(0f).setStartDelay(1100L).setDuration(400L).start()
                ).start();
            } else if (type == GameWorld.EV_OVER) {
                prefs.edit().putInt("best", world.best).apply();
                overScore.setText(getString(R.string.score_fmt, world.score));
                overBest.setText(getString(R.string.best_fmt, world.best));
                overPanel.setVisibility(View.VISIBLE);
                menuBest.setText(getString(R.string.best_fmt, world.best));
            }
        }
        int st = world.state;
        if (st == GameWorld.STATE_PLAYING || st == GameWorld.STATE_PAUSED) {
            scoreTv.setText(getString(R.string.score_fmt, world.score));
            waveTv.setText(getString(R.string.wave_fmt, world.wave));
            ammoTv.setText(getString(R.string.ammo_fmt, world.ammo, world.getWeapon().mag));
            ammoTv.setTextColor(ContextCompat.getColor(this,
                    world.reloading ? R.color.red : R.color.orange));
            healthBar.setProgress((int) world.health);
            updateWeaponLabel();
        }
        } catch (Throwable t) {
            android.util.Log.e("MainActivity", "tick failed", t);
        }
    }

    private void updateWeaponLabel() {
        btnWeapon.setText(getString(R.string.weapon_fmt, world.getWeapon().name));
    }

    private void updateSoundLabel() {
        btnSound.setText(sfx.enabled ? R.string.sound_on : R.string.sound_off);
    }

    // ---------- lifecycle ----------

    @Override
    protected void onStart() {
        super.onStart();
        try {
            try {
                sensors.setDisplayRotation(getWindowManager().getDefaultDisplay().getRotation());
            } catch (Exception ignored) {
            }
            sensors.start();
            ui.removeCallbacks(ticker);
            ui.post(ticker);
        } catch (Throwable t) {
            showFatalScreen(t);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            if (glView != null) glView.onResume();
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                    == PackageManager.PERMISSION_GRANTED) {
                bindCameraIfNeeded();
            }
        } catch (Throwable t) {
            showFatalScreen(t);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            if (glView != null) glView.onPause();
            if (world != null) world.setFiring(false);
        } catch (Throwable t) {
            android.util.Log.e("MainActivity", "pause failed", t);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        sensors.stop();
        ui.removeCallbacks(ticker);
        world.pauseGame();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        sfx.release();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK
                && world.state == GameWorld.STATE_PLAYING) {
            world.pauseGame();
            pausePanel.setVisibility(View.VISIBLE);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
