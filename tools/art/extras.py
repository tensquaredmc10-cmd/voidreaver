"""Everything that is not the boss: thrown blade, ground markers, arena wall, item, trophy, icons, particles, boss bar."""
import json, math, os
import numpy as np
from PIL import Image
from kit import ASSETS, Model, anim, noise, cells
import boss

V, M, C = boss.VIOLET, boss.MAGENTA, boss.CRIMSON
GOLD, HOT = boss.GOLD, boss.HOT
to8 = lambda A: Image.fromarray(np.clip(A * 255 + .5, 0, 255).astype(np.uint8), "RGBA")


def save(im, rel):
    p = f"{ASSETS}/textures/{rel}"; os.makedirs(os.path.dirname(p), exist_ok=True); im.save(p)


def dump(rel, o):
    p = f"{ASSETS}/{rel}"; os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, "w") as f: json.dump(o, f, indent=1)


def thrown_blade():
    m = Model("returning_blade", 128)
    m.bone("root", None, (0, 0, 0)); m.bone("spin", "root", (0, 5, 0))
    for r in (0, 180):
        m.box("spin", -1.4, 4.4, -13, 1.4, 5.6, 0, "blade", rot=[0, r, 0], pivot=[0, 5, 0])
        m.box("spin", 1.2, 4.7, -14.5, 2.3, 5.3, -1.5, "edge", rot=[0, r, 0], pivot=[0, 5, 0])
        m.box("spin", -2.6, 4.7, -15.5, 1.4, 5.3, -11.5, "edge", rot=[0, r + 24, 0], pivot=[0, 5, -6 if r == 0 else 6])
    m.box("spin", -2, 3.8, -2, 2, 6.2, 2, "armor", rot=[0, 45, 0], pivot=[0, 5, 0])
    m.anims = {"spin": anim(.4, True, spin={"r": [(0, (0, 0, 0)), (.1, (0, 90, 0)), (.2, (0, 180, 0)), (.3, (0, 270, 0)), (.4, (0, 360, 0))]})}

    def paint(mat, P, N, u, v, w, h, c):
        t = .35 + .3 * noise(P, 1.5, 3); A = np.outer(1 - t, [.09, .08, .12]) + np.outer(t, [.42, .40, .5]); G = np.zeros((len(P), 4))
        if mat == "edge": G[:, :3] = M * .5 + .5; G[:, 3] = 1; A[:] = G[:, :3]
        elif mat == "blade":
            on = cells(P, 4, 4) < .3; G[on, :3] = M; G[on, 3] = 1; A[on] = M
        return np.c_[A, np.ones(len(P))], G
    m.pack(); a, g = m.paint(paint); m.write([("returning_blade.png", a), ("returning_blade_glowmask.png", g)], 3, 2)


def flat(name, res, tex):
    """A one-block-radius disc lying on the ground; the renderer scales it to the attack's real radius."""
    m = Model(name, res); m.bone("root", None, (0, 0, 0))
    m.cubes.append(dict(b="root", o=[-16, .3, -16], s=[32, 0, 32], f={"up": "x"}, r=None, v=[0, 0, 0], m="x", uv={"up": (0, 0, res, res)}))
    m.used = 1; m.anims = {"idle": anim(1, True, root={"r": [(0, (0, 0, 0)), (1, (0, 0, 0))]})}
    m.write(tex, 80, 4)


