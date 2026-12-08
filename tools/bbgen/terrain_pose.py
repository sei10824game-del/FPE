"""Authored shared timing for the normal teachers' contextual wall shove."""


def wall_slam(animation_type, rest):
    a = animation_type("wall_slam", 44)
    a.rot("body", (0, 0, 0, 0), (8, 0, -12, -3), (10, 0, 0, 0),
          (20, -4, -18, -4), (22, 6, 15, 3), (31, 6, 15, 3), (44, 0, 0, 0))
    a.rot("chest", (0, -4, 0, 0), (8, -8, -12, -4), (10, 4, 8, 0),
          (20, -8, -20, -4), (22, 12, 18, 4), (31, 10, 18, 4), (44, -4, 0, 0))
    a.rot("head", (0, 0, 0, 4), (10, 0, -8, 0), (20, 0, -12, 0), (22, 0, -8, 0), (44, 0, 0, 4))
    for bone, draw, grip, shove in (("arm_r", (-18, -12, 32), (70, -8, 10), (84, 0, 8)),
                                   ("fore_r", (40, 0, 0), (18, 0, 0), (4, 0, 0))):
        start = rest.get(bone, (0, 0, 0))
        a.rot(bone, (0, *start), (8, *draw), (10, *grip), (20, *draw),
              (22, *shove), (31, *shove), (44, *start))
    for side in ("r", "l"):
        a.rot("leg_" + side, (0, 0, 0, 0), (20, 8, 0, 0), (22, 12 if side == "r" else -8, 0, 0), (44, 0, 0, 0))
        a.rot("shin_" + side, (0, 0, 0, 0), (20, -12, 0, 0), (31, -10, 0, 0), (44, 0, 0, 0))
    a.done()
