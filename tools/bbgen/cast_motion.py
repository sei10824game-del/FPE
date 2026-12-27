"""Secondary acting and planted steps for the original Blockbench rigs.

Add detail to the existing loops only. Weapon visibility, combat, quad and death
poses have their own time bases and must never be resampled with these tracks.
"""

import uuid
from math import cos, sin, tau
from typing import NamedTuple

from paper_steps import step


class Acting(NamedTuple):
    # Signed degrees in Blockbench space. Right/left offsets follow the model.
    lean: float
    turn: float
    tilt: float
    gaze: float
    right: float
    left: float
    stride: float = 0  # fraction of leg length, zero for a specialised gait


CAST = {
    "miss_circle": Acting(-3, 9, -3, 11, 12, 4, 0.32),
    "miss_bloomie": Acting(-6, -10, 3, -12, 14, 19, 0.29),
    "miss_thavel": Acting(-4, 8, 5, 15, 15, 16, 0.24),
    "red_circle": Acting(-5, -14, 5, -12, 9, 27, 0.32),
    "danger_bloomie": Acting(-4, -9, -4, -15, 4, 16, 0.31),
    "danger_thavel": Acting(-3, 8, 3, 14, 2, 8, 0.28),
    "green_circle": Acting(-4, 7, 3, 8, 5, -5, 0.27),
    "green_bloomie": Acting(-4, -12, 5, -13, 6, 14, 0.27),
    "green_thavel": Acting(-2, 10, -4, 11, 22, 3, 0.25),
    "alice": Acting(-3, 13, -3, -13, 25, 4, 0.23),
    "alice_boss": Acting(-7, -9, 5, 17, 10, 18),
    "danger_alice": Acting(-5, -12, -3, -16, 7, 25, 0.32),
    "danger_alice_boss": Acting(-4, 7, -3, 14, 11, 5),
    "green_alice": Acting(-4, 8, 5, 12, 29, 6, 0.26),
    "green_alice_boss": Acting(-5, -9, -6, -13, 16, 4),
    "aiden": Acting(-4, 7, 2, -12, -6, 9, 0.31),
    "fen": Acting(-5, -7, 5, 16, 4, 10, 0.33),
    "crazy_one": Acting(-6, 11, -7, 19, 33, 7, 0.29),
    "wild_wolf": Acting(-10, 10, 5, -18, 20, 12, 0.34),
    "riley": Acting(-8, 15, 5, 19, 26, 8),
    "infected_bloomie": Acting(-2, 3, 6, -12, 1, -2),
    "infected_zip": Acting(-2, -3, -5, 14, 2, -2),
    "mutant_abbie": Acting(-6, 8, -8, -18, -6, 7),
    "mutant_bubble": Acting(-3, 10, -6, -14, 12, 24),
    "mutant_engel": Acting(-6, -9, 7, 14, 8, 12, 0.31),
    "mutant_claire": Acting(-3, 6, -5, -16, 10, -3, 0.26),
    "mutant_lana": Acting(-4, 8, 5, 18, 19, 26),
    "hansel_juvenile": Acting(-3, 11, -3, 12, 9, 21),
    "lord_hansel": Acting(-4, -8, 4, 10, 15, 7),
    "lord_hansel_premature": Acting(-5, 9, -6, 13, 5, 12),
    "lord_hansel_true": Acting(-2, -6, 4, -8, 0, 8),
    "daniel_barrel": Acting(-4, -10, 2, -11, 8, 20),
    "daniel_barrel_cyborg": Acting(-3, -7, -4, 14, 14, 11),
}


