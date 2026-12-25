"""Clips for entity/MotionArts.java (ink_fade, afterimage_rush, hanging_cut, crater_drop). Same writer and conventions as extra_melee.py.
Run:  python3 tools/bbgen/motion_arts.py      Ticks must match MotionArts.java. Crouches are solved from each model's leg length."""
import json, math, os
import extra_melee as em
from extra_melee import RA, LA

FORE = (10, 0, 0)


def bend(share):
    """hips lowered by `share` of the leg: thigh and shin angles that keep the foot under the hip"""
    a = math.degrees(math.acos(1 - share))
    return a, -2 * a


def legs(D, hip, keys):
    """keys: (tick, crouch share, stride degrees, height offset px); + stride = right leg forward"""
    out = {"leg_r": [(0, 0, 0, 0)], "leg_l": [(0, 0, 0, 0)], "shin_r": [(0, 0, 0, 0)], "shin_l": [(0, 0, 0, 0)], "root": {"position": [(0, 0, 0, 0)]}}
    for t, share, stride, up in keys:
        a, b = bend(share)
        out["leg_r"].append((t, a + stride, 0, 0)); out["leg_l"].append((t, a - stride, 0, 0))
        out["shin_r"].append((t, b, 0, 0)); out["shin_l"].append((t, b, 0, 0))
        out["root"]["position"].append((t, 0, up - share * hip, 0))
    for k in ("leg_r", "leg_l", "shin_r", "shin_l"):
        out[k].append((D, 0, 0, 0))
    out["root"]["position"].append((D, 0, 0, 0))
    return out


def rot(D, **bones):
    rest = {"arm_r": RA, "arm_l": LA, "fore_r": FORE, "fore_l": FORE}
    return {b: [(0, *rest.get(b, (0, 0, 0)))] + keys + [(D, *rest.get(b, (0, 0, 0)))] for b, keys in bones.items()}


def ink_fade(D, H, hip):       # curls up and melts 4-11, stands behind the victim from 12, arm raised 20-25, cut 28
    return {**legs(D, hip, [(8, .12, 0, 0), (12, .20, 0, 0), (20, .10, -8, 0), (25, .08, -14, 0), (28, .14, 26, 0), (34, .12, 22, 0)]),
            **rot(D, chest=[(8, -30, 0, 0), (13, -38, 0, 0), (20, -8, 20, 0), (25, 10, 40, 0), (28, -20, -40, 0), (34, -14, -32, 0)],
                  head=[(8, -22, 0, 0), (13, -26, 0, 0), (20, 10, -16, 0), (25, 0, -30, 0), (28, 4, 28, 0), (34, 4, 22, 0)],
                  arm_r=[(8, 46, -34, 4), (13, 50, -40, 4), (20, 96, 0, 50), (25, 120, 20, 66), (28, 62, -50, 4), (34, 40, -44, 2)],
                  fore_r=[(8, 86, 0, 0), (13, 92, 0, 0), (20, 60, 0, 0), (25, 78, 0, 0), (28, 6, 0, 0), (34, 20, 0, 0)],
                  arm_l=[(8, 46, 34, -4), (13, 50, 40, -4), (20, 10, 0, -26), (25, 40, 0, -30), (28, -34, 0, -28), (34, -24, 0, -22)],
                  fore_l=[(8, 86, 0, 0), (13, 92, 0, 0), (20, 40, 0, 0), (28, 20, 0, 0), (34, 20, 0, 0)])}


def afterimage_rush(D, H, hip):  # dash 8 / cut 11, dash 18 / cut 21, dash 29 / cut 32
    return {**legs(D, hip, [(5, .16, -10, 0), (8, .12, 34, 0), (11, .16, 24, 0), (15, .16, -8, 0), (18, .12, -36, 0), (21, .16, -26, 0),
                            (26, .20, 10, 0), (29, .12, 40, 0), (32, .20, 30, 0), (38, .16, 24, 0)]),
            **rot(D, chest=[(5, -14, 30, 0), (8, -26, 36, 6), (11, -20, -34, 0), (15, -16, -38, 0), (18, -26, -36, -6), (21, -20, 34, 0),
                            (26, -8, 44, 0), (29, -30, 40, 0), (32, -22, -46, 0), (38, -14, -36, 0)],
                  head=[(5, 8, -24, 0), (8, 18, -28, 0), (11, 12, 26, 0), (18, 18, 28, 0), (21, 12, -26, 0), (26, 4, -32, 0), (29, 20, -30, 0), (32, 12, 34, 0), (38, 8, 26, 0)],
                  arm_r=[(5, -20, 0, 40), (8, -30, 0, 60), (11, 76, -46, 6), (15, 60, -50, 4), (18, 20, 0, 20), (21, -40, 0, 26), (26, 30, 10, 84), (29, 10, 16, 90), (32, 80, -56, 6), (38, 50, -44, 4)],
                  fore_r=[(5, 70, 0, 0), (8, 60, 0, 0), (11, 6, 0, 0), (18, 40, 0, 0), (26, 74, 0, 0), (29, 66, 0, 0), (32, 4, 0, 0), (38, 20, 0, 0)],
                  arm_l=[(5, 20, 0, -20), (11, -40, 0, -26), (15, -20, 0, -50), (18, -30, 0, -60), (21, 76, 46, -6), (26, 50, 40, -6), (29, -46, 0, -24), (32, -50, 0, -30), (38, -30, 0, -20)],
                  fore_l=[(5, 40, 0, 0), (15, 64, 0, 0), (18, 60, 0, 0), (21, 6, 0, 0), (29, 24, 0, 0), (38, 20, 0, 0)])}


