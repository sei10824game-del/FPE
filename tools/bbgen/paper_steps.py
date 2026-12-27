"""Locomotion clips for Paperblight. Coordinates are Blockbench pixels, +Y up, -Z forward."""

import uuid
from math import acos, atan2, cos, degrees, hypot, pi, radians, sin, tau

# Tempo in seconds, chest lean, head tilt, yaw bias, arm amplitude, stride / hip-to-ankle.
STYLE = {
    'paperblight': (4.4, -5, 7, 5, 10, 0.29),
    'paperblight_phase2': (3.2, -9, -9, -7, 12, 0.32),
    'paperblight_phase3': (5.2, -4, 3, 3, 7, 0.25),
    'host_lana': (4.2, -7, 0, -8, 12, 0.26),
    'host_edward': (3.6, -9, -6, 5, 16, 0.31),
    'host_oliver': (4.8, -6, 8, -4, 13, 0.29),
    'host_thavel': (5.4, -4, -3, -4, 8, 0.165),
    'host_zip': (3.8, -4, 5, 3, 10, 0.30),
    'paperblight_claire': (5.0, -2, -2, 1, 13, 0.30),
}


def step(hip, knee, ankle, sole, t, drop, reach, clearance):
    """Two-link sagittal IK. The sole rolls from heel to toe, then clears the floor on its return."""
    back, front = sole
    if t <= 0.5:
        x = 1 - 4 * t
        lift = 0
        roll = 9 * max(x, 0) ** 3 - 14 * max(-x, 0) ** 3
    else:
        u = 2 * t - 1
        # Match the support velocity at both ends; no sudden reversal at toe-off.
        x = -1 - 2 * u + 12 * u * u - 8 * u**3
        lift = clearance * sin(pi * u) ** 2
        roll = -14 + 23 * u * u * (3 - 2 * u) - 18 * sin(pi * u) ** 2
    pitch = radians(roll)
    height = ankle[1] * cos(pitch) + (back if roll > 0 else front) * sin(pitch)
    fwd, down = reach * x - ankle[2] + hip[2], hip[1] - drop - height - lift
    a, b = (atan2(p[2] - q[2], p[1] - q[1]) for p, q in [(hip, knee), (knee, ankle)])
    l1, l2 = (hypot(p[1] - q[1], p[2] - q[2]) for p, q in [(hip, knee), (knee, ankle)])
    bend = acos(max(-1, min(1, (down * down + fwd * fwd - l1 * l1 - l2 * l2) / (2 * l1 * l2))))
    thigh = atan2(fwd, down) + atan2(l2 * sin(bend), l1 + l2 * cos(bend))
    return degrees(thigh - a), degrees(a - b - bend), degrees(pitch - thigh + bend + b)


