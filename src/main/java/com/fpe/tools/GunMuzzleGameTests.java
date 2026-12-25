package com.fpe.tools;

import java.util.List;
import java.util.zip.CRC32;
import com.fpe.entity.FpeProjectile;
import com.fpe.entity.FpeUtil;
import com.fpe.entity.GunMuzzles;
import com.fpe.entity.characters.ZombieAuCharacter;
import com.fpe.entity.characters.ZombieAuCharacter.Role;
import com.fpe.registry.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("fpe") @PrefixGameTestTemplate(false)
public final class GunMuzzleGameTests {
    @GameTest(template="combat_empty")
    public static void pistolsFireFromTheirHeldSideInsteadOfChest(GameTestHelper h) {
        for (Role role : List.of(Role.SURVIVOR_GRACE, Role.SURVIVOR_LIZZY)) {
            var owner=h.spawn(ModEntities.ZOMBIE_AU.get(role).get(),5,2,3);
            owner.setNoAi(true);owner.setNoGravity(true);owner.setYRot(0);
            var target=h.spawn(EntityType.ZOMBIE,5,2,12);target.setNoAi(true);target.setNoGravity(true);
            owner.setTarget(target);h.assertTrue(owner.forceAbility("volley"),"Volley starts");
            owner.animTime=18;owner.tick();
            var shots=shots(h,owner);
            h.assertTrue(shots.size()==1,"One bullet per contact");
            h.assertTrue(Math.abs(shots.get(0).getX()-owner.getX())>.12,
                role.id+" pistol bullet must start at the held weapon, not on the chest centerline");
            for(var shot:shots)shot.discard();owner.discard();target.discard();
        }
        h.succeed();
    }
    private static List<FpeProjectile> shots(GameTestHelper h,ZombieAuCharacter owner) {
        return h.getLevel().getEntitiesOfClass(FpeProjectile.class,owner.getBoundingBox().inflate(5),
            p->p.getOwner()==owner&&p.kind()==FpeProjectile.Kind.BULLET);
    }
    @GameTest(template="combat_empty")
    public static void muzzleSamplesMatchTheCommittedNativeModels(GameTestHelper h) throws Exception {
        for(Role role:List.of(Role.SURVIVOR_GRACE,Role.SURVIVOR_LIZZY)) {
            CRC32 crc=new CRC32();
            try(var input=GunMuzzleGameTests.class.getResourceAsStream("/assets/fpe/bbmodels/"+role.id+".bbmodel")) {
                h.assertTrue(input!=null,"Native pistol model must exist");crc.update(input.readAllBytes());
            }
            h.assertTrue(String.format("%08x",crc.getValue()).equals(GunMuzzles.modelCrc(role.id)),
                "Regenerate muzzle samples after editing "+role.id);
        }
        h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void muzzleShotsRotateWithFacingAndKeepTheirCountsAndSpeed(GameTestHelper h) {
        clearFixture(h);
        for(Role role:List.of(Role.SURVIVOR_GRACE,Role.SURVIVOR_LIZZY))for(int yaw:new int[]{0,90,180,270}) {
            var owner=h.spawn(ModEntities.ZOMBIE_AU.get(role).get(),6,2,6);owner.setNoAi(true);owner.setNoGravity(true);
            var target=h.spawn(EntityType.ZOMBIE,6,2,12);target.setNoAi(true);target.setNoGravity(true);owner.setTarget(target);
            for(String ability:List.of("volley","signature")) {
                owner.cancelAbility();owner.setYRot(yaw);owner.yBodyRot=yaw;owner.forceAbility(ability);
                int[] ticks=ability.equals("volley")?new int[]{18,24,30}:new int[]{24,32};
                for(int tick:ticks) {
                    Vec3 expected=GunMuzzles.position(owner,ability,tick).orElseThrow();
                    owner.animTime=tick;owner.tick();var bullets=shots(h,owner);
                    h.assertTrue(bullets.size()==1,"Exactly one bullet at each authored contact");
                    h.assertTrue(bullets.get(0).position().distanceTo(expected)<.00001,"Bullet must originate at native muzzle for yaw "+yaw);
                    h.assertTrue(Math.abs(bullets.get(0).getDeltaMovement().length()-2.2)<.00001,"Bullet speed remains unchanged");
                    for(var bullet:bullets)bullet.discard();
                }
            }
            owner.discard();target.discard();
        }
        h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void coveredMuzzlesCannotFireThroughAThinWall(GameTestHelper h) {
        clearFixture(h);
        for(Role role:List.of(Role.SURVIVOR_GRACE,Role.SURVIVOR_LIZZY)) {
            var owner=h.spawn(ModEntities.ZOMBIE_AU.get(role).get(),5,2,3);owner.setNoAi(true);owner.setNoGravity(true);owner.setYRot(0);
            var target=h.spawn(EntityType.ZOMBIE,5,2,12);target.setNoAi(true);target.setNoGravity(true);owner.setTarget(target);
            double forward=GunMuzzles.position(owner,"volley",18).orElseThrow().z-owner.getZ();
            double paneZ=h.absolutePos(new BlockPos(5,3,6)).getZ();
            owner.setPos(owner.getX(),owner.getY(),paneZ+.77-forward);
            BlockPos pane=BlockPos.containing(owner.getX(),GunMuzzles.position(owner,"volley",18).orElseThrow().y,paneZ+.5);
            h.getLevel().setBlockAndUpdate(pane,Blocks.GLASS_PANE.defaultBlockState()
                .setValue(BlockStateProperties.EAST,true).setValue(BlockStateProperties.WEST,true));
            Vec3 muzzle=GunMuzzles.position(owner,"volley",18).orElseThrow();
            h.assertTrue(!h.getLevel().getBlockCollisions(owner,new AABB(muzzle,muzzle).inflate(.06)).iterator().hasNext(),
                "Muzzle itself is beyond the pane; test the intervening cover");
            owner.forceAbility("volley");owner.animTime=18;owner.tick();
            h.assertTrue(shots(h,owner).isEmpty(),"A clear muzzle cannot bypass cover between it and the actor");
            owner.discard();target.discard();h.getLevel().setBlockAndUpdate(pane,Blocks.AIR.defaultBlockState());
        }
        h.succeed();
    }
    @GameTest(template="combat_empty")
    public static void nonPistolThrowsRetainTheirOriginalOrigin(GameTestHelper h) {
        clearFixture(h);
        var owner=h.spawn(ModEntities.ZOMBIE_AU.get(Role.SURVIVOR_OLIVER).get(),5,2,3);owner.setNoAi(true);owner.setNoGravity(true);owner.setYRot(0);
        var target=h.spawn(EntityType.ZOMBIE,5,2,12);target.setNoAi(true);target.setNoGravity(true);owner.setTarget(target);
        Vec3 expected=FpeUtil.ahead(owner,.5,owner.getBbHeight()*.7);
        owner.forceAbility("volley");owner.animTime=18;owner.tick();
        var knives=h.getLevel().getEntitiesOfClass(FpeProjectile.class,owner.getBoundingBox().inflate(4),p->p.getOwner()==owner);
        h.assertTrue(knives.size()==1&&knives.get(0).kind()==FpeProjectile.Kind.KNIFE,"Other survivors keep their knife volley");
        h.assertTrue(knives.get(0).position().distanceTo(expected)<.00001,"Non-pistol origin remains unchanged");
        for(var knife:knives)knife.discard();owner.discard();target.discard();h.succeed();
    }
    private static void clearFixture(GameTestHelper h) {
        for(int x=2;x<=10;x++)for(int z=2;z<=13;z++)for(int y=2;y<=6;y++)h.setBlock(x,y,z,Blocks.AIR);
    }
}
