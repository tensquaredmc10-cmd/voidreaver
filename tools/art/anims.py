"""Animations for The Last Executioner. Windups come straight from Move.java, so a swing always lands on its damage tick."""
import os, re
from kit import ROOT, anim

T = .05
JAVA = open(os.path.join(ROOT, "src/main/java/com/tensquared/voidreaver/combat/Move.java")).read()
BODY = JAVA[JAVA.index("public enum Move {"):JAVA.index("public enum Group")]
MOVES = {}
for part in re.split(r"\n    (?=[A-Z_]+\(\")", BODY)[1:]:
    head = re.match(r'[A-Z_]+\("(\w+)", \d+, Group\.\w+, \d+, [\d.]+, [\d.]+, \d+, (\d+),', part)
    MOVES[head[1]] = ([int(n) for n in re.findall(r"(?:arc|line|ring|cast|toss|feint|column|impact)\((\d+)", part)], int(head[2]))
assert len(MOVES) == 20, MOVES

BONES = ("hips", "torso", "chest", "head", "arm_right", "forearm_right", "hand_right", "blade", "arm_left", "forearm_left", "hand_left",
         "leg_right", "shin_right", "foot_right", "leg_left", "shin_left", "foot_left")


def P(base=None, hp=None, rp=None, **r):
    """A full-body pose: rotations per bone, plus hips position (hp) and root rotation (rp)."""
    d = dict(base or {})
    names = dict(h="hips", t="torso", c="chest", hd="head", ar="arm_right", fr="forearm_right", hr="hand_right", bl="blade", al="arm_left",
                 fl="forearm_left", hl="hand_left", lr="leg_right", sr="shin_right", qr="foot_right", ll="leg_left", sl="shin_left", ql="foot_left")
    for k, v in r.items(): d[names[k]] = v
    if hp is not None: d["_hp"] = hp
    if rp is not None: d["_root"] = rp
    return d


# feet planted, knees soft, right foot back, blade trailing at his side
GUARD = P(hp=(0, -1.6, 0), h=(0, 14, 0), t=(6, -4, 0), c=(6, -4, 0), hd=(-8, -6, 0), ar=(14, 0, 12), fr=(-22, 0, 0), hr=(0, 0, 0), bl=(48, 14, 0),
          al=(-16, 0, -10), fl=(-38, 0, 0), hl=(0, 0, 0), lr=(16, 0, 5), sr=(18, 0, 0), qr=(-30, 0, 0), ll=(-24, 0, -4), sl=(26, 0, 0), ql=(-4, 0, 0))
LUNGE = P(GUARD, hp=(0, -4.2, -2), lr=(34, 0, 4), sr=(16, 0, 0), qr=(-26, 0, 0), ll=(-52, 0, -4), sl=(50, 0, 0), ql=(0, 0, 0))
BACKFOOT = P(GUARD, hp=(0, -3.0, 2), lr=(-6, 0, 6), sr=(44, 0, 0), qr=(-34, 0, 0), ll=(-34, 0, -4), sl=(16, 0, 0), ql=(14, 0, 0))

