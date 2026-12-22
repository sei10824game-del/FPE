package com.fpe.tools;

import com.fpe.entity.Ability;
import com.fpe.entity.FpeEntity;
import com.fpe.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("fpe")
@PrefixGameTestTemplate(false)
public final class TeacherTacticsGameTests {
    @GameTest(template="combat_empty")
    public static void compassStitchNeedsAnchorAndTwoSeparatedContacts(GameTestHelper h) {
        FpeEntity e=teacher(h, ModEntities.MISS_CIRCLE.get()); Zombie v=victim(h); e.setTarget(v);
        Ability a=ability(e,"compass_stitch");
        floor(h,true); h.assertTrue(a.cond.test(e),"Solid floor must allow compass stitch");
        a.onStart.run(e,v,0); float initial=v.getHealth();
        for(int t=0;t<=12;t++) a.onTick.run(e,v,t);
        float pin=v.getHealth(); h.assertTrue(pin<initial,"Needle must pin at tick 12");
        v.invulnerableTime=0;
        for(int t=13;t<=24;t++) a.onTick.run(e,v,t);
        h.assertTrue(v.getHealth()<pin,"Other compass leg must follow at tick 24");
        float done=v.getHealth(); for(int t=25;t<48;t++) a.onTick.run(e,v,t);
        h.assertTrue(v.getHealth()==done,"Needle extraction must be a recovery window"); h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void compassStitchLostAnchorAndCancellationPreventFollowup(GameTestHelper h) {
        FpeEntity e=teacher(h,ModEntities.MISS_CIRCLE.get()); Zombie v=victim(h); e.setTarget(v); floor(h,true);
        Ability a=ability(e,"compass_stitch"); a.onStart.run(e,v,0);
        for(int t=0;t<=12;t++) a.onTick.run(e,v,t); float hp=v.getHealth(); floor(h,false);
        for(int t=13;t<48;t++) a.onTick.run(e,v,t);
        h.assertTrue(v.getHealth()==hp,"Vanished anchor cannot award followup");
        floor(h,true); a.onStart.run(e,v,0); a.onEnd.run(e,v,8);
        for(int t=9;t<48;t++) a.onTick.run(e,v,t);
        h.assertTrue(v.getHealth()==hp,"Cancelled stitch cannot resume"); h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void ceilingAmbushRejectsOpenSkyAndObstructedClimb(GameTestHelper h) {
        FpeEntity e=teacher(h,ModEntities.MISS_THAVEL.get()); Zombie v=victim(h); e.setTarget(v);
        Ability a=ability(e,"ceiling_ambush");
        h.assertTrue(!a.cond.test(e),"Open sky must reject ceiling ambush"); ceiling(h,true);
        h.assertTrue(a.cond.test(e),"Nearby reachable ceiling must allow ambush");
        for(int x=4;x<=6;x++) for(int z=1;z<=4;z++) h.setBlock(new BlockPos(x,5,z),Blocks.STONE);
        h.assertTrue(!a.cond.test(e),"Climb obstructed below ceiling must be rejected"); h.succeed();
    }
    @GameTest(template="combat_empty",timeoutTicks=90)
    public static void ceilingAmbushActuallyClimbsAndDrops(GameTestHelper h) {
        FpeEntity e=teacher(h,ModEntities.MISS_THAVEL.get()); e.setNoAi(false); e.setNoGravity(false); Zombie v=victim(h); e.setTarget(v);
        floor(h,true); ceiling(h,true); ability(e,"ceiling_ambush"); h.assertTrue(e.forceAbility("ceiling_ambush"),"Ceiling ambush must start");
        double start=e.getY();
        h.runAfterDelay(23,()->h.assertTrue(e.getY()>start+0.7,"Thavel must physically climb before warning"));
        h.runAfterDelay(66,()->{ h.assertTrue(e.getY()<start+0.7,"Thavel must physically return from ceiling"); e.discard();v.discard();h.succeed(); });
    }
    @GameTest(template="combat_empty",timeoutTicks=65)
    public static void passingCutPhysicallyPassesAndCanBeEvaded(GameTestHelper h) {
        FpeEntity e=teacher(h,ModEntities.MISS_BLOOMIE.get()); e.setNoAi(false); e.setNoGravity(false); Zombie v=victim(h); e.setTarget(v); floor(h,true);
        ability(e,"passing_cut"); h.assertTrue(e.forceAbility("passing_cut"),"Passing cut must start"); double start=e.getZ(); float hp=v.getHealth();
        h.runAfterDelay(9,()->v.setPos(v.getX()+4,v.getY(),v.getZ()));
        h.runAfterDelay(40,()->{h.assertTrue(e.getZ()>start+1.5,"Passing cut must move through world physics: delta="+(e.getZ()-start)+", targetMatches="+(e.getTarget()==v)+", ability="+e.currentAbilityId()+", collision="+e.horizontalCollision); h.assertTrue(v.getHealth()==hp,"Sideways evade must avoid locked passing line"); e.discard();v.discard();h.succeed();});
    }
    @GameTest(template="combat_empty")
    public static void stitchRechecksActualAnchorSurface(GameTestHelper h) {
        FpeEntity e=teacher(h,ModEntities.MISS_CIRCLE.get());Zombie v=victim(h);e.setTarget(v);floor(h,true);
        Ability a=ability(e,"compass_stitch");a.onStart.run(e,v,0);
        for(int k=0;k<=12;k++)a.onTick.run(e,v,k);
        float before=v.getHealth();h.setBlock(new BlockPos(5,1,4),Blocks.OAK_SLAB);
        for(int k=13;k<48;k++)a.onTick.run(e,v,k);
        h.assertTrue(v.getHealth()==before,"Replacing the anchor with a lower slab must break the pin");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void ceilingDropDoesNotHitAtAnAirborneHeightProxy(GameTestHelper h) {
        FpeEntity e=teacher(h,ModEntities.MISS_THAVEL.get());Zombie v=victim(h);e.setTarget(v);floor(h,true);ceiling(h,true);
        Ability a=ability(e,"ceiling_ambush");a.onStart.run(e,v,0);
        double roofY=h.absolutePos(new BlockPos(5,7,4)).getY();
        e.setPos(v.getX(),roofY-e.getBbHeight()-.06,v.getZ());a.onTick.run(e,v,22);
        floor(h,false);e.setPos(v.getX(),v.getY(),v.getZ());e.setOnGround(false);float hp=v.getHealth();
        a.onTick.run(e,v,36);
        h.assertTrue(v.getHealth()==hp,"Passing the old floor height in mid-air cannot cause a ground impact");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void teacherTacticsProtectAlliesAndInterruptedTargets(GameTestHelper h) {
        FpeEntity e=teacher(h,ModEntities.MISS_BLOOMIE.get()); FpeEntity ally=h.spawn(ModEntities.MISS_CIRCLE.get(),5,2,4);
        ally.setNoAi(true); ally.setNoGravity(true); Ability a=ability(e,"passing_cut"); float hp=ally.getHealth();
        a.onStart.run(e,ally,0); for(int t=0;t<36;t++)a.onTick.run(e,ally,t);
        h.assertTrue(ally.getHealth()==hp,"Passing cut cannot hurt allied teacher");
        Zombie v=victim(h); e.setTarget(v); a.onStart.run(e,v,0); a.onEnd.run(e,v,8); hp=v.getHealth();
        for(int t=9;t<36;t++)a.onTick.run(e,v,t);
        h.assertTrue(v.getHealth()==hp,"Interrupted passing cut cannot damage later"); h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void passingCutRetainsItsCommittedLineWhenAggroChanges(GameTestHelper h){
        FpeEntity e=teacher(h,ModEntities.MISS_BLOOMIE.get());Zombie original=victim(h);
        Zombie other=h.spawn(EntityType.ZOMBIE,9,2,9);other.setNoAi(true);other.setNoGravity(true);
        e.setTarget(original);Ability a=ability(e,"passing_cut");a.onStart.run(e,original,0);
        e.setTarget(other);a.onTick.run(e,original,12);
        h.assertTrue(e.getDeltaMovement().horizontalDistance()>.5,"Aggro changes must not cancel the locked passing line");
        h.assertTrue(other.getHealth()==other.getMaxHealth(),"The passing strike cannot transfer to the new target");
        e.discard();original.discard();other.discard();h.succeed();
    }
    private static Ability ability(FpeEntity e,String id){return e.abilities().stream().filter(a->a.id.equals(id)).findFirst().orElseThrow(()->new AssertionError("Missing approved teacher attack: "+id));}
    private static FpeEntity teacher(GameTestHelper h,EntityType<? extends FpeEntity> type){FpeEntity e=h.spawn(type,5,2,2);e.setNoAi(true);e.setNoGravity(true);e.setYRot(0);return e;}
    private static Zombie victim(GameTestHelper h){Zombie v=h.spawn(EntityType.ZOMBIE,5,2,4);v.setNoAi(true);v.setNoGravity(true);v.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);v.setHealth(200);return v;}
    private static void floor(GameTestHelper h,boolean yes){for(int x=2;x<=10;x++)for(int z=0;z<=10;z++)h.setBlock(new BlockPos(x,1,z),yes?Blocks.STONE:Blocks.AIR);}
    private static void ceiling(GameTestHelper h,boolean yes){for(int x=4;x<=6;x++)for(int z=1;z<=4;z++)h.setBlock(new BlockPos(x,7,z),yes?Blocks.STONE:Blocks.AIR);}
}
