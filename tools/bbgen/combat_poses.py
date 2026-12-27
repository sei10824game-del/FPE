"""Six combat clips. All keys are authored in server ticks (20 Hz), angles in Blockbench degrees."""

import json
import uuid
from copy import deepcopy
from math import cos, radians

from surface_finish import MODELS
from zombie_motion import groups


class Clip:
    def __init__(self, d, move, length):
        self.d = d
        self.bones = {g["name"]: g for g in groups(d["outliner"])}
        idle = next(a for a in d["animations"] if a["name"] == "idle")
        self.duration = length
        self.clip = dict(
            idle,
            uuid=str(uuid.uuid5(uuid.UUID(idle["uuid"]), move)),
            name=move,
            length=length / 20,
            loop="once",
            animators={},
            snapping=20,
            selected=False,
        )
        self.rest = {}
        for k, g in self.bones.items():
            track = idle["animators"].get(g["uuid"], {})
            for f in track.get("keyframes", []):
                tag = (k, f["channel"])
                if tag not in self.rest:
                    self.rest[tag] = tuple(float(f["data_points"][0][c]) for c in "xyz")
        self.channels = {}
        # Keep concealed projectiles and reserve equipment at their idle scales.
        for (k, ch), v in self.rest.items():
            if ch == "scale":
                self.key(k, 0, v, ch)

    def key(self, bone, tick, angles, channel="rotation"):
        assert bone in self.bones and 0 <= tick <= self.duration, (bone, tick)
        self.channels.setdefault((bone, channel), {})[tick] = angles

    def wind(self, tick, pitch, yaw, tilt, load):
        """Shoulders lead the face. Knees shorten the leg while the shoe stays level."""
        self.key("chest", tick, (pitch, yaw, tilt))
        self.key("head", tick, (-pitch * 0.64, -yaw * 0.69, -tilt * 0.68))
        thigh = "thigh" if "thigh_r" in self.bones else "leg"
        if self.clip["name"] == "wing_draft":
            self.key("root", tick, (0, load * 0.23, 0), "position")
            return
        height = self.bones[thigh + "_r"]["origin"][1] - self.bones["foot_r"]["origin"][1]
        drop = height * (1 - cos(radians(load)))
        self.key("root", tick, (-tilt * 0.023, -drop, 0), "position")
        for side, i in [("r", 1), ("l", -1)]:
            shift = i * yaw * 0.105
            self.key(thigh + "_" + side, tick, (load + shift, i * 3, 2 * i))
            self.key("shin_" + side, tick, (-2 * load, 0, 0))
            self.key("foot_" + side, tick, (load - shift, 0, 0))
        for k in ("dress_f", "skirt_f"):
            if k in self.bones:
                self.key(k, tick, (4 + load * 0.69, -yaw * 0.08, tilt * 0.2))

    def arms(self, t, right, left):
        for side, (pitch, opening, elbow, twist), sgn in [("r", right, 1), ("l", left, -1)]:
            self.key("arm_" + side, t, (pitch, twist * sgn, opening * sgn))
            self.key("fore_" + side, t, (elbow, 0, -opening * 0.16 * sgn))

    def settle(self):
        # Delayed motion follows the changes of direction, including the last recovery.
        for k, lag in [
            ("hair_b1", 2),
            ("hair_b2", 4),
            ("hair_b3", 6),
            ("hair_b", 3),
            ("hair", 3),
            ("nape", 3),
            ("bang", 1),
            ("bangs", 1),
            ("hair_r", 2),
            ("hair_l", 3),
            ("bow", 3),
            ("blocks", 2),
            ("tail", 3),
            ("tail_tip", 6),
        ]:
            if k not in self.bones:
                continue
            for tick, (x, y, z) in self.channels["chest", "rotation"].items():
                if tick + lag < self.duration:
                    self.key(k, tick + lag, (-x * 0.18, -y * 0.17, -z * 0.44))
        uid = uuid.UUID(self.clip["uuid"])
        for (k, ch), frames in self.channels.items():
            start = self.rest.get((k, ch), (0, 0, 0))
            frames.setdefault(0, start)
            frames.setdefault(self.duration, start)
            group = self.bones[k]["uuid"]
            dest = self.clip["animators"].setdefault(group, {"name": k, "type": "bone", "keyframes": []})
            for tick, v in sorted(frames.items()):
                dest["keyframes"].append(
                    {
                        "channel": ch,
                        "time": tick / 20,
                        "data_points": [dict(zip("xyz", [round(x, 4) for x in v]))],
                        "color": -1,
                        "interpolation": "catmullrom",
                        "uuid": str(uuid.uuid5(uid, f"{k}/{ch}/{tick}")),
                    }
                )
        # Existing clips stay in their original order. Rebuilding is idempotent.
        self.d["animations"] = [a for a in self.d["animations"] if a["name"] != self.clip["name"]] + [self.clip]


