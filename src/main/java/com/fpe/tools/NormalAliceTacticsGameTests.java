package com.fpe.tools;

import com.fpe.entity.Ability;
import com.fpe.entity.FpeEntity;
import com.fpe.registry.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("fpe")
@PrefixGameTestTemplate(false)
public final class NormalAliceTacticsGameTests {
    @GameTest(template="combat_empty")
    public static void formsGateAllThreeTactics(GameTestHelper h) {
        FpeEntity a=owner(h);
        Ability bait=ability(a,"bait_retreat"), surface=ability(a,"surface_encircle"), whirl=ability(a,"whirl_throw");
        h.assertTrue(bait.cond.test(a),"First form must offer bait retreat");
        h.assertTrue(!whirl.cond.test(a) && !surface.cond.test(a),"First form cannot use giant tactics");
        a.setVariant(1); a.setStance(0);
        h.assertTrue(!bait.cond.test(a) && whirl.cond.test(a),"Second form uses giant throw only");
        a.setStance(1);
        h.assertTrue(!whirl.cond.test(a) && !surface.cond.test(a),"Quadruped stance excludes standing tactics");
        h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void waitingOutBaitRemainsSafe(GameTestHelper h) {
        FpeEntity a=owner(h); Zombie v=h.spawn(EntityType.ZOMBIE,5,2,6);
        v.setNoAi(true); v.setNoGravity(true);
        Ability b=ability(a,"bait_retreat"); float hp=v.getHealth();
        b.onStart.run(a,v,0);
        for(int t=1;t<=44;t++) b.onTick.run(a,v,t);
        h.assertTrue(v.getHealth()==hp,"Stationary target must not trigger counterattack"); h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void throwCannotGrabDistantTarget(GameTestHelper h) {
        FpeEntity a=owner(h); a.setVariant(1);
        Zombie v=h.spawn(EntityType.ZOMBIE,5,2,14); v.setNoAi(true);v.setNoGravity(true);
        Ability b=ability(a,"whirl_throw"); float hp=v.getHealth(); var start=v.position();
        b.onStart.run(a,v,0);
        for(int t=1;t<=64;t++) b.onTick.run(a,v,t);
        h.assertTrue(v.position().equals(start) && v.getHealth()==hp,"Windup cannot remotely seize a victim");h.succeed();
    }
    @GameTest(template="combat_empty",timeoutTicks=65)
    public static void baitPhysicallyRetreats(GameTestHelper h) {
        FpeEntity a=owner(h); Zombie v=h.spawn(EntityType.ZOMBIE,5,2,7);
        v.setNoAi(true);v.setNoGravity(true);
        for(int x=1;x<=10;x++)for(int z=0;z<=12;z++)h.setBlock(new net.minecraft.core.BlockPos(x,1,z),net.minecraft.world.level.block.Blocks.STONE);
        a.setNoAi(false);a.setNoGravity(false);a.setTarget(v);double start=a.getZ();
        h.assertTrue(a.forceAbility("bait_retreat"),"Bait starts");
        h.runAtTickTime(23,()->{h.assertTrue(a.getZ()<start-.6,"Retreat must physically move Alice");h.assertTrue(h.getLevel().noCollision(a,a.getBoundingBox()),"Retreat respects collision");a.discard();h.succeed();});
    }
    @GameTest(template="combat_empty")
    public static void baitOnlyCountersApproachingContact(GameTestHelper h) {
        FpeEntity a=owner(h); Zombie v=h.spawn(EntityType.ZOMBIE,5,2,6);v.setNoAi(true);v.setNoGravity(true);
        Ability b=ability(a,"bait_retreat");b.onStart.run(a,v,0);float hp=v.getHealth();
        v.setPos(a.getX(),a.getY(),a.getZ()+1);b.onTick.run(a,v,25);
        h.assertTrue(v.getHealth()<hp,"Chasing into contact triggers counter");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void giantTacticsAbortOnFormChange(GameTestHelper h) {
        FpeEntity a=owner(h);a.setVariant(1);Zombie v=h.spawn(EntityType.ZOMBIE,5,2,5);v.setNoAi(true);v.setNoGravity(true);
        Ability b=ability(a,"whirl_throw");b.onStart.run(a,v,0);a.setStance(1);float hp=v.getHealth();
        b.onTick.run(a,v,24);b.onTick.run(a,v,30);
        h.assertTrue(v.getHealth()==hp,"Stance change cancels grab");h.assertTrue(a.isNoGravity(),"Cancellation preserves caller gravity policy");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void crawlRequiresAndRechecksPhysicalSupport(GameTestHelper h) {
        FpeEntity a=owner(h);a.setVariant(1); Zombie v=h.spawn(EntityType.ZOMBIE,5,2,8);v.setNoAi(true);v.setNoGravity(true);
        Ability b=ability(a,"surface_encircle");h.assertTrue(!b.cond.test(a),"Open space cannot select wall crawl");
        net.minecraft.core.BlockPos wall=net.minecraft.core.BlockPos.containing(a.position().add(2,1,0));
        h.getLevel().setBlockAndUpdate(wall,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        h.assertTrue(b.cond.test(a),"Adjacent wall enables crawl");b.onStart.run(a,v,0);
        h.getLevel().setBlockAndUpdate(wall,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        b.onTick.run(a,v,12);h.assertTrue(a.getDeltaMovement().lengthSqr()==0,"Removed support aborts movement");h.succeed();
    }
    @GameTest(template="combat_empty",timeoutTicks=65)
    public static void supportedCrawlActuallyMoves(GameTestHelper h) {
        FpeEntity a=owner(h);a.setVariant(1);Zombie v=h.spawn(EntityType.ZOMBIE,5,2,10);v.setNoAi(true);v.setNoGravity(true);
        for(int x=0;x<12;x++)for(int z=0;z<14;z++)h.setBlock(new net.minecraft.core.BlockPos(x,1,z),net.minecraft.world.level.block.Blocks.STONE);
        for(int y=2;y<14;y++)for(int z=0;z<14;z++)h.setBlock(new net.minecraft.core.BlockPos(7,y,z),net.minecraft.world.level.block.Blocks.STONE);
        // Start at a collision-free clearance beside the wall.
        a.setPos(h.absolutePos(new net.minecraft.core.BlockPos(7,2,3)).getX()-a.getBbWidth()/2-.25,a.getY(),a.getZ());
        a.setNoAi(false);a.setNoGravity(false);a.setTarget(v);Vec3Start(a,h);
    }
    private static void Vec3Start(FpeEntity a,GameTestHelper h) {
        var start=a.position();h.assertTrue(a.forceAbility("surface_encircle"),"Supported crawl starts");
        h.runAtTickTime(23,()->{h.assertTrue(a.position().distanceTo(start)>.5,"Crawl must physically traverse wall");h.assertTrue(h.getLevel().noCollision(a,a.getBoundingBox()),"Crawl cannot enter wall");a.discard();h.succeed();});
    }
    @GameTest(template="combat_empty")
    public static void throwLocksVictimAndMovesWithoutTunnelling(GameTestHelper h) {
        FpeEntity a=owner(h);a.setVariant(1);Zombie v=h.spawn(EntityType.ZOMBIE,5,2,5);v.setNoAi(true);v.setNoGravity(true);
        Zombie other=h.spawn(EntityType.ZOMBIE,5,2,6);other.setNoAi(true);other.setNoGravity(true);
        Ability b=ability(a,"whirl_throw");b.onStart.run(a,v,0);b.onTick.run(a,v,24);var start=v.position();
        b.onTick.run(a,v,27);h.assertTrue(v.position().distanceTo(start)>.1,"Successful grab physically swings its victim");
        var held=v.position();var otherStart=other.position();b.onTick.run(a,other,32);
        h.assertTrue(v.position().equals(held) && other.position().equals(otherStart),"Target replacement aborts instead of transferring hold");
        h.assertTrue(h.getLevel().noCollision(v,v.getBoundingBox()),"Swing respects collision");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void throwProtectsAlliesAndBlockedVictims(GameTestHelper h) {
        FpeEntity a=owner(h);a.setVariant(1);FpeEntity ally=h.spawn(ModEntities.ALICE.get(),5,2,5);ally.setNoAi(true);ally.setNoGravity(true);
        Ability b=ability(a,"whirl_throw");float hp=ally.getHealth();b.onStart.run(a,ally,0);b.onTick.run(a,ally,24);
        h.assertTrue(ally.getHealth()==hp,"Throw cannot grab an ally");ally.discard();
        Zombie v=h.spawn(EntityType.ZOMBIE,5,2,7);v.setNoAi(true);v.setNoGravity(true);
        for(int x=2;x<=8;x++)for(int y=2;y<=11;y++)h.setBlock(new net.minecraft.core.BlockPos(x,y,6),net.minecraft.world.level.block.Blocks.STONE);
        hp=v.getHealth();var start=v.position();b.onStart.run(a,v,0);b.onTick.run(a,v,24);b.onTick.run(a,v,30);
        h.assertTrue(v.getHealth()==hp && v.position().equals(start),"Wall blocks grab and hold");h.succeed();
    }
    @GameTest(template="combat_empty",timeoutTicks=65)
    public static void ceilingCrawlMaintainsContactWithGravity(GameTestHelper h) {
        FpeEntity a=owner(h);a.setVariant(1);
        Zombie v=h.spawn(EntityType.ZOMBIE,5,2,12);v.setNoAi(true);v.setNoGravity(true);
        for(int x=1;x<=11;x++)for(int z=0;z<=15;z++)h.setBlock(x,10,z,net.minecraft.world.level.block.Blocks.STONE);
        // The boss starts suspended immediately below the ceiling, with gravity active.
        double ceiling=h.absolutePos(new net.minecraft.core.BlockPos(5,10,3)).getY();
        a.setPos(a.getX(),ceiling-a.getBbHeight()-.05,a.getZ());
        a.setNoAi(false);a.setNoGravity(false);a.setTarget(v);var start=a.position();
        h.assertTrue(a.forceAbility("surface_encircle"),"Elevated ceiling enables crawl");
        h.runAtTickTime(35,()->{
            h.assertTrue(a.position().subtract(start).horizontalDistance()>3,"Ceiling crawl physically traverses");
            h.assertTrue(Math.abs(a.getY()-start.y)<.35,"Crawl must stay attached despite gravity: deltaY="+(a.getY()-start.y));
            h.assertTrue(h.getLevel().noCollision(a,a.getBoundingBox()),"Ceiling traversal cannot enter blocks");
            a.discard();v.discard();h.succeed();
        });
    }
    private static FpeEntity owner(GameTestHelper h) {
        FpeEntity a=h.spawn(ModEntities.ALICE.get(),5,2,3);a.setNoAi(true);a.setNoGravity(true);a.setYRot(0);return a;
    }
    private static Ability ability(FpeEntity a,String id) {
        return a.abilities().stream().filter(b->b.id.equals(id)).findFirst().orElseThrow(()->new AssertionError("Missing approved Alice tactic: "+id));
    }
}
