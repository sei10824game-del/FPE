package com.fpe.entity.characters;

import java.util.List;
import com.fpe.entity.Ability;
import com.fpe.entity.FpeUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Boss back-leg fan tactics; movement uses ordinary collision and gravity. */
final class GreenAliceTactics {
    private Vec3 direction = Vec3.ZERO, center = Vec3.ZERO, radial = Vec3.ZERO;
    static void register(List<Ability> out, GreenAlice a) {
        GreenAliceTactics s = new GreenAliceTactics();
        out.add(Ability.of("limb_veil_thrust", 44, 90).range(2, 8).weight(2).faceUntil(12)
            .when(e -> a.tacticsReady()).start((e,t,k) -> s.direction = FpeUtil.forward(e))
            .tick((e,t,k) -> {
                if (!a.tacticsReady()) { e.cancelAbility(); return; }
                if (k == 12) s.direction = FpeUtil.forward(e);
                Vec3 side = new Vec3(-s.direction.z, 0, s.direction.x);
                Vec3 from = e.position().add(0, 2.39, 0).add(side.scale(1.9));
                if (k >= 12 && k < 22) FpeUtil.particles(e, ParticleTypes.CRIT, from.add(s.direction.scale(3)), 3, .15, .15, .15, 0);
                if (k == 22) {
                    Vec3 to = from.add(s.direction.scale(7));
                    to = e.level().clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, e)).getLocation();
                    for (LivingEntity v : e.level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(from, to).inflate(.45), v -> FpeUtil.canHurt(e,v)))
                        if (e.hasLineOfSight(v) && v.getBoundingBox().inflate(.45).clip(from,to).isPresent()) FpeUtil.hit(e,v,e.dmg(1.2f),.3,.1);
                }
            }));
        out.add(Ability.of("low_orbit_pincer", 72, 130).range(3, 10).weight(2).faceUntil(0)
            .when(e -> a.tacticsReady()).start((e,t,k) -> {
                s.center = t.position();
                s.radial = e.position().subtract(s.center).multiply(1,0,1).normalize();
            }).tick((e,t,k) -> {
                if (!a.tacticsReady()) { e.cancelAbility(); return; }
                if (k < 12 || k > 54) return;
                if (!e.onGround() || e.horizontalCollision) { e.cancelAbility(); return; }
                double theta = (k <= 33 ? k - 12 : 54 - k) * .045;
                double cos = Math.cos(theta), sin = Math.sin(theta);
                Vec3 offset = new Vec3(s.radial.x*cos-s.radial.z*sin,0,s.radial.x*sin+s.radial.z*cos).scale(6);
                Vec3 goal = s.center.add(offset);
                if (e.level().getBlockState(net.minecraft.core.BlockPos.containing(goal).below()).getCollisionShape(e.level(), net.minecraft.core.BlockPos.containing(goal).below()).isEmpty()) { e.cancelAbility(); return; }
                Vec3 step = goal.subtract(e.position()).multiply(1,0,1);
                if (step.length() > .55) step = step.normalize().scale(.55);
                e.setDeltaMovement(step.x, e.getDeltaMovement().y, step.z);
                if (k == 30 || k == 52) {
                    for (LivingEntity v : FpeUtil.enemiesInRadius(e, e.position(), 2.6, 3, 1)) {
                        if (v.position().subtract(s.center).multiply(1,0,1).length() < 3.4) continue;
                        if (e.hasLineOfSight(v)) FpeUtil.hit(e,v,e.dmg(.8f),.2,.1);
                    }
                }
            }).end((e,t,k) -> e.setDeltaMovement(0,e.getDeltaMovement().y,0)));
    }
}
