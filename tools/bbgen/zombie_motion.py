"""Rebuild the Zombie AU base layers. Run after zombie_au_depth on the finished skeletons."""

import itertools
import json
import uuid
from math import cos, sin, tau
from pathlib import Path
from typing import NamedTuple

from connectivity import about
from paper_steps import step, write_cycle

MODELS = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/fpe/bbmodels'


class Style(NamedTuple):
    seconds: float
    torso: tuple  # bend, turn, head cant
    right: tuple  # shoulder X/Z, elbow X/Z, walk amplitude
    left: tuple
    stride: float  # fraction of leg length
    spread: float  # standing hip splay in degrees
    crouch: float = 0.009


# Character right is +X in Blockbench. Elbow and shoulder angles are local.
STYLES = {
    'survivor_grace': Style(5.6, (-2, -8, 4), (0, 19, 127, 5, 4), (-12, -30, 71, 32, 5), 0.30, 4),
    'survivor_demi': Style(4.8, (-5, 10, -5), (-12, 26, 70, -56, 6), (5, -12, 8, 2, 9), 0.28, 2),
    'survivor_sasha': Style(5.2, (-2, -6, 5), (20, 1, 74, 0, 2), (21, 2, 95, 0, 2), 0.24, 1.6),
    'survivor_thavel': Style(4.1, (-6, 9, -7), (-14, 9, 30, 13, 15), (69, 3, 86, -8, 5), 0.19, 3),
    'survivor_circle': Style(6.0, (-7, -9, 5), (62, 11, 94, -5, 6), (13, -16, 13, 3, 4), 0.27, 5),
    'survivor_bloomie': Style(3.8, (-6, 12, -6), (-11, 14, 33, -4, 16), (14, -17, -28, 37, 6), 0.30, 4),
    'survivor_alice': Style(6.4, (-3, -9, 6), (8, 8, 15, -6, 13), (-9, -6, 6, -3, 11), 0.31, 4),
    'survivor_riley': Style(
        3.2, (-16, -12, -9), (12, 24, 48, 15, 10), (-24, -18, 40, -5, 17), 0.34, 7, 0.045
    ),
    'survivor_bubble': Style(4.6, (-4, -6, 6), (6, 15, 14, 1, 7), (23, -9, 83, 27, 6), 0.26, 3),
    'survivor_lizzy': Style(4.0, (-5, -14, 5), (10, 22, 63, 1, 4), (-8, -24, 32, 9, 12), 0.30, 5),
    'survivor_kevin': Style(5.3, (-3, -12, -3), (9, 19, 31, 3, 6), (7, -12, 62, 27, 11), 0.28, 3),
    'survivor_oliver': Style(4.3, (-7, 12, 6), (-8, 20, 37, -6, 9), (-17, -30, 59, 38, 5), 0.33, 6, 0.017),
    'zombie_oliver': Style(3.5, (-14, -14, 13), (46, 17, 90, 4, 8), (-5, -18, 16, 4, 19), 0.32, 7, 0.028),
    'zombie_zip': Style(4.9, (-12, 7, -12), (17, 11, 21, -1, 13), (2, -10, 15, 2, 17), 0.27, 5),
    'zombie_edward': Style(2.8, (-24, 11, -9), (-13, 19, 70, -26, 16), (1, -22, 61, 26, 11), 0.36, 3, 0.08),
    'zombie_robby': Style(4.5, (-9, -10, 11), (10, 9, 15, 0, 4), (-8, -6, 18, 1, 17), 0.31, 2),
    'zombie_skell': Style(5.8, (-7, 6, -6), (12, 11, 0, 0, 7), (4, -6, 0, 0, 6), 0, 0),
    'zombie_lana': Style(3.3, (-12, 11, 12), (8, 25, 28, 0, 11), (35, -28, 61, -2, 7), 0.31, 7, 0.023),
    'zombie_abbie': Style(6.8, (-5, -4, 6), (5, 1, 4, 0, 7), (1, -2, 2, 0, 7), 0, 0),
    'zombie_petunia': Style(3.7, (-11, -8, -11), (7, 13, 22, 5, 17), (1, -19, 44, -6, 14), 0.31, 4, 0.024),
    'zombie_cubbie': Style(5.5, (-5, 7, 6), (4, 6, 9, 1, 9), (0, -5, 6, -2, 8), 0, 0),
}


