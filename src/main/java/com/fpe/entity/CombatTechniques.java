package com.fpe.entity;

import org.joml.Vector3f;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** Short, committed attacks. The cast owns its heading after wind-up. All damage is server side. */
public final class CombatTechniques {
    private CombatTechniques() {}

    public static final String RIM = "compass_rim", BEATS = "alphabet_beats", LIFT = "cleaver_lift",
            BOOK = "book_riposte", DRAFT = "wing_draft", CROSS = "wing_cross";
    public static final float HUB = 2.1f, RIM_RADIUS = 4.8f, RIM_HALF = 93;
    public static final float CROSS_FROM = .75f, CROSS_TO = 6.35f, CROSS_WIDTH = .59f;
    public static final float BEAT_REACH = 3.75f;
    public static float beatYaw(int contact) { return contact == 11 ? -42 : contact == 23 ? 42 : 0; }
    public static float beatHalf(int contact) { return contact == 35 ? 22 : 28; }
    private static final DustParticleOptions MINT = dust(.48f, .97f, .85f);

    private static DustParticleOptions dust(float r, float g, float b) {
        return new DustParticleOptions(new Vector3f(r, g, b), 1.15f);
    }

    // In addition to the cone's team and block trace, use centre distances for the marked floor boundaries.
    private static boolean within(FpeEntity actor, LivingEntity v, double radius) {
        return actor.hasLineOfSight(v) && v.position().subtract(actor.position()).horizontalDistanceSqr() <= radius * radius;
    }

