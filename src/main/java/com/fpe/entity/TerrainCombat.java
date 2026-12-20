package com.fpe.entity;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Contextual attacks use real collision geometry; they never edit terrain. */
public final class TerrainCombat {
    private TerrainCombat() {}

    /** Bloomie's grounded wall kick: one physical launch and one slash per enemy. */
    public static Ability wallRebound() {
        WallRebound state = new WallRebound();
        return Ability.of("wall_rebound", 38, 160).range(2.8, 7.5).weight(2).closer().faceUntil(12)
                .when(e -> rearWall(e) != null)
                .start((e, v, t) -> state.clear())
                .tick(state::tick)
                .end((e, v, t) -> state.clear());
    }

    private static BlockHitResult rearWall(FpeEntity e) {
        if (!e.onGround() || e.isInWater() || e.isPassenger()) return null;
        Vec3 from = e.getBoundingBox().getCenter();
        BlockHitResult hit = e.level().clip(new ClipContext(from,
                from.subtract(FpeUtil.forward(e).scale(e.getBbWidth() * 0.5 + 0.65)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
        return hit.getType() == HitResult.Type.BLOCK && hit.getDirection().getAxis().isHorizontal() ? hit : null;
    }

    private static final class WallRebound {
        private final java.util.Set<java.util.UUID> struck = new java.util.HashSet<>();
        private Vec3 launch, direction;

        void clear() { struck.clear(); launch = null; direction = null; }

        void tick(FpeEntity e, LivingEntity target, int t) {
            if (!e.isAlive() || target == null || target.level() != e.level() || !FpeUtil.canHurt(e, target)) {
                clear();
                return;
            }
            if (t == 4) FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 1.2f);
            if (t == 12) {
                BlockHitResult wall = rearWall(e);
                Vec3 forward = FpeUtil.forward(e);
                if (wall == null || !e.hasLineOfSight(target)
                        || !e.level().noCollision(e, e.getBoundingBox().expandTowards(forward.scale(0.6).add(0, 0.4, 0)))) return;
                launch = e.position();
                direction = forward;
                e.dashForward(1.15, 0.25);
                e.hurtMarked = true;
                var block = e.level().getBlockState(wall.getBlockPos());
                FpeUtil.particles(e, new BlockParticleOption(ParticleTypes.BLOCK, block), wall.getLocation(), 12, 0.2, 0.3, 0.2, 0.05);
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.9f, 1.2f);
            }
            if (launch == null || t < 14 || t > 24 || t % 2 != 0) return;
            // An accepted impulse is not arrival. A blocked or stationary launch cannot hit.
            if (e.position().subtract(launch).dot(direction) < 0.35
                    || e.getDeltaMovement().dot(direction) < 0.08) return;
            if (t == 14) FpeCombat.slashArc(e, 1.9f, 120, 15, 0, 1.0, FpeCombat.SLASH);
            for (LivingEntity victim : FpeCombat.cone(e, 1.9, 60)) {
                if (e.hasLineOfSight(victim) && struck.add(victim.getUUID())
                        && FpeUtil.hit(e, victim, e.dmg(1.2f), 0.6, 0.1)) {
                    FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_CRIT, 0.85f, 1.25f);
                }
            }
        }
    }

    /** Each ability owns its grab state: no static victim or cross-attacker cooldown. */
    public static Ability wallSlam() {
        WallSlam state = new WallSlam();
        return Ability.of("wall_slam", 44, 180).grabAt(10).range(0, 3.2).weight(2).faceUntil(10)
                .when(e -> canSlam(e, e.getTarget(), FpeUtil.forward(e)))
                .start((e, v, t) -> state.clear())
                .tick(state::tick)
                .end((e, v, t) -> state.clear());
    }

    private static BlockHitResult wallAhead(FpeEntity attacker, LivingEntity victim, Vec3 direction) {
        return wallFrom(attacker, victim, victim == null ? Vec3.ZERO : victim.getBoundingBox().getCenter(), direction);
    }

