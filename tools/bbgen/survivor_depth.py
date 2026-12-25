"""Gives the Zombie AU survivors real depth: they were authored as front silhouettes extruded into thin boards.

usage: python3 tools/bbgen/survivor_depth.py [name ...]     (default: all twelve; needs numpy and Pillow)

Shape  - head, hair, torso, coats and skirts become rounded volumes behind the same front outline; coats wrap round the
         legs; eyes, buttons, fringes and prints move with the surface they sit on.
Paint  - every face gets its own atlas area, then folds, hair strands, edges and soft shade are painted over the old colour.
Bones, animations, weapons and arms' positions are untouched. Runs once per model (surface_finish_manifest.json, "depth").
Rows below use the 32-unit author space of zombie_au_common.py: y 0 sole, 14 hip, 23 shoulder, 25-31 head; -z is the front.
"""
import base64, io, json, re, sys, uuid
import numpy as np
from PIL import Image
from bbgen import SHADE
from surface_finish import MANIFEST, MODELS, decode, digest, layout_digest

TEXELS = 5  # per model pixel on reshaped parts, the density of the normal cast
FACES = ("north", "south", "east", "west", "up", "down")
KIND = [(k, re.compile(p)) for k, p in (
    ("face", r"head_volume"), ("cap", r"hair_c(ap|rown)"), ("rear", r"rear_hair_mass"), ("long", r"long_hair"),
    ("swept", r"long_swept_lock"), ("front", r"long_side_lock|dark_hair_tip"),
    ("side", r"side_(hair|lock|curl)|wide_white_sidehair|sasha_back_curl"), ("spike", r"hair_spike"), ("curl", r"curl(_|$)"), ("mane", r"large_jagged_mane"),
    ("fringe", r"(pointed_|bloomie_heavy_|swept_eye_covering_)?fringe|sasha_swept_bang"),
    ("ear", r"wolf_ear|(tall_)?horn"), ("peak", r"officer_hat_brim"),
    ("hat", r"nurse_cap|officer_hat_crown|beret|beige_cap_dome|hood_fold"), ("strap", r"eye_patch_strap"),
    ("torso", r"torso"), ("neck", r"neck$"), ("ring", r"mint_scarf_collar|mint_shirt_waist|medical_waistband|waist_belt|belt$|shorts_hem|gold_neck_wrap"),
    ("poncho", r"broad_poncho"), ("skirt", r"ragged_skirt|skirt|dress"), ("bib", r"(medical_)?apron(_\d+)+$"),
    ("coat", r"coat_(tail|panel)|lab_coat"), ("boot", r"boot_[rl]$"), ("sole", r"boot_sole"))]
SOLID = {"face", "cap", "rear", "long", "swept", "front", "side", "spike", "curl", "mane", "ear", "peak", "hat", "torso", "ring", "poncho", "skirt", "bib", "coat", "boot"}
HAIR = {"cap", "rear", "long", "swept", "front", "side", "spike", "curl", "mane", "fringe", "ear"}
CLOTH = {"torso", "ring", "poncho", "skirt", "bib", "coat", "hat", "peak"}
SOFT_PRINT = re.compile(r"lapel|collar|scarf_(front|tail)|triangular_scarf|chest_wrap_|neckline|shoulder_panel|puff_sleeve")
LIMB = re.compile(r"(sleeve|forearm|trouser|lower_leg|hand)_[rl]$")


def G(r, p=2.6):
    """cross-section of a rounded body: 1 in the middle, small at the outline"""
    return max(.42, (1 - min(1, abs(r)) ** p) ** (1 / p))


def kind(name):
    return next((k for k, p in KIND if p.match(name)), None)


class Piece:
    """axis-aligned box in author units cut out of a source cube"""
    def __init__(s, src, lo, hi, k, **m):
        s.src, s.lo, s.hi, s.k, s.m = src, list(lo), list(hi), k, m


def cuts(a, b, w, steps=(.56, .8, .93)):
    """x intervals of [a, b] cut where the rounded section of half width w steps back"""
    xs = sorted({a, b, *[s * f * w for f in steps for s in (-1, 1) if a + .12 < s * f * w < b - .12]})
    return list(zip(xs, xs[1:]))


def level(x, w, steps=(.56, .8, .93)):
    """depth factor of the step x lies on: the same for every row, whatever its own outline"""
    e = [0, *steps, 1]; q = abs(x) / w; i = max(j for j in range(len(steps) + 1) if q >= e[j] - 1e-6)
    return G(0 if i == 0 else (e[i] + e[i + 1]) / 2)


