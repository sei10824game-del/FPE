"""Small planted-foot knee motion for the normal teachers' idle loops."""
import math


def soft_knees(animation, upper, lower, minimum, maximum):
    """Alternate relaxed knees without moving the ankles fore/aft.

    Lengths are hip-to-knee and knee-to-ankle rig distances. Solve the hip
    angle from the knee angle, and counter-rotate the ankle to keep the foot
    level. This replaces idle leg tracks only; attack tracks are independent.
    """
    for side, offset in (("r", 0), ("l", 1)):
        hip, knee, ankle = [], [], []
        for t, phase in ((0, 0), (20, 0.5), (40, 1), (60, 0.5), (80, 0)):
            bend = minimum + (maximum - minimum) * (phase if not offset else 1 - phase)
            rad = math.radians(bend)
            thigh = math.degrees(math.atan2(lower * math.sin(rad), upper + lower * math.cos(rad)))
            hip.append((t, thigh, 0, 0))
            knee.append((t, -bend, 0, 0))
            ankle.append((t, bend - thigh, 0, 0))
        for bone, keys in (("leg_" + side, hip), ("shin_" + side, knee), ("foot_" + side, ankle)):
            animation.tr.setdefault(bone, {})["rotation"] = keys