def gesture(name, bones, u, walking):
    p = CAST[name]
    t = u * tau
    # A quick look, then a slower follow by the shoulders. Endpoints agree.
    gaze = max(0, cos(t - 1.86)) ** 5
    follow = max(0, cos(t - 2.34)) ** 4
    ch = "chest" if "chest" in bones else "body"
    stride = p.stride > 0
    pose = {}
    if walking:
        sway = sin(t)
        weight = cos(2 * t - 0.46)
        pose[ch] = (-1.9 + weight * 1.3, 2.8 * cos(t), -2.4 * sway)
        pose["head"] = (1.4 - weight, -2.1 * cos(t), 1.74 * sway)
        if name.startswith("infected_"):
            pose["neck"] = (1.2 * weight, 2 * sway, -1.3 * sway)
    else:
        breath = sin(2 * t - 0.33)
        pose[ch] = (p.lean + 1.35 * breath, p.turn + p.gaze * 0.38 * follow, 1.4 * sin(t - 0.52))
        pose["head"] = (
            -p.lean * 0.62 - 2.7 * gaze - breath,
            -p.turn * 0.89 + p.gaze * (gaze - 0.35 * follow),
            p.tilt + 1.8 * cos(t) - p.tilt * 0.49 * gaze,
        )
        if stride:
            pose["root"] = (
                bones["leg_r" if "leg_r" in bones else "thigh_r"]["origin"][1] * 0.015 * sin(t),
                0,
                0,
            )
        if "jaw" in bones:
            pose["jaw"] = (-((2 if name == "miss_thavel" else 8) * follow), 0, 0)
        for i, key in enumerate(("wjaw", "bjaw", "mouth")):
            pose[key] = (-12 * max(0, cos(t - 1.7 - 0.59 * i)) ** 6, 0, 0)
        if name == "miss_circle":
            pose["c_needle"] = (0, 3 * follow, -3 * follow)
            pose["c_pencil"] = (0, -3 * follow, 3 * follow)
        if name == "mutant_bubble":
            pose["duck"] = (3 * sin(2 * t), 13 * gaze, 6 * cos(t))
        if name == "crazy_one":
            pose["knife"] = (6 * follow, -16 * gaze, 0)
        if name == "wild_wolf":
            pose["weapon"] = (6 * sin(t), -12 * follow, 5 * sin(t - 0.6))

    for side, sign, offset in [("r", 1, p.right), ("l", -1, p.left)]:
        leading = abs(offset) > 14
        weight = 1 if leading else 0.46
        swing = sin(t - 0.66 * sign)
        spread = (
            4
            if name.startswith("infected_")
            else 9
            if name
            in (
                "crazy_one",
                "miss_bloomie",
                "wild_wolf",
                "riley",
                "green_alice",
                "red_circle",
                "danger_bloomie",
            )
            else 5
        )
        if walking:
            pose["fore_" + side] = (-offset * 0.28 + 3 * sign * cos(t - 0.72), 0, sign * 1.6 * sin(2 * t))
        else:
            pose["arm_" + side] = (
                -offset * 0.22 + (2.6 + weight) * swing,
                sign * (4 + 2 * follow),
                sign * (spread + 1.9 * sin(t - 0.6)),
            )
            pose["fore_" + side] = (
                offset + weight * (8 * follow + 2.6 * sin(t - 0.83)),
                sign * 3.7 * swing,
                sign * 2 * cos(t - 1.2),
            )
            pose["hand_" + side] = (weight * 4 * sin(t - 1.24), sign * 5.2 * follow, 2.2 * swing)
        phase = t + sign * 0.46
        flap = (6 if walking else 4) * sin(t - 0.4) + (0 if walking else 4)
        for i in range(4):
            # Bat wings hinge as a pair; the linked spider legs fan in sequence.
            pose[f"wing_{side}{i}"] = (0, -sign * (flap + 2 * sin(t - 0.53 * i)), sign * 2 * cos(t - 0.4 * i))
            pose[f"fing{i}_{side}"] = (3 * sin(phase - 0.3 * i), sign * 3.1 * sin(phase - 0.43 * i), 0)
            pose[f"fing_{side}{i}"] = (3 * sin(phase - 0.3 * i), sign * 3.1 * sin(phase - 0.43 * i), 0)
            if not walking:
                pose[f"lf_{side}{i}"] = (
                    2 * sin(t - 0.7 * i),
                    sign * 2.6 * sin(t - 0.6 * i),
                    sign * 1.3 * cos(t - 0.7 * i),
                )
        for key in ["wing_" + side, "wing_u" + side, "wing_l" + side]:
            pose[key] = (2.8 * cos(t), -sign * flap, sign * 3.6 * cos(t - 0.46))
        pose["ear_" + side] = (sign * 4 * gaze, 0, sign * 6 * follow)
        pose["tuft_" + side] = (2 * sin(t), sign * 4 * sin(phase), sign * 3.3 * cos(t))
        for j, key in enumerate(
            ("hair_" + side, "lock_" + side, "hair_" + side + "1", "hair_" + side + "2", "hair_" + side + "3")
        ):
            pose[key] = (
                1.7 * sin(phase - 0.44 * j),
                sign * 1.7 * cos(t - 0.32 * j),
                sign * (1.6 + 1.5 * sin(phase - 0.46 * j)),
            )
    for i, key in enumerate(
        (
            "bang",
            "bangs",
            "feather",
            "sprout",
            "ahoge",
            "tufts",
            "bow",
            "antenna",
            "blocks",
            "pendant",
            "scarf",
            "tie",
            "fern",
            "mane",
        )
    ):
        pose[key] = (
            (1 if i < 2 else 3) * cos(t - 0.55),
            2 * sin(t - 0.69),
            (1.1 if i < 2 else 3.4) * sin(t - 0.48),
        )
    for i in range(6):
        pose[f"tail{i}"] = (1.6 * sin(t - 0.57 * i), 3 * sin(t - 0.52 * i), 1.4 * cos(t - 0.62 * i))
        pose[f"ten{i}b"] = (3 * sin(t - 0.48 * i), 4 * cos(t - 0.52 * i), 0)
        pose[f"br{i}b"] = (2 * sin(t - 0.52 * i), 1.4 * cos(t - 0.49 * i), 1.5 * sin(t - 0.41 * i))
    return {k: v for k, v in pose.items() if k in bones}