def stack(pieces):
    """rows with the same section become one tall box: no ribs on the cloth, fewer cubes"""
    out, last = [], {}
    for p in sorted(pieces, key=lambda p: p.lo[1]):
        key = tuple(round(v, 2) for v in (p.lo[0], p.hi[0], p.lo[2], p.hi[2])) + (frozenset(p.m["edge"] - {"y0"}), p.m.get("inside"))
        q = last.get(key)
        if q and abs(p.lo[1] - q.hi[1]) < .03: q.hi[1] = p.hi[1]
        else: last[key] = p; out.append(p)
    return out


def merge_rows(cubes, u):
    """pairs of neighbouring one-piece rows of a drawn outline become one row: fewer cubes, a calmer edge"""
    rows, out = {}, []
    for e in cubes:
        rows.setdefault((round(e["from"][1] / u, 2)), []).append(e)
    ys = sorted(rows); i = 0
    while i < len(ys):
        a = rows[ys[i]]
        b = rows[ys[i + 1]] if i + 1 < len(ys) else []
        if len(a) == len(b) == 1 and ys[i + 1] - ys[i] < .5 and all(abs(a[0][s][0] - b[0][s][0]) < .75 * u for s in ("from", "to")):
            lo, hi = a[0], b[0]
            out.append((lo, [(lo["from"][0] + hi["from"][0]) / 2 / u, lo["from"][1] / u, lo["from"][2] / u],
                        [(lo["to"][0] + hi["to"][0]) / 2 / u, hi["to"][1] / u, hi["to"][2] / u]))
            i += 2
        else:
            out += [(e, [v / u for v in e["from"]], [v / u for v in e["to"]]) for e in a]
            i += 1
    return out


