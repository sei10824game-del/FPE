"""Build the nine Paperblight rigs from the pre-volume native files (2f975e0).

python tools/bbgen/paper_volumes.py [--source path/to/baseline/bbmodels]
Requires numpy and Pillow. Run after polish_paperblight and surface_finish.
Only the two locomotion loops are re-keyed. All moving pivots stay in place.
"""

import argparse
import base64
import io
import itertools
import json
import math
import re
import uuid
from pathlib import Path

import numpy as np
from paper_steps import animate
from PIL import Image
from surface_finish import MANIFEST, MODELS, decode, digest, layout_digest
from zombie_au_depth import noise, positions, source_uv

CAST = (
    'paperblight',
    'paperblight_phase2',
    'paperblight_phase3',
    'host_lana',
    'host_edward',
    'host_oliver',
    'host_thavel',
    'host_zip',
    'paperblight_claire',
)
# Most of the extra volume goes behind the face. The eyes, fringe, mouth
# and lettering share a single offset per model to preserve their layering.
# front shift, rear extension, torso shift, torso extension (model pixels)
PROFILES = dict(
    zip(
        CAST,
        [
            (0.32, 0.9, 0.27, 0.54),
            (0.52, 1.47, 0.44, 0.9),
            (0.7, 1.97, 0.58, 1.18),
            (0, 0, 0.53, 0.86),
            (0.46, 1.18, 0.62, 1.03),
            (0.48, 1.22, 0.4, 0.69),
            (0.66, 2.26, 0.46, 0.88),
            (0.56, 2.1, 0.48, 0.98),
            (0.55, 1.84, 0.31, 0.49),
        ],
    )
)
COATS = re.compile(
    'blouse$|waistcoat|pale_blouse|pale_jacket|black_shirt|tapered_jumpsuit|white_tunic_volume|ragged_skirt'
)
HEADS = re.compile(
    'head_volume|face$|skull$|haunted_face|crown$|hair_crown|bob_hair_crown|half_crown|goggle_strap'
)
RINGS = re.compile(
    'hip$|jumpsuit_hips|waist_band|waistband|pelvis_trousers|shirt_hem|white_shorts_hip|shorts_waist'
)
STRANDS = re.compile(
    'nape|.*lock_|fringe_[rl]|fanned_bob|central_bang|side_bang|split_hair|white_hair|hair_spike|spiky_hair|black_fringe|long_white_sideways_fringe|bob_hair_back'
)
LIMBS = re.compile(
    'sleeve|short_sleeve|puff_sleeve|calf_solid|thigh_solid|trouser_|sock_|short_pant|long_white_calf|pale_thigh|boot_|black_boot|tall_boot|long_forearm|long_purple|upper_arm|white_upper|radius_|upper_'
)
WINGS = re.compile('white_wing|smooth_membrane|purple_bat_wing')
INK = re.compile(
    'face_bar|.*eye|.*goggle|.*doodle|.*button|.*equation|.*socket|haunted_face|open_monster|red_throat|maw_tooth'
)


def groups(nodes):
    for node in nodes:
        if isinstance(node, dict):
            yield node
            yield from groups(node['children'])


