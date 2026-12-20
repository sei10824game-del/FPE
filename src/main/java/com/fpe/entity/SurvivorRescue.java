package com.fpe.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

/** Physical interception of declared grab windups; never remote crowd control. */
public final class SurvivorRescue {
    private record Threat(FpeEntity attacker, LivingEntity friend) {}
    private long nextRescueAt=Long.MIN_VALUE;
    private FpeEntity attacker;
    private LivingEntity friend;
    private boolean attempted,parried;
    private void clear(){attacker=null;friend=null;attempted=false;parried=false;}
    private boolean ready(FpeEntity e){return !e.level().isClientSide && e.isAlive() && e.level().getGameTime()>=nextRescueAt;}
    private Threat find(FpeEntity e){
        Threat best=null;double nearest=Double.MAX_VALUE;
        for(FpeEntity enemy:e.level().getEntitiesOfClass(FpeEntity.class,e.getBoundingBox().inflate(7,3,7),x->FpeUtil.canHurt(e,x))){
            LivingEntity ally=enemy.pendingGrabVictim();
            if(ally==null || ally==e || !FpeUtil.isAlly(e,ally) || e.distanceTo(ally)>7
                    || !e.hasLineOfSight(enemy) || !e.hasLineOfSight(ally))continue;
            double distance=e.distanceTo(enemy);
            if(distance>(e.getBbWidth()+enemy.getBbWidth())*.5+3.2)continue;
            if(distance<nearest){nearest=distance;best=new Threat(enemy,ally);}
        }
        return best;
    }
    public Ability ability(){
        return Ability.of("intercept_rescue",56,240).range(0,7).weight(4).faceUntil(4)
                .when(e->{Threat t=find(e);return ready(e)&&t!=null&&e.getTarget()==t.attacker;})
                .start((e,target,k)->{
                    clear();if(!ready(e))return;Threat t=find(e);if(t==null||t.attacker!=target)return;
                    attacker=t.attacker;friend=t.friend;nextRescueAt=e.level().getGameTime()+240;
                    FpeUtil.sound(e,SoundEvents.PLAYER_ATTACK_SWEEP,.8f,1.2f);
                }).tick(this::tick).end((e,v,k)->clear());
    }
    /** Runs before ordinary scheduling, allowing Alice to break her own move to protect an ally. */
    public void react(FpeEntity e){
        if(e.isNoAi() || !ready(e) || e.currentAbilityId().equals("intercept_rescue"))return;
        Threat t=find(e);if(t==null)return;
        e.cancelAbility();e.setTarget(t.attacker);e.forceAbility("intercept_rescue");
    }
    private void tick(FpeEntity e,LivingEntity target,int k){
        if(attacker==null || target!=attacker || e.getTarget()!=attacker || !e.isAlive()
                || !FpeUtil.canHurt(e,attacker) || friend==null || !friend.isAlive()
                || friend.level()!=e.level() || !FpeUtil.isAlly(e,friend)){clear();return;}
        if(k<4){
            if(attacker.pendingGrabVictim()!=friend || !e.hasLineOfSight(attacker)){clear();return;}
            e.dashToward(friend.position().lerp(attacker.position(),.5),.55,e.getDeltaMovement().y);
        }
        if(k==4 && !attempted){
            attempted=true;
            if(attacker.pendingGrabVictim()!=friend || !e.hasLineOfSight(attacker) || !e.hasLineOfSight(friend)
                    || !e.getBoundingBox().inflate(1.2,.6,1.2).intersects(attacker.getBoundingBox()))return;
            parried=attacker.interruptGrabWindup(friend);
            if(parried){
                e.setDeltaMovement(e.getDeltaMovement().multiply(.15,1,.15));
                FpeUtil.hit(e,attacker,e.dmg(.3f),.45,.03);
                FpeUtil.sound(e,SoundEvents.SHIELD_BLOCK,1f,1.2f);
                FpeUtil.particles(e,ParticleTypes.CRIT,attacker.getBoundingBox().getCenter(),12,.2,.25,.2,.05);
            }
        }
        if(parried && (k==6 || k==8 || k==10) && e.distanceTo(friend)<5 && e.hasLineOfSight(friend)){
            Vec3 away=friend.position().subtract(attacker.position()).multiply(1,0,1);
            if(away.lengthSqr()<.001)away=FpeUtil.forward(e);
            friend.move(MoverType.SELF,away.normalize().scale(.25));FpeUtil.holdAt(friend,friend.position());
        }
    }
}
