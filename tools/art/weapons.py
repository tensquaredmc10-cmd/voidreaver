"""The two swords you can win. Built from cubes like everything else, exported as Java item models with glowing parts,
an animated energy texture, and icons rendered from the very same model."""
import json, math, os
import numpy as np
from PIL import Image
import boss, kit
from kit import ASSETS, Model, face_frame, noise, cells

V, M, GOLD, HOT, AMBER = boss.VIOLET, boss.MAGENTA, boss.GOLD, boss.HOT, boss.AMBER
FRAMES = 8
GLOW = {"energy": 15, "gem": 15, "rim": 12}


def dia(m, y, z, r, thick, mat, name="root"):
    """A square standing on its corner: blade tips, gems, floating shards."""
    m.box(name, -thick, y - r, z - r, thick, y + r, z + r, mat, rot=[45, 0, 0], pivot=[0, y, z])


def bake(m):
    """Element rotations stay within 45 degrees: whole quarter turns go into the box itself."""
    for c in m.cubes:
        if not c["r"]: continue
        a = c["r"][0]; k = round(a / 90)
        if k:
            R = np.rint(kit.rmat(0, -90 * k)); pv = np.array(c["v"]); o = np.array(c["o"], float); e = o + c["s"]
            p, q = R @ (o - pv) + pv, R @ (e - pv) + pv; lo, hi = np.minimum(p, q), np.maximum(p, q)
            c["o"], c["s"] = [float(t) for t in lo], [float(t) for t in hi - lo]
        c["r"] = [a - 90 * k, 0, 0] if a != 90 * k else None
    return m


def deicide():
    """A split blade of black steel around a beam of light, a guard of six wings, a halo for a pommel."""
    m = Model("deicide", 256); m.bone("root", None, (0, 0, 0)); x = lambda *a, **k: m.box("root", *a, **k)
    x(-.75, -9, -.75, .75, 1.6, .75, "wrap")
    for y in (-8.6, -4.4, -.2): x(-1, y, -1, 1, y + .7, 1, "gold")
    # halo pommel
    for a in range(0, 360, 45): x(-.45, -14.2, -1.05, .45, -13.3, 1.05, "gold", rot=[a, 0, 0], pivot=[0, -11.6, 0])
    dia(m, -11.6, 0, .75, .55, "gem")
    # guard
    x(-1.5, 1.4, -2.3, 1.5, 4.4, 2.3, "gold"); x(-1.15, .8, -1.7, 1.15, 5.4, 1.7, "steel"); dia(m, 3, 0, 1.05, 1.95, "gem")
    for s in (-1, 1):
        for i, (ang, L, w) in enumerate(((22.5, 8.4, .62), (45, 7.6, .52), (67.5, 6, .42))):                 # swept wings, longest on top
            r = [s * -(90 - ang), 0, 0]; y0 = 3.6 - i * 1.05
            x(-w, y0, s * 1.6 - .75, w, y0 + L, s * 1.6 + .75, "gold", rot=r, pivot=[0, y0, s * 1.6])
            x(-w * .6, y0 + L, s * 1.6 - .42, w * .6, y0 + L + 1.5, s * 1.6 + .42, "rim", rot=r, pivot=[0, y0, s * 1.6])
        # the two halves of the blade, stepping in toward the point
        a, b = (.55, 2.7) if s > 0 else (-2.7, -.55); x(-.62, 4.6, a, .62, 25.4, b, "steel")
        a, b = (2.7, 3.55) if s > 0 else (-3.55, -2.7); x(-.28, 6.4, a, .28, 23.6, b, "rim")
        x(-.42, 6, s * 2.55 - .35, .42, 24.6, s * 2.55 + .35, "gold")
        x(-.5, 4.8, s * 2.7 - .8, .5, 8.6, s * 2.7 + .8, "gold", rot=[s * 22.5, 0, 0], pivot=[0, 5, s * 2.7])   # barbs at the root
        x(-.62, 25.2, s * 1.45 - .85, .62, 28.4, s * 1.45 + .85, "steel", rot=[s * 22.5, 0, 0], pivot=[0, 25.4, s * 1.9])
        x(-.3, 23.4, s * 3.1 - .45, .3, 30.2, s * 3.1 + .45, "rim", rot=[s * 22.5, 0, 0], pivot=[0, 23.6, s * 3.1])
        for y, r0 in ((11.5, .62), (16.8, .78), (21.8, .55)): dia(m, y, s * 5.1, r0, .3, "rim")                 # shards that never touch the blade
    x(-.32, 4.4, -.5, .32, 27, .5, "energy"); dia(m, 28.2, 0, 1.3, .3, "energy"); dia(m, 29.4, 0, 1.15, .22, "rim")
    for y in (9, 14, 19): x(-.8, y, -.95, .8, y + .55, .95, "gold")                                           # clasps holding the halves together
    return m


