"""Small model kit: bones + cubes + a texture painted in 3D, exported as Blockbench projects and GeckoLib files.

Every texel is coloured from its position in the model, not from a tile, so folds, wear and the glowing cracks run across
neighbouring cubes without seams. Two texels per model pixel.
"""
import base64, io, json, math, os, random, uuid as U
import numpy as np
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ASSETS = os.path.join(ROOT, "src/main/resources/assets/voidreaver")
D = 2  # texels per model pixel
FACES = ("north", "south", "east", "west", "up", "down")


def rmat(ax, deg):
    a = math.radians(deg); c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]] if ax == 0 else [[c, 0, s], [0, 1, 0], [-s, 0, c]] if ax == 1 else [[c, -s, 0], [s, c, 0], [0, 0, 1]], float)


def bed(r):
    """How GeckoLib turns a [x,y,z] rotation, in model space."""
    return rmat(2, -r[2]) @ rmat(1, r[1]) @ rmat(0, -r[0])


def face_frame(c, f):
    """Origin, u axis, v axis, width, height, normal of a cube face (as GeckoLib maps its UVs)."""
    (x, y, z), (w, h, d) = c["o"], c["s"]
    return {
        "north": ((x + w, y + h, z), (-1, 0, 0), (0, -1, 0), w, h, (0, 0, -1)),
        "south": ((x, y + h, z + d), (1, 0, 0), (0, -1, 0), w, h, (0, 0, 1)),
        "east": ((x + w, y + h, z + d), (0, 0, -1), (0, -1, 0), d, h, (1, 0, 0)),
        "west": ((x, y + h, z), (0, 0, 1), (0, -1, 0), d, h, (-1, 0, 0)),
        "up": ((x + w, y + h, z + d), (-1, 0, 0), (0, 0, -1), w, d, (0, 1, 0)),
        "down": ((x + w, y, z), (-1, 0, 0), (0, 0, 1), w, d, (0, -1, 0)),
    }[f]


