#!/usr/bin/env python3
"""Generate all game sound effects as 16-bit mono WAV files into res/raw."""
import math
import os
import random
import struct
import wave

SR = 44100
OUT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)),
                                    "..", "app", "src", "main", "res", "raw"))


def write_wav(name, samples, vol=1.0):
    peak = max(1e-9, max(abs(s) for s in samples))
    k = 0.9 * vol / peak
    path = os.path.join(OUT, name + ".wav")
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(b"".join(
            struct.pack("<h", int(max(-1.0, min(1.0, s * k)) * 32767))
            for s in samples))
    print("wrote %-16s %5.2fs" % (name, len(samples) / SR))


def laser(f0, f1, dur, noise=0.2, decay=5.0, seed=7):
    """Laser 'pew': sweeping tone with harmonics + noise burst."""
    n = int(SR * dur)
    rnd = random.Random(seed)
    out = []
    ph = 0.0
    for i in range(n):
        t = i / n
        f = f0 + (f1 - f0) * t
        ph += 2 * math.pi * f / SR
        s = math.sin(ph) + 0.35 * math.sin(2 * ph) + 0.12 * math.sin(3 * ph)
        nz = (rnd.random() * 2 - 1) * noise
        out.append((s + nz) * math.exp(-decay * t))
    return out


def tone(freq, dur, decay=8.0, harm=0.15, seed=3, noise=0.0):
    n = int(SR * dur)
    rnd = random.Random(seed)
    out = []
    ph = 0.0
    for i in range(n):
        ph += 2 * math.pi * freq / SR
        s = math.sin(ph) + harm * math.sin(2 * ph)
        nz = (rnd.random() * 2 - 1) * noise
        out.append((s + nz) * math.exp(-decay * (i / n)))
    return out


def noise_burst(dur, decay=12.0, seed=11, smooth=0):
    n = int(SR * dur)
    rnd = random.Random(seed)
    out = []
    prev = 0.0
    for i in range(n):
        x = rnd.random() * 2 - 1
        for _ in range(max(0, smooth)):
            x = (x + prev) * 0.5
        prev = x
        out.append(x * math.exp(-decay * (i / n)))
    return out


def explosion(seed=42):
    n = int(SR * 0.55)
    rnd = random.Random(seed)
    out = []
    acc = 0.0
    sub_ph = 0.0
    for i in range(n):
        t = i / n
        acc = acc * 0.96 + (rnd.random() * 2 - 1) * 0.35
        f = 75.0 - 35.0 * t
        sub_ph += 2 * math.pi * f / SR
        e = math.exp(-6.0 * t)
        out.append((acc * 1.4 + math.sin(sub_ph) * 0.8) * e)
    return out


def saw_tone(freq, dur, decay=10.0, seed=5):
    n = int(SR * dur)
    rnd = random.Random(seed)
    out = []
    ph = 0.0
    for i in range(n):
        ph += freq / SR
        frac = ph - math.floor(ph)
        s = 2.0 * frac - 1.0
        nz = (rnd.random() * 2 - 1) * 0.1
        out.append((s + nz) * math.exp(-decay * (i / n)))
    return out


def mix_into(base, start_s, samples, gain=1.0):
    off = int(start_s * SR)
    for i, s in enumerate(samples):
        j = off + i
        if 0 <= j < len(base):
            base[j] += s * gain


def main():
    os.makedirs(OUT, exist_ok=True)

    write_wav("shoot_rifle", laser(1500, 320, 0.10, noise=0.22, decay=5.0, seed=7), 0.95)
    write_wav("shoot_pistol", laser(1100, 240, 0.09, noise=0.28, decay=5.0, seed=8), 1.0)
    write_wav("shoot_smg", laser(950, 380, 0.06, noise=0.30, decay=5.0, seed=9), 0.85)

    # reload: two mechanical clacks + slide noise
    rel = [0.0] * int(SR * 0.4)
    mix_into(rel, 0.00, noise_burst(0.05, decay=14, seed=21), 0.9)
    mix_into(rel, 0.17, noise_burst(0.05, decay=14, seed=22), 1.0)
    mix_into(rel, 0.24, noise_burst(0.14, decay=4, seed=23, smooth=2), 0.35)
    mix_into(rel, 0.35, noise_burst(0.04, decay=16, seed=24), 0.8)
    write_wav("reload", rel, 0.9)

    # hit: metallic tick
    hit = [0.0] * int(SR * 0.07)
    mix_into(hit, 0.0, tone(2100, 0.07, decay=30, seed=31), 0.9)
    mix_into(hit, 0.0, tone(1450, 0.07, decay=24, seed=32), 0.4)
    write_wav("hit", hit, 0.8)

    write_wav("explode", explosion(), 1.0)

    # hurt: low buzzer
    hurt = [0.0] * int(SR * 0.2)
    mix_into(hurt, 0.0, saw_tone(180, 0.2, decay=10, seed=41), 0.8)
    mix_into(hurt, 0.0, saw_tone(233, 0.2, decay=12, seed=42), 0.5)
    write_wav("hurt", hurt, 0.9)

    # wave: rising arpeggio
    wav = [0.0] * int(SR * 0.55)
    for k, f in enumerate((523.0, 659.0, 784.0)):
        mix_into(wav, k * 0.14, tone(f, 0.22, decay=7, seed=51 + k), 0.8)
    write_wav("wave", wav, 0.9)

    # game over: descending
    go = [0.0] * int(SR * 0.85)
    for k, f in enumerate((392.0, 311.0, 233.0, 174.0)):
        mix_into(go, k * 0.2, tone(f, 0.3, decay=6, seed=61 + k), 0.85)
    write_wav("gameover", go, 1.0)

    write_wav("click", tone(900, 0.03, decay=22, seed=71), 0.7)
    write_wav("empty", noise_burst(0.04, decay=18, seed=81), 0.8)


if __name__ == "__main__":
    main()