def shape(k, e, lo, hi, ctx):
    """pieces for one solid row; ctx: outline half width of the group (W), bottom and top of the group (y0, y1)"""
    (x0, y0, z0), (x1, y1, z1), y = lo, hi, (lo[1] + hi[1]) / 2
    W, P = ctx["W"], []; mid = lambda a, b: (a + b) / 2
    dome = lambda y: 1 if y < 29.4 else max(.55, (1 - ((min(y, 31.9) - 29.4) / 3.2) ** 2) ** .5)
    def hull(x, y, w):
        g = G(x / w) * dome(round(y / .8) * .8); return .3 - 2.6 * g, .3 + 3.0 * g
    def add(xa, xb, ya, yb, f, b, **m):
        if k == "cap" and mid(ya, yb) > ctx["hat"]:
            q = min([h for a, b2, h in ctx["hats"] if a < yb and b2 > ya], default=0) - .2; xa, xb = max(xa, -q), min(xb, q)
        if k in HAIR and mid(ya, yb) > ctx["hat"]: f, b = .3 + (f - .3) * .84, .3 + (b - .3) * .84  # tucked under the hat
        if xb - xa > .02 and b - f > .05:
            P.append(Piece(e, (xa, ya, f), (xb, yb, b), k, W=W, y0=ctx["y0"], y1=ctx["y1"], x0=x0, x1=x1, **m))
    below = lambda y: max([w for q, w in ctx["under"].items() if y - 2.6 < q < y + .3], default=0)  # skirt under an apron or belt
    if k == "face":
        w = x1; v = min(1, w / 2.1)
        for a, b in cuts(x0, x1, 2.5, (.7, .88)): g = G(mid(a, b) / 2.5); add(a, b, y0, y1, .25 - 2.25 * (.62 + .38 * v) * g, .25 + 2.25 * (.7 + .3 * v) * g)
    elif k in ("cap", "rear"):
        n = 4 if k == "rear" else 3
        for j in range(n):
            ya, yb = y0 + (y1 - y0) * j / n, y0 + (y1 - y0) * (j + 1) / n
            s = 1 if k == "rear" else (1, .98, .88)[j]
            for a, b in cuts(x0 * s, x1 * s, x1 * s + .25):
                f, r = hull(mid(a, b), mid(ya, yb), x1 + .45)
                if k == "rear": f, r = .8, r * (.88 if j == 0 else 1)
                add(a, b, ya, yb, f + .22 if k == "cap" else f, r)
        if k == "cap" and y0 < 28.5 and not ctx["long"]:  # short cuts had a bare nape
            for j, (h, v) in enumerate(((2.0, .6), (2.5, .76), (2.55, .88), (2.55, .96))):
                for a, b in cuts(-h, h, h + .15): add(a, b, 25 + j * .81, 25.81 + j * .81, 1.0, hull(mid(a, b), 27, 3.1)[1] * v)
    elif k == "long":
        for j in range(6):
            ya, yb = y0 + (y1 - y0) * j / 6, y0 + (y1 - y0) * (j + 1) / 6; c = mid(ya, yb)
            for a, b in cuts(x0, x1, x1 + .2):
                r = hull(mid(a, b), c, x1 + .4)[1]
                add(a, b, ya, yb, .7 if c > 25 else 1.1, r if c > 26 else 1.7 + (r - 1.7) * (.8 + .2 * (c - y0) / (26 - y0)))
    elif k == "swept":
        t = (y - ctx["y0"]) / (ctx["y1"] - ctx["y0"])
        add(x0, x1, y0, y1, 1.2, 2.2 + 1.0 * min(1, t * 1.6))
    elif k in ("side", "front", "spike"):
        w = W + .25; q = 26 - (int((26 - y) / 1.4) + .5) * 1.4 if y < 26 else y; tip = min(1, max(0, (q - ctx["y0"]) / max(.1, 26 - ctx["y0"])))
        for a, b in cuts(x0, x1, w, (.62, .8, .93)) if x1 - x0 > .5 else [(x0, x1)]:
            c = mid(a, b); f, r = hull(3.6 * round(c / .45) * .125, y, w)
            if k == "spike": f, r = .3 + (f - .3) * .66, .3 + (r - .3) * .8
            elif k == "front": f, r = f + .2 + (z0 + 1.35), 1.6 + (z0 + 1.35)
            else: f = max(f, .2) if abs(c) < 2.35 and 25.3 < y < 30.2 else f + .45
            if y < 26: f, r = .5 + (f - .5) * (.5 + .5 * tip), .5 + (r - .5) * (.45 + .55 * tip)
            add(a, b, y0, y1, f, r)
    elif k == "curl":
        v = max(.35, 1 - ((y - 29.3) / 3.9) ** 2) ** .5
        for a, b in cuts(x0, x1, 4.6):
            c = mid(a, b); g = G(c / 4.7) * v
            add(a, b, y0, y1, .3 - 2.5 * g if y > 30.2 else .3 - 1.7 * g if abs(c) > 2.3 else .2, .3 + 3.1 * g)
    elif k == "mane":
        t = (y - ctx["y0"]) / (ctx["y1"] - ctx["y0"]); n = max(1, round((x1 - x0) / 1.1))
        for j in range(n):
            a, b = x0 + (x1 - x0) * j / n, x0 + (x1 - x0) * (j + 1) / n; c = abs(mid(a, b)) / W
            lock = .28 * np.sin(mid(a, b) * 2.9 + 1)  # overlapping locks instead of one flat curtain
            back = 4.5 - 2.6 * c ** 1.7 + lock - 1.5 * max(0, (y - 28.6) / 2.6) ** 2
            add(a, b, y0, y1, back - (2.5 - 1.3 * c) * (.6 + .4 * t), back - .5 * (1 - t))
    elif k == "fringe":
        c = mid(x0, x1); f = .3 - 2.88 * G(c / (W + .5), 3) * (.3 + .7 * dome(y)) + (z0 + 1.87)
        add(x0, x1, y0, y1, f, max(f + .55, .35 - 2.25 * G(c / 2.5) if abs(c) < 2.5 else -1.1))
    elif k == "ear":
        q = max(.55, min(1, (x1 - x0) / 1.3)); add(x0, x1, y0, y1, .3 + (z0 - .3) * 1.35 * q, .3 + (z1 - .3) * 1.35 * q)
    elif k in ("hat", "peak"):
        hood = e["name"].startswith("hood"); q = (1 if (y > 30) != hood else .9 if hood else .8) - .12 * (max(0, y - ctx["y0"]) / max(.3, ctx["y1"] - ctx["y0"])) ** 2
        for a, b in cuts(x0, x1, W + .1):
            g = max(G(mid(a, b) / (W + .2)), .98 * hood) * q
            add(a, b, y0, y1, .3 - (3.3 if k == "peak" else 2.55) * g + (z0 + 1.5) * .5 * (k == "hat"), .3 + 3.0 * g)
    elif k == "strap":
        for a, b in cuts(x0, x1, 2.5, (.7, .88)): g = G(mid(a, b) / 2.5); add(a, b, y0, y1, .25 - 2.42 * g, .25 + 2.4 * g)
    elif k == "torso":
        for ya, yb, f, r in ((15, 17.7, .95, .93), (17.7, 19.6, 1, .88), (19.6, 22.8, 1, 1.02), (22.8, 23.5, 1, .9)):
            for a, b in cuts(x0, x1, x1, (.62, .84)): g = G(mid(a, b) / x1) * (.75 if ctx["poncho"] else 1); add(a, b, ya, yb, .05 - 1.65 * f * g, .05 + 1.75 * r * g)
    elif k == "ring":
        f, r = z0 - .45, max(z1 + .55, .6)
        if below(y): f, r = min(f, -.67 * below(y) - .3), max(r, .67 * below(y) + .3)
        for a, b in cuts(x0, x1, x1): g = G(mid(a, b) / x1); add(a, b, y0, y1, .05 + (f - .05) * g, .05 + (r - .05) * g)
    elif k in ("poncho", "skirt", "bib"):
        w = max(ctx["band"](y), .1); d = max(2 if y < 20 else 0, .9 + .42 * w) if k == "poncho" else max(1.75, .64 * w) + .1
        if k == "bib" and ctx["under"]: w = max(w + .4, below(y)); d = max(1.75, .64 * w) + .5
        steps = (.3, .56, .78, .92) if k == "skirt" else (.56, .8, .93)
        for a, b in cuts(x0, x1, w, steps):
            c = mid(a, b); g = level(c, w, steps) if k != "bib" else G(c / (w + .5))
            if k == "skirt" and y > ctx["y1"] - 1.2: g *= .8  # gathered at the waist, so the belt stays outside when it swings
            if k == "skirt" and w > 3: g *= 1 + .05 * (-1) ** int(abs(c) / w * 5)  # pleats
            add(a, b, y0, y1, .1 - d * g, (.6 if z1 > 0 else .5 - d * g) if k == "bib" else .1 + d * g, w=w, d=d)
    elif k == "coat":
        s = 1 if x0 >= 0 else -1; i, o = sorted((abs(x0), abs(x1))); w = max(ctx["band"](y), .1); back = 1.95 + .5 * max(0, w - 2.35); front = 1.3 + .42 * max(0, w - 2.35)
        inner = min(w, 2.25); full = [0, inner, *[v for v in (.8 * w, .92 * w) if v > inner + .1], w]; edges = [i, *[v for v in full[1:-1] if i + .1 < v < o - .1], o]
        for a, b in zip(edges, edges[1:]):
            c = next((mid(v, n) for v, n in zip(full, full[1:]) if v - .11 <= a and b <= n + .11), mid(a, b)); r = .1 + back * G(c / (w + .15))
            f = min(r - .5, 1.25 + .25 * max(0, w - 2.35)) if b <= inner + .01 else .1 - front * G((c - 1.2) / (w - 1.1), 3)
            add(*sorted((a * s, b * s)), y0, y1, f, r, inside=b <= inner + .01, w=w, d=back)
    elif k == "boot":
        h = min(1.6, .5 * (y1 - y0)); add(x0, x1, y0, y0 + h, -1.95, 1.05); add(x0 + .06, x1 - .06, y0 + h, y1, -.98, 1.0)
        add(x0 + .06, x1 - .06, y0 + h, y0 + h + .45, -1.45, -.98)
    elif k == "sole": add(x0, x1, y0, y1, -2.05, 1.12)
    elif k == "neck":
        if ctx["poncho"]: add(x0, x1, y0, 24.4, -.65, .8, under=True); y0 = 24.4
        add(x0, x1, y0, y1, -.65, .8)
    return P


