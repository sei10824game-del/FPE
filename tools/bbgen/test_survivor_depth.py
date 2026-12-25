"""The survivors must stay round: regenerating one without survivor_depth.py makes it a flat board again."""
import json
import unittest
from pathlib import Path

MODELS = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/fpe/bbmodels'


class SurvivorDepthTests(unittest.TestCase):
    def test_head_and_torso_have_volume(self):
        paths = sorted(MODELS.glob('survivor_*.bbmodel'))
        self.assertEqual(len(paths), 12)
        for path in paths:
            cubes = json.loads(path.read_text())['elements']
            poncho = any(e['name'].startswith('broad_poncho') for e in cubes)  # hides the torso, so it carries the volume
            for part, share in (('head_volume', .8), ('broad_poncho', .55) if poncho else ('torso', .65)):
                with self.subTest(model=path.stem, part=part):
                    es = [e for e in cubes if e['name'].startswith(part)]
                    size = [max(e['to'][i] for e in es) - min(e['from'][i] for e in es) for i in (0, 2)]
                    self.assertGreaterEqual(size[1] / size[0], share)


if __name__ == '__main__':
    unittest.main()