def hanging_cut(D, H, hip):    # rising cut 10, crossing cut 18, then turns the shoulder and closes the hand at 34
    return {**legs(D, hip, [(6, .14, -12, 0), (10, .08, 18, 0), (14, .10, 10, 0), (18, .14, -20, 0), (26, .05, -6, 0), (34, .10, 4, 0), (38, .06, 2, 0)]),
            **rot(D, chest=[(6, -14, 40, 0), (10, 6, -30, 0), (14, 8, -38, 0), (18, -18, 34, 0), (26, 2, 26, 0), (32, 4, 24, 0), (34, -8, 30, 0), (38, -4, 24, 0)],
                  head=[(6, 6, -30, 0), (10, -4, 24, 0), (18, 8, -26, 0), (26, -6, -26, 0), (34, 8, -30, 0), (38, 4, -22, 0)],
                  arm_r=[(6, -34, 0, 36), (10, 120, -30, 10), (14, 142, -20, 24), (18, 24, -56, 2), (26, 16, 0, 12), (34, 6, 0, 14), (38, 6, 0, 10)],
                  fore_r=[(6, 40, 0, 0), (10, 6, 0, 0), (14, 40, 0, 0), (18, 6, 0, 0), (26, 24, 0, 0), (38, 16, 0, 0)],
                  arm_l=[(6, 30, 0, -20), (10, -30, 0, -24), (18, -20, 0, -34), (26, 70, 10, -20), (32, 84, 14, -22), (34, 70, 4, -10), (38, 50, 0, -10)],
                  fore_l=[(6, 40, 0, 0), (10, 16, 0, 0), (18, 30, 0, 0), (26, 40, 0, 0), (32, 30, 0, 0), (34, 104, 0, 0), (38, 90, 0, 0)])}


def crater_drop(D, H, hip):    # crouch 12, leap 14, both arms up at 22, dive 24, touches down about 28
    t = legs(D, hip, [(6, .22, 0, 0), (12, .34, 0, 0), (15, .01, 0, 0), (19, .26, 14, 0.26 * hip), (24, .30, 20, 0.30 * hip), (27, .06, 8, 0), (29, .36, 6, 0), (34, .32, 6, 0), (42, .12, 2, 0)])
    return {**t, **rot(D, chest=[(6, -22, 0, 0), (12, -40, 0, 0), (15, 8, 0, 0), (20, 20, 0, 0), (24, 26, 0, 0), (27, -30, 0, 0), (29, -48, 0, 0), (34, -42, 0, 0), (42, -16, 0, 0)],
                       head=[(6, 16, 0, 0), (12, 32, 0, 0), (15, 6, 0, 0), (20, -18, 0, 0), (24, -20, 0, 0), (29, 26, 0, 0), (34, 28, 0, 0), (42, 10, 0, 0)],
                       arm_r=[(6, -26, 0, 20), (12, -52, 0, 26), (15, 60, 0, 20), (20, 158, 0, 14), (24, 172, 0, 12), (27, 80, 0, 10), (29, 46, 0, 16), (34, 44, 0, 18), (42, 20, 0, 12)],
                       arm_l=[(6, -26, 0, -20), (12, -52, 0, -26), (15, 60, 0, -20), (20, 158, 0, -14), (24, 172, 0, -12), (27, 80, 0, -10), (29, 46, 0, -16), (34, 44, 0, -18), (42, 20, 0, -12)],
                       fore_r=[(12, 30, 0, 0), (20, 50, 0, 0), (24, 66, 0, 0), (27, 8, 0, 0), (34, 14, 0, 0)],
                       fore_l=[(12, 30, 0, 0), (20, 50, 0, 0), (24, 66, 0, 0), (27, 8, 0, 0), (34, 14, 0, 0)])}


PLAN = {
    "ink_fade": (46, 28, ink_fade, "alice danger_alice green_alice crazy_one mutant_lana mutant_engel paperblight paperblight_phase2 paperblight_phase3"),
    "afterimage_rush": (46, 32, afterimage_rush, "miss_bloomie red_circle riley mutant_abbie green_bloomie hansel_juvenile danger_bloomie"),
    "hanging_cut": (46, 18, hanging_cut, "miss_circle miss_thavel fen infected_bloomie lord_hansel"),
    "crater_drop": (52, 28, crater_drop, "infected_zip wild_wolf aiden mutant_claire mutant_bubble green_thavel green_circle danger_thavel daniel_barrel lord_hansel_premature"),
}


def fit(fn, model):
    """bind a pose builder to one skeleton: its leg length and its bone names"""
    doc = json.load(open(os.path.join(em.BB, model + ".bbmodel")))
    pivots = {}
    def walk(ns):
        for n in ns:
            if isinstance(n, dict):
                pivots[n["name"]] = n["origin"]
                walk(n.get("children", []))
    walk(doc["outliner"])
    hip = pivots.get("leg_r", pivots.get("thigh_r"))[1]
    def name(b):
        if b in pivots:
            return [b]
        if b == "chest":
            return ["body"]
        if b.startswith("leg_"):
            return ["thigh_" + b[4:]]
        part, _, side = b.partition("_")
        return [f"{part}_{i}_{side}" for i in range(3) if f"{part}_{i}_{side}" in pivots]  # extra arm pairs strike together
    def build(D, H):
        out = {}
        for b, keys in fn(D, H, hip).items():
            for n in name(b):
                out[n] = keys
        missing = [b for b in out if b not in pivots]
        assert not missing, (model, missing)
        return out
    return build


if __name__ == "__main__":
    plan = {}
    for clip, (D, H, fn, models) in PLAN.items():
        for m in models.split():
            plan.setdefault(m, []).append((clip, D, H, fit(fn, m)))
    em.main(plan)
