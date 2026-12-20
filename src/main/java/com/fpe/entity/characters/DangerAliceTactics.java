package com.fpe.entity.characters;

import java.util.HashSet;
import java.util.Set;
import com.fpe.entity.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Locked lanes; rush 0-15 tell,16-39 travel,40-59 recovery. Cutoff contacts 16/28/40, recovery to 60. */
public final class DangerAliceTactics {
 private Vec3 origin, direction, previous; private LivingEntity target; private boolean turned; private int turnAt=-1;
 private final Set<Integer> hits=new HashSet<>();
 public int reflections(){return turned?1:0;}
 public void begin(DangerAlice a,LivingEntity t,boolean rush){
  target=t; origin=a.position(); previous=origin; turned=false; turnAt=-1; hits.clear();
  Vec3 d=t.position().subtract(origin).multiply(1,0,1); direction=d.lengthSqr()<.001?new Vec3(0,0,1):d.normalize();
  if(rush) direction=FpeCombat.rotY(direction,30);
 }
 private boolean valid(DangerAlice a,LivingEntity t){return t==target&&t!=null&&a.getVariant()==0&&t.level()==a.level()&&FpeUtil.canHurt(a,t);}
 private void tell(DangerAlice a,Vec3 p,Vec3 d){for(int i=1;i<=8;i++) FpeUtil.particles(a,ParticleTypes.SMOKE,p.add(d.scale(i*.7)).add(0,.3,0),1,0,0,0,0);}
 public void rush(DangerAlice a,LivingEntity t,int tick){
  if(!valid(a,t)){a.cancelAbility();return;}
  if(tick<16){tell(a,origin,direction);return;}
  if(tick>=40){a.setDeltaMovement(0,a.getDeltaMovement().y,0);return;}
  // Only block collision in a thin horizontal probe counts. The floor is below this box.
  boolean wall=a.horizontalCollision && a.level().getBlockCollisions(a,a.getBoundingBox().deflate(.05,.15,.05).move(direction.scale(.7))).iterator().hasNext();
  if(wall&&!turned){
   Vec3 x=new Vec3(direction.x,0,0),z=new Vec3(0,0,direction.z);
   boolean wx=a.level().getBlockCollisions(a,a.getBoundingBox().deflate(.05,.15,.05).move(x.scale(.7))).iterator().hasNext();
   direction=wx?new Vec3(-direction.x,0,direction.z):new Vec3(direction.x,0,-direction.z);
   turned=true;turnAt=tick;a.setDeltaMovement(0,a.getDeltaMovement().y,0);
  }
  if(turnAt>=0&&tick<turnAt+6){tell(a,a.position(),direction);return;}
  double moved=a.position().subtract(previous).horizontalDistance();
  if(moved>.03) for(var v:FpeUtil.enemiesInRadius(a,a.position(),1.7,2,1))
   if(a.hasLineOfSight(v)&&hits.add(v.getId())) FpeUtil.hit(a,v,a.dmg(1.1f),.6,.1);
  previous=a.position();a.setDeltaMovement(direction.scale(.65).add(0,a.getDeltaMovement().y,0));
 }
 public void cutoff(DangerAlice a,LivingEntity t,int tick){
  if(!valid(a,t)){a.cancelAbility();return;}
  Vec3 side=new Vec3(-direction.z,0,direction.x);
  int lane=tick<=16? -1:tick<=28?1:0;
  Vec3 p=origin.add(side.scale(lane*1.8));
  if(tick<40)tell(a,p,direction);
  if(tick!=16&&tick!=28&&tick!=40)return;
  if(!hits.add(-tick))return;
  for(var v:FpeUtil.enemiesInRadius(a,origin,6,3,1)){
   Vec3 rel=v.position().subtract(p); double forward=rel.dot(direction), lateral=Math.abs(rel.dot(side));
   if(forward>.2&&forward<5&&lateral<.65&&a.hasLineOfSight(v))FpeUtil.hit(a,v,a.dmg(.85f),.4,.1);
  }
 }
}
