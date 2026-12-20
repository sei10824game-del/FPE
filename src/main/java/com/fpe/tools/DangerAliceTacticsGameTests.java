package com.fpe.tools;
import com.fpe.registry.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
@GameTestHolder("fpe") @PrefixGameTestTemplate(false)
public final class DangerAliceTacticsGameTests {
 @GameTest(template="combat_empty") public static void dangerTacticsRegistered(GameTestHelper h) {
  var a=h.spawn(ModEntities.DANGER_ALICE.get(),5,2,3); a.setNoAi(true); a.setNoGravity(true);
  var t=h.spawn(ModEntities.PAPERBLIGHT_CLAIRE.get(),5,2,6); t.setNoAi(true); t.setNoGravity(true); a.setTarget(t);
  h.assertTrue(a.forceAbility("wall_reflect_rush"),"Danger must register wall_reflect_rush");
  a.cancelAbility(); h.assertTrue(a.forceAbility("escape_cutoff"),"Danger must register escape_cutoff");
  a.discard(); t.discard(); h.succeed();
 }
 @GameTest(template="combat_empty") public static void dangerCutoffLeavesSpentSideSafe(GameTestHelper h) {
  var a=h.spawn(ModEntities.DANGER_ALICE.get(),5,2,3); a.setNoAi(true);a.setNoGravity(true);
  var t=h.spawn(ModEntities.PAPERBLIGHT_CLAIRE.get(),5,2,6);t.setNoAi(true);t.setNoGravity(true);a.setTarget(t);
  a.forceAbility("escape_cutoff"); a.animTime=10;a.tick();
  h.assertTrue(t.getHealth()==t.getMaxHealth(),"Tell must not damage");
  t.setPos(a.getX()+1.8,a.getY(),a.getZ()+2);a.animTime=16;a.tick();
  h.assertTrue(t.getHealth()<t.getMaxHealth(),"First claw contacts left lane");float hp=t.getHealth();t.invulnerableTime=0;
  a.animTime=28;a.tick();a.animTime=40;a.tick();
  h.assertTrue(t.getHealth()==hp,"Spent left lane remains an escape from right and center claws");
  a.discard();t.discard();h.succeed();
 }
 @GameTest(template="combat_empty") public static void dangerRushActuallyTravelsOnFloor(GameTestHelper h) {
  var a=h.spawn(ModEntities.DANGER_ALICE.get(),3,2,3);a.setNoAi(false);a.setNoGravity(true);
  var t=h.spawn(ModEntities.PAPERBLIGHT_CLAIRE.get(),3,2,10);t.setNoAi(true);t.setNoGravity(true);a.setTarget(t);
  var start=a.position();h.assertTrue(a.forceAbility("wall_reflect_rush"),"Rush starts with valid target");
  h.runAfterDelay(28,()->{h.assertTrue(a.position().subtract(start).horizontalDistance()>1,"Rush must physically travel: delta="+a.position().subtract(start)+", ability="+a.currentAbilityId()+", tick="+a.animTime+", targetAlive="+t.isAlive()+", targetMatches="+(a.getTarget()==t)+", variant="+a.getVariant());a.discard();t.discard();h.succeed();});
 } @GameTest(template="combat_empty") public static void dangerRushReflectsOnceAtRealBlockWall(GameTestHelper h) {
  for(int z=0;z<=15;z++)for(int y=2;y<=5;y++)h.setBlock(2,y,z,net.minecraft.world.level.block.Blocks.STONE);
  // A second perpendicular wall must stop travel without allowing another turn.
  for(int x=3;x<=12;x++)for(int y=2;y<=5;y++)h.setBlock(x,y,11,net.minecraft.world.level.block.Blocks.STONE);
  var a=h.spawn(ModEntities.DANGER_ALICE.get(),5,2,3);a.setNoAi(false);a.setNoGravity(true);
  var t=h.spawn(ModEntities.PAPERBLIGHT_CLAIRE.get(),5,2,14);t.setNoAi(true);t.setNoGravity(true);a.setTarget(t);
  double initial=a.getX();a.forceAbility("wall_reflect_rush");
  final double[] contactX={Double.NaN};
  h.runAfterDelay(26,()->{
   h.assertTrue(a.tacticReflections()==1,"Real west block contact must cause one reflection");
   h.assertTrue(a.getX()<initial-1,"The first diagonal leg must reach the wall physically");contactX[0]=a.getX();
  });
  h.runAfterDelay(39,()->{
   h.assertTrue(a.tacticReflections()==1,"Second wall cannot reflect again");
   h.assertTrue(a.getX()>contactX[0]+.7,"After its tell the reflected leg must physically travel east");
   h.assertTrue(a.getZ()<h.absolutePos(new net.minecraft.core.BlockPos(5,2,11)).getZ(),"Rush cannot cross second solid wall");
   a.discard();t.discard();h.succeed();
  });
 }
 @GameTest(template="combat_empty") public static void dangerRushWithoutWallKeepsStraightDiagonal(GameTestHelper h) {
  var a=h.spawn(ModEntities.DANGER_ALICE.get(),7,2,2);a.setNoAi(false);a.setNoGravity(true);
  var t=h.spawn(ModEntities.PAPERBLIGHT_CLAIRE.get(),7,2,14);t.setNoAi(true);t.setNoGravity(true);a.setTarget(t);
  var p=a.position();a.forceAbility("wall_reflect_rush");
  h.runAfterDelay(30,()->{
   var d=a.position().subtract(p);
   h.assertTrue(a.tacticReflections()==0,"Floor and free space must never count as a wall");
   h.assertTrue(d.z>2&&d.x< -1,"No-wall fallback must travel along its original diagonal");
   h.assertTrue(Math.abs(d.x/d.z+Math.tan(Math.toRadians(30)))<.15,"No-wall path stays on locked diagonal");
   a.discard();t.discard();h.succeed();
  });
 }}
