"""The published combat motion must strike on the same ticks as the server."""

import json
import unittest
from typing import ClassVar

from combat_poses import MOVES, build
from surface_finish import MODELS
from zombie_motion import groups


class CombatPosesTest(unittest.TestCase):
    # Contact ticks include the guard interval and each pull, as well as damage.
    CONTACT: ClassVar[dict[str, set[int]]] = {
        "compass_rim": {20},
        "alphabet_beats": {11, 23, 35},
        "cleaver_lift": {12, 24},
        "book_riposte": {6, 15, 19},
        "wing_draft": {10, 14, 18, 27},
        "wing_cross": {21},
    }

    def test_shipped_clips_match_generator(self):
        for name in MOVES:
            with self.subTest(name=name):
                model = json.loads((MODELS / (name + ".bbmodel")).read_bytes())
                self.assertEqual(build(model, name), model)

    def test_contacts_and_recovery(self):
        self.assertEqual({move for move, _, _ in MOVES.values()}, set(self.CONTACT))
        for name, (move, duration, _) in MOVES.items():
            with self.subTest(move=move):
                model = json.loads((MODELS / (name + ".bbmodel")).read_bytes())
                bones = {g["uuid"]: g["name"] for g in groups(model["outliner"])}
                (clip,) = [a for a in model["animations"] if a["name"] == move]
                self.assertEqual(clip["loop"], "once")
                self.assertAlmostEqual(clip["length"] * 20, duration)
                keys = {}
                for bone, track in clip["animators"].items():
                    self.assertEqual(bones[bone], track["name"])
                    for frame in track["keyframes"]:
                        time = frame["time"] * 20
                        tick = round(time)
                        self.assertAlmostEqual(time, tick)
                        self.assertTrue(0 <= tick <= duration)
                        frames = keys.setdefault((bones[bone], frame["channel"]), {})
                        self.assertNotIn(tick, frames)
                        frames[tick] = frame["data_points"]
                for frames in keys.values():
                    self.assertEqual(frames[0], frames[duration])
                for joint in ("chest", "arm_r", "arm_l"):
                    self.assertTrue(self.CONTACT[move].issubset(keys[joint, "rotation"]))
