# Photon Strike AR 🔫✨

**لعبة تصويب بواقع معزز (AR) لأندرويد** — كاميرا الهاتف هي ساحة معركتك!
**Augmented Reality laser combat for Android** — your phone's camera is the battlefield.

<p>
<b>العربية:</b> طائرات مسيّرة معادية تظهر حولك في غرفتك عبر الكاميرا. لفّ الهاتف جسديًا للتصويب (مستشعر الجيروسكوب)، ضغط مطوّل على زر النار لإطلاق شعاع الليزر، ونجُ من موجات لا تتوقف. ثلاثة أسلحة 3D معدنية اللمعة، أصوات ليزر وانفجارات، نقاط وأفضل نتيجة.
<p>
<b>English:</b> Enemy drones appear around your real room through the camera. Physically turn your phone to aim (gyroscope), hold FIRE to shoot photon beams, and survive endless waves. Three metallic 3D weapons, laser/explosion sounds, score + best score.

---

## 📲 Direct install / التثبيت المباشر

1. Download the APK from the [**Releases page**](../../releases/latest) —
   direct link: `https://github.com/<owner>/<repo>/releases/latest` → **PhotonStrike-AR-v1.0.0.apk**
2. On your phone (Android 8+, tested target: **Android 13 / Oppo Reno 5**):
   - Settings → Apps → Special access → **Install unknown apps** → allow your browser or Files app
   - Open the APK → **Install** → open **Photon Strike AR**
3. Allow the **Camera** permission when asked (nothing is recorded or uploaded — the camera feed never leaves the device).

## 🎮 Controls / التحكم

| Action | Control |
|---|---|
| Aim | Physically turn/tilt the phone (gyroscope AR) |
| Shoot | Hold **FIRE** (auto-fire, rate depends on weapon) |
| Reload | **RELOAD** button (auto-reload when magazine empty) |
| Switch weapon | **WEAPON** button: AR-7 PHOTON rifle / VEGA-9 pistol / NOVA SMG |
| Pause | **II** button or Back key |

## 🛠 Build from source / البناء من المصدر

Requirements: JDK 17, Android SDK (platform 33, build-tools 33.0.2), Gradle 8.4.

```bash
# generate sound assets (already committed, only needed if you change them)
python3 tools/gen_assets.py

# build signed release APK
JAVA_HOME=/path/to/jdk17 gradle :app:assembleRelease
# output: app/build/outputs/apk/release/app-release.apk
```

The self-signed release keystore is committed at `app/keystore/photonstrike.jks`
(password: `photonstrike2026`, alias: `photonstrike`) so builds are reproducible.
It is a demo key — generate your own for a real production app.

## 🧱 Tech notes

- **Pure Java + OpenGL ES 2.0** — no game engine, no ARCore dependency: works on any Android 8+ device with a camera (gyroscope recommended). "GPS for AR" (Google Play Services for AR) is **not** required.
- Camera preview via **CameraX**; translucent `GLSurfaceView` overlay with `setZOrderMediaOverlay`.
- 3D models are **procedurally generated** (MeshBuilder: boxes/tapered cylinders/spheres) with Blinn-Phong + rim lighting; weapons and drones have emissive glow parts.
- Orientation from the **rotation-vector sensor**, remapped to the display frame; enemies are anchored to the real world (turn your phone to find them).
- Hit detection = angular ray test against each drone; laser tracers, muzzle flash, sparks and explosions are GPU point/quad particles.
- Sounds are tiny synthesized WAVs (see `tools/gen_assets.py`) — no external assets, so the APK stays small (~2 MB).

## ⚠️ Disclaimer

This is an original fan-style game inspired by the camera-AR gun genre (e.g. *Light Wars AR*). It is **not affiliated with** or endorsed by the makers of any similar game. Play safely: be aware of your real surroundings while playing.

## License

MIT
