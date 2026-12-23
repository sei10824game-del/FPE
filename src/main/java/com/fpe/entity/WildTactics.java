package com.fpe.entity;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Finite, physical wall running and a deliberately harmless knife feint. */
public final class WildTactics {
    private WildTactics() {}

    public static Ability feintReversal() {
        return Ability.of("feint_reversal",44,110).range(0,3.2).weight(3).faceUntil(10)
                .tick((e,v,t)->{
                    if (!valid(e,v)) { e.cancelAbility(); return; }
                    // This large first swing is visual only: no projectile, hurt or bleeding.
                    if(t==12) {
                        FpeCombat.slashArc(e,3.2f,190,28,0,1.2,0x90E8ECF2);
                        FpeUtil.sound(e,SoundEvents.PLAYER_ATTACK_SWEEP,0.85f,1.35f);
                    }
                    if(t==20) FpeUtil.sound(e,SoundEvents.TRIDENT_THROW,0.55f,1.6f);
                    if(t==24) {
                        FpeCombat.slashArc(e,2.8f,130,-28,0,1.1,FpeCombat.SLASH);
                        for(LivingEntity victim:FpeCombat.cone(e,2.8,65))
                            if(FpeUtil.canHurt(e,victim) && e.hasLineOfSight(victim))
                                FpeUtil.hit(e,victim,e.dmg(1.3f),0.5,0.12);
                        FpeUtil.sound(e,SoundEvents.PLAYER_ATTACK_SWEEP,0.9f,0.95f);
                    }
                });
    }

    public static Ability wallRunPounce() {
        WallRun state=new WallRun();
        return Ability.of("wall_run_pounce",52,145).range(4,14).weight(3).faceUntil(7)
                .when(e->e.onGround() && !e.isInWater() && !e.isPassenger())
                .start(state::start).tick(state::tick).end((e,v,t)->state.clear());
    }

    private static boolean valid(FpeEntity e,LivingEntity v) {
        return e.isAlive() && v!=null && v.level()==e.level() && FpeUtil.canHurt(e,v)
                && e.getTarget()==v;
    }

    private static BlockHitResult wall(FpeEntity e,Vec3 direction) {
        Vec3 from=e.getBoundingBox().getCenter();
        BlockHitResult hit=e.level().clip(new ClipContext(from,from.add(direction.scale(e.getBbWidth()*0.5+0.75)),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,e));
        return hit.getType()==HitResult.Type.BLOCK && hit.getDirection().getAxis().isHorizontal()?hit:null;
    }

    private static void impulse(FpeEntity e,Vec3 velocity) {
        e.setDeltaMovement(velocity);e.hasImpulse=true;e.hurtMarked=true;
    }

    private static final class WallRun {
        private final Set<UUID> struck=new HashSet<>();
        private Vec3 start,wallDirection,tangent,launch;
        private boolean launched,aborted;
        void clear(){struck.clear();start=null;wallDirection=null;tangent=null;launch=null;launched=false;aborted=false;}
        void start(FpeEntity e,LivingEntity v,int t){
            clear();start=e.position();
            if(!e.onGround() || e.isInWater() || e.isPassenger()){aborted=true;e.cancelAbility();return;}
            Vec3 forward=FpeUtil.forward(e);
            for(Vec3 direction:new Vec3[]{FpeUtil.right(e),FpeUtil.right(e).scale(-1),forward.scale(-1),forward}) {
                BlockHitResult hit=wall(e,direction);
                if(hit==null)continue;
                wallDirection=Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(-1);
                tangent=new Vec3(-wallDirection.z,0,wallDirection.x);
                if(tangent.dot(v.position().subtract(e.position()))<0)tangent=tangent.scale(-1);
                break;
            }
        }
        void tick(FpeEntity e,LivingEntity v,int t){
            if(aborted || !valid(e,v)){aborted=true;e.cancelAbility();return;}
            if(start==null)return;
            if(t==4)FpeUtil.sound(e,SoundEvents.WOLF_GROWL,0.9f,0.7f);
            if(wallDirection==null){
                if(t==14){
                    if(!e.onGround() || !e.hasLineOfSight(v)){aborted=true;return;}
                    launch=e.position();launched=true;e.dashToward(v.position(),1.5,0.6);
                    FpeUtil.sound(e,SoundEvents.WOLF_HOWL,1f,0.7f);
                }
            }else{
                if(t>=8 && t<=17){
                    Vec3 velocity=tangent.scale(0.3).add(0,0.3,0);
                    if(wall(e,wallDirection)==null || e.getY()>start.y+3.1
                            || !e.level().noCollision(e,e.getBoundingBox().expandTowards(velocity))){
                        aborted=true;impulse(e,new Vec3(0,Math.min(0,e.getDeltaMovement().y),0));return;
                    }
                    impulse(e,velocity);
                }
                if(t==20){
                    // Never launch on an accepted impulse alone: the wall run must actually happen.
                    if(wall(e,wallDirection)==null || e.getY()<start.y+0.35
                            || e.position().subtract(start).dot(tangent)<0.35 || !e.hasLineOfSight(v)){aborted=true;return;}
                    Vec3 direction=v.position().subtract(e.position()).multiply(1,0,1).normalize();
                    // The first step leaves the wall sideways, then commits toward the target.
                    direction=direction.add(wallDirection.scale(-0.2)).normalize();
                    Vec3 velocity=direction.scale(1.05).add(0,0.12,0);
                    if(!e.level().noCollision(e,e.getBoundingBox().expandTowards(velocity.scale(0.6)))){aborted=true;return;}
                    launch=e.position();launched=true;impulse(e,velocity);
                    FpeUtil.sound(e,SoundEvents.WOLF_HOWL,1f,0.65f);
                }
            }
            int first=wallDirection==null?18:22,last=wallDirection==null?34:36;
            // On launch the collision flags still describe the step before takeoff.
            int takeoff=wallDirection==null?14:20;
            if(!launched || t<=takeoff || t>last || launch==null)return;
            // Even before contact opens, a blocked leap ends here. A later push is not a pounce.
            if(e.onGround() || e.horizontalCollision || e.getDeltaMovement().horizontalDistanceSqr()<.0064){
                launched=false;
                return;
            }
            if(t<first || e.position().distanceTo(launch)<0.4)return;
            // Only a physically reached body can be struck. Each visible enemy gets one contact.
            for(LivingEntity victim:e.level().getEntitiesOfClass(LivingEntity.class,e.getBoundingBox().inflate(0.9,0.25,0.9),
                    x->FpeUtil.canHurt(e,x))) {
                if(e.hasLineOfSight(victim) && struck.add(victim.getUUID()))
                    FpeUtil.hit(e,victim,e.dmg(1.6f),1.0,0.3);
            }
        }
    }
}
