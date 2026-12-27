package com.fpe.tools;

import com.fpe.entity.Ability;
import com.fpe.entity.CombatTechniques;
import com.fpe.entity.FpeEntity;
import com.fpe.entity.FpeFx;
import com.fpe.entity.characters.ZombieAuCharacter.Role;
import com.fpe.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("fpe")
@PrefixGameTestTemplate(false)
public final class CombatTechniquesGameTests {
    private static FpeEntity actor(GameTestHelper h, EntityType<? extends FpeEntity> type) {
        for (int x = 0; x <= 10; x++)
            for (int z = 0; z <= 10; z++) h.setBlock(new BlockPos(x,1,z), Blocks.STONE);
        FpeEntity e = h.spawn(type,5,2,2);
        e.setNoAi(true);
        e.setYRot(0);
        return e;
    }

    private static Zombie dummy(GameTestHelper h, int x, int z) {
        Zombie v = h.spawn(EntityType.HUSK,x,2,z);
        v.setNoAi(true);
        v.setBaby(false);
        for (EquipmentSlot slot : EquipmentSlot.values()) v.setItemSlot(slot, ItemStack.EMPTY);
        v.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        v.getAttribute(Attributes.ARMOR).setBaseValue(0);
        v.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        v.setHealth(200);
        v.setOnGround(true);
        return v;
    }

    private static Ability start(GameTestHelper h, FpeEntity e, LivingEntity v, String id) {
        e.setTarget(v);
        h.assertTrue(e.forceAbility(id), "Missing attack " + id);
        return e.abilities().stream().filter(a -> a.id.equals(id)).findFirst().orElseThrow();
    }

    private static void finish(GameTestHelper h, FpeEntity e, LivingEntity... victims) {
        h.getLevel().getEntitiesOfClass(FpeFx.class,e.getBoundingBox().inflate(9),fx -> fx.getOwner() == e).forEach(FpeFx::discard);
        for (var v : victims) v.discard();
        e.discard();
        h.succeed();
    }

    @GameTest(template="combat_empty")
    public static void compassLeavesInsideSafeAndThrowsAlongTangent(GameTestHelper h) {
        var e = actor(h,ModEntities.MISS_CIRCLE.get());
        var inner = dummy(h,5,3);
        var rim = dummy(h,5,6);
        var rear = dummy(h,5,0);
        var outer = dummy(h,5,7);
        var a = start(h,e,rim,CombatTechniques.RIM);
        for (int i=0; i<20; i++) a.onTick.run(e,rim,i);
        h.assertTrue(rim.getHealth()==200,"Chalk warning must not deal damage");
        a.onTick.run(e,rim,20);
        h.assertTrue(inner.getHealth()==200 && rear.getHealth()==200 && outer.getHealth()==200,"Pivot, rear or outer edge was hit");
        h.assertTrue(rim.getHealth()<200 && rim.getDeltaMovement().x<-.5,"Pencil should throw sideways");
        finish(h,e,inner,rim,rear,outer);
    }

    @GameTest(template="combat_empty")
    public static void alphabetCommitsToThreeDistinctBeats(GameTestHelper h) {
        var e = actor(h,ModEntities.MISS_THAVEL.get());
        var first = dummy(h,7,4);
        var second = dummy(h,3,4);
        var centre = dummy(h,5,5);
        var a = start(h,e,centre,CombatTechniques.BEATS);
        a.onTick.run(e,centre,11);
        h.assertTrue(first.getHealth()<200 && second.getHealth()==200 && centre.getHealth()==200,"A needs its own sector");
        a.onTick.run(e,centre,23);
        h.assertTrue(second.getHealth()<200 && centre.getHealth()==200,"B should reach the opposite sector");
        a.onTick.run(e,centre,35);
        h.assertTrue(centre.getHealth()<first.getHealth(),"C must finish down the middle");
        finish(h,e,first,second,centre);
    }

