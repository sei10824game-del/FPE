package com.fpe.tools;

import com.fpe.entity.FpeCombat;
import com.fpe.entity.FpeEntity;
import com.fpe.entity.FpeUtil;
import com.fpe.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("fpe")
@PrefixGameTestTemplate(false)
public final class MeleeCoverGameTests {
    private static FpeEntity actor(GameTestHelper h) {
        FpeEntity e=h.spawn(ModEntities.CRAZY_ONE.get(),5,2,2);
        e.setNoAi(true);
        e.setYRot(0);
        return e;
    }

    @GameTest(template="combat_empty")
    public static void cutRespectsCoverPerVictim(GameTestHelper h) {
        FpeEntity e=actor(h);
        Zombie near=h.spawn(EntityType.ZOMBIE,5,2,3);
        Zombie far=h.spawn(EntityType.ZOMBIE,5,2,5);
        for(int y=2;y<=5;y++)h.setBlock(new BlockPos(5,y,4),Blocks.STONE);
        far.invulnerableTime=7;
        float hp=far.getHealth();
        int hits=FpeCombat.cut(e,4,60,3,1,.2,40,true);
        h.assertTrue(near.getHealth()<hp && near.hasEffect(MobEffects.WITHER),"Exposed target must take cut and bleed");
        h.assertTrue(hits==1 && far.getHealth()==hp && far.invulnerableTime==7
                && !far.hasEffect(MobEffects.WITHER) && far.getDeltaMovement().lengthSqr()==0,
                "Wall must prevent damage, bleed, knockback and immunity reset");
        h.succeed();
    }

    @GameTest(template="combat_empty")
    public static void glassStopsSwingUntilRemoved(GameTestHelper h) {
        FpeEntity e=actor(h);
        Zombie v=h.spawn(EntityType.ZOMBIE,5,2,5);
        for(int y=2;y<=5;y++)h.setBlock(new BlockPos(5,y,4),Blocks.GLASS_PANE);
        float hp=v.getHealth();
        h.assertTrue(FpeUtil.hitCone(e,4,60,3,0,0)==0 && v.getHealth()==hp,"Glass must stop a swing");
        for(int y=2;y<=5;y++)h.setBlock(new BlockPos(5,y,4),Blocks.AIR);
        h.assertTrue(FpeUtil.hitCone(e,4,60,3,0,0)==1 && v.getHealth()<hp,"Open lane must allow immediate contact");
        h.succeed();
    }
}
