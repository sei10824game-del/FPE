package com.fpe.entity.characters;

import java.util.List;

import com.fpe.entity.Ability;
import com.fpe.entity.FpeEntity;
import com.fpe.entity.MotionArts;
import com.fpe.entity.FpeFx;
import com.fpe.entity.FpeProjectile;
import com.fpe.entity.FpeUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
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
import org.joml.Vector3f;

/**
 * Mutant Claire (FPE Green, mutant 001): hunched white-hooded wolf-thing whose whole face is a jagged maw.
 * Bites, sleeve flails, satchel swings, pounces, a terror howl (daze + flee), ranged spat fangs / failed tests, ground jaws;
 * crowd control grabs: jaw_lock (maw hold + thrash + toss), sleeve_snare (snag/disarm, reel in, pin); enraged = devour + frenzy.
 * Every tick index below matches the key poses in tools/bbgen/chars/mutant_claire.py.
 */
public class MutantClaire extends FpeEntity {
    private static final DustParticleOptions INK = new DustParticleOptions(new Vector3f(0.08f, 0.08f, 0.1f), 1.4f);
    private static final int WHITE_ARC = 0xD0F2F2F4, BLACK_ARC = 0xD0141418;
    private LivingEntity held;          // victim of devour / jaw_lock / sleeve_snare (null = nothing in her grip)
    private Vec3 trapAt = Vec3.ZERO, snagAt = Vec3.ZERO;

    public MutantClaire(EntityType<? extends FpeEntity> type, Level level) { super(type, level); }

    @Override public Faction faction() { return Faction.MUTANT; }

    @Override public boolean meleeFocus() { return true; }

    public static AttributeSupplier.Builder attributes() { return baseAttributes(100, 7, 0.32, 3, 0.35); }

    @Override public double preferredDistance() { return 1.56; }
    @Override protected int restTicks() { return isEnraged() ? 6 : 14; }

    @Override protected SoundEvent getAmbientSound() { return SoundEvents.WOLF_GROWL; }
    @Override protected SoundEvent getHurtSound(DamageSource s) { return SoundEvents.WOLF_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.WOLF_DEATH; }
    @Override public float getVoicePitch() { return 0.7f; }

    // ------------------------------------------------------------------ helpers
    private void arc(float radius, float sweep, float tilt, double y, int color) {
        FpeFx f = FpeUtil.fx(this, FpeFx.Kind.ARC, position().add(0, y, 0), 0, 7, radius, 0).param(sweep).color(color);
        f.setYRot(getYRot());
        f.setXRot(tilt);
    }

    private void bite(float mult, double reach, double halfAngle) {
        FpeUtil.hitCone(this, reach, halfAngle, dmg(mult), 0.4, 0.15);
        FpeUtil.particles(this, ParticleTypes.CRIT, FpeUtil.ahead(this, 1.67, 1.55), 10, 0.3, 0.3, 0.3, 0.2);
        FpeUtil.sound(this, SoundEvents.EVOKER_FANGS_ATTACK, 1.1f, 1.3f);
        FpeUtil.sound(this, SoundEvents.WOLF_GROWL, 0.8f, 0.6f);
    }

    private void bleed(LivingEntity v, int ticks) {
        v.addEffect(new MobEffectInstance(MobEffects.WITHER, ticks, 0));
    }