    @GameTest(template="combat_empty",timeoutTicks=60)
    public static void cleaverConnectsWithAnActualAirborneTarget(GameTestHelper h) {
        var e = actor(h,ModEntities.MISS_BLOOMIE.get());
        var v = dummy(h,5,4);
        var grounded = dummy(h,6,4);
        // NoAI skips vanilla travel, so immobilise their navigation without disabling physics.
        for (Zombie mob : new Zombie[]{v,grounded}) {
            mob.setNoAi(false);
            mob.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        }
        grounded.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        start(h,e,v,CombatTechniques.LIFT);
        float[] hp = new float[2];
        h.runAfterDelay(18, () -> {
            hp[0]=v.getHealth(); hp[1]=grounded.getHealth();
            h.assertTrue(hp[0]<200 && hp[1]<200 && v.getY()>e.getY()+.5,"Opener failed to launch; HP " + hp[0] + "/" + hp[1] + ", elevation " + (v.getY()-e.getY()));
        });
        h.runAfterDelay(28, () -> {
            h.assertTrue(v.getHealth()<hp[0],"Follow-up failed to connect");
            h.assertTrue(grounded.getHealth()==hp[1],"A grounded target took the airborne strike");
            finish(h,e,v,grounded);
        });
    }

    @GameTest(template="combat_empty")
    public static void kevinsBookCanOnlyBlockOneFrontalBlow(GameTestHelper h) {
        var e = actor(h,ModEntities.ZOMBIE_AU.get(Role.SURVIVOR_KEVIN).get());
        var front = dummy(h,5,4);
        var rear = dummy(h,5,1);
        var a = start(h,e,front,CombatTechniques.BOOK);
        e.animTime=8;
        h.assertTrue(e.hurt(rear.damageSources().mobAttack(rear),4),"A rear hit must get through");
        e.invulnerableTime=0;
        float hp=e.getHealth();
        h.assertTrue(!e.hurt(front.damageSources().mobAttack(front),5) && e.getHealth()==hp,"The book never caught the blow");
        h.assertTrue(e.hurt(front.damageSources().mobAttack(front),5),"Blocking should expire on first use");
        a.onTick.run(e,front,19);
        float boosted=200-front.getHealth();
        h.assertTrue(boosted>e.dmg(1.5f) && rear.getHealth()==200,"Riposte must be frontal and stronger");
        e.cancelAbility();
        var v = dummy(h,6,4);
        start(h,e,v,CombatTechniques.BOOK).onTick.run(e,v,19);
        h.assertTrue(v.getHealth()<200 && 200-v.getHealth()<boosted,"Stored block leaked across attempts");
        finish(h,e,v,front,rear);
    }

    @GameTest(template="combat_empty")
    public static void bookDoesNotStopEarlyLateOrEnvironmentalDamage(GameTestHelper h) {
        var e = actor(h,ModEntities.ZOMBIE_AU.get(Role.SURVIVOR_KEVIN).get());
        var v = dummy(h,5,4);
        start(h,e,v,CombatTechniques.BOOK);
        for (int tick : new int[]{5,16}) {
            e.animTime=tick;
            e.invulnerableTime=0;
            h.assertTrue(e.hurt(v.damageSources().mobAttack(v),4),"Blocked outside the window");
        }
        e.animTime=11;
        e.invulnerableTime=0;
        var arrow = h.spawn(EntityType.ARROW,5,3,4);
        h.assertTrue(e.hurt(v.damageSources().arrow(arrow,v),4),"Book intercepted an arrow");
        arrow.discard();
        e.invulnerableTime=0;
        h.assertTrue(e.hurt(e.damageSources().generic(),4),"Guard blocked environmental damage");
        finish(h,e,v);
    }

    @GameTest(template="combat_empty")
    public static void draftGathersThenReleasesWithoutMovingAllies(GameTestHelper h) {
        var e = actor(h,ModEntities.ZOMBIE_AU.get(Role.ZOMBIE_SKELL).get());
        var foe = dummy(h,5,6);
        var ally = h.spawn(ModEntities.ZOMBIE_AU.get(Role.ZOMBIE_LANA).get(),6,2,4);
        ally.setPos(e.position().add(1,0,2));
        ally.setNoAi(true);
        var a = start(h,e,foe,CombatTechniques.DRAFT);
        a.onTick.run(e,foe,10);
        h.assertTrue(foe.getDeltaMovement().z<0 && foe.getHealth()==200,"Draft must pull without damage");
        foe.setPos(e.position().add(0,0,2));
        a.onTick.run(e,foe,27);
        h.assertTrue(foe.getHealth()<200 && foe.getDeltaMovement().z>0,"Wing impact did not reverse the pull");
        h.assertTrue(ally.getDeltaMovement().equals(Vec3.ZERO) && ally.getHealth()==ally.getMaxHealth(),"Draft hit a teammate");
        finish(h,e,foe,ally);
    }