def markers():
    n = 256; y, x = np.mgrid[0:n, 0:n]; X, Y = (x + .5) / n * 2 - 1, (y + .5) / n * 2 - 1
    r, a = np.hypot(X, Y), np.arctan2(Y, X); S = np.stack([X.ravel() * 14, Y.ravel() * 14, np.zeros(n * n)], 1)
    ns, cr = noise(S, 1.6, 5).reshape(n, n), cells(S, 3.2, 6).reshape(n, n)
    def rgba(col, al): return to8(np.dstack([np.broadcast_to(np.array(col), (n, n, 3)) if np.ndim(col) == 1 else col, np.clip(al, 0, 1)]))
    line = lambda q, w: np.clip(1 - np.abs(r - q) / w, 0, 1)
    ticks = lambda k, lo, hi, w: ((np.abs(((a / (2 * math.pi) * k) % 1) - .5) < w) & (r > lo) & (r < hi)).astype(float)
    # warning: the danger area filling up; zone: live shadow; mark: execution target; wave: the shockwave ring
    warn = np.maximum.reduce([line(.965, .03), line(.86, .010) * .8, ticks(24, .87, .95, .16) * .75, .16 * (r < .97), (cr < .14) * (r < .84) * .45])
    zone = np.where(r < .97, .72 + .2 * ns, 0) * np.clip((1 - r) * 9, 0, 1); zc = np.zeros((n, n, 3)) + np.array([.05, .02, .09])
    vein = np.maximum((cr < .2) * (r < .9), line(.95, .035)); zc = zc * (1 - vein[..., None]) + V * vein[..., None]
    cross = ((np.abs(X) < .02) | (np.abs(Y) < .02)) & (r > .28) & (r < .9); tri = np.maximum.reduce([line(.96, .03), line(.6, .015), cross * 1., ticks(4, .55, .98, .10), ticks(36, .88, .94, .25)])
    wave = np.where(r < 1, np.clip((r - .90) / .10, 0, 1) ** 2 * (.7 + .5 * ns), 0)
    tex = []
    for nm, im in (("warning", rgba(np.array([1., .28, .55]), warn)), ("zone", rgba(zc, zone)), ("mark", rgba(C * .85 + .15, tri)), ("wave", rgba(np.array([1., .35, .75]), wave))):
        tex.append((f"marker_{nm}.png", im))
    flat("marker", n, tex)


def barrier():
    """48 wall panels on a circle of radius 1 block-unit x16; the renderer scales it to the arena."""
    N = 48; m = Model("arena_barrier", 256); m.bone("root", None, (0, 0, 0)); w = 2 * 16 * math.tan(math.pi / N)
    for i in range(N):
        d = 360 / N * i
        m.cubes.append(dict(b="root", o=[-w / 2, 0, -16], s=[w, 16, 0], f={"north": "x", "south": "x"}, r=[0, d, 0], v=[0, 0, 0], m="x",
                            uv={"north": (i % 4 * 64, 0, 64, 256), "south": (i % 4 * 64, 0, 64, 256)}))
    m.used = 1; m.anims = {"idle": anim(1, True, root={"r": [(0, (0, 0, 0)), (1, (0, 0, 0))]})}
    n = 256; y, x = np.mgrid[0:n, 0:n]; th = x / n * 2 * math.pi
    S = np.stack([np.cos(th).ravel() * 5, np.sin(th).ravel() * 5, y.ravel() / 9.], 1)
    ns, cr = noise(S, 1.5, 7).reshape(n, n), cells(S * [1, 1, .55], 2.4, 8).reshape(n, n); up = 1 - y / n
    chain = ((np.abs((x % 64) - 32) < 2) * ((y % 14) < 9)).astype(float)
    al = np.clip((1 - up) ** 1.7 * (.22 + .35 * ns) + (cr < .09) * .55 * (1 - up * .8) + chain * .30 * (1 - up) + (up < .012) * .9, 0, .92)
    col = V[None, None] * (.55 + .6 * ns[..., None]) + (cr < .05)[..., None] * .4
    m.write([("arena_barrier.png", to8(np.dstack([np.clip(col, 0, 1), al])))], 70, 24)


