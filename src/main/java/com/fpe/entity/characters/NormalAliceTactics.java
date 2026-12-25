package com.fpe.entity.characters;

import com.fpe.entity.Ability;
import com.fpe.entity.FpeEntity;
import com.fpe.entity.FpeUtil;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

/** Fixed-target, finite tactics. Movement always goes through vanilla collision. */
final class NormalAliceTactics {
    private LivingEntity victim;
    private Vec3 direction=Vec3.ZERO, initial=Vec3.ZERO, previous=Vec3.ZERO;
    private BlockPos support;
    private boolean aborted, caught, chased, struck;
    private int variant;

    void register(List<Ability> out) {
        out.add(Ability.of("bait_retreat",44,100).range(1,6).weight(2).faceUntil(8)
            .when(e->e.getVariant()==0).start((e,t,k)->begin(e,t,0))
            .tick((e,t,k)->bait(e,t,k)).end((e,t,k)->clear()));
        out.add(Ability.of("surface_encircle",64,150).range(2,13).weight(2).faceUntil(8).closer()
            .when(e->e.getVariant()==1 && e.getStance()==0 && findSupport(e)!=null)
            .start((e,t,k)->{begin(e,t,1);support=findSupport(e);})
            .tick((e,t,k)->crawl(e,t,k)).end((e,t,k)->clear()));
        out.add(Ability.of("whirl_throw",64,140).range(0,6).weight(2).faceUntil(21).grabAt(24)
            .when(e->e.getVariant()==1 && e.getStance()==0)
            .start((e,t,k)->begin(e,t,1)).tick((e,t,k)->whirl(e,t,k)).end((e,t,k)->clear()));
    }
    private void begin(FpeEntity e,LivingEntity t,int form) {
        clear(); victim=t; variant=form; initial=t.position(); previous=initial;
        Vec3 d=t.position().subtract(e.position()).multiply(1,0,1);
        direction=d.lengthSqr()<.001?FpeUtil.forward(e):d.normalize();
    }
    private void clear(){victim=null;support=null;aborted=false;caught=false;chased=false;struck=false;}
    private boolean valid(FpeEntity e,LivingEntity t) {
        if(aborted || t!=victim || e.getVariant()!=variant || (variant==1 && e.getStance()!=0)
            || t.level()!=e.level() || !FpeUtil.canHurt(e,t)) {aborted=true;caught=false;return false;}
        return true;
    }
    private boolean contact(FpeEntity e,LivingEntity t,double reach) {
        return FpeUtil.canHurt(e,t) && e.hasLineOfSight(t)
            && e.getBoundingBox().inflate(reach,.8,reach).intersects(t.getBoundingBox());
    }
    private void mark(FpeEntity e,Vec3 p) {
        FpeUtil.particles(e,ParticleTypes.SQUID_INK,p,5,.25,.15,.25,0);
        FpeUtil.particles(e,ParticleTypes.CRIT,p.add(0,.25,0),3,.35,.1,.35,0);
    }
    private void bait(FpeEntity e,LivingEntity t,int k) {
        if(!valid(e,t))return;
        if(k<=10 && k%3==0)mark(e,e.position().add(direction.scale(1.3)).add(0,1,0));
        if(k>=11 && k<=20) {e.setDeltaMovement(-direction.x*.32,e.getDeltaMovement().y,-direction.z*.32);e.hasImpulse=true;}
        if(k>=11 && k<=29) {
            Vec3 moved=t.position().subtract(previous).multiply(1,0,1);
            if(moved.dot(direction.scale(-1))>.025 && t.position().subtract(initial).dot(direction.scale(-1))>.45)chased=true;
            previous=t.position();
        }
        if(k>=25 && k<=30 && chased && !struck && contact(e,t,1.4)) {
            struck=true;FpeUtil.hit(e,t,9,1,.2);mark(e,t.position().add(0,1,0));
        }
    }
    private static BlockPos findSupport(FpeEntity e) {
        double r=e.getBbWidth()/2+.3;
        Vec3 p=e.position();
        for(Vec3 d:new Vec3[]{new Vec3(r,1,0),new Vec3(-r,1,0),new Vec3(0,1,r),new Vec3(0,1,-r),new Vec3(0,e.getBbHeight()+.3,0)}) {
            BlockPos b=BlockPos.containing(p.add(d));
            if(!e.level().getBlockState(b).getCollisionShape(e.level(),b).isEmpty())return b;
        }
        return null;
    }
    private void crawl(FpeEntity e,LivingEntity t,int k) {
        if(!valid(e,t))return;
        if(support==null || e.level().getBlockState(support).getCollisionShape(e.level(),support).isEmpty()) {aborted=true;e.setDeltaMovement(0,e.getDeltaMovement().y,0);return;}
        boolean ceiling=support.getY()>e.getY()+e.getBbHeight()-.2;
        // Press into the ceiling through normal collision, including the windup.
        // No persistent gravity override needs restoring if the attack is cancelled.
        if(ceiling)e.setDeltaMovement(0,.12,0);
        if(k<10){if(k%3==0)mark(e,Vec3.atCenterOf(support));return;}
        if(k<=36) {
            BlockPos next=findSupport(e);
            if(next==null){aborted=true;return;}support=next;
            Vec3 normal=Vec3.atCenterOf(support).subtract(e.position()).multiply(1,0,1);
            Vec3 side=Math.abs(normal.x)>Math.abs(normal.z)?new Vec3(0,0,direction.z>=0?1:-1):new Vec3(direction.x>=0?1:-1,0,0);
            // Vertical wall crawl, then a lateral traverse toward the target's flank.
            Vec3 move=side.scale(.24);
            e.setDeltaMovement(move.x,ceiling?.12:(k<23?.28:0),move.z);e.hasImpulse=true;
            if(k%4==0){mark(e,e.position().add(0,.15,0));mark(e,Vec3.atCenterOf(support));}
        }
        if(k>=38 && k<=45 && !struck && contact(e,t,1.5)) {struck=true;FpeUtil.hit(e,t,13,1,.2);}
    }
    private void whirl(FpeEntity e,LivingEntity t,int k) {
        if(!valid(e,t))return;
        if(k<24 && k%4==0)mark(e,e.position().add(FpeUtil.right(e).scale(2.39)).add(0,3,0));
        if(k==24 && contact(e,t,1.2))caught=FpeUtil.hit(e,t,4,0,0);
        if(!caught)return;
        if(!e.hasLineOfSight(t) || e.distanceToSqr(t)>100){caught=false;return;}
        if(k>=25 && k<=46) {
            double angle=(k-24)*.23;
            Vec3 desired=e.position().add(Math.sin(angle)*3,1.2,Math.cos(angle)*3);
            Vec3 delta=desired.subtract(t.position());
            // Substeps prevent a clear endpoint on the other side of a wall from tunnelling.
            int n=Math.max(1,(int)Math.ceil(delta.length()/.2));
            for(int i=0;i<n;i++)t.move(MoverType.SELF,delta.scale(1.0/n));
            FpeUtil.holdAt(t,t.position());
        }
        if(k==47) {
            caught=false;
            if(contact(e,t,3.5)) {FpeUtil.hit(e,t,12,0,0);Vec3 d=t.position().subtract(e.position()).multiply(1,0,1).normalize();t.setDeltaMovement(d.x*1.15,.45,d.z*1.15);t.hurtMarked=true;}
        }
    }
}
