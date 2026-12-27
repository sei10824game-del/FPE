package com.fpe.entity.characters;

import java.util.List;

import com.fpe.entity.TerrainCombat;
import com.fpe.entity.TeacherTactics;
import com.fpe.entity.Ability;
import com.fpe.entity.CombatTechniques;
import com.fpe.entity.FpeEntity;
import com.fpe.entity.MotionArts;
import com.fpe.entity.FpeFx;
import com.fpe.entity.FpeUtil;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Miss Thavel – the alphabet teacher. Giant shard claw on her right arm, ABC blocks in her crown.
 * Pure melee brawler: every attack is a claw / block / body strike at close range (gap-closers included).
 * Every tick index below matches the key poses in tools/bbgen/chars/miss_thavel.py.
 */
public class MissThavel extends FpeEntity {
    private boolean grabbed;
    /** crowd-control victim of claw_slam / abc_cage / detention_pin (null = nobody held) */
    private LivingEntity held;
    private Vec3 heldFrom = Vec3.ZERO;

    public MissThavel(EntityType<? extends FpeEntity> type, Level level) { super(type, level); }

    @Override public Faction faction() { return Faction.MISS; }

    @Override public boolean meleeFocus() { return true; }

    public static AttributeSupplier.Builder attributes() { return baseAttributes(130, 7, 0.29, 5, 0.35); }

    @Override public double preferredDistance() { return 2.04; }
    @Override protected int restTicks() { return isEnraged() ? 7 : 16; }

    // ------------------------------------------------------------------ positions
    /** world position of the giant claw (right hand) */
    static Vec3 claw(FpeEntity e, double fwd, double up) { return e.position().add(FpeUtil.forward(e).scale(fwd)).add(FpeUtil.right(e).scale(0.8)).add(0, up, 0); }

    static void slashArc(FpeEntity e, float radius, float sweep, float tilt, float yawOff, double y, int color) {
        FpeFx f = FpeUtil.fx(e, FpeFx.Kind.ARC, e.position().add(0, y, 0), 0, 7, radius, 0).param(sweep).color(color);
        f.setYRot(e.getYRot() + yawOff);
        f.setXRot(tilt);
    }

    static Vec3 rotY(Vec3 v, double deg) {
        double a = Math.toRadians(deg), c = Math.cos(a), s = Math.sin(a);
        return new Vec3(v.x * c - v.z * s, v.y, v.x * s + v.z * c);
    }

    /** nearest hurtable enemy in a horizontal cone in front of e (null if none) */
    static LivingEntity pick(FpeEntity e, double range, double halfAngle) {
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        Vec3 f = FpeUtil.forward(e);
        for (LivingEntity v : FpeUtil.enemiesInRadius(e, e.position(), range, 2.5, 1.5)) {
            Vec3 d = new Vec3(v.getX() - e.getX(), 0, v.getZ() - e.getZ());
            if (d.lengthSqr() > 0.04 && Math.toDegrees(Math.acos(Mth.clamp(d.normalize().dot(f), -1, 1))) > halfAngle) continue;
            if (d.lengthSqr() < bd) { bd = d.lengthSqr(); best = v; }
        }
        return best;
    }

    /** current held victim; dropped if dead / removed / no longer hurtable (e.g. switched to creative) */
    LivingEntity victim() {
        if (held != null && (!held.isAlive() || held.isRemoved() || !FpeUtil.canHurt(this, held))) held = null;
        return held;
    }