def executioners():
    """The boss's own blade: broad, blunt, one glowing edge, cracked."""
    m = Model("executioners_blade", 256); m.bone("root", None, (0, 0, 0)); x = lambda *a, **k: m.box("root", *a, **k)
    x(-.8, -10, -.8, .8, 2, .8, "wrap")
    for y in (-9.8, -4, .9): x(-1.05, y, -1.05, 1.05, y + .8, 1.05, "bronze")
    x(-1.3, -12.6, -1.3, 1.3, -10, 1.3, "bronze", rot=[45, 0, 0], pivot=[0, -11.3, 0]); dia(m, -11.3, 0, .7, 1.45, "gem")
    x(-1.4, 1.6, -5.4, 1.4, 3.6, 4.6, "bronze"); x(-1.7, 1.1, -1.8, 1.7, 5.2, 1.8, "steel"); dia(m, 3.1, 0, .9, 1.95, "gem")
    x(-1, 2.6, -7, 1, 4.2, -4.6, "bronze", rot=[-22.5, 0, 0], pivot=[0, 3, -5]); x(-1, 2.6, 4.2, 1, 4.2, 6.6, "bronze", rot=[22.5, 0, 0], pivot=[0, 3, 4.6])
    x(-.6, 4.8, -3.4, .6, 28, 3, "steel"); x(-.42, 5.6, -4.3, .42, 27.4, -3.4, "steel"); x(-.24, 6.2, -5.1, .24, 27.8, -4.3, "rim")
    x(-.95, 6.4, 2.2, .95, 24.6, 3.9, "steel")                                                                   # heavy spine
    for y in (9, 14, 19): x(-.5, y, 3.4, .5, y + 3.2, 5, "steel", rot=[22.5, 0, 0], pivot=[0, y, 3.8])          # and its teeth
    x(-.6, 27.6, -3.8, .6, 30.8, .4, "steel"); x(-.24, 27.4, -5, .24, 31.6, -3.8, "rim"); x(-.24, 30.8, -4.4, .24, 31.6, -.2, "rim")
    x(-.6, 26.4, .2, .6, 29.2, 2.6, "steel", rot=[-22.5, 0, 0], pivot=[0, 27, 1.4])
    x(-.75, 6, -1.6, .75, 25.4, -.9, "rune")
    for y in (6.2, 24.4): x(-.85, y, -3.3, .85, y + .9, 2.4, "bronze")
    return m


def painter(gold, phase):
    a, b, c = (AMBER, GOLD, HOT) if gold else (V, M, np.array([1, .80, 1.]))

    def paint(mat, P, N, u, v, w, h, cube):
        n = len(P); ed = np.minimum(np.minimum(u, w - u), np.minimum(v, h - v)); fine, mid = noise(P, .5, 1), noise(P, 1.9, 2)
        A = np.ones((n, 4)); y, z = P[:, 1], P[:, 2]; bev = ed < .16; pulse = .5 + .5 * np.sin(2 * np.pi * (y / 11 - phase / FRAMES) + z * .6)
        if mat == "steel":
            t = .22 + .30 * noise(P * [1, .14, 1], .5, 3) + .16 * mid
            C = np.outer(1 - t, [.045, .040, .058] if gold else [.085, .078, .115]) + np.outer(t, [.30, .275, .33] if gold else [.42, .40, .52])
            if gold:                                                                                     # gold inlay: a border and a running scroll
                C[np.abs(ed - .42) < .09] = GOLD * .62
                sc = np.abs(np.abs(z) - 1.62 - .42 * np.sin(y * 1.35)) < .10; sc |= (np.abs(np.hypot((y % 4.65) - 2.3, np.abs(z) - 1.62) - .52) < .09)
                C[sc & (min(w, h) > 1.4) & (y > 6) & (y < 25)] = GOLD * .85 + HOT * .15
            else:
                k = cells(P + mid[:, None] * .5, 3.4, 9); reach = y < 27; hot = (k < .13) & reach; C[(k < .5) & reach] += V * .10
                C[hot] = (a * (1 - pulse[:, None]) + b * pulse[:, None])[hot] * (.75 + .25 * pulse[hot][:, None])
            C[bev] = C[bev] * .45 + np.array([.52, .50, .58]) * .5
        elif mat in ("gold", "bronze"):
            lo, hi = ([.36, .19, .04], [1., .80, .34]) if gold else ([.17, .115, .10], [.62, .49, .42])
            t = np.clip(.30 + .34 * mid + .16 * fine + .22 * (v < h * .3), 0, 1); C = np.outer(1 - t, lo) + np.outer(t, hi)
            C[bev] = C[bev] * .4 + np.array(hi) * .66; C[(np.abs(ed - .34) < .07)] *= .55
        elif mat == "wrap":
            d = (y * 1.1 + np.arctan2(P[:, 0], z) / math.pi) % 1; t = .35 + .4 * np.sin(d * math.pi) + .15 * fine
            C = np.outer(1 - t, [.05, .03, .04]) + np.outer(t, [.30, .13, .12] if gold else [.25, .16, .20]); C[d < .13] = np.array([.80, .58, .22]) if gold else np.array([.42, .34, .36])
        elif mat == "rim":
            C = b * (.62 + .22 * mid)[:, None] + c * (.30 + .30 * pulse)[:, None]; C[bev] = c
        elif mat == "gem":
            C = a * .5 + b * (.35 + .35 * pulse)[:, None] + (ed > .45)[:, None] * c * .35
        else:                                                                                            # energy, rune
            on = np.ones(n, bool) if mat == "energy" else (np.abs(np.sin(y * 2.1)) > .35) & (noise(P * [0, 1, .2], .55, 8) > .33)
            s = np.clip(pulse * 1.1 + .25 * fine, 0, 1)[:, None]; C = b * (1 - s) + c * s
            C[~on] = [.05, .04, .07]
        A[:, :3] = np.clip(C, 0, 1)
        return A, np.zeros((n, 4))
    return paint


