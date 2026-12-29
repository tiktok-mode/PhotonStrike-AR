package com.photonstrike.ar;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.Random;

/** Pure game state + simulation. Updated from the GL thread, controlled from the UI thread. */
public final class GameWorld {

    public static final int STATE_MENU = 0, STATE_PLAYING = 1, STATE_PAUSED = 2, STATE_OVER = 3;

    public static final int EV_SHOT = 0, EV_HIT = 1, EV_KILL = 2, EV_HURT = 3, EV_WAVE = 4, EV_OVER = 5, EV_RELOAD = 6, EV_EMPTY = 7;

    public static final class Weapon {
        public final String name;
        public final float damage, interval, scale, yaw;
        public final int mag, reloadMs;
        public final float[] beam;
        public final float[] pos;
        public final float[] muzzle;

        Weapon(String name, float damage, float interval, int mag, int reloadMs,
               float[] beam, float scale, float[] pos, float yaw, float[] muzzle) {
            this.name = name;
            this.damage = damage;
            this.interval = interval;
            this.mag = mag;
            this.reloadMs = reloadMs;
            this.beam = beam;
            this.scale = scale;
            this.pos = pos;
            this.yaw = yaw;
            this.muzzle = muzzle;
        }
    }

    public static final Weapon[] WEAPONS = {
        new Weapon("AR-7 PHOTON", 22f, 0.11f, 30, 1600, Weapons.CYAN, 1.00f,
                new float[]{0.175f, -0.165f, -0.44f}, 9f, new float[]{0f, 0.02f, -0.345f}),
        new Weapon("VEGA-9", 34f, 0.27f, 12, 1100, Weapons.BLUE, 1.15f,
                new float[]{0.150f, -0.175f, -0.38f}, 7f, new float[]{0f, 0.02f, -0.155f}),
        new Weapon("NOVA SMG", 14f, 0.075f, 45, 1900, Weapons.VIOLET, 1.05f,
                new float[]{0.165f, -0.160f, -0.42f}, 10f, new float[]{0f, 0.02f, -0.28f}),
    };

    /** Laser tracer, endpoints in the DISPLAY frame. */
    public static final class Shot {
        public final float[] a, b, color;
        public float life;

        Shot(float[] a, float[] b, float[] color) {
            this.a = a;
            this.b = b;
            this.color = color;
            this.life = 0.12f;
        }
    }

    /** Particle. display=true → anchored to the screen/weapon; false → anchored to the world. */
    public static final class Puff {
        public final float[] p = new float[3];
        public final float[] v = new float[3];
        public final float[] c = new float[3];
        public float life, maxLife, size;
        public boolean display;
    }

    public int state = STATE_MENU;
    public int score, best, wave = 1, ammo;
    public float health = 100f, recoil, time;
    public int weaponIdx = 0;
    public boolean firing, reloading;
    public float reloadTimer, fireTimer, regenDelay;

    public final ArrayList<Drone> drones = new ArrayList<>();
    public final ArrayList<Shot> shots = new ArrayList<>();
    public final ArrayList<Puff> puffs = new ArrayList<>();

    private final SoundFx sfx;
    private final ArrayList<int[]> events = new ArrayList<>();
    private final ArrayList<float[]> pendingShots = new ArrayList<>();
    private final Random rng = new Random();

    private int spawnLeft;
    private float spawnTimer, waveDelay;

    public GameWorld(SoundFx sfx) {
        this.sfx = sfx;
        ammo = WEAPONS[0].mag;
    }

    // ---------- control ----------

    public synchronized void startGame() {
        state = STATE_PLAYING;
        score = 0;
        wave = 1;
        health = 100f;
        weaponIdx = 0;
        ammo = WEAPONS[0].mag;
        reloading = false;
        firing = false;
        fireTimer = 0f;
        regenDelay = 0f;
        drones.clear();
        shots.clear();
        puffs.clear();
        pendingShots.clear();
        events.clear();
        spawnLeft = waveCount(1);
        spawnTimer = 0.7f;
        waveDelay = 0f;
        event(EV_WAVE, 1);
    }

    public synchronized void pauseGame() {
        if (state == STATE_PLAYING) state = STATE_PAUSED;
        firing = false;
    }

    public synchronized void resumeGame() {
        if (state == STATE_PAUSED) state = STATE_PLAYING;
    }