def locomotion(name, bones, soles, walking, time):
    _duration, lean, tilt, bias, swing, stride = STYLE[name]
    t = time * tau
    wave, breath, pulse = cos(t), sin(t), sin(t * 2 - 0.45)
    # Walking is added to the entire idle layer by BbModel. Keep all gait tracks additive.
    walk = int(walking)
    rest = 1 - walk
    pose = {}
    hip, _knee, ankle = (bones[b + '_r']['origin'] for b in ('thigh', 'shin', 'foot'))
    length = hip[1] - ankle[1]
    if walking:
        drop = length * (0.015 + (0.5 * stride**2 + 0.006) * wave**2)
        pose['root'] = (0.026 * length * breath, -drop, 0)
        pose['chest'] = (-3 + 1.2 * pulse, 5 * wave, -2.7 * breath)
        pose['head'] = (1.8 - 0.82 * pulse, -3.8 * wave, 1.9 * breath)
        for side, delta in (('r', 0), ('l', 0.5)):
            origins = [bones[b + '_' + side]['origin'] for b in ('thigh', 'shin', 'foot')]
            angles = step(
                *origins,
                soles[side],
                (time + delta) % 1,
                drop,
                length * stride,
                length * min(0.11, stride * 0.37),
            )
            for part, angle in zip(('thigh', 'shin', 'foot'), angles):
                pose[part + '_' + side] = (angle, 0, 0)
    else:
        # A short glance, held before returning. Lana looks with her puppets.
        glance = max(0, sin(t - 1.2)) ** 4
        pose['chest'] = (lean + 1.6 * breath + 0.45 * pulse, bias + 2 * wave, 0.92 * sin(t + 0.55))
        pose['head'] = (
            -lean * 0.62 + 1.8 * cos(t - 0.4),
            -bias * 0.65 + 8 * glance - 1.9 * wave,
            tilt + 2.2 * sin(t - 0.6) - 3 * glance,
        )
        if name == 'host_lana':
            pose['head'] = (0, 0, 0)
    pose['sprout'] = (2.8 * sin(t - 0.7), 1.4 * wave, 3.7 * sin(t - 1.2))
    pose['ornament'] = (1.7 * cos(t - 0.6), 2 * breath, 2.4 * sin(t - 0.9))
    pose['nape'] = (-2 * rest + 2.1 * sin(t - 0.95), 1.1 * wave, 1.6 * sin(t - 0.45))
    pose['hair'] = (1.8 * sin(t - 0.8), 2.9 * sin(t - 1.1), 1.5 * wave)
    pose['skirt'] = (1.6 * rest + walk * (1.3 + 0.9 * pulse), 2.6 * cos(t - 0.62), 1.2 * sin(t - 0.9))
    pose['tunic'] = (-1.8 * rest + 1.2 * pulse, -2.7 * cos(t - 0.4), 1.6 * sin(t - 0.8))
    pose['tail'] = (-10 * rest + 6 * sin(t - 0.6), 8 * wave, 9 * breath)
    pose['tail_tip'] = (-5 * rest + 7 * sin(t - 1.1), 5 * sin(t - 0.5), 12 * sin(t - 1.3))

    for side, s in (('r', 1), ('l', -1)):
        pose['hair_' + side] = (2 * sin(t - 0.8), 1.7 * wave, 1.8 * sin(t - 0.65) + s * 1.1 * breath)
        # Fold towards the back rather than clapping both wings in the same direction.
        flap = sin(t - 0.46) + 0.25 * sin(2 * t - 0.7)
        pose['wing_' + side] = (
            1.7 * pulse,
            -s * ((17 if name == 'host_zip' else 14) * rest + 6 * walk + 7 * flap),
            s * (3.7 * wave - 1.7 * walk),
        )
        if name in ('paperblight', 'paperblight_phase2', 'paperblight_phase3'):
            for i in range(3):
                k = str(i) + '_' + side
                a = t - 0.86 * i + 0.32 * s
                curl = max(0, sin(a - 1.1)) ** 3
                # Keep the little left hand clear of the large claw below it in front view.
                separate = rest if name == 'paperblight_phase2' and k == '0_l' else 0
                pose['arm_' + k] = (
                    2 * cos(a) - s * walk * swing * cos(a),
                    s * (4 * rest + 3 * sin(a)),
                    s * (3.1 * sin(a) + 1.7 * walk * pulse) - 23 * separate,
                )
                pose['fore_' + k] = (
                    2.8 * sin(a - 0.65),
                    s * (5 * rest + 3 * cos(a - 0.64)),
                    s * 3.4 * sin(a - 0.52) - 11 * separate,
                )
                pose['hand_' + k] = (
                    4 * cos(a - 0.9),
                    s * (3 * rest + 6 * sin(a - 0.92)),
                    s * 5 * sin(a - 0.85),
                )
                pose['digits_' + k] = (0, s * (5 * rest + 14 * curl), s * 3.8 * sin(a - 1.2))
            continue
        pendulum = -s * swing * cos(t - 0.2) * walk
        arm = (pendulum + s * 2.1 * wave, s * 3 * rest, s * (1.4 * rest + 1.7 * sin(t - 0.25)))
        fore = (rest * 6 + walk * (4 - 4 * s * cos(t - 0.65)), s * 1.8 * breath, 2 * wave)
        hand = (3 * sin(t - 0.9), s * 4 * wave, 2.4 * sin(t - 1.1))
        if name == 'host_lana':
            # Stagger the puppet turns and open the jaws after each wrist lift.
            a = t + (0 if s < 0 else 2.6)
            look = max(0, sin(a - 0.45)) ** 3
            arm = (0.57 * pendulum + 2 * wave, s * (5 * rest + 3 * sin(a)), s * (3.5 * rest + 3 * sin(a)))
            fore = (
                rest * (11 if s > 0 else 4) + 5 * cos(a - 0.5),
                s * (rest * 8 + 4 * wave),
                s * (2 + 5 * sin(a - 0.32)),
            )
            hand = (-7 * rest - 5 * cos(a - 0.7), s * (12 * look + 2 * wave), 5 * sin(a - 0.9))
            pose['jaw_' + side] = (-3 * rest - 17 * look, 0, 0)
        elif name == 'host_edward':
            arm = (pendulum - 6 * rest, s * 3 * rest, s * (3 * sin(t + 0.42) + 3 * rest))
            fore = (rest * (14 + 6 * s) + 4 * sin(t - 0.42), s * (6 * rest + 4 * wave), s * 3 * breath)
            pose['jaw_' + side] = (4 * breath, 0, s * (4 * rest + 5 * sin(t - 0.6)))
        elif name == 'host_oliver':
            fore = (rest * (13 + 6 * s) + 3 * sin(t - 0.46), s * 4 * wave, s * 2 * sin(t - 0.52))
            hand = (-4 * rest + 4 * sin(t - 0.85), s * 5 * sin(t - 0.63), s * (4 * rest + 3 * sin(t - 0.8)))
        elif name in ('host_zip', 'host_thavel'):
            arm = (
                0.66 * pendulum + 2 * breath,
                s * (8 * rest + 3 * wave),
                s * (3.2 * sin(t - 0.44) + 1.2 * rest),
            )
            fore = (5 * rest + 2.6 * breath, s * (7 * rest + 4 * cos(t - 0.48)), s * 3.3 * sin(t - 0.71))
        elif name == 'paperblight_claire':
            arm = (pendulum + 1.1 * wave, s * 1.4 * rest, s * (0.8 * rest + 1.2 * breath))
            fore = (3 * rest + walk * (4 - 4 * s * cos(t - 0.65)), 0, 1.4 * wave)
        pose['arm_' + side], pose['fore_' + side], pose['hand_' + side] = arm, fore, hand
        pose['digits_' + side] = (4 * rest + 5 * sin(t - 1.4), s * 2 * wave, s * 4 * sin(t - 1.2))
    return {k: v for k, v in pose.items() if k in bones}