def noise(v, seed):
    """smooth 1-D value noise in [-1, 1]"""
    i = np.floor(v).astype(int); t = v - i; t = t * t * (3 - 2 * t)
    h = lambda n: (np.sin((n + seed) * 127.1) * 43758.5453) % 1
    return (h(i) * (1 - t) + h(i + 1) * t) * 2 - 1


def paint(rgb, X, Y, Z, face, p, seed):
    """rgb float array of one face, X/Y/Z author position of every texel"""
    k, m = p.k, p.m; lum = rgb.mean(); dark = lum < 75
    mul, plus = np.ones(X.shape), np.zeros(X.shape); W = max(.5, m.get("W", 2.5)); r = np.abs(X) / W
    ang = np.arctan2(X, np.where(Z < .2, .2 - Z, Z - .2) + .8)
    if "w" in m: ang = np.arctan2(np.clip(X / np.interp(Y, *zip(*m["wy"])), -1, 1), (.1 - Z) / m["d"])
    if k not in ("limb", "boot", "sole", "print") and face not in ("up", "down"):  # shade by the round form, not by the step's own side
        c = np.cos(ang if "w" in m else np.arctan2(X, .2 - Z)); rgb = rgb / SHADE[face] * (.88 + .12 * np.maximum(0, c) - .10 * np.maximum(0, -c))[..., None]
    if face == "down" and p.lo[1] > m.get("y0", -99) + .05 and k not in ("limb", "boot"): mul = mul * 1.35  # the underside of a step, not of the garment
    if face == "up" and p.hi[1] < m.get("y1", 99) - .05 and k not in ("limb", "boot"): mul = mul * .56  # top light would draw a line along every step
    t = np.clip((m.get("y1", 1) - Y) / max(.1, m.get("y1", 1) - m.get("y0", 0)), 0, 1)
    if k in HAIR:
        s = noise(ang * 13 + .5 * np.sin(Y * .6), seed) * .6 + noise(ang * 31 + .3 * np.sin(Y * 1.1), seed + 9) * .4
        shine = np.exp(-((Y - 29.5 - .5 * s) / .55) ** 2) if k != "mane" else np.exp(-((Y - 28 + 3 * r) / 1.4) ** 2)
        mul *= 1 + .13 * s + .10 * shine - .20 * t * (k != "cap") - .10 * r ** 3
        plus += dark * (9 * s + 16 * np.maximum(0, s - .45) / .55 + 15 * shine * (.6 + .4 * s))
    elif k in CLOTH:
        flow = k in ("skirt", "coat", "poncho", "bib"); n = 6 if flow else 4
        q = ang * n / 1.57 + .35 * np.sin(Y * .35 + seed); d = np.abs(q - np.round(q)); amp = (.07 + .20 * t) if flow else .05 + .06 * (Y < 18)
        mul *= 1 - amp * np.exp(-(d / .13) ** 2) + .35 * amp * np.exp(-((d - .24) / .10) ** 2)
        mul *= 1.03 - (.15 if flow else .05) * t - .12 * r ** 3
        plus += dark * (6 * np.exp(-((d - .24) / .12) ** 2) + 7 * (1 - r) * (face == "north"))
        if k == "torso":
            mul *= 1 - .20 * np.clip((Y - 22.5) / 1, 0, 1) * (r < .75) - .10 * ((r > .8) & (Y > 18))
        if m.get("inside") and face == "north": mul *= .66
    elif k == "face":
        mul *= 1 - .10 * np.clip(r * W / 2.5 - .6, 0, 1) / .4 - .07 * np.clip((26 - Y) / 1, 0, 1)
        if face == "north": mul *= 1 - .13 * np.clip((Y - 28.7) / .8, 0, 1)
    elif k in ("limb", "boot", "neck", "sole"):
        (ax, ay, az), (bx, by, bz) = p.lo, p.hi
        a = 2 * np.abs(((X - ax) / (bx - ax) if face in ("north", "south", "up", "down") else (Z - az) / (bz - az)) - .5); v = (Y - ay) / (by - ay)
        mul *= 1.02 - .17 * a ** 2.5
        if k == "limb":
            w = v * 4 + .5 * np.sin(a * 3 + seed); d = np.abs(w - np.round(w)); mul *= 1 - .04 * np.exp(-(d / .13) ** 2) * ((v < .26) | (v > .78))
            plus += dark * (8 * (1 - a) + 5 * np.exp(-((d - .3) / .12) ** 2) * ((v < .26) | (v > .78)))
        if k == "neck": mul *= .84
        if k == "boot": plus += dark * (12 * (1 - a) * (v > .55) + 9 * (face == "up"))
    out = rgb * mul[..., None] + plus[..., None] * np.array([.85, 1.05, 1.0])
    edge = m.get("edge", ())
    if face in ("north", "south"):  # drawn contour along the outline of hair and garments
        L = np.zeros(X.shape, bool)
        if "x0" in edge: L |= X < X.min() + 1e-6
        if "x1" in edge: L |= X > X.max() - 1e-6
        if "y0" in edge: L |= Y < Y.min() + 1e-6
        if X.shape[1] > 2 and X.shape[0] > (0 if k in SOLID else 2): out = np.where(L[..., None], out + 15 if dark else out * .74, out)
    return np.clip(out, 0, 255)


