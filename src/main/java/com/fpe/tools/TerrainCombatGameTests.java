package com.fpe.tools;

import com.fpe.entity.Ability;
import com.fpe.entity.FpeEntity;
import com.fpe.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("fpe")
@PrefixGameTestTemplate(false)
public final class TerrainCombatGameTests {
    @GameTest(template = "combat_empty")
    public static void circleWallImpact(GameTestHelper h) { impact(h, ModEntities.MISS_CIRCLE.get()); }

    @GameTest(template = "combat_empty")
    public static void thavelWallImpact(GameTestHelper h) { impact(h, ModEntities.MISS_THAVEL.get()); }

    @GameTest(template = "combat_empty")
    public static void bloomieWallImpact(GameTestHelper h) { impact(h, ModEntities.MISS_BLOOMIE.get()); }

    private static void impact(GameTestHelper h, EntityType<? extends FpeEntity> type) {
        FpeEntity owner = owner(h, type);
        Zombie victim = victim(h);
        wall(h, 7, true);
        owner.setTarget(victim);
        Ability a = ability(owner);
        h.assertTrue(a.cond.test(owner), "A solid wall must enable the contextual attack");
        a.onStart.run(owner, victim, 0);
        for (int t = 0; t <= 21; t++) a.onTick.run(owner, victim, t);
        float grabbed = victim.getHealth();
        a.onTick.run(owner, victim, 22);
        h.assertTrue(victim.getHealth() == grabbed, "Release cannot damage before wall contact");
        for (int t = 23; t <= 31; t++) a.onTick.run(owner, victim, t);
        float impacted = victim.getHealth();
        h.assertTrue(impacted < grabbed, "Actual wall contact must deal the finishing hit");
        h.assertTrue(h.getLevel().noCollision(victim, victim.getBoundingBox()), "Victim must remain outside the wall");
        for (int t = 32; t < 44; t++) a.onTick.run(owner, victim, t);
        h.assertTrue(victim.getHealth() == impacted, "Wall impact must occur only once");
        h.assertTrue(h.getBlockState(new BlockPos(5, 3, 7)).is(Blocks.STONE), "Attack must preserve terrain");
        h.succeed();
    }

