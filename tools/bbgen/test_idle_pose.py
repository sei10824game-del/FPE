"""Forward-kinematic checks for relaxed teacher idle legs (stdlib only)."""
import math
import unittest
from types import SimpleNamespace

from idle_pose import soft_knees


class IdlePoseTests(unittest.TestCase):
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