def edward_layers(elements):
    """Fill the opening behind the jaw and sculpt the silhouette behind the goggles."""
    src = {e['name']: e for e in elements}

    def box(template, label, bone, lo, hi, material):
        e = src[template]
        el = {
            **e,
            'name': label,
            'from': lo,
            'to': hi,
            'origin': [(a + b) / 2 for a, b in zip(lo, hi)],
            'uuid': str(uuid.uuid5(uuid.UUID(e['uuid']), label)),
        }
        return el, bone, lo, hi, material, (5.4, 25, 42)

    yield box('pale_jacket_39_0', 'neck', 'chest', [-0.92, 29, -0.92], [0.92, 31.85, 0.92], 'skin')
    # One continuous mass behind the swept tufts, tapering at the neck.
    for j in range(21):
        t = (j + 0.5) / 21
        y = 27.6 + j * 0.55
        w = 1.4 + 2.28 * math.sin(math.pi * t) ** 0.62
        z = 2.7 + 1.65 * math.sin(math.pi * t) ** 0.68
        yield box('spiky_hair_0_0_0', f'layered_nape_{j}', 'hair', [-w, y, 0.91], [w, y + 0.57, z], 'hair')
    for side in (-1, 1):
        for j in range(10):
            t = (j + 0.5) / 10
            x, y, r = side * (1.26 - 0.3 * t * t), 36.79 + j * 0.256, 0.45 * (1 - t) + 0.066
            yield box(
                'tie_8_0',
                f'horn_{side}_{j}',
                'head',
                [x - r, y, -2.37 + 0.87 * t],
                [x + r, y + 0.27, -0.61 + 0.65 * t],
                'limb',
            )