def stride_pose(name, bones, soles, idle_pitch, u):
    stride = CAST[name].stride
    leg = "leg" if "leg_r" in bones else "thigh"
    length = bones[leg + "_r"]["origin"][1] - bones["foot_r"]["origin"][1]
    phase = u * tau
    drop = length * (0.014 + (0.52 * stride**2 + 0.005) * cos(phase) ** 2)
    pose = {"root": (length * 0.034 * sin(phase), -drop, 0)}
    for side, offset in [("r", 0), ("l", 0.5)]:
        parts = [key + "_" + side for key in (leg, "shin", "foot")]
        angles = step(
            *(bones[k]["origin"] for k in parts),
            soles[side],
            (u + offset) % 1,
            drop,
            length * stride,
            length * min(0.123, 0.39 * stride),
        )
        for k, x in zip(parts, angles):
            # The runtime adds idle and walk. Remove the standing knee flex so it
            # doesn't double the bend during the support and passing poses.
            pose[k] = (x - idle_pitch.get(k, 0), 0, 0)
    # The front hem needs to clear the advancing knee. The peak occurs
    # just before heel-strike, not at maximum ankle separation.
    advance = max(pose[leg + "_r"][0], pose[leg + "_l"][0], 0)
    if name in ("miss_thavel", "miss_bloomie", "danger_thavel", "green_thavel"):
        amount = {"miss_thavel": 0.38, "miss_bloomie": 0.73, "danger_thavel": 0.65, "green_thavel": 0.51}[name]
        pose["skirt_f"] = (5 + advance * amount, 1.7 * cos(phase - 0.23), 0)
    if name in ("danger_alice", "alice"):
        pose["dress_f"] = (5 + 0.57 * advance, 2 * cos(phase - 0.3), 0)
    if name == "crazy_one":
        for side in "rl":
            pose["skirt_" + side] = (6 + 0.77 * max(0, pose["leg_" + side][0]), 1.6 * sin(phase - 0.38), 0)
    if name == "danger_bloomie":
        pose["coat_f"] = (3 + 0.58 * advance, 2 * cos(phase - 0.25), 0)
    return pose


def insert(a, bones, poses, replace=()):
    # Keep each original channel apart: some bones have both rotations and visibility keys.
    count = len(poses)
    for k in poses[0]:
        uid = bones[k]["uuid"]
        entry = a["animators"].setdefault(uid, {"name": k, "type": "bone", "keyframes": []})
        channel = "position" if k == "root" else "rotation"
        old = [f for f in entry["keyframes"] if f["channel"] == channel]
        if old and k not in replace:
            for f in old:
                data = f["data_points"][0]
                v = float(f["time"]) / a["length"] * count
                j = int(v)
                for index, key in enumerate("xyz"):
                    x = poses[j % count][k][index]
                    y = poses[(j + 1) % count][k][index]
                    data[key] = round(float(data[key]) + x + (y - x) * (v - j), 4)
            continue
        entry["keyframes"] = [f for f in entry["keyframes"] if f["channel"] != channel]
        for i in range(count + 1):
            f = {
                "channel": channel,
                "time": round(i * a["length"] / count, 6),
                "interpolation": "catmullrom",
                "uuid": str(uuid.uuid5(uuid.UUID(a["uuid"]), f"act/{k}/{i}")),
                "color": -1,
                "data_points": [dict(zip("xyz", [round(x, 4) for x in poses[i % count][k]]))],
            }
            entry["keyframes"].append(f)


def animate(model, name, bones):
    soles = {}
    idle = next(clip for clip in model["animations"] if clip["name"] == "idle")
    idle_pitch = {}
    ik = CAST[name].stride > 0
    if ik:
        lookup = {e["uuid"]: e for e in model["elements"]}
        for side in "rl":
            for bone in ("leg_", "thigh_", "shin_", "foot_"):
                key = bone + side
                if key in bones:
                    track = idle["animators"].get(bones[key]["uuid"], {})
                    rotations = [
                        float(f["data_points"][0]["x"])
                        for f in track.get("keyframes", [])
                        if f["channel"] == "rotation"
                    ]
                    if rotations:
                        idle_pitch[key] = (min(rotations) + max(rotations)) / 2
            ankle = bones["foot_" + side]
            low = [lookup[k] for k in ankle["children"] if isinstance(k, str) and lookup[k]["from"][1] < 0.3]
            soles[side] = (
                max(c["to"][2] for c in low) - ankle["origin"][2],
                min(c["from"][2] for c in low) - ankle["origin"][2],
            )
    for a in model["animations"]:
        if a["name"] not in ("idle", "walk"):
            continue
        walking = a["name"] == "walk"
        poses = [gesture(name, bones, i / 16, walking) for i in range(16)]
        if ik and walking:
            for k in ("body", "hips", "pelvis"):
                if k in bones:
                    entry = a["animators"].get(bones[k]["uuid"])
                    if entry:
                        entry["keyframes"] = [f for f in entry["keyframes"] if f["channel"] != "position"]
                        if not entry["keyframes"]:
                            del a["animators"][bones[k]["uuid"]]
            plant = [stride_pose(name, bones, soles, idle_pitch, i / 20) for i in range(20)]
            insert(a, bones, plant, plant[0])
        insert(a, bones, poses)
