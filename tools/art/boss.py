"""The Last Executioner: geometry and texture. Front is -Z, his right arm (sword arm) is at -X."""
import numpy as np
from kit import Model, noise, cells

STAGES = 5
REACH = [6.5, 12, 20, 34, 90]            # how far the cracks have spread from the heart, in model pixels
WIDTH = [0.28, 0.30, 0.33, 0.37, 0.44]
VIOLET, MAGENTA, CRIMSON = np.array([.60, .22, 1.]), np.array([.95, .16, .72]), np.array([1., .10, .13])


def hue(stage):
    t = stage / (STAGES - 1)
    return VIOLET + (MAGENTA - VIOLET) * t * 2 if t < .5 else MAGENTA + (CRIMSON - MAGENTA) * (t - .5) * 2


def build():
    m = Model("last_executioner", 512)
    b, x = m.bone, m.box
    b("root", None, (0, 0, 0))
    b("hips", "root", (0, 30, 0))
    x("hips", -4.5, 28, -2.5, 4.5, 33, 2.5, "void")
    x("hips", -5.2, 31.2, -3.1, 5.2, 33.6, 3.1, "trim")
    x("hips", -1.8, 29.8, -4, 1.8, 34.4, -3, "armor", rot=[0, 0, 45], pivot=[0, 32.2, -3.5])
    for s in (-1, 1):                                                                       # hip plates
        x("hips", min(s * 4.8, s * 6), 22.5, -3, max(s * 4.8, s * 6), 32.5, 3, "armor", rot=[0, 0, -s * 9], pivot=[s * 5, 32, 0])
        x("hips", min(s * 5.6, s * 6.6), 25, -2.2, max(s * 5.6, s * 6.6), 31, 2.2, "armor", rot=[0, 0, -s * 12], pivot=[s * 5.6, 31, 0])
    b("skirt_front", "hips", (0, 31, -3)); x("skirt_front", -3.6, 13, -3.5, 3.6, 31, -3.1, "rag")
    b("skirt_back", "hips", (0, 31, 3)); x("skirt_back", -4.6, 11, 3.0, 4.6, 31, 3.4, "rag")

    b("torso", "hips", (0, 33, 0))
    x("torso", -3.6, 33, -2.1, 3.6, 38.5, 2.1, "void")
    for i, y in enumerate((34.2, 36.2)): x("torso", -3.9, y, -2.5, 3.9, y + .8, 2.5, "strap")
    b("chest", "torso", (0, 38, 0))
    x("chest", -6.2, 38, -3, 6.2, 49.5, 3, "void")
    for s in (-1, 1):                                                                       # split breastplate: the heart shows between
        x("chest", min(s * 1.1, s * 6.1), 40.5, -4.3, max(s * 1.1, s * 6.1), 48.8, -3, "armor", rot=[0, s * 9, s * 5], pivot=[s * 3.5, 45, -3.4])
        x("chest", min(s * 1.6, s * 5.6), 38.2, -3.8, max(s * 1.6, s * 5.6), 40.8, -2.9, "armor", rot=[0, s * 6, s * 8], pivot=[s * 3.5, 39.5, -3])
        x("chest", min(s * 5.8, s * 6.8), 39, -2.6, max(s * 5.8, s * 6.8), 47, 2.6, "armor")
    x("chest", -1.3, 42.2, -3.7, 1.3, 46.6, -2.9, "heart", rot=[0, 0, 45], pivot=[0, 44.4, -3.3])
    x("chest", -8.2, 47.6, -4.4, 8.2, 51, 4.6, "cloth", rot=[-4, 0, 0], pivot=[0, 49, 0])   # mantle
    x("chest", -6.8, 45.4, 2.6, 6.8, 50, 5, "cloth")
    x("chest", -5, 50.4, -3.9, 5, 53, 4.2, "cloth", rot=[-6, 0, 0], pivot=[0, 51, 0])       # cowl
    for s in (-1, 1): x("chest", min(s * 2, s * 7.6), 44.5, -4.9, max(s * 2, s * 7.6), 49.4, -4.5, "rag2", rot=[0, 0, s * 12], pivot=[s * 5, 49, -4.6])

    b("head", "chest", (0, 51.5, 0))
    x("head", -1.8, 50, -1.8, 1.8, 53.5, 1.8, "void")
    x("head", -3.5, 52.6, -3.9, 3.5, 60, 3.2, "void", north="face")
    x("head", -3.7, 52.2, -4.5, 3.7, 55.3, -3.6, "mask", rot=[7, 0, 0], pivot=[0, 55, -4])  # iron jaw
    for s in (-1, 1):
        x("head", min(s * 3.4, s * 4.6), 51.6, -5.6, max(s * 3.4, s * 4.6), 61, 3.8, "hood", rot=[0, 0, s * 4], pivot=[s * 4, 56, 0])
        x("head", min(s * 2.4, s * 4.3), 59, -6.3, max(s * 2.4, s * 4.3), 61.4, -5, "hood", rot=[0, 0, -s * 24], pivot=[s * 3.4, 60, -5.6])
    x("head", -4.2, 60, -6.2, 4.2, 61.8, 3.9, "hood", rot=[5, 0, 0], pivot=[0, 60.5, 0])
    x("head", -2.4, 61.2, -5.4, 2.4, 62.9, 3.4, "hood", rot=[4, 0, 0], pivot=[0, 61, 0])
    x("head", -4.4, 51.6, 3, 4.4, 61.4, 4.8, "hood")
    x("head", -3, 55, 4.2, 3, 61.6, 7, "hood", rot=[-16, 0, 0], pivot=[0, 61, 4.4])
    x("head", -1.7, 52.4, 6, 1.7, 58, 8, "hood", rot=[-30, 0, 0], pivot=[0, 58, 6.4])
    x("head", -3.1, 56.6, -4.02, 3.1, 58, -3.9, None, north="eyes")

    b("halo", "chest", (0, 55, 7))                                                          # broken ring of execution blades
    import math
    for i, a in enumerate((-78, -44, -12, 24, 62)):
        n = b(f"shard{i + 1}", "halo", (12.5 * math.sin(math.radians(a)), 55 + 12.5 * math.cos(math.radians(a)), 7))
        cx, cy = 12.5 * math.sin(math.radians(a)), 55 + 12.5 * math.cos(math.radians(a))
        L = (5.2, 6.5, 7.6, 6.0, 4.6)[i]
        x(n, cx - 1.2, cy - L / 2, 6.6, cx + 1.2, cy + L / 2, 7.4, "shard", rot=[0, 0, a], pivot=[cx, cy, 7])
        x(n, cx - .7, cy + L / 2, 6.7, cx + .7, cy + L / 2 + 2, 7.3, "shard", rot=[0, 0, a], pivot=[cx, cy, 7])

    for side, s in (("right", -1), ("left", 1)):
        def sb(bone, x0, y0, z0, x1, y1, z1, mat, rot=None, pivot=None, **k):
            if s > 0:
                x0, x1 = -x1, -x0
                rot = rot and [rot[0], -rot[1], -rot[2]]; pivot = pivot and [-pivot[0], pivot[1], pivot[2]]
            x(bone, x0, y0, z0, x1, y1, z1, mat, rot=rot, pivot=pivot, **k)
        A, F, H = f"arm_{side}", f"forearm_{side}", f"hand_{side}"
        b(A, "chest", (s * 7.6, 48, 0))
        sb(A, -9.4, 38, -1.9, -5.9, 49, 1.9, "void")
        sb(A, -12, 46.6, -3.7, -6.2, 50.6, 3.7, "armor", rot=[0, 0, 14], pivot=[-7, 49, 0])
        sb(A, -12.2, 43.6, -3.2, -7.4, 47, 3.2, "armor", rot=[0, 0, 9], pivot=[-8, 47, 0])
        sb(A, -11.6, 41, -2.7, -8, 44, 2.7, "armor", rot=[0, 0, 5], pivot=[-8, 44, 0])
        for z in (-2, 1): sb(A, -12.6, 50, z, -11.2, 55 - abs(z) , z + 1.2, "armor", rot=[0, 0, 28], pivot=[-11.8, 50, 0])
        b(F, A, (s * 7.7, 38, 0))
        sb(F, -9.3, 27.8, -1.7, -6.2, 38, 1.7, "void")
        sb(F, -9.9, 29.4, -2.4, -5.8, 36.6, 2.4, "armor")
        sb(F, -11.2, 31, -.6, -9.6, 38.6, .6, "armor", rot=[0, 0, 10], pivot=[-10, 32, 0])
        if s > 0:                                                                          # the chain he pulls runners in with
            for i, y in enumerate((30, 32.2, 34.4)): sb(F, -10.4, y, -2.9, -5.3, y + 1, 2.9, "trim", rot=[8, 0, -8 + i * 6], pivot=[-7.8, y, 0])
        b(H, F, (s * 7.8, 28, 0))
        sb(H, -9.2, 24.6, -1.7, -6.5, 28.4, 1.7, "void")
        sb(H, -9.6, 26.2, -2.1, -6.1, 28.2, 2.1, "armor")

    b("blade", "hand_right", (-7.8, 26.2, 0))
    x("blade", -8.5, 25.5, -6, -7.1, 26.9, 10, "strap")
    x("blade", -9, 25, 10, -6.6, 27.4, 12.4, "trim", rot=[45, 0, 0], pivot=[-7.8, 26.2, 11.2])
    x("blade", -9.5, 21.4, -7.6, -6.1, 31.4, -6, "trim")
    x("blade", -9.2, 24, -9.4, -6.4, 29.6, -7.4, "armor")
    x("blade", -8.35, 22.2, -50, -7.25, 31, -7.5, "blade")
    x("blade", -8.7, 29.6, -44, -6.9, 31.6, -9, "armor")                                      # heavy spine
    x("blade", -8.1, 20.8, -51, -7.5, 22.4, -9, "edge")
    x("blade", -8.3, 22, -54, -7.3, 27.6, -50, "blade")                                       # hooked, broken tip
    x("blade", -8.1, 20.8, -55, -7.5, 24.5, -51, "edge")

    for side, s in (("right", -1), ("left", 1)):
        def sb(bone, x0, y0, z0, x1, y1, z1, mat, rot=None, pivot=None):
            if s > 0:
                x0, x1 = -x1, -x0
                rot = rot and [rot[0], -rot[1], -rot[2]]; pivot = pivot and [-pivot[0], pivot[1], pivot[2]]
            x(bone, x0, y0, z0, x1, y1, z1, mat, rot=rot, pivot=pivot)
        T, S, Q = f"leg_{side}", f"shin_{side}", f"foot_{side}"
        b(T, "hips", (s * 2.9, 30, 0))
        sb(T, -4.9, 16, -2.2, -1, 30, 2.2, "void")
        sb(T, -5.3, 19, -3, -.9, 27.5, -1.6, "armor", rot=[3, 0, 0], pivot=[-3, 27, -2])
        b(S, T, (s * 3, 16, 0))
        sb(S, -4.7, 3, -1.9, -1.3, 16, 1.9, "void")
        sb(S, -5.1, 3.6, -2.9, -.9, 14.6, .4, "armor")
        sb(S, -4.1, 13.4, -4, -1.9, 18.6, -2.4, "armor", rot=[-10, 0, 0], pivot=[-3, 14, -3])
        b(Q, S, (s * 3, 3, 0))
        sb(Q, -5, 0, -5, -1, 3.2, 2.4, "armor")
        sb(Q, -4.1, 0, -7.4, -1.9, 1.8, -5, "armor")

    # cloak: three strips of four hinged panels, so it can trail and whip
    for k, cx, tilt in (("c", 0, 0), ("r", -6.2, 9), ("l", 6.2, -9)):
        par = "chest"
        for i, (y1, y0) in enumerate(((50, 39), (39, 28), (28, 16), (16, 3))):
            hw = 3.9 + i * .55
            px = cx * (1 + .16 * i)
            n = b(f"cloak_{k}{i + 1}", par, (px, y1, 5 + (0.4 if k == "c" else 0)))
            z = 5 + (0.5 if k == "c" else 0)
            x(n, px - hw, y0, z, px + hw, y1 + .6, z + .5, None, rot=[0, tilt, 0], pivot=[px, y1, z],
              north="cloak", south="cloak", **({"up": "cloak"} if i == 0 else {}))
            par = n
    return m