def shaped(model, name):
    """Yield (source, owner, local bounds, material, full panel width/height info)."""
    front, back, chest, rear = PROFILES[name]
    if name == 'host_edward':
        yield from edward_layers(model['elements'])
    owner = {
        child: b['name']
        for b in groups(model['outliner'])
        for child in b['children']
        if isinstance(child, str)
    }
    limits = {}
    for e in model['elements']:
        k = re.sub(r'(_\d+)+$', '', e['name'])
        lo, hi = e['from'], e['to']
        box = limits.setdefault(k, [0, hi[1], lo[1]])
        box[:] = max(box[0], -lo[0], hi[0]), min(box[1], lo[1]), max(box[2], hi[1])
    for e in model['elements']:
        n = e['name']
        bone = owner[e['uuid']]
        lo, hi = list(e['from']), list(e['to'])
        w, y0, y1 = info = limits[re.sub(r'(_\d+)+$', '', n)]
        y = (lo[1] + hi[1]) / 2
        mat = None
        # A single rod on the thigh used to keep going straight through
        # Thavel's bent knee, leaving the shoe floating beyond its end.
        if name == 'host_thavel' and n in ('leg_r', 'leg_l'):
            knee = next(b for b in groups(model['outliner']) if b['name'] == 'shin_' + n[-1])
            joint = 2 * e['origin'][1] - knee['origin'][1]
            yield e, bone, lo, [hi[0], joint + 0.3, hi[2]], 'limb', info
            yield e, knee['name'], [lo[0], joint - 0.3, lo[2]], hi, 'limb', info
            continue
        if name == 'host_thavel' and n == 'headband_B':
            hi[2] = 0.23  # a spine behind the letter joins the spiral to the band
        if name == 'host_thavel' and n in ('headband_A', 'headband_C'):
            # Positive Blockbench X is the viewer's left. Move the cards without flipping the glyphs.
            lo[0], hi[0] = -hi[0], -lo[0]
            e = {**e, 'origin': [-e['origin'][0], *e['origin'][1:]], 'rotation': [0, 0, -e['rotation'][2]]}
        if HEADS.match(n) or COATS.match(n) or RINGS.match(n):
            head = bool(HEADS.match(n))
            mat = 'hair' if 'crown' in n else 'skin' if head else 'cloth'
            f, b = (front, back) if head else (chest, rear)
            if n.startswith('head_volume'):
                # taper below the cheeks, not behind the eye plate
                b *= 0.55 + 0.45 * math.sin(math.pi * (y - y0) / (y1 - y0)) ** 0.6
            if n.startswith('ragged_skirt'):
                mat = 'pleat'
                t = (y1 - y) / (y1 - y0)
                w = 2.58 + 7.3 * t
                # Bell section: leave space at knee height for the leading foot.
                f, b = 0.91 + 3.28 * t + 1.38 * math.sin(math.pi * t), 0.28 + 2.36 * t
            if n.startswith('white_tunic_volume'):
                f, b = chest + 0.62 * (1 - (y - y0) / (y1 - y0)), rear + 0.75
                w = max(abs(lo[0]), abs(hi[0]))
            if n.startswith('half_crown'):
                w = 3.36
            steps = (0.55, 0.82) if hi[1] - lo[1] < 1 else (0.53, 0.78, 0.92)
            cuts = sorted(
                [lo[0], hi[0]]
                + [w * s * a for a in steps for s in (-1, 1) if lo[0] + 0.08 < w * s * a < hi[0] - 0.08]
            )
            for x0, x1 in itertools.pairwise(cuts):
                q = abs((x0 + x1) / (2 * w))
                curve = 1 if q < steps[0] else 0.89 if q < steps[1] else 0.69 if q < 0.92 else 0.48
                # Keep a broad surface behind face prints and buttons.
                a = max(0.89, curve) if head or n == 'black_shirt' else curve
                near = (lo[2] - f) * a
                far = (hi[2] + b) * curve
                yield e, bone, [x0, lo[1], near], [x1, hi[1], far], mat, [w, y0, y1]
            continue
        if STRANDS.match(n):
            mat = 'hair'
            if n.startswith(('spiky_hair', 'hair_spike', 'white_hair')):
                # Overlapping tufts alternate near and far, and narrow towards each tip.
                strand = (
                    int(re.search(r'_(\d+)_', n)[1]) if 'hair_spike' not in n else int(n.split('_')[2][1])
                )
                taper = max(0.25, 1 - abs(lo[0] + hi[0]) / (2 * w))
                if lo[2] < -1.3:
                    lo[2] -= front + 0.13
                else:
                    lo[2] -= front * (0.55 + 0.35 * (strand % 2))
                    hi[2] += back * (0.68 + taper + 0.35 * (strand % 3))
                if name == 'host_edward':
                    # Sweep the top locks back to points. The lateral locks fan out from the jaw.
                    if strand <= 3:
                        t = max(0, (y - 36.5) / 5.6)
                        lo[2] += (1.1 + strand * 0.45) * t * t
                        hi[2] += 0.75 * math.sin(math.pi * t)
                        offset = (1 if strand in (1, 2) else -1) * 1.05 * t * t
                        lo[0] += offset
                        hi[0] += offset
                    elif strand >= 6:
                        spread = max(0, min(1, (abs(lo[0] + hi[0]) * 0.5 - 2) / 4))
                        lo[1] -= 0.47 * (1 - spread)
                        hi[1] += 0.66 * (1 - spread)
                        lo[2] += 0.72 * spread
                        hi[2] -= 1.37 * spread
                elif name == 'host_oliver':
                    if strand in (3, 4):
                        # Sweep away from the eye sockets, keeping the central part.
                        lift = 0.6 * max(0, (34.5 - y) / 2.7)
                        lo[1] += lift
                        hi[1] += lift
                    elif strand == 2:
                        t = max(0, (31.4 - y) / 7.2)
                        lo[2] += 1.48 * t * t
                        hi[2] -= 1.1 * t
                    else:
                        t = min(1, abs(lo[0] + hi[0]) / 12)
                        lo[2] += t * t
                        hi[2] -= 1.1 * t * t
            elif n.startswith(('nape', 'bob_hair_back')):
                lo[2] += back * 0.45
                hi[2] += back
            elif n.startswith(('fanned_bob', 'split_hair', 'outer_lock')):
                lo[2] -= front * 0.64
                hi[2] += back * 0.88
            else:
                lo[2] -= front
        elif bone in ('head', 'hair', 'jaw_r', 'jaw_l', 'ornament') and lo[2] < -0.8 and n != 'neck':
            lo[2] -= front
            hi[2] -= front * (0.12 if n.startswith(('round_goggle', 'headband', 'dark_horn')) else 0.85)
        elif bone == 'chest' and lo[2] < -0.8 and n != 'neck':
            lo[2] -= chest
            hi[2] -= chest * 0.84
        elif WINGS.match(n):
            mat = 'web'
            if n.startswith('white_wing_web'):
                hi[2] = 2.31  # overlap the dark web internally
        elif LIMBS.match(n):
            mat = 'limb'
        elif n.startswith(('puppet_skull', 'puppet_snout')):
            hi[2] += 0.36
            mat = 'cloth'
        yield e, bone, lo, hi, mat, info


