"""Sculpt the Zombie AU silhouettes and props after the depth pass.

The 21 source rigs share a head pivot. Coordinates here are measured in a 26-unit
ground-to-neck frame, then scaled back to each rig. No runtime texture dependencies.
"""

import argparse
import base64
import io
import json
import math
import uuid
from pathlib import Path

from surface_finish import MANIFEST, MODELS, decode, digest, layout_digest
from zombie_expression import survivors, zombies
from zombie_motion import STYLES, animate, groups

INK = '102629'
SHADOW = '1c383a'
PINE = '29514c'
MOSS = '47756b'
MINT = '84b6a6'
SAGE = 'b3cdc1'
WHITE = 'ebeee6'
SILVER = 'b6c7c6'
GOLD = 'ffe289'
ACID = 'a7f549'
ASH = '909fa4'
WINE = '703f4e'


class Sculpt:
    def __init__(self, d):
        self.bones = {b['name']: b for b in groups(d['outliner'])}
        self.d = d
        self.scale = self.bones['head']['origin'][1] / 26
        self.sheet = decode(d['textures'][0]['source'])
        self.row = max(f['uv'][3] for e in d['elements'] for f in e['faces'].values()) + 2
        self.tiles = {}

    def ink(self, tone):
        # A shared shaded swatch per paper stock. Leave a gutter between neighbours.
        if tone not in self.tiles:
            col = self.sheet.width // 10
            x = 10 * (len(self.tiles) % col) + 1
            y = self.row + 10 * (len(self.tiles) // col)
            assert y + 9 <= self.sheet.height
            rgb = bytes.fromhex(tone)
            for j in range(8):
                for i in range(8):
                    light = 1.05 - 0.011 * j - 0.044 * abs(i - 3.5) / 3.5 + 0.008 * ((3 * i + 5 * j) % 5 - 2)
                    self.sheet.putpixel(
                        (x + i, y + j), tuple(min(255, round(c * light)) for c in rgb) + (255,)
                    )
            self.tiles[tone] = {'uv': [x, y, x + 8, y + 8], 'texture': 0}
        return self.tiles[tone]

    def box(self, bone, name, pos, size, tone, z=0, x=0):
        centre = [round(p * self.scale, 4) for p in pos]
        corner = lambda sign: [round(c + sign * w * self.scale * 0.5, 4) for c, w in zip(centre, size)]
        uid = str(uuid.uuid5(uuid.UUID(self.bones[bone]['uuid']), name + '/' + str(len(self.d['elements']))))
        faces = {f: self.ink(tone) for f in ('east', 'west', 'north', 'south', 'up', 'down')}
        cube = dict(
            self.d['elements'][0],
            name=name,
            origin=centre,
            rotation=[x, 0, round(z, 4)],
            faces=faces,
            uuid=uid,
        )
        cube['from'], cube['to'] = corner(-1), corner(1)
        self.d['elements'].append(cube)
        self.bones[bone]['children'].append(uid)

    def bar(self, bone, name, a, b, z, w, depth, tone):
        dx, dy = b[0] - a[0], b[1] - a[1]
        self.box(
            bone,
            name,
            ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2, z),
            (w, math.hypot(dx, dy) + 0.045, depth),
            tone,
            -math.degrees(math.atan2(dx, dy)),
        )

    def spike(self, bone, name, a, b, z, w, depth, tone):
        # Four overlapping sections make a tapered, solid lock rather than a flat cut-out.
        def at(t):
            return (a[0] + t * (b[0] - a[0]), a[1] + t * (b[1] - a[1]))

        for lo, hi, r in [(0, 0.44, 1), (0.42, 0.69, 0.78), (0.66, 0.88, 0.52), (0.85, 1, 0.24)]:
            self.bar(bone, name, at(lo), at(hi), z, w * r, depth * (0.4 + 0.6 * r), tone)

    def change(self, key, shift=(0, 0, 0), stretch=(1, 1, 1), pivot=(0, 0, 0), tone=None):
        for e in self.d['elements']:
            if e['name'] != key and not e['name'].startswith(key + '_'):
                continue
            if tone:
                e['faces'] = {f: self.ink(tone) for f in e['faces']}
            for prop in ['from', 'to', 'origin']:
                e[prop] = [
                    round((v - self.scale * p) * m + self.scale * (p + s), 4)
                    for v, p, m, s in zip(e[prop], pivot, stretch, shift)
                ]
            if stretch[0] < 0:
                e['from'][0], e['to'][0] = e['to'][0], e['from'][0]
                e['rotation'][1:] = [-v for v in e['rotation'][1:]]

    def joint(self, parent, name, origin, prefixes):
        group = self.bones[parent]
        cubes = {e['uuid'] for e in self.d['elements'] if e['name'].startswith(prefixes)}
        moved = [uid for uid in group['children'] if isinstance(uid, str) and uid in cubes]
        assert moved, name
        bone = dict(
            group,
            name=name,
            origin=[round(v * self.scale, 4) for v in origin],
            uuid=str(uuid.uuid5(uuid.UUID(group['uuid']), name)),
            children=moved,
        )
        group['children'] = [e for e in group['children'] if e not in moved] + [bone]
        self.bones[name] = bone

    def save(self):
        # Preserve the front ink plane but give the printed features a backing into
        # the cheek. This avoids detached eyes or mouths in a three-quarter view.
        for e in self.d['elements']:
            if (
                e['name'].startswith(
                    (
                        'mouth_line',
                        'open_smile_',
                        'eye_outline_left',
                        'dark_eye_right',
                        'face_slash_',
                        'green_eye_r',
                        'green_eye_l',
                    )
                )
                and 'pupil' not in e['name']
            ):
                e['to'][2] = max(e['to'][2], round(-1.83 * self.scale, 4))
            # Keep the front of each applique fixed; the extra depth is inside the garment.
            if e['name'].startswith(
                (
                    'front_button_',
                    'coat_pocket_',
                    'hat_band',
                    'gold_cheek_badge_',
                    'black_necktie',
                    'shirt_diamond',
                    'green_bow_',
                    'equation_2',
                    'equation_sign',
                    'forearm_wrap_seam_',
                )
            ):
                e['to'][2] = round(e['to'][2] + 0.22 * self.scale, 4)
        self.save_atlas()

    def save_atlas(self):
        buf = io.BytesIO()
        self.sheet.save(buf, 'PNG', compress_level=7)
        self.d['textures'][0]['source'] = 'data:image/png;base64,' + base64.b64encode(buf.getvalue()).decode()