    private static void stroke(FpeEntity e, float range, float yaw, float half, float tilt, double y, int color) {
        FpeCombat.slashArc(e, range, half * 2, tilt, yaw, y, color);
        FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_SWEEP, .85f, tilt > 0 ? 1.24f : .77f);
    }

    public static Ability compassRim() {
        // The space between the pivot and the moving pencil is a safe pocket.
        return Ability.of(RIM, 40, 132).range(2.4, RIM_RADIUS).weight(4).faceUntil(8).tick((e,t,k) -> {
            if (k == 8) FpeUtil.sound(e, SoundEvents.IRON_TRAPDOOR_OPEN, .72f, .74f);
            if (k != 20) return;
            stroke(e, RIM_RADIUS, 0, RIM_HALF, -6, 1.13, 0xFFFFDC89);
            for (LivingEntity v : FpeCombat.cone(e, RIM_RADIUS, RIM_HALF)) {
                Vec3 r = v.position().subtract(e.position()).multiply(1, 0, 1);
                if (r.lengthSqr() < HUB * HUB || !within(e, v, RIM_RADIUS)) continue;
                if (FpeUtil.hit(e, v, e.dmg(1.52f), 0, 0)) {
                    // Carry the victim along the swept circumference, respecting knockback resistance.
                    Vec3 tangent = new Vec3(-r.z, 0, r.x).normalize();
                    FpeUtil.knock(v, v.position().subtract(tangent), .94, .19);
                }
            }
        });
    }

    public static Ability alphabetBeats() {
        // Separate arcs, with a clear middle lane until the final beat. Never reset vanilla i-frames.
        return Ability.of(BEATS, 51, 139).range(0, BEAT_REACH).weight(4).faceUntil(5).tick((e,t,k) -> {
            int beat = (k + 1) / 12;
            if (k < 4 || k > 35) return;
            // Wind-up and contact must address the same side at 11, 23 and 35.
            int contact = k <= 11 ? 11 : k <= 23 ? 23 : 35;
            float offset = beatYaw(contact);
            float half = beatHalf(contact);
            if (k == contact - 6) {
                FpeUtil.sound(e, SoundEvents.NOTE_BLOCK_HAT.value(), .92f, .76f + .29f * beat);
            }
            if (k != contact) return;
            Vec3 aim = FpeCombat.rotY(FpeUtil.forward(e), offset);
            boolean last = k == 35;
            stroke(e, BEAT_REACH, offset, half, last ? 65 : offset * .65f, last ? 1.22 : 1.01, 0xFFE8DEC9);
            for (LivingEntity v : FpeCombat.cone(e, BEAT_REACH, 74)) {
                Vec3 d = v.position().subtract(e.position()).multiply(1,0,1);
                if (!within(e,v,BEAT_REACH) || d.normalize().dot(aim) < Math.cos(Math.toRadians(half))) continue;
                FpeUtil.hit(e,v,e.dmg(last ? 1.28f : .79f),last ? .82 : .14,last ? .24 : .08);
            }
        });
    }

    public static Ability cleaverLift() {
        return Ability.of(LIFT, 40, 124).range(0, 3.05).weight(4).faceUntil(8).tick((e,t,k) -> {
            if (k == 6) FpeUtil.sound(e, SoundEvents.GRINDSTONE_USE, .6f, 1.43f);
            if (k != 12 && k != 24) return;
            boolean lift = k == 12;
            float radius = lift ? 3.05f : 3.55f;
            stroke(e,radius,0,52,lift ? 65 : -24,lift ? .78 : 2.54,0xFFE2F3FF);
            for (LivingEntity v : FpeCombat.cone(e,radius,52)) {
                if (!within(e,v,radius)) continue;
                if (lift) {
                    if (!v.onGround() || !FpeUtil.hit(e,v,e.dmg(.66f),0,0)) continue;
                    // A normal target drops back through the blade plane after twelve gravity steps.
                    double up = .66 * (1 - v.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
                    v.setDeltaMovement(v.getDeltaMovement().multiply(.18,0,.18).add(0,up,0));
                    v.hasImpulse = true;
                    v.hurtMarked = true;
                } else if (!v.onGround() && v.getY() > e.getY() + .47 && v.getY() <= e.getY() + 3.6) {
                    FpeUtil.hit(e,v,e.dmg(1.15f),.85,.04);
                }
            }
        });
    }

    /** One physical blow against an open book, never a projectile, contact from behind, or ongoing immunity. */
    public static boolean catchesBlow(FpeEntity e, DamageSource source) {
        if (e.animTime < 6 || e.animTime > 15 || !BOOK.equals(e.currentAbilityId())
                || source.is(DamageTypeTags.BYPASSES_SHIELD) || source.is(DamageTypeTags.IS_PROJECTILE)
                || source.is(DamageTypeTags.IS_EXPLOSION)
                || !(source.getDirectEntity() instanceof LivingEntity attacker) || attacker != source.getEntity()) return false;
        return FpeCombat.cone(e, 3, 61).contains(attacker) && within(e,attacker,3);
    }

    public static void bookStrike(FpeEntity e, int k, boolean caught) {
        if (k == 5) FpeUtil.sound(e,SoundEvents.BOOK_PAGE_TURN,1.1f,.85f);
        if (k != 19) return;
        float radius = caught ? 3.6f : 2.55f;
        stroke(e,radius,0,61,12,1,caught ? 0xFF85FFD6 : 0xFFE4EFDF);
        for (LivingEntity v : FpeCombat.cone(e,radius,61)) {
            if (within(e,v,radius)) FpeUtil.hit(e,v,e.dmg(caught ? 2.1f : .83f),caught ? 1.26 : .36,.18);
        }
    }

    public static Ability wingDraft() {
        return Ability.of(DRAFT, 46, 151).range(1.5,6).weight(4).faceUntil(7).tick((e,t,k) -> {
            if (k == 7) FpeUtil.sound(e,SoundEvents.PHANTOM_FLAP,1.1f,.63f);
            if (k == 10 || k == 14 || k == 18) {
                FpeUtil.arc(e,MINT,e.position().add(0,.65,0),e.getYRot(),68,6-(k-10)*.51,18);
                for (LivingEntity v : FpeCombat.cone(e,6,68)) {
                    Vec3 to = e.position().subtract(v.position()).multiply(1,0,1);
                    if (!within(e,v,6) || to.lengthSqr() < 1.25 * 1.25) continue;
                    double strength = .46 * (1 - v.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
                    if (strength <= 0) continue;
                    Vec3 pull = to.normalize().scale(strength);
                    v.setDeltaMovement(pull.x, v.getDeltaMovement().y, pull.z);
                    v.hasImpulse = true;
                    v.hurtMarked = true;
                }
            }
            if (k == 27) {
                stroke(e,3.2f,0,102,-5,1.24,0xFFA3FF50);
                FpeUtil.sound(e,SoundEvents.PHANTOM_SWOOP,1,.82f);
                for (LivingEntity v : FpeCombat.cone(e,3.2,102))
                    if (within(e,v,3.2)) FpeUtil.hit(e,v,e.dmg(1.32f),1.14,.34);
            }
        });
    }

    public static double lane(double depth) { return .54 * (depth - 3.5); }

    public static Ability wingCross() {
        return Ability.of(CROSS, 42, 132).range(1,CROSS_TO).weight(4).faceUntil(7).tick((e,t,k) -> {
            if (k != 8 && k != 15 && k != 21) return;
            Vec3 forward = FpeUtil.forward(e), side = new Vec3(-forward.z,0,forward.x);
            if (k != 21) {
                FpeUtil.sound(e,SoundEvents.PHANTOM_FLAP,.85f,k == 8 ? .8f : 1.2f);
                return;
            }
            // Evaluate the union once. A crossing is a bonus, never two independent hits.
            FpeUtil.sound(e,SoundEvents.TRIDENT_RIPTIDE_1, .8f,1.31f);
            for (LivingEntity v : FpeCombat.cone(e,7,85)) {
                Vec3 d = v.position().subtract(e.position());
                double z = forward.dot(d), x = Math.abs(side.dot(d));
                if (z < CROSS_FROM || z > CROSS_TO || !e.hasLineOfSight(v)) continue;
                double gap = Math.abs(lane(z));
                if (Math.abs(x-gap) > CROSS_WIDTH) continue;
                boolean both = x + gap <= CROSS_WIDTH;
                if (FpeUtil.hit(e,v,e.dmg(both ? 1.74f : 1.05f),both ? .94 : .54,.24) && both)
                    FpeUtil.particles(e,ParticleTypes.CRIT,v.getBoundingBox().getCenter(),12,.26,.35,.26,.11);
            }
        });
    }
}
