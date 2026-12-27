"""Geometry and combined idle + walk checks against the actual shipped Zombie AU rigs."""

import itertools
import json
import math
import unittest

from connectivity import about, components
from zombie_motion import MODELS, STYLES, groups


def keys(clip, bone, channel='rotation'):
    track = clip['animators'].get(bone['uuid'], {})
    return [
        tuple(k['data_points'][0][c] for c in 'xyz')
        for k in track.get('keyframes', [])
        if k['channel'] == channel
    ]


class ZombieMotionTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.models = {name: json.loads((MODELS / (name + '.bbmodel')).read_bytes()) for name in STYLES}

    def test_geometry_and_attachments(self):
        for name, d in self.models.items():
            with self.subTest(name=name):
                tree = list(groups(d['outliner']))
                cubes = [e['uuid'] for e in d['elements']]
                self.assertEqual(len(cubes), len(set(cubes)))
                self.assertCountEqual(cubes, [e for g in tree for e in g['children'] if isinstance(e, str)])
                self.assertEqual(len(components(d, margin=0.15)), 1)
                for e in d['elements']:
                    self.assertTrue(all(a < b for a, b in zip(e['from'], e['to'])), e['name'])
                    for f in e['faces'].values():
                        x, y, u, v = f['uv']
                        self.assertTrue(
                            0 <= x < u <= d['resolution']['width'] and 0 <= y < v <= d['resolution']['height']
                        )

    def test_loop_seams_and_waist_anchor(self):
        for name, d in self.models.items():
            bones = {b['name']: b for b in groups(d['outliner'])}
            waist = bones['body']['origin']
            chest = bones['chest']
            for clip in d['animations'][:2]:
                with self.subTest(name=name, clip=clip['name']):
                    self.assertIn(clip['name'], ('idle', 'walk'))
                    for uid, track in clip['animators'].items():
                        bone = bones[track['name']]
                        self.assertEqual(uid, bone['uuid'])
                        for channel in {k['channel'] for k in track['keyframes']}:
                            values = keys(clip, bone, channel)
                            self.assertEqual(values[0], values[-1], (bone['name'], channel))
                    angles, offsets = keys(clip, chest), keys(clip, chest, 'position')
                    self.assertEqual(len(angles), len(offsets))
                    self.assertGreater(len(angles), 10)
                    for rot, shift in zip(angles, offsets):
                        point = about(waist, chest['origin'], rot)
                        self.assertLess(math.dist(waist, [p + s for p, s in zip(point, shift)]), 0.001)

    def test_tools_clear_the_torso(self):
        # Test the wardrobe and weapon together, with both animation layers running at independent phases.
        for name, side, weapon, part in (
            ('grace', 'r', 'weapon', 'barrel_muzzle'),
            ('circle', 'l', 'weapon', 'chain_outer_track_0_0'),
            ('bloomie', 'l', 'weapon_l', 'massive_cleaver_blade'),
        ):
            d = self.models['survivor_' + name]
            bones = {g['name']: g for g in groups(d['outliner'])}
            unit = bones['head']['origin'][1] / 26
            tip = max((e for e in d['elements'] if e['name'].startswith(part)), key=lambda e: e['to'][1])
            centre = [(a + b) * 0.5 for a, b in zip(tip['from'], tip['to'])]
            parents = {v['uuid']: g for g in bones.values() for v in g['children'] if isinstance(v, dict)}
            g = bones[weapon]
            self.assertIn(tip['uuid'], g['children'])
            chain = []
            while g['name'] != 'chest':
                chain.append((g['origin'], [keys(c, g) or [(0, 0, 0)] * 21 for c in d['animations'][:2]]))
                g = parents[g['uuid']]
            for i, j in itertools.product(range(20), range(-1, 20)):
                p = centre
                for pivot, (idle, walk) in chain:
                    rot = idle[i] if j < 0 else [a + b for a, b in zip(idle[i], walk[j])]
                    p = about(p, pivot, rot)
                self.assertGreater(p[0] * (1 if side == 'r' else -1) / unit, 5.7, (name, i, j))
                self.assertGreater(p[1] / unit, 0.4 if name == 'circle' else 22, (name, i, j))

    def test_saw_teeth_and_expressive_joints(self):
        for clip in self.models['survivor_circle']['animations'][:2]:
            teeth = [
                keys(clip, b, 'position')
                for b in groups(self.models['survivor_circle']['outliner'])
                if b['name'].startswith('chain_teeth_')
            ]
            self.assertEqual(len(teeth), 2)
            self.assertGreater(len(set(teeth[0])), 1)
            self.assertEqual([v[1] for v in teeth[0]], [-v[1] for v in teeth[1]])
        for who, joint in [
            ('petunia', 'ear_r'),
            ('lana', 'jaw_l'),
            ('abbie', 'sprout'),
            ('skell', 'wing_l'),
            ('zip', 'wing_r'),
        ]:
            d = self.models['zombie_' + who]
            group = next(b for b in groups(d['outliner']) if b['name'] == joint)
            self.assertTrue(group['children'])
            for clip in d['animations'][:2]:
                self.assertGreater(len(set(keys(clip, group))), 5)

    def test_fringes_and_lids_respect_visible_eyes(self):
        # Right and left refer to the character. Keep patches, hair and medical gear clear.
        exposed = {'alice': '', 'bloomie': '', 'sasha': 'r', 'lizzy': 'l', 'riley': 'r', 'oliver': 'r'}
        for name, d in self.models.items():
            if not name.startswith('survivor_'):
                continue
            who = name.removeprefix('survivor_')
            lids = {b['name'][-1]: b for b in groups(d['outliner']) if b['name'].startswith('lid_')}
            with self.subTest(name=name):
                self.assertCountEqual(lids, exposed.get(who, 'rl'))
                for side, lid in lids.items():
                    self.assertTrue(lid['children'])
                    edge = next(e for e in d['elements'] if e['uuid'] == lid['children'][0])
                    low, high = [
                        about(
                            (edge['origin'][0], edge[k][1], edge['origin'][2]),
                            edge['origin'],
                            edge['rotation'],
                        )
                        for k in ('from', 'to')
                    ]
                    self.assertGreater(high[1], low[1])
                    self.assertGreater((high[0] - low[0]) * (1 if side == 'r' else -1), 0)
                    for clip in d['animations'][:2]:
                        self.assertGreater(len(set(keys(clip, lid))), 4)
                if who == 'alice':
                    self.assertTrue(any(e['name'].startswith('visible_smile_') for e in d['elements']))
                    self.assertFalse(
                        any(
                            'mask' in e['name'] or e['name'].startswith('exposed_lower_face_')
                            for e in d['elements']
                        )
                    )