def positions(face, lo, hi, w, h):
    """texel centres of a w x h face in author space (same orientation as FaceUv.java)"""
    U, V = np.meshgrid((np.arange(w) + .5) / w, (np.arange(h) + .5) / h)
    at = lambda i, f: lo[i] + (hi[i] - lo[i]) * f
    one = np.ones(U.shape)
    if face == "north": return at(0, 1 - U), at(1, 1 - V), lo[2] * one
    if face == "south": return at(0, U), at(1, 1 - V), hi[2] * one
    if face == "east": return hi[0] * one, at(1, 1 - V), at(2, 1 - U)
    if face == "west": return lo[0] * one, at(1, 1 - V), at(2, U)
    return (at(0, 1 - U), hi[1] * one, at(2, 1 - V)) if face == "up" else (at(0, 1 - U), lo[1] * one, at(2, V))


def source_uv(face, X, Y, Z, e, lo, hi, u):
    """the same place on the source cube, as fractional texture coordinates"""
    a, b = [v / u for v in e["from"]], [v / u for v in e["to"]]
    fx, fy = (np.clip((q - a[i]) / (b[i] - a[i]), 0, .999) for i, q in ((0, X), (1, Y)))
    fz = np.clip((Z - lo[2]) / max(1e-6, hi[2] - lo[2]), 0, .999)
    s, t = {"north": (.999 - fx, .999 - fy), "south": (fx, .999 - fy), "east": (.999 - fz, .999 - fy), "west": (fz, .999 - fy),
            "up": (.999 - fx, .999 - fz), "down": (.999 - fx, fz)}[face]
    q = e["faces"][face]["uv"]
    return q[0] + (q[2] - q[0]) * s, q[1] + (q[3] - q[1]) * t