    @GameTest(template="combat_empty",timeoutTicks=60)
    public static void wingDraftCarriesAnEnemyIntoReach(GameTestHelper h) {
        var e = actor(h,ModEntities.ZOMBIE_AU.get(Role.ZOMBIE_SKELL).get());
        var foe = dummy(h,5,6);
        foe.setNoAi(false);
        foe.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        start(h,e,foe,CombatTechniques.DRAFT);
        h.runAfterDelay(24, () -> {
            double distance = foe.position().subtract(e.position()).horizontalDistance();
            h.assertTrue(distance < 3.2 && foe.getHealth() == 200, "Draft failed to gather, distance " + distance);
        });
        h.runAfterDelay(32, () -> {
            h.assertTrue(foe.getHealth() < 200, "Wing slam missed the gathered enemy");
            finish(h,e,foe);
        });
    }

    @GameTest(template="combat_empty")
    public static void zipCrossIsOneHitWithAnOpenEscapeRoute(GameTestHelper h) {
        var e=actor(h,ModEntities.HOST_ZIP.get());
        var centre=dummy(h,5,5);
        var edge=dummy(h,6,7);
        var gap=dummy(h,5,8);
        var a=start(h,e,centre,CombatTechniques.CROSS);
        for (int k=0;k<21;k++) a.onTick.run(e,centre,k);
        h.assertTrue(centre.getHealth()==200 && edge.getHealth()==200,"Crossing telegraph did damage");
        a.onTick.run(e,centre,21);
        h.assertTrue(Math.abs(200-centre.getHealth()-e.dmg(1.74f))<.01,"Cross must apply the overlap bonus exactly once");
        h.assertTrue(edge.getHealth()<200 && edge.getHealth()>centre.getHealth(),"Single diagonal should be weaker");
        h.assertTrue(gap.getHealth()==200,"Empty space between the diagonals must be safe");
        finish(h,e,centre,edge,gap);
    }

    @GameTest(template="combat_empty")
    public static void techniquesRespectWallsAndImmunity(GameTestHelper h) {
        var e=actor(h,ModEntities.HOST_ZIP.get());
        var foe=dummy(h,5,5);
        var a=start(h,e,foe,CombatTechniques.CROSS);
        for (int x=3;x<=7;x++) for(int y=2;y<=7;y++) h.setBlock(new BlockPos(x,y,4),Blocks.STONE);
        foe.invulnerableTime=7;
        a.onTick.run(e,foe,21);
        h.assertTrue(foe.getHealth()==200 && foe.invulnerableTime==7,"Cross passed through cover");
        var skell=actor(h,ModEntities.ZOMBIE_AU.get(Role.ZOMBIE_SKELL).get());
        var pull=start(h,skell,foe,CombatTechniques.DRAFT);
        pull.onTick.run(skell,foe,10);
        pull.onTick.run(skell,foe,27);
        h.assertTrue(foe.getHealth()==200 && foe.getDeltaMovement().equals(Vec3.ZERO),"Draft passed through cover");
        finish(h,skell,e,foe);
    }

    @GameTest(template="combat_empty",timeoutTicks=55)
    public static void cancellingDuringTelegraphLeavesNoDelayedDamage(GameTestHelper h) {
        var e=actor(h,ModEntities.HOST_ZIP.get());
        var foe=dummy(h,5,5);
        start(h,e,foe,CombatTechniques.CROSS);
        h.runAfterDelay(14,e::cancelAbility);
        h.runAfterDelay(27,() -> {
            h.assertTrue(foe.getHealth()==200,"Interrupted attack left an active cross");
            finish(h,e,foe);
        });
    }
}