def blade_item(name="executioners_blade", glow=M, rune=V, trim=(.5, .41, .36), dark=1.):
    """The sword you win: a 3D model in hand, a flat icon in the inventory."""
    n = 32; I = np.zeros((n, n, 4)); rg = np.random.default_rng(4)
    for t in np.arange(0, 30, .25):                                          # guard at bottom-left, tip top-right
        cx, cy = 8.5 + t * .72, 23.5 - t * .72
        if t > 28.6: continue
        for s in np.arange(-3.1, 3.2, .25):
            x, y = int(round(cx + s * .71)), int(round(cy + s * .71))
            if 0 <= x < n and 0 <= y < n and t > 1.4:
                e = s > 2.4; k = .32 * dark + .13 * (s > .6) + .08 * rg.random() - .12 * (s < -2.2)
                I[y, x] = [*(glow * .55 + .45), 1] if e else [k * .9, k * .88, k * 1.06, 1]
    for t in range(6, 26, 4): I[int(23.5 - t * .72), int(8.5 + t * .72)] = [*rune, 1]
    for s in range(-4, 5):
        x, y = 9 + s, 23 + s
        if 0 <= x < n and 0 <= y < n: I[y, x] = I[max(0, y - 1), x] = [*(np.array(trim) * 1.04), 1]
    for t in range(1, 7): I[23 + t, 9 - t] = [.30, .19, .18, 1]; I[min(31, 24 + t), 9 - t] = [.17, .11, .12, 1]
    I[30:32, 1:3] = [.55, .46, .40, 1]
    save(to8(I), f"item/{name}.png")
    # 3D: texture strip 32x32: columns = steel, edge, trim, grip
    T = np.ones((32, 32, 4)); y, x = np.mgrid[0:32, 0:32]; st = rg.random((32, 32)) * .07
    T[..., :3] = (.30 + st + .06 * (x % 16 > 9))[..., None] * np.array([.95, .93, 1.12])
    T[:, 6:8, :3] *= .55; T[::5, 6:8, :3] = rune; T[:, :16, :3] *= dark
    T[:, 16:20, :3] = glow * .5 + .5; T[:, 20:26, :3] = (np.array(trim) * (.8 + .3 * rg.random((32, 6, 1)))); T[:, 26:, :3] = np.array([.26, .17, .17]) * (.7 + .5 * ((y[:, 26:, None] + x[:, 26:, None]) % 4 < 2))
    save(to8(T), f"item/{name}_3d.png")
    def el(f, t, uv): return {"from": f, "to": t, "faces": {k: {"uv": uv, "texture": "#0"} for k in ("north", "south", "east", "west", "up", "down")}}
    S, E, G, H = [0, 0, 8, 16], [8, 0, 10, 16], [10, 0, 13, 6], [13, 0, 16, 10]
    dump(f"models/item/{name}_in_hand.json", {"textures": {"0": f"voidreaver:item/{name}_3d", "particle": f"voidreaver:item/{name}_3d"},
         "elements": [el([7.4, -6, 7.4], [8.6, 4, 8.6], H), el([7, -7.6, 7], [9, -6, 9], G), el([7, 4, 4.2], [9, 5.6, 12], G), el([7.5, 5.6, 5], [8.5, 30, 10.6], S), el([7.7, 5.6, 4.2], [8.3, 30.6, 5], E),
                      el([7.2, 7, 10.2], [8.8, 27, 11.4], G), el([7.5, 30, 7], [8.5, 31.6, 10.6], S), el([7.7, 30.6, 4.2], [8.3, 31.8, 7], E)],
         "display": {"thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 7.5, 1], "scale": [.95, .95, .95]}, "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 7.5, 1], "scale": [.95, .95, .95]},
                     "firstperson_righthand": {"rotation": [-40, 62, 28], "translation": [2, 1.8, -1], "scale": [.40, .40, .40]}, "firstperson_lefthand": {"rotation": [-40, 62, 28], "translation": [2, 1.8, -1], "scale": [.40, .40, .40]}}})
    dump(f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"voidreaver:item/{name}"}})
    flatm = {"type": "minecraft:model", "model": f"voidreaver:item/{name}"}
    dump(f"items/{name}.json", {"model": {"type": "minecraft:select", "property": "minecraft:display_context", "cases": [{"when": ["gui", "ground", "fixed", "on_shelf"], "model": flatm}],
                                                    "fallback": {"type": "minecraft:model", "model": f"voidreaver:item/{name}_in_hand"}}})


