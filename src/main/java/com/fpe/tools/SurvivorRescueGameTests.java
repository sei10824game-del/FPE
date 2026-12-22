package com.fpe.tools;

import com.fpe.entity.Ability;
import com.fpe.entity.characters.ZombieAuCharacter;
import com.fpe.entity.characters.ZombieAuCharacter.Role;
import com.fpe.registry.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("fpe")
@PrefixGameTestTemplate(false)
public final class SurvivorRescueGameTests {
    @GameTest(template="combat_empty")
    public static void rescueInterruptsOnlyActualGrabWindupAndRetreatsFriend(GameTestHelper h){
        var alice=actor(h,Role.SURVIVOR_ALICE,4,3);var friend=actor(h,Role.SURVIVOR_RILEY,5,4);var enemy=actor(h,Role.ZOMBIE_LANA,5,2);
        enemy.setTarget(friend);enemy.forceAbility("grab");alice.setTarget(enemy);Ability a=ability(alice);
        h.assertTrue(a.cond.test(alice),"A nearby ally facing an actual pending grab must enable rescue");
        h.assertTrue(alice.forceAbility(a.id),"Rescue must be registered");float hp=friend.getHealth();double gap=friend.distanceTo(enemy);
        for(int k=0;k<=12;k++){alice.animTime=k;alice.tick();}
        h.assertTrue(!enemy.isBusy(),"Reached enemy grab windup must be interrupted");
        h.assertTrue(friend.getHealth()==hp&&friend.distanceTo(enemy)>gap+.3,"Rescue must retreat its ally without friendly damage");
        h.assertTrue(alice.isBusy(),"Rescuer must remain in a substantial recovery window");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void rescueDoesNotCancelNormalAttackOrCompletedGrab(GameTestHelper h){
        var alice=actor(h,Role.SURVIVOR_ALICE,4,3);var friend=actor(h,Role.SURVIVOR_RILEY,5,4);var enemy=actor(h,Role.ZOMBIE_LANA,5,2);
        enemy.setTarget(friend);alice.setTarget(enemy);Ability a=ability(alice);enemy.forceAbility("sweep");
        h.assertTrue(!a.cond.test(alice),"Ordinary attack is not a grab warning");
        enemy.forceAbility("grab");enemy.animTime=12;enemy.tick();
        h.assertTrue(!a.cond.test(alice),"Established grab is outside interception timing");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void rescueCannotParryRemotelyOrThroughCover(GameTestHelper h){
        var alice=actor(h,Role.SURVIVOR_ALICE,1,3);var friend=actor(h,Role.SURVIVOR_RILEY,5,4);var enemy=actor(h,Role.ZOMBIE_LANA,5,2);
        enemy.setTarget(friend);enemy.forceAbility("grab");alice.setTarget(enemy);Ability a=ability(alice);
        alice.forceAbility(a.id);float hp=enemy.getHealth();for(int k=0;k<=8;k++){alice.animTime=k;alice.tick();}
        h.assertTrue(enemy.isBusy()&&enemy.getHealth()==hp,"NoAI rescuer accepting movement input cannot parry from afar");
        alice.cancelAbility();alice.setPos(enemy.getX()-2,enemy.getY(),enemy.getZ());
        for(int z=1;z<=5;z++)for(int y=2;y<=6;y++)h.setBlock(4,y,z,net.minecraft.world.level.block.Blocks.STONE);
        h.assertTrue(!a.cond.test(alice),"Cover must prevent rescue selection");h.succeed();
    }
    @GameTest(template="combat_empty",timeoutTicks=50)
    public static void rescueReactivelyStartsAndHonorsCooldown(GameTestHelper h){
        var alice=actor(h,Role.SURVIVOR_ALICE,4,3);var friend=actor(h,Role.SURVIVOR_RILEY,5,4);var enemy=actor(h,Role.ZOMBIE_LANA,5,2);
        h.assertTrue(alice.hasLineOfSight(enemy)&&alice.hasLineOfSight(friend),"Autonomous rescue requires clear initial sightlines; collision="+h.getLevel().getBlockCollisions(alice,alice.getBoundingBox()).iterator().hasNext());
        ability(alice);enemy.setTarget(friend);enemy.forceAbility("grab");alice.setNoAi(false);
        h.runAfterDelay(8,()->{
            h.assertTrue(alice.currentAbilityId().equals("intercept_rescue")&&!enemy.currentAbilityId().equals("grab"),"Autonomous Alice must react in time to parry: alice="+alice.currentAbilityId()+", enemy="+enemy.currentAbilityId()+", targetMatches="+(alice.getTarget()==enemy)+", distance="+alice.distanceTo(enemy)+", sight="+alice.hasLineOfSight(enemy));
            alice.cancelAbility();enemy.forceAbility("grab");
        });
        h.runAfterDelay(10,()->{
            h.assertTrue(!alice.currentAbilityId().equals("intercept_rescue"),"Rescue cannot restart without its cooldown");
            alice.discard();friend.discard();enemy.discard();h.succeed();
        });
    }
    @GameTest(template="combat_empty")
    public static void rescueKeepsItsOriginalGrabWhenAggroChanges(GameTestHelper h){
        var alice=actor(h,Role.SURVIVOR_ALICE,4,3);var friend=actor(h,Role.SURVIVOR_RILEY,5,4);
        var enemy=actor(h,Role.ZOMBIE_LANA,5,2);var other=actor(h,Role.ZOMBIE_OLIVER,9,9);
        enemy.setTarget(friend);enemy.forceAbility("grab");alice.setTarget(enemy);alice.forceAbility("intercept_rescue");
        alice.setTarget(other);float otherHp=other.getHealth();
        for(int k=0;k<=4;k++){alice.animTime=k;alice.tick();}
        h.assertTrue(!enemy.currentAbilityId().equals("grab"),"Aggro change must not abandon the committed ally rescue");
        h.assertTrue(other.getHealth()==otherHp,"Rescue cannot transfer its parry to the new aggro target");
        alice.discard();friend.discard();enemy.discard();other.discard();h.succeed();
    }
    private static Ability ability(ZombieAuCharacter e){return e.abilities().stream().filter(a->a.id.equals("intercept_rescue")).findFirst().orElseThrow(()->new AssertionError("Missing intercept_rescue"));}
    private static ZombieAuCharacter actor(GameTestHelper h,Role r,int x,int z){var e=h.spawn(ModEntities.ZOMBIE_AU.get(r).get(),x,2,z);e.setNoAi(true);e.setNoGravity(true);return e;}
}