def rim(p):
    for t, torso, r, l, comp, open_angle in [
        (6, (-5, -12, 4, 10), (26, 27, 41, 4), (31, 38, 49, -5), (9, 24, -14), 15),
        (13, (6, -56, 14, 19), (63, 11, 45, -18), (-32, 68, 25, 10), (-67, 12, -18), 29),
        (17, (-6, -48, 8, 22), (52, 22, 30, -10), (0, 91, 0, 0), (-84, -7, -14), 32),
        (20, (-18, 6, -8, 21), (-27, 68, 14, -5), (78, 20, 4, 0), (-80, 9, 0), 23),
        (24, (-14, 68, -17, 15), (-38, 54, 18, 11), (78, -16, 10, -6), (-83, 18, 15), 16),
        (30, (-16, 40, -7, 11), (-10, 32, 14, 2), (48, 4, 36, 8), (-59, 17, 15), 8),
        (36, (-7, 4, 3, 6), (2, 19, 29, 0), (23, 16, 38, -6), (6, 28, -4), 13),
    ]:
        p.wind(t, *torso)
        p.arms(t, r, l)
        p.key("comp", t, comp)
        p.key("c_needle", t, (0, open_angle, 0))
        p.key("c_pencil", t, (0, -open_angle, 0))


def beats(p):
    # A and B alternate hands. C closes both claws in the last remaining lane.
    for t, torso, r, l in [
        (5, (-4, -34, -9, 12), (-16, 61, 30, 14), (30, 16, 59, -4)),
        (9, (-9, -18, -14, 19), (24, 76, 32, 8), (49, 9, 52, 1)),
        (11, (-22, 32, 11, 14), (80, 27, 8, 4), (-18, 40, 34, 6)),
        (15, (-12, 43, 6, 10), (74, -8, 26, -14), (-4, 41, 17, 14)),
        (20, (-5, 31, 10, 18), (28, 20, 50, -4), (-19, 78, 36, 22)),
        (23, (-20, -30, -10, 16), (-20, 50, 14, 2), (79, 30, 12, 4)),
        (27, (-10, -39, -5, 12), (42, 41, 21, -4), (64, -12, 37, -11)),
        (32, (12, -6, 0, 8), (119, 40, 39, 8), (122, 39, 39, 8)),
        (35, (-26, 3, 2, 21), (102, 3, 5, 1), (102, 3, 5, 1)),
        (39, (-23, 2, -4, 24), (57, 2, 14, -3), (54, 4, 14, -3)),
        (45, (-17, 10, -6, 11), (18, 38, 40, -4), (24, 32, 18, 0)),
    ]:
        p.wind(t, *torso)
        p.arms(t, r, l)
        p.key("jaw", t, (-13 if t in (11, 23, 35) else -2, 0, 0))
    for block, impact in [("blk_a", 11), ("blk_b", 23), ("blk_c", 35)]:
        for k, v in [(impact - 7, 0), (impact - 3, 1.14), (impact, -0.31), (impact + 4, 0)]:
            p.key(block, k, (0, v, 0), "position")


def lift(p):
    for t, torso, r, l, blade in [
        (5, (-14, -22, -9, 17), (39, 25, 35, 1), (-8, 26, 16, 4), (8, 0, -20)),
        (9, (-22, -36, -16, 24), (63, 32, 17, -7), (6, 28, 12, 12), (31, -6, -14)),
        (12, (-16, 12, -3, 10), (-4, 58, 20, 7), (62, 19, 9, 3), (44, 0, 0)),
        (16, (12, 21, 13, 5), (-31, 45, 19, 0), (126, 15, 17, 7), (41, 4, 8)),
        (21, (7, -29, 11, 12), (16, 22, 27, 3), (137, 58, 25, 19), (20, 0, 20)),
        (24, (-14, 15, -6, 13), (-22, 41, 34, 0), (108, 2, 7, 2), (14, 0, 3)),
        (28, (-23, 38, -14, 18), (-15, 48, 19, 4), (56, -18, 18, -11), (16, 0, 11)),
        (34, (-14, 18, -6, 10), (8, 20, 32, 5), (26, 26, 16, 4), (14, 2, -17)),
    ]:
        p.wind(t, *torso)
        p.arms(t, r, l)
        p.key("blade", t, blade)