W_RL = P(BACKFOOT, h=(0, 26, 0), t=(2, 22, 0), c=(0, 22, 4), hd=(0, -52, 0), ar=(-98, 62, 0), fr=(-34, 0, 0), hr=(0, 62, 0), bl=(52, 0, 0), al=(-62, -42, 0), fl=(-66, 0, 0))
E_RL = P(LUNGE, h=(0, -14, 0), t=(16, -26, 0), c=(8, -26, -4), hd=(-12, 46, 0), ar=(-58, -58, 0), fr=(-8, 0, 0), hr=(0, 78, 0), bl=(74, 0, 0), al=(26, 0, -44), fl=(-24, 0, 0))
W_LR = P(BACKFOOT, h=(0, -18, 0), t=(2, -30, 0), c=(0, -30, -4), hd=(0, 58, 0), ar=(-104, -66, 0), fr=(-58, 0, 0), hr=(0, -70, 0), bl=(48, 0, 0), al=(-70, -22, 0), fl=(-82, 0, 0))
E_LR = P(LUNGE, h=(0, 18, 0), t=(14, 26, 0), c=(8, 26, 4), hd=(-12, -44, 0), ar=(-64, 68, 0), fr=(-6, 0, 0), hr=(0, -82, 0), bl=(76, 0, 0), al=(-24, 0, -52), fl=(-30, 0, 0))
W_WIDE = P(BACKFOOT, hp=(0, -5.5, 2), h=(0, 40, 0), t=(16, 34, 0), c=(8, 30, 0), hd=(-12, -84, 0), ar=(-66, 84, 0), fr=(-12, 0, 0), hr=(0, 84, 0), bl=(82, 0, 0), al=(-74, -58, 0), fl=(-58, 0, 0))
E_WIDE = P(LUNGE, hp=(0, -5.5, -1), h=(0, -44, 0), t=(16, -40, 0), c=(8, -36, 0), hd=(-12, 78, 0), ar=(-62, -86, 0), fr=(-6, 0, 0), hr=(0, 88, 0), bl=(84, 0, 0), al=(38, 0, -64), fl=(-18, 0, 0))
W_WIDER = P(W_WIDE, h=(0, -40, 0), t=(16, -36, 0), c=(8, -34, 0), hd=(-12, 82, 0), ar=(-70, -86, 0), fr=(-34, 0, 0), hr=(0, -86, 0), al=(-60, -30, 0))
E_WIDER = P(E_WIDE, h=(0, 44, 0), t=(16, 36, 0), c=(8, 34, 0), hd=(-12, -78, 0), ar=(-64, 88, 0), hr=(0, -88, 0), al=(-30, 0, -70))
W_OVER = P(BACKFOOT, hp=(0, -.4, 2), h=(0, 6, 0), t=(-14, 4, 0), c=(-16, 2, 0), hd=(20, 0, 0), ar=(-172, -10, 0), fr=(-44, 0, 0), hr=(0, 0, 0), bl=(38, 0, 0), al=(-168, 24, 0), fl=(-58, 0, 0))
E_OVER = P(LUNGE, hp=(0, -6.5, -3), h=(0, 0, 0), t=(30, 0, 0), c=(26, 0, 0), hd=(-34, 0, 0), ar=(-52, -14, 0), fr=(-10, 0, 0), bl=(64, 0, 0), al=(-56, 26, 0), fl=(-26, 0, 0))
W_DASH = P(BACKFOOT, hp=(0, -8, 3), h=(0, 48, 0), t=(26, 20, 0), c=(14, 14, 0), hd=(-34, -78, 0), ar=(36, 40, 26), fr=(-10, 0, 0), hr=(0, 60, 0), bl=(96, 0, 0), al=(-84, -36, 0), fl=(-30, 0, 0),
           lr=(-34, 0, 8), sr=(86, 0, 0), qr=(-48, 0, 0), ll=(-70, 0, -6), sl=(60, 0, 0), ql=(12, 0, 0))
E_DASH = P(E_RL, hp=(0, -7, -4), t=(34, -24, 0), lr=(62, 0, 4), sr=(20, 0, 0), ll=(-76, 0, -4), sl=(64, 0, 0))
W_GRAB = P(BACKFOOT, hp=(0, -5, 3), h=(0, -34, 0), t=(12, -22, 0), c=(6, -18, 0), hd=(-14, 64, 0), al=(-62, 58, -22), fl=(-70, 0, 0), hl=(-30, 0, 0), ar=(34, 0, 30), fr=(-20, 0, 0), bl=(70, 0, 0))
E_GRAB = P(LUNGE, h=(0, 22, 0), t=(20, 22, 0), c=(10, 20, 0), hd=(-22, -54, 0), al=(-92, 8, 0), fl=(-6, 0, 0), hl=(-40, 0, 0), ar=(46, 0, 34), fr=(-14, 0, 0), bl=(80, 0, 0))
HOLD = P(E_GRAB, hp=(0, -1, 0), t=(-10, 14, 0), c=(-8, 14, 0), hd=(4, -30, 0), al=(-128, 6, 0), fl=(-14, 0, 0))
STANCE = P(BACKFOOT, hp=(0, -5, 1), h=(0, 30, 0), t=(4, 8, 0), c=(2, 6, 0), hd=(-6, -44, 0), ar=(-86, -34, 0), fr=(-72, 0, 0), hr=(0, 40, 0), bl=(20, 48, 90), al=(-92, 20, 0), fl=(-54, 0, 0))
RIPOSTE = P(E_LR, hp=(0, -3, -1))
W_THROW = P(BACKFOOT, h=(0, -30, 0), t=(4, -20, 0), c=(0, -22, 0), hd=(-4, 66, 0), al=(-112, -64, 0), fl=(-96, 0, 0), ar=(24, 0, 26), bl=(60, 0, 0))
E_THROW = P(LUNGE, h=(0, 22, 0), t=(18, 18, 0), c=(8, 20, 0), hd=(-16, -54, 0), al=(-84, 34, 0), fl=(-8, 0, 0), ar=(40, 0, 40), bl=(66, 0, 0))
W_SPLIT = P(GUARD, hp=(0, -12, 1), t=(26, 0, 0), c=(18, 0, 0), hd=(6, 0, 0), ar=(-60, -30, 0), fr=(-60, 0, 0), bl=(120, 0, 0), al=(-60, 34, 0), fl=(-66, 0, 0),
            lr=(20, 0, 6), sr=(76, 0, 0), qr=(-20, 0, 0), ll=(-86, 0, -6), sl=(88, 0, 0), ql=(-4, 0, 0))