def animate(model, name, bones):
    lookup = {e['uuid']: e for e in model['elements']}
    soles = {}
    for side in ('r', 'l'):
        foot = bones['foot_' + side]
        lo = [lookup[e] for e in foot['children'] if isinstance(e, str) and lookup[e]['from'][1] < 0.1]
        soles[side] = (
            max(e['to'][2] for e in lo) - foot['origin'][2],
            min(e['from'][2] for e in lo) - foot['origin'][2],
        )
    for a in model['animations']:
        if a['name'] not in ('walk', 'idle'):
            continue
        walking = a['name'] == 'walk'
        if not walking:
            a['length'] = STYLE[name][0]
        write_cycle(a, bones, lambda t: locomotion(name, bones, soles, walking, t))


def write_cycle(a, bones, sample):
    # 20 samples give both leading legs their own heel/flat/toe keys and matching loop tangents.
    a['animators'] = {}
    for i in range(21):
        pose = sample((i % 20) / 20)
        for k, v in pose.items():
            key = bones[k]['uuid']
            track = a['animators'].setdefault(key, {'name': k, 'type': 'bone', 'keyframes': []})
            track['keyframes'].append(
                {
                    'channel': 'position' if k == 'root' else 'rotation',
                    'data_points': [dict(zip('xyz', [round(x, 4) for x in v]))],
                    'uuid': str(uuid.uuid5(uuid.UUID(a['uuid']), f'{k}/{i}')),
                    'time': round(i * a['length'] / 20, 5),
                    'color': -1,
                    'interpolation': 'catmullrom',
                }
            )
