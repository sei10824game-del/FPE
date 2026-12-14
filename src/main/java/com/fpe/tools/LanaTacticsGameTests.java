package com.fpe.tools;

import com.fpe.entity.characters.PaperblightHost;
import com.fpe.registry.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("fpe")
@PrefixGameTestTemplate(false)
public final class LanaTacticsGameTests {
    private static PaperblightHost lana(GameTestHelper h) {
        var actor = h.spawn(ModEntities.HOST_LANA.get(), 5, 2, 3);
        actor.setNoAi(true); actor.setNoGravity(true); actor.setYRot(0);
        return actor;
    }
    private static PaperblightHost victim(GameTestHelper h, PaperblightHost actor, double side) {
        var victim = h.spawn(ModEntities.PAPERBLIGHT_CLAIRE.get(), 5, 2, 5);
        victim.setNoAi(true); victim.setNoGravity(true);
        victim.setPos(actor.getX() + side, actor.getY(), actor.getZ() + 1.8);
        return victim;
    }
    private static void start(GameTestHelper h, PaperblightHost actor, PaperblightHost victim) {
        actor.setTarget(victim);
        h.assertTrue(actor.forceAbility("puppet_crossbite"), "Lana must expose her dedicated crossbite ability");
        actor.setYRot(0);
    }
    private static void contact(PaperblightHost actor, int tick) { actor.animTime = tick; actor.tick(); }

    @GameTest(template = "combat_empty")
    public static void lanaCrossbiteHasOffsetDirectionalSingleContacts(GameTestHelper h) {
        var actor = lana(h); var left = victim(h, actor, .9); var right = victim(h, actor, -.9);
        start(h, actor, left);
        contact(actor, 13);
        h.assertTrue(left.getHealth() == left.getMaxHealth() && right.getHealth() == right.getMaxHealth(), "Both mouths must telegraph before contact");
        contact(actor, 14);
        h.assertTrue(left.getHealth() < left.getMaxHealth() && right.getHealth() == right.getMaxHealth(), "Left mouth must contact only its own lane at tick 14");
        float first = left.getHealth(); left.invulnerableTime = 0; contact(actor, 14);
        h.assertTrue(left.getHealth() == first, "A repeated frame must not repeat the left bite");
        contact(actor, 25);
        h.assertTrue(right.getHealth() == right.getMaxHealth(), "Right mouth must retain its separate tell");
        contact(actor, 26);
        h.assertTrue(right.getHealth() < right.getMaxHealth() && left.getHealth() == first, "Right mouth must contact only its own lane at tick 26");
        float second = right.getHealth(); right.invulnerableTime = 0; contact(actor, 26);
        h.assertTrue(right.getHealth() == second, "A repeated frame must not repeat the right bite");
        h.succeed();
    }
    @GameTest(template = "combat_empty")
    public static void lanaCrossbiteCanBeDodgedAndProtectsAllies(GameTestHelper h) {
        var actor = lana(h); var target = victim(h, actor, .9);
        var ally = h.spawn(ModEntities.HOST_OLIVER.get(), 5, 2, 5); ally.setNoAi(true); ally.setNoGravity(true);
        ally.setPos(actor.getX()+.9, actor.getY(), actor.getZ()+1.8);
        start(h, actor, target);
        target.setPos(actor.getX(), actor.getY(), actor.getZ()-2);
        contact(actor,14); contact(actor,26);
        h.assertTrue(target.getHealth()==target.getMaxHealth(), "Moving behind Lana must dodge both fixed directional mouths");
        h.assertTrue(ally.getHealth()==ally.getMaxHealth(), "Puppet contact must protect allied hosts");
        h.succeed();
    }
    @GameTest(template = "combat_empty")
    public static void lanaCrossbiteStopsAtSolidCover(GameTestHelper h) {
        var actor=lana(h); var target=victim(h,actor,.9); start(h,actor,target);
        for(int x=3;x<=7;x++) for(int y=2;y<=6;y++) h.setBlock(x,y,4,Blocks.STONE);
        contact(actor,14); contact(actor,26);
        h.assertTrue(target.getHealth()==target.getMaxHealth(), "Neither mouth may bite through solid cover");
        h.assertBlockPresent(Blocks.STONE,5,3,4); h.succeed();
    }
    @GameTest(template = "combat_empty")
    public static void lanaCrossbiteCancelsWithoutDelayedRetarget(GameTestHelper h) {
        var actor=lana(h); var target=victim(h,actor,.9); var replacement=victim(h,actor,-.9);
        start(h,actor,target); actor.cancelAbility(); contact(actor,26);
        h.assertTrue(replacement.getHealth()==replacement.getMaxHealth(), "Cancellation must clear pending right bite");
        start(h,actor,target); actor.setTarget(replacement); contact(actor,26);
        h.assertTrue(target.getHealth()==target.getMaxHealth() && replacement.getHealth()==replacement.getMaxHealth(), "Target switching must cancel both pending bites");
        start(h,actor,target); target.kill(); actor.setTarget(replacement); contact(actor,26);
        h.assertTrue(replacement.getHealth()==replacement.getMaxHealth(), "Target death must never transfer the pending bite");
        h.succeed();
    }
}
