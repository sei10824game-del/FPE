"""Checks on exported assets, including rigs with non-standard leg hierarchies."""

import json
import math
import unittest

from cast_motion import CAST
from connectivity import components
from surface_finish import MANIFEST, MODELS, digest, layout_digest
from zombie_motion import groups


class CastDetailTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.models = {name: json.loads((MODELS / (name + ".bbmodel")).read_bytes()) for name in CAST}

    def test_fold_geometry(self):
        manifest = json.loads(MANIFEST.read_bytes())["models"]
        for name, d in self.models.items():
            with self.subTest(name=name):
                self.assertEqual(manifest[name]["layout_sha256"], layout_digest(d))
                self.assertEqual(manifest[name]["finished_texture_sha256"], digest(d["textures"][0]["source"]))
                attached = [
                    c for group in groups(d["outliner"]) for c in group["children"] if isinstance(c, str)
                ]
                ids = [e["uuid"] for e in d["elements"]]
                self.assertEqual(len(ids), len(set(ids)))
                self.assertCountEqual(ids, attached)
                folds = [e for e in d["elements"] if e["name"].startswith("fold_")]
                self.assertTrue(folds)
                for e in folds:
                    self.assertTrue(all(x < y for x, y in zip(e["from"], e["to"])), e["name"])
                    for f in e["faces"].values():
                        for index, v in enumerate(f["uv"]):
                            self.assertTrue(0 <= v <= d["resolution"]["height" if index % 2 else "width"])
                # Pre-existing projectiles and VFX may legitimately sit off the rig.
                loose = [
                    n
                    for group in components(d, 0.16)[1:]
                    for n in group
                    if n.startswith("fold_") or n in ("hatbit", "bow_knot", "btn00", "btn01")
                ]
                self.assertEqual([], loose)

    def test_step_seams_and_heel_roll(self):
        for name, d in self.models.items():
            with self.subTest(name=name):
                bones = {g["name"]: g["uuid"] for g in groups(d["outliner"])}
                clips = {a["name"]: a for a in d["animations"]}
                for key in ("idle", "walk"):
                    clip = clips[key]
                    self.assertEqual(clip["loop"], "loop")
                    for k in [
                        "head",
                        "root",
                        "leg_l",
                        "leg_r",
                        "thigh_l",
                        "thigh_r",
                        "shin_l",
                        "shin_r",
                        "foot_r",
                        "foot_l",
                    ]:
                        track = clip["animators"].get(bones.get(k), {})
                        channel = "position" if k == "root" else "rotation"
                        values = [
                            tuple(float(f["data_points"][0][q]) for q in "xyz")
                            for f in track.get("keyframes", [])
                            if f["channel"] == channel
                        ]
                        if key == "walk" and CAST[name].stride and k in bones and k != "head":
                            self.assertEqual(21, len(values), k)
                            if k.startswith("foot"):
                                pitch = [v[0] for v in values]
                                self.assertGreater(max(pitch) - min(pitch), 8)
                        if values:
                            self.assertTrue(all(math.isfinite(x) for v in values for x in v))
                            for a, b in zip(values[0], values[-1]):
                                self.assertAlmostEqual(a, b, delta=0.09, msg=k)


if __name__ == "__main__":
    unittest.main()