E_SPLIT = P(GUARD, hp=(0, 1, 0), t=(-10, 0, 0), c=(-10, 0, 0), hd=(12, 0, 0), ar=(-20, 0, 78), fr=(-14, 0, 0), bl=(70, 0, 0), al=(-20, 0, -78), fl=(-14, 0, 0))
W_LOW = P(BACKFOOT, hp=(0, -12, 1), h=(0, 46, 0), t=(30, 24, 0), c=(16, 20, 0), hd=(-34, -74, 0), ar=(-26, 64, 18), fr=(-6, 0, 0), hr=(0, 84, 0), bl=(82, 0, 0), al=(-60, -40, 0), fl=(-40, 0, 0),
          lr=(-46, 0, 14), sr=(104, 0, 0), qr=(-58, 0, 0), ll=(-84, 0, -10), sl=(66, 0, 0), ql=(16, 0, 0))
E_LOW = P(W_LOW, h=(0, -20, 0), t=(30, -14, 0), c=(16, -10, 0), hd=(-34, 30, 0), ar=(-30, 20, 30), al=(30, 0, -60))
W_SLAM = P(W_OVER, hp=(0, 3, 1), t=(-20, 0, 0), c=(-20, 0, 0), ar=(-186, -14, 0), fr=(-20, 0, 0), bl=(20, 0, 0), al=(-186, 26, 0), fl=(-30, 0, 0))
E_SLAM = P(E_OVER, hp=(0, -12, -2), t=(40, 0, 0), c=(28, 0, 0), lr=(30, 0, 8), sr=(70, 0, 0), qr=(-20, 0, 0), ll=(-86, 0, -8), sl=(92, 0, 0), ql=(-4, 0, 0), ar=(-34, -14, 0), bl=(56, 0, 0), al=(-40, 30, 0))
PLANT = P(GUARD, hp=(0, -2, 0), h=(0, 0, 0), t=(-4, 0, 0), c=(-8, 0, 0), hd=(-14, 0, 0), ar=(-58, -30, 0), fr=(-28, 0, 0), bl=(168, 0, 0), al=(-164, 0, -22), fl=(-16, 0, 0), hl=(-30, 0, 0))
PLANT_E = P(PLANT, hp=(0, -5, 0), t=(14, 0, 0), c=(8, 0, 0), al=(-44, 0, -14), fl=(-10, 0, 0))
W_JUDGE = P(GUARD, hp=(0, 1.5, 0), h=(0, 0, 0), t=(-12, 0, 0), c=(-14, 0, 0), hd=(14, 0, 0), ar=(-176, -16, 0), fr=(-14, 0, 0), bl=(88, 0, 0), al=(-176, 30, 0), fl=(-24, 0, 0),
            lr=(4, 0, 5), sr=(6, 0, 0), qr=(-8, 0, 0), ll=(-8, 0, -4), sl=(8, 0, 0), ql=(0, 0, 0))
