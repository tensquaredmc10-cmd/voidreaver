"""Synthesizes every sound and the four battle tracks from scratch. Mono for positional sounds, stereo for music."""
import json, os, subprocess, tempfile, wave
import numpy as np
from scipy.signal import butter, sosfilt, fftconvolve

SR = 44100
BASE = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "src/main/resources/assets/voidreaver"))
rng = np.random.default_rng(7)
t = lambda d: np.arange(int(SR * d)) / SR
ns = lambda d: rng.standard_normal(int(SR * d))


def filt(x, kind, f, order=2): return sosfilt(butter(order, np.array(f) / (SR / 2), kind, output="sos"), x)
def lp(x, f): return filt(x, "low", f)
def hp(x, f): return filt(x, "high", f)
def bp(x, a, b): return filt(x, "band", (a, b))
def sweep(f0, f1, d, k="sin"):
    p = np.cumsum(np.geomspace(f0, f1, int(SR * d))) / SR
    return np.sin(2 * np.pi * p) if k == "sin" else 2 * (p % 1) - 1
def ad(d, a, k): x = t(d); return np.minimum(1, x / max(a, 1e-4)) * np.exp(-k * np.maximum(0, x - a))
def swell(d, p=2): return np.linspace(0, 1, int(SR * d)) ** p
def mix(d, *parts):
    o = np.zeros(int(SR * d))
    for at, x, g in parts:
        i = int(at * SR); n = min(len(x), len(o) - i)
        if n > 0: o[i:i + n] += x[:n] * g
    return o
def verb(x, d=1.2, wet=.3, dark=3500):
    ir = lp(ns(d) * np.exp(-5 / d * t(d)), dark); y = np.concatenate([x, np.zeros(int(SR * d * .7))]); w = fftconvolve(y, ir)[:len(y)]
    return y * (1 - wet) + w / (np.abs(w).max() + 1e-9) * np.abs(x).max() * wet
def metal(d, base, k=5, br=1.):
    x = t(d); return sum(np.sin(2 * np.pi * base * r * x + rng.random() * 6) * np.exp(-k * x * (1 + i * .35)) * br ** i / (1 + i * .5) for i, r in enumerate((1, 1.483, 2.09, 2.76, 3.52, 4.61, 5.93)))
def scrape(d, a, b, p=1.5):
    return bp(ns(d), a, b) * swell(d, p) * (1 + .5 * np.sin(2 * np.pi * 47 * t(d)))
def whoosh(d, a, b, pk=.55):
    x = np.linspace(0, 1, int(SR * d)); return bp(ns(d), a, b) * np.exp(-((x - pk) / .2) ** 2)
def boom(d, f0=95, f1=28): return sweep(f0, f1, d) * ad(d, .002, 4) + lp(ns(d), 260) * ad(d, .002, 7) * 2.2
def growl(d, f, form=(420, 900), rough=31):
    x = t(d); s = 2 * ((np.cumsum(f * (1 + .05 * np.sin(2 * np.pi * 5 * x) + .03 * lp(rng.standard_normal(len(x)), 20) * 8)) / SR) % 1) - 1
    s = s * (1 + .6 * np.sin(2 * np.pi * rough * x)); return bp(s, form[0] * .7, form[0] * 1.4) * 1.5 + bp(s, form[1] * .8, form[1] * 1.3) + lp(s, 180) * .8


