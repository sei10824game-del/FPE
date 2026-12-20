package com.fpe.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The three normal teachers' committed terrain/contact attacks. State belongs to each ability. */
public final class TeacherTactics {
    private TeacherTactics() {}

    private static boolean valid(FpeEntity e, LivingEntity v) {
        return e.isAlive() && v != null && v.level() == e.level() && e.getTarget() == v && FpeUtil.canHurt(e,v);
    }
    private static boolean contact(FpeEntity e, LivingEntity v) { return valid(e,v) && e.hasLineOfSight(v); }
    private static void impulse(FpeEntity e, Vec3 velocity) {
        e.getNavigation().stop(); e.setDeltaMovement(velocity); e.hasImpulse=true; e.hurtMarked=true;
    }
    private record Anchor(BlockPos block, Vec3 point) {
        boolean exists(FpeEntity e) {
            for(AABB shape:e.level().getBlockState(block).getCollisionShape(e.level(),block).toAabbs())
                if(shape.move(block.getX(),block.getY(),block.getZ()).inflate(.02).contains(point))return true;
            return false;
        }
    }
    private static Anchor anchor(FpeEntity e, LivingEntity v) {
        if (!contact(e,v) || e.distanceTo(v)>3.3) return null;
        Vec3 feet=v.position().add(0,.15,0);
        Vec3 outward=v.position().subtract(e.position()).multiply(1,0,1).normalize();
        for(Vec3 end:new Vec3[]{feet.add(0,-.65,0),v.getBoundingBox().getCenter().add(outward.scale(.85))}) {
            Vec3 start=end.y<feet.y ? feet : v.getBoundingBox().getCenter();
            var hit=e.level().clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,v));
            if(hit.getType()==HitResult.Type.BLOCK) return new Anchor(hit.getBlockPos(),hit.getLocation());
        }
        return null;
    }
    /** 0-11 draw; 12 needle; 13-23 pin; 24 other leg; 32 extraction; 33-47 recovery. */
    public static Ability compassStitch() {
        Stitch s=new Stitch();
        return Ability.of("compass_stitch",48,180).grabAt(12).range(0,3.3).weight(2).faceUntil(12)
                .when(e->anchor(e,e.getTarget())!=null).start(s::start).tick(s::tick).end((e,v,t)->s.clear());
    }
    private static final class Stitch {
        LivingEntity victim; Anchor anchor; Vec3 pin; boolean pinned;
        void clear(){victim=null;anchor=null;pin=null;pinned=false;}
        void start(FpeEntity e,LivingEntity v,int t){clear();anchor=anchor(e,v);if(anchor!=null)victim=v;}
        void tick(FpeEntity e,LivingEntity v,int t){
            if(victim!=v || !contact(e,v) || anchor==null || !anchor.exists(e)){clear();return;}
            if(t==12){
                if(e.distanceTo(v)>3.3 || anchor(e,v)==null){clear();return;}
                pin=v.position();pinned=FpeUtil.hit(e,v,e.dmg(.7f),0,0);
                FpeUtil.particles(e,ParticleTypes.CRIT,anchor.point,12,.16,.08,.16,.08);
            }
            if(pinned && t>12 && t<32){
                if(v.position().distanceTo(pin)>1 || e.distanceTo(v)>3.6){clear();return;}
                Vec3 pull=pin.subtract(v.position());
                if(!e.level().noCollision(v,v.getBoundingBox().move(pull))){clear();return;}
                v.move(MoverType.SELF,pull);FpeUtil.holdAt(v,v.position());
                if(t==24){v.invulnerableTime=0;FpeUtil.hit(e,v,e.dmg(1.35f),0,0);FpeUtil.particles(e,ParticleTypes.SWEEP_ATTACK,v.getBoundingBox().getCenter(),1,0,0,0,0);}
            }
            if(t==32){FpeUtil.particles(e,ParticleTypes.CLOUD,anchor.point,6,.15,.1,.15,.02);clear();}
        }
    }
    private record Roof(BlockPos block, Vec3 perch) {
        boolean exists(FpeEntity e){return e.level().getBlockState(block).isFaceSturdy(e.level(),block,Direction.DOWN);}
    }
    /** Only a directly reachable underside, not open sky or a narrow intermediate shelf. */
    private static Roof roof(FpeEntity e) {
        LivingEntity v=e.getTarget(); if(!contact(e,v) || e.distanceTo(v)>5) return null;
        double head=e.getBoundingBox().maxY;
        BlockPos column=BlockPos.containing(v.getX(),head+.05,v.getZ());
        for(int dy=0;dy<=4;dy++){
            BlockPos p=column.above(dy);
            if(e.level().getBlockState(p).getCollisionShape(e.level(),p).isEmpty())continue;
            double climb=p.getY()-head-.06;
            if(climb<1.1 || climb>3.8 || !e.level().getBlockState(p).isFaceSturdy(e.level(),p,Direction.DOWN))return null;
            Vec3 perch=new Vec3(v.getX(),e.getY()+climb,v.getZ());
            if(!e.level().noCollision(e,e.getBoundingBox().expandTowards(perch.subtract(e.position()))))return null;
            return new Roof(p,perch);
        }
        return null;
    }
    /** 0-22 climb; measured arrival enables 23-35 shadow/dust; 36 drop; recovery after landing. */
    public static Ability ceilingAmbush(){
        Ambush s=new Ambush();
        return Ability.of("ceiling_ambush",64,200).range(0,5).weight(2).faceUntil(0)
                .when(e->roof(e)!=null).start(s::start).tick(s::tick).end((e,v,t)->s.clear());
    }
    private static final class Ambush {
        LivingEntity victim;Roof roof;Vec3 landing;boolean latched,dropped,hit;
        void clear(){victim=null;roof=null;landing=null;latched=false;dropped=false;hit=false;}
        void start(FpeEntity e,LivingEntity v,int t){clear();roof=roof(e);if(roof!=null){victim=v;landing=new Vec3(roof.perch.x,e.getY(),roof.perch.z);}}
        void tick(FpeEntity e,LivingEntity v,int t){
            if(victim!=v || !valid(e,v) || roof==null || !roof.exists(e)){clear();return;}
            if(t<23){
                Vec3 to=roof.perch.subtract(e.position());
                if(Math.abs(to.y)<.18 && to.multiply(1,0,1).length()<.3){latched=true;impulse(e,new Vec3(0,.08,0));}
                else if(to.y>-.15)impulse(e,new Vec3(Math.max(-.16,Math.min(.16,to.x*.35)),Math.max(.03,Math.min(.35,to.y*.55+.08)),Math.max(-.16,Math.min(.16,to.z*.35))));
            } else if(t<36){
                if(!latched || Math.abs(e.getY()-roof.perch.y)>.4){clear();return;}
                impulse(e,new Vec3(0,Math.max(-.12,Math.min(.12,(roof.perch.y-e.getY())*.5+.08)),0));
                if(t%3==0){
                    FpeUtil.particles(e,ParticleTypes.SMOKE,landing.add(0,.08,0),4,.38,.02,.38,0);
                    FpeUtil.particles(e,ParticleTypes.ASH,landing.add(0,.2,0),5,.42,.05,.42,0);
                }
            } else if(t<=56){
                if(!latched){clear();return;} dropped=true;
                impulse(e,new Vec3(0,-.75,0)); e.fallDistance=0;
                boolean landed=e.onGround() || e.level().getBlockCollisions(e,e.getBoundingBox().move(0,-.08,0)).iterator().hasNext();
                if(landed && !hit){
                    hit=true;impulse(e,Vec3.ZERO);
                    if(Math.abs(e.getY()-landing.y)<.6 && contact(e,v) && e.getBoundingBox().inflate(1.15,.3,1.15).intersects(v.getBoundingBox()))
                        FpeUtil.hit(e,v,e.dmg(1.7f),.5,.12);
                    FpeUtil.particles(e,ParticleTypes.CLOUD,e.position().add(0,.1,0),18,.6,.08,.6,.03);
                    clear();
                }
            } else clear();
        }
    }
    /** 0-11 crouch/locked line; 12-23 physical passing dash; one contact; 24-35 recovery. */
    public static Ability passingCut(){
        Passing s=new Passing();
        return Ability.of("passing_cut",36,110).range(1.5,6).weight(3).closer().faceUntil(0)
                .start(s::start).tick(s::tick).end((e,v,t)->s.clear());
    }
    private static final class Passing {
        LivingEntity victim;Vec3 direction,previous,start;boolean struck;
        void clear(){victim=null;direction=null;previous=null;start=null;struck=false;}
        void start(FpeEntity e,LivingEntity v,int t){
            clear();if(!contact(e,v))return;victim=v;
            Vec3 toward=v.position().subtract(e.position()).multiply(1,0,1).normalize();
            direction=toward.add(new Vec3(-toward.z,0,toward.x).scale(.22)).normalize();
            previous=e.position();start=previous;
        }
        void tick(FpeEntity e,LivingEntity v,int t){
            if(victim!=v || !valid(e,v)){clear();return;}
            Vec3 actual=e.position().subtract(previous);
            if(t>=13 && t<=24 && !struck && actual.lengthSqr()>.0025 && e.position().distanceTo(start)>.25){
                AABB sweep=e.getBoundingBox().expandTowards(actual.scale(-1)).inflate(.48,.1,.48);
                if(contact(e,v) && sweep.intersects(v.getBoundingBox())){
                    struck=true;FpeUtil.hit(e,v,e.dmg(1.4f),.3,.04);
                    FpeUtil.particles(e,ParticleTypes.SWEEP_ATTACK,v.getBoundingBox().getCenter(),1,0,0,0,0);
                }
            }
            previous=e.position();
            if(t>=12 && t<24){
                impulse(e,new Vec3(direction.x*.67,e.getDeltaMovement().y,direction.z*.67));
                if(t%3==0)FpeUtil.particles(e,ParticleTypes.CLOUD,e.position().add(0,.08,0),3,.16,.02,.16,.01);
            }
            if(t==24)impulse(e,new Vec3(0,e.getDeltaMovement().y,0));
        }
    }
}