W_LEAP = P(GUARD, hp=(0, -13, 2), t=(32, 0, 0), c=(20, 0, 0), hd=(-40, 0, 0), ar=(50, 0, 24), fr=(-10, 0, 0), bl=(60, 0, 0), al=(40, 0, -26), lr=(-78, 0, 6), sr=(112, 0, 0), qr=(-34, 0, 0), ll=(-84, 0, -6), sl=(116, 0, 0), ql=(-32, 0, 0))
AIR = P(W_SLAM, lr=(22, 0, 6), sr=(70, 0, 0), qr=(30, 0, 0), ll=(-44, 0, -4), sl=(80, 0, 0), ql=(30, 0, 0))
W_UP = P(W_LOW, hp=(0, -13, 0), h=(0, 30, 0), t=(36, 24, 0), hd=(-60, -50, 0), ar=(48, 14, 20), fr=(-6, 0, 0), hr=(0, 0, 0), bl=(70, 0, 0))
E_UP = P(GUARD, hp=(0, 3, -2), h=(0, -10, 0), t=(-18, -14, 0), c=(-14, -10, 0), hd=(-6, 14, 0), ar=(-190, -10, 6), fr=(0, 0, 0), hr=(0, 180, 0), bl=(84, 0, 0), al=(34, 0, -40), lr=(26, 0, 4), sr=(6, 0, 0), ll=(-12, 0, -4), sl=(6, 0, 0))
# spent: bent over, tip of the blade on the ground. This pose IS the punish window.
SPENT = P(GUARD, hp=(0, -6, 1), h=(0, 10, 0), t=(28, -4, 0), c=(22, -6, 0), hd=(10, -4, 0), ar=(-28, -6, 8), fr=(-12, 0, 0), bl=(66, 0, 0), al=(-14, 0, -8), fl=(-20, 0, 0),
          lr=(-8, 0, 7), sr=(48, 0, 0), qr=(-40, 0, 0), ll=(-48, 0, -6), sl=(54, 0, 0), ql=(-6, 0, 0))
SPENT2 = P(SPENT, hp=(0, -6.8, 1), t=(32, -4, 0), c=(25, -6, 0), hd=(15, -4, 0))
KNEEL = P(GUARD, hp=(0, -13.4, 0), h=(0, 0, 0), t=(20, 0, 0), c=(18, 0, 0), hd=(26, 0, 0), ar=(-64, -26, 0), fr=(-52, 0, 0), bl=(150, 0, 0), al=(-66, 30, 0), fl=(-56, 0, 0),
          lr=(8, 0, 4), sr=(82, 0, 0), qr=(-6, 0, 0), ll=(-88, 0, -4), sl=(90, 0, 0), ql=(-2, 0, 0))
KNEEL2 = P(KNEEL, hp=(0, -13.8, 0), t=(22, 0, 0), c=(20, 0, 0))
ROAR = P(GUARD, hp=(0, 1, 0), h=(0, 0, 0), t=(-16, 0, 0), c=(-14, 0, 0), hd=(16, 0, 0), ar=(-26, 0, 74), fr=(-30, 0, 0), bl=(76, 0, 0), al=(-26, 0, -74), fl=(-40, 0, 0), hl=(-40, 0, 0))
CURL = P(GUARD, hp=(0, -9, 0), t=(40, 0, 0), c=(34, 0, 0), hd=(24, 0, 0), ar=(-50, -34, 0), fr=(-84, 0, 0), bl=(60, 0, 0), al=(-70, 44, 0), fl=(-96, 0, 0), lr=(-30, 0, 8), sr=(72, 0, 0), qr=(-40, 0, 0), ll=(-44, 0, -8), sl=(80, 0, 0), ql=(-34, 0, 0))
REEL = P(GUARD, hp=(0, -3, 4), h=(0, 18, 0), t=(-16, 10, 6), c=(-10, 8, 6), hd=(12, 8, 0), ar=(20, 0, 60), fr=(-20, 0, 0), bl=(70, 0, 0), al=(-50, 0, -62), fl=(-50, 0, 0))

GLIDE = "easeoutcubic"
SNAP = "easeoutexpo"


def make(length, keys, loop=None, extra=None):
    """keys: (tick, pose, easing). Every bone gets a key at every step, so poses never leak into each other."""
    bones = {}
    for tick, pose, ease in keys:
        for b in BONES:
            bones.setdefault(b, {}).setdefault("r", []).append((tick * T, pose.get(b, GUARD.get(b, (0, 0, 0))), ease))
        bones["hips"].setdefault("p", []).append((tick * T, pose.get("_hp", (0, 0, 0)), ease))
    for b, ch in (extra or {}).items():
        for c, fr in ch.items(): bones.setdefault(b, {})[c] = [(k[0] * T,) + tuple(k[1:]) for k in fr]
    return anim(length * T, loop, **bones)


