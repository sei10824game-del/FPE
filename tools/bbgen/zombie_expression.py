"""Folded paper lids, pointed fringes and expressions for the user-supplied Zombie AU cast."""

import itertools

INK = '0c1b20'
FOLD = '354b4d'
WHITE = 'f5f8ef'
PALE = 'ccd7d1'


def remove(s, *parts):
    drop = {e['uuid'] for e in s.d['elements'] if e['name'] in parts}
    s.d['elements'] = [e for e in s.d['elements'] if e['uuid'] not in drop]
    for bone in s.bones.values():
        bone['children'] = [v for v in bone['children'] if isinstance(v, dict) or v not in drop]


def scowl(s, side, rise, width=1.5, y=27.85, glass=False, spectral=False):
    """Build an eye from the inner corner out. Keep frame, pupil and moving upper edge separate."""
    sign = 1 if side == 'r' else -1
    x = sign * 1.05

    def point(f, h):
        return (x + sign * f * width, y + h)

    z = -2.55 if glass else -2.68
    lash = 'lid_line_' + side
    if spectral:
        # Narrow white glances through Thavel's existing dark band.
        s.bar('head', lash, point(-0.47, -0.16), point(0.29, 0.13), z, 0.21, 0.28, WHITE)
        s.spike('head', lash, point(0.24, 0.12), point(0.58, 0.31), z, 0.25, 0.29, WHITE)
    else:
        # A small wedge of white, a cut lower corner and tapered vertical pupils.
        s.bar('head', 'sclera', point(-0.38, -0.12), point(0.37, 0.09), z + 0.34, 0.46, 0.82, WHITE)
        s.bar('head', 'eye_corner', point(0.13, -0.21), point(0.39, 0.07), z - 0.04, 0.11, 0.17, FOLD)
        s.box(
            'head',
            'ink_pupil',
            (x - 0.045 * sign, y - 0.04, z - 0.12),
            (0.36 if glass else 0.44, 0.56, 0.19),
            INK,
            z=-sign * 6,
        )
        s.bar(
            'head',
            lash,
            point(-0.47, 0.19 - rise * 0.4),
            point(0.32, 0.19 + rise * 0.39),
            z - 0.26,
            0.21 if glass else 0.27,
            0.21,
            INK,
        )
        if not glass:
            s.spike(
                'head',
                lash,
                point(0.27, 0.19 + rise * 0.35),
                point(0.74, 0.23 + rise * 0.64),
                z - 0.26,
                0.29,
                0.23,
                INK,
            )
            s.box('head', 'pin_light', (x + 0.047 * sign, y - 0.04, z - 0.23), (0.103, 0.13, 0.063), WHITE)
        else:
            s.bar(
                'head',
                lash,
                point(0.27, 0.19 + rise * 0.34),
                point(0.48, 0.22 + rise * 0.56),
                z - 0.26,
                0.17,
                0.2,
                INK,
            )
    s.joint('head', 'lid_' + side, (x, y + 0.18, z - 0.21), (lash,))


def lip(s, points, z=-2.27, color=INK, weight=0.15):
    for i, (a, b) in enumerate(itertools.pairwise(points)):
        s.bar('head', 'lip_fold', a, b, z - 0.011 * i, weight, 0.42, color)


