package com.fpe.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Four shared attacks built on what the renderer can show: dissolve, afterimages, cuts that hang in the air, a weighty landing.
 * Clips are written by tools/bbgen/motion_arts.py; the ticks below must match it.
 */
public final class MotionArts {
    private MotionArts() {}

    public static final String FADE = "ink_fade", RUSH = "afterimage_rush", CUT = "hanging_cut", DROP = "crater_drop";
    /** the client shows a dash about four ticks late, so the push comes five ticks before its cut */
    private static final int[] DASH = {6, 16, 27};

    /** 0 = solid, 1 = gone (read by the renderer): melts into ink, is gone while it steps behind the victim at 12, reforms by 22 */
    public static float faded(float t) { return Math.max(0, Math.min(1, t < 13 ? (t - 4) / 7f : (22 - t) / 6f)); }

    /** melts away, reforms behind the victim, holds the raised arm long enough to turn round, then cuts at 28 */
    public static Ability inkFade() {
        return Ability.of(FADE, 46, 170).range(3, 14).weight(3).closer().faceUntil(25).tick((e, v, t) -> {
            if (t == 3) FpeUtil.sound(e, SoundEvents.SQUID_SQUIRT, 0.9f, 0.6f);
            if (t > 3 && t < 12) FpeUtil.particles(e, ParticleTypes.SQUID_INK, e.position().add(0, e.getBbHeight() * (1 - t / 14.0), 0), 3, 0.25, 0.15, 0.25, 0.02);
            if (t == 12) FpeCombat.shadowStep(e, v);
            if (t == 22) FpeUtil.sound(e, SoundEvents.TRIDENT_RETURN, 0.8f, 0.6f);
            if (t == 26) e.dashForward(0.35, 0);
            if (t == 28) {
                FpeCombat.slashArc(e, 3.4f, 150, 12, 0, e.getBbHeight() * 0.55, FpeCombat.SLASH);
                FpeCombat.cut(e, 3.4, 70, e.dmg(1.35f), 0.6, 0.15, 40, false);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, 0.7f);
            }
        });
    }

    /** three dashes past alternating shoulders (6 / 16 / 27), each closed by a cut five ticks later (11 / 21 / 32) */
    public static Ability afterimageRush() {
        return Ability.of(RUSH, 46, 160).range(2.5, 10).weight(3).closer().faceUntil(40).tick((e, v, t) -> {
            for (int i = 0; i < DASH.length; i++) {
                boolean last = i == DASH.length - 1;
                if (t == DASH[i]) {
                    Vec3 to = v.position().add(FpeUtil.right(e).scale(last ? 0 : i == 0 ? 1.7 : -1.7));
                    e.dashToward(to, Math.max(0.4, Math.min(1.5, e.distanceTo(v) / 2.2)), 0.04);
                    FpeUtil.sound(e, SoundEvents.PHANTOM_FLAP, 0.7f, 1.5f + i * 0.15f);
                }
                if (t == DASH[i] + 5) {
                    FpeCombat.slashArc(e, 2.9f, last ? 170 : 130, last ? 0 : i == 0 ? 24 : -24, 0, e.getBbHeight() * 0.55, FpeCombat.SLASH);
                    FpeCombat.cut(e, 2.9, 75, e.dmg(last ? 1.1f : 0.6f), last ? 0.8 : 0.15, 0.1, 0, i > 0);
                    FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 1f + i * 0.12f);
                }
            }
        });
    }

    /** crossing cuts at 10 and 18; what they drew stays in the air and bursts at 34, so the spot must be left */
    public static Ability hangingCut() {
        return Ability.of(CUT, 46, 140).range(0, 5).weight(3).faceUntil(17).tick((e, v, t) -> {
            if (t == 10 || t == 18) {
                float tilt = t == 10 ? 35 : -35;
                float big = Math.max(0, e.getBbWidth() - 0.8f);
                double mid = Math.min(e.getBbHeight() * 0.55, Math.max(0.8, v.getY() + v.getBbHeight() * 0.7 - e.getY()));
                FpeCombat.slashArc(e, 3.2f + big, 150, tilt, 0, mid, FpeCombat.SLASH);
                FpeCombat.cut(e, 3.0, 65, e.dmg(0.6f), 0.1, 0.05, 0, t == 18);
                FpeUtil.fx(e, FpeFx.Kind.RIFT, FpeUtil.ahead(e, 2.4 + big, mid), 34 - t, 42 - t, 2.2f + big * 0.5f, e.dmg(0.9f), fx -> fx.param(tilt));
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, t == 10 ? 0.8f : 1f);
            }
            if (t == 28) FpeUtil.sound(e, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2f, 1.6f);
        });
    }

    /** crouches, marks where the victim stands at 14, leaps, dives on the mark from 24 and hits two ticks after touching the ground, when players see it land */
    public static Ability craterDrop() {
        Vec3[] mark = new Vec3[1];
        int[] landed = new int[1];
        return Ability.of(DROP, 52, 190).range(4, 11).weight(3).closer().faceUntil(15)
                .when(e -> e.onGround() && !e.isInWater() && e.level().noCollision(e, e.getBoundingBox().expandTowards(0, 3.5, 0)))
                .start((e, v, t) -> { mark[0] = null; landed[0] = 0; }).tick((e, v, t) -> {
            if (t == 4) FpeUtil.sound(e, SoundEvents.RAVAGER_STEP, 1f, 0.6f);
            if (t > 3 && t < 14 && t % 2 == 0) FpeUtil.particles(e, ParticleTypes.POOF, e.position().add(0, 0.1, 0), 3, e.getBbWidth(), 0, e.getBbWidth(), 0.02);
            if (t == 14) {
                mark[0] = v.position();
                e.dashToward(mark[0], Math.min(1.7, e.distanceTo(v) * 0.16), 0.8);
                // warning only: gone one tick before its own burst, the landing does the damage
                FpeUtil.fx(e, FpeFx.Kind.RING_TRAP, mark[0].add(0, 0.05, 0), 15, 14, 3.2f + Math.max(0, e.getBbWidth() - 0.8f), 0);
                FpeUtil.sound(e, SoundEvents.GOAT_LONG_JUMP, 1f, 0.7f);
            }
            if (t < 14 || mark[0] == null) return;
            e.resetFallDistance();
            if (t < 24) return;
            if (landed[0] == 0 && (e.onGround() || t == 34)) landed[0] = t + 2;
            if (landed[0] > 0 && t < landed[0]) return;
            if (t == landed[0]) {
                mark[0] = null;
                FpeUtil.hitRadius(e, e.position(), 3.2 + Math.max(0, e.getBbWidth() - 0.8), e.dmg(1.5f), 0.9, 0.5);
                FpeUtil.fx(e, FpeFx.Kind.RING_SHOCK, e.position().add(0, 0.1, 0), 0, 12, 5.5f, e.dmg(0.5f));
                FpeUtil.sound(e, SoundEvents.GENERIC_EXPLODE, 0.8f, 0.7f);
            } else {
                Vec3 to = mark[0].subtract(e.position());
                e.setDeltaMovement(to.x * 0.35, -1.1, to.z * 0.35);
                e.hasImpulse = true;
            }
        });
    }
}
