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
public final class GreenAliceTacticsGameTests {
    @GameTest(template = "combat_empty")
    public static void spiderFanTacticsRequireBossForm(GameTestHelper h) {
        FpeEntity e = h.spawn(ModEntities.GREEN_ALICE.get(), 5, 2, 5);
        for (String id : new String[] {"limb_veil_thrust", "low_orbit_pincer"}) {
            Ability a = ability(e, id);
            h.assertTrue(!a.cond.test(e), "Lab-coat form cannot use boss fan tactics: " + id);
            e.setVariant(1);
            h.assertTrue(a.cond.test(e), "Spider boss must enable " + id);
            e.setVariant(0);
            h.assertTrue(a.faceUntil <= 16, "Direction must lock before contact");
        }
        e.discard();
        h.succeed();
    }

    @GameTest(template = "combat_empty", timeoutTicks = 90)
    public static void orbitActuallyTravelsWithoutTeleporting(GameTestHelper h) {
        FpeEntity e = h.spawn(ModEntities.GREEN_ALICE.get(), 5, 2, 5);
        e.setVariant(1);
        e.setNoAi(false);
        Zombie target = h.spawn(EntityType.ZOMBIE, 5, 2, 11);
        target.setNoAi(true);
        e.setTarget(target);
        for (int fx=-4;fx<=15;fx++) for(int fz=-2;fz<=18;fz++) h.setBlock(new net.minecraft.core.BlockPos(fx,1,fz),net.minecraft.world.level.block.Blocks.STONE);
        float safeHealth=target.getHealth();
        double x = e.getX(), z = e.getZ();
        h.assertTrue(e.forceAbility("low_orbit_pincer"), "Orbit ID must be registered");
        h.runAtTickTime(35, () -> {
            double distance = Math.hypot(e.getX() - x, e.getZ() - z);
            h.assertTrue(distance > 0.7, "Orbit must move through real server travel");
            h.assertTrue(distance < 12, "Orbit must remain bounded");
            h.assertTrue(h.getLevel().noCollision(e, e.getBoundingBox()), "Orbit respects terrain collision");
            h.assertTrue(target.getHealth()==safeHealth,"Central inner circle must remain safe during actual orbit");
            e.discard(); target.discard(); h.succeed();
        });
    }

    @GameTest(template = "combat_empty")
    public static void fanThrustHasFixedSideAndRespectsCover(GameTestHelper h) {
        FpeEntity e = h.spawn(ModEntities.GREEN_ALICE.get(), 5, 2, 4);
        e.setVariant(1); e.setNoAi(true); e.setNoGravity(true); e.setYRot(0);
        Zombie target = h.spawn(EntityType.ZOMBIE, 3, 2, 9);
        target.setNoAi(true); target.setNoGravity(true);
        Ability a = ability(e,"limb_veil_thrust");
        a.onStart.run(e,target,0); a.onTick.run(e,target,12);
        float hp=target.getHealth();
        a.onTick.run(e,target,22);
        h.assertTrue(target.getHealth()<hp,"Opened right fan must thrust down its announced lane");
        target.invulnerableTime=0; hp=target.getHealth();
        for(int x=2;x<=4;x++) for(int y=2;y<=7;y++) h.setBlock(new net.minecraft.core.BlockPos(x,y,7),net.minecraft.world.level.block.Blocks.STONE);
        a.onTick.run(e,target,22);
        h.assertTrue(target.getHealth()==hp,"Cover must stop the leg thrust");
        e.discard(); target.discard(); h.succeed();
    }

    @GameTest(template = "combat_empty")
    public static void fanThrustOppositeSideIsSafeAndPhaseChangeCancels(GameTestHelper h) {
        FpeEntity e = h.spawn(ModEntities.GREEN_ALICE.get(),5,2,4);
        e.setVariant(1); e.setNoAi(true); e.setNoGravity(true); e.setYRot(0);
        Zombie target = h.spawn(EntityType.ZOMBIE,7,2,9);
        target.setNoAi(true); target.setNoGravity(true);
        Ability a=ability(e,"limb_veil_thrust");
        a.onStart.run(e,target,0); a.onTick.run(e,target,12);
        float hp=target.getHealth(); a.onTick.run(e,target,22);
        h.assertTrue(target.getHealth()==hp,"Opposite side must remain a real dodge lane");
        e.setVariant(0); a.onTick.run(e,target,22);
        h.assertTrue(target.getHealth()==hp,"Losing boss form must cancel before damage");
        e.discard();target.discard();h.succeed();
    }
    @GameTest(template = "combat_empty")
    public static void orbitTwoContactWindowsProtectAlliesAndInnerCircle(GameTestHelper h) {
        FpeEntity e=h.spawn(ModEntities.GREEN_ALICE.get(),5,2,5);
        e.setVariant(1); e.setNoAi(true); e.setOnGround(true);
        Zombie center=h.spawn(EntityType.ZOMBIE,5,2,11);
        Zombie edge=h.spawn(EntityType.ZOMBIE,6,2,5);
        center.setNoAi(true);edge.setNoAi(true);
        FpeEntity ally=h.spawn(ModEntities.GREEN_ALICE.get(),4,2,5); ally.setNoAi(true);
        for(int x=0;x<=12;x++) for(int z=0;z<=16;z++) h.setBlock(new net.minecraft.core.BlockPos(x,1,z),net.minecraft.world.level.block.Blocks.STONE);
        Ability a=ability(e,"low_orbit_pincer"); a.onStart.run(e,center,0);
        float c=center.getHealth(),f=ally.getHealth(),before=edge.getHealth();
        a.onTick.run(e,center,30); float first=edge.getHealth();
        h.assertTrue(first<before,"First flank contact must hurt a reached enemy");
        edge.invulnerableTime=0; a.onTick.run(e,center,40);
        h.assertTrue(edge.getHealth()==first,"Windows must be separated by a damage-free interval");
        a.onTick.run(e,center,52);
        h.assertTrue(edge.getHealth()<first,"Reversal must supply a second separated contact");
        h.assertTrue(center.getHealth()==c && ally.getHealth()==f,"Safe center and allied spider must remain unharmed");
        float after=edge.getHealth(); edge.invulnerableTime=0; e.setVariant(0); a.onTick.run(e,center,52);
        h.assertTrue(edge.getHealth()==after,"Phase change must stop the orbit contact");
        e.discard(); center.discard();edge.discard();ally.discard();h.succeed();
    }
    private static Ability ability(FpeEntity e, String id) {
        return e.abilities().stream().filter(a -> a.id.equals(id)).findFirst()
                .orElseThrow(() -> new AssertionError("Missing approved spider tactic " + id));
    }
}
