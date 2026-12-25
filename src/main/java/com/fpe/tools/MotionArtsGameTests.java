package com.fpe.tools;

import com.fpe.entity.FpeEntity;
import com.fpe.entity.FpeFx;
import com.fpe.entity.MotionArts;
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

/** The four shared attacks and the footwork, run by the real AI loop. */
@GameTestHolder("fpe")
@PrefixGameTestTemplate(false)
public final class MotionArtsGameTests {
    @GameTest(template = "combat_empty", timeoutTicks = 80)
    public static void hangingCutBurstsLate(GameTestHelper h) {
        FpeEntity e = fighter(h, ModEntities.MISS_CIRCLE.get(), 5, 2);
        Zombie v = victim(h, 5, 4);
        start(h, e, v, MotionArts.CUT);
        float[] cut = new float[1];
        h.runAfterDelay(26, () -> { cut[0] = v.getHealth(); h.assertTrue(cut[0] < v.getMaxHealth(), "Both cuts must land first"); });
        h.runAfterDelay(31, () -> h.assertTrue(v.getHealth() == cut[0], "The cut left in the air must stay harmless until it bursts"));
        h.runAfterDelay(40, () -> { h.assertTrue(v.getHealth() < cut[0], "The cut left in the air must burst"); done(h, e, v); });
    }

    @GameTest(template = "combat_empty", timeoutTicks = 80)
    public static void inkFadeReformsBehindBeforeCutting(GameTestHelper h) {
        FpeEntity e = fighter(h, ModEntities.MUTANT_ENGEL.get(), 5, 1);
        Zombie v = victim(h, 5, 5); // looks toward the attacker
        v.setYRot(180); v.setYHeadRot(180);
        start(h, e, v, MotionArts.FADE);
        h.runAfterDelay(20, () -> {
            h.assertTrue(e.getZ() > v.getZ(), "It must reform behind the victim");
            h.assertTrue(v.getHealth() == v.getMaxHealth(), "Reforming must leave time to turn round");
        });
        h.runAfterDelay(34, () -> { h.assertTrue(v.getHealth() < v.getMaxHealth(), "The cut must follow"); done(h, e, v); });
    }

    @GameTest(template = "combat_empty", timeoutTicks = 80)
    public static void afterimageRushCutsThreeTimes(GameTestHelper h) {
        FpeEntity e = fighter(h, ModEntities.RILEY.get(), 5, 1);
        Zombie v = victim(h, 5, 5);
        start(h, e, v, MotionArts.RUSH);
        float[] last = {v.getHealth()};
        for (int t : new int[] {15, 25, 37}) h.runAfterDelay(t, () -> { h.assertTrue(v.getHealth() < last[0], "Cut missed before tick " + t); last[0] = v.getHealth(); });
        h.runAfterDelay(38, () -> done(h, e, v));
    }

    @GameTest(template = "combat_empty", timeoutTicks = 90)
    public static void craterDropLeapsLandsAndSparesItself(GameTestHelper h) {
        FpeEntity e = fighter(h, ModEntities.GREEN_THAVEL.get(), 5, 1);
        Zombie v = victim(h, 5, 6);
        double floor = e.getY();
        start(h, e, v, MotionArts.DROP);
        double[] top = {floor};
        for (int t = 15; t < 30; t++) h.runAfterDelay(t, () -> top[0] = Math.max(top[0], e.getY()));
        h.runAfterDelay(24, () -> h.assertTrue(v.getHealth() == v.getMaxHealth(), "Nothing may hit before the landing"));
        h.runAfterDelay(40, () -> {
            h.assertTrue(top[0] > floor + 2, "It must really leap, rose " + (top[0] - floor));
            h.assertTrue(Math.abs(e.getY() - floor) < 0.1, "It must be back on the floor");
            h.assertTrue(v.getHealth() < v.getMaxHealth(), "The landing must hit the marked spot");
            h.assertTrue(e.getHealth() == e.getMaxHealth(), "It must not take fall damage from its own leap");
            done(h, e, v);
        });
    }

    @GameTest(template = "combat_empty", timeoutTicks = 200)
    public static void footworkCirclesInsteadOfStanding(GameTestHelper h) {
        FpeEntity e = fighter(h, ModEntities.GREEN_BLOOMIE.get(), 5, 3);
        Zombie v = victim(h, 5, 5);
        e.setTarget(v);
        double[] walked = {0, 0};
        Vec3[] was = {e.position()};
        for (int t = 1; t <= 150; t++) h.runAfterDelay(t, () -> {
            if (!e.isBusy()) walked[0] += e.position().subtract(was[0]).horizontalDistance(); // it starts in reach, so any step is footwork
            walked[1] = Math.max(walked[1], e.distanceTo(v));
            was[0] = e.position();
        });
        h.runAfterDelay(151, () -> {
            h.assertTrue(walked[0] > 1, "It must keep moving between attacks, moved " + walked[0]);
            h.assertTrue(walked[1] < 7, "It must stay in the fight, drifted to " + walked[1]);
            h.assertTrue(e.isAggressive(), "The fighting stance must be synced");
            done(h, e, v);
        });
    }

    private static void start(GameTestHelper h, FpeEntity e, Zombie v, String id) {
        e.setTarget(v);
        h.assertTrue(e.forceAbility(id), "Missing " + id);
    }

    private static void done(GameTestHelper h, FpeEntity e, Zombie v) {
        h.getLevel().getEntitiesOfClass(FpeFx.class, e.getBoundingBox().inflate(12), f -> f.getOwner() == e).forEach(FpeFx::discard);
        e.discard(); v.discard(); h.succeed();
    }

    private static FpeEntity fighter(GameTestHelper h, EntityType<? extends FpeEntity> type, int x, int z) {
        for (int i = 0; i <= 10; i++) for (int k = 0; k <= 10; k++) h.setBlock(new BlockPos(i, 1, k), Blocks.STONE);
        return h.spawn(type, x, 2, z);
    }

    private static Zombie victim(GameTestHelper h, int x, int z) {
        Zombie v = h.spawn(EntityType.ZOMBIE, x, 2, z);
        v.setNoAi(true);
        v.getAttribute(Attributes.MAX_HEALTH).setBaseValue(2000);
        v.setHealth(2000);
        return v;
    }
}
