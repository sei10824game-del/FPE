"""Geometry and movement regressions for the shipped documents. Stdlib only."""

import itertools
import json
import unittest
from pathlib import Path

from connectivity import about, components
from paper_steps import STYLE

MODELS = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/fpe/bbmodels'


def groups(nodes):
    for b in nodes:
        if isinstance(b, dict):
            yield b
            yield from groups(b['children'])


def values(track):
    return [tuple(k['data_points'][0][a] for a in 'xyz') for k in track['keyframes']]


class PaperTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.models = {
            name: json.loads((MODELS / (name + '.bbmodel')).read_text(encoding='utf8')) for name in STYLE
        }

    def test_volumes_and_pivots(self):
        for name, d in self.models.items():
            with self.subTest(name=name):
                tree = list(groups(d['outliner']))
                ids = [e['uuid'] for e in d['elements']]
                self.assertEqual(len(set(ids)), len(ids))
                self.assertCountEqual(
                    ids, [child for b in tree for child in b['children'] if isinstance(child, str)]
                )
                bones = {b['uuid']: b['name'] for b in tree}
                for a in d['animations']:
                    for key, track in a['animators'].items():
                        self.assertEqual(bones[key], track['name'])
                for e in d['elements']:
                    self.assertTrue(all(x < y for x, y in zip(e['from'], e['to'])))
                    for f in e['faces'].values():
                        x, y, u, v = f['uv']
                        self.assertTrue(
                            0 <= x < u <= d['resolution']['width'] and 0 <= y < v <= d['resolution']['height']
                        )
                # Lana intentionally has a hollow collar instead of a head.
                part = {
                    'host_lana': 'tapered_jumpsuit',
                    'host_oliver': 'haunted_face',
                    'host_edward': 'skull',
                }.get(
                    name,
                    'face'
                    if name.startswith('paperblight') and name != 'paperblight_claire'
                    else 'head_volume',
                )
                panel = [
                    e
                    for e in d['elements']
                    if e['name'].split('_curve_')[0] == part
                    or (part in ('head_volume', 'tapered_jumpsuit') and e['name'].startswith(part + '_'))
                ]
                width, depth = [
                    max(e['to'][i] for e in panel) - min(e['from'][i] for e in panel) for i in (0, 2)
                ]
                self.assertGreater(depth / width, 0.6 if name == 'host_lana' else 0.74)

    def test_connected_parts_and_front_view(self):
        for name, model in self.models.items():
            with self.subTest(name=name):
                clusters = components(model, margin=0.15)
                self.assertEqual(len(clusters), 1, clusters[1:])
        cards = {e['name']: e['origin'][0] for e in self.models['host_thavel']['elements']}
        self.assertGreater(cards['headband_A'], cards['headband_B'])
        self.assertGreater(cards['headband_B'], cards['headband_C'])

        phase = self.models['paperblight_phase2']
        bones = {b['name']: b['origin'] for b in groups(phase['outliner'])}
        idle = next(a for a in phase['animations'] if a['name'] == 'idle')
        tracks = {b['name']: values(b) for b in idle['animators'].values()}
        for i in range(len(tracks['chest'])):
            hands = []
            for suffix in ('0_l', '1_l'):
                p = bones['hand_' + suffix]
                for k in ('fore_' + suffix, 'arm_' + suffix, 'chest'):
                    p = about(p, bones[k], tracks[k][i])
                hands.append(p)
            self.assertGreater(hands[0][1] - hands[1][1], 9)

    def test_heel_to_toe_support(self):
        for name, d in self.models.items():
            bones = {b['name']: b for b in groups(d['outliner'])}
            cubes = {e['uuid']: e for e in d['elements']}
            loops = {
                a['name']: {b['name']: values(b) for b in a['animators'].values()}
                for a in d['animations']
                if a['name'] in ('walk', 'idle')
            }
            for loop in loops.values():
                for track in loop.values():
                    self.assertEqual(track[0], track[-1], name)
            walk = loops['walk']
            for side, phase in [('r', 0), ('l', 10)]:
                with self.subTest(name=name, side=side):
                    chain = ['foot_' + side, 'shin_' + side, 'thigh_' + side]
                    sole = [
                        p
                        for uid in bones[chain[0]]['children']
                        if isinstance(uid, str)
                        for p in itertools.product(*zip(cubes[uid]['from'], cubes[uid]['to']))
                    ]
                    self.assertTrue(sole)
                    self.assertTrue(any(isinstance(uid, str) for uid in bones[chain[1]]['children']))
                    ys = []
                    for i in range(20):
                        j = (i + phase) % 20
                        self.assertLessEqual(walk[chain[1]][j][0], 0, 'knee bent backwards')
                        points = sole
                        for k in chain:
                            points = [about(p, bones[k]['origin'], walk[k][j]) for p in points]
                        ys.append(min(p[1] for p in points) + walk['root'][j][1])
                    self.assertLess(max(abs(h) for h in ys[:11]), 0.05, ys)
                    self.assertGreater(ys[15], 0.65, ys)
                    self.assertGreaterEqual(min(ys), -0.05, ys)


if __name__ == '__main__':
    unittest.main()