def write(rel, x, stereo=False, q=4, peak=.92, fade=True):
    p = f"{BASE}/sounds/{rel}.ogg"; os.makedirs(os.path.dirname(p), exist_ok=True); x = np.asarray(x, float)
    x = np.tanh(x / (np.abs(x).max() + 1e-9) * 1.25); x = x / np.abs(x).max() * peak
    if fade: k = int(.012 * SR); x[-k:] *= np.linspace(1, 0, k)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as f:
        with wave.open(f, "wb") as w: w.setnchannels(2 if stereo else 1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x * 32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", f.name, "-c:a", "libvorbis", "-q:a", str(q), p], check=True); os.unlink(f.name)


# ---- one cue per attack. Each has its own shape so you can learn the fight by ear.
def cues():
    g = lambda d, f, **k: growl(d, f, **k) * ad(d, .04, 5)
    return {
        "three_cut": mix(.6, (0, metal(.6, 640, 7), .5), (0, scrape(.5, 1800, 5200), .5), (0, g(.4, 88), .4)),
        "headsman_chain": mix(.7, (0, metal(.5, 480, 8), .5), (.14, metal(.5, 620, 8), .5), (0, scrape(.6, 1200, 4000), .5), (0, g(.5, 70), .5)),
        "false_swing": mix(.45, (0, whoosh(.4, 500, 1900), .8), (0, g(.35, 130), .35)),
        "dash_slash": mix(.7, (0, scrape(.62, 2500, 7000, 3), .9), (0, sweep(180, 900, .62) * swell(.62, 3), .35)),
        "grab": mix(.8, (0, growl(.8, 60) * swell(.8, .6) * ad(.8, .1, 1), .9), (.25, metal(.4, 210, 9), .5)),
        "parry_stance": verb(mix(.6, (0, metal(.6, 880, 4), .8), (0, metal(.6, 1320, 5), .4)), .8, .3, 7000),
        "vanish_strike": verb(mix(.7, (0, sweep(1400, 220, .6) * ad(.6, .01, 4), .6), (.1, g(.6, 58), .9), (.35, scrape(.3, 2200, 6000), .6)), .6, .2),
        "returning_blades": mix(.6, *[(i * .11, metal(.4, f, 9), .6) for i, f in enumerate((900, 1120, 1350))], (0, whoosh(.6, 900, 4000), .5)),
        "shadow_clones": verb(mix(.8, *[(i * .13, sweep(300 + i * 120, 90, .5) * ad(.5, .03, 5), .6) for i in range(4)], (0, g(.8, 75), .5)), 1, .35),
        "low_reap": mix(.65, (0, scrape(.62, 300, 1500, 2), 1), (0, sweep(70, 240, .62) * swell(.62, 2), .6)),
        "fast_chain": mix(.5, (0, scrape(.42, 2600, 7500, 1.2), .6), (0, g(.45, 118), .8)),
        "arena_shockwave": mix(.85, (0, sweep(45, 160, .8) * swell(.8, 1.4), 1), (0, growl(.8, 48) * swell(.8), .7), (.0, scrape(.8, 200, 900), .4)),
        "shadow_zones": verb(mix(.9, (0, growl(.9, 52, form=(300, 640), rough=13) * ad(.9, .2, 1.5), 1), (0, bp(ns(.9), 300, 700) * swell(.9), .5)), 1.4, .45, 1800),
        "marked_execution": verb(mix(2., (0, metal(1.8, 196, 1.6), .8), (.5, metal(1.4, 196, 1.8), .8), (1., metal(1., 196, 2), .9), (0, sweep(70, 560, 1.9) * swell(1.9, 2.5), .7), (0, growl(1.9, 44) * swell(1.9, 1.5), .5)), 1, .25),
        "final_verdict": verb(mix(1.4, (0, metal(1.3, 147, 2), 1), (.0, growl(1.2, 66) * ad(1.2, .15, 1.6), 1), (.4, sweep(90, 700, .9) * swell(.9, 2), .5)), 1, .25),
        "snap_throw": mix(.5, (0, metal(.35, 1500, 14), .8), (.05, scrape(.4, 3000, 8000), .5)),
        "chain_pull": mix(.75, *[(i * .06, metal(.16, 1700 + 500 * rng.random(), 30), .5 + i * .05) for i in range(11)], (0, whoosh(.7, 400, 1500), .4)),
        "guard_breaker": mix(.8, (0, growl(.75, 92) * swell(.75, .7), 1), (0, metal(.7, 310, 5), .6)),
        "pillar_cleave": mix(.7, (0, sweep(120, 620, .6) * swell(.6, 1.3), .6), (0, g(.6, 100), .8), (.1, whoosh(.5, 600, 3000), .5)),
        "rising_uppercut": mix(.6, (0, sweep(200, 1500, .55) * swell(.55, 2), .7), (0, scrape(.55, 1500, 6500, 1), .7)),
    }


def effects():
    st = lambda f: mix(.35, (0, lp(ns(.3), 500) * ad(.3, .002, 18), 1), (.0, metal(.2, f, 28), .25))
    return {
        "swing": [whoosh(.3, a, b, .4) for a, b in ((700, 3200), (850, 3800), (600, 2800))],
        "swing_heavy": [mix(.45, (0, whoosh(.45, 260, 1800, .4), 1), (0, whoosh(.45, 1500, 6000, .45), .35)) for _ in range(2)],
        "hit": [mix(.4, (0, boom(.3, 160, 50), .7), (0, metal(.35, f, 14), .5), (0, hp(ns(.15), 2500) * ad(.15, .001, 40), .5)) for f in (520, 610)],
        "glint": [verb(mix(.35, (0, metal(.35, 2400, 9), .6), (0, metal(.35, 3600, 11), .4)), .4, .25, 9000)],
        "slam": [verb(mix(1.2, (0, boom(1.2, 110, 24), 1), (0, bp(ns(.7), 200, 2200) * ad(.7, .001, 9), .7), (0, metal(.8, 150, 6), .3)), 1.2, .25)],
        "execute": [verb(mix(1.1, (0, whoosh(.3, 600, 5000, .5), 1), (.12, boom(.9, 140, 26), 1), (.12, metal(.9, 330, 5), .6)), 1, .25)],
        "parried": [verb(mix(.7, (0, metal(.7, 1150, 6), .8), (0, metal(.7, 1720, 8), .5), (0, hp(ns(.2), 3500) * ad(.2, .001, 30), .6)), .5, .2, 9000)],
        "deflect": [mix(.4, (0, metal(.4, 1900, 13), .8), (0, hp(ns(.1), 4000) * ad(.1, .001, 50), .5))],
        "vanish": [verb(mix(.6, (0, sweep(700, 60, .5) * ad(.5, .005, 5), .7), (0, bp(ns(.6), 250, 1600) * ad(.6, .02, 7), .8)), .9, .35, 2500)],
        "clone_death": [verb(mix(.5, (0, sweep(900, 120, .4) * ad(.4, .003, 8), .6), (0, hp(ns(.4), 1200) * ad(.4, .003, 12), .5)), .6, .3)],
        "zone_burst": [verb(mix(.9, (0, boom(.8, 80, 30), .9), (0, growl(.8, 50, form=(260, 560)) * ad(.8, .05, 4), .6)), 1, .35, 1500)],
        "chain_hit": [mix(.4, (0, metal(.4, 720, 12), .8), (0, boom(.3, 130, 60), .6))],
        "stagger": [verb(mix(1., (0, metal(.8, 260, 5), .7), (0, growl(.9, 120, form=(600, 1300)) * ad(.9, .02, 3.5), 1), (0, boom(.5), .5)), .8, .2)],
        "hurt": [growl(.28, f, form=(500, 1100)) * ad(.28, .01, 13) for f in (96, 108, 88)],
        "breath": [bp(ns(1.6), 200, 900) * np.sin(np.linspace(0, np.pi, int(1.6 * SR))) ** 2 + growl(1.6, 41) * np.sin(np.linspace(0, np.pi, int(1.6 * SR))) ** 2 * .35],
        "step": [st(f) for f in (300, 340, 280)],
        "awaken": [verb(mix(2.6, (0, sweep(38, 90, 2.2) * swell(2.2, 1.3), 1), (.4, scrape(1.4, 1500, 5000), .5), (1.9, boom(.7), 1), (1.9, metal(.7, 220, 4), .5)), 1.6, .3)],
        "roar": [verb(growl(2., 74, form=(520, 1150)) * np.minimum(1, t(2.) / .12) * np.exp(-1.1 * np.maximum(0, t(2.) - .9)) + mix(2., (0, boom(1.6, 70, 26), .7)), 1.8, .3)],
        "last_breath": [verb(mix(4.4, (0, boom(1.2, 90, 25), 1), *[(.9 + i * .62, boom(.5, 62, 38), .5 + i * .14) for i in range(4)], (2.3, sweep(60, 900, 1.0) * swell(1., 3), .5), (2.8, growl(1.6, 86, form=(560, 1300)) * ad(1.6, .06, 1.2), 1.1)), 1.8, .3)],
        "death": [verb(mix(4.6, (0, growl(1.8, 92, form=(540, 1200)) * ad(1.8, .05, 1.4), 1), (1.4, metal(1.6, 130, 2), .6), (3.6, sweep(1200, 50, .9) * ad(.9, .01, 3), .6), (4.0, boom(.6), 1)), 2.4, .4)],
        "barrier": [verb(mix(1.6, (0, sweep(60, 330, 1.2) * swell(1.2, 1.5), .8), (1.1, metal(.5, 260, 6), .7), (0, bp(ns(1.3), 400, 1800) * swell(1.3), .4)), 1.5, .35)],
        "dash": [mix(.4, (0, whoosh(.38, 400, 2600, .3), 1), (0, sweep(500, 110, .3) * ad(.3, .005, 9), .4))],
    }


# ---------------------------------------------------------------------------- music
N = {n: i for i, n in enumerate(("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B"))}
def hz(n): return 440 * 2 ** ((N[n[:-1]] + 12 * int(n[-1]) - 57) / 12)


def track(name, bpm, bars, prog, level):
    beat = 60 / bpm; bar = 4 * beat; L = int(round(bars * bar * SR)); buf = np.zeros((L * 2, 2))
    def put(at, x, g, pan=0.):
        i = int(at * SR); n = min(len(x), len(buf) - i)
        if n > 0: buf[i:i + n, 0] += x[:n] * g * (1 - max(0, pan)); buf[i:i + n, 1] += x[:n] * g * (1 + min(0, pan))
    def strings(f, d, bright):
        x = t(d + .25); v = sum(2 * ((f * q * x + rng.random()) % 1) - 1 for q in (.994, 1., 1.0065)); e = np.minimum(1, x / .18) * np.minimum(1, (d + .25 - x) / .25)
        return lp(v, bright) * e / 3
    def choir(f, d):
        x = t(d + .5); s = sum(2 * ((np.cumsum(f * q * (1 + .006 * np.sin(2 * np.pi * 5.1 * x + q * 9))) / SR + rng.random()) % 1) - 1 for q in (.996, 1.004)); e = np.minimum(1, x / .5) * np.minimum(1, (d + .5 - x) / .5)
        return (bp(s, 480, 820) + bp(s, 980, 1300) * .6 + bp(s, 2500, 3100) * .15) * e
    def pluck(f, d, drive):
        x = t(d); s = np.sign(np.sin(2 * np.pi * f * x)) * .5 + (2 * ((f * 1.004 * x) % 1) - 1); return np.tanh(lp(s, 900 + 500 * level) * drive) * np.exp(-6 * x / d) * np.minimum(1, x / .004)
    taiko = [mix(.7, (0, boom(.7, 120 + 12 * k, 46), 1), (0, bp(ns(.1), 300, 1800) * ad(.1, .001, 45), .5)) for k in range(3)]
    kick, snare = boom(.3, 150, 42), mix(.3, (0, bp(ns(.3), 900, 6000) * ad(.3, .001, 16), 1), (0, sweep(260, 150, .2) * ad(.2, .001, 20), .6)); hat = hp(ns(.06), 7000) * ad(.06, .001, 60); clank = metal(.5, 410, 9)
    motif = [(0, 0), (1.5, 1), (2, 2), (3, 1)] if level < 3 else [(0, 0), (.75, 1), (1.5, 2), (2, 3), (2.75, 2), (3.5, 1)]
    for b in range(bars):
        root, chord, mel = prog[b % len(prog)]; T0 = b * bar; full = b >= 2 or level > 1
        put(T0, strings(hz(root + "1"), bar, 420), .34)
        for i, c in enumerate(chord): put(T0, strings(hz(c), bar, 900 + 420 * level), .13, (-.5, .1, .5)[i % 3])
        if level >= 2 or b % 8 >= 4:
            for i, c in enumerate(chord[:2]): put(T0, choir(hz(c) * 2, bar), .10 + .02 * level, (-.4, .4)[i])
        for k in range(8 if level < 3 else 16):                                            # low ostinato
            st = bar / (8 if level < 3 else 16); f = hz(root + "2"); acc = (0, 0, 7, 0, 1, 0, 7, 5)[k % 8] if level > 1 else (0, 0, 0, 7)[k % 4]
            if full: put(T0 + k * st, pluck(f * 2 ** (acc / 12), st * 1.4, 1 + level * .6), .15 + .025 * level, -.15)
        for q, i in motif:                                                                # melody
            if b % 4 != 3 or level > 2: put(T0 + q * beat, verb(metal(1.2, hz(mel[i % len(mel)]), 3, .6), .8, .3)[:int(1.5 * SR)] if level in (1, 4) else strings(hz(mel[i % len(mel)]), beat * .9, 3200), .10 if level in (1, 4) else .15, .25)
        hits = {1: [(0, 0), (2.5, 1), (3, 0)], 2: [(0, 0), (.75, 1), (1.5, 2), (2.5, 0), (3, 1), (3.5, 2)], 3: [(0, 0), (.5, 2), (1, 1), (1.75, 2), (2, 0), (2.75, 1), (3, 1), (3.5, 2)], 4: [(k / 2, k % 3) for k in range(8)]}[level]
        for q, k in hits: put(T0 + q * beat, taiko[k], .46, (-.3, 0, .3)[k])
        if level >= 3:
            for q in np.arange(0, 4, .5 if level == 3 else .25): put(T0 + q * beat, kick, .30)
            for q in (1, 3): put(T0 + q * beat, snare, .34)
            for q in np.arange(0, 4, .5): put(T0 + (q + .25) * beat, hat, .12, .35)
        elif level == 2:
            for q in np.arange(0, 4, .5): put(T0 + q * beat, hat, .08, .35)
        if b % 4 == 0: put(T0, verb(clank, 1.2, .5), .24, -.35)
        if b % 8 == 7: put(T0 + bar - 1.2, hp(ns(1.2), 1500) * swell(1.2, 3), .045)
    wetL = [fftconvolve(buf[:, c], lp(ns(1.6) * np.exp(-3.6 * t(1.6)), 3200))[:len(buf)] for c in (0, 1)]; w = np.stack(wetL, 1); buf = buf + w / np.abs(w).max() * np.abs(buf).max() * .22
    out = buf[:L] + buf[L:]                                                              # tails wrap round: a seamless loop
    write(f"music/{name}", hp(out.T, 28).T if False else out, True, 4, .86, False)


def music():
    d = [("D", ("D3", "F3", "A3"), ("D5", "F5", "Eb5", "A4")), ("Bb", ("D3", "F3", "Bb3"), ("D5", "Bb4", "F5", "A4")), ("Eb", ("Eb3", "G3", "Bb3"), ("Eb5", "G5", "Bb4", "F5")), ("A", ("Db3", "E3", "A3"), ("Db5", "E5", "A4", "G4"))]
    e = [("D", ("D3", "F3", "Ab3"), ("D5", "Ab5", "F5", "Eb5")), ("Eb", ("Eb3", "Gb3", "Bb3"), ("Eb5", "Bb5", "Gb5", "F5")), ("D", ("D3", "F3", "A3"), ("D5", "A5", "F5", "Eb5")), ("Db", ("Db3", "E3", "Ab3"), ("Db5", "Ab5", "E5", "D5"))]
    track("phase_1", 92, 16, d, 1); track("phase_2", 112, 20, e, 2); track("phase_3", 138, 24, d, 3); track("phase_4", 156, 28, e, 4)


def divine():
    def chord(d, fs, a): x = t(d); return sum(2 * ((f * q * x + rng.random()) % 1) - 1 for f in fs for q in (.995, 1, 1.005)) / (3 * len(fs)) * np.minimum(1, x / a)
    ch = lambda d, fs, a: bp(chord(d, fs, a), 420, 1500) * 1.6 + lp(chord(d, fs, a), 380) * .7
    D = [146.8, 220, 293.7, 440, 587.3]
    return {
        "awaken": verb(mix(3.6, (0, boom(1.4, 90, 26), 1), (0, ch(3.2, D, .25) * np.exp(-.7 * t(3.2)), 1.3), (0, metal(2.6, 587.3, 1.4), .5), (.1, metal(2.4, 880, 1.6), .35), (0, whoosh(.9, 300, 4000, .3), .5)), 2.4, .4, 6000),
        "slash": mix(.5, (0, whoosh(.4, 900, 6500, .3), .9), (0, metal(.45, 1174, 9), .4), (0, sweep(900, 260, .3) * ad(.3, .004, 10), .3)),
        "fall": verb(mix(1.6, (0, sweep(1500, 260, 1.1) * swell(1.1, .6) * .6, .7), (0, ch(1.4, [146.8, 174.6, 220], .1) * ad(1.4, .1, 1.5), .9), (0, scrape(1.0, 1200, 5000), .4)), 1.4, .3),
        "impact": mix(.8, (0, boom(.7, 130, 34), 1), (0, metal(.7, 392, 6), .5), (0, hp(ns(.2), 2500) * ad(.2, .001, 25), .4)),
        "finisher": verb(mix(2.6, (0, sweep(60, 800, 1.0) * swell(1., 2.2), .7), (0, ch(1.0, D, .5) * swell(1.0, 1.2), 1.0), (.98, boom(1.4, 150, 22), 1.2), (.98, metal(1.4, 293.7, 2.5), .7), (.98, bp(ns(1.), 200, 3500) * ad(1., .002, 5), .7)), 2, .3, 5000),
    }


def main():
    J = {}
    def ev(name, files, dist=None, stream=False):
        J[name] = {"subtitle": f"subtitles.voidreaver.{name}", "sounds": [{"name": f"voidreaver:{f}", **({"attenuation_distance": dist} if dist else {}), **({"stream": True} if stream else {})} for f in files]}
        if stream: del J[name]["subtitle"]
    for n, x in cues().items(): write(f"cue/{n}", x); ev(f"cue.{n}", [f"cue/{n}"], 48)
    for n, xs in effects().items():
        fs = []
        for i, x in enumerate(xs): f = f"boss/{n}" + (f"_{i + 1}" if len(xs) > 1 else ""); write(f, x); fs.append(f)
        ev(f"boss.{n}", fs, 24 if n in ("step", "breath") else 64)
    music()
    for n, x in divine().items(): write(f"divine/{n}", x); ev(f"divine.{n}", [f"divine/{n}"], 64)
    for i in range(1, 5): ev(f"music.phase_{i}", [f"music/phase_{i}"], None, True)
    with open(f"{BASE}/sounds.json", "w") as f: json.dump(J, f, indent=1)
    print(len(J), "sound events")


if __name__ == "__main__":
    main()
