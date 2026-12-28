package com.fpe.client.model;

import com.fpe.entity.CombatFootwork;
import com.fpe.entity.characters.InsanityCircle;
import com.fpe.entity.characters.ZombieAuCharacter;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** Short gestures layered over the actual walk cycle. No replacement of attack or death poses. */
final class FootworkPose {
    private FootworkPose() {}

    private static float pulse(float t, float start, float end) {
        return t <= start || t >= end ? 0 : Mth.sin(Mth.PI * (t - start) / (end - start));
    }

    private static void aim(ModelParts parts, String bone, float w, float x, float y, float z) {
        ModelPart p = parts.get(bone);
        p.xRot = Mth.rotLerp(w, p.xRot * Mth.RAD_TO_DEG, x) * Mth.DEG_TO_RAD;
        p.yRot = Mth.rotLerp(w, p.yRot * Mth.RAD_TO_DEG, y) * Mth.DEG_TO_RAD;
        p.zRot = Mth.rotLerp(w, p.zRot * Mth.RAD_TO_DEG, z) * Mth.DEG_TO_RAD;
    }

    static void apply(ModelParts parts, AnimCtx c) {
        int step = c.fpe.combatStep();
        if (step == 0 || !c.idle() || c.death > 0 || c.stance != 0) return;
        float t = CombatFootwork.progress(step, c.fpe.level().getGameTime(), c.partial);
        float w = pulse(t, 0, 1), s = CombatFootwork.side(step);
        if (w <= 0) return;
        float pitch, yaw, bank;
        switch (CombatFootwork.style(step)) {
            case ORBIT -> {
                pitch = 6 * w;
                yaw = 23 * s * w;
                bank = -9 * s * w;
                parts.addRot("arm_l", -27 * w, 12 * s * w, -14 * w);
                parts.addRot("arm_r", 16 * w, 0, 15 * w);
                parts.addRot("comp", 24 * w, -19 * s * w, 12 * w);
                parts.addRot("c_needle", 0, -12 * w, 0);
                parts.addRot("c_pencil", 0, 12 * w, 0);
            }
            case FEINT -> {
                float flash = pulse(t, 0, .33f), recoil = pulse(t, .25f, .67f);
                pitch = 10 * flash - 7 * recoil + 12 * pulse(t, .67f, 1);
                yaw = s * (28 * flash - 26 * recoil);
                bank = -8 * w * s;
                parts.addRot(s > 0 ? "arm_r" : "arm_l", -55 * flash, 6 * s * w, 18 * s * w);
                parts.addRot(s > 0 ? "arm_l" : "arm_r", -30 * recoil, 0, -21 * s * w);
            }
            case CUTBACK -> {
                float plant = pulse(t, 0, .43f), cross = pulse(t, .37f, 1);
                pitch = 19 * w;
                yaw = s * (22 * plant - 31 * cross);
                bank = s * (-13 * plant + 17 * cross);
                c.stepBend = .055f * pulse(t, .11f, .85f);
                parts.addRot("arm_r", -39 * plant + 20 * cross, 0, 24 * w);
                parts.addRot("arm_l", -20 * cross, -12 * w, -31 * w);
                parts.addRot("blade", -14 * w, 0, -15 * w);
            }
            case VEIL, SLIP -> {
                boolean slip = CombatFootwork.style(step) == CombatFootwork.Style.SLIP;
                pitch = (slip ? 17 : 9) * w;
                yaw = 24 * s * w;
                bank = (slip ? -23 : -15) * s * w;
                c.stepBend = (slip ? .048f : .014f) * w;
                float sweep = pulse(t, .14f, 1);
                parts.addRot("arm_r", 21 * sweep, 12 * s * w, 21 * w);
                parts.addRot("arm_l", 21 * sweep, 12 * s * w, -21 * w);
            }
            case SIGHT -> {
                float settle = Math.min(1, t * 2.2f) * Math.min(1, (1 - t) * 6);
                pitch = 5 * w;
                yaw = 12 * s * pulse(t, 0, .73f);
                bank = -8 * s * pulse(t, 0, .68f);
                if (c.fpe instanceof ZombieAuCharacter z && z.role().style.equals("gun")) {
                    // Bring the muzzle up only after the first step. Fire still needs an actual volley.
                    aim(parts, "arm_r", settle, -87, 8, -9);
                    aim(parts, "fore_r", settle, 9, 0, 0);
                    aim(parts, "weapon", settle, 164, 86, 0);
                    aim(parts, "arm_l", settle, -66, -12, 30);
                    aim(parts, "fore_l", settle, 44, 0, -27);
                } else {
                    parts.addRot("arm_r", -18 * w, 0, 5 * w);
                    parts.addRot("arm_l", -10 * w, 0, -9 * w);
                }
            }
            case GUARD -> {
                pitch = 8 * w;
                yaw = -16 * s * w;
                bank = -6 * s * w;
                c.stepBend = .024f * w;
                if (c.fpe instanceof ZombieAuCharacter z && z.role() == ZombieAuCharacter.Role.SURVIVOR_KEVIN) {
                    aim(parts, "arm_r", w, -44, 10, -7);
                    aim(parts, "fore_r", w, -43, 0, 1);
                    aim(parts, "weapon", w, 83, 14, 8);
                    aim(parts, "arm_l", w, -39, -11, 6);
                } else {
                    parts.addRot("arm_l", -22 * w, 8 * w, -14 * w);
                    parts.addRot("arm_r", -7 * w, 0, 9 * w);
                }
            }
            case STALK -> {
                float load = pulse(t, 0, .84f);
                pitch = 20 * load;
                yaw = s * 18 * w;
                bank = -7 * s * w;
                c.stepBend = .065f * load;
                parts.addRot("arm_r", 22 * load, 0, 20 * w);
                parts.addRot("arm_l", 22 * load, 0, -20 * w);
            }
            case WING -> {
                float down = pulse(t, .13f, .67f), lift = pulse(t, 0, .31f) + pulse(t, .56f, 1);
                pitch = -6 * lift + 11 * down;
                yaw = 12 * s * w;
                bank = -18 * s * w;
                float flap = 52 * down - 27 * lift;
                parts.addRot("wing_r", 9 * w, -flap, 24 * lift + 10 * s * w);
                parts.addRot("wing_l", 9 * w, flap, -24 * lift + 10 * s * w);
                parts.addRot("arm_r", 18 * w, 0, 30 * w);
                parts.addRot("arm_l", 18 * w, 0, -30 * w);
            }
            case STAGGER -> {
                float hitch = pulse(t, 0, .42f) - pulse(t, .45f, 1);
                pitch = 11 * w - 7 * hitch;
                yaw = 19 * s * hitch;
                bank = 14 * s * hitch;
                parts.addRot("head", 0, 0, 12 * s * hitch);
                parts.addRot("arm_r", -31 * pulse(t, .16f, 1), 0, 12 * w);
                parts.addRot("arm_l", -15 * w, 0, -17 * w);
            }
            case PIVOT -> {
                pitch = 4 * w;
                yaw = 18 * s * pulse(t, .10f, 1);
                bank = -5 * s * w;
                parts.addRot("arm_r", -10 * w, 0, 12 * w);
                parts.addRot("arm_l", -10 * w, 0, -12 * w);
            }
            default -> { return; }
        }
        if (c.fpe instanceof InsanityCircle) {
            // This rig's coil hangs from armR. Pivot around the vertical axis to keep it off the floor.
            parts.addRot("torso", 0, yaw, 0);
            parts.addRot("armL", -24 * w, 0, -12 * w);
            parts.addRot("armR", 0, -13 * s * w, 0);
            parts.addRot("head", 0, -.86f * yaw, 0);
            return;
        }
        parts.addRot("chest", pitch, yaw, bank);
        // Keep the eyes up. The walk cycle, the torso and vanilla look control all pitch down.
        float gaze = Mth.clamp(c.headPitch, 0, 45) * .58f * w;
        parts.addRot("head", -.91f * pitch - gaze, -.88f * yaw, -.71f * bank);
    }
}