def pigment(rgb, X, Y, Z, face, mat, info, seed, name):
    """Continuous coordinates across rows keep the creases independent of tessellation."""
    w, y0, y1 = info
    t = np.clip((Y - y0) / max(0.01, y1 - y0), 0, 1)
    u = X / max(0.1, w)
    if mat == 'web':
        if name.startswith('smooth'):
            # fan-shaped pleats radiating away from the upper spar
            angle = np.arctan2(Y - 80, np.maximum(0.1, abs(X) - 29))
        else:
            angle = np.arctan2(Y - 32, np.maximum(0.1, abs(X) - 5))
        fold = (angle * 3.3) % 1
        shade = 0.88 + 0.15 * fold - 0.09 * np.exp(-(((fold - 0.07) / 0.06) ** 2)) + 0.046 * u**2
    elif mat == 'hair':
        flow = u * 11 + 0.42 * np.sin(Y * 0.77 + 3 * u)
        fibre = 0.65 * noise(flow, seed) + 0.35 * noise(flow * 2.7, seed + 5)
        band = np.exp(-(((t - 0.68 + 0.04 * fibre) / 0.105) ** 2))
        shade = 0.85 + 0.12 * t + 0.105 * fibre + 0.12 * band
    elif mat in ('cloth', 'pleat'):
        f = u * (4.5 if mat == 'pleat' else 2.6) + 0.094 * np.sin(6 * t + u)
        pleat = np.abs((f + 0.5) % 1 - 0.5)
        shade = 0.99 - 0.135 * u**2 - 0.04 * (1 - t)
        shade -= (0.17 if mat == 'pleat' else 0.106) * np.exp(-((pleat / 0.10) ** 2))
        shade += 0.045 * np.exp(-(((pleat - 0.15) / 0.08) ** 2))
        shade -= 0.085 * (t < 0.048)
    elif mat == 'limb':
        shade = 0.92 + 0.065 * np.cos((t - 0.5) * 5) + 0.035 * np.cos(X * 3.4)
    else:
        shade = 0.99 - 0.064 * u**2
    if name.startswith(('white_tunic_volume_', 'tapered_jumpsuit_', 'pale_jacket_', 'ragged_skirt_')):
        # The renderer lights these rows as one rounded surface. Remove the
        # old per-box top/bottom contrast so it does not get applied twice.
        shade *= {'up': 0.84, 'down': 1.47, 'east': 1.06, 'west': 1.06, 'south': 1.12}.get(face, 1)
    if face in ('north', 'south', 'east', 'west') and mat not in ('web', 'limb'):
        shade *= 1 - 0.06 * abs(u)
    # Keep charcoal legible against black, without turning it grey.
    ink = np.clip(1 - rgb.mean(axis=2) / 84, 0, 1)
    return np.clip(rgb * shade[..., None] + ((shade - 0.81) * 36 * ink)[..., None], 0, 255)