    public synchronized void toMenu() {
        state = STATE_MENU;
        drones.clear();
        shots.clear();
        puffs.clear();
        pendingShots.clear();
        events.clear();
        firing = false;
    }

    public synchronized void reload() {
        if (state == STATE_PLAYING && !reloading && ammo < WEAPONS[weaponIdx].mag) {
            reloading = true;
            reloadTimer = WEAPONS[weaponIdx].reloadMs / 1000f;
            event(EV_RELOAD, 0);
        }
    }

    public synchronized void switchWeapon() {
        weaponIdx = (weaponIdx + 1) % WEAPONS.length;
        ammo = WEAPONS[weaponIdx].mag;
        reloading = false;
        reloadTimer = 0f;
        fireTimer = 0f;
        sfx.play(SoundFx.CLICK, 0.8f);
    }

    public synchronized void setFiring(boolean b) {
        firing = b;
    }

    public synchronized Weapon getWeapon() {
        return WEAPONS[weaponIdx];
    }

    public synchronized ArrayList<int[]> drainEvents() {
        ArrayList<int[]> out = new ArrayList<>(events);
        events.clear();
        return out;
    }

    public synchronized ArrayList<float[]> drainPendingShots() {
        ArrayList<float[]> out = new ArrayList<>(pendingShots);
        pendingShots.clear();
        return out;
    }

    // ---------- simulation ----------

    public synchronized void update(float dt, SensorEngine sensors) {
        time += dt;
        recoil *= (float) Math.exp(-9.0 * dt);
        updateShots(dt);
        updatePuffs(dt);
        if (state != STATE_PLAYING) return;

        if (regenDelay > 0) {
            regenDelay -= dt;
        } else if (health < 100f) {
            health = Math.min(100f, health + 4f * dt);
        }

        Weapon w = WEAPONS[weaponIdx];
        if (reloading) {
            reloadTimer -= dt;
            if (reloadTimer <= 0) {
                reloading = false;
                ammo = w.mag;
            }
        }
        if (firing && !reloading) {
            fireTimer -= dt;
            while (fireTimer <= 0) {
                fireTimer += w.interval;
                resolveShot(sensors, w);
                if (reloading || state != STATE_PLAYING) {
                    fireTimer = 0f;
                    break;
                }
            }
        } else if (fireTimer > 0) {
            fireTimer -= dt;
            if (fireTimer < 0) fireTimer = 0f;
        }

        // wave flow
        if (waveDelay > 0) {
            waveDelay -= dt;
            if (waveDelay <= 0) {
                spawnLeft = waveCount(wave);
                spawnTimer = 0.5f;
            }
        } else if (spawnLeft > 0) {
            spawnTimer -= dt;
            if (spawnTimer <= 0) {
                if (drones.size() < 7) {
                    spawnDrone(sensors);
                    spawnLeft--;
                    spawnTimer = 1.15f;
                } else {
                    spawnTimer = 0.2f;
                }
            }
        } else if (drones.isEmpty()) {
            wave++;
            event(EV_WAVE, wave);
            waveDelay = 2.2f;
        }

        // drones
        for (Drone d : drones) {
            d.update(dt);
            float dist = Drone.len(d.pos);
            if (dist < 1.7f) {
                health -= 9f + wave * 0.8f;
                regenDelay = 5f;
                event(EV_HURT, 0);
                if (health <= 0) {
                    health = 0f;
                    gameOver();
                    return;
                }
                reposition(sensors, d);
            }
        }
        Iterator<Drone> it = drones.iterator();
        while (it.hasNext()) {
            if (!it.next().alive) it.remove();
        }
    }

    private int waveCount(int w) {
        return 3 + w * 2;
    }