class Model:
    def __init__(self, name, tex):
        self.name, self.tex = name, tex
        self.bones, self.cubes, self.anims = [], [], {}
        self.rnd = random.Random(name)

    def bone(self, name, parent, pivot, rot=None):
        self.bones.append(dict(n=name, p=parent, v=[float(v) for v in pivot], r=rot))
        return name

    def box(self, bone, x0, y0, z0, x1, y1, z1, mat, rot=None, pivot=None, **over):
        f = {k: mat for k in FACES}
        f.update(over)
        f = {k: v for k, v in f.items() if v}
        self.cubes.append(dict(b=bone, o=[x0, y0, z0], s=[x1 - x0, y1 - y0, z1 - z0], f=f, r=rot,
                               v=pivot or [(x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2], m=mat))

    def pack(self):
        """Give every visible face its own rectangle in the texture."""
        items = []
        for ci, c in enumerate(self.cubes):
            c["uv"] = {}
            for f in c["f"]:
                _, _, _, w, h, _ = face_frame(c, f)
                items.append((max(1, math.ceil(h * c.get('d', D) - 1e-6)), max(1, math.ceil(w * c.get('d', D) - 1e-6)), ci, f))
        items.sort(key=lambda t: (-t[0], -t[1], t[2], t[3]))
        x = y = row = 0
        for h, w, ci, f in items:
            if x + w > self.tex:
                x, y, row = 0, y + row, 0
            assert y + h <= self.tex, f"{self.name}: texture too small"
            self.cubes[ci]["uv"][f] = (x, y, w, h)
            x += w
            row = max(row, h)
        self.used = (y + row) / self.tex

    def paint(self, painter):
        """painter(material, P[n,3], N, u[n], v[n], w, h, cube) -> rgba float[n,4], glow rgba float[n,4]"""
        img = np.zeros((self.tex, self.tex, 4)); glow = np.zeros_like(img)
        for c in self.cubes:
            R = bed(c["r"]) if c["r"] else np.eye(3)
            pv = np.array(c["v"])
            for f, (x, y, tw, th) in c["uv"].items():
                o, ua, va, w, h, n = face_frame(c, f)
                jj, ii = np.mgrid[0:th, 0:tw]
                u, v = (ii.ravel() + .5) / tw * w, (jj.ravel() + .5) / th * h
                P = np.array(o, float) + np.outer(u, ua) + np.outer(v, va)
                P = (P - pv) @ R.T + pv
                a, g = painter(c["f"][f], P, R @ np.array(n, float), u, v, w, h, c)
                img[y:y + th, x:x + tw] = a.reshape(th, tw, 4)
                glow[y:y + th, x:x + tw] = g.reshape(th, tw, 4)
        q = lambda A: Image.fromarray(np.clip(A * 255 + .5, 0, 255).astype(np.uint8), "RGBA")
        return q(img), q(glow)

    # ------------------------------------------------------------------ files
    def geo(self, bw, bh):
        out = []
        for b in self.bones:
            j = {"name": b["n"], "pivot": b["v"]}
            if b["p"]: j["parent"] = b["p"]
            if b["r"]: j["rotation"] = b["r"]
            cs = []
            for c in self.cubes:
                if c["b"] != b["n"]: continue
                k = {"origin": [round(v, 3) for v in c["o"]], "size": [round(v, 3) for v in c["s"]],
                     "uv": {f: {"uv": [x, y], "uv_size": [w, h]} for f, (x, y, w, h) in c["uv"].items()}}
                if c["r"]: k["pivot"], k["rotation"] = [round(v, 3) for v in c["v"]], c["r"]
                cs.append(k)
            if cs: j["cubes"] = cs
            out.append(j)
        return {"format_version": "1.12.0", "minecraft:geometry": [{"description": {
            "identifier": f"geometry.{self.name}", "texture_width": self.tex, "texture_height": self.tex,
            "visible_bounds_width": bw, "visible_bounds_height": bh, "visible_bounds_offset": [0, bh / 2, 0]}, "bones": out}]}

    def bbmodel(self, textures):
        uid = lambda: str(U.UUID(int=self.rnd.getrandbits(128)))
        els, by = [], {}
        for c in self.cubes:
            (x, y, z), (w, h, d) = c["o"], c["s"]
            faces = {}
            for f in FACES:
                src = {"east": "west", "west": "east"}.get(f, f)
                if src in c["uv"]:
                    a, b, tw, th = c["uv"][src]
                    faces[f] = {"uv": [a, b, a + tw, b + th], "texture": 0}
                else:
                    faces[f] = {"uv": [0, 0, 0, 0], "texture": None}
            e = {"name": c["m"], "box_uv": False, "rescale": False, "locked": False, "render_order": "default",
                 "from": [-(x + w), y, z], "to": [-x, y + h, z + d], "autouv": 0, "color": 0,
                 "origin": [-c["v"][0], c["v"][1], c["v"][2]], "faces": faces, "type": "cube", "uuid": uid()}
            if c["r"]: e["rotation"] = [-c["r"][0], -c["r"][1], c["r"][2]]
            els.append(e); by.setdefault(c["b"], []).append(e["uuid"])
        gid = {b["n"]: uid() for b in self.bones}

        def group(b):
            r = b["r"] or [0, 0, 0]
            return {"name": b["n"], "origin": [-b["v"][0], b["v"][1], b["v"][2]], "color": 0, "rotation": [-r[0], -r[1], r[2]],
                    "uuid": gid[b["n"]], "export": True, "isOpen": False, "locked": False, "visibility": True, "autouv": 0,
                    "children": by.get(b["n"], []) + [group(k) for k in self.bones if k["p"] == b["n"]]}

        anims = []
        for name, a in self.anims.items():
            an = {}
            for bn, chans in a["bones"].items():
                ks = []
                for ch, fr in chans.items():
                    for t, v in fr.items():
                        vec, ease = (v["vector"], v.get("easing")) if isinstance(v, dict) else (v, None)
                        k = {"channel": ch, "data_points": [dict(x=vec[0], y=vec[1], z=vec[2])], "uuid": uid(), "time": float(t),
                             "color": -1, "interpolation": "linear"}
                        if ease: k["easing"] = {"easeinoutsine": "easeInOutSine", "easeoutcubic": "easeOutCubic", "easeincubic": "easeInCubic",
                                                "easeoutquad": "easeOutQuad", "easeinquad": "easeInQuad", "easeoutback": "easeOutBack", "easeoutexpo": "easeOutExpo"}[ease]
                        ks.append(k)
                an[gid[bn]] = {"name": bn, "type": "bone", "keyframes": ks}
            lp = a.get("loop", False)
            anims.append({"uuid": uid(), "name": name, "loop": "loop" if lp is True else "hold" if lp else "once", "override": False,
                          "length": a["animation_length"], "snapping": 20, "selected": False, "anim_time_update": "", "blend_weight": "",
                          "start_delay": "", "loop_delay": "", "animators": an})
        tx = []
        for i, (fn, im) in enumerate(textures):
            buf = io.BytesIO(); im.save(buf, "PNG")
            tx.append({"path": "", "name": fn, "folder": "entity", "namespace": "voidreaver", "id": str(i), "width": self.tex, "height": self.tex,
                       "uv_width": self.tex, "uv_height": self.tex, "particle": False, "render_mode": "emissive" if "glowmask" in fn else "default",
                       "render_sides": "auto", "frame_time": 1, "frame_order_type": "loop", "frame_order": "", "frame_interpolate": False,
                       "visible": True, "internal": True, "saved": True, "uuid": uid(),
                       "relative_path": f"../src/main/resources/assets/voidreaver/textures/entity/{fn}",
                       "source": "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode()})
        return {"meta": {"format_version": "4.10", "model_format": "geckolib_model", "box_uv": False}, "name": self.name,
                "model_identifier": "", "modded_entity_version": "1.17", "geometry_name": self.name, "visible_box": [8, 6, 2],
                "variable_placeholders": "", "variable_placeholder_buttons": [], "timeline_setups": [], "unhandled_root_fields": {},
                "resolution": {"width": self.tex, "height": self.tex}, "elements": els,
                "outliner": [group(b) for b in self.bones if not b["p"]], "textures": tx, "animations": anims}

    def write(self, textures, bw, bh):
        def dump(path, obj, **k):
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "w") as f: json.dump(obj, f, **k)
        dump(f"{ASSETS}/geckolib/models/entity/{self.name}.geo.json", self.geo(bw, bh), separators=(",", ":"))
        dump(f"{ASSETS}/geckolib/animations/entity/{self.name}.animation.json",
             {"format_version": "1.8.0", "animations": self.anims, "geckolib_format_version": 2}, separators=(",", ":"))
        os.makedirs(f"{ASSETS}/textures/entity", exist_ok=True)
        for fn, im in textures: im.save(f"{ASSETS}/textures/entity/{fn}")
        dump(f"{ROOT}/blockbench/{self.name}.bbmodel", self.bbmodel(textures), separators=(",", ":"))
        print(f"{self.name}: {len(self.bones)} bones, {len(self.cubes)} cubes, {len(self.anims)} animations, texture {self.tex} ({self.used:.0%} used)")


# ---------------------------------------------------------------------- noise
def _hash(ix, iy, iz, k):
    n = (ix.astype(np.int64) * 374761393 + iy.astype(np.int64) * 668265263 + iz.astype(np.int64) * 1274126177 + k * 1442695041) & 0xffffffff
    n = ((n ^ (n >> 13)) * 1274126177) & 0xffffffff
    return ((n ^ (n >> 16)) & 0xffffff) / 0xffffff


def noise(P, scale, k=0):
    Q = P / scale; I = np.floor(Q).astype(int); F = Q - I; F = F * F * (3 - 2 * F); out = 0
    for a in (0, 1):
        for b in (0, 1):
            for c in (0, 1):
                w = (F[:, 0] if a else 1 - F[:, 0]) * (F[:, 1] if b else 1 - F[:, 1]) * (F[:, 2] if c else 1 - F[:, 2])
                out = out + w * _hash(I[:, 0] + a, I[:, 1] + b, I[:, 2] + c, k)
    return out


def cells(P, scale, k=0):
    """Distance to the nearest border between Voronoi cells: ~0 on a crack line."""
    Q = P / scale; I = np.floor(Q).astype(int)
    f1 = np.full(len(P), 9.); f2 = f1.copy()
    for a in (-1, 0, 1):
        for b in (-1, 0, 1):
            for c in (-1, 0, 1):
                J = I + (a, b, c)
                pt = np.stack([J[:, i] + _hash(J[:, 0], J[:, 1], J[:, 2], k + i) for i in range(3)], 1)
                d = np.linalg.norm(Q - pt, axis=1)
                nf1 = np.minimum(f1, d); f2 = np.where(d < f1, f1, np.minimum(f2, d)); f1 = nf1
    return (f2 - f1) * scale


# ---------------------------------------------------------------------- animation helpers
def anim(length, loop=None, **bones):
    a = {"animation_length": round(length, 4), "bones": {}}
    for b, chans in bones.items():
        a["bones"][b] = {}
        for ch, fr in chans.items():
            d = {}
            for i, k in enumerate(sorted(fr, key=lambda q: q[0])):
                v = [round(float(q), 3) for q in k[1]]
                d[f"{k[0]:.4f}"] = {"vector": v, "easing": k[2]} if len(k) > 2 and k[2] and i else v
            a["bones"][b][{"r": "rotation", "p": "position", "s": "scale"}[ch]] = d
    if loop: a["loop"] = True if loop is True else "hold_on_last_frame"
    return a


# ---------------------------------------------------------------------- preview renderer (z-buffer, glow bloom)
EASE = {None: lambda t: t, "easeinoutsine": lambda t: (1 - math.cos(math.pi * t)) / 2, "easeoutcubic": lambda t: 1 - (1 - t) ** 3,
        "easeincubic": lambda t: t ** 3, "easeoutquad": lambda t: 1 - (1 - t) ** 2, "easeinquad": lambda t: t * t,
        "easeoutback": lambda t: 1 + 2.70158 * (t - 1) ** 3 + 1.70158 * (t - 1) ** 2, "easeoutexpo": lambda t: 1 if t >= 1 else 1 - 2 ** (-10 * t)}


def sample(a, bone, ch, t):
    fr = a["bones"].get(bone, {}).get(ch)
    if not fr: return None
    ks = [(float(k), v["vector"] if isinstance(v, dict) else v, v.get("easing") if isinstance(v, dict) else None) for k, v in fr.items()]
    if t <= ks[0][0]: return ks[0][1]
    for (t0, v0, _), (t1, v1, e) in zip(ks, ks[1:]):
        if t <= t1:
            u = EASE[e]((t - t0) / max(1e-9, t1 - t0))
            return [v0[i] + (v1[i] - v0[i]) * u for i in range(3)]
    return ks[-1][1]


def render(m, img, glow, view, W=420, H=520, scale=5.6, cy=33, bg=(30, 28, 38), hide=()):
    from PIL import ImageFilter
    yaw, pitch, name, t = view
    a = m.anims.get(name) if name else None
    by = {b["n"]: b for b in m.bones}; world = {}

    def wt(n):
        if n in world: return world[n]
        b = by[n]; r = list(b["r"] or [0, 0, 0]); p = [0, 0, 0]; s = [1, 1, 1]
        if a:
            v = sample(a, n, "rotation", t); r = [r[i] + v[i] for i in range(3)] if v else r
            p = sample(a, n, "position", t) or p; s = sample(a, n, "scale", t) or s
        pv = np.array(b["v"]); M = bed(r) @ np.diag(s); T = pv + np.array(p) - M @ pv
        if b["p"]:
            PM, PT = wt(b["p"]); M, T = PM @ M, PM @ T + PT
        world[n] = (M, T); return world[n]

    cam = rmat(0, pitch) @ rmat(1, yaw)
    col = np.zeros((H, W, 3)); col[:] = np.array(bg) / 255; col *= np.linspace(1.35, .7, H)[:, None, None]
    zb = np.full((H, W), 1e9); em = np.zeros((H, W, 3))
    ti, tg = np.array(img) / 255., np.array(glow) / 255.
    L = np.array([-.35, .75, -.55]); L /= np.linalg.norm(L)
    for c in m.cubes:
        if c["b"] in hide: continue
        M, T = wt(c["b"]); R = bed(c["r"]) if c["r"] else np.eye(3); pv = np.array(c["v"])
        for f, (x, y, tw, th) in c["uv"].items():
            o, ua, va, w, h, n = face_frame(c, f)
            g = lambda q: cam @ (M @ (R @ (np.array(q, float) - pv) + pv) + T)
            o = np.array(o, float); p0, pu, pv2 = g(o), g(o + np.array(ua) * w), g(o + np.array(va) * h)
            eu, ev = pu - p0, pv2 - p0
            nn = np.cross(ev, eu); ln = np.linalg.norm(nn)
            if ln < 1e-9: continue
            wn = cam.T @ (nn / ln); wn = wn if (nn / ln)[2] < 0 else -wn
            S = lambda q: np.array([W / 2 + q[0] * scale, H * .5 - (q[1] - cy) * scale])
            s0, su, sv = S(p0), S(pu) - S(p0), S(pv2) - S(p0)
            det = su[0] * sv[1] - su[1] * sv[0]
            if abs(det) < 1e-6: continue
            pts = np.array([s0, s0 + su, s0 + sv, s0 + su + sv])
            x0, y0 = np.maximum(0, np.floor(pts.min(0)).astype(int)); x1 = min(W, int(pts[:, 0].max()) + 2); y1 = min(H, int(pts[:, 1].max()) + 2)
            if x0 >= x1 or y0 >= y1: continue
            yy, xx = np.mgrid[y0:y1, x0:x1]; dx, dy = xx + .5 - s0[0], yy + .5 - s0[1]
            u, v = (dx * sv[1] - dy * sv[0]) / det, (dy * su[0] - dx * su[1]) / det
            ok = (u >= 0) & (u < 1) & (v >= 0) & (v < 1)
            z = p0[2] + u * eu[2] + v * ev[2]
            tx, ty = x + np.clip((u * tw).astype(int), 0, tw - 1), y + np.clip((v * th).astype(int), 0, th - 1)
            A = ti[ty, tx]; ok &= (A[..., 3] > .5) & (z < zb[y0:y1, x0:x1])
            sh = .52 + .48 * max(0, float(wn @ L)) + .10 * max(0, wn[1])
            G = tg[ty, tx]
            col[y0:y1, x0:x1][ok] = (A[..., :3] * sh)[ok] * (1 - G[..., 3:][ok]) + G[..., :3][ok] * G[..., 3:][ok]
            em[y0:y1, x0:x1][ok] = (G[..., :3] * G[..., 3:])[ok]
            zb[y0:y1, x0:x1][ok] = z[ok]
    e = Image.fromarray((np.clip(em, 0, 1) * 255).astype(np.uint8))
    bl = np.array(e.filter(ImageFilter.GaussianBlur(4))) / 255. * .45 + np.array(e.filter(ImageFilter.GaussianBlur(14))) / 255. * .35
    return Image.fromarray((np.clip(col + bl, 0, 1) * 255).astype(np.uint8))


def sheet(frames, path):
    W, H = frames[0].size; o = Image.new("RGB", (W * len(frames), H))
    for i, f in enumerate(frames): o.paste(f, (W * i, 0))
    o.save(path)