def collar(s, outer, inner):
    for side in (1, -1):
        s.bar('chest', 'folded_lapel', (side * 1.65, 23.57), (side * 0.25, 21.6), -1.81, 0.64, 0.55, outer)
        s.bar('chest', 'edge_stitch', (side * 1.85, 23.4), (side * 0.36, 21.38), -2.09, 0.11, 0.12, inner)


def belt(s, tone, trim, y=15.6):
    s.box('chest', 'belt_back', (0, y, 0), (4.96, 0.84, 3.73), tone)
    s.box('chest', 'belt_clasp', (0, y, -1.91), (1.02, 0.67, 0.31), trim)
    for k in (-1, 1):
        s.box('chest', 'belt_keeper', (1.64 * k, y, -1.86), (0.24, 1.02, 0.18), trim)


def locks(s, base, rays, tone, depth=1.9, bone='hair'):
    for x, y, z, w in rays:
        s.spike(bone, 'swept_lock', (math.copysign(base[0], x), base[1]), (x, y), z, w, depth, tone)


def paired(s, base, rays, tone, depth=1.9, bone='hair'):
    locks(s, base, [(sign * x, y, z, w) for x, y, z, w in rays for sign in (1, -1)], tone, depth, bone)


def teachers(s, who):
    if who == 'grace':
        s.change('officer_hat_crown', stretch=(1.27, 1.35, 1.06), pivot=(0, 30.8, 0))
        s.change('hat_band', (0, 0.19, -0.21), (1.22, 1.15, 1), (0, 31, 0))
        s.change('hat_badge', (0, 0.32, -0.4), tone=GOLD)
        s.change('hand_r', tone=SHADOW)
        s.change('hand_l', tone=SHADOW)
        # The visor and turned-up points frame the face.
        s.box('head', 'visor', (0, 30.58, -2.52), (5.24, 0.34, 2.35), INK, x=8)
        s.bar('head', 'cap_piping', (-2.59, 31.72), (2.59, 31.72), -2.44, 0.12, 0.34, SAGE)
        paired(s, (2.05, 31.37), [(3.74, 32.16, 0.22, 1.22)], PINE, 2.55, 'head')
        paired(
            s,
            (2.16, 28.4),
            [
                (5.24, 29.37, 0.5, 1.42),
                (5.12, 26.55, -0.1, 1.53),
                (4.86, 24.3, 0.5, 1.36),
                (4.5, 21.57, 1.04, 1.44),
            ],
            SILVER,
            2.34,
        )
        for side, sign in [('r', 1), ('l', -1)]:
            s.bar('arm_' + side, 'epaulette', (sign * 2.75, 23.45), (sign * 4.7, 22.68), 0, 0.48, 2.18, PINE)
            s.bar(
                'arm_' + side,
                'gold_binding',
                (sign * 3.02, 23.29),
                (sign * 4.56, 22.67),
                -1.1,
                0.16,
                0.21,
                GOLD,
            )
        s.box('weapon', 'slide_rail', (4.49, 17.36, -0.76), (0.35, 2.06, 1.26), INK)
        for i in range(3):
            s.box('weapon', 'slide_serration', (4.77, 16.57 + i * 0.28, -1.36), (0.78, 0.12, 0.11), PINE, z=7)
        belt(s, PINE, GOLD, 16.6)
    elif who == 'demi':
        s.change('case_handle', stretch=(1, 1.79, 1), pivot=(0, 12.13, 0), tone=PINE)
        s.change('hand_l', tone=SHADOW)
        s.change('hand_r', tone=SHADOW)
        s.box('hand_l', 'case_trim', (-4, 10, 0.025), (3.38, 0.32, 1.74), MOSS)
        for sign in (1, -1):
            s.bar('chest', 'coat_piping', (sign * 1.68, 23.68), (sign * 0.34, 20.66), -1.91, 0.21, 0.28, MOSS)
            s.bar('chest', 'pocket_welt', (sign * 1.02, 18.57), (sign * 2.13, 18.57), -1.68, 0.22, 0.22, MINT)
        paired(s, (2.15, 29.9), [(4.93, 30.79, -0.3, 1.55), (4.19, 24.38, -1.31, 1.45)], WHITE)
    elif who == 'sasha':
        s.change('nurse_cap', stretch=(1.12, 1, 1))
        s.bar('head', 'cap_fold', (-2.45, 30.43), (2.45, 30.5), -2.24, 0.19, 0.25, MOSS)
        locks(
            s,
            (1.8, 28.4),
            [(4.9, 31.95, 1.1, 2.85), (5.66, 27.21, 0.8, 2.62), (4.42, 23.2, 1, 2.72)],
            INK,
            2.7,
        )
        s.spike('hair', 'curl_tip', (3.15, 26.8), (5.87, 23.75), 1.2, 2.25, 2.6, SHADOW)
        s.change('hand_r', tone=PINE)
        s.change('hand_l', tone=PINE)
        belt(s, MOSS, GOLD, 16)
    elif who == 'thavel':
        paired(s, (2.09, 27.27), [(4.67, 26.03, 0, 1.57), (4.31, 24.72, 0.34, 1.74)], INK)
        s.box('chest', 'rolled_cowl', (0, 24.01, 0), (4.38, 1.93, 4.5), MINT, x=7)
        s.bar('chest', 'scarf_tuck', (-2.11, 24.48), (1.63, 23.29), -2.32, 0.69, 0.54, SAGE)
        s.change('broad_poncho', stretch=(1.04, 1.03, 1.01), pivot=(0, 23.4, 0))
        # Give the motion of the skirt room around the thighs.
        s.change('ragged_skirt', stretch=(1.08, 1, 1.23))
    elif who == 'circle':
        s.change('goggle_frame', tone=SHADOW)
        s.change('goggle_lens', tone=MINT)
        s.change('goggle_reflection', tone=WHITE)
        s.change('hand_r', tone=INK)
        paired(s, (2.7, 28.5), [(5.64, 27.3, -0.13, 1.83), (5.31, 25.32, 0.2, 1.72)], INK)
        for sign in (-1, 1):
            for i in range(3):
                y = 23.7 - 4.88 * i
                s.spike(
                    'hair',
                    'mane_point',
                    (3.18 * sign, y + 1.1),
                    ((7.94 - i * 0.41) * sign, y - 3.54),
                    2.82,
                    3.12,
                    2.33,
                    INK,
                )
        s.box('weapon', 'motor_guard', (-4.89, 14.27, 0.04), (3.27, 0.44, 2.32), INK)
        s.box('weapon', 'motor_stripe', (-4.93, 17.57, -1.18), (2.57, 0.24, 0.23), GOLD)
        s.bar('chest', 'scarf_edge', (-1.98, 23.68), (1.73, 22.28), -2.69, 0.36, 0.45, SAGE)
    elif who == 'bloomie':
        locks(
            s,
            (1.78, 29.7),
            [(5.58, 31.84, 0.14, 2.38), (5.87, 29.07, 0.41, 2.36), (-5.1, 28.29, 0.15, 1.99)],
            INK,
            2.46,
        )
        s.box('chest', 'cowl', (0, 23.79, 0), (4.66, 2.03, 4.2), MOSS, x=8)
        s.bar('chest', 'scarf_tuck', (-2.13, 23.99), (1.68, 22.74), -2.08, 0.59, 0.71, MINT)
        s.change('cleaver_polished_edge', tone=WHITE)
        s.change('cleaver_spine', tone=MOSS)
        s.change('cleaver_rivet', tone=GOLD)
        s.change('hand_r', tone=INK)
        belt(s, PINE, SILVER)