    private void resolveShot(SensorEngine sensors, Weapon w) {
        if (ammo <= 0) {
            event(EV_EMPTY, 0);
            reloading = true;
            reloadTimer = w.reloadMs / 1000f;
            event(EV_RELOAD, 0);
            return;
        }
        ammo--;
        recoil = 1f;
        event(EV_SHOT, weaponIdx);

        float[] f = new float[3];
        sensors.getForward(f);
        Drone hit = null;
        float bestDist = Float.MAX_VALUE;
        for (Drone d : drones) {
            if (!d.alive) continue;
            float dist = Drone.len(d.pos);
            if (dist < 0.5f) continue;
            float dot = (d.pos[0] * f[0] + d.pos[1] * f[1] + d.pos[2] * f[2]) / dist;
            if (dot <= 0) continue;
            float angle = (float) Math.acos(Math.min(1f, Math.max(-1f, dot)));
            float angRadius = (float) Math.atan2(0.26f * d.scale, dist) + 0.012f;
            if (angle <= angRadius && dist < bestDist) {
                bestDist = dist;
                hit = d;
            }
        }
        if (hit != null) {
            hit.hp -= w.damage;
            hit.hitFlash = 1f;
            event(EV_HIT, 0);
            float[] sp = new float[]{
                hit.pos[0] - hit.pos[0] / bestDist * 0.18f * hit.scale,
                hit.pos[1] - hit.pos[1] / bestDist * 0.18f * hit.scale,
                hit.pos[2] - hit.pos[2] / bestDist * 0.18f * hit.scale
            };
            addSparks(sp[0], sp[1], sp[2], w.beam);
            if (hit.hp <= 0 && hit.alive) {
                hit.alive = false;
                score += 100 + wave * 20;
                addExplosion(hit.pos);
                event(EV_KILL, 0);
            }
            pendingShots.add(new float[]{hit.pos[0], hit.pos[1], hit.pos[2]});
        } else {
            pendingShots.add(new float[]{f[0] * 60f, f[1] * 60f, f[2] * 60f});
        }
    }

    private void spawnDrone(SensorEngine sensors) {
        Drone d = new Drone();
        placeDrone(sensors, d, 7f + rng.nextFloat() * 6f, 0.55f);
        d.maxHp = 60f + wave * 8f;
        d.hp = d.maxHp;
        d.speed = Math.min(1.7f, 0.55f + wave * 0.12f);
        d.scale = Math.min(1.25f, 1f + (wave - 1) * 0.03f);
        d.phase = rng.nextFloat() * 6.28f;
        d.rotor = rng.nextFloat() * 6.28f;
        drones.add(d);
    }

    private void placeDrone(SensorEngine sensors, Drone d, float dist, float spread) {
        float az = (rng.nextFloat() * 2f - 1f) * spread;
        float el = (rng.nextFloat() * 2f - 1f) * 0.38f;
        float dx = (float) Math.sin(az) * (float) Math.cos(el);
        float dy = (float) Math.sin(el);
        float dz = -(float) Math.cos(az) * (float) Math.cos(el);
        float[] w = new float[3];
        sensors.toWorldDir(dx, dy, dz, w);
        d.pos[0] = w[0] * dist;
        d.pos[1] = w[1] * dist;
        d.pos[2] = w[2] * dist;
    }

    private void reposition(SensorEngine sensors, Drone d) {
        placeDrone(sensors, d, 10f + rng.nextFloat() * 4f, 0.8f);
        d.hp = d.maxHp;
    }

    private void gameOver() {
        state = STATE_OVER;
        if (score > best) best = score;
        event(EV_OVER, 0);
    }

    // ---------- effects ----------

    private void pushPuff(float x, float y, float z, float vx, float vy, float vz,
                          float life, float size, float r, float g, float b, boolean display) {
        if (puffs.size() >= 380) puffs.remove(0);
        Puff p = new Puff();
        p.p[0] = x; p.p[1] = y; p.p[2] = z;
        p.v[0] = vx; p.v[1] = vy; p.v[2] = vz;
        p.c[0] = r; p.c[1] = g; p.c[2] = b;
        p.life = p.maxLife = life;
        p.size = size;
        p.display = display;
        puffs.add(p);
    }