    @GameTest(template = "combat_empty")
    public static void floorAloneDoesNotEnableWallAttack(GameTestHelper h) {
        FpeEntity owner = owner(h, ModEntities.MISS_CIRCLE.get());
        Zombie victim = victim(h);
        for (int x = 3; x <= 7; x++) for (int z = 2; z <= 9; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        owner.setTarget(victim);
        Ability a = ability(owner);
        h.assertTrue(!a.cond.test(owner), "Flat ground is not a wall");
        float before = victim.getHealth();
        a.onStart.run(owner, victim, 0);
        for (int t = 0; t < 44; t++) a.onTick.run(owner, victim, t);
        h.assertTrue(victim.getHealth() == before, "Forced empty-space attack must miss");
        h.succeed();
    }

    @GameTest(template = "combat_empty")
    public static void vanishedWallCannotAwardImpact(GameTestHelper h) {
        FpeEntity owner = owner(h, ModEntities.MISS_CIRCLE.get());
        Zombie victim = victim(h);
        wall(h, 7, true);
        Ability a = ability(owner);
        a.onStart.run(owner, victim, 0);
        for (int t = 0; t <= 24; t++) a.onTick.run(owner, victim, t);
        float before = victim.getHealth();
        wall(h, 7, false);
        for (int t = 25; t < 44; t++) a.onTick.run(owner, victim, t);
        h.assertTrue(victim.getHealth() == before, "A removed wall must not cause phantom impact damage");
        h.succeed();
    }

    @GameTest(template = "combat_empty")
    public static void wallAttackProtectsAlliesAndCannotGrabThroughWall(GameTestHelper h) {
        FpeEntity owner = owner(h, ModEntities.MISS_CIRCLE.get());
        FpeEntity ally = stationary(h, ModEntities.MISS_THAVEL.get(), 4);
        wall(h, 7, true);
        Ability a = ability(owner);
        float health = ally.getHealth();
        var position = ally.position();
        a.onStart.run(owner, ally, 0);
        for (int t = 0; t < 44; t++) a.onTick.run(owner, ally, t);
        h.assertTrue(ally.getHealth() == health && ally.position().equals(position), "Allies must neither move nor take damage");
        ally.discard();
        Zombie victim = victim(h);
        wall(h, 3, true);
        health = victim.getHealth();
        position = victim.position();
        a.onStart.run(owner, victim, 0);
        for (int t = 0; t < 44; t++) a.onTick.run(owner, victim, t);
        h.assertTrue(victim.getHealth() == health && victim.position().equals(position), "A wall between combatants must block the grab");
        h.succeed();
    }

    @GameTest(template = "combat_empty")
    public static void interruptedWallAttackReleasesVictim(GameTestHelper h) {
        FpeEntity owner = owner(h, ModEntities.MISS_CIRCLE.get());
        Zombie victim = victim(h);
        wall(h, 7, true);
        Ability a = ability(owner);
        a.onStart.run(owner, victim, 0);
        for (int t = 0; t <= 18; t++) a.onTick.run(owner, victim, t);
        a.onEnd.run(owner, victim, 19);
        float before = victim.getHealth();
        var position = victim.position();
        for (int t = 19; t < 44; t++) a.onTick.run(owner, victim, t);
        h.assertTrue(victim.getHealth() == before && victim.position().equals(position), "Interrupted grab cannot finish later");
        h.succeed();
    }

    @GameTest(template = "combat_empty")
    public static void simultaneousAttackersKeepSeparateVictims(GameTestHelper h) {
        FpeEntity first = owner(h, ModEntities.MISS_CIRCLE.get());
        FpeEntity second = h.spawn(ModEntities.MISS_THAVEL.get(), 10, 2, 2);
        second.setNoAi(true);
        second.setNoGravity(true);
        second.setYRot(0);
        Zombie one = victim(h);
        Zombie two = h.spawn(EntityType.ZOMBIE, 10, 2, 4);
        two.setNoAi(true);
        two.setNoGravity(true);
        two.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        two.setHealth(200);
        for (int x = 3; x <= 12; x++) for (int y = 2; y <= 6; y++) h.setBlock(new BlockPos(x, y, 7), Blocks.STONE);
        Ability a = ability(first), b = ability(second);
        a.onStart.run(first, one, 0);
        b.onStart.run(second, two, 0);
        for (int t = 0; t <= 21; t++) { a.onTick.run(first, one, t); b.onTick.run(second, two, t); }
        float hpOne = one.getHealth(), hpTwo = two.getHealth();
        for (int t = 22; t < 44; t++) { a.onTick.run(first, one, t); b.onTick.run(second, two, t); }
        h.assertTrue(one.getHealth() < hpOne && two.getHealth() < hpTwo, "Both independent grabs must reach their own wall impacts");
        h.assertTrue(Math.abs(one.getX() - two.getX()) > 4, "Simultaneous attacks must not transfer victims");
        h.succeed();
    }

    @GameTest(template = "combat_empty")
    public static void boatInFrontOfWallIsNotTerrainImpact(GameTestHelper h) {
        FpeEntity owner = owner(h, ModEntities.MISS_CIRCLE.get());
        Zombie victim = victim(h);
        wall(h, 7, true);
        var boat = h.spawn(EntityType.BOAT, 5, 2, 5);
        boat.setNoGravity(true);
        Ability a = ability(owner);
        a.onStart.run(owner, victim, 0);
        for (int t = 0; t <= 21; t++) a.onTick.run(owner, victim, t);
        float before = victim.getHealth();
        for (int t = 22; t < 44; t++) a.onTick.run(owner, victim, t);
        h.assertTrue(victim.getHealth() == before, "A boat must not count as a terrain wall");
        h.assertTrue(h.relativePos(victim.blockPosition()).getZ() < 6, "Boat fixture must actually block the shove before the wall");
        h.succeed();
    }

    @GameTest(template = "combat_empty")
    public static void wallSlamDoesNotChooseWallBeyondReleaseReach(GameTestHelper h) {
        FpeEntity owner = owner(h, ModEntities.MISS_CIRCLE.get());
        Zombie victim = victim(h);
        victim.setPos(victim.getX(), victim.getY(), victim.getZ() + 1);
        wall(h, 8, true);
        owner.setTarget(victim);
        Ability a = ability(owner);
        h.assertTrue(!a.cond.test(owner), "Wall visible from the enemy but beyond the post-grab shove must not enable the attack");
        float before = victim.getHealth();
        a.onStart.run(owner, victim, 0);
        for (int t = 0; t < 44; t++) a.onTick.run(owner, victim, t);
        h.assertTrue(victim.getHealth() == before, "Unreachable wall cannot start a pointless damaging grab");
        h.succeed();
    }

    @GameTest(template = "combat_empty")
    public static void narrowCorridorUsesCenteredGrip(GameTestHelper h) {
        FpeEntity owner = owner(h, ModEntities.MISS_CIRCLE.get());
        Zombie victim = victim(h);
        wall(h, 7, true);
        for (int x : new int[] {4, 6}) for (int z = 3; z <= 6; z++) for (int y = 2; y <= 6; y++)
            h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
        owner.setTarget(victim);
        Ability a = ability(owner);
        h.assertTrue(a.cond.test(owner), "A one-block-wide corridor with a reachable wall must remain usable");
        a.onStart.run(owner, victim, 0);
        for (int t = 0; t <= 21; t++) a.onTick.run(owner, victim, t);
        h.assertTrue(Math.abs(owner.getX() - victim.getX()) < 0.05,
                "Grip must center in a narrow corridor instead of pushing the victim against the side wall");
        float before = victim.getHealth();
        for (int t = 22; t < 44; t++) a.onTick.run(owner, victim, t);
        h.assertTrue(victim.getHealth() < before, "Centered grip must still reach the finishing wall hit");
        h.assertTrue(h.getLevel().noCollision(victim, victim.getBoundingBox()), "Victim must remain outside corridor blocks");
        h.succeed();
    }

    private static Ability ability(FpeEntity owner) {
        return owner.abilities().stream().filter(a -> a.id.equals("wall_slam")).findFirst().orElseThrow();
    }

    private static FpeEntity owner(GameTestHelper h, EntityType<? extends FpeEntity> type) {
        FpeEntity owner = stationary(h, type, 2);
        owner.setYRot(0);
        return owner;
    }

    private static Zombie victim(GameTestHelper h) {
        Zombie v = stationary(h, EntityType.ZOMBIE, 4);
        v.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        v.setHealth(200);
        return v;
    }

    private static <T extends Mob> T stationary(GameTestHelper h, EntityType<T> type, int z) {
        T v = h.spawn(type, 5, 2, z);
        v.setNoAi(true);
        v.setNoGravity(true);
        return v;
    }

    private static void wall(GameTestHelper h, int z, boolean present) {
        for (int x = 3; x <= 7; x++) for (int y = 2; y <= 6; y++)
            h.setBlock(new BlockPos(x, y, z), present ? Blocks.STONE : Blocks.AIR);
    }
}