def students(s, who):
    if who == 'alice':
        # The clip is fixed to the outer lock. Keep its three edges clear of the bangs.
        for e in s.d['elements']:
            if e['name'].startswith('triangle_hair_clip'):
                e['from'][2] = round(-3.13 * s.scale, 4)
            if e['name'].startswith('triangle_clip_inset'):
                e['from'][2] = round(-3.23 * s.scale, 4)
                e['to'][2] = round(-3.09 * s.scale, 4)
        for a, b in [
            ((1.58, 28.81), (3.15, 28.81)),
            ((1.58, 28.81), (2.37, 30.98)),
            ((3.15, 28.81), (2.37, 30.98)),
        ]:
            s.bar('hair_r', 'clip_rim', a, b, -3.11, 0.18, 0.31, GOLD)
        s.change('swept_top_lock', stretch=(-1.23, 1.04, 1), pivot=(0, 31, 0))
        locks(
            s,
            (1.8, 29.35),
            [(-4.97, 28.65, -0.4, 1.98), (4.3, 27.32, -0.21, 1.75), (-3.79, 25.55, 0.24, 1.55)],
            WINE,
        )
        s.spike('hair', 'angled_fringe', (-1.59, 30.8), (-3.76, 27.3), -2.18, 1.24, 1.71, '834a55')
        s.spike('hair_r', 'ruby_tip', (2.3, 26.16), (3.28, 21.42), -1.46, 1.42, 1.7, '9e3450')
        s.spike('hair_l', 'short_side_lock', (-2.47, 27.12), (-3.75, 23.89), -0.67, 1.22, 1.55, '402d3a')
        # Dark inner tunic, turned-back white lapels and piping down the split tails.
        s.box('chest', 'inner_tunic', (0, 18.84, -1.3), (2.48, 9.21, 1.32), '162333')
        s.change('black_necktie', tone='344655')
        s.change('tie_tip', tone='344655')
        s.change('front_button', tone=SILVER)
        for side, k in [('r', 1), ('l', -1)]:
            s.bar('chest', 'coat_facing', (k * 1.98, 23.88), (k * 1.15, 20.1), -1.89, 0.86, 0.59, WHITE)
            s.bar('chest', 'coat_piping', (k * 1.02, 20.64), (k * 1.45, 14.37), -1.9, 0.19, 0.24, ASH)
            s.bar('coat_' + side, 'coat_fold', (k * 1.42, 16.58), (k * 3.04, 7.31), -0.93, 0.97, 1.37, WHITE)
    elif who == 'riley':
        locks(
            s,
            (1.82, 28.89),
            [
                (5.14, 30.61, 0.09, 2.32),
                (-5.08, 29.86, 0.38, 2.14),
                (-4.42, 26.06, 0.31, 1.63),
                (3.56, 32.24, 0.26, 1.86),
            ],
            ASH,
        )
        s.change('damaged_eye_plate', (0, 0.05, -0.34), tone=MINT)
        s.bar('head', 'patch_slash', (-1.72, 28.68), (-0.51, 27.1), -2.88, 0.13, 0.16, SHADOW)
        s.change('tie', tone=SAGE)
        s.change('torso', tone='35605c')
        s.change('hand_r', tone=INK)
        s.box('chest', 'high_neck', (0, 23.91, 0.08), (3.61, 1.95, 3.31), PINE)
        collar(s, SHADOW, MINT)
        belt(s, INK, SILVER)
        s.change('knife_edge', tone=WHITE)
    elif who == 'bubble':
        collar(s, SAGE, MOSS)
        s.change('apron_cross', tone=MOSS)
        s.change('hair_bow', stretch=(1.54, 1, 1), tone=MINT)
        s.change('eye_outline_left', tone=PINE)
        for sign in (-1, 1):
            s.box('hair', 'ribbon_fold', (sign * 3.39, 30.7, 0.33), (1.97, 1.63, 2.18), SAGE, z=sign * 29)
            s.box('hair', 'ribbon_loop', (sign * 4.18, 30.98, -0.02), (1.18, 1.96, 1.59), WHITE, z=sign * 24)
            s.bar(
                'coat', 'apron_binding', (sign * 1.79, 16.12), (sign * 1.91, 11.29), -2.14, 0.18, 0.48, MINT
            )
        s.box('weapon', 'kit_fastener', (4.73, 13.32, -0.46), (1.36, 0.46, 0.91), PINE)
        s.box('weapon', 'kit_base', (4.73, 10.18, 0.12), (3.17, 0.34, 1.82), PINE)
        s.box('chest', 'apron_tie', (0, 16.42, 0), (5, 0.62, 4.55), MOSS)
    elif who == 'lizzy':
        s.change('fringe', (0, 0.57, 0.19))
        s.change('eyepatch', (0, 0, -0.24), tone='496862')
        s.bar('head', 'patch_band', (1.08, 27.99), (2.18, 29.07), -2.68, 0.22, 0.26, PINE)
        s.change('eye', tone=INK)
        s.change('hat_star', tone=GOLD)
        paired(
            s,
            (2.24, 28.36),
            [(4.73, 29.17, 0.44, 1.74), (5.32, 24.32, 0.18, 2.4), (4.46, 21.15, 1, 2.05)],
            INK,
        )
        paired(s, (2.04, 31.23), [(3.62, 33.04, 0.32, 1.39)], WHITE, 1.28)
        collar(s, MOSS, GOLD)
        belt(s, MOSS, GOLD)
        s.box('weapon', 'slide', (4.02, 15.86, -1.26), (1.26, 0.46, 3.28), PINE)
        s.box('weapon', 'iron_sight', (4.02, 16.18, -2.61), (0.29, 0.27, 0.32), INK)
        s.change('hand_r', tone=SHADOW)
        s.change('hand_l', tone=SHADOW)
    elif who == 'kevin':
        locks(
            s,
            (2.13, 29.22),
            [(4.41, 31.12, 0.16, 1.89), (-4.66, 29.65, 0, 1.73), (4.29, 26.52, 0.34, 1.61)],
            SHADOW,
        )
        s.change('fringe', (0, 0.43, 0.14))
        collar(s, SILVER, PINE)
        s.box('chest', 'waistcoat', (0, 18.14, -1.35), (2.14, 6.8, 0.84), MOSS)
        s.bar('chest', 'coat_seam', (1.25, 21.16), (1.54, 15.23), -1.69, 0.13, 0.34, ASH)
        for i in range(3):
            s.box('chest', 'brass_button', (0.62, 16.24 + i * 0.99, -1.8), (0.33, 0.33, 0.23), GOLD)
        s.box('weapon', 'book_cover', (4.62, 14.26, -1.11), (2.85, 4.39, 0.21), PINE)
        for y in (12.39, 16.11):
            s.box('weapon', 'book_binding', (4.56, y, -1.23), (2.92, 0.15, 0.12), GOLD)
        for k in (1, -1):
            for j in (1, -1):
                s.bar(
                    'weapon',
                    'cover_diamond',
                    (4.63, 14.25 + k * 0.96),
                    (4.63 + j * 0.66, 14.25),
                    -1.25,
                    0.12,
                    0.1,
                    SAGE,
                )
    elif who == 'oliver':
        # The dark silhouette is an open grin. Keep the fang and the cheeks exposed.
        s.change('open_smile', tone=INK)
        s.change('smile_fang', tone=WHITE)
        s.change('fringe', (0, 0.45, 0))
        s.change('eye', tone=INK)
        s.change('hand_r', tone=INK)
        s.change('hand_l', tone=INK)
        paired(
            s,
            (2.1, 29.73),
            [(5.13, 31.22, 0.13, 1.92), (5.43, 28.17, 0.33, 2.36), (4.62, 26, 0.15, 1.88)],
            WHITE,
        )
        s.spike('hair_l', 'long_ponytail', (-2.03, 28.8), (-4.37, 19.87), 1.62, 2.39, 2.37, SILVER)
        s.spike('hair_l', 'ponytail_end', (-3.36, 24.89), (-5.61, 22.54), 1.66, 1.86, 1.74, WHITE)
        for y in [15.52, 16]:
            s.box('chest', 'lime_piping', (0, y, 0.12), (4.88, 0.15, 3.63), ACID)
        for k in (1, -1):
            s.bar(
                'hair', 'warning_trim', (-0.75, 30.01), (-0.75 + k * 0.55, 29.09), -2.56, 0.13, 0.44, 'adc554'
            )
        s.bar('hair', 'warning_trim', (-1.3, 29.09), (-0.21, 29.09), -2.56, 0.13, 0.48, 'adc554')


