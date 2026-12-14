package com.fpe.tools;

import com.fpe.entity.Ability;
import com.fpe.entity.FpeEntity;
import com.fpe.entity.characters.Paperblight;
import com.fpe.entity.characters.ZombieAuCharacter;
import com.fpe.entity.characters.ZombieAuCharacter.Role;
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
public final class ApprovedBossSawGameTests {
    @GameTest(template="combat_empty")
    public static void pincerHasSeparatedLanesAndSafeGap(GameTestHelper h) {
        Paperblight p=boss(h); var left=zombie(h,5,8); var right=zombie(h,9,8); var center=zombie(h,7,8); var gap=zombie(h,8,8);
        Ability a=ability(p,"pincer_corridor"); a.onStart.run(p,center,0);
        for(int k=0;k<20;k++)a.onTick.run(p,center,k);
        h.assertTrue(left.getHealth()==200&&right.getHealth()==200,"Warnings cannot damage early");
        a.onTick.run(p,center,20);float first=left.getHealth();
        h.assertTrue(first<200&&right.getHealth()==200&&center.getHealth()==200,"First arm must hit only its locked lane");
        left.invulnerableTime=0;a.onTick.run(p,center,20);h.assertTrue(left.getHealth()==first,"Repeated frame cannot duplicate a contact");
        for(int k=21;k<=40;k++)a.onTick.run(p,center,k);
        h.assertTrue(right.getHealth()<200&&center.getHealth()<200,"Opposite arm and central thrust need separate contacts");
        h.assertTrue(gap.getHealth()==200,"A real safe gap must remain between the arm lanes");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void pincerRespectsCoverAlliesAndForm(GameTestHelper h) {
        Paperblight p=boss(h);var target=zombie(h,7,8);var friend=h.spawn(ModEntities.PAPERBLIGHT.get(),5,2,8);friend.setNoAi(true);friend.setNoGravity(true);
        Ability a=ability(p,"pincer_corridor");float hp=friend.getHealth();
        for(int x=3;x<=11;x++)for(int y=2;y<=8;y++)h.setBlock(new BlockPos(x,y,6),Blocks.STONE);
        a.onStart.run(p,target,0);for(int k=0;k<60;k++)a.onTick.run(p,target,k);
        h.assertTrue(target.getHealth()==200&&friend.getHealth()==hp,"Pincer cannot damage through cover or hit a copy");
        p.setVariant(0);h.assertTrue(!a.cond.test(p),"First form cannot select a multi-arm attack");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void pincerDoesNotTrackAPlayerAfterWarning(GameTestHelper h) {
        Paperblight p=boss(h);var target=zombie(h,7,8);Ability a=ability(p,"pincer_corridor");a.onStart.run(p,target,0);
        for(int k=0;k<=12;k++)a.onTick.run(p,target,k);
        target.setPos(target.getX()+1,target.getY(),target.getZ());
        for(int k=13;k<60;k++)a.onTick.run(p,target,k);
        h.assertTrue(target.getHealth()==200,"Moving into the warned safe gap must evade the central thrust");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void chainsawPressRequiresRealRepeatedContact(GameTestHelper h) {
        var circle=actor(h,Role.SURVIVOR_CIRCLE,5,2);var target=actor(h,Role.ZOMBIE_OLIVER,5,4);circle.setTarget(target);Ability a=ability(circle,"chainsaw_press");a.onStart.run(circle,target,0);
        a.onTick.run(circle,target,15);h.assertTrue(target.getHealth()==target.getMaxHealth(),"Press windup must not cut");
        a.onTick.run(circle,target,16);float first=target.getHealth();h.assertTrue(first<target.getMaxHealth(),"Touching saw must cut");
        target.invulnerableTime=100;a.onTick.run(circle,target,17);h.assertTrue(target.getHealth()==first,"Press cannot hurt every tick");
        a.onTick.run(circle,target,20);float second=target.getHealth();h.assertTrue(second<first,"Sustained blade contact must cut again");
        target.setPos(target.getX()+4,target.getY(),target.getZ());target.invulnerableTime=100;a.onTick.run(circle,target,24);
        h.assertTrue(target.getHealth()==second&&target.invulnerableTime==100,"Dodged contact must not hurt or reset immunity");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void chainsawPressWallExtendsOnlyTouchingContact(GameTestHelper h) {
        var circle=actor(h,Role.SURVIVOR_CIRCLE,5,2);var target=actor(h,Role.ZOMBIE_OLIVER,5,4);circle.setTarget(target);Ability a=ability(circle,"chainsaw_press");a.onStart.run(circle,target,0);
        a.onTick.run(circle,target,40);float normal=target.getHealth();a.onTick.run(circle,target,44);h.assertTrue(target.getHealth()==normal,"Open space cannot extend the pressure window");
        a.onStart.run(circle,target,0);for(int x=3;x<=7;x++)for(int y=2;y<=7;y++)h.setBlock(new BlockPos(x,y,5),Blocks.STONE);
        a.onTick.run(circle,target,44);h.assertTrue(target.getHealth()<normal,"Wall-backed touching enemy must get the extended contact");
        float after=target.getHealth();target.setPos(target.getX()+4,target.getY(),target.getZ());a.onTick.run(circle,target,48);h.assertTrue(target.getHealth()==after,"Wall bonus cannot become a remote attack");h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void chainsawPressProtectsFriendsAndStopsAtCover(GameTestHelper h) {
        var circle=actor(h,Role.SURVIVOR_CIRCLE,5,2);var target=actor(h,Role.ZOMBIE_OLIVER,5,5);var friend=actor(h,Role.SURVIVOR_RILEY,5,3);circle.setTarget(target);Ability a=ability(circle,"chainsaw_press");float hp=friend.getHealth();friend.invulnerableTime=100;
        for(int x=3;x<=7;x++)for(int y=2;y<=7;y++)h.setBlock(new BlockPos(x,y,4),Blocks.STONE);
        a.onStart.run(circle,target,0);for(int k=0;k<64;k++)a.onTick.run(circle,target,k);
        h.assertTrue(friend.getHealth()==hp&&friend.invulnerableTime==100&&target.getHealth()==target.getMaxHealth(),"Press must respect allies and cover");h.succeed();
    }
    private static Ability ability(FpeEntity e,String id){return e.abilities().stream().filter(a->a.id.equals(id)).findFirst().orElseThrow(()->new IllegalStateException("Missing "+id));}
    private static Paperblight boss(GameTestHelper h){var p=h.spawn(ModEntities.PAPERBLIGHT.get(),7,2,4);p.setVariant(1);p.setNoAi(true);p.setNoGravity(true);p.setYRot(0);return p;}
    private static Zombie zombie(GameTestHelper h,int x,int z){var v=h.spawn(EntityType.ZOMBIE,x,2,z);v.setNoAi(true);v.setNoGravity(true);v.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);v.setHealth(200);return v;}
    private static ZombieAuCharacter actor(GameTestHelper h,Role r,int x,int z){var v=h.spawn(ModEntities.ZOMBIE_AU.get(r).get(),x,2,z);v.setNoAi(true);v.setNoGravity(true);v.setYRot(0);return v;}
}
