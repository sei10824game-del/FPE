"""Build the earlier cast from the 39ae9ed native assets. No imported skins or animation clips."""

import argparse
import itertools
import json
import uuid
from copy import deepcopy
from pathlib import Path

from cast_motion import CAST, animate
from surface_finish import MANIFEST, MODELS, digest, layout_digest
from zombie_costume import Sculpt


def contour(s, cube, bands):
    """Taper a box while retaining the exact vertical registration of its face art."""
    parent = next(g for g in s.bones.values() if cube["uuid"] in g["children"])
    x, y, z = cube["from"]
    X, Y, Z = cube["to"]
    original = deepcopy(cube)
    for i, ((a, w), (b, _)) in enumerate(itertools.pairwise(bands)):
        e = deepcopy(original)
        cut = (1 - w) * (X - x) / 2
        e["from"] = [round(x + cut, 5), round(y + a * (Y - y), 5), z]
        e["to"] = [round(X - cut, 5), round(y + b * (Y - y), 5), Z]
        for side, face in e["faces"].items():
            if side in ("up", "down"):
                continue
            u, v, U, V = face["uv"]
            if side in ("north", "south"):
                trim = (U - u) * (1 - w) / 2
                u, U = u + trim, U - trim
            face["uv"] = [round(q, 5) for q in (u, v + (1 - b) * (V - v), U, v + (1 - a) * (V - v))]
        if not i:
            cube.update(e)
        else:
            e["name"] = f"fold_{original['name']}_{i}"
            e["uuid"] = str(uuid.uuid5(uuid.UUID(cube["uuid"]), e["name"]))
            s.d["elements"].append(e)
            parent["children"].append(e["uuid"])


# Tuft paths in half-skull widths, measured from centre of chin.
# Anchor the first third into the existing mass so the lock still joins at a profile view.
CUTS = {
    "bob": [(0.75, 1.74, 1.61, 1.98, 0.43), (0.84, 1.49, 1.79, 1.04, 0.55), (0.84, 1.1, 1.42, 0.15, 0.46)],
    "long": [(0.76, 1.67, 1.32, 1.13, 0.37), (0.91, 1.4, 1.51, -0.24, 0.48), (0.89, 0.89, 1.18, -0.85, 0.39)],
    "wind": [
        (0.77, 1.72, 1.65, 2.12, 0.46),
        (0.84, 1.52, 1.96, 1.46, 0.54),
        (0.81, 1.06, 1.67, 0.43, 0.51),
        (0.83, 0.7, 1.34, -0.34, 0.39),
    ],
    "mane": [
        (0.88, 1.35, 1.78, 1.6, 0.52),
        (0.86, 1.1, 1.85, 0.15, 0.58),
        (0.8, 0.74, 1.69, -0.81, 0.57),
        (0.78, 0.46, 1.1, -1.23, 0.41),
    ],
    "crop": [(0.82, 1.49, 1.28, 1.27, 0.28), (0.88, 1.22, 1.38, 0.51, 0.35), (0.94, 0.92, 1.12, 0.16, 0.28)],
    "crest": [(0.76, 1.6, 1.34, 2.38, 0.41), (0.84, 1.45, 1.69, 1.85, 0.49), (0.83, 1.18, 1.48, 0.69, 0.42)],
}
# Base, lit edges and cut. Use the existing palette, including the difference between the three AUs.
STYLES = {
    "miss_circle": ("302a40", "484057", "mane"),
    "miss_thavel": ("2e293f", "474057", "bob"),
    "miss_bloomie": ("312c44", "4a425e", "wind"),
    "danger_thavel": ("432463", "623a88", "long"),
    "danger_bloomie": ("10121e", "252939", "crop"),
    "red_circle": ("302046", "48315f", "long"),
    "green_circle": ("151425", "34314b", "mane"),
    "green_bloomie": ("1a1a26", "302e42", "bob"),
    "green_thavel": ("251c34", "42314f", "long"),
    "alice": ("54382d", "76503a", "bob"),
    "danger_alice": ("694635", "90634e", "wind"),
    "green_alice": ("60402d", "855938", "bob"),
    "alice_boss": ("251d1b", "392823", "wind"),
    "danger_alice_boss": ("090811", "201729", "crest"),
    "green_alice_boss": ("090d16", "191827", "crest"),
    "aiden": ("211a25", "392a32", "long"),
    "crazy_one": ("df886d", "f3a683", "bob"),
    "wild_wolf": ("19212c", "303847", "mane"),
    "fen": ("e78331", "ffad53", "long"),
    "riley": ("b4bdc2", "d5dcdd", "wind"),
    "hansel_juvenile": ("dabe88", "ffe4af", "long"),
    "lord_hansel": ("d5bd95", "f3dfb1", "mane"),
    "lord_hansel_premature": ("6d1622", "b82c34", "crest"),
    "daniel_barrel": ("d6dbe1", "fafbfc", "wind"),
    "daniel_barrel_cyborg": ("e6e5eb", "fffcff", "crest"),
    "mutant_lana": ("88899f", "bcbcc8", "long"),
    "mutant_abbie": ("100e19", "242038", "wind"),
    "mutant_engel": ("dfe2e6", "fdfcfa", "crest"),
    "mutant_claire": ("dedee7", "fffffc", "long"),
    "infected_bloomie": ("141421", "29273a", "bob"),
    "infected_zip": ("14141c", "2c2936", "crest"),
}