    public void addExplosion(float[] pos) {
        for (int i = 0; i < 34; i++) {
            float th = rng.nextFloat() * 6.283f;
            float ph = (float) Math.acos(rng.nextFloat() * 2f - 1f);
            float sp = 1.2f + rng.nextFloat() * 4.2f;
            float vx = (float) (Math.sin(ph) * Math.cos(th)) * sp;
            float vy = (float) Math.cos(ph) * sp;
            float vz = (float) (Math.sin(ph) * Math.sin(th)) * sp;
            float t = rng.nextFloat();
            pushPuff(pos[0], pos[1], pos[2], vx, vy, vz,
                    0.45f + rng.nextFloat() * 0.35f, 0.05f + rng.nextFloat() * 0.07f,
                    1f, 0.25f + t * 0.45f, 0.06f + t * 0.12f, false);
        }
        for (int i = 0; i < 8; i++) {
            float th = rng.nextFloat() * 6.283f;
            float ph = (float) Math.acos(rng.nextFloat() * 2f - 1f);
            float sp = 2f + rng.nextFloat() * 5f;
            pushPuff(pos[0], pos[1], pos[2],
                    (float) (Math.sin(ph) * Math.cos(th)) * sp, (float) Math.cos(ph) * sp, (float) (Math.sin(ph) * Math.sin(th)) * sp,
                    0.20f + rng.nextFloat() * 0.20f, 0.03f + rng.nextFloat() * 0.02f,
                    0.5f, 0.95f, 1f, false);
        }
    }

    public void addSparks(float x, float y, float z, float[] beam) {
        for (int i = 0; i < 9; i++) {
            pushPuff(x, y, z,
                    (rng.nextFloat() * 2f - 1f) * 2.5f, (rng.nextFloat() * 2f - 1f) * 2.5f, (rng.nextFloat() * 2f - 1f) * 2.5f,
                    0.22f + rng.nextFloat() * 0.1f, 0.018f + rng.nextFloat() * 0.02f,
                    Math.min(1f, beam[0] * 1.3f + 0.15f), Math.min(1f, beam[1] * 1.3f + 0.15f), Math.min(1f, beam[2] * 1.3f + 0.15f),
                    false);
        }
    }

    public void addMuzzlePuff(float[] viewPos, float[] beam) {
        for (int i = 0; i < 5; i++) {
            pushPuff(viewPos[0] + (rng.nextFloat() * 2f - 1f) * 0.01f,
                    viewPos[1] + (rng.nextFloat() * 2f - 1f) * 0.01f,
                    viewPos[2] - rng.nextFloat() * 0.02f,
                    0f, 0f, 0f, 0.06f, 0.10f + rng.nextFloat() * 0.08f,
                    Math.min(1f, beam[0] * 1.2f + 0.4f), Math.min(1f, beam[1] * 1.2f + 0.4f), Math.min(1f, beam[2] * 1.2f + 0.4f),
                    true);
        }
    }

    private void updatePuffs(float dt) {
        Iterator<Puff> it = puffs.iterator();
        while (it.hasNext()) {
            Puff p = it.next();
            p.life -= dt;
            if (p.life <= 0) {
                it.remove();
                continue;
            }
            if (!p.display) {
                float damp = 1f - 2.4f * dt;
                if (damp < 0) damp = 0f;
                p.v[0] *= damp; p.v[1] *= damp; p.v[2] *= damp;
                p.p[0] += p.v[0] * dt;
                p.p[1] += p.v[1] * dt;
                p.p[2] += p.v[2] * dt;
            }
        }
    }

    private void updateShots(float dt) {
        Iterator<Shot> it = shots.iterator();
        while (it.hasNext()) {
            Shot s = it.next();
            s.life -= dt;
            if (s.life <= 0) it.remove();
        }
    }

    // ---------- events ----------

    private void event(int type, int data) {
        events.add(new int[]{type, data});
        switch (type) {
            case EV_SHOT:
                sfx.play(SoundFx.SHOOT_RIFLE + weaponIdx, 0.9f);
                break;
            case EV_HIT:
                sfx.play(SoundFx.HIT, 0.7f);
                break;
            case EV_KILL:
                sfx.play(SoundFx.EXPLODE, 1f);
                sfx.vibrate(50);
                break;
            case EV_HURT:
                sfx.play(SoundFx.HURT, 0.9f);
                sfx.vibrate(120);
                break;
            case EV_WAVE:
                sfx.play(SoundFx.WAVE, 0.9f);
                break;
            case EV_OVER:
                sfx.play(SoundFx.GAMEOVER, 1f);
                sfx.vibrate(300);
                break;
            case EV_RELOAD:
                sfx.play(SoundFx.RELOAD, 0.9f);
                break;
            case EV_EMPTY:
                sfx.play(SoundFx.EMPTY, 0.7f);
                break;
            default:
                break;
        }
    }
}
