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

    /** Each ability owns its grab state: no static victim or cross-attacker cooldown. */
    public static Ability wallSlam() {
        WallSlam state = new WallSlam();
        return Ability.of("wall_slam", 44, 180).range(0, 3.2).weight(2).faceUntil(10)
                .when(e -> wallAhead(e, e.getTarget(), FpeUtil.forward(e)) != null)
                .start((e, v, t) -> state.clear())
                .tick(state::tick)
                .end((e, v, t) -> state.clear());
    }

    private static BlockHitResult wallAhead(FpeEntity attacker, LivingEntity victim, Vec3 direction) {
        if (victim == null || !FpeUtil.canHurt(attacker, victim)
                || victim.level() != attacker.level() || !attacker.hasLineOfSight(victim)) return null;
        Vec3 from = victim.getBoundingBox().getCenter();
        BlockHitResult hit = attacker.level().clip(new ClipContext(from, from.add(direction.scale(4)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, victim));
        if (hit.getType() != HitResult.Type.BLOCK || hit.getDirection().getAxis().isVertical()
                || hit.getLocation().distanceTo(from) < 0.05) return null;
        return hit;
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
                        || wallAhead(e, target, forward) == null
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
                Vec3 hand = FpeUtil.ahead(e, 1.25, 0.1).add(FpeUtil.right(e).scale(0.45));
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