def survivors(s, who):
    # Set the cheeks on a diagonal instead of a square step at the chin.
    for e in s.d['elements']:
        if e['name'] == 'head_volume_0':
            for field in ('from', 'to', 'origin'):
                e[field][0] = round(e[field][0] * 0.71, 4)
    for k in (-1, 1):
        s.bar('head', 'jaw_fold', (k * 0.74, 25.23), (k * 1.84, 25.94), 0.02, 0.54, 3.11, PALE)
    if who in ('grace', 'demi', 'sasha', 'thavel', 'circle'):
        remove(s, 'eye_1', 'eye_-1', 'mouth')
    if who in ('kevin', 'lizzy', 'oliver'):
        remove(s, 'eye', 'angry_upper_lid')
    remove(s, 'mouth_line')
    if who == 'grace':
        scowl(s, 'r', 0.68, 1.54)
        scowl(s, 'l', 0.54, 1.51)
        lip(s, [(-0.87, 26.23), (-0.41, 26.46), (0.56, 26.42), (0.8, 26.34)])
        s.spike('hair', 'temple_lock', (-1.96, 30.51), (-2.34, 26.73), -1.93, 1.07, 1.33, 'acbebb')
        s.spike('hair', 'brow_lock', (-0.42, 30.49), (0.13, 27.34), -2.36, 0.87, 1.05, 'bac7c2')
    elif who == 'demi':
        scowl(s, 'r', 0.29, 1.19, 27.94, glass=True)
        scowl(s, 'l', 0.39, 1.19, 27.89, glass=True)
        s.spike('hair', 'brow_lock', (-0.54, 30.58), (-0.15, 28.08), -2.22, 0.86, 1.14, WHITE)
        s.bar('head', 'mask_fold', (-1.81, 27.19), (-0.01, 26.72), -2.48, 0.14, 0.54, 'ae8e4b')
        s.bar('head', 'mask_fold', (-0.01, 26.72), (1.86, 27.18), -2.49, 0.14, 0.54, 'ae8e4b')
    elif who == 'sasha':
        scowl(s, 'r', 0.46, 1.52)
        lip(s, [(-0.62, 26.27), (-0.19, 26.47), (0.71, 26.35)])
        s.spike('hair', 'temple_lock', (2.48, 30.21), (2.13, 26.84), -1.62, 0.88, 1.49, INK)
    elif who == 'thavel':
        remove(s, 'mask_eye_1', 'mask_eye_-1')
        scowl(s, 'r', 0.59, 1.58, spectral=True)
        scowl(s, 'l', 0.59, 1.58, spectral=True)
        lip(s, [(-0.83, 26.53), (-0.52, 26.27), (0.43, 26.24), (0.94, 26.34)], weight=0.17)
    elif who == 'circle':
        scowl(s, 'r', 0.78, 1.58, 27.78)
        scowl(s, 'l', 0.65, 1.56, 27.75)
        # Lift the corners of her open grin and retain the existing tooth.
        lip(
            s,
            [(-1.67, 27.04), (-1.07, 26.48), (-0.29, 26.39), (0.98, 26.49), (1.59, 26.82)],
            -2.09,
            INK,
            0.24,
        )
        s.spike('head', 'canine', (-0.85, 26.65), (-0.54, 26.14), -2.46, 0.41, 0.25, WHITE)
        s.spike('hair', 'cheek_lock', (2.39, 29.83), (2.32, 25.92), -1.71, 1.08, 1.38, INK)
    elif who == 'bloomie':
        # Eyes are concealed in the reference. Use the fringe and jaw for her expression.
        remove(s, 'mouth')
        s.spike('hair', 'knife_fringe', (-1.61, 30.45), (0.36, 26.72), -2.47, 1.79, 1.44, INK)
        s.spike('hair', 'knife_fringe', (0.33, 30.14), (1.83, 27.19), -2.29, 1.14, 1.43, '1a3131')
        lip(s, [(-0.93, 26.1), (-0.38, 26.36), (0.45, 26.26)], weight=0.17)
    elif who == 'alice':
        # One continuous grey face under the bangs. A separate cheek shell looked
        # like bandages under directional lighting, especially from the side.
        remove(s, *(e['name'] for e in s.d['elements'] if e['name'].startswith('exposed_lower_face_')))
        s.change('head_volume', tone='929baa')
        s.change('jaw_fold', tone='929baa')
        s.change('visible_smile', (0, -0.05, 0.26), tone='ffffff')
        s.spike('hair', 'blade_bang', (-1.91, 30.61), (-0.08, 26.86), -2.42, 1.66, 1.54, '764250')
        s.spike('hair', 'blade_bang', (0.48, 30.21), (1.38, 27.04), -2.39, 1.2, 1.37, '643944')
        s.spike('head', 'smile_corner', (-0.84, 26.25), (-1.47, 26.71), -2.07, 0.19, 0.28, WHITE)
        s.spike('head', 'smile_corner', (0.88, 26.29), (1.38, 26.59), -2.08, 0.16, 0.29, WHITE)
        for e in s.d['elements']:
            if e['name'].startswith('visible_smile_'):
                e['to'][2] = round(-1.89 * s.scale, 4)
    elif who == 'riley':
        # The old eye and damaged lens had concentric, coplanar rings. Rebuild a single
        # lens on the plate, keeping all the ink planes behind the diagonal crack.
        remove(s, 'eye')
        for j, width in enumerate((0.72, 1.14, 1.29, 1.14, 0.72)):
            s.box('head', 'lens_rim', (-1.05, 27.89 + (j - 2) * 0.254, -2.6), (width, 0.254, 0.22), INK)
        s.box('head', 'lens_glass', (-1.05, 27.89, -2.73), (0.77, 0.77, 0.16), '92b8ae', z=17)
        s.box('head', 'lens_core', (-1.05, 27.89, -2.82), (0.34, 0.51, 0.1), INK, z=-12)
        scowl(s, 'r', 0.88, 1.66)
        lip(s, [(-0.91, 26.08), (-0.4, 26.41), (0.26, 26.37), (0.97, 26.07)], weight=0.17)
        s.spike('hair', 'temple_lock', (1.92, 29.86), (2.43, 26.57), -1.66, 0.99, 1.52, '939fa3')
    elif who == 'bubble':
        # Her round, asymmetric eyes stay visible, with a tense upper contour.
        for k, side in [(1, 'r'), (-1, 'l')]:
            s.spike('head', 'lid_line_' + side, (k * 0.37, 28.38), (k * 2.12, 29.15), -2.4, 0.24, 0.38, INK)
            s.joint('head', 'lid_' + side, (k * 1.04, 28.65, -2.41), ('lid_line_' + side,))
        lip(s, [(-0.74, 25.72), (-0.24, 25.94), (0.62, 25.79)], -1.99)
    elif who == 'lizzy':
        scowl(s, 'l', 0.82, 1.54)
        s.bar('head', 'patch_edge', (0.36, 28.02), (1.92, 28.69), -2.8, 0.29, 0.31, INK)
        lip(s, [(-0.98, 26.05), (-0.67, 26.37), (0.53, 26.26), (0.78, 26.12)], weight=0.18)
    elif who == 'kevin':
        scowl(s, 'r', 0.44, 1.17, 27.71, glass=True)
        scowl(s, 'l', 0.31, 1.17, 27.79, glass=True)
        lip(s, [(-0.72, 26.19), (-0.18, 26.38), (0.67, 26.19)])
    elif who == 'oliver':
        scowl(s, 'r', 0.69, 1.65, 28)
        s.spike('hair', 'slashed_fringe', (-1.32, 30.08), (-2.04, 26.68), -2.06, 1.4, 1.47, WHITE)
        s.spike('hair', 'brow_lock', (-0.83, 30.11), (0.49, 27.39), -2.29, 1.08, 1.1, 'd9dfda')
        s.spike('head', 'grin_corner', (1.21, 26.52), (2.12, 26.97), -2.39, 0.3, 0.32, INK)


