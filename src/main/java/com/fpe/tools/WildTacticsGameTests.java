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
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("fpe")
@PrefixGameTestTemplate(false)
public final class WildTacticsGameTests {
    @GameTest(template="combat_empty")
    public static void reversalFeintNeverDamagesAndOnlyOneReturnCut(GameTestHelper h) {
        FpeEntity e=actor(h,false); Zombie v=victim(h,5,4); e.setTarget(v);
        h.assertTrue(e.forceAbility("feint_reversal"),"Reversal must be registered");
        float before=v.getHealth();
        for(int k=0;k<24;k++){ e.animTime=k; e.tick(); }
        h.assertTrue(v.getHealth()==before,"The entire first swing and reversal wind-up must be non-damaging");
        e.animTime=24;e.tick(); float after=v.getHealth();
        h.assertTrue(after<before,"Opposite return cut must hit at tick 24");
        for(int k=25;k<44;k++){v.invulnerableTime=0;e.animTime=k;e.tick();}
        h.assertTrue(v.getHealth()==after,"Reversal must have exactly one intended damaging contact");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void reversalCanBeDodgedAndCannotHitThroughWallOrAlly(GameTestHelper h) {
        FpeEntity e=actor(h,false);Zombie v=victim(h,5,4);e.setTarget(v);
        FpeEntity ally=h.spawn(ModEntities.WILD_WOLF.get(),6,2,4);ally.setNoAi(true);float friend=ally.getHealth();
        h.assertTrue(e.forceAbility("feint_reversal"),"Reversal must be registered");
        e.animTime=12;e.tick();float before=v.getHealth();v.setPos(v.getX()+5,v.getY(),v.getZ());e.animTime=24;e.tick();
        h.assertTrue(v.getHealth()==before,"Moving outside locked return arc must dodge");
        v.setPos(e.getX(),e.getY(),e.getZ()+2);e.cancelAbility();e.forceAbility("feint_reversal");
        for(int x=3;x<=7;x++)for(int y=2;y<=6;y++)h.setBlock(new BlockPos(x,y,3),Blocks.STONE);
        e.animTime=24;e.tick();h.assertTrue(v.getHealth()==before,"Wall must block return cut");
        h.assertTrue(ally.getHealth()==friend,"Return cut cannot hurt an ally");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void reversalCancellationLeavesNoDelayedContact(GameTestHelper h) {
        FpeEntity e=actor(h,false);Zombie v=victim(h,5,4);e.setTarget(v);
        h.assertTrue(e.forceAbility("feint_reversal"),"Reversal must be registered");e.animTime=12;e.tick();e.cancelAbility();
        float before=v.getHealth();e.setTarget(null);for(int k=0;k<35;k++)e.tick();
        h.assertTrue(v.getHealth()==before,"Cancelled feint must never schedule a later cut");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void wallPounceRequiresGroundAndOpenGroundFallsBack(GameTestHelper h) {
        FpeEntity e=actor(h,true);Zombie v=victim(h,5,8);e.setTarget(v);Ability a=ability(e,"wall_run_pounce");
        h.assertTrue(a.cond.test(e),"Grounded open-ground pounce fallback must remain selectable");
        e.setOnGround(false);h.assertTrue(!a.cond.test(e),"Airborne wolf must not launch an indefinite wall climb");e.setOnGround(true);
        h.assertTrue(e.forceAbility("wall_run_pounce"),"Wall pounce must be registered");e.animTime=14;e.tick();
        h.assertTrue(e.getDeltaMovement().z>0.5 && e.getDeltaMovement().y>0,"Without wall use normal forward pounce");h.succeed();
    }
    @GameTest(template="combat_empty",timeoutTicks=100)
    public static void wallRunActuallyAscendsDiagonallyAndRemainsBounded(GameTestHelper h) {
        FpeEntity e=actor(h,true);Zombie v=victim(h,5,10);e.setTarget(v);
        for(int x=2;x<=9;x++)for(int z=1;z<=13;z++)h.setBlock(new BlockPos(x,1,z),Blocks.STONE);
        for(int y=2;y<=7;y++)for(int z=1;z<=12;z++)h.setBlock(new BlockPos(4,y,z),Blocks.STONE);
        e.setNoAi(false);e.setNoGravity(false);Vec3 start=e.position();
        h.assertTrue(e.forceAbility("wall_run_pounce"),"Wall run must start through server controller");
        h.runAtTickTime(18,()->{h.assertTrue(e.getY()>start.y+0.35 && e.getZ()>start.z+0.35,"Wall run must physically ascend diagonally: "+e.position()+" target="+e.getTarget()+" victim="+v+" hurtBy="+e.getLastHurtByMob());h.assertTrue(h.getLevel().noCollision(e,e.getBoundingBox()),"Wall run cannot enter blocks");});
        h.runAtTickTime(58,()->{h.assertTrue(e.getY()<start.y+2,"Wall pounce must return under ordinary gravity");h.assertTrue(h.getLevel().noCollision(e,e.getBoundingBox()),"Pounce cannot enter blocks");e.discard();v.discard();h.succeed();});
    }
    @GameTest(template="combat_empty")
    public static void removedWallCancelsClimbWithoutNewImpulse(GameTestHelper h) {
        FpeEntity e=actor(h,true);Zombie v=victim(h,5,8);e.setTarget(v);
        for(int y=2;y<=6;y++)for(int z=1;z<=10;z++)h.setBlock(new BlockPos(4,y,z),Blocks.STONE);
        h.assertTrue(e.forceAbility("wall_run_pounce"),"Wall run must be registered");
        for(int y=2;y<=6;y++)for(int z=1;z<=10;z++)h.setBlock(new BlockPos(4,y,z),Blocks.AIR);
        e.setDeltaMovement(Vec3.ZERO);e.animTime=10;e.tick();
        h.assertTrue(e.getDeltaMovement().y<=0,"Removed support must not launch a wall climb");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void pounceNeedsActualTravelAndHitsEachEnemyOnce(GameTestHelper h) {
        FpeEntity e=actor(h,true);Zombie v=victim(h,5,4);e.setTarget(v);
        Ability a=ability(e,"wall_run_pounce");e.forceAbility(a.id);a.onTick.run(e,v,14);
        e.setOnGround(false); // Isolate travel distance from the landing condition.
        float before=v.getHealth();a.onTick.run(e,v,18);
        h.assertTrue(v.getHealth()==before,"Accepted pounce impulse alone cannot hurt a nearby enemy");
        e.move(net.minecraft.world.entity.MoverType.SELF,e.getDeltaMovement());a.onTick.run(e,v,18);
        float after=v.getHealth();h.assertTrue(after<before,"Physically reached enemy must take pounce contact");
        for(int k=19;k<=34;k++){v.invulnerableTime=0;a.onTick.run(e,v,k);}
        h.assertTrue(v.getHealth()==after,"Continuous overlap must not multiply pounce damage");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void stoppedPounceCannotHitFreshArrivals(GameTestHelper h) {
        FpeEntity e=actor(h,true);Zombie v=victim(h,5,8);e.setTarget(v);
        Ability a=ability(e,"wall_run_pounce");e.forceAbility(a.id);a.onTick.run(e,v,14);
        e.move(net.minecraft.world.entity.MoverType.SELF,e.getDeltaMovement());
        Zombie arrival=victim(h,5,4);arrival.setPos(e.getX(),e.getY(),e.getZ()+.5);
        e.setDeltaMovement(Vec3.ZERO);a.onTick.run(e,v,18);
        h.assertTrue(arrival.getHealth()==200,"Stopped wolf cannot damage a fresh arrival as a pounce");
        e.setDeltaMovement(new Vec3(0,0,.5));a.onTick.run(e,v,19);
        h.assertTrue(arrival.getHealth()==200,"A stopped pounce cannot restart in midair");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void landingEndsPounce(GameTestHelper h) {
        FpeEntity e=actor(h,true);Zombie v=victim(h,5,8);e.setTarget(v);
        Ability a=ability(e,"wall_run_pounce");e.forceAbility(a.id);a.onTick.run(e,v,14);
        e.move(net.minecraft.world.entity.MoverType.SELF,e.getDeltaMovement());
        Zombie arrival=victim(h,5,4);arrival.setPos(e.getX(),e.getY(),e.getZ()+.5);
        e.setOnGround(true);e.setDeltaMovement(new Vec3(0,0,.5));a.onTick.run(e,v,20);
        h.assertTrue(arrival.getHealth()==200,"Landing must close the pounce contact window");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void pounceContactProtectsAlliesAndStopsOnTargetChange(GameTestHelper h) {
        FpeEntity e=actor(h,true);Zombie v=victim(h,5,4);e.setTarget(v);
        FpeEntity ally=h.spawn(ModEntities.CRAZY_ONE.get(),6,2,4);ally.setNoAi(true);ally.setNoGravity(true);
        Ability a=ability(e,"wall_run_pounce");e.forceAbility(a.id);a.onTick.run(e,v,14);
        e.move(net.minecraft.world.entity.MoverType.SELF,e.getDeltaMovement());ally.setPos(e.getX()+0.4,e.getY(),e.getZ());
        float before=ally.getHealth();a.onTick.run(e,v,18);
        h.assertTrue(ally.getHealth()==before,"Travelling pounce cannot hurt an allied Crazie");
        Zombie other=victim(h,5,5);float hp=other.getHealth();e.setTarget(other);a.onTick.run(e,v,22);
        h.assertTrue(!e.isBusy() && other.getHealth()==hp,"Retargeting must cancel the committed pounce without transfer");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void pounceCannotRestartAfterEarlyCollision(GameTestHelper h) {
        FpeEntity e=actor(h,true);Zombie v=victim(h,5,8);e.setTarget(v);
        Ability a=ability(e,"wall_run_pounce");e.forceAbility(a.id);a.onTick.run(e,v,14);
        // Clip the first step before reaching the minimum contact distance.
        e.horizontalCollision=true;
        a.onTick.run(e,v,15);
        e.horizontalCollision=false;
        e.setOnGround(false);
        e.setDeltaMovement(new Vec3(0,0,.7));
        e.move(net.minecraft.world.entity.MoverType.SELF,e.getDeltaMovement());
        Zombie arrival=victim(h,5,4);arrival.setPos(e.getX(),e.getY(),e.getZ()+.5);
        a.onTick.run(e,v,18);
        h.assertTrue(arrival.getHealth()==200,"A push after hitting a wall must not revive pounce damage");
        h.succeed();
    }
    private static FpeEntity actor(GameTestHelper h,boolean wolf){FpeEntity e=(wolf?h.spawn(ModEntities.WILD_WOLF.get(),5,2,2):h.spawn(ModEntities.CRAZY_ONE.get(),5,2,2));if(wolf)e.setPos(e.getX()+e.getBbWidth()/2-.45,e.getY(),e.getZ());e.setNoAi(true);e.setNoGravity(true);e.setOnGround(true);e.setYRot(0);return e;}
    private static Zombie victim(GameTestHelper h,int x,int z){Zombie v=h.spawn(EntityType.ZOMBIE,x,2,z);v.setNoAi(true);v.setNoGravity(true);v.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);v.setHealth(200);return v;}
    private static Ability ability(FpeEntity e,String id){return e.abilities().stream().filter(a->a.id.equals(id)).findFirst().orElseThrow(()->new AssertionError("Missing "+id));}
}