def infected(s, who):
    if who == 'oliver':
        paired(
            s, (2.2, 29.4), [(5.1, 30.85, 0.19, 1.95), (5.37, 27.9, 0, 2.15), (4.8, 25.85, 0.26, 2.05)], WHITE
        )
        s.spike('hair_l', 'broken_ponytail', (-2.1, 29.3), (-5.26, 20), 1.38, 2.36, 2.68, SILVER)
        s.change('forearm', tone=SILVER)
        s.change('mutant_palm', tone=WHITE)
        s.change('infected_finger', tone=SAGE)
        for side, k in [('r', 1), ('l', -1)]:
            s.bar('hand_' + side, 'toxic_crack', (k * 3.34, 14.8), (k * 4.49, 13.32), -0.94, 0.42, 0.24, ACID)
            s.spike(
                'hand_' + side, 'palm_shard', (k * 4.22, 13.14), (k * 5.98, 10.89), -0.44, 1.2, 1.12, WHITE
            )
            s.spike(
                'hand_' + side, 'palm_shard', (k * 3.95, 13.24), (k * 3.37, 10.43), -0.47, 0.8, 1.02, SILVER
            )
            s.bar('fore_' + side, 'split_cuff', (k * 3.42, 15.33), (k * 4.51, 15.94), -0.58, 0.36, 0.27, ACID)
        s.spike('head', 'infection_trail', (-1.06, 27.1), (-0.64, 25.6), -2.46, 0.35, 0.42, ACID)
        s.bar('chest', 'torn_seam', (-2.2, 16.07), (-0.49, 16.83), -1.64, 0.13, 0.4, MINT)
    elif who == 'zip':
        # Offset the two colours at the hair part and separate the wing tips from the tunic.
        locks(
            s,
            (1.91, 29.63),
            [(6.48, 31.67, 0.03, 2.13), (5.47, 28.74, 0.08, 2.21), (5.64, 26.41, 0.06, 1.74)],
            WHITE,
            2.4,
        )
        locks(
            s,
            (2.22, 28.96),
            [(-5.41, 30.76, 0.02, 1.98), (-5.82, 26.03, 0.13, 2.21), (-4.42, 23.16, 0.17, 1.93)],
            INK,
            2.34,
        )
        s.change('infected_wing', stretch=(1.18, 0.97, 1.23), pivot=(0, 23.4, 1))
        for k, side in [(1, 'r'), (-1, 'l')]:
            s.spike(
                'wing_' + side, 'hooked_primary', (k * 6.76, 8.28), (k * 10.34, 1.4), 1.39, 2.9, 2.22, INK
            )
            s.spike(
                'wing_' + side, 'split_primary', (k * 7.94, 10.92), (k * 10.84, 5.04), 1.37, 2.08, 1.9, SHADOW
            )
            s.bar(
                'coat_' + side, 'tunic_slash', (k * 0.94, 21.84), (k * 1.69, 20.78), -2.14, 0.18, 0.39, MOSS
            )
        s.bar('chest', 'neck_band', (-2.18, 23.58), (2.18, 22.92), -1.89, 0.53, 0.95, SHADOW)
    elif who == 'edward':
        paired(
            s,
            (2.24, 29.21),
            [
                (5.69, 32.51, 0.65, 2.1),
                (6.34, 29.48, 0.27, 1.84),
                (5.86, 26.69, 0.14, 2.14),
                (5.24, 23.58, 0.46, 1.83),
            ],
            WHITE,
            2.24,
        )
        s.change('horn', stretch=(1.48, 1.14, 1.26), pivot=(0, 30, -2))
        s.change('ragged_jacket', tone='234343')
        s.change('collar', tone=WHITE)
        s.change('shirt_button', tone=WHITE)
        s.change('jacket_flap', tone=SHADOW)
        for k, side in [(1, 'r'), (-1, 'l')]:
            s.spike('coat', 'torn_lining', (k * 2, 18.78), (k * 4.29, 12.33), -0.46, 1.67, 1.6, SILVER)
            s.bar('chest', 'lapel_fold', (k * 2.07, 23.32), (k * 0.39, 20.69), -2.13, 0.42, 0.53, SILVER)
            s.spike('hand_' + side, 'hook_point', (k * 7.72, 4.51), (k * 6.27, 2.28), -0.04, 1.08, 1.08, INK)
            s.bar('arm_' + side, 'sleeve_wrap', (k * 3.49, 18.69), (k * 5.11, 19.43), 0, 0.51, 1.55, SHADOW)
        s.bar('head', 'goggle_link', (-0.42, 28.04), (0.42, 28.04), -2.83, 0.26, 0.27, INK)
    elif who == 'robby':
        locks(
            s,
            (2.11, 28.67),
            [
                (-5.88, 30.45, 0.38, 2.09),
                (5.52, 28.67, 0.23, 2.19),
                (-4.68, 25, 0.14, 1.92),
                (4.67, 25.61, 0.51, 1.47),
                (3.61, 33.65, 0.66, 1.78),
            ],
            INK,
            2.48,
        )
        s.change('neck_kerchief', tone=MOSS)
        s.change('forelock', (0, 0.57, 0.19))
        s.change(
            'single_infected_eye', (0, 0.09, -0.24), stretch=(1.45, 1.25, 1.9), pivot=(-0.75, 27.5, -2.1)
        )
        s.bar('chest', 'scarf_tear', (-1.21, 23.66), (1.44, 22.66), -1.39, 0.22, 0.34, ACID)
        s.box('chest', 'torn_collar', (0, 23.55, 0.02), (3.41, 1.91, 2.92), INK)
        s.change('fork_shaft', tone='486b72')
        s.box('weapon', 'fork_socket', (6.16, 29.05, -0.21), (0.65, 1.25, 0.6), MINT)
        for i in range(4):
            s.box('weapon', 'fork_binding', (4.2, 5.64 + i * 0.36, -0.2), (0.59, 0.19, 0.56), SAGE, z=13)
    elif who == 'skell':
        # Diagonal cloth bands overlap the hood opening without covering the vertical eye.
        for i in range(3):
            s.bar(
                'head',
                'hood_fold',
                (-2.72 + i * 0.52, 29 + i * 1.76),
                (2.51, 31.29 + i * 1.31),
                -1.93,
                0.57,
                1.04,
                '203844',
            )
        s.bar('head', 'hood_fray', (-2.19, 28.63), (0.09, 29.61), -2.29, 0.11, 0.47, MOSS)
        s.change('face_eye', stretch=(1.42, 1.46, 1), pivot=(0.5, 28.21, -2.44))
        s.change('wing_green_eye', stretch=(1, 1.12, 1), pivot=(0, 13.5, 0))
        s.change('wing_eye_pupil', (0, 0, -0.09), stretch=(1, 1.12, 1), pivot=(0, 13.5, 0))
        for k, side in [(1, 'r'), (-1, 'l')]:
            s.spike('wing_' + side, 'upper_spur', (k * 3.46, 25.23), (k * 5.28, 32.68), 1.61, 1.34, 1.94, INK)
            s.spike(
                'wing_' + side, 'outer_spur', (k * 8.48, 16.6), (k * 7.14, 25.49), 1.67, 1.05, 1.59, '223338'
            )
            s.bar('wing_' + side, 'wing_glint', (k * 7.89, 21.28), (k * 8.06, 18.18), 1.09, 0.18, 0.59, MOSS)

    elif who == 'lana':
        s.change('hair_flower', tone=WHITE)
        s.change('forelock', (0, 0.44, 0.15))
        s.change('torso', tone='5c8076')
        s.change('sleeve', tone=MOSS)
        s.change('forearm', tone=SAGE)
        s.change('puppet_hand', stretch=(1, 1, 1.15), tone=SHADOW)
        s.change('puppet_eye', stretch=(1, 1.45, 1.4), pivot=(0, 15.44, -0.61))
        s.spike('hair', 'loose_lock', (1.74, 29.87), (4.74, 25.71), -0.18, 2.16, 1.94, ASH)
        s.spike('hair', 'loose_lock', (-1.02, 31.16), (-4.68, 30.39), 0.06, 2.05, 1.99, SILVER)
        collar(s, SILVER, PINE)
        s.bar('chest', 'cross_strap', (-2.23, 22.92), (2.14, 16.1), -1.74, 0.86, 0.44, PINE)
        for k, side in [(1, 'r'), (-1, 'l')]:
            s.box('hand_' + side, 'puppet_lip', (4 * k, 13.42, -1.32), (2.36, 0.76, 0.58), INK)
            for i in (-1, 1):
                s.box(
                    'hand_' + side, 'puppet_pupil', (4 * k + 0.55 * i, 15.95, -1.45), (0.28, 0.6, 0.22), INK
                )
            s.joint('hand_' + side, 'jaw_' + side, (4 * k, 13, -1.11), ('puppet_jaw_', 'puppet_tongue_'))
            s.bar('jaw_' + side, 'drip', (4.95 * k, 10.11), (5.51 * k, 9.25), -1.6, 0.22, 0.24, ACID)
            s.spike(
                'jaw_' + side, 'second_drip', (3.55 * k, 11.91), (3.13 * k, 9.88), -1.21, 0.29, 0.33, ACID
            )
    elif who == 'abbie':
        # Keep the single pale eye readable through the asymmetrical, split fringe.
        locks(
            s,
            (2.88, 31.39),
            [
                (-6.03, 31.97, 0.62, 2.18),
                (5.75, 33.44, 0.21, 2.48),
                (6.21, 29.76, 0.08, 1.95),
                (-5.98, 28.94, 0.2, 2.26),
            ],
            INK,
            2.18,
        )
        s.spike('hair', 'falling_lock', (2.88, 30.26), (4.84, 21.93), -0.93, 2.3, 2.19, '142b2a')
        s.spike('hair', 'falling_lock', (-2.74, 29.73), (-4.12, 22.36), -0.79, 2.02, 2.23, INK)
        s.spike('hair', 'centre_part', (1.55, 33.58), (0.78, 29.79), -1.68, 1.57, 1.9, '192f2e')
        s.change('sole_eye_pupil', stretch=(0.81, 1.15, 1), pivot=(-0.29, 29, 0))
        s.change('sole_eye_outline', tone='cadfba')
        s.change('sprout_leaf', stretch=(1.42, 1, 1.27))
        s.change('sprout_stem', stretch=(1.3, 1, 1))
        s.joint('head', 'sprout', (0, 33.25, 0.27), ('sprout_',))
        for k in (-1, 1):
            s.spike('chest', 'torn_lapel', (k * 1.31, 24.28), (k * 0.31, 21.68), -1.81, 1.18, 0.55, SILVER)
            s.spike('chest', 'frayed_hem', (k * 1.05, 16.8), (k * 1.72, 13.92), -1.09, 0.98, 1.22, SAGE)
    elif who == 'petunia':
        s.change('forelock', (0, 1.1, 0.21))
        s.change('green_eye', (0, 0.03, -0.23), (1.14, 1.31, 1.9), (0, 28, -2.23))
        s.change('neck_bow', tone=MOSS)
        s.change('sleeve', tone='c5d7d0')
        s.change('hand', tone=MOSS)
        s.change('bell_cuff', stretch=(1.07, 1, 1.06))
        locks(
            s,
            (2.02, 29.06),
            [(4.93, 30.63, 0.2, 1.91), (-4.46, 27.73, 0.33, 1.72), (4.76, 25.32, 0.11, 1.84)],
            WHITE,
        )
        for side, k in [('r', 1), ('l', -1)]:
            s.joint(
                'head', 'ear_' + side, (1.46 * k, 30.85, 0), ('bunny_ear_' + side, 'ear_infection_' + side)
            )
            s.spike('chest', 'flared_jacket', (k * 1.76, 19.01), (k * 3.92, 13.71), -0.6, 1.71, 1.73, WHITE)
            s.bar('chest', 'jacket_fold', (k * 1.73, 22.94), (k * 0.36, 19.94), -1.65, 0.29, 0.36, ASH)
        belt(s, MINT, PINE, 16.57)
    elif who == 'cubbie':
        s.box('chest', 'neck_bridge', (0, 24.59, 0.14), (1.69, 1.92, 1.83), SHADOW)
        s.change('neck_scarf', tone='91b2c1')
        s.change('scarf_fold', tone='86a1b2')
        s.change('pale_coat_panel', tone=SILVER)
        for k in (-1, 1):
            s.spike('hair', 'ear_fold', (k * 2.43, 30.21), (k * 2.52, 33.33), -0.97, 0.84, 0.71, '37515f')
        for j in range(3):
            s.spike(
                'chest',
                'shoulder_spur',
                (-2.04, 21.88 - j * 1.94),
                (-5.98 + j * 0.53, 23.43 - j * 1.86),
                0.69,
                1.22,
                1.13,
                ACID,
            )
        s.bar('chest', 'scarf_edge', (-2.12, 23.04), (2.19, 23.72), -2.01, 0.32, 0.41, 'a6c1cb')
        s.spike('coat', 'scarf_end', (1.23, 23.17), (2.48, 14.03), -1.6, 1.36, 0.81, '69899b')