def build(d, name):
    atlas = [np.asarray(decode(t['source'])) for t in d['textures']]
    assert len(atlas) == 2
    width = d['resolution']['width']
    scale = {'paperblight_phase2': 2.2, 'paperblight_phase3': 1.32}.get(name, 4.3)
    pieces, tiles, seen = [], [], set()
    kids = {b['name']: [] for b in groups(d['outliner'])}
    for e, bone, lo, hi, mat, info in shaped(d, name):
        fresh = {**e, 'from': [round(x, 5) for x in lo], 'to': [round(x, 5) for x in hi], 'faces': {}}
        if e['uuid'] in seen:
            fresh['name'] += '_curve_' + str(len(pieces))
            fresh['uuid'] = str(uuid.uuid5(uuid.UUID(e['uuid']), fresh['name']))
        seen.add(e['uuid'])
        kids[bone].append(fresh['uuid'])
        pieces.append(fresh)
        assert all(a < b for a, b in zip(lo, hi)), (name, e['name'], lo, hi)
        for face, old in e['faces'].items():
            a, b, c, f = old['uv']
            assert c > a and f > b
            if mat is None:
                base, glow = [im[b:f, a:c] for im in atlas]
            else:
                i, j = (
                    (0, 1) if face in ('north', 'south') else (2, 1) if face in ('east', 'west') else (0, 2)
                )
                w, h = (max(1, round((hi[k] - lo[k]) * scale)) for k in (i, j))
                if INK.match(e['name']) or e['name'] == 'black_shirt':
                    w = max(w, round((c - a) * (hi[i] - lo[i]) / (e['to'][i] - e['from'][i])))
                    h = max(h, f - b)
                XYZ = positions(face, lo, hi, w, h)
                x, y = source_uv(face, *XYZ, e, lo, hi, 1)
                base, glow = [im[y.astype(int), x.astype(int)] for im in atlas]
                if not INK.match(e['name']) and not glow[..., :3].any():
                    base[..., :3] = pigment(
                        base[..., :3].astype(float), *XYZ, face, mat, info, len(name), e['name']
                    ).round()
            tiles.append((base, glow, fresh, face))
    # Keep the two maps in lockstep. Only the rows that are actually used are uploaded by BbModel.
    size = max(width, 1024 if name == 'paperblight_phase3' else 512)
    sheets = np.zeros((2, size, size, 4), np.uint8)
    x = y = row = 0
    for c, g, el, face in sorted(tiles, key=lambda t: (-t[0].shape[0], -t[0].shape[1])):
        h, w = c.shape[:2]
        if x + w + 1 > size:
            x, y, row = 0, y + row + 1, 0
        if y + h > size:
            raise ValueError(name + ' atlas full')
        sheets[:, y : y + h, x : x + w] = c, g
        el['faces'][face] = {'texture': 0, 'uv': [x, y, x + w, y + h]}
        x += w + 1
        row = max(row, h)
    for bone in groups(d['outliner']):
        bone['children'] = kids[bone['name']] + [c for c in bone['children'] if isinstance(c, dict)]
    d['elements'] = pieces
    d['resolution'] = {'width': size, 'height': size}
    for t, sheet in zip(d['textures'], sheets):
        buf = io.BytesIO()
        Image.fromarray(sheet).save(buf, 'PNG', optimize=True)
        t['source'] = 'data:image/png;base64,' + base64.b64encode(buf.getvalue()).decode()
    animate(d, name, {b['name']: b for b in groups(d['outliner'])})
    print(name, len(pieces), 'cubes,', y + row, 'atlas rows', flush=True)


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--source', type=Path, default=MODELS)
    args = p.parse_args()
    manifest = json.loads(MANIFEST.read_text())
    for name in CAST:
        entry = manifest['models'][name]
        d = json.loads((args.source / (name + '.bbmodel')).read_text(encoding='utf8'))
        if any('_curve_' in el['name'] for el in d['elements']):
            if (
                not entry.get('paper_volume')
                or entry['layout_sha256'] != layout_digest(d)
                or entry['finished_texture_sha256'] != digest(d['textures'][0]['source'])
            ):
                raise ValueError(name + ' needs a pre-volume source')
            continue
        build(d, name)
        (MODELS / (name + '.bbmodel')).write_text(
            json.dumps(d, ensure_ascii=False, separators=(',', ':')), encoding='utf8'
        )
        entry.update(
            paper_volume=1,
            finished_texture_sha256=digest(d['textures'][0]['source']),
            layout_sha256=layout_digest(d),
        )
    MANIFEST.write_text(json.dumps(manifest, indent=2) + '\n')


if __name__ == '__main__':
    main()