def warrant():
    n = 16; I = np.zeros((n, n, 4))
    art = ["................", "....dddddd......", "...dppppppd.....", "...dpkkkkpd.....", "...dppppppdd....", "....dpkkkppd....", "....dppppppd....", "....dpkkppvd....",
           "....dpppvVvd....", "...ddpkpVWVd....", "...dppppvVvd....", "...dpkkppvpd....", "..dppppppppd....", "..dddddddddd....", "................", "................"]
    pal = {"d": (.13, .09, .15), "p": (.44, .38, .47), "k": (.20, .14, .23), "v": (.55, .12, .80), "V": (.85, .25, .95), "W": (1, .85, 1)}
    for y, r in enumerate(art):
        for x, c in enumerate(r):
            if c in pal: I[y, x + 1] = [*pal[c], 1]
    save(to8(I), "item/death_warrant.png")
    dump("models/item/death_warrant.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "voidreaver:item/death_warrant"}})
    dump("items/death_warrant.json", {"model": {"type": "minecraft:model", "model": "voidreaver:item/death_warrant"}})


def trophy():
    """His hood on a block of black stone, the broken blade behind it. A normal block model, so it costs nothing to render."""
    n = 64; y, x = np.mgrid[0:n, 0:n]; S = np.stack([x.ravel() / 3., y.ravel() / 3., 0 * x.ravel()], 1); ns, cr = noise(S, 1.6, 2).reshape(n, n), cells(S, 4, 3).reshape(n, n)
    T = np.ones((n, n, 4)); T[..., :3] = (.13 + .13 * ns)[..., None] * np.array([.92, .88, 1.1])                    # stone: top-left
    T[:32, :32][cr[:32, :32] < .22, :3] = V
    q = T[:32, 32:]; q[..., :3] = (.10 + .13 * (.5 + .5 * np.sin(x[:32, 32:] * .9 + ns[:32, 32:] * 4)))[..., None] * np.array([.95, .82, 1.25])  # hood: top-right
    q = T[32:, :32]; q[..., :3] = (.30 + .16 * ns[32:, :32])[..., None] * np.array([.95, .93, 1.1]); q[:, 28:, :3] = M * .5 + .5   # steel, with the glowing edge at the right
    q = T[32:, 32:]; q[..., :3] = .03; q[8:11, 5:12, :3] = q[8:11, 20:27, :3] = V * .5 + .5; q[18:30:4, 6:26, :3] = .3      # face
    save(to8(T), "block/executioners_trophy.png")
    U = {"stone": [0, 0, 8, 8], "hood": [8, 0, 16, 8], "steel": [0, 8, 6, 16], "edge": [7, 8, 8, 16], "face": [8, 8, 16, 16]}
    def el(f, t, m, rot=None, **o):
        e = {"from": f, "to": t, "faces": {k: {"uv": U[o.get(k, m)], "texture": "#0"} for k in ("north", "south", "east", "west", "up", "down")}}
        if rot: e["rotation"] = rot
        if m == "edge": e["light_emission"] = 12
        return e
    dump("models/block/executioners_trophy.json", {"parent": "minecraft:block/block", "textures": {"0": "voidreaver:block/executioners_trophy", "particle": "voidreaver:block/executioners_trophy"},
         "elements": [el([1, 0, 1], [15, 2, 15], "stone"), el([2.5, 2, 2.5], [13.5, 4, 13.5], "stone"), el([5, 4, 4.5], [11, 10.5, 10.5], "hood", north="face"), el([4.3, 4, 4], [5.2, 12, 11], "hood"), el([10.8, 4, 4], [11.7, 12, 11], "hood"),
                      el([4.3, 10.5, 3.6], [11.7, 12, 11], "hood"), el([4.3, 4, 10.3], [11.7, 11.5, 11.7], "hood"), el([5.5, 8, 11.5], [10.5, 11.5, 12.8], "hood"),
                      el([3, 4, 12.4], [8.5, 22, 13.4], "steel", {"origin": [8, 4, 13], "axis": "z", "angle": -22.5}), el([2.2, 4, 12.6], [3, 22.8, 13.2], "edge", {"origin": [8, 4, 13], "axis": "z", "angle": -22.5})]})
    dump("blockstates/executioners_trophy.json", {"variants": {f"facing={d}": {"model": "voidreaver:block/executioners_trophy", **({"y": r} if r else {})} for d, r in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
    dump("items/executioners_trophy.json", {"model": {"type": "minecraft:model", "model": "voidreaver:block/executioners_trophy"}})


def small():
    n = 16; y, x = np.mgrid[0:n, 0:n]; X, Y = (x + .5) / 8 - 1, (y + .5) / 8 - 1; r = np.hypot(X, Y)
    for i in range(4):
        k = 1 - i * .2; a = np.clip((k - np.abs(X) * 1.6 - np.abs(Y)) * 4, 0, 1)
        save(to8(np.dstack([np.clip(np.array([.85, .55, 1])[None, None] + (r < .3)[..., None] * .4, 0, 1) * np.ones((n, n, 1)), a])), f"particle/void_ember_{i}.png")
    for i in range(4):
        w = [.10, .22, .14, .05][i]; a = np.maximum(np.clip(1 - np.abs(X) / w, 0, 1) * np.clip(1 - np.abs(Y) * 1.05, 0, 1), np.clip(1 - np.abs(Y) / w, 0, 1) * np.clip(1 - np.abs(X) * 1.05, 0, 1))
        save(to8(np.dstack([np.ones((n, n, 3)), a])), f"particle/blade_glint_{i}.png")
    dump("particles/void_ember.json", {"textures": [f"voidreaver:void_ember_{i}" for i in range(4)]}); dump("particles/blade_glint.json", {"textures": [f"voidreaver:blade_glint_{i}" for i in range(4)]})
    # boss bar: 256x64. row 0 frame 206x20, row 24 violet fill 182x8, row 34 crimson fill
    B = np.zeros((64, 256, 4)); y, x = np.mgrid[0:20, 0:206]; ed = np.minimum(np.minimum(x, 205 - x) * .55, np.minimum(y, 19 - y)); cut = np.minimum(x, 205 - x) + np.minimum(y, 19 - y) * 0 >= np.abs(y - 9.5) * .8
    ins = (y >= 6) & (y <= 13) & (x >= 12) & (x < 194); fr = cut & (np.abs(y - 9.5) < 6.2)
    g = .20 + .10 * np.random.default_rng(1).random((20, 206)); g[(np.abs(y - 9.5) > 5)] += .16; col = g[..., None] * np.array([.95, .9, 1.15])
    B[:20, :206, :3] = np.where(ins[..., None], [.045, .03, .07], col); B[:20, :206, 3] = fr
    for px in (6, 199):
        for yy in range(20):
            for xx in range(-9, 10):
                d = abs(xx) + abs(yy - 9.5)
                if d < 9.4 and 0 <= px + xx < 206: B[yy, px + xx] = [*(M * .5 + .5), 1] if d < 2.6 else [*(V * .7), 1] if d < 4.4 else [.42, .36, .46, 1] if d > 7.6 else [.12, .09, .16, 1]
    y, x = np.mgrid[0:8, 0:182]; S = np.stack([x.ravel() / 2., y.ravel() * 1., 0. * x.ravel()], 1); ns, cr = noise(S, 3, 1).reshape(8, 182), cells(S, 5, 2).reshape(8, 182)
    for row, a, b in ((24, V, M), (34, M * .6 + C * .4, C), (44, boss.AMBER, GOLD)):
        t = x / 181.; c = a * (1 - t[..., None]) + b * t[..., None]; c = c * (.62 + .45 * ns + .28 * (y < 2) - .2 * (y > 5))[..., None] + (cr < .3)[..., None] * .22
        B[row:row + 8, :182, :3] = np.clip(c, 0, 1); B[row:row + 8, :182, 3] = 1
    save(to8(B), "gui/boss_bar.png")


def divine():
    """The Awakening: wings of blades with a halo, a flying crescent, a falling execution blade, gold marker and embers."""
    def goldpaint(soft):
        def paint(mat, P, N, u, v, w, h, c):
            n = len(P); G = np.zeros((n, 4)); A = np.ones((n, 4)); ed = np.minimum(np.minimum(u, w - u), np.minimum(v, h - v)); ns = noise(P, 2.2, 4)
            if mat == "feather":
                A[:, :3] = GOLD * (.55 + .5 * ns)[:, None] + (ed < .55)[:, None] * (HOT * .55); A[:, 3] = soft
            elif mat == "plume":
                q = 1 - v / h; X = (u / w * 2 - 1)                                                            # q: 0 at the root, 1 at the tip
                half = np.where(q < .2, .28 + q * 2.6, np.where(q < .62, .80, .80 * np.clip((1 - q) / .38, 0, 1) ** .62)); bar = np.abs(np.sin((q * 26 - np.abs(X) * 3.2))) < .16
                e = half - np.abs(X); A[:, :3] = (GOLD * .50)[None] * (.75 + .5 * ns)[:, None] + (HOT * .75)[None] * (q ** 1.6 * .6)[:, None]
                A[bar & (np.abs(X) > .12), :3] *= .55; A[np.abs(X) < .07, :3] = HOT; A[e < .13, :3] = HOT; A[:, 3] = (e > 0) * (.80 + .15 * q)
            elif mat == "steel":
                A[:, :3] = np.array([.16, .13, .10]) + (.22 * ns)[:, None] * np.array([1, .85, .6]); on = (cells(P, 5, 7) < .4) | (ed < .5); A[on, :3] = GOLD * .6 + HOT * .4
            elif mat == "ring":
                X, Y = u / w * 2 - 1, v / h * 2 - 1; r = np.hypot(X, Y); a = np.arctan2(Y, X)
                al = np.maximum.reduce([np.clip(1 - np.abs(r - .72) / .05, 0, 1), np.clip(1 - np.abs(r - .58) / .02, 0, 1), ((r > .76) & (r < 1 - .16 * np.abs(np.sin(a * 6)))) * (np.abs(np.sin(a * 6)) < .30) * 1.])
                A[:, :3] = HOT; A[:, 3] = al
            elif mat == "crescent":
                X, Y = u / w * 2 - 1, v / h * 2 - 1; r1 = np.hypot(X, Y - .15); r2 = np.hypot(X * .92, Y - .62)       # v runs from back (-1) to front (+1) or the reverse; see box
                al = np.clip((1 - r1) * 7, 0, 1) * np.clip((r2 - .92) * 4, 0, 1) * (.65 + .5 * ns); A[:, :3] = GOLD * .4 + HOT * .6 + np.clip(1 - np.abs(r1 - .93) / .06, 0, 1)[:, None] * .3; A[:, 3] = np.clip(al, 0, 1)
            return np.clip(A, 0, 1), G
        return paint
    def done(m, img, bw, bh):
        a, _ = m.paint(goldpaint(.92)); m.write([(f"{m.name}.png", a)], bw, bh); return m, a
    m = Model("divine_aura", 512); b, x = m.bone, m.box; b("root", None, (0, 0, 0)); b("halo", "root", (0, 29, 5))
    x("halo", -9, 20, 5, 9, 38, 5.02, None, north="ring", south="ring"); m.cubes[-1]["d"] = 5
    W = {"root": {"p": [(0, (0, 0, 0)), (1, (0, .6, 0), "easeinoutsine"), (2, (0, 0, 0), "easeinoutsine")]}, "halo": {"r": [(0, (0, 0, 0)), (2, (0, 0, 0))]}}
    for side, sg in (("r", -1), ("l", 1)):
        b(f"wing_{side}", "root", (sg * 2, 20, 3))
        for i, (ang, L, wd) in enumerate(((14, 27, 7), (30, 32, 7.5), (46, 33, 7.5), (62, 31, 7), (78, 27, 6.5), (94, 22, 6), (110, 17, 5.5), (126, 13, 5))):
            n = b(f"feather_{side}{i}", f"wing_{side}", (sg * 2, 20, 3 + i * .3)); px, z = sg * 2, 3 + i * .3
            x(n, px - wd / 2, 21, z, px + wd / 2, 21 + L, z + .02, None, rot=[0, 0, sg * ang], pivot=[px, 20, z], north="plume", south="plume"); m.cubes[-1]["d"] = 4
            W[n] = {"r": [(0, (0, 0, 0)), (1, (0, 0, sg * (2 + i * 1.6)), "easeinoutsine"), (2, (0, 0, 0), "easeinoutsine")]}
        W[f"wing_{side}"] = {"r": [(0, (0, sg * -18, 0)), (1, (0, sg * -34, 0), "easeinoutsine"), (2, (0, sg * -18, 0), "easeinoutsine")]}
    m.pack(); m.anims = {"idle": anim(2, True, **W)}; aura = done(m, None, 6, 5)
    m = Model("golden_slash", 256); m.bone("root", None, (0, 0, 0)); m.used = 1
    for i, tilt in enumerate((16, -16)):
        m.cubes.append(dict(b="root", o=[-16, 0, -14], s=[32, 0, 28], f={"up": "crescent", "down": "crescent"}, r=[0, 0, tilt], v=[0, 0, 0], m="crescent", uv={"up": (0, 0, 256, 224), "down": (0, 224, 256, -224)}))
    m.anims = {"idle": anim(1, True, root={"r": [(0, (0, 0, 0)), (1, (0, 0, 0))]})}
    n, k = 256, 224; y, xx = np.mgrid[0:n, 0:n]; u, v = (xx.ravel() + .5) / 8, (y.ravel() + .5) / 8
    A, _ = goldpaint(1)("crescent", np.stack([u, v, 0 * u], 1), None, 32 - 0 * u + 0 - (32 - u), 28 - v, 32, 28, None); A[y.ravel() >= k] = 0
    m.write([("golden_slash.png", to8(A.reshape(n, n, 4)))], 12, 6)
    m = Model("judgement_blade", 256); b, x = m.bone, m.box; b("root", None, (0, 0, 0))
    x("root", -4, 4, -.8, 4, 42, .8, "steel"); x("root", -4.9, 2, -.4, -4, 42, .4, "feather"); x("root", 4, 2, -.4, 4.9, 42, .4, "feather"); x("root", -2.8, 0, -.6, 2.8, 4, .6, "steel")
    x("root", -8, 42, -1.6, 8, 45, 1.6, "feather"); x("root", -1.1, 45, -1.1, 1.1, 58, 1.1, "steel"); x("root", -2, 58, -2, 2, 62, 2, "feather", rot=[0, 45, 0], pivot=[0, 60, 0])
    m.pack(); m.anims = {"idle": anim(1, True, root={"r": [(0, (0, 0, 0)), (1, (0, 0, 0))]})}; done(m, None, 4, 6)
    for i in range(4):
        im = np.array(Image.open(f"{ASSETS}/textures/particle/void_ember_{i}.png").convert("RGBA")) / 255.; im[..., :3] = np.array([1, .78, .28]) + (im[..., :1] - .85) * .6; save(to8(im), f"particle/gold_ember_{i}.png")
    dump("particles/gold_ember.json", {"textures": [f"voidreaver:gold_ember_{i}" for i in range(4)]})
    im = np.array(Image.open(f"{ASSETS}/textures/entity/marker_mark.png").convert("RGBA")) / 255.; im[..., :3] = GOLD * .7 + HOT * .3; save(to8(im), "entity/marker_gold.png")
    return aura


def icon(m, img, glow):
    import kit
    im = kit.render(m, img, glow, (24, 4, "idle", 0), W=256, H=256, scale=7.0, cy=49)
    p = os.path.join(ASSETS, "..", "..", "voidreaver_logo.png"); im.save(p)


def main():
    import anims
    thrown_blade(); markers(); barrier(); blade_item(); blade_item("deicide", GOLD, HOT, (.86, .62, .20), .55); warrant(); trophy(); small(); divine()
    m = boss.build(); m.pack(); m.anims = anims.all_anims(); tex = []
    for s in range(boss.STAGES):
        a, g = m.paint(boss.painter(s)); tex += [(f"last_executioner_{s}.png", a), (f"last_executioner_{s}_glowmask.png", g)]
    m.write(tex, 9, 6)
    for s in range(boss.STAGES):
        a, g = m.paint(boss.painter(s, nightmare=True)); tex += [(f"nightmare_{s}.png", a), (f"nightmare_{s}_glowmask.png", g)]
    a, g = m.paint(boss.painter(0, True)); tex += [("shadow_clone.png", a), ("shadow_clone_glowmask.png", g)]
    m.write(tex, 9, 6)


if __name__ == "__main__":
    main()