def front_of(pieces, x, y, old, z, box=None):
    """front surface under a print: the nearest solid it was resting on"""
    best = None
    for p in pieces:
        was = p.src["from"][2] / p.m["u"]; a, b = p.lo, p.hi
        over = box and a[0] < box[2] and box[0] < b[0] and a[1] < box[3] and box[1] < b[1]
        if (over or a[0] - .02 <= x <= b[0] + .02 and a[1] - .02 <= y <= b[1] + .02) and -.06 <= was - z <= 1.35:
            v = was if old else a[2]; best = v if best is None else min(best, v)
    return best


def rebuild(model):
    bones, parent = {}, {}
    def walk(nodes, bone):
        for n in nodes:
            if isinstance(n, str): parent[n] = bone
            else: bones[n["name"]] = n; walk(n["children"], n["name"])
    walk(model["outliner"], None)
    u = bones["head"]["origin"][1] / 26
    groups, rest = {}, []
    for e in model["elements"]:
        k = kind(e["name"]); bone = parent[e["uuid"]]
        if re.match(r"coat_seam", e["name"]): continue  # painted folds replace the ruler-straight ribs
        if k and not any(e["rotation"]) and not bone.startswith(("weapon", "chain", "fore", "hand")): groups.setdefault((bone, k, re.sub(r"(_\d+)+$", "", e["name"])), []).append(e)
        else: rest.append(e)
    has_long = any(k == "long" for _, k, _ in groups)
    hat = min([e["from"][1] / u for (_, k, _), es in groups.items() if k in ("hat", "peak") for e in es], default=99); hat = max(hat, 30) + .1
    hats = [(e["from"][1] / u, e["to"][1] / u, min(-e["from"][0], e["to"][0]) / u) for (_, k, _), es in groups.items() if k == "hat" for e in es]
    under = {round((e["from"][1] + e["to"][1]) / 2 / u, 1): abs(e["to"][0]) / u for (_, k, _), es in groups.items() if k == "skirt" for e in es}
    pieces = []
    for (bone, k, _), es in groups.items():
        rows = merge_rows(es, u) if k in ("skirt", "coat", "poncho", "mane", "side", "swept", "hat") else [(e, [v / u for v in e["from"]], [v / u for v in e["to"]]) for e in es]
        lo, hi = [min(r[1][i] for r in rows) for i in range(3)], [max(r[2][i] for r in rows) for i in range(3)]
        width = {}
        for _, a, b in rows: q = round((a[1] + b[1]) / 2, 1); width[q] = max(width.get(q, 0), abs(a[0]), abs(b[0]))
        n = max(1, round((hi[1] - lo[1]) / 2.4)); at = lambda y: min(n - 1, int((y - lo[1]) / (hi[1] - lo[1]) * n))
        band = lambda y, width=width, at=at: max(v for q, v in width.items() if at(q) == at(y)) if any(at(q) == at(y) for q in width) else max(width.values())
        ctx = {"band": band, "W": max(3.6 if k in ("side", "fringe", "front") else 0, abs(lo[0]), abs(hi[0])), "y0": lo[1], "y1": hi[1], "long": has_long, "row": width, "poncho": any(q == "poncho" for _, q, _ in groups), "hat": hat, "hats": hats, "under": under}
        group = []
        for e, a, b in rows:
            made = shape(k, e, a, b, ctx)
            below = lambda x: any(r[1][0] <= x <= r[2][0] and r[1][1] < a[1] - .05 and r[2][1] > a[1] - .3 for r in rows)
            for p in made:
                p.m.update(u=u, bone=bone); edge = set()
                if k in HAIR | {"coat", "skirt", "poncho", "bib"} and k not in ("cap", "rear", "curl"):
                    if abs(p.lo[0] - a[0]) < .03: edge.add("x0")
                    if abs(p.hi[0] - b[0]) < .03: edge.add("x1")
                    if p.lo[1] <= a[1] + .03 and not below((p.lo[0] + p.hi[0]) / 2): edge.add("y0")
                p.m["edge"] = edge
                p.m["wy"] = sorted(width.items())
            group += made
        pieces += stack(group) if k in SOLID else group
        if k in ("side", "spike") and lo[1] < 27 and hi[1] > 29 and min(abs(lo[0]), abs(hi[0])) < 2.6 and max(abs(lo[0]), abs(hi[0])) > 2.8:
            a, b = (2.44, 2.8) if hi[0] > 0 else (-2.8, -2.44)  # lining, so the scalp never shows between spikes
            pieces.append(Piece(rows[0][0], (a, 26, -1.05), (b, min(30.3, hat), 2.3), k, W=ctx["W"], y0=lo[1], y1=hi[1], u=u, bone=bone))
    solid = [p for p in pieces if p.k in SOLID]
    by = {}
    for p in solid: by.setdefault(p.m["bone"].split("_")[0] if p.m["bone"][:3] in ("leg", "shi", "foo", "arm") else "top", []).append(p)
    prints, hem = [], {}
    placed = [(p.lo[0], p.lo[1], p.hi[0], p.hi[1], p.lo[2] - p.src["from"][2] / u, "head", p.src["from"][2] / u) for p in pieces if p.k == "fringe"]
    for e in rest: q = re.sub(r"(_\d+)+$", "", e["name"]); a, b = hem.get(q, (1e9, 0)); hem[q] = min(a, e["from"][1]), max(b, e["to"][1])
    for e in sorted(rest, key=lambda e: -e["from"][2]):  # back to front
        bone = parent[e["uuid"]]; lo, hi = [v / u for v in e["from"]], [v / u for v in e["to"]]; o = [v / u for v in e["origin"]]; rot = e["rotation"]
        limb = LIMB.match(e["name"])
        if bone.startswith(("weapon", "chain", "fore", "hand", "arm")):
            cloth = next((p.src for p in pieces if p.k == "poncho"), None)
            if cloth and e["name"].startswith("sleeve"):  # the poncho also covers the shoulder of a raised arm
                cap = {**e, "name": "shoulder_cap" + e["name"][6:], "faces": cloth["faces"]}
                prints.append((cap, [v - .14 for v in lo], [hi[0] + .14, lo[1] + 1.7, hi[2] + .14], o, rot, None))
            if e["name"].startswith("puff_sleeve"): lo[2] *= 1.3; hi[2] *= 1.3
            if re.match(r"gold_authority_badge|badge_ink", e["name"]): lo[2] += .62; hi[2] += .62  # hovered in front of the sleeve
            prints.append((e, lo, hi, o, rot, limb)); continue
        if bone.startswith(("leg", "shin", "foot")):
            pool = by.get("foot", []) if bone.startswith("foot") else []
            f = front_of(pool, (lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, True, lo[2])
            if f is not None: d = front_of(pool, (lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, False, lo[2]) - f; lo[2] += d; hi[2] += d; o[2] += d
            else:
                for v in (lo, hi, o): v[2] *= 1.2
            prints.append((e, lo, hi, o, rot, limb)); continue
        if re.match(r"coat_scar|scar_stitch", e["name"]) and bone.startswith("coat"):
            d = .95 if lo[0] > 0 else -.95
            for v in (lo, hi, o): v[0] += d
        # long prints are cut so that every part lies on the surface behind it
        axis = 0 if hi[0] - lo[0] >= hi[1] - lo[1] else 1; size = hi[axis] - lo[axis]
        n = max(1, round(size / .55)) if any(rot) and size > 1.2 else 1
        parts = [(lo[axis] + size * j / n, lo[axis] + size * (j + 1) / n) for j in range(n)]
        head = (lo[1] + hi[1]) / 2 > 25  # overlapping layers break at the same steps, so they keep their order
        if not any(rot) and (not head or hi[0] - lo[0] > 1.45): axis, parts = 0, cuts(lo[0], hi[0], 2.5 if head else 2.4, (.7, .88) if head else (.62, .84))
        for a, b in parts:
            l, h = list(lo), list(hi); l[axis], h[axis] = a, b
            c = turn([(l[i] + h[i]) / 2 for i in range(3)], o, rot)
            pool = by.get("top", []); f = front_of(pool, c[0], c[1], True, l[2])
            q = [turn((x, y, l[2]), o, rot) for x in (l[0], h[0]) for y in (l[1], h[1])]
            box = [min(v[0] for v in q) + .04, min(v[1] for v in q) + .04, max(v[0] for v in q) - .04, max(v[1] for v in q) - .04]
            g = front_of(pool, c[0], c[1], False, l[2], box) if f is not None else None
            if g is None or c[2] > .3 or bone in ("tail", "wing_r", "wing_l"):
                f, w = (-1.5, 3.4) if head else (-1.1, 3.0)
                g = f if c[2] > -.75 else (.3 - 2.3 * G(c[0] / w) if head else .05 - 1.65 * G(c[0] / w))
            d = g - f
            if c[2] <= .3:  # a print lying on another print moves at least as far
                d = min([d] + [v[4] for v in placed if v[5] == bone and l[2] < v[6] and v[0] < box[2] and box[0] < v[2] and v[1] < box[3] and box[1] < v[3]])
                placed.append((*box, d, bone, l[2]))
            l[2] += d; h[2] += d; prints.append((e, l, h, [o[0], o[1], o[2] + d], rot, None))
    outer = next((p.src for p in pieces if p.k == "poncho"), None)
    for p in pieces:
        if outer and (p.k == "torso" or p.m.get("under")): p.src = {**outer, "name": p.src["name"]}  # same cloth inside: a bending chest cannot show through as a pale patch
    return u, parent, bones, pieces, prints, hem


def turn(p, o, r):
    from connectivity import about
    return about(tuple(p), o, r)


def deepen(name):
    path = MODELS / (name + ".bbmodel"); model = json.loads(path.read_text(encoding="utf-8")); before = len(model["elements"])
    base, glow = (np.asarray(decode(t["source"])).astype(float) for t in model["textures"][:2])
    u, parent, bones, pieces, prints, hem = rebuild(model); seed = sum(map(ord, name)) % 97
    jobs, elements, kids = [], [], {}
    def emit(e, lo, hi, o, rot, p, bone):
        i = len(elements); fresh = {"faces": {}, "from": [round(v * u, 4) for v in lo], "to": [round(v * u, 4) for v in hi],
            "origin": [round(v * u, 4) for v in o], "rotation": rot, "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, f"{name}/{i}"))}
        el = {**e, **fresh}; elements.append(el); kids.setdefault(bone, []).append(el["uuid"])
        for face in FACES:
            q = e["faces"][face]["uv"]; size = [(b - a) * u for a, b in zip(lo, hi)]
            native = [max(1, round(abs(q[2] - q[0]))), max(1, round(abs(q[3] - q[1])))]
            if p: a, b = {"n": (0, 1), "s": (0, 1), "e": (2, 1), "w": (2, 1), "u": (0, 2), "d": (0, 2)}[face[0]]; native = [max(1, round(size[a] * TEXELS)), max(1, round(size[b] * TEXELS))]
            X, Y, Z = positions(face, lo, hi, *native); sx, sy = source_uv(face, X, Y, Z, e, lo, hi, u)
            ix, iy = sx.astype(int), sy.astype(int); c, g = base[iy, ix].copy(), glow[iy, ix].copy()
            if p and not g[..., :3].any(): c[..., :3] = paint(c[..., :3], X, Y, Z, face, p, seed)
            jobs.append((c, g, el, face))
    for p in pieces:  # neighbours overlap a little: no light through the joints
        if len({q > 0 for q in (p.lo[0], p.hi[0])}) == 1: i = p.lo if p.lo[0] > 0 else p.hi; i[0] -= .05 if i is p.lo else -.05
        if p.lo[1] > p.m["y0"] + .05: p.lo[1] -= .03
        emit(p.src, p.lo, p.hi, [(a + b) / 2 for a, b in zip(p.lo, p.hi)], [0, 0, 0], p, p.m["bone"])
    for e, lo, hi, o, rot, limb in prints:
        a, b = hem.get(re.sub(r"(_\d+)+$", "", e["name"]), (0, 0))
        p = Piece(e, lo, hi, "limb" if limb else "print", W=3, y0=a / u, y1=b / u, edge={"y0"} if e["from"][1] == a else ()) if limb or SOFT_PRINT.match(e["name"]) else None
        emit(e, lo, hi, o, rot, p, parent[e["uuid"]])
    size = model["resolution"]["width"]; A, B = np.zeros((size, size, 4), np.uint8), np.zeros((size, size, 4), np.uint8); x = y = row = 0
    for c, g, el, face in sorted(jobs, key=lambda j: (-j[0].shape[0], -j[0].shape[1])):
        h, w = c.shape[:2]
        if x + w + 1 > size: x, y, row = 0, y + row + 1, 0
        if y + h > size: raise RuntimeError(name + ": atlas full")
        A[y:y + h, x:x + w] = c.round(); B[y:y + h, x:x + w] = g; el["faces"][face] = {"uv": [x, y, x + w, y + h], "texture": 0}; x += w + 1; row = max(row, h)
    for bone, n in bones.items(): n["children"] = kids.get(bone, []) + [c for c in n["children"] if not isinstance(c, str)]
    model["elements"] = elements
    for t, im in zip(model["textures"], (A, B)):
        buf = io.BytesIO(); Image.fromarray(im).save(buf, "PNG", optimize=True); t["source"] = "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode()
    path.write_text(json.dumps(model, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    print(name, before, "->", len(elements), "cubes, atlas rows", y + row, flush=True)
    return model


if __name__ == "__main__":
    manifest = json.loads(MANIFEST.read_text())
    for name in sys.argv[1:] or sorted(p.stem for p in MODELS.glob("survivor_*.bbmodel")):
        entry = manifest["models"].setdefault(name, {})
        if entry.get("depth"): print(name, "already has depth"); continue
        model = deepen(name)
        entry.update(depth=1, finished_texture_sha256=digest(model["textures"][0]["source"]), layout_sha256=layout_digest(model))
    MANIFEST.write_text(json.dumps(manifest, indent=2) + "\n")