# Forearms sweep in different planes. Positive yaw brings a right forearm across the chest.
YAW = {
    ('survivor_grace', 'r'): (-26, -21),
    ('survivor_grace', 'l'): (-14, -41),
    ('survivor_demi', 'r'): (12, 48),
    ('survivor_sasha', 'r'): (38, 28),
    ('survivor_sasha', 'l'): (-28, -32),
    ('survivor_circle', 'r'): (-25, 0),
    ('survivor_thavel', 'l'): (32, 3),
    ('survivor_bubble', 'l'): (-14, -29),
    ('survivor_lizzy', 'r'): (-21, 0),
    ('survivor_oliver', 'l'): (-18, -29),
    ('zombie_lana', 'l'): (18, 12),
    ('zombie_oliver', 'r'): (-29, -8),
    ('zombie_edward', 'l'): (-8, -22),
    ('zombie_edward', 'r'): (4, 19),
}


def groups(nodes):
    for group in nodes:
        if isinstance(group, dict):
            yield group
            yield from groups(group['children'])


def foot_geometry(bones, cubes, side):
    joints = [bones[k + side]['origin'] for k in ('leg_', 'shin_', 'foot_')]
    points = []
    for uid in bones['foot_' + side]['children']:
        if isinstance(uid, str):
            e = cubes[uid]
            for xyz in itertools.product(*zip(e['from'], e['to'])):
                points.append(about(xyz, e['origin'], e['rotation']))
    bottom = min(p[1] for p in points)
    sole = [p[2] - joints[2][2] for p in points if p[1] < bottom + 0.2]
    return (*joints, (max(sole), min(sole)))


def gait(pose, style, feet, time, walk):
    wave = cos(time * tau)
    length = feet['r'][0][1] - feet['r'][2][1]
    drop = length * style.crouch
    travel = length * (0.007 + (0.52 * style.stride**2 + 0.006) * wave**2)
    pose['root'] = (0.028 * length * sin(time * tau) * walk, -travel if walk else -drop, 0)
    for side, s in (('r', 1), ('l', -1)):
        # Offset the two resting feet fore and aft. The idle layer is still active at full walk.
        rest = step(*feet[side], 0.25, drop, 0, 0)
        stagger = 3.2 * s
        rest = (rest[0] + stagger, rest[1], rest[2] - stagger)
        if walk:
            angles = step(
                *feet[side],
                (time + (0 if s == 1 else 0.5)) % 1,
                drop + travel,
                length * style.stride,
                length * min(0.125, 0.38 * style.stride),
            )
            for k, angle, base in zip(('leg_', 'shin_', 'foot_'), angles, rest):
                pose[k + side] = (angle - base, 0, 0)
        else:
            pose['leg_' + side] = (rest[0], -s * 3, s * style.spread)
            pose['shin_' + side] = (rest[1], 0, 0)
            pose['foot_' + side] = (rest[2], 0, -s * style.spread)