def move(name, blows, tail=True, extra=None, spent=(SPENT, SPENT2)):
    """blows: one (windup pose, impact pose) per strike in Move.java."""
    wind, rec = MOVES[name]
    assert len(wind) == len(blows), (name, wind)
    keys, t = [(0, GUARD, None)], 0
    for w, (a, b) in zip(wind, blows):
        reach = t + max(4, round(w * .55))
        keys.append((reach, a, GLIDE))
        if t + w - 2 > reach: keys.append((t + w - 2, a, None))
        t += w
        keys.append((t + 1, b, SNAP))
    end = t + rec
    if tail:
        keys += [(min(end - 6, t + 6), spent[0], "easeinoutsine")]
        if end - 5 - (t + 6) > 5: keys.append((end - 5, spent[1], "easeinoutsine"))
        keys.append((end, GUARD, "easeinoutsine"))
    return make(end, keys, "hold", extra)


def all_anims():
    A = {}
    A["idle"] = make(60, [(0, GUARD, None), (30, P(GUARD, hp=(0, -2.3, 0), t=(8, -4, 0), c=(9, -4, 0), al=(-19, 0, -12), ar=(16, 0, 13)), "easeinoutsine"), (60, GUARD, "easeinoutsine")], True)

    def gait(n, reach, bend, lean, bob, arms):
        k = []
        for i in range(9):
            import math
            a = 2 * math.pi * i / 8; s, c = math.sin(a), math.cos(a)
            up = lambda q: bend * max(0, q) + 12
            k.append((n * i / 8, P(GUARD, hp=(0, -2.4 + bob * abs(c), 0), h=(0, 6 * s, 0), t=(lean, -5 * s, 0), c=(lean * .6, -6 * s, 0), hd=(-lean * 1.2, 5 * s, 0),
                                   lr=(-reach * s, 0, 3), sr=(up(c), 0, 0), qr=(-8, 0, 0), ll=(reach * s, 0, -3), sl=(up(-c), 0, 0), ql=(-8, 0, 0),
                                   ar=(24 + arms * s * .3, 0, 16), bl=(52, 10, 0), al=(-14 - arms * s, 0, -9), fl=(-40, 0, 0)), None))
        return make(n, k, True)
    A["walk"] = gait(24, 26, 36, 8, 1.0, 20)
    A["run"] = gait(13, 48, 66, 24, 2.4, 40)
    A["kneel"] = make(80, [(0, KNEEL, None), (40, KNEEL2, "easeinoutsine"), (80, KNEEL, "easeinoutsine")], True)

    A["three_cut"] = move("three_cut", [(W_RL, E_RL), (W_LR, E_LR), (W_WIDE, E_WIDE)])
    A["headsman_chain"] = move("headsman_chain", [(W_RL, E_RL), (W_LR, E_LR), (W_RL, E_RL), (W_OVER, E_OVER), (W_WIDER, E_WIDER)])
    f, w = MOVES["false_swing"][0]
    a = move("false_swing", [(W_RL, W_RL), (W_WIDE, E_WIDE)])
    A["false_swing"] = make(f + w + 18, [(0, GUARD, None), (6, W_RL, GLIDE), (9, P(W_RL, h=(0, 4, 0), t=(8, -4, 0), ar=(-88, 10, 0)), SNAP), (12, W_WIDE, GLIDE), (f + w - 2, W_WIDE, None),
                                         (f + w + 1, E_WIDE, SNAP), (f + w + 7, SPENT, "easeinoutsine"), (f + w + 13, SPENT2, "easeinoutsine"), (f + w + 18, GUARD, "easeinoutsine")], "hold")
    A["dash_slash"] = move("dash_slash", [(W_DASH, E_DASH)])
    A["grab"] = move("grab", [(W_GRAB, E_GRAB)])
    r, h = MOVES["parry_stance"][0]
    A["parry_stance"] = make(r + h + 22, [(0, GUARD, None), (r - 2, STANCE, GLIDE), (r + 15, P(STANCE, hp=(0, -5.8, 1)), "easeinoutsine"), (r + h, STANCE, "easeinoutsine"),
                                          (r + h + 5, SPENT, GLIDE), (r + h + 16, SPENT2, "easeinoutsine"), (r + h + 22, GUARD, "easeinoutsine")], "hold")
    A["parry_hit"] = make(12, [(0, STANCE, None), (2, RIPOSTE, SNAP), (6, RIPOSTE, None), (12, GUARD, "easeinoutsine")], "hold")
    A["vanish"] = make(8, [(0, GUARD, None), (8, CURL, "easeinquad")], "hold", {"root": {"s": [(0, (1, 1, 1)), (3, (1.12, .92, 1.12)), (8, (.02, 1.35, .02), "easeinquad")]}})
    A["vanish_strike"] = move("vanish_strike", [(W_WIDE, E_WIDE)], extra={"root": {"s": [(0, (.02, 1.35, .02)), (4, (1, 1, 1), "easeoutquad")]}})
    A["returning_blades"] = move("returning_blades", [(W_THROW, E_THROW)])
    A["shadow_clones"] = move("shadow_clones", [(W_SPLIT, E_SPLIT)])
    n = MOVES["low_reap"][0][0]
    A["low_reap"] = move("low_reap", [(W_LOW, E_LOW)], extra={"root": {"r": [(0, (0, 0, 0)), (n - 3, (0, 0, 0)), (n + 3, (0, -360, 0), "easeoutquad"), (n + 3.01, (0, 0, 0))]}})
    A["fast_chain"] = move("fast_chain", [(W_RL, E_RL), (W_LR, E_LR), (W_RL, E_RL), (W_WIDER, E_WIDER)])
    A["arena_shockwave"] = move("arena_shockwave", [(W_SLAM, E_SLAM)])
    A["shadow_zones"] = move("shadow_zones", [(PLANT, PLANT_E)], spent=(PLANT_E, PLANT_E))
    n, rec = MOVES["marked_execution"][0][0], MOVES["marked_execution"][1]
    A["marked_execution"] = make(n + rec, [(0, GUARD, None), (6, CURL, GLIDE), (18, W_JUDGE, "easeinoutsine"), (n - 7, P(W_JUDGE, hp=(0, 2.4, 0), t=(-16, 0, 0)), "easeinoutsine"), (n - 5, W_DASH, SNAP),
                                           (n - 1, W_OVER, SNAP), (n + 1, E_SLAM, SNAP), (n + 9, SPENT, "easeinoutsine"), (n + rec - 5, SPENT2, "easeinoutsine"), (n + rec, GUARD, "easeinoutsine")], "hold")
    n, rec = MOVES["final_verdict"][0][0], MOVES["final_verdict"][1]
    A["final_verdict"] = make(n + rec, [(0, GUARD, None), (7, W_LEAP, GLIDE), (11, AIR, SNAP), (n - 3, P(AIR, t=(-26, 0, 0)), None), (n + 1, E_SLAM, SNAP), (n + 9, SPENT, "easeinoutsine"),
                                        (n + rec - 5, SPENT2, "easeinoutsine"), (n + rec, GUARD, "easeinoutsine")], "hold")
    A["snap_throw"] = move("snap_throw", [(W_THROW, E_THROW)], spent=(GUARD, GUARD))
    A["chain_pull"] = move("chain_pull", [(W_THROW, E_THROW), (W_RL, E_RL)])
    A["guard_breaker"] = move("guard_breaker", [(W_OVER, E_OVER)])
    n, rec = MOVES["pillar_cleave"][0][0], MOVES["pillar_cleave"][1]
    A["pillar_cleave"] = make(n + rec, [(0, GUARD, None), (5, W_LEAP, GLIDE), (8, AIR, SNAP), (n - 2, AIR, None), (n + 1, E_SLAM, SNAP), (n + 7, SPENT, "easeinoutsine"), (n + rec - 5, SPENT2, "easeinoutsine"), (n + rec, GUARD, "easeinoutsine")], "hold")
    A["rising_uppercut"] = move("rising_uppercut", [(W_UP, E_UP)])

    A["grab_hold"] = make(24, [(0, E_GRAB, None), (4, HOLD, GLIDE), (10, P(HOLD, ar=(-150, 40, 0), hr=(0, 60, 0), bl=(60, 0, 0)), GLIDE), (13, P(HOLD, ar=(-150, 40, 0), hr=(0, 60, 0), bl=(60, 0, 0)), None),
                               (15, E_RL, SNAP), (18, E_RL, None), (24, GUARD, "easeinoutsine")], "hold")
    A["stagger"] = make(40, [(0, GUARD, None), (3, REEL, SNAP), (12, SPENT, "easeinoutsine"), (24, SPENT2, "easeinoutsine"), (33, SPENT, "easeinoutsine"), (40, GUARD, "easeinoutsine")], "hold")
    A["intro"] = make(70, [(0, KNEEL, None), (14, KNEEL2, "easeinoutsine"), (34, P(GUARD, t=(-2, 0, 0), bl=(120, 0, 0), ar=(-40, -14, 0)), "easeinoutsine"), (42, W_LR, GLIDE), (46, W_LR, None),
                           (49, E_LR, SNAP), (56, E_LR, None), (70, GUARD, "easeinoutsine")], "hold")
    A["phase_2"] = make(60, [(0, REEL, None), (8, CURL, GLIDE), (24, P(CURL, hp=(0, -11, 0)), "easeinoutsine"), (28, ROAR, SNAP), (48, P(ROAR, hp=(0, 1.8, 0)), "easeinoutsine"), (60, GUARD, "easeinoutsine")], "hold")
    A["phase_3"] = make(64, [(0, REEL, None), (10, KNEEL, GLIDE), (20, W_JUDGE, "easeinoutsine"), (30, P(W_JUDGE, hp=(0, 2.4, 0)), None), (33, E_SLAM, SNAP), (44, E_SLAM, None), (50, ROAR, GLIDE), (64, GUARD, "easeinoutsine")], "hold")
    A["phase_4"] = make(90, [(0, REEL, None), (8, SPENT, GLIDE), (20, KNEEL, "easeinquad"), (44, KNEEL2, "easeinoutsine"), (52, CURL, "easeinoutsine"), (56, ROAR, SNAP), (78, P(ROAR, hp=(0, 2.4, 0)), "easeinoutsine"), (90, GUARD, "easeinoutsine")], "hold",
                        {"root": {"p": [(0, (0, 0, 0)), (50, (0, 0, 0)), (60, (0, 9, 0), "easeoutcubic"), (76, (0, 9, 0)), (82, (0, 0, 0), "easeinquad")]}})
    A["death"] = make(110, [(0, REEL, None), (12, SPENT, "easeinoutsine"), (28, KNEEL, "easeinquad"), (60, P(KNEEL2, hd=(-20, 0, 0)), "easeinoutsine"), (84, P(KNEEL, hd=(36, 0, 0), t=(34, 0, 0), c=(30, 0, 0)), "easeinoutsine"), (110, P(KNEEL, hd=(40, 0, 0), t=(38, 0, 0), c=(34, 0, 0)), None)], "hold",
                      {"root": {"s": [(0, (1, 1, 1)), (88, (1, 1, 1)), (110, (.05, 1.5, .05), "easeinquad")], "p": [(0, (0, 0, 0)), (88, (0, 0, 0)), (110, (0, 10, 0), "easeinquad")]}})

    # second controller: cloak and halo keep moving under every attack
    import math
    def cloak(n, lift, wave, flare):
        out = {}
        for k, ph, side in (("c", 0, 0), ("r", .8, 1), ("l", 1.6, -1)):
            for i in range(4):
                fr = []
                for j in range(9):
                    a = 2 * math.pi * (j / 8) - i * .8 - ph
                    fr.append((n * j / 8 * T, (-(lift[i] + wave * (.5 + .3 * i) * math.sin(a)), 0, side * flare * (1 if i == 0 else .35) + 1.6 * math.cos(a))))
                out[f"cloak_{k}{i + 1}"] = {"r": fr}
        fr = [(n * 2 * j / 8 * T, (0, 0, 4 * math.sin(2 * math.pi * j / 8))) for j in range(9)]
        out["halo"] = {"r": fr}
        for s in range(5):
            out[f"shard{s + 1}"] = {"p": [(n * 2 * j / 8 * T, (0, 0.9 * math.sin(2 * math.pi * j / 8 + s * 1.3), 0)) for j in range(9)]}
        for q, d in (("skirt_front", 1), ("skirt_back", -1)):
            out[q] = {"r": [(n * j / 8 * T, (d * (-lift[0] * .5 - 4 + wave * .5 * math.sin(2 * math.pi * j / 8)), 0, 0)) for j in range(9)]}
        L = n * 2 * T
        for b in out:   # everything repeats inside a loop twice as long
            for c, f in out[b].items():
                if f[-1][0] < L - 1e-6: out[b][c] = f + [(t + L / 2, v) for t, v in f[1:]]
        return anim(L, True, **out)
    A["cloak_calm"] = cloak(50, (4, 3, 4, 5), 4, 5)
    A["cloak_wild"] = cloak(14, (26, 12, 8, 4), 9, 9)
    return A