def export(m, gold):
    for c in m.cubes: c["d"] = 4                                                                          # fine texture: four texels per model pixel
    bake(m); m.pack(); frames = [m.paint(painter(gold, p))[0] for p in range(FRAMES)]; T = m.tex
    used = min(T, max(y + h for c in m.cubes for (_, y, _, h) in c["uv"].values()))
    strip = Image.new("RGBA", (T, T * FRAMES))
    for i, f in enumerate(frames): strip.paste(f, (0, i * T))
    p = f"{ASSETS}/textures/item/{m.name}_3d.png"; strip.save(p)
    json.dump({"animation": {"frametime": 3, "interpolate": True}}, open(p + ".mcmeta", "w"))
    els, k = [], 16 / T
    for c in m.cubes:
        (x, y, z), (w, h, d) = c["o"], c["s"]; f = {}
        for name, (a, b, tw, th) in c["uv"].items():
            f[{"east": "west", "west": "east"}.get(name, name)] = {"uv": [round(q * k, 4) for q in (a, b, a + tw, b + th)], "texture": "#0"}
        e = {"from": [round(q, 3) for q in (8 - x - w, y, 8 + z)], "to": [round(q, 3) for q in (8 - x, y + h, 8 + z + d)], "faces": f}
        if c["r"]: e["rotation"] = {"origin": [round(q, 3) for q in (8 - c["v"][0], c["v"][1], 8 + c["v"][2])], "axis": "x", "angle": -c["r"][0]}
        if c["m"] in GLOW: e["light_emission"] = GLOW[c["m"]]
        els.append(e)
        assert all(-16 <= q <= 32 for q in e["from"] + e["to"]), (m.name, e["from"], e["to"])
    third = {"rotation": [0, 0, 0], "translation": [0, 8.5, 1], "scale": [.92, .92, .92]}; first = {"rotation": [-34, 66, 26], "translation": [2.6, 2.6, -1.2], "scale": [.43, .43, .43]}
    json.dump({"textures": {"0": f"voidreaver:item/{m.name}_3d", "particle": f"voidreaver:item/{m.name}_3d"}, "elements": els,
               "display": {"thirdperson_righthand": third, "thirdperson_lefthand": third, "firstperson_righthand": first, "firstperson_lefthand": first}},
              open(f"{ASSETS}/models/item/{m.name}_in_hand.json", "w"), separators=(",", ":"))
    m.anims = {}
    json.dump(m.bbmodel([(f"{m.name}_3d.png", frames[0])]), open(os.path.join(kit.ROOT, "blockbench", m.name + ".bbmodel"), "w"), separators=(",", ":"))
    # icon: the model seen from the side, laid on the diagonal
    S = 1400; z0 = Image.new("RGBA", frames[2].size); shot = lambda bg: np.array(kit.render(m, frames[2], z0, (76, 0, None, 0), W=S, H=S, scale=30, cy=9, bg=bg)).astype(float)
    p0, p1 = shot((0, 0, 0)), shot((120, 120, 120)); al = (np.abs(p0 - p1).max(2) < 4) * 255.
    im = Image.fromarray(np.dstack([np.clip(p0 * 1.35, 0, 255), al]).astype(np.uint8), "RGBA").rotate(-45, resample=Image.BICUBIC)
    im = im.crop(im.getbbox()); q = max(im.size); sq = Image.new("RGBA", (q, q)); sq.paste(im, ((q - im.width) // 2, (q - im.height) // 2))
    ic = np.array(sq.resize((64, 64), Image.BOX)).astype(float); a = ic[..., 3:]; ic[..., 3] = (a[..., 0] > 110) * 255
    Image.fromarray(ic.astype(np.uint8), "RGBA").save(f"{ASSETS}/textures/item/{m.name}.png")
    print(m.name, len(m.cubes), "cubes, texture used", f"{used / T:.0%}")
    return m, frames


def main():
    return export(executioners(), False), export(deicide(), True)


if __name__ == "__main__":
    main()