def sample(name, bones, feet, walk, time):
    style = STYLES[name]
    t = time * tau
    rest = 1 - walk
    infected = name.startswith('zombie_')
    lean, bias, cant = style.torso
    beat, breath, pulse = cos(t), sin(t), sin(2 * t - 0.4)
    glance = max(0, sin(t - 1.1)) ** (8 if infected else 3)
    turn = (1 if bias < 0 else -1) * glance
    pose = {}
    if feet:
        gait(pose, style, feet, time, walk)
    elif name == 'zombie_skell':
        pose['root'] = (0.7 * breath, rest * (2.35 + 1.28 * breath) + walk * 0.58 * pulse, 0)
    elif name == 'zombie_cubbie':
        pose['root'] = (0.29 * walk * breath, 0, 0)
        for side, s in [('r', 1), ('l', -1)]:
            pose['leg_' + side] = (walk * s * 9 * beat, 0, s * rest * 1.5)
    # Abbie is rooted in a split mass and sways from the chest; no floating or bent hem.
    if walk:
        pose['chest'] = (-3 + 1.3 * pulse, (7 if infected else 4) * beat, -2.5 * breath)
        pose['head'] = (2 - 0.94 * pulse, -3.4 * beat, 1.9 * breath)
    else:
        pose['chest'] = (lean + 1.6 * breath + 0.55 * pulse, bias + 1.8 * beat, 1.3 * sin(t + 0.5))
        pose['head'] = (
            -0.68 * lean + 1.9 * beat + glance * (6 if infected else 1),
            -0.74 * bias - 1.5 * beat + turn * (13 if infected else 9),
            cant + 2 * sin(t - 0.45) - turn * (7 if infected else 2),
        )
    pose['coat'] = (-4 * walk + 1.1 * pulse, 1.7 * beat, 1.1 * breath)
    if name == 'survivor_thavel':
        pose['coat'] = (4.7 * walk + 0.75 * pulse, 1.8 * beat, 1.3 * breath)
    pose['tail'] = (-8 * rest - 7 * walk + 6 * breath, 9 * sin(t - 0.8), 8 * sin(t - 1.2))
    pose['sprout'] = (4 * sin(t - 0.6), 0, 4.1 * sin(t - 1.2))
    for side, s, arm in [('r', 1, style.right), ('l', -1, style.left)]:
        x, z, ex, ez, swing = arm
        wave = t + 0.38 * s
        # Large equipment moves from the shoulder. No extra elbow pump on locked grips.
        swing_x = -s * swing * cos(t - 0.18) * walk
        drift = min(1, swing / 10)
        lift = 0
        if name == 'zombie_lana':
            lift = max(0, sin(t + s * 1.5)) ** 3 * rest
        elif name in ('zombie_edward', 'zombie_oliver', 'zombie_petunia'):
            lift = max(0, cos(2 * t + s * 1.2)) ** 6 * rest * 0.54
        shoulder, elbow = YAW.get((name, side), (0, 0))
        pose['arm_' + side] = (
            x * rest + swing_x + rest * (2 * sin(wave) + 8 * lift),
            shoulder * rest,
            z * rest + s * (1.35 * sin(wave - 0.4) + 3 * lift),
        )
        if name != 'zombie_skell':
            pose['fore_' + side] = (
                ex * rest + drift * (2 * cos(wave - 0.5) + walk * (4 - 4 * s * cos(t - 0.64))) + lift * 19,
                elbow * rest,
                ez * rest + drift * s * 1.6 * cos(wave - 0.7),
            )
        pose['hand_' + side] = (
            drift * 3.1 * sin(wave - 0.85) - lift * 16,
            drift * 3 * beat + s * lift * 13,
            drift * 2.5 * sin(wave - 1),
        )
        pose['hair_' + side] = (
            1.9 * sin(t - 0.85),
            1.2 * beat,
            s * (1.4 + 1.7 * breath) * rest + 2.5 * sin(t - 0.75) * walk,
        )
        pose['ear_' + side] = (5 * sin(t - 0.83 * s), s * 3 * beat, -s * (12 * rest + 4 * cos(t - 0.5 * s)))
        # Narrow the expression on a glance, then relax one side first.
        pose['lid_' + side] = (
            0,
            0,
            s * rest * (1.85 * sin(t - 0.42 * s) + 8 * glance) + s * walk * (3 + pulse),
        )
        pose['jaw_' + side] = (2 - 22 * max(0, sin(t + 1.5 * s - 0.53)) ** 3, 0, 4 * sin(t - 0.1 * s))
        pose['coat_' + side] = (
            -5 * walk + 1.8 * sin(t - 0.54) + s * walk * 5.5 * cos(t - 0.53),
            1.6 * beat,
            s * (2 * rest + 2.5 * walk + 1.6 * sin(t - 0.48)),
        )
        if name in ('zombie_zip', 'zombie_skell'):
            # Keep the wings behind the shoulders. Their tips open after the upstroke.
            flap = sin(t - 0.72) + 0.22 * sin(2 * t - 0.8)
            wide = name == 'zombie_skell'
            pose['wing_' + side] = (
                -6 * rest + 2 * beat,
                -s * (14 * rest + 6 * walk + 5 * flap),
                s * ((12 if wide else 8) * rest + 4 * walk + (6 if wide else 3) * flap),
            )
    if name == 'survivor_grace':
        pose['hand_r'] = (-141 * rest - 1.8 * breath, -42 * rest, 7 * rest - 3 * glance * rest)
    elif name == 'survivor_lizzy':
        pose['hand_r'] = (-26 * rest + 2 * beat, -8 * rest, 0)
    elif name == 'survivor_kevin':
        pose['hand_r'] = (-37 * rest, 9 * rest, -10 * rest + 2.3 * beat)
    elif name == 'survivor_demi':
        pose['hand_l'] = (-8 * rest - 2 * beat, 3 * rest, 9 * rest)
    elif name == 'survivor_bubble':
        pose['hand_r'] = (-14 * rest - 2 * beat, 0, -11 * rest)
    elif name == 'survivor_circle':
        pose['weapon'] = (-4 * rest + 1.3 * sin(4 * t), 0, 4 * rest + 0.5 * cos(6 * t))
    elif name == 'survivor_bloomie':
        pose['weapon_l'] = (-4 * rest + 1.8 * beat, 0, 3 * rest)
    elif name == 'zombie_lana':
        for side, s in [('r', 1), ('l', -1)]:
            x = -sum(pose[k][0] for k in ('chest', 'arm_' + side, 'fore_' + side))
            pose['hand_' + side] = (x + 7 * rest + 5 * sin(t + 0.9 * s), s * 12 * breath, s * rest * 3)
    elif name == 'zombie_robby':
        # Counter-rotate the fork at the hand so its long shaft stays upright.
        pose['hand_r'] = (
            -sum(pose[k][0] for k in ('chest', 'arm_r', 'fore_r')) - 4 * rest + 2 * beat,
            0,
            -14 * rest + 1.7 * breath,
        )
    return {k: v for k, v in pose.items() if k in bones and (k == 'root' or bones[k]['children'])}