def build(name, source):
    model = json.loads((source / (name + '.bbmodel')).read_bytes())
    if any(e['name'] == 'swept_lock' or e['name'] == 'belt_back' for e in model['elements']):
        raise ValueError('Use the depth-pass source directory, not an already tailored rig.')
    s = Sculpt(model)
    au, who = name.split('_')
    if au == 'survivor':
        teachers(s, who)
        students(s, who)
        survivors(s, who)
    else:
        infected(s, who)
        zombies(s, who)
    s.save()
    animate(model, name)
    (MODELS / (name + '.bbmodel')).write_bytes(
        json.dumps(model, ensure_ascii=False, separators=(',', ':')).encode()
    )
    return model


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--source', type=Path, required=True, help='Unmodified depth-pass bbmodels (7c2b675)')
    parser.add_argument('models', nargs='*')
    args = parser.parse_args()
    if args.source.resolve() == MODELS.resolve():
        parser.error('Keep a separate input directory so the sources can be reused')
    manifest = json.loads(MANIFEST.read_bytes())
    for name in args.models or STYLES:
        if name not in STYLES:
            parser.error('Not a Zombie AU model: ' + name)
        d = build(name, args.source)
        manifest['models'][name].update(
            costume=1,
            finished_texture_sha256=digest(d['textures'][0]['source']),
            layout_sha256=layout_digest(d),
        )
    MANIFEST.write_bytes((json.dumps(manifest, indent=2) + '\n').encode())