    private double groundY(double x, double z, double refY) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, refY + 3, z);
        for (int i = 0; i < 10; i++, p.move(0, -1, 0)) {
            BlockPos b = p.below();
            if (level().getBlockState(p).getCollisionShape(level(), p).isEmpty() && !level().getBlockState(b).getCollisionShape(level(), b).isEmpty()) return p.getY();
        }
        return refY;
    }

    private Vec3 mouth() { return FpeUtil.ahead(this, 0.84, 1.61); }

    private Vec3 hand(boolean right) { return FpeUtil.ahead(this, 0.6, 1.67).add(FpeUtil.right(this).scale(right ? 0.54 : -0.54)); }

    /** nearest valid enemy inside a horizontal cone in front of her (null = whiff) */
    private LivingEntity pick(double range, double halfAngle) {
        Vec3 f = FpeUtil.forward(this);
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (LivingEntity v : FpeUtil.enemiesInRadius(this, position(), range, 2.5, 1.5)) {
            Vec3 d = new Vec3(v.getX() - getX(), 0, v.getZ() - getZ());
            if (d.lengthSqr() > 0.01 && Math.toDegrees(Math.acos(Mth.clamp(d.normalize().dot(f), -1, 1))) > halfAngle) continue;
            if (d.lengthSqr() < bd) { bd = d.lengthSqr(); best = v; }
        }
        return best;
    }

    /** current grip victim if still grabbable, else drops it */
    private LivingEntity grip() {
        if (held != null && (!held.isAlive() || held.isRemoved() || !FpeUtil.canHurt(this, held) || held.distanceToSqr(this) > 100)) held = null;
        return held;
    }

    private void fan(FpeProjectile.Kind kind, Vec3 from, LivingEntity t, int n, double spreadDeg, double speed, float dmg) {
        Vec3 dir = FpeUtil.aim(from, t, speed, 0.4);
        for (int i = 0; i < n; i++) {
            double a = Math.toRadians((i - (n - 1) / 2.0) * spreadDeg);
            double c = Math.cos(a), s = Math.sin(a);
            FpeUtil.projectile(this, kind, from, new Vec3(dir.x * c - dir.z * s, dir.y, dir.x * s + dir.z * c), dmg);
        }
    }

    // ------------------------------------------------------------------ abilities
    @Override
    protected void registerAbilities(List<Ability> out) {
        out.add(MotionArts.craterDrop());
        // 1. Maw chomp: rears + gapes (0-9), lunging snap t11, shakes the prey
        out.add(Ability.of("maw_chomp", 24, 30).range(0, 3.6).weight(5).faceUntil(9).tick((e, t, k) -> {
            MutantClaire c = (MutantClaire) e;
            if (k == 3) FpeUtil.sound(e, SoundEvents.WOLF_GROWL, 1f, 0.5f);
            if (k == 9) e.dashForward(0.55, 0.05);
            if (k == 11) {
                c.bite(1.3f, 2.8, 50);
                for (LivingEntity v : FpeUtil.enemiesInRadius(e, FpeUtil.ahead(e, 1.67, 0), 1.4, 2.5, 1)) c.bleed(v, 40);
            }
        }));

        // 2. Sleeve flail: right sleeve whips across t8, left t15, both slammed overhead t23
        out.add(Ability.of("sleeve_flail", 32, 45).range(0, 3.8).weight(4).tick((e, t, k) -> {
            MutantClaire c = (MutantClaire) e;
            if (k == 6 || k == 13 || k == 21) e.dashForward(0.22, 0);
            if (k == 8 || k == 15) {
                t.invulnerableTime = 0;
                FpeUtil.hitCone(e, 3.35, 80, e.dmg(0.75f), 0.6, 0.15);
                c.arc(2.4f, 150, k == 8 ? 12 : -12, 1.1, WHITE_ARC);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, 0.8f);
                FpeUtil.sound(e, SoundEvents.WOOL_BREAK, 1f, 0.6f);
            }
            if (k == 23) {
                t.invulnerableTime = 0;
                FpeUtil.hitCone(e, 3.35, 45, e.dmg(1.2f), 0.3, 0.0);
                c.arc(2.2f, 100, 80, 1.0, WHITE_ARC);
                for (LivingEntity v : FpeUtil.enemiesInRadius(e, FpeUtil.ahead(e, 1.91, 0), 1.6, 2.5, 1))
                    v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2));
                FpeUtil.particles(e, ParticleTypes.POOF, FpeUtil.ahead(e, 1.91, 0.2), 8, 0.4, 0.1, 0.4, 0.04);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_STRONG, 1.1f, 0.7f);
            }
        }));

        // 3. Bag swing: hauls the satchel back (0-14), whirls it round t17 - huge knockback
        out.add(Ability.of("bag_swing", 34, 70).range(0, 4.2).weight(3).faceUntil(15).tick((e, t, k) -> {
            MutantClaire c = (MutantClaire) e;
            if (k == 8) FpeUtil.sound(e, SoundEvents.ARMOR_EQUIP_LEATHER, 1f, 0.6f);
            if (k == 16) e.dashForward(0.25, 0);
            if (k == 17) {
                FpeUtil.hitCone(e, 4.02, 100, e.dmg(1.5f), 1.8, 0.5);
                c.arc(3.0f, 200, 0, 1.0, WHITE_ARC);
                FpeUtil.particles(e, ParticleTypes.SWEEP_ATTACK, FpeUtil.ahead(e, 2.15, 1.19), 3, 0.6, 0.2, 0.6, 0);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.3f, 0.6f);
                FpeUtil.sound(e, SoundEvents.BOOK_PUT, 1.2f, 0.5f);
            }
        }));

        // 4. Pounce: crouch (0-9), launches t10 at the target, crash-bite landing t20
        out.add(Ability.of("pounce", 36, 80).range(3.5, 11).weight(3).faceUntil(10).tick((e, t, k) -> {
            MutantClaire c = (MutantClaire) e;
            if (k == 4) FpeUtil.sound(e, SoundEvents.WOLF_GROWL, 1.2f, 0.7f);
            if (k == 10) {
                double d = e.distanceTo(t);
                e.dashToward(t.position(), Mth.clamp(d * 0.11, 0.5, 1.25), 0.55);
                FpeUtil.particles(e, ParticleTypes.CLOUD, e.position(), 10, 0.4, 0.05, 0.4, 0.05);
                FpeUtil.sound(e, SoundEvents.RAVAGER_STEP, 1f, 1.4f);
            }
            if (k > 10 && k < 20) e.fallDistance = 0;
            if (k == 20) {
                FpeUtil.hitRadius(e, FpeUtil.ahead(e, 0.96, 0), 2.2, e.dmg(1.5f), 0.7, 0.3);
                c.bite(0.6f, 2.4, 60);
                FpeUtil.fx(e, FpeFx.Kind.RING_SHOCK, e.position().add(0, 0.05, 0), 0, 10, 3.0f, 0);
                FpeUtil.particles(e, ParticleTypes.POOF, e.position(), 14, 0.8, 0.1, 0.8, 0.05);
                FpeUtil.sound(e, SoundEvents.GENERIC_SMALL_FALL, 1.3f, 0.6f);
            }
        }));

        // 5. Talon stomp: right clawed foot raised (0-12), STOMP t14 - shockwave ring
        out.add(Ability.of("talon_stomp", 30, 60).range(0, 3.9).weight(3).tick((e, t, k) -> {
            if (k == 14) {
                Vec3 at = FpeUtil.ahead(e, 0.72, 0);
                FpeUtil.hitRadius(e, at, 2.6, e.dmg(1.1f), 0.8, 0.5);
                FpeUtil.fx(e, FpeFx.Kind.RING_SHOCK, new Vec3(at.x, e.getY() + 0.05, at.z), 0, 12, 4.0f, e.dmg(0.4f));
                FpeUtil.particles(e, INK, at.add(0, 0.2, 0), 20, 0.9, 0.1, 0.9, 0.05);
                FpeUtil.sound(e, SoundEvents.GENERIC_EXPLODE, 0.6f, 1.4f);
                FpeUtil.sound(e, SoundEvents.RAVAGER_STEP, 1.2f, 0.6f);
            }
        }));

        // 6. Howl: coils (0-11), rears up and howls 14-34 - shockwaves t14/22/30 push back, slow + weaken
        out.add(Ability.of("howl", 44, 160).range(0, 8).weight(2).blind().tick((e, t, k) -> {
            if (k == 12) FpeUtil.sound(e, SoundEvents.WOLF_HOWL, 2.0f, 0.55f);
            if (k == 14 || k == 22 || k == 30) {
                float r = 3.5f + (k - 14) * 0.15f;
                FpeUtil.fx(e, FpeFx.Kind.RING_SHOCK, e.position().add(0, 0.1, 0), 0, 12, r + 2, 0);
                for (LivingEntity v : FpeUtil.enemiesInRadius(e, e.position(), r, 3, 1)) {
                    v.invulnerableTime = 0;
                    FpeUtil.hit((FpeEntity) e, v, e.dmg(0.45f), 1.0, 0.25);
                    v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
                    v.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0));
                    if (e.isEnraged()) v.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
                    FpeUtil.daze(v, k == 14 ? 70 : 40);
                }
                FpeUtil.particles(e, ParticleTypes.SONIC_BOOM, e.position().add(0, 2.63, 0), 1, 0, 0, 0, 0);
                FpeUtil.sound(e, SoundEvents.WOLF_HOWL, 1.4f, 0.4f + k * 0.01f);
            }
            // terror: while she howls (14-34) everything close is driven to flee from her
            if (k >= 14 && k <= 34 && k % 2 == 0)
                for (LivingEntity v : FpeUtil.enemiesInRadius(e, e.position(), 6.5, 3, 1)) {
                    Vec3 away = v.position().subtract(e.position()).multiply(1, 0, 1);
                    if (away.lengthSqr() < 1.0E-3) away = FpeUtil.forward(e);
                    FpeUtil.pull(v, v.position().add(away.normalize().scale(4)), 0.32);
                    if (k % 6 == 2) FpeUtil.particles(e, ParticleTypes.SMOKE, v.position().add(0, v.getBbHeight() + 0.3, 0), 3, 0.2, 0.1, 0.2, 0.01);
                }
        }));

        // 13. Jaw lock (grab): gapes + lunges t9, the maw CLAMPS on the nearest prey t10 and lifts it, thrashes it side to side
        //     (gnaw hits t18/26/34), winds up 38-45 and hurls it away to her left t46 (daze). The victim is stunned while held.
        out.add(Ability.of("jaw_lock", 60, 170).range(0, 3.3).weight(2).faceUntil(9)
                .start((e, t, k) -> ((MutantClaire) e).held = null).end((e, t, k) -> ((MutantClaire) e).held = null).tick((e, t, k) -> {
            MutantClaire c = (MutantClaire) e;
            if (k == 2) FpeUtil.sound(e, SoundEvents.WOLF_GROWL, 1.2f, 0.45f);
            if (k == 9) e.dashForward(0.6, 0.05);
            if (k == 10) {
                c.held = c.pick(3.2, 45);
                FpeUtil.sound(e, SoundEvents.EVOKER_FANGS_ATTACK, 1.3f, c.held != null ? 0.6f : 1.2f);
                if (c.held != null) {
                    FpeUtil.hit(c, c.held, e.dmg(0.6f), 0, 0);
                    FpeUtil.stun(c.held, 40);
                    FpeUtil.particles(e, ParticleTypes.CRIT, c.mouth(), 12, 0.3, 0.3, 0.3, 0.2);
                }
            }
            LivingEntity v = c.grip();
            if (v == null || k <= 10) return;
            if (k < 46) {
                // thrash: the prey swings with the head (side peaks on the gnaw ticks), then is wound up to her right
                double side = (k >= 14 && k <= 37) ? 0.35 * Math.sin((k - 14) * Math.PI / 4) : 0;
                double lift = Math.min(0.5, (k - 10) * 0.08);
                FpeUtil.hold(e, v, 1.05, lift, side + (k >= 38 ? (k - 38) * 0.07 : 0));
                if (k == 18 || k == 26 || k == 34) {
                    v.invulnerableTime = 0;
                    FpeUtil.hit(c, v, e.dmg(0.45f), 0, 0);
                    c.bleed(v, 30);
                    FpeUtil.stun(v, 20);
                    FpeUtil.particles(e, ParticleTypes.DAMAGE_INDICATOR, v.position().add(0, 1, 0), 4, 0.3, 0.3, 0.3, 0.1);
                    FpeUtil.sound(e, SoundEvents.FOX_BITE, 1.3f, 0.6f);
                    FpeUtil.sound(e, SoundEvents.WOLF_GROWL, 0.9f, 0.5f);
                }
            } else if (k == 46) {
                Vec3 left = FpeUtil.right(e).scale(-1);
                v.invulnerableTime = 0;
                FpeUtil.hit(c, v, e.dmg(0.7f), 0, 0);
                FpeUtil.fling(v, left.add(FpeUtil.forward(e).scale(0.72)), 1.3, 0.5);
                FpeUtil.daze(v, 50);
                c.held = null;
                c.arc(2.0f, 120, 20, 1.0, BLACK_ARC);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.3f, 0.5f);
            }
        }));

        // 14. Sleeve snare (pull + pin + disarm): cocks the right sleeve back (0-9), LASHES it out t10 - the claws snag the
        //     nearest prey in a line (rips the held item away), REELS it in 11-19, SLAMS it to the floor t20 and pins it under
        //     the sleeve, left-claw rakes t24/30/36, shoves it away t42 (stun).
        out.add(Ability.of("sleeve_snare", 52, 180).range(2.5, 9).weight(2).faceUntil(10)
                .start((e, t, k) -> ((MutantClaire) e).held = null).end((e, t, k) -> ((MutantClaire) e).held = null).tick((e, t, k) -> {
            MutantClaire c = (MutantClaire) e;
            if (k == 4) FpeUtil.sound(e, SoundEvents.ARMOR_EQUIP_LEATHER, 1f, 0.5f);
            if (k == 10) {
                Vec3 from = c.hand(true);
                c.held = c.pick(9.0, 16);
                Vec3 to = c.held != null ? c.held.position().add(0, c.held.getBbHeight() * 0.5, 0) : FpeUtil.ahead(e, 10.15, 1.43);
                for (int i = 0; i <= 12; i++) FpeUtil.particles(e, ParticleTypes.WHITE_ASH, from.lerp(to, i / 12.0), 3, 0.05, 0.05, 0.05, 0);
                FpeUtil.sound(e, SoundEvents.FISHING_BOBBER_THROW, 1.3f, 0.5f);
                if (c.held != null) {
                    c.snagAt = c.held.position();
                    FpeUtil.hit(c, c.held, e.dmg(0.4f), 0, 0);
                    FpeUtil.disarm(c.held);
                    FpeUtil.sound(e, SoundEvents.FISHING_BOBBER_RETRIEVE, 1.4f, 0.6f);
                }
            }
            LivingEntity v = c.grip();
            if (v == null || k <= 10) return;
            Vec3 pin = FpeUtil.ahead(e, 1.67, 0);
            if (k < 20) {
                double p = (k - 10) / 9.0;
                FpeUtil.holdAt(v, c.snagAt.lerp(pin, p * p).add(0, Math.sin(p * Math.PI) * 0.8, 0));
            } else if (k < 42) {
                FpeUtil.holdAt(v, new Vec3(pin.x, c.groundY(pin.x, pin.z, e.getY()), pin.z));
                if (k == 20) {
                    FpeUtil.hit(c, v, e.dmg(0.6f), 0, 0);
                    FpeUtil.stun(v, 30);
                    FpeUtil.particles(e, ParticleTypes.POOF, pin, 10, 0.5, 0.1, 0.5, 0.03);
                    FpeUtil.sound(e, SoundEvents.GENERIC_SMALL_FALL, 1.3f, 0.6f);
                    FpeUtil.sound(e, SoundEvents.RAVAGER_STEP, 1f, 0.7f);
                }
                if (k == 24 || k == 30 || k == 36) {
                    v.invulnerableTime = 0;
                    FpeUtil.hit(c, v, e.dmg(0.4f), 0, 0);
                    FpeUtil.stun(v, 12);
                    FpeUtil.particles(e, ParticleTypes.CRIT, pin.add(0, 0.4, 0), 8, 0.3, 0.2, 0.3, 0.2);
                    FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 1.2f);
                }
            } else if (k == 42) {
                v.invulnerableTime = 0;
                FpeUtil.hit(c, v, e.dmg(0.7f), 0, 0);
                FpeUtil.fling(v, FpeUtil.forward(e), 1.1, 0.35);
                FpeUtil.stun(v, 20);
                c.held = null;
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2f, 0.6f);
            }
        }));

        // 7. Paper storm: digs failed tests + pencils out of the satchel, hurls them t12 (r), t20 (l), t27 (both)
        out.add(Ability.of("paper_storm", 34, 70).range(4, 16).weight(3).tick((e, t, k) -> {
            MutantClaire c = (MutantClaire) e;
            if (k == 5) FpeUtil.sound(e, SoundEvents.BOOK_PAGE_TURN, 1.2f, 0.7f);
            if (k == 12) c.fan(FpeProjectile.Kind.PENCIL, c.hand(true), t, 3, 9, 1.1, e.dmg(0.5f));
            if (k == 20) c.fan(FpeProjectile.Kind.PENCIL, c.hand(false), t, 3, 9, 1.1, e.dmg(0.5f));
            if (k == 27) c.fan(FpeProjectile.Kind.PENCIL, FpeUtil.ahead(e, 0.72, 2.15), t, e.isEnraged() ? 7 : 5, 8, 1.2, e.dmg(0.5f));
            if (k == 12 || k == 20 || k == 27) {
                FpeUtil.particles(e, ParticleTypes.WHITE_ASH, FpeUtil.ahead(e, 1.19, 1.91), 20, 0.6, 0.4, 0.6, 0.05);
                FpeUtil.sound(e, SoundEvents.BOOK_PAGE_TURN, 1.2f, 1.3f);
                FpeUtil.sound(e, SoundEvents.SNOWBALL_THROW, 1f, 0.6f);
            }
        }));

        // 8. Tooth spit: rears back gulping (0-10), spits a fan of fangs t13 and t19
        out.add(Ability.of("tooth_spit", 30, 55).range(3, 14).weight(3).tick((e, t, k) -> {
            MutantClaire c = (MutantClaire) e;
            if (k == 6) FpeUtil.sound(e, SoundEvents.GENERIC_DRINK, 1f, 0.5f);
            if (k == 13 || k == 19) {
                c.fan(FpeProjectile.Kind.DIAMOND, c.mouth(), t, k == 13 ? 3 : 4, 12, 1.2, e.dmg(0.55f));
                FpeUtil.particles(e, INK, c.mouth(), 8, 0.2, 0.2, 0.2, 0.05);
                FpeUtil.sound(e, SoundEvents.LLAMA_SPIT, 1.3f, 0.6f);
            }
        }));

        // 9. Jaw spikes: slams the maw into the floor t14, a line of black fangs erupts toward the target (t14-30)
        out.add(Ability.of("jaw_spikes", 40, 90).range(2.5, 12).weight(3).faceUntil(12).tick((e, t, k) -> {
            MutantClaire c = (MutantClaire) e;
            if (k == 14) {
                FpeUtil.hitRadius(e, FpeUtil.ahead(e, 1.43, 0), 1.6, e.dmg(0.8f), 0.4, 0.4);
                FpeUtil.particles(e, INK, FpeUtil.ahead(e, 1.43, 0.2), 24, 0.6, 0.1, 0.6, 0.05);
                FpeUtil.sound(e, SoundEvents.EVOKER_FANGS_ATTACK, 1.4f, 0.6f);
                FpeUtil.sound(e, SoundEvents.GENERIC_EXPLODE, 0.5f, 1.6f);
            }
            if (k >= 14 && k <= 30 && (k - 14) % 2 == 0) {
                int i = (k - 14) / 2;
                Vec3 f = FpeUtil.forward(e);
                double d = 1.6 + i * 1.3;
                Vec3 p = e.position().add(f.scale(d));
                FpeUtil.fx(e, FpeFx.Kind.SPIKE, new Vec3(p.x, c.groundY(p.x, p.z, e.getY()), p.z), 3, 14, 1.1f, e.dmg(0.8f)).param(0.8f + i * 0.08f);
            }
        }));

        // 10. Maw trap: sleeves raised (0-13), slammed down t16 -> ground jaws open under the target and snap shut t26
        out.add(Ability.of("maw_trap", 36, 100).range(2, 13).weight(2).faceUntil(15).tick((e, t, k) -> {
            MutantClaire c = (MutantClaire) e;
            if (k == 16) {
                c.trapAt = new Vec3(t.getX(), c.groundY(t.getX(), t.getZ(), t.getY()), t.getZ());
                FpeUtil.fx(e, FpeFx.Kind.TENTACLE, c.trapAt, 4, 30, 1.4f, e.dmg(0.4f)).param(0.9f);
                FpeUtil.particles(e, INK, c.trapAt.add(0, 0.1, 0), 20, 0.8, 0.05, 0.8, 0.02);
                FpeUtil.sound(e, SoundEvents.RAVAGER_STEP, 1.2f, 0.5f);
            }
            if (k == 20) {
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    double x = c.trapAt.x + Math.cos(a) * 1.5, z = c.trapAt.z + Math.sin(a) * 1.5;
                    FpeUtil.fx(e, FpeFx.Kind.SPIKE, new Vec3(x, c.groundY(x, z, c.trapAt.y), z), 6, 12, 0.9f, e.dmg(0.9f)).param(1.0f);
                }
            }
            if (k == 26) {
                for (LivingEntity v : FpeUtil.enemiesInRadius(e, c.trapAt, 1.8, 2.5, 1)) {
                    v.invulnerableTime = 0;
                    FpeUtil.hit((FpeEntity) e, v, e.dmg(1.1f), 0, 0.3);
                    c.bleed(v, 60);
                }
                FpeUtil.sound(e, SoundEvents.EVOKER_FANGS_ATTACK, 1.5f, 0.5f);
            }
        }));

        // 11. Devour (enraged signature): sleeve grab t12, hoists prey to the maw, chomps t24/32/40, flings t50
        out.add(Ability.of("devour", 60, 160).range(0, 3.6).weight(4).when(FpeEntity::isEnraged).faceUntil(11)
                .start((e, t, k) -> ((MutantClaire) e).held = null).end((e, t, k) -> ((MutantClaire) e).held = null).tick((e, t, k) -> {
            MutantClaire c = (MutantClaire) e;
            if (k == 10) e.dashForward(0.5, 0);
            if (k == 12) {
                c.held = c.pick(3.4, 60);
                FpeUtil.sound(e, c.held != null ? SoundEvents.WOOL_PLACE : SoundEvents.PLAYER_ATTACK_NODAMAGE, 1f, 0.6f);
                if (c.held != null) { FpeUtil.hit(c, c.held, e.dmg(0.4f), 0, 0); FpeUtil.stun(c.held, 40); }
            }
            LivingEntity v = c.grip();
            if (v == null || k <= 12) return;
            if (k < 50) {
                FpeUtil.hold(e, v, 1.2, Math.min(1.3, (k - 12) * 0.12), 0);
                if (k == 24 || k == 32 || k == 40) {
                    v.invulnerableTime = 0;
                    FpeUtil.hit(c, v, e.dmg(0.7f), 0, 0);
                    c.heal(2.0f);
                    c.bleed(v, 40);
                    FpeUtil.stun(v, 20);
                    FpeUtil.particles(e, ParticleTypes.DAMAGE_INDICATOR, v.position().add(0, 1, 0), 5, 0.3, 0.3, 0.3, 0.1);
                    FpeUtil.sound(e, SoundEvents.GENERIC_EAT, 1.3f, 0.6f);
                    FpeUtil.sound(e, SoundEvents.EVOKER_FANGS_ATTACK, 1f, 1.2f);
                }
            } else if (k == 50) {
                v.invulnerableTime = 0;
                FpeUtil.hit(c, v, e.dmg(0.8f), 0, 0);
                FpeUtil.fling(v, FpeUtil.forward(e), 1.6, 0.6);
                c.held = null;
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.3f, 0.5f);
            }
        }));

        // 12. Frenzy (enraged): four lunging bite + claw rakes t10/18/26/34
        out.add(Ability.of("frenzy", 46, 90).range(0, 5).weight(4).when(FpeEntity::isEnraged).tick((e, t, k) -> {
            MutantClaire c = (MutantClaire) e;
            if (k == 8 || k == 16 || k == 24 || k == 32) { e.snapFace(t); e.dashForward(0.45, 0); }
            if (k == 10 || k == 18 || k == 26 || k == 34) {
                t.invulnerableTime = 0;
                c.bite(k == 34 ? 1.1f : 0.7f, 2.8, 70);
                c.arc(2.2f, 120, k == 34 ? 80 : (k % 16 == 10 ? 30 : -30), 1.1, BLACK_ARC);
            }
        }));
    
        // ---- extra melee (animations: tools/bbgen/extra_melee.py)
        out.add(com.fpe.entity.Ability.of("knee_strike", 28, 40).range(0, 3.3).weight(3).faceUntil(9).tick((e, t, tk) -> { if (tk == 12) { com.fpe.entity.FpeUtil.hitCone(e, 3.35, 40, e.dmg(1.1f), 1.0, 0.5); com.fpe.entity.FpeUtil.sound(e, net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2f, 0.9f); } }));
        out.add(com.fpe.entity.Ability.of("sweep_kick", 32, 50).range(0, 4).weight(3).faceUntil(13).tick((e, t, tk) -> { if (tk == 16) { for (net.minecraft.world.entity.LivingEntity v : com.fpe.entity.FpeUtil.enemiesInRadius(e, e.position(), 3.6, 2, 1)) { if (com.fpe.entity.FpeUtil.hit(e, v, e.dmg(0.9f), 0.9, 0.35)) v.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 40, 2)); } com.fpe.entity.FpeUtil.arc(e, net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK, e.position().add(0, 0.3, 0), 0, 180, 3.6*0.8, 10); com.fpe.entity.FpeUtil.sound(e, net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP, 1.2f, 0.8f); } }));
        out.add(com.fpe.entity.Ability.of("haymaker", 30, 40).range(0, 4).weight(3).faceUntil(10).tick((e, t, tk) -> { if (tk == 13) { com.fpe.entity.FpeUtil.hitCone(e, 4.02, 70, e.dmg(1.3f), 1.5, 0.3); com.fpe.entity.FpeUtil.sound(e, net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_STRONG, 1.2f, 0.6f); } }));
}
}