def animate(d, name):
    bones = {b['name']: b for b in groups(d['outliner'])}
    cubes = {e['uuid']: e for e in d['elements']}
    feet = {side: foot_geometry(bones, cubes, side) for side in ('r', 'l')} if STYLES[name].stride else {}
    for clip in d['animations']:
        if clip['name'] not in ('idle', 'walk'):
            continue
        walk = int(clip['name'] == 'walk')
        # Keep the saw's paired tooth translation tracks and preserve their loops.
        teeth = {k: v for k, v in clip['animators'].items() if v['name'].startswith('chain_teeth_')}
        old = clip['length']
        if not walk:
            clip['length'] = STYLES[name].seconds
        for a in teeth.values():
            for key in a['keyframes']:
                key['time'] = round(key['time'] * clip['length'] / old, 6)
        write_cycle(clip, bones, lambda time, w=walk: sample(name, bones, feet, w, time))
        # Chest pivots are halfway up the rib cage on this rig. Turn around the waist
        # for these two clips so the bottom of the jacket doesn't slide off the hips.
        chest = clip['animators'][bones['chest']['uuid']]['keyframes']
        pivot = bones['body']['origin']
        for k in list(chest):
            rot = k['data_points'][0]
            point = about(pivot, bones['chest']['origin'], [rot[c] for c in 'xyz'])
            offset = {c: round(a - b, 4) for c, a, b in zip('xyz', pivot, point)}
            chest.append(
                dict(
                    k,
                    channel='position',
                    data_points=[offset],
                    uuid=str(uuid.uuid5(uuid.UUID(k['uuid']), 'waist')),
                )
            )
        if name == 'survivor_thavel' and walk:
            # The forward knee pushes out the full skirt between heel strikes.
            hem = clip['animators'][bones['coat']['uuid']]['keyframes']
            for k in list(hem):
                t = tau * k['time'] / clip['length']
                hem.append(
                    dict(
                        k,
                        channel='scale',
                        data_points=[{'x': 1.02, 'y': 1, 'z': round(1.1 + 0.1 * sin(t) ** 2, 4)}],
                        uuid=str(uuid.uuid5(uuid.UUID(k['uuid']), 'hem')),
                    )
                )
        clip['animators'].update(teeth)


if __name__ == '__main__':
    for name in STYLES:
        path = MODELS / (name + '.bbmodel')
        model = json.loads(path.read_bytes())
        animate(model, name)
        path.write_bytes(json.dumps(model, ensure_ascii=False, separators=(',', ':')).encode())
