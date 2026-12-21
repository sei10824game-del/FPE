"""Forward-kinematic checks for relaxed teacher idle legs (stdlib only)."""
import math
import unittest
import itertools
import json
from pathlib import Path
from types import SimpleNamespace

from idle_pose import soft_knees
from connectivity import about


class IdlePoseTests(unittest.TestCase):
    def test_survivor_idle_boots_remain_separate_in_body_frame(self):
        models = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/fpe/bbmodels'
        names = ('alice', 'grace', 'demi', 'riley', 'lizzy', 'kevin', 'oliver')
        for name in names:
            with self.subTest(character=name):
                model = json.loads((models / ('survivor_' + name + '.bbmodel')).read_text())
                idle = next(a for a in model['animations'] if a['name'] == 'idle')
                tracks = {a['name']: a['keyframes'] for a in idle['animators'].values()}
                chains = {}
                def visit(nodes, chain):
                    for node in nodes:
                        if isinstance(node, dict):
                            visit(node['children'], [node] + chain)
                        else:
                            chains[node] = chain
                visit(model['outliner'], [])
                times = sorted({k['time'] for k in tracks['leg_r'] if k['channel'] == 'rotation'})
                for time in times:
                    bounds = {}
                    for side in ('r', 'l'):
                        cube = next(e for e in model['elements'] if e['name'] == 'boot_sole_' + side)
                        inflate = cube.get('inflate', 0)
                        points = list(itertools.product(*[(cube['from'][i]-inflate, cube['to'][i]+inflate) for i in range(3)]))
                        points = [about(p, cube['origin'], cube['rotation']) for p in points]
                        for bone in chains[cube['uuid']]:
                            if bone['name'] == 'body':
                                break  # Common torso transform cannot separate intersecting boots.
                            keys = [k for k in tracks.get(bone['name'], []) if k['channel'] == 'rotation' and k['time'] == time]
                            self.assertTrue(keys, 'Expected an authored idle joint key')
                            dp = keys[0]['data_points'][0]
                            angles = [bone['rotation'][i]+float(dp.get(c,0)) for i,c in enumerate(('x','y','z'))]
                            points = [about(p, bone['origin'], angles) for p in points]
                        bounds[side] = (min(p[0] for p in points), max(p[0] for p in points))
                    self.assertGreater(bounds['r'][0]-bounds['l'][1], .02,
                                       'Idle soles overlap at time ' + str(time))

    def test_feet_stay_level_and_planted_between_keys(self):
        for rig in ((7.4, 7.5, 6, 10), (6, 5.4, 10, 16), (7.2, 6.6, 5, 9)):
            with self.subTest(rig=rig):
                animation = SimpleNamespace(tr={})
                soft_knees(animation, *rig)
                upper, lower, *_ = rig
                heights = []
                for side in ("r", "l"):
                    tracks = [animation.tr[b + "_" + side]["rotation"] for b in ("leg", "shin", "foot")]
                    for track in tracks:
                        self.assertEqual(track[0][1:], track[-1][1:])
                    for i in range(len(tracks[0]) - 1):
                        for step in range(21):
                            fraction = step / 20
                            angles = [track[i][1] * (1 - fraction) + track[i + 1][1] * fraction for track in tracks]
                            hip, knee, ankle = map(math.radians, angles)
                            self.assertAlmostEqual(hip + knee + ankle, 0, places=10)
                            forward = upper * math.sin(hip) + lower * math.sin(hip + knee)
                            self.assertLess(abs(forward), 0.002)
                            heights.append(upper * math.cos(hip) + lower * math.cos(hip + knee))
                self.assertLess(max(heights) - min(heights), 0.1)

    def test_preserves_other_tracks_and_channels(self):
        animation = SimpleNamespace(tr={"head": {"rotation": [(0, 2, 3, 4)]},
                                        "leg_r": {"position": [(0, 1, 0, 0)], "rotation": [(0, 0, 0, 0)]}})
        soft_knees(animation, 6, 5.4, 10, 16)
        self.assertEqual(animation.tr["head"]["rotation"], [(0, 2, 3, 4)])
        self.assertEqual(animation.tr["leg_r"]["position"], [(0, 1, 0, 0)])
        self.assertEqual(len(animation.tr["leg_r"]["rotation"]), 5)


if __name__ == "__main__":
    unittest.main()