AMBER, GOLD, HOT = np.array([1., .45, .06]), np.array([1., .70, .16]), np.array([1., .90, .55])


def gold(stage):
    t = stage / (STAGES - 1)
    return AMBER + (GOLD - AMBER) * t * 2 if t < .5 else GOLD + (HOT - GOLD) * (t - .5) * 2


def painter(stage, clone=False, nightmare=False):
    """clone: the shadow clones wear the same body with no cracks at all. That is how you tell them apart."""
    col = gold(stage) if nightmare else hue(stage)
    heart = np.array([0, 44.4, -3.3])

    def paint(mat, P, N, u, v, w, h, c):
        n = len(P); ed = np.minimum(np.minimum(u, w - u), np.minimum(v, h - v))
        fine, mid, big = noise(P, .9, 1), noise(P, 3.1, 2), noise(P, 8., 3)
        alpha = np.ones(n); G = np.zeros((n, 4)); crackable = 1.
        if mat in ("void", "face"):
            t = .30 * mid + .45 * big + .18 * fine
            C = np.outer(1 - t, [.062, .052, .095]) + np.outer(t, [.205, .160, .290])
        elif mat in ("cloth", "hood", "cloak", "rag", "rag2"):
            q = P[:, 0] * 1.0 + np.sin(P[:, 1] * .16) * 1.1 + P[:, 2] * .55
            fold = .5 + .5 * np.sin(q * 1.55 + big * 5)
            t = .16 + .50 * fold ** 2 * (.55 + .45 * mid) + .10 * fine
            C = np.outer(1 - t, [.060, .050, .088]) + np.outer(t, [.300, .245, .400])
            C *= np.where(((P[:, 0] * 2).astype(int) + (P[:, 1] * 2).astype(int)) % 2 == 0, 1.0, .90)[:, None]   # weave
            if mat == "hood": C *= (.75 + .25 * np.clip((P[:, 1] - 51) / 10, 0, 1))[:, None]
            crackable = .75
            if mat in ("cloak", "rag", "rag2"):
                bottom = {"cloak": 3, "rag": 12, "rag2": 44}[mat]
                rise = P[:, 1] - bottom
                strands = noise(P * [1, .06, 0], 1.25, 9) * 15 + noise(P * [1, .25, 0], .7, 11) * 4
                if mat == "rag2": strands *= .22
                alpha = (rise > strands).astype(float)
                holes = noise(P * [1, .5, 0], 2.3, 12)
                alpha *= ~((holes > .80) & (rise < 26) & (mat == "cloak"))
                fringe = (rise - strands < 1.6)
                C[fringe] *= .55
                crackable = .9 if mat == "cloak" else .6
                C *= (.62 + .38 * np.clip(rise / 40, 0, 1))[:, None]
        elif mat in ("armor", "mask", "shard"):
            t = .30 + .24 * mid + .12 * fine + .16 * np.clip((v < h * .35), 0, 1)
            C = np.outer(1 - t, [.075, .072, .100]) + np.outer(t, [.330, .320, .390])
            line = np.abs(ed - 1.25) < .26                                                       # engraved border
            if min(w, h) > 3.2: C[line] *= .48
            C[ed < .5] = C[ed < .5] * .45 + np.array([.46, .45, .54]) * .72 * (.6 + .4 * mid[ed < .5])[:, None]
            C[(v > h - .5) | (u > w - .5)] *= .55
            sc = (np.abs(np.sin((P @ [.9, 1.7, 1.3]) * 1.1 + big * 9)) < .05) & (mid > .5)
            C[sc] = C[sc] * .4 + np.array([.55, .54, .62]) * .6
            if mat == "mask":
                C[(np.abs(P[:, 0]) % 1.5 < .5) & (v > h * .45) & (v < h * .9)] *= .25              # breathing slits
            if mat == "shard": crackable = 1.6
        elif mat == "trim":
            t = .35 + .4 * mid + .2 * fine
            C = np.outer(1 - t, [.115, .085, .080]) + np.outer(t, [.460, .375, .330])
            C[ed < .5] = C[ed < .5] * .5 + np.array([.62, .52, .45]) * .5
            crackable = .3
        elif mat == "strap":
            t = .3 + .3 * fine
            C = np.outer(1 - t, [.06, .045, .05]) + np.outer(t, [.25, .17, .16])
            C[((P[:, 2] + P[:, 1]) % 2 < .55)] *= .5
            crackable = .1
        elif mat in ("blade", "edge"):
            streak = noise(P * [1, 1, .10], .55, 21)
            t = .26 + .34 * streak + .14 * mid + .30 * np.clip((26 - P[:, 1]) / 5, 0, 1)
            C = np.outer(1 - t, [.085, .085, .115]) + np.outer(t, [.46, .46, .55])
            C[(P[:, 1] > 26.3) & (P[:, 1] < 27.1) & (P[:, 2] > -44)] *= .42                        # fuller
            C[ed < .45] = C[ed < .45] * .5 + np.array([.55, .55, .64]) * .5
            crackable = 0
        elif mat == "heart":
            C = np.tile([.1, .05, .12], (n, 1))
        elif mat == "eyes":
            C = np.zeros((n, 3)); alpha = np.zeros(n)
        else:
            raise KeyError(mat)
        C *= (.86 + .14 * np.clip(P[:, 1] / 50, 0, 1.2))[:, None]

        C = np.clip(C * 1.42 + .012, 0, 1)                                    # bright enough to read at night

        hot = np.clip(col * .55 + .55, 0, 1)
        def light(mask, core):
            k = np.where(core, 1., .0)[:, None]
            G[mask, :3] = (col * (1 - k) + hot * k)[mask]; G[mask, 3] = 1; C[mask] = G[mask, :3]

        if mat == "eyes":
            e = np.abs(np.abs(P[:, 0]) - 1.75); slant = 57.25 + (np.abs(P[:, 0]) - 1.75) * .22
            on = (e < 1.05) & (np.abs(P[:, 1] - slant) < .36)
            alpha[on] = 1; light(on, e < .5)
            return np.c_[C, alpha], G
        if clone:
            C = C * .55 + np.array([.03, .02, .05])
            return np.c_[C, alpha], G
        if mat == "heart":
            r = np.hypot(u - w / 2, v - h / 2); on = r < 2.4 + mid * .5
            light(on, r < 1.3 + fine * .4); return np.c_[C, alpha], G
        if mat == "edge":
            e = P[:, 1] < 21.45 + (noise(P * [0, 0, 1], 2.2, 31) - .5) * .8
            e |= (P[:, 2] < -54.4)
            light(e & (alpha > 0), P[:, 1] < 21.1)
        # cracks, spreading out from the heart (or from the guard, on the blade)
        if mat == "blade":
            reach = np.clip((-P[:, 2] - 8) / 46, 0, 1); lim = [.10, .28, .5, .75, 1.1][stage]
            d = cells(P * [0, 1, .62], 4.6, 40); on = (d < WIDTH[stage] * .8) & (reach < lim + (big - .5) * .25)
            rune = (np.abs(P[:, 1] - 26.7) < .3) & (P[:, 2] > -42) & (P[:, 2] < -11) & (noise(P * [0, 0, 1], 1.1, 44) > .52)
            light(on | rune, d < .08)
        elif crackable > 0:
            dist = np.linalg.norm((P - heart) * [1, .92, .8], axis=1)
            lim = REACH[stage] * crackable + (big - .5) * 10
            near = np.clip(1 - dist / np.maximum(lim, 1), 0, 1)
            d = cells(P + 1.3 * (np.c_[fine, mid, fine] - .5), 8.4, 50); d2 = cells(P, 3.4, 60)
            on = (dist < lim) & ((d < WIDTH[stage] * (.55 + .75 * near)) | ((d2 < .17) & (near > .62)))
            if mat == "shard": on = d < .42
            halo = (dist < lim) & (d < 1.5) & ~on
            C[halo] = C[halo] * .9 + col * .13 * (1 - d[halo] / 1.5)[:, None]
            light(on & (alpha > 0), (d < .12) & (near > .35))
        if mat == "face":
            C *= .35
        return np.c_[C, alpha], G
    return paint