def riposte(p):
    for t, torso, r, l, book in [
        (3, (-3, 11, 1, 10), (38, 4, 62, -9), (45, 8, 53, -9), (-75, 8, 19)),
        (6, (-12, 13, -4, 17), (56, -7, 47, -10), (57, -6, 44, -11), (-91, -12, 8)),
        (15, (-14, 14, -5, 18), (56, -7, 47, -10), (57, -6, 44, -11), (-91, -12, 8)),
        (17, (-4, 32, -12, 19), (22, 24, 68, 12), (48, 17, 37, -7), (-65, 9, -12)),
        (19, (-20, -17, 8, 11), (98, 2, 5, 1), (-3, 43, 20, 2), (-81, 14, 21)),
        (22, (-21, -28, 11, 14), (90, -10, 10, -6), (-19, 32, 31, 12), (-74, 10, 45)),
        (28, (-7, -15, 3, 10), (26, 29, 40, 10), (20, 20, 44, 0), (-47, 2, 8)),
    ]:
        p.wind(t, *torso)
        p.arms(t, r, l)
        p.key("weapon", t, book)


def wings(p):
    draft = p.clip["name"] == "wing_draft"
    keys = (
        [
            (6, -10, 12, 1, 0, 25, 22, 19, 0, 8),
            (10, 4, 2, -2, 4, 9, -17, 54, -13, 11),
            (14, -6, -6, -4, 8, 49, 29, 27, 6, 27),
            (18, 7, 4, 4, 13, 11, -25, 61, -16, 21),
            (23, 13, 3, 0, 15, -21, -42, 44, -27, 28),
            (27, -24, 0, 2, -3, 78, 49, 9, 32, 5),
            (32, -18, -8, -6, 0, 64, 36, 22, 18, 6),
            (39, -11, 7, -2, 5, 36, 12, 32, 0, 5),
        ]
        if draft
        else [
            (5, -8, -11, -4, 13, 22, 8, 22, 2, 7),
            (9, 1, 13, 6, 16, -15, -25, 62, -15, 20),
            (16, 9, 0, 2, 19, -30, -41, 86, -29, 28),
            (19, 0, -9, -7, 15, 48, -18, 55, -13, 13),
            (21, -18, 0, 2, 12, 99, 35, 1, 4, 9),
            (25, -23, 12, 6, 17, 77, 44, -19, 16, -4),
            (32, -15, 7, 1, 10, 48, 12, 12, 8, 3),
            (38, -9, 3, -3, 6, 14, -6, 9, 0, 6),
        ]
    )
    for t, pitch, yaw, tilt, bend, arm, fan, spread, pull, rise in keys:
        p.wind(t, pitch, yaw, tilt, bend)
        for side, i in [("r", 1), ("l", -1)]:
            p.key("arm_" + side, t, (arm + tilt * i, -pull * i, spread * i))
            p.key("fore_" + side, t, (15, -pull * 0.4 * i, -10 * i))
            p.key("wing_" + side, t, (pitch * -0.54, fan * i, rise * i))
            p.key("hand_" + side, t, (-pitch * 0.6, 0, -spread * 0.28 * i))
            if not draft:
                p.key("digits_" + side, t, (-9 if fan > 0 else 11, 0, 5 * i))


MOVES = {
    "miss_circle": ("compass_rim", 40, rim),
    "miss_thavel": ("alphabet_beats", 51, beats),
    "miss_bloomie": ("cleaver_lift", 40, lift),
    "survivor_kevin": ("book_riposte", 34, riposte),
    "zombie_skell": ("wing_draft", 46, wings),
    "host_zip": ("wing_cross", 42, wings),
}


def build(d, name):
    move, duration, pose = MOVES[name]
    result = deepcopy(d)
    clip = Clip(result, move, duration)
    pose(clip)
    clip.settle()
    return result


if __name__ == "__main__":
    for name in MOVES:
        path = MODELS / (name + ".bbmodel")
        path.write_bytes(
            json.dumps(
                build(json.loads(path.read_bytes()), name), ensure_ascii=False, separators=(",", ":")
            ).encode()
        )