    // ------------------------------------------------------------------ abilities
    @Override
    protected void registerAbilities(List<Ability> out) {
        out.add(MotionArts.hangingCut());
        out.add(TeacherTactics.ceilingAmbush());
        out.add(TerrainCombat.wallSlam());
        // 1. Rake: three-hit claw combo (t9 forehand, t18 backhand, t30 overhead rake)
        out.add(Ability.of("rake", 40, 50).range(0, 4.6).weight(4).tick((e, t, tk) -> {
            if (tk == 7 || tk == 16) e.dashForward(0.32, 0);
            if (tk == 27) e.dashForward(0.45, 0.05);
            if (tk == 9 || tk == 18) {
                t.invulnerableTime = 0;
                FpeUtil.hitCone(e, 4.08, 75, e.dmg(0.8f), 0.45, 0.15);
                slashArc(e, 3.32f, 150, tk == 9 ? 15 : -15, 0, 1.75, 0xE0302A3A);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, tk == 9 ? 0.7f : 0.85f);
            }
            if (tk == 30) {
                t.invulnerableTime = 0;
                FpeUtil.hitCone(e, 4.34, 50, e.dmg(1.25f), 0.9, 0.25);
                slashArc(e, 3.06f, 120, 75, 0, 1.46, 0xF0201C28);
                FpeUtil.particles(e, ParticleTypes.CRIT, FpeUtil.ahead(e, 2.63, 0.3), 14, 0.5, 0.2, 0.5, 0.25);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_STRONG, 1f, 0.6f);
            }
        }));

        // 2. Claw smash: rears up (0-20), slams at t22 -> cone hit + shockwave (+ ring of shards around the impact when enraged)
        out.add(Ability.of("claw_smash", 44, 100).range(0, 5.1).weight(2).faceUntil(20).tick((e, t, tk) -> {
            if (tk == 6) FpeUtil.sound(e, SoundEvents.RAVAGER_ROAR, 0.7f, 1.6f);
            if (tk == 22) {
                Vec3 at = FpeUtil.ahead(e, 2.77, 0.05);
                FpeUtil.hitCone(e, 4.46, 60, e.dmg(1.6f), 1.0, 0.5);
                FpeUtil.fx(e, FpeFx.Kind.RING_SHOCK, at, 0, 12, 3.5f, e.dmg(0.6f)).color(0xC0302838);
                FpeUtil.particles(e, ParticleTypes.EXPLOSION, at, 2, 0.4, 0.1, 0.4, 0);
                FpeUtil.particles(e, ParticleTypes.LARGE_SMOKE, at, 16, 1.0, 0.2, 1.0, 0.04);
                FpeUtil.sound(e, SoundEvents.ANVIL_LAND, 1f, 0.5f);
                FpeUtil.sound(e, SoundEvents.GENERIC_EXPLODE, 0.8f, 0.8f);
                if (e.isEnraged()) for (int i = 0; i < 5; i++)
                    FpeUtil.fx(e, FpeFx.Kind.SPIKE, at.add(rotY(new Vec3(1.4, 0, 0), i * 72 + 15)), 4 + i, 30, 1.0f, e.dmg(0.8f)).param(1.1f);
            }
        }));

        // 3. Scratch lunge: low crouch, explosive gap-closing dash at t10, rising claw at t14
        out.add(Ability.of("scratch_lunge", 30, 80).range(3.5, 9).weight(2).faceUntil(10).tick((e, t, tk) -> {
            if (tk == 10) {
                e.dashToward(t.position(), Math.min(1.5, 0.35 + e.distanceTo(t) * 0.17), 0.22);
                FpeUtil.sound(e, SoundEvents.PHANTOM_SWOOP, 1f, 1.2f);
            }
            if (tk > 10 && tk < 17) FpeUtil.particles(e, ParticleTypes.SQUID_INK, e.position().add(0, 0.6, 0), 2, 0.2, 0.3, 0.2, 0.01);
            if (tk == 14) {
                FpeUtil.hitCone(e, 3.32, 60, e.dmg(1.2f), 0.7, 0.35);
                slashArc(e, 2.81f, 130, -45, 0, 1.6, 0xE0302A3A);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_CRIT, 1f, 0.8f);
            }
        }));

        // 4. Grab & rip: lunging grab (t10), lifts & squeezes the victim (t16/22/28), rips and flings at t36 (bleeds)
        out.add(Ability.of("grab_rip", 52, 140).range(0, 4.1).weight(2).faceUntil(10).start((e, t, tk) -> ((MissThavel) e).grabbed = false).tick((e, t, tk) -> {
            MissThavel b = (MissThavel) e;
            if (tk == 6) e.dashForward(0.4, 0);
            if (tk == 10) {
                Vec3 to = t.position().subtract(e.position());
                double ang = Math.toDegrees(Math.acos(Mth.clamp(new Vec3(to.x, 0, to.z).normalize().dot(FpeUtil.forward(e)), -1, 1)));
                b.grabbed = e.distanceTo(t) < 3.6 && ang < 60 && FpeUtil.canHurt(e, t);
                FpeUtil.sound(e, b.grabbed ? SoundEvents.PLAYER_ATTACK_KNOCKBACK : SoundEvents.PLAYER_ATTACK_NODAMAGE, 1f, 0.6f);
                if (b.grabbed) FpeUtil.hit(e, t, e.dmg(0.4f), 0, 0);
            }
            if (b.grabbed && tk > 10 && tk < 36) {
                Vec3 hold = claw(e, 1.5, 0.6 + Math.min(1.2, (tk - 10) * 0.08)).subtract(0, t.getBbHeight() * 0.4, 0);
                t.setDeltaMovement(hold.subtract(t.position()).scale(0.5));
                t.hurtMarked = true;
                t.fallDistance = 0;
                if (tk == 16 || tk == 22 || tk == 28) {
                    t.invulnerableTime = 0;
                    FpeUtil.hit(e, t, e.dmg(0.35f), 0, 0);
                    FpeUtil.particles(e, ParticleTypes.DAMAGE_INDICATOR, t.position().add(0, 1, 0), 4, 0.3, 0.3, 0.3, 0.1);
                    FpeUtil.sound(e, SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, 1f, 0.7f);
                }
            }
            if (tk == 36) {
                if (b.grabbed) {
                    t.invulnerableTime = 0;
                    FpeUtil.hit(e, t, e.dmg(1.7f), 1.7, 0.6);
                    bleed(t, 60);
                    FpeUtil.particles(e, ParticleTypes.SWEEP_ATTACK, t.position().add(0, 1, 0), 3, 0.4, 0.4, 0.4, 0);
                } else FpeUtil.hitCone(e, 3.32, 60, e.dmg(0.9f), 0.8, 0.3);
                slashArc(e, 2.55f, 140, 30, 0, 1.75, 0xF0201C28);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_STRONG, 1f, 0.5f);
                b.grabbed = false;
            }
        }).end((e, t, tk) -> ((MissThavel) e).grabbed = false));

        // 5. Screech: inhales (0-10), point-blank shriek t12 (knockback + slow + nausea in a short cone)
        out.add(Ability.of("screech", 36, 120).range(0, 5.7).weight(2).tick((e, t, tk) -> {
            if (tk == 12) {
                FpeUtil.sound(e, SoundEvents.GHAST_SCREAM, 1.4f, 0.7f);
                FpeUtil.sound(e, SoundEvents.RAVAGER_ROAR, 1f, 1.5f);
                FpeUtil.hitCone(e, 5.74, 50, e.dmg(0.6f), 1.6, 0.4);
                for (LivingEntity v : FpeUtil.enemiesInRadius(e, e.position(), 4.5, 3, 1)) {
                    Vec3 d = v.position().subtract(e.position());
                    if (new Vec3(d.x, 0, d.z).normalize().dot(FpeUtil.forward(e)) > 0.6) {
                        v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 1));
                        v.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 80, 0));
                    }
                }
            }
            if (tk >= 12 && tk <= 20 && tk % 2 == 0) {
                double dist = 1.0 + (tk - 12) * 0.4;
                FpeUtil.particles(e, ParticleTypes.SONIC_BOOM, FpeUtil.ahead(e, dist, 1.5), 1, 0, 0, 0, 0);
                FpeUtil.particles(e, ParticleTypes.NOTE, FpeUtil.ahead(e, dist, 1.6), 3, 0.6, 0.4, 0.6, 1);
            }
        }));

        // 6. Shard quake: both hands raised (0-12), double slam t14 -> ring of claw-shards bursts up around her,
        //    claw rips upward at t24 -> a fan of shards tears out of the floor right in front of her
        out.add(Ability.of("shard_quake", 40, 130).range(0, 5.1).weight(2).faceUntil(13).tick((e, t, tk) -> {
            if (tk == 4) FpeUtil.sound(e, SoundEvents.WITCH_CELEBRATE, 1f, 0.7f);
            if (tk == 14) {
                FpeUtil.hitRadius(e, e.position(), 3.32, e.dmg(1.0f), 0.8, 0.45);
                int n = e.isEnraged() ? 10 : 8;
                for (int i = 0; i < n; i++)
                    FpeUtil.fx(e, FpeFx.Kind.SPIKE, e.position().add(rotY(FpeUtil.forward(e), i * 360.0 / n).scale(1.7)), 1 + i % 3, 24, 0.8f, e.dmg(0.6f)).param(0.9f);
                FpeUtil.particles(e, ParticleTypes.LARGE_SMOKE, e.position().add(0, 0.1, 0), 14, 1.2, 0.1, 1.2, 0.03);
                FpeUtil.sound(e, SoundEvents.ANVIL_LAND, 1f, 0.6f);
            }
            if (tk == 24) {
                t.invulnerableTime = 0;
                FpeUtil.hitCone(e, 4.08, 55, e.dmg(1.1f), 0.5, 0.8);
                for (int i = -1; i <= 1; i++)
                    FpeUtil.fx(e, FpeFx.Kind.SPIKE, e.position().add(rotY(FpeUtil.forward(e), i * 25).scale(2.0 + (i == 0 ? 0.6 : 0))), 0, 22, 0.9f, e.dmg(0.8f)).param(1.4f);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, 0.5f);
            }
        }));

        // 7. Spin shred: coils (0-8), whirls three times with the claw flung out - ring hits at t10/16/22 (enraged: bleeding cuts)
        out.add(Ability.of("spin_shred", 36, 90).range(0, 4.3).weight(3).faceUntil(8).tick((e, t, tk) -> {
            if (tk == 9) e.dashForward(0.25, 0);
            if (tk == 10 || tk == 16 || tk == 22) {
                t.invulnerableTime = 0;
                FpeUtil.hitRadius(e, e.position().add(0, 1.31, 0), 3.0, e.dmg(0.75f), 0.5, 0.2);
                if (e.isEnraged()) for (LivingEntity v : FpeUtil.enemiesInRadius(e, e.position(), 3.0, 2, 1)) bleed(v, 40);
                slashArc(e, 3.57f, 360, 0, 0, 1.46, 0xD0302A3A);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, 0.6f + (tk - 10) * 0.03f);
            }
            if (tk == 26) FpeUtil.sound(e, SoundEvents.WITCH_CELEBRATE, 0.8f, 1.5f);
        }));

        // 8. Block bash: plucks the C block off her crown (t5), steps in and smashes it on the victim's head (t12, dazes),
        //    then a backhand claw tear (t22)
        out.add(Ability.of("block_bash", 36, 70).range(0, 4.1).weight(3).faceUntil(11).tick((e, t, tk) -> {
            if (tk == 5) FpeUtil.sound(e, SoundEvents.WOOD_HIT, 0.8f, 1.6f);
            if (tk == 10) e.dashForward(0.3, 0);
            if (tk == 12) {
                FpeUtil.hitCone(e, 3.57, 55, e.dmg(1.0f), 0.4, 0.1);
                for (LivingEntity v : FpeUtil.enemiesInRadius(e, FpeUtil.ahead(e, 2.04, 0), 1.6, 2, 1))
                    v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2));
                Vec3 at = FpeUtil.ahead(e, 2.04, 2.04);
                FpeUtil.particles(e, ParticleTypes.CRIT, at, 12, 0.3, 0.3, 0.3, 0.3);
                FpeUtil.particles(e, ParticleTypes.POOF, at, 6, 0.2, 0.2, 0.2, 0.05);
                FpeUtil.sound(e, SoundEvents.WOOD_BREAK, 1.2f, 0.7f);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1f, 0.6f);
            }
            if (tk == 22) {
                t.invulnerableTime = 0;
                FpeUtil.hitCone(e, 4.08, 70, e.dmg(0.9f), 0.9, 0.25);
                slashArc(e, 3.32f, 150, -20, 0, 1.6, 0xE0302A3A);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, 0.7f);
            }
        }));

        // 9. Skewer: claw fingers bunched into a spear, cocked back (0-10), lunging thrust t12 pierces a line and makes the
        //    victim bleed, twist, then rips the claw out at t20 (drags the victim in)
        out.add(Ability.of("skewer", 32, 80).range(0, 5.4).weight(3).faceUntil(10).tick((e, t, tk) -> {
            if (tk == 4) FpeUtil.sound(e, SoundEvents.CROSSBOW_LOADING_MIDDLE, 1f, 0.6f);
            if (tk == 11) e.dashForward(0.5, 0);
            if (tk == 12) {
                Vec3 from = FpeUtil.ahead(e, 0.58, 1.6), to = FpeUtil.ahead(e, 5.84, 1.6);
                FpeUtil.hitLine(e, from, to, 0.8, e.dmg(1.3f), 0.2, 0.05);
                for (LivingEntity v : FpeUtil.enemiesInRadius(e, FpeUtil.ahead(e, 3.21, 0), 1.9, 2, 1)) bleed(v, 70);
                FpeUtil.particles(e, ParticleTypes.CRIT, FpeUtil.ahead(e, 3.5, 1.6), 10, 0.6, 0.1, 0.6, 0.3);
                FpeUtil.sound(e, SoundEvents.TRIDENT_HIT, 1f, 0.7f);
            }
            if (tk == 20) {
                t.invulnerableTime = 0;
                FpeUtil.hitCone(e, 3.57, 45, e.dmg(0.5f), -0.5, 0.1);
                FpeUtil.particles(e, ParticleTypes.DAMAGE_INDICATOR, FpeUtil.ahead(e, 2.63, 1.6), 5, 0.3, 0.3, 0.3, 0.1);
                FpeUtil.sound(e, SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, 1f, 0.6f);
            }
        }));

        // 10. Pounce: crouches (0-8), leaps at the target (t8), crashes down claws-first (t18), pins and rakes twice (t24/t29)
        out.add(Ability.of("pounce", 40, 110).range(4, 10).weight(2).faceUntil(8).tick((e, t, tk) -> {
            if (tk == 3) FpeUtil.sound(e, SoundEvents.CAT_HISS, 1f, 0.6f);
            if (tk == 8) {
                e.dashToward(t.position(), Mth.clamp(e.distanceTo(t) / 6.4, 0.5, 1.5), 0.42);
                FpeUtil.sound(e, SoundEvents.PHANTOM_FLAP, 1f, 0.8f);
            }
            if (tk > 8 && tk < 18) FpeUtil.particles(e, ParticleTypes.SQUID_INK, e.position().add(0, 1.17, 0), 2, 0.2, 0.3, 0.2, 0.01);
            if (tk == 18) {
                FpeUtil.hitRadius(e, FpeUtil.ahead(e, 0.88, 0), 2.3, e.dmg(1.3f), 0.3, 0.1);
                for (LivingEntity v : FpeUtil.enemiesInRadius(e, FpeUtil.ahead(e, 0.88, 0), 2.3, 2, 1))
                    v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 4));
                FpeUtil.particles(e, ParticleTypes.LARGE_SMOKE, e.position(), 10, 0.8, 0.1, 0.8, 0.03);
                FpeUtil.sound(e, SoundEvents.ANVIL_LAND, 0.8f, 0.8f);
            }
            if (tk == 24 || tk == 29) {
                t.invulnerableTime = 0;
                FpeUtil.hitCone(e, 3.06, 70, e.dmg(0.55f), tk == 29 ? 0.8 : 0.1, 0.1);
                slashArc(e, 2.3f, 120, tk == 24 ? 80 : 60, tk == 24 ? 15 : -15, 0.4, 0xE0302A3A);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, tk == 24 ? 0.8f : 0.65f);
            }
        }));

        // 11. ABC combo: writes A-B-C with her claw on the victim: A = inverted-V double chop (t10),
        //     B = two quick hooks (t20/t23), C = huge crescent sweep (t34)
        out.add(Ability.of("abc_combo", 46, 80).range(0, 4.6).weight(3).tick((e, t, tk) -> {
            if (tk == 8 || tk == 18) e.dashForward(0.28, 0);
            if (tk == 31) e.dashForward(0.4, 0);
            if (tk == 10) {
                t.invulnerableTime = 0;
                FpeUtil.hitCone(e, 3.83, 50, e.dmg(0.9f), 0.3, 0.1);
                slashArc(e, 2.81f, 90, 70, 20, 1.9, 0xE0302A3A);
                slashArc(e, 2.81f, 90, 70, -20, 1.9, 0xE0302A3A);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_STRONG, 1f, 0.8f);
            }
            if (tk == 20 || tk == 23) {
                t.invulnerableTime = 0;
                FpeUtil.hitCone(e, 3.57, 60, e.dmg(0.5f), 0.2, 0.1);
                slashArc(e, 1.8f, 160, tk == 20 ? 30 : -30, 0, tk == 20 ? 1.5 : 0.8, 0xE0302A3A);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, tk == 20 ? 0.9f : 1.0f);
            }
            if (tk == 34) {
                t.invulnerableTime = 0;
                FpeUtil.hitCone(e, 4.59, 95, e.dmg(1.2f), 1.1, 0.3);
                slashArc(e, 4.08f, 200, 0, 0, 1.46, 0xF0201C28);
                FpeUtil.particles(e, ParticleTypes.CRIT, FpeUtil.ahead(e, 2.63, 1.46), 14, 1.2, 0.2, 1.2, 0.25);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_STRONG, 1f, 0.55f);
            }
        }));

        // 12. Crown headbutt: rears back (0-9), dashes and rams her ABC crown into the victim (t11): heavy knockback + daze
        out.add(Ability.of("crown_headbutt", 30, 90).range(0, 4.3).weight(2).faceUntil(9).tick((e, t, tk) -> {
            if (tk == 3) FpeUtil.sound(e, SoundEvents.WITCH_CELEBRATE, 1f, 1.2f);
            if (tk == 9) e.dashForward(0.55, 0.05);
            if (tk == 11) {
                FpeUtil.hitCone(e, 3.06, 50, e.dmg(1.0f), 1.5, 0.35);
                for (LivingEntity v : FpeUtil.enemiesInRadius(e, FpeUtil.ahead(e, 1.75, 0), 1.6, 2, 1)) {
                    v.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 70, 0));
                    v.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));
                }
                FpeUtil.particles(e, ParticleTypes.CRIT, FpeUtil.ahead(e, 1.46, 2.48), 14, 0.3, 0.3, 0.3, 0.3);
                FpeUtil.sound(e, SoundEvents.WOOD_HIT, 1.4f, 0.6f);
                FpeUtil.sound(e, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.9f, 0.9f);
            }
        }));

        // 13. ENRAGED - Alphabet frenzy: cackles with both hands up (0-12), then ten alternating talon/claw slashes
        //     while stalking forward (t14..t50, every 4 ticks), final two-handed "Z" slam (t60) with a shockwave + bleed
        out.add(Ability.of("alphabet_frenzy", 76, 220).range(0, 5.7).weight(3).when(FpeEntity::isEnraged).tick((e, t, tk) -> {
            if (tk == 4) FpeUtil.sound(e, SoundEvents.WITCH_CELEBRATE, 1.5f, 0.8f);
            if (tk >= 14 && tk <= 50 && (tk - 14) % 4 == 0) {
                int letter = (tk - 14) / 4;
                boolean claw = letter % 2 == 1;
                e.snapFace(t);
                e.dashForward(0.18, 0);
                t.invulnerableTime = 0;
                FpeUtil.hitCone(e, claw ? 3.0 : 2.6, 70, e.dmg(claw ? 0.5f : 0.35f), 0.15, 0.05);
                slashArc(e, claw ? 2.4f : 1.8f, 130, claw ? -25 : 25, 0, 1.1, 0xE0302A3A);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 0.7f + letter * 0.06f);
            }
            if (tk == 58) e.dashForward(0.35, 0.05);
            if (tk == 60) {
                t.invulnerableTime = 0;
                Vec3 at = FpeUtil.ahead(e, 2.63, 0.05);
                FpeUtil.hitCone(e, 4.59, 70, e.dmg(1.6f), 1.4, 0.5);
                for (LivingEntity v : FpeUtil.enemiesInRadius(e, at, 2.5, 2, 1)) bleed(v, 80);
                slashArc(e, 3.83f, 160, 60, 0, 2.04, 0xF0201C28);
                FpeUtil.fx(e, FpeFx.Kind.RING_SHOCK, at, 0, 12, 3.2f, e.dmg(0.6f)).color(0xC0302838);
                FpeUtil.particles(e, ParticleTypes.EXPLOSION, at, 2, 0.4, 0.1, 0.4, 0);
                FpeUtil.sound(e, SoundEvents.ANVIL_LAND, 1f, 0.5f);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_STRONG, 1f, 0.5f);
            }
        }));

        // 14. CC - Claw slam: lunges (t6), snatches the nearest victim in front with the giant claw (t9), hoists it over her
        //     head and squeezes (t16/t22), rears back (t29-34) and SLAMS it into the floor at t36 (stun + daze + shockwave)
        out.add(Ability.of("claw_slam", 56, 170).range(0, 4.3).weight(2).faceUntil(8).start((e, t, tk) -> ((MissThavel) e).held = null).tick((e, t, tk) -> {
            MissThavel b = (MissThavel) e;
            if (tk == 2) FpeUtil.sound(e, SoundEvents.CAT_HISS, 1f, 0.7f);
            if (tk == 6) e.dashForward(0.4, 0);
            if (tk == 9) {
                b.held = pick(e, 3.4, 50);
                if (b.held != null && FpeUtil.hit(e, b.held, e.dmg(0.4f), 0, 0)) FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1f, 0.5f);
                else { b.held = null; FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_NODAMAGE, 1f, 0.6f); }
            }
            LivingEntity v = b.victim();
            if (v != null && tk > 9 && tk < 36) {
                double lift = Math.min(1, (tk - 9) / 7.0);
                double rear = tk < 29 ? 0 : Math.min(1, (tk - 29) / 5.0);
                FpeUtil.hold(e, v, 1.25 - 0.6 * rear, 0.3 + 1.5 * lift + 0.6 * rear, 0.45 - 0.2 * lift);
                if (tk == 16 || tk == 22) {
                    v.invulnerableTime = 0;
                    FpeUtil.hit(e, v, e.dmg(0.3f), 0, 0);
                    FpeUtil.particles(e, ParticleTypes.DAMAGE_INDICATOR, v.position().add(0, 1, 0), 4, 0.3, 0.3, 0.3, 0.1);
                    FpeUtil.sound(e, SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, 1f, 0.6f);
                }
            }
            if (tk == 36) {
                Vec3 at = FpeUtil.ahead(e, 2.48, 0.05);
                if (v != null) {
                    FpeUtil.holdAt(v, at);
                    v.invulnerableTime = 0;
                    FpeUtil.hit(e, v, e.dmg(1.4f), 0, 0);
                    FpeUtil.stun(v, 30);
                    FpeUtil.daze(v, 50);
                } else FpeUtil.hitCone(e, 3.57, 50, e.dmg(0.9f), 0.6, 0.2);
                b.held = null;
                FpeUtil.fx(e, FpeFx.Kind.RING_SHOCK, at, 0, 10, 2.6f, e.dmg(0.4f)).color(0xC0302838);
                FpeUtil.particles(e, ParticleTypes.EXPLOSION, at, 1, 0.2, 0.1, 0.2, 0);
                FpeUtil.particles(e, ParticleTypes.LARGE_SMOKE, at, 12, 0.8, 0.1, 0.8, 0.03);
                FpeUtil.sound(e, SoundEvents.ANVIL_LAND, 1f, 0.55f);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_STRONG, 1f, 0.5f);
            }
        }).end((e, t, tk) -> ((MissThavel) e).held = null));

        // 15. CC - ABC cage: plucks all three crown blocks (t4), lobs them at the target (t12); at t16 they slam down as a
        //     cage of pillars: everyone inside is stunned and the target is locked in the middle; she points and cackles,
        //     then clenches the claw at t30 -> the cage crushes inwards (damage + daze); released at t38
        out.add(Ability.of("abc_cage", 44, 190).range(2.5, 9).weight(2).faceUntil(12).start((e, t, tk) -> ((MissThavel) e).held = null).tick((e, t, tk) -> {
            MissThavel b = (MissThavel) e;
            if (tk == 4) FpeUtil.sound(e, SoundEvents.WOOD_HIT, 0.8f, 1.6f);
            if (tk == 12) {
                b.held = FpeUtil.canHurt(e, t) && e.distanceTo(t) < 10 ? t : pick(e, 9, 35);
                b.heldFrom = b.held != null ? b.held.position() : FpeUtil.ahead(e, 5.84, 0);
                for (int i = 0; i < 6; i++)
                    FpeUtil.fx(e, FpeFx.Kind.SPIKE, b.heldFrom.add(rotY(new Vec3(1.15, 0, 0), i * 60 + 30)), 4, 30, 0.6f, 0).param(1.6f);
                FpeUtil.sound(e, SoundEvents.SNOWBALL_THROW, 1f, 0.5f);
            }
            if (tk > 12 && tk < 16)
                FpeUtil.particles(e, ParticleTypes.CRIT, e.position().add(0, 3.5, 0).lerp(b.heldFrom.add(0, 2.5, 0), (tk - 12) / 4.0), 3, 0.1, 0.1, 0.1, 0);
            LivingEntity v = b.victim();
            if (tk == 16) {
                for (LivingEntity o : FpeUtil.enemiesInRadius(e, b.heldFrom, 1.5, 2.5, 1)) { FpeUtil.stun(o, 34); FpeUtil.hit(e, o, e.dmg(0.4f), 0, 0); }
                FpeUtil.particles(e, ParticleTypes.POOF, b.heldFrom.add(0, 1, 0), 14, 0.8, 0.6, 0.8, 0.02);
                FpeUtil.sound(e, SoundEvents.WOOD_PLACE, 1.4f, 0.5f);
                FpeUtil.sound(e, SoundEvents.ANVIL_PLACE, 0.6f, 1.4f);
            }
            if (v != null && tk >= 16 && tk < 38) FpeUtil.holdAt(v, b.heldFrom);
            if (tk == 20) FpeUtil.sound(e, SoundEvents.WITCH_CELEBRATE, 1.2f, 0.9f);
            if (tk == 30) {
                for (LivingEntity o : FpeUtil.enemiesInRadius(e, b.heldFrom, 1.5, 2.5, 1)) {
                    o.invulnerableTime = 0;
                    FpeUtil.hit(e, o, e.dmg(e.isEnraged() ? 1.3f : 1.0f), 0, 0);
                    FpeUtil.daze(o, 50);
                }
                FpeUtil.particles(e, ParticleTypes.CRIT, b.heldFrom.add(0, 1, 0), 20, 0.5, 0.6, 0.5, 0.3);
                FpeUtil.particles(e, ParticleTypes.POOF, b.heldFrom.add(0, 1, 0), 10, 0.4, 0.4, 0.4, 0.05);
                FpeUtil.sound(e, SoundEvents.WOOD_BREAK, 1.4f, 0.6f);
                FpeUtil.sound(e, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 1f, 0.8f);
            }
            if (tk == 38) b.held = null;
        }).end((e, t, tk) -> ((MissThavel) e).held = null));

        // 16. CC - Detention pin: lashes the claw out along a line (t8) and hooks the first victim, reels it in (t9-16),
        //     slams it to the floor and pins it under the claw (t17, knocks the held item out of a player's hand), stabs it
        //     with the left talons (t24/t30/t36) and flicks it away at t46 (dazed)
        out.add(Ability.of("detention_pin", 60, 220).range(2.5, 7).weight(1).faceUntil(8).start((e, t, tk) -> ((MissThavel) e).held = null).tick((e, t, tk) -> {
            MissThavel b = (MissThavel) e;
            if (tk == 3) FpeUtil.sound(e, SoundEvents.CROSSBOW_LOADING_MIDDLE, 1f, 0.5f);
            if (tk == 8) {
                b.held = pick(e, 7, 22);
                FpeUtil.particles(e, ParticleTypes.SQUID_INK, FpeUtil.ahead(e, 4.38, 1.75), 10, 1.4, 0.1, 0.1, 0.02);
                if (b.held != null && FpeUtil.hit(e, b.held, e.dmg(0.5f), 0, 0)) {
                    b.heldFrom = b.held.position();
                    FpeUtil.sound(e, SoundEvents.FISHING_BOBBER_RETRIEVE, 1.2f, 0.6f);
                } else { b.held = null; FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_NODAMAGE, 1f, 0.6f); }
            }
            LivingEntity v = b.victim();
            if (v != null && tk > 8 && tk < 17) {
                double k = Math.min(1, (tk - 8) / 7.0);
                FpeUtil.holdAt(v, b.heldFrom.lerp(FpeUtil.ahead(e, 2.04, 0.4), k).add(0, Math.sin(k * Math.PI) * 0.8, 0));
            }
            if (tk == 17) {
                if (v != null) {
                    FpeUtil.holdAt(v, FpeUtil.ahead(e, 2.04, 0));
                    v.invulnerableTime = 0;
                    FpeUtil.hit(e, v, e.dmg(0.6f), 0, 0);
                    FpeUtil.disarm(v);
                } else FpeUtil.hitCone(e, 3.06, 45, e.dmg(0.6f), 0.4, 0.1);
                FpeUtil.particles(e, ParticleTypes.LARGE_SMOKE, FpeUtil.ahead(e, 2.04, 0.1), 10, 0.5, 0.1, 0.5, 0.03);
                FpeUtil.sound(e, SoundEvents.ANVIL_LAND, 0.8f, 0.7f);
            }
            if (v != null && tk > 17 && tk < 46) {
                FpeUtil.hold(e, v, 1.4, 0, 0.25);
                if (tk == 24 || tk == 30 || tk == 36) {
                    v.invulnerableTime = 0;
                    FpeUtil.hit(e, v, e.dmg(0.3f), 0, 0);
                    FpeUtil.particles(e, ParticleTypes.DAMAGE_INDICATOR, v.position().add(0, 0.5, 0), 3, 0.2, 0.2, 0.2, 0.1);
                    FpeUtil.sound(e, SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, 1f, 0.8f);
                }
                if (tk == 27) FpeUtil.sound(e, SoundEvents.WITCH_CELEBRATE, 1f, 1.1f);
            }
            if (tk == 46) {
                if (v != null) {
                    v.invulnerableTime = 0;
                    FpeUtil.hit(e, v, e.dmg(0.6f), 0, 0);
                    FpeUtil.fling(v, FpeUtil.forward(e), 1.1, 0.45);
                    FpeUtil.daze(v, 40);
                }
                b.held = null;
                slashArc(e, 2.55f, 120, 60, 0, 0.6, 0xE0302A3A);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1f, 0.6f);
            }
        }).end((e, t, tk) -> ((MissThavel) e).held = null));
        out.add(CombatTechniques.alphabetBeats());
    }

    /** ink bleed: black hearts (wither) for a short while */
    static void bleed(LivingEntity v, int ticks) { v.addEffect(new MobEffectInstance(MobEffects.WITHER, ticks, 0)); }

    // ------------------------------------------------------------------ sounds
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.WITCH_CELEBRATE; }
    @Override protected SoundEvent getHurtSound(DamageSource s) { return SoundEvents.WITCH_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.WITCH_DEATH; }
    @Override public int getAmbientSoundInterval() { return 220; }
}
