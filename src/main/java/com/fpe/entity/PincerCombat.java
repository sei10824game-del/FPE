package com.fpe.entity;

import com.fpe.entity.characters.Paperblight;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Fixed, separately telegraphed arm lanes leave actual gaps to dodge into. */
public final class PincerCombat {
    private PincerCombat() {}

    public static Ability create() {
        State state = new State();
        return Ability.of("pincer_corridor",60,180).range(2,7).weight(3).faceUntil(0)
                .when(e -> e instanceof Paperblight && e.getVariant()>=1)
                .start(state::start).tick(state::tick).end((e,v,k)->state.clear());
    }

    private static final class State {
        private final java.util.Set<Integer> contacts = new java.util.HashSet<>();
        private Vec3 origin, forward, right;
        private LivingEntity locked;
        void clear(){origin=null;forward=null;right=null;locked=null;contacts.clear();}
        void start(FpeEntity e,LivingEntity target,int k){
            clear();
            if(e.getVariant()<1 || target==null || !FpeUtil.canHurt(e,target))return;
            origin=e.position();forward=FpeUtil.forward(e);right=FpeUtil.right(e);locked=target;
        }
        void tick(FpeEntity e,LivingEntity target,int k){
            if(origin==null)return;
            if(!e.isAlive() || target!=locked || !locked.isAlive() || locked.level()!=e.level()
                    || !FpeUtil.canHurt(e,locked) || e.getVariant()<1 || e.position().distanceTo(origin)>.8){clear();return;}
            if(k==8 || k==12)warn(e,k==8?2.3:-2.3);
            if(k==30)warn(e,0);
            if(k==20 && contacts.add(20))strike(e,2.3,.8f);
            if(k==28 && contacts.add(28))strike(e,-2.3,.8f);
            if(k==40 && contacts.add(40))strike(e,0,1.2f);
        }
        Vec3 from(double side){return origin.add(right.scale(side)).add(0,1,0).add(forward.scale(.6));}
        Vec3 end(FpeEntity e,Vec3 from){return e.level().clip(new ClipContext(from,from.add(forward.scale(5)),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,e)).getLocation();}
        void warn(FpeEntity e,double side){
            Vec3 a=from(side),b=end(e,a);
            var dust=new DustParticleOptions(new Vector3f(.65f,.35f,.8f),1.1f);
            for(int i=0;i<=8;i++)FpeUtil.particles(e,dust,a.lerp(b,i/8.0),2,.04,.08,.04,0);
            FpeUtil.sound(e,SoundEvents.ENDERMAN_STARE,.45f,side==0?.6f:1.2f);
        }
        void strike(FpeEntity e,double side,float power){
            Vec3 a=from(side),b=end(e,a);
            for(LivingEntity v:e.level().getEntitiesOfClass(LivingEntity.class,new AABB(a,b).inflate(.7),v->FpeUtil.canHurt(e,v))){
                AABB body=v.getBoundingBox().inflate(.32);
                if(e.hasLineOfSight(v) && (body.contains(a)||body.clip(a,b).isPresent()))
                    FpeUtil.hit(e,v,e.dmg(power),.2,.04);
            }
            FpeUtil.sound(e,SoundEvents.PLAYER_ATTACK_SWEEP,1f,side==0?.55f:.8f);
        }
    }
}
