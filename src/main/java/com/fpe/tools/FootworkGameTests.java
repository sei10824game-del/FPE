package com.fpe.tools;

import com.fpe.entity.CombatFootwork;
import com.fpe.entity.CombatFootwork.Style;
import com.fpe.entity.CombatTechniques;
import com.fpe.entity.FpeEntity;
import com.fpe.entity.FpeUtil;
import com.fpe.entity.characters.ZombieAuCharacter.Role;
import com.fpe.registry.ModEffects;
import com.fpe.registry.ModEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Use real vanilla travel and the normal AI scheduler, with only the opponent immobilised. */
@GameTestHolder("fpe")
@PrefixGameTestTemplate(false)
public final class FootworkGameTests {
    private record Duel(FpeEntity actor, Mob target, Vec3 origin) {
        Style style() { return CombatFootwork.style(actor.combatStep()); }

        void finish(GameTestHelper h) {
            actor.discard();
            target.discard();
            h.succeed();
        }
    }

    private static Duel stage(GameTestHelper h, EntityType<? extends FpeEntity> type, double range) {
        for (int x = 0; x <= 10; x++)
            for (int z = 0; z <= 10; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        var actor = h.spawn(type, 5, 2, 3);
        actor.getRandom().setSeed(20261228L);
        actor.setYRot(0);
        actor.setOnGround(true);
        var target = h.spawn(EntityType.HUSK, 5, 2, 6);
        target.setPos(actor.position().add(0, 0, range));
        target.setNoAi(true);
        actor.setTarget(target);
        return new Duel(actor, target, actor.position());
    }

    @GameTest(template="combat_empty",timeoutTicks=48)
    public static void circleCarvesAnArcAndAttacksOnTime(GameTestHelper h) {
        var d = stage(h, ModEntities.MISS_CIRCLE.get(), 3.6);
        Vec3[] start = new Vec3[1];
        h.runAfterDelay(16, () -> {
            h.assertTrue(d.style() == Style.ORBIT, "No orbit in the opening");
            start[0] = d.actor.position();
        });
        h.runAfterDelay(28, () -> {
            var f = d.actor;
            h.assertTrue(!f.isBusy() && start[0].distanceTo(f.position()) > 1.65, "No lateral travel");
            h.assertTrue(Math.abs(f.distanceTo(d.target) - f.preferredDistance()) < .57, "Orbit lost its radius");
            h.assertTrue(FpeUtil.forward(f).dot(d.target.position().subtract(f.position()).normalize()) > .95,
                    "Circle turned her back on the opponent");
        });
        h.runAfterDelay(33, () -> {
            h.assertTrue(d.actor.isBusy() && d.style() == Style.NONE, "Step delayed or overlapped the first attack");
            d.finish(h);
        });
    }

    @GameTest(template="combat_empty",timeoutTicks=46)
    public static void lowCutChangesDirection(GameTestHelper h) {
        var d = stage(h, ModEntities.MISS_BLOOMIE.get(), 3.1);
        double[] first = new double[1];
        h.runAfterDelay(19, () -> {
            h.assertTrue(d.style() == Style.CUTBACK, "No opening plant");
            first[0] = d.actor.getDeltaMovement().x;
        });
        h.runAfterDelay(26, () -> {
            h.assertTrue(first[0] * d.actor.getDeltaMovement().x < -.008, "Second step did not reverse the plant");
            h.assertTrue(d.actor.onGround(), "Low cut became an airborne move");
            d.finish(h);
        });
    }

    @GameTest(template="combat_empty",timeoutTicks=48)
    public static void wingsLiftAndLandBeforeContact(GameTestHelper h) {
        var d = stage(h, ModEntities.HOST_ZIP.get(), 2.85);
        h.runAfterDelay(21, () -> {
            double lift = d.actor.getY() - d.origin.y;
            h.assertTrue(d.style() == Style.WING && lift > .1 && lift < .7, "Wing beat height " + lift);
        });
        h.runAfterDelay(30, () -> {
            h.assertTrue(d.actor.onGround() && Math.abs(d.actor.getY() - d.origin.y) < .01, "Failed to land");
            h.assertTrue(d.target.getHealth() == d.target.getMaxHealth(), "Movement dealt contact damage");
            d.finish(h);
        });
    }

    @GameTest(template="combat_empty",timeoutTicks=42)
    public static void anIncomingArrowCanBeDodged(GameTestHelper h) {
        var d = stage(h, ModEntities.ZOMBIE_AU.get(Role.SURVIVOR_RILEY).get(), 5.4);
        Arrow shot = new Arrow(h.getLevel(), d.target);
        h.runAfterDelay(5, () -> {
            shot.setPos(d.target.getX(), d.target.getY() + 1.32, d.target.getZ() - .55);
            shot.shoot(d.actor.getX() - shot.getX(), .52, d.actor.getZ() - shot.getZ(), .83f, 0);
            h.getLevel().addFreshEntity(shot);
        });
        h.runAfterDelay(10, () -> h.assertTrue(d.style() == Style.SLIP, "No reaction to a direct arrow"));
        h.runAfterDelay(15, () -> {
            h.assertTrue(Math.abs(d.actor.getX() - d.origin.x) > .9, "Failed to leave the line of fire");
            h.assertTrue(d.actor.getHealth() == d.actor.getMaxHealth(), "Arrow connected");
            shot.discard();
            d.finish(h);
        });
    }

    @GameTest(template="combat_empty",timeoutTicks=40)
    public static void passingArrowsAndAlliesDoNotTriggerSlip(GameTestHelper h) {
        var d = stage(h, ModEntities.ZOMBIE_AU.get(Role.SURVIVOR_RILEY).get(), 5.4);
        var ally = h.spawn(ModEntities.ZOMBIE_AU.get(Role.SURVIVOR_KEVIN).get(), 7, 2, 7);
        ally.setNoAi(true);
        var friendly = new Arrow(h.getLevel(), ally);
        var miss = new Arrow(h.getLevel(), d.target);
        for (Arrow a : new Arrow[]{friendly, miss}) {
            a.setPos(d.origin.x + (a == miss ? 2 : 0), d.origin.y + 1.6, d.origin.z + 5);
            a.setDeltaMovement(0, 0, -.60);
            h.getLevel().addFreshEntity(a);
        }
        h.runAfterDelay(5, () -> {
            h.assertTrue(d.style() == Style.NONE, "Dodged a friendly or non-intersecting arrow");
            friendly.discard();
            miss.discard();
            ally.discard();
            d.finish(h);
        });
    }

    @GameTest(template="combat_empty",timeoutTicks=45)
    public static void forcedMoveCancelsTheStep(GameTestHelper h) {
        var d = stage(h, ModEntities.MISS_THAVEL.get(), 2.75);
        h.runAfterDelay(20, () -> {
            h.assertTrue(d.style() == Style.FEINT, "Feint missing");
            h.assertTrue(d.actor.forceAbility(CombatTechniques.BEATS), "Could not start attack");
            h.assertTrue(d.actor.combatStep() == 0, "Stale pose on attack");
        });
        h.runAfterDelay(26, () -> {
            h.assertTrue(d.actor.isBusy() && d.style() == Style.NONE, "Footwork took over during attack");
            d.finish(h);
        });
    }

    @GameTest(template="combat_empty",timeoutTicks=45)
    public static void restraintStopsMovement(GameTestHelper h) {
        var d = stage(h, ModEntities.HOST_ZIP.get(), 2.85);
        // FpeUtil.root intentionally skips FPE mobs. Apply the effect directly as a command could.
        h.runAfterDelay(16, () -> {
            h.assertTrue(d.style() == Style.WING, "Wing step never started");
            d.actor.addEffect(new MobEffectInstance(ModEffects.ROOTED.get(), 20));
        });
        h.runAfterDelay(22, () -> {
            h.assertTrue(d.style() == Style.NONE && d.actor.onGround(),
                    "Wings ignored root " + d.style() + " height " + (d.actor.getY() - d.origin.y));
            d.finish(h);
        });
    }

    @GameTest(template="combat_empty",timeoutTicks=42)
    public static void blockedSidesLeaveNoStep(GameTestHelper h) {
        var d = stage(h, ModEntities.MISS_CIRCLE.get(), 3.6);
        for (int z = 0; z <= 10; z++) {
            for (int y = 2; y <= 6; y++) h.setBlock(new BlockPos(4, y, z), Blocks.STONE);
            for (int x = 6; x <= 9; x++) h.setBlock(new BlockPos(x, 1, z), Blocks.AIR);
        }
        h.runAfterDelay(21, () -> {
            h.assertTrue(d.actor.onGround() && d.style() == Style.NONE, "Started orbit between wall and drop");
            d.finish(h);
        });
    }

    @GameTest(template="combat_empty",timeoutTicks=42)
    public static void partnersTakeOppositeFlanks(GameTestHelper h) {
        var d = stage(h, ModEntities.MISS_CIRCLE.get(), 3.4);
        var partner = h.spawn(ModEntities.MISS_CIRCLE.get(), 6, 2, 3);
        partner.getRandom().setSeed(20261228L);
        d.actor.setPos(d.origin.add(-1, 0, 0));
        partner.setTarget(d.target);
        h.runAfterDelay(26, () -> {
            h.assertTrue(d.style() == Style.ORBIT && CombatFootwork.style(partner.combatStep()) == Style.ORBIT,
                    "Both fighters should be circling");
            h.assertTrue(d.actor.getX() < d.origin.x - 1.6 && partner.getX() > d.origin.x + 1.6,
                    "Two allies closed the same lane");
            partner.discard();
            d.finish(h);
        });
    }

    @GameTest(template="combat_empty",timeoutTicks=42)
    public static void discardedOpponentEndsStep(GameTestHelper h) {
        var d = stage(h, ModEntities.MISS_THAVEL.get(), 2.75);
        h.runAfterDelay(19, () -> {
            h.assertTrue(d.style() == Style.FEINT, "Feint missing");
            d.target.discard();
        });
        h.runAfterDelay(22, () -> {
            h.assertTrue(d.style() == Style.NONE, "Step transferred to a different target");
            d.finish(h);
        });
    }

    @GameTest(template="combat_empty",timeoutTicks=250)
    public static void repeatedRecoveriesAlternateAndKeepTheirTiming(GameTestHelper h) {
        var d = stage(h, ModEntities.MISS_CIRCLE.get(), 3.25);
        d.target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
        d.target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        d.target.setHealth(500);
        int[] previous = {0};
        // Re-enter just before the ordinary AI would pick a different attack.
        // Only the attack ID is forced. The entire recovery is run by the normal scheduler.
        for (int i = 0; i < 4; i++) {
            int at = 1 + i * 56;
            h.runAfterDelay(at, () -> {
                h.assertTrue(d.actor.forceAbility(CombatTechniques.RIM), "Could not start sweep");
                h.assertTrue(d.style() == Style.NONE, "Step persisted into a sweep");
            });
            h.runAfterDelay(at + 49, () -> {
                int side = CombatFootwork.side(d.actor.combatStep());
                h.assertTrue(d.style() == Style.ORBIT, "No step during recovery");
                h.assertTrue(side != previous[0], "Repeated the same opening on a stationary target");
                previous[0] = side;
                h.assertTrue(Math.abs(d.actor.distanceTo(d.target) - 3.2) < .7, "Distance drift across rounds");
            });
        }
        h.runAfterDelay(225, () -> d.finish(h));
    }
}
