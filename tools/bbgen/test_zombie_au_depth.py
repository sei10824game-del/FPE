"""The Zombie AU cast must stay round: regenerating one without zombie_au_depth.py makes it a flat board again."""
import json
import unittest
from pathlib import Path

MODELS = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/fpe/bbmodels'
HEAD, TORSO, PONCHO = ('head_volume', .8), ('torso', .65), ('broad_poncho', .55)
# (part, least depth / width) for the models without the common head and torso, or with the torso hidden in a garment
SPECIAL = {'survivor_thavel': (HEAD, PONCHO), 'zombie_abbie': (('narrow_dark_face', .7), ('long_ragged_uniform', .7)),
           'zombie_cubbie': (('cat_hood', .7), ('long_dark_coat', .6)), 'zombie_edward': (HEAD, ('ragged_jacket', .6)),
           'zombie_robby': (HEAD, ('narrow_torso', .75)), 'zombie_skell': (('hood_', .6), ('tapered_trunk', .65)),
           'zombie_zip': (HEAD, ('torn_tunic', .5))}


class ZombieAuDepthTests(unittest.TestCase):
    def test_head_and_torso_have_volume(self):
        for group, count in (('survivor', 12), ('zombie', 9)):
            paths = sorted(MODELS.glob(group + '_*.bbmodel'))
            self.assertEqual(len(paths), count)
            for path in paths:
                cubes = json.loads(path.read_text())['elements']
                for part, share in SPECIAL.get(path.stem, (HEAD, TORSO)):
                    with self.subTest(model=path.stem, part=part):
                        es = [e for e in cubes if e['name'].startswith(part) and not e['name'].startswith(('hood_opening', 'hood_wrap'))]
                        size = [max(e['to'][i] for e in es) - min(e['from'][i] for e in es) for i in (0, 2)]
                        self.assertGreaterEqual(size[1] / size[0], share)


if __name__ == '__main__':
    unittest.main()