    private static BlockHitResult wallFrom(FpeEntity attacker, LivingEntity victim, Vec3 from, Vec3 direction) {
        if (victim == null || !FpeUtil.canHurt(attacker, victim)
                || victim.level() != attacker.level() || !attacker.hasLineOfSight(victim)) return null;
        BlockHitResult hit = attacker.level().clip(new ClipContext(from, from.add(direction.scale(4)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, victim));
        if (hit.getType() != HitResult.Type.BLOCK || hit.getDirection().getAxis().isVertical()
                || hit.getLocation().distanceTo(from) < 0.05) return null;
        return hit;
    }

    private static Vec3 gripPosition(FpeEntity e, LivingEntity victim) {
        Vec3 center = FpeUtil.ahead(e, 1.25, 0.1);
        // Keep the authored hand offset in open rooms, but center a victim when
        // the side wall of a narrow corridor would intersect its entire body.
        for (Vec3 point : new Vec3[] {center.add(FpeUtil.right(e).scale(0.45)), center}) {
            if (!e.level().getBlockCollisions(victim,
                    victim.getBoundingBox().move(point.subtract(victim.position()))).iterator().hasNext()) return point;
        }
        return null;
    }

    private static boolean canSlam(FpeEntity e, LivingEntity victim, Vec3 direction) {
        if (wallAhead(e, victim, direction) == null) return false;
        Vec3 grip = gripPosition(e, victim);
        // A wall within four blocks of the enemy can become unreachable after
        // pulling it back to the hand. Validate the actual planned release too.
        return grip != null && wallFrom(e, victim, grip.add(0, victim.getBbHeight() * 0.5, 0), direction) != null;
    }

    private static final class WallSlam {
        private LivingEntity held;
        private Vec3 direction;

        void clear() { held = null; direction = null; }

        void tick(FpeEntity e, LivingEntity target, int t) {
            if (t == 3) FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.6f);
            if (t == 10) {
                clear();
                Vec3 forward = FpeUtil.forward(e);
                Vec3 toward = target == null ? Vec3.ZERO : target.position().subtract(e.position()).multiply(1, 0, 1);
                if (target == null || e.distanceTo(target) > 3.2 || toward.normalize().dot(forward) < 0.5
                        || !canSlam(e, target, forward)
                        || !e.level().noCollision(target, target.getBoundingBox())) return;
                if (!FpeUtil.hit(e, target, e.dmg(0.35f), 0, 0)) return;
                held = target;
                direction = forward;
                FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.9f, 0.65f);
            }
            if (held == null) return;
            if (!e.isAlive() || !held.isAlive() || held.isRemoved() || held.level() != e.level()
                    || !FpeUtil.canHurt(e, held) || !e.hasLineOfSight(held)
                    || e.distanceTo(held) > 7) { clear(); return; }
            if (t > 10 && t < 22) {
                Vec3 hand = gripPosition(e, held);
                if (hand == null) { clear(); return; }
                Vec3 movement = hand.subtract(held.position());
                if (movement.length() > 0.45) movement = movement.normalize().scale(0.45);
                // Vanilla collision constrains the grab too; do not teleport through walls.
                held.move(MoverType.SELF, movement);
                FpeUtil.holdAt(held, held.position());
                return;
            }
            if (t >= 22 && t <= 31) {
                if (t == 22 && wallAhead(e, held, direction) == null) { clear(); return; }
                Vec3 before = held.position();
                Vec3 requested = direction.scale(0.45);
                held.move(MoverType.SELF, requested);
                Vec3 actual = held.position().subtract(before);
                FpeUtil.holdAt(held, held.position());
                // Require an actual clipped move and solid horizontal contact now.
                // Floors, water, vanished walls and missed shoves cannot award impact damage.
                boolean contact = requested.subtract(actual).dot(direction) > 0.02
                        && e.level().getBlockCollisions(held, held.getBoundingBox().move(direction.scale(0.08)))
                                .iterator().hasNext();
                if (contact) {
                    LivingEntity victim = held;
                    Vec3 impactDirection = direction;
                    clear(); // exactly one impact, even when hurt is cancelled
                    victim.invulnerableTime = 0;
                    if (FpeUtil.hit(e, victim, e.dmg(1.5f), 0, 0)) {
                        FpeUtil.stun(victim, 25);
                        FpeUtil.daze(victim, 35);
                        Vec3 at = victim.getBoundingBox().getCenter().add(impactDirection.scale(victim.getBbWidth() * 0.5 + 0.08));
                        var block = e.level().getBlockState(net.minecraft.core.BlockPos.containing(at));
                        FpeUtil.particles(e, new BlockParticleOption(ParticleTypes.BLOCK, block), at, 18, 0.25, 0.4, 0.25, 0.06);
                        FpeUtil.particles(e, ParticleTypes.CRIT, at, 8, 0.2, 0.3, 0.2, 0.1);
                        FpeUtil.sound(e, SoundEvents.ANVIL_LAND, 0.85f, 0.65f);
                    }
                }
            }
            if (t > 31) clear();
        }
    }
}