def zombies(s, who):
    # Keep the round infected eyes, goggles and single-eye silhouettes intact.
    if who == 'oliver':
        remove(s, 'mouth_line')
        lip(s, [(-1.02, 25.66), (-0.56, 26.03), (0.06, 25.82), (0.42, 25.99), (0.97, 25.73)], weight=0.18)
        for k in (-1, 1):
            s.spike('head', 'split_socket', (k * 0.52, 28.09), (k * 2.33, 28.92), -2.79, 0.27, 0.26, INK)
    elif who == 'zip':
        s.spike('head', 'slit', (0.38, 27.68), (2.11, 28.34), -2.78, 0.29, 0.21, INK)
        for k in (-1, 1):
            s.spike('head', 'outer_fang', (k * 1.84, 26.89), (k * 1.53, 25.84), -2.58, 0.31, 0.33, WHITE)
    elif who == 'edward':
        for k in (-1, 1):
            s.spike('head', 'rim_cut', (k * 0.49, 28.26), (k * 1.81, 28.94), -2.96, 0.17, 0.16, INK)
            s.spike('head', 'fang_hook', (k * 1.32, 26.82), (k * 1.63, 25.86), -2.41, 0.24, 0.32, '91e943')
    elif who == 'robby':
        s.spike('hair', 'hooked_lock', (-1.86, 30.17), (-0.17, 27.83), -2.19, 1.18, 1.07, INK)
    elif who == 'petunia':
        for k in (-1, 1):
            s.spike('head', 'eye_rim', (k * 0.6, 28.34), (k * 2.16, 29.26), -2.68, 0.28, 0.2, INK)
    elif who == 'cubbie':
        s.spike('hair', 'hood_point', (-0.38, 31.27), (-2.79, 29.77), -1.83, 0.7, 1.27, '203943')
