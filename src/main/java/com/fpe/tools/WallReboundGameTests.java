package com.fpe.tools;

import com.fpe.entity.Ability;
import com.fpe.entity.FpeEntity;
import com.fpe.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("fpe")
@PrefixGameTestTemplate(false)
public final class WallReboundGameTests {
    @GameTest(template = "combat_empty")
    public static void reboundRequiresRearWallAndGround(GameTestHelper h) {
        FpeEntity owner = owner(h);
        Ability a = ability(owner);
        h.assertTrue(!a.cond.test(owner), "Open ground cannot enable a wall rebound");
        wall(h, 1, true);
        h.assertTrue(a.cond.test(owner), "A nearby rear wall must enable wall rebound");
        owner.setOnGround(false);
        h.assertTrue(!a.cond.test(owner), "Cannot repeatedly wall-kick while airborne");
        h.succeed();
    }

    @GameTest(template = "combat_empty")
    public static void reboundRechecksWallAndLaunchSpace(GameTestHelper h) {
        FpeEntity owner = owner(h);
        Zombie victim = victim(h, 5);
        Ability a = ability(owner);
        wall(h, 1, true);
        a.onStart.run(owner, victim, 0);
        wall(h, 1, false);
        a.onTick.run(owner, victim, 12);
        h.assertTrue(owner.getDeltaMovement().equals(Vec3.ZERO), "Removed wall must cancel the launch");
        wall(h, 1, true);
        wall(h, 3, true);
        a.onStart.run(owner, victim, 0);
        a.onTick.run(owner, victim, 12);
        h.assertTrue(owner.getDeltaMovement().equals(Vec3.ZERO), "Blocked launch space must cancel the launch");
        h.succeed();
    }

    @GameTest(template = "combat_empty")
    public static void reboundHitsEachEnemyOnlyOnce(GameTestHelper h) {
        FpeEntity owner = owner(h);
        Zombie victim = victim(h, 4);
        wall(h, 1, true);
        Ability a = ability(owner);
        a.onStart.run(owner, victim, 0);
        float before = victim.getHealth();
        a.onTick.run(owner, victim, 12);
        h.assertTrue(owner.getDeltaMovement().z > 0.5, "Kick must propel the attacker away from the rear wall");
        h.assertTrue(victim.getHealth() == before, "Launch must not damage at a distance");
        owner.move(MoverType.SELF, owner.getDeltaMovement());
        a.onTick.run(owner, victim, 14);
        float after = victim.getHealth();
        h.assertTrue(after < before, "Forward slash must damage a reached visible enemy");
        for (int t = 16; t <= 24; t += 2) {
            victim.invulnerableTime = 0;
            a.onTick.run(owner, victim, t);
        }
        h.assertTrue(victim.getHealth() == after, "Repeated contact cannot multiply damage even without vanilla iframes");
        h.succeed();
    }

    @GameTest(template = "combat_empty")
    public static void reboundProtectsAlliesAndRespectsOcclusion(GameTestHelper h) {
        FpeEntity owner = owner(h);
        Zombie victim = victim(h, 4);
        wall(h, 1, true);
        Ability a = ability(owner);
        a.onStart.run(owner, victim, 0);
        a.onTick.run(owner, victim, 12);
        owner.move(MoverType.SELF, owner.getDeltaMovement().scale(0.6));
        FpeEntity ally = h.spawn(ModEntities.MISS_THAVEL.get(), 5, 2, 4);
        ally.setNoAi(true);
        ally.setNoGravity(true);
        float friendHealth = ally.getHealth(), enemyHealth = victim.getHealth();
        wall(h, 4, true);
        a.onTick.run(owner, victim, 14);
        h.assertTrue(victim.getHealth() == enemyHealth, "A solid wall must block the travelling slash");
        h.assertTrue(ally.getHealth() == friendHealth, "A nearby allied teacher must remain unharmed");
        h.succeed();
    }

    @GameTest(template = "combat_empty", timeoutTicks = 80)
    public static void reboundUsesRealServerMovement(GameTestHelper h) {
        FpeEntity owner = owner(h);
        Zombie victim = victim(h, 8);
        wall(h, 1, true);
        for (int x = 3; x <= 7; x++) for (int z = 1; z <= 12; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        // NoAI disables vanilla travel integration, not just autonomous goals.
        // Keep it enabled here; the active rooted ability stops pathfinding.
        owner.setNoAi(false);
        owner.setNoGravity(false);
        owner.setTarget(victim);
        double start = owner.getZ();
        h.assertTrue(owner.forceAbility("wall_rebound"), "Ability must start through the real server controller");
        java.util.List<String> trace = new java.util.ArrayList<>();
        for (int tick : new int[] {3, 11, 14, 18, 25}) h.runAtTickTime(tick, () -> trace.add(tick
                + ":pos=" + owner.position() + ",ground=" + owner.onGround() + ",velocity=" + owner.getDeltaMovement()
                + ",busy=" + owner.isBusy()));
        h.runAtTickTime(26, () -> {
            h.assertTrue(owner.getZ() > start + 0.6, "Normal server physics must actually move the attacker: " + trace);
            h.assertTrue(h.getLevel().noCollision(owner, owner.getBoundingBox()), "Rebound cannot place the attacker inside blocks");
            h.succeed();
        });
    }

    private static FpeEntity owner(GameTestHelper h) {
        FpeEntity e = h.spawn(ModEntities.MISS_BLOOMIE.get(), 5, 2, 2);
        e.setNoAi(true);
        e.setNoGravity(true);
        e.setOnGround(true);
        e.setYRot(0);
        return e;
    }

    private static Zombie victim(GameTestHelper h, int z) {
        Zombie v = h.spawn(EntityType.ZOMBIE, 5, 2, z);
        v.setNoAi(true);
        v.setNoGravity(true);
        v.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        v.setHealth(200);
        return v;
    }

    private static Ability ability(FpeEntity owner) {
        return owner.abilities().stream().filter(a -> a.id.equals("wall_rebound")).findFirst().orElseThrow();
    }

    private static void wall(GameTestHelper h, int z, boolean present) {
        for (int x = 3; x <= 7; x++) for (int y = 2; y <= 6; y++)
            h.setBlock(new BlockPos(x, y, z), present ? Blocks.STONE : Blocks.AIR);
    }
}