def detail(s, name):
    cubes = {e["name"]: e for e in s.d["elements"]}
    skull = next(cubes[k] for k in ("skull", "cranium", "face", "head_core") if k in cubes)
    origin = skull["from"]
    radius = (skull["to"][0] - origin[0]) / 2
    s.scale = radius
    x0 = origin[0] / radius + 1
    floor = origin[1] / radius
    front = origin[2] / radius
    # Fasten the add-ons from the front and profile. Thavel's floating spiral
    # and the particles that only appear during attacks are deliberately separate.
    if name == "miss_bloomie":
        cubes["bow_knot"]["to"][2] = 0.86
        s.scale = 1
        s.box("tuft", "fold_hair_tie", (0, 39.23, 0.45), (1.53, 2.64, 1.41), "312c44")
        s.scale = radius
    if name == "danger_bloomie":
        for key in ("btn00", "btn01"):
            cubes[key]["to"][2] = -2.61
    if name == "infected_zip":
        s.scale = 1
        s.bar("hat", "fold_paper_tie", (2.38, 44.51), (4.81, 46.97), -19.10, 0.29, 0.38, "272433")
        s.scale = radius

    def point(side, x, y):
        return (x0 + side * x, floor + y)

    def lock(key, side, coords, z, depth, tone, bone="head"):
        x, y, x2, y2, w = coords
        s.spike(bone, "fold_" + key, point(side, x, y), point(side, x2, y2), front + z, w, depth, tone)

    # Keep the original painted eye, teeth and face wraps. Trim only lower corners.
    if name not in (
        "infected_zip",
        "infected_bloomie",
        "mutant_claire",
        "mutant_engel",
        "riley",
        "wild_wolf",
        "mutant_bubble",
        "daniel_barrel",
        "daniel_barrel_cyborg",
        "lord_hansel_true",
    ):
        for k in ["skull", "face", "face_front"]:
            if k in cubes:
                contour(
                    s, cubes[k], [(0, 0.64), (0.046, 0.8), (0.097, 0.91), (0.16, 0.975), (0.226, 1), (1, 1)]
                )
    # Fill the old paper-thin side panels just inside the painted silhouettes.
    # Keep the patterned front mounted on its own swinging bone.
    linings = {
        "miss_thavel": (27.15, 12.5, 3.12, 6.74, 2.33, 5.26, "fafaff", "e7e9f1"),
        "miss_bloomie": (21.96, 13.2, 2.85, 4.88, 1.99, 3.2, "799195", "d6dedb"),
        "crazy_one": (18.52, 8.21, 3.08, 4.44, 1.98, 2.39, "294e79", "2e568b"),
    }
    if name in linings:
        top, low, start, end, rz, base, tone, trim = linings[name]
        s.scale = 1
        for j in range(12):
            ratio = (j + 0.5) / 12
            waist = start + ratio * (end - start)
            depth = rz + ratio * (base - rz)
            for q, (width, thick) in enumerate([(1, 0.55), (0.89, 0.82), (0.66, 0.99)]):
                s.box(
                    "body",
                    "fold_lining",
                    (0, top - ratio * (top - low), 0.12),
                    (waist * width * 2, (top - low) / 12 + 0.014, depth * thick * 2),
                    tone if ratio < 0.54 else trim,
                )
        s.scale = radius

    if name in STYLES:
        dark, light, cut = STYLES[name]
        for side, sgn in [("r", 1), ("l", -1)]:
            bone = next(
                (k for k in ("hair_" + side, "hair_" + side + "1", "lock_" + side) if k in s.bones), "head"
            )
            for i, (x, y, tx, ty, w) in enumerate(CUTS[cut]):
                shift = (0.12 if i % 2 else -0.07) * sgn
                lock(
                    f"strand_{side}{i}",
                    sgn,
                    (x, y, tx + shift, ty + 0.12 * sgn, w),
                    0.82 + 0.29 * i,
                    0.98,
                    dark if i != 1 else light,
                    bone,
                )
            # One narrow, brighter plane along the temple. Ends well outside the painted eyes.
            lock(
                "temple_" + side,
                sgn,
                (0.87, 1.67, 1.14, 0.28 if sgn < 0 else 0.52, 0.28),
                0.01,
                0.69,
                dark,
                bone,
            )
            lock("glint_" + side, sgn, (0.92, 1.61, 1.12, 0.61, 0.066), -0.336, 0.069, light, bone)
            if name in ("miss_circle", "red_circle", "danger_thavel", "green_circle", "wild_wolf"):
                for j in range(3):
                    key = next(
                        (k for k in [f"hair_{side}{j + 1}", f"hair_{side}2", f"hair_{side}"] if k in s.bones),
                        bone,
                    )
                    edge = 2.18 + (j * 0.45) + (1 if name == "miss_circle" else 0)
                    lock(
                        f"fan_{side}{j}",
                        sgn,
                        (1.03 + 0.25 * j, 1.2 - 1.23 * j, edge, -0.65 - j * 1.56, 0.53),
                        1.67 + 0.4 * j,
                        0.95,
                        dark,
                        key,
                    )
                    lock(
                        f"fan_line_{side}{j}",
                        sgn,
                        (1.13 + 0.25 * j, 1.07 - 1.23 * j, edge - 0.18, -0.36 - j * 1.56, 0.093),
                        1.22 + 0.4 * j,
                        0.12,
                        light,
                        key,
                    )
        if name in (
            "miss_circle",
            "miss_bloomie",
            "miss_thavel",
            "crazy_one",
            "wild_wolf",
            "danger_bloomie",
            "danger_thavel",
        ):
            bone = "bang" if name == "miss_circle" else "bangs"
            sign = 1 if name in ("crazy_one", "miss_bloomie", "wild_wolf") else -1
            deep = {"miss_circle": -0.34, "miss_thavel": -0.28, "miss_bloomie": -0.31, "wild_wolf": -0.24}.get(
                name, -0.24
            )
            lock("fringe", sign, (-0.37, 1.92, 0.63, 0.78, 0.33), deep, 0.33, dark, bone)
            lock("fringe_edge", sign, (-0.39, 1.92, 0.35, 1.16, 0.083), deep - 0.15, 0.092, light, bone)
            lock("fringe_tip", -sign, (0.62, 1.73, 0.2, 1.02, 0.25), deep - 0.01, 0.25, dark, bone)

    for side, i in [("r", 1), ("l", -1)]:
        if name == "lord_hansel_true":
            lock("bark_" + side, i, (0.71, 1.67, 1.87, 2.65, 0.32), 1.37, 0.61, "21171e")
            lock("bark_split_" + side, i, (1.39, 2.23, 1.49, 3.04, 0.23), 1.37, 0.5, "160f19")
        if name == "mutant_bubble":
            for j, (x, y, r) in enumerate([(1.1, 1.47, 0.32), (1.31, 1.25, 0.17), (0.99, 0.73, 0.19)]):
                cy = y + 0.27 * i
                s.box(
                    "head",
                    "fold_foam",
                    (*point(i, x, cy), front + 0.89),
                    (r * 2, r * 1.72, r * 1.72),
                    "bfcadb",
                    18 * i,
                )
                s.box(
                    "head",
                    "fold_suds",
                    (*point(i, x - 0.18 * r, cy + 0.3 * r), front + 0.89 - r * 0.87),
                    (r * 0.92, r * 0.74, 0.095),
                    "ffffff",
                    -24,
                )
        if name in ("alice", "danger_alice", "green_alice", "alice_boss", "green_alice_boss"):
            # Rear layers on each shoulder, behind the original lapels and necklace.
            dusk, tint = {"green_alice": ("b6c4c2", "e1ebdf"), "danger_alice": ("51494c", "726667")}.get(
                name, ("171421", "30293a")
            )
            for j in range(2):
                lock(
                    f"mantle_{side}{j}",
                    i,
                    (0.48, -0.55 - j * 0.2, 1.46 - j * 0.17, -1.15 - j * 0.63, 0.4),
                    1.64 + j * 0.16,
                    0.74,
                    dusk if j else tint,
                    "chest",
                )
        if name in (
            "mutant_abbie",
            "infected_zip",
            "infected_bloomie",
            "lord_hansel_premature",
            "danger_alice_boss",
        ):
            for j in range(2):
                lock(
                    f"spine_{side}{j}",
                    i,
                    (0.68, -0.62 - j * 0.41, 1.84 - 0.26 * j, 0.12 - j * 0.74, 0.32),
                    1.66,
                    0.54,
                    "231721" if name == "lord_hansel_premature" else "151320",
                    "chest" if "chest" in s.bones else "body",
                )
        if name == "crazy_one":
            s.scale = 1.194
            s.spike("body", "fold_skirt_" + side, (i * 2.21, 15.5), (i * 3.74, 7.2), 0.34, 1.29, 3.1, "254572")
            s.bar(
                "body", "fold_stitch_" + side, (i * 1.91, 15.3), (i * 2.51, 7.44), -1.77, 0.093, 0.13, "597ba6"
            )
            s.bar("chest", "fold_yoke_" + side, (i * 1.74, 21.9), (0, 20.88), -1.22, 0.51, 0.67, "fff1df")
            s.scale = radius
        # Fold the shoulder into a cuff using the actual sleeve dimensions. This
        # follows each upper arm without changing the pivot of any held item.
        sleeve = cubes.get("sleeve_" + side, cubes.get("puff_" + side))
        if sleeve and not any(sleeve["rotation"]) and sleeve["uuid"] in s.bones["arm_" + side]["children"]:
            lo, hi = sleeve["from"], sleeve["to"]
            a, b, c = [(q - p) / radius for p, q in zip(lo, hi)]
            mid = [(q + p) * 0.5 / radius for p, q in zip(lo, hi)]
            tile = sleeve["faces"]["north"]["uv"]
            pigment = s.sheet.getpixel(
                (int(tile[0] + 0.25 * (tile[2] - tile[0])), int(tile[1] + 0.41 * (tile[3] - tile[1])))
            )
            if pigment[3] > 128:
                for j, factor in enumerate([0.74, 1.13]):
                    tone = bytes(min(255, int(channel * factor) + j * 3) for channel in pigment[:3]).hex()
                    s.box(
                        "arm_" + side,
                        "fold_sleeve_" + side,
                        (mid[0], mid[1] - b * (0.25 + j * 0.094), mid[2]),
                        (a * 1.064, b * 0.093, c * 1.067),
                        tone,
                        -i * (7 + j * 3),
                    )
    s.save_atlas()


def build(source, name):
    data = json.loads((source / (name + ".bbmodel")).read_bytes())
    if any(
        e["name"].startswith("fold_strand_") or e["name"] in ("fold_bark_r", "fold_foam")
        for e in data["elements"]
    ):
        raise ValueError("Already processed " + name)
    s = Sculpt(data)
    detail(s, name)
    animate(data, name, s.bones)
    (MODELS / (name + ".bbmodel")).write_bytes(
        json.dumps(data, ensure_ascii=False, separators=(",", ":")).encode()
    )
    return data


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, required=True)
    parser.add_argument("names", nargs="*")
    args = parser.parse_args()
    if args.source.resolve() == MODELS.resolve():
        parser.error("Use a separate source directory")
    manifest = json.loads(MANIFEST.read_bytes())
    for name in args.names or CAST:
        if name not in CAST:
            parser.error("Not an earlier rig: " + name)
        d = build(args.source, name)
        manifest["models"][name].update(
            cast_detail=1,
            finished_texture_sha256=digest(d["textures"][0]["source"]),
            layout_sha256=layout_digest(d),
        )
    MANIFEST.write_bytes((json.dumps(manifest, indent=2) + "\n").encode())
