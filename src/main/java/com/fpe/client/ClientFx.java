package com.fpe.client;

import java.util.Map;
import java.util.WeakHashMap;

import com.fpe.FpeMod;
import com.fpe.entity.FpeEntity;
import com.fpe.entity.FpeFx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client-only impact feedback: paper scraps, landing dust, camera shake and the boss bar. */
@Mod.EventBusSubscriber(modid = FpeMod.MODID, value = Dist.CLIENT)
public final class ClientFx {
    private ClientFx() {}

    private static float shake;
    /** fall speed of the previous tick while airborne */
    private static final Map<FpeEntity, Float> FALL = new WeakHashMap<>();
    /** health share the pale "just lost" strip still shows */
    private static final Map<LerpingBossEvent, float[]> LOST = new WeakHashMap<>();

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.phase != TickEvent.Phase.END || mc.level == null || mc.isPaused()) return;
        shake *= 0.78f;
        for (Entity x : mc.level.entitiesForRendering()) {
            if (x instanceof FpeEntity f) character(mc, f);
            else if (x instanceof FpeFx fx) {
                int t = fx.tickCount;
                switch (fx.kind()) {
                    case RING_SHOCK -> { if (t == 1) shake(mc, fx.position(), 0.35f + fx.radius() * 0.05f); }
                    case RING_TRAP -> { if (t == fx.warmup()) shake(mc, fx.position(), 0.5f); }
                    case SPIKE -> { if (t == fx.warmup()) { shake(mc, fx.position(), 0.18f); dust(mc, fx, 6, 0.5); } }
                    default -> { }
                }
            }
        }
    }

    private static void character(Minecraft mc, FpeEntity f) {
        RandomSource r = f.getRandom();
        double w = f.getBbWidth(), h = f.getBbHeight();
        if (f.hurtTime == 9 && f.deathTime == 0) scraps(mc, f, 5 + (int) (h * 2), 0.16);
        if (f.deathTime == 1) scraps(mc, f, 14, 0.2);
        if (f.deathTime >= FpeEntity.DEATH_TICKS - 17) {
            scraps(mc, f, 3, 0.07);
            for (int i = 0; i < 2; i++) mc.level.addParticle(ParticleTypes.SMOKE, f.getRandomX(0.8), f.getY() + r.nextDouble() * h * 0.6, f.getRandomZ(0.8), 0, 0.05, 0);
        }
        // landing: dust ring sized by how hard and how big
        if (!f.onGround()) FALL.put(f, (float) Math.min(FALL.getOrDefault(f, 0f), f.getY() - f.yo));
        else {
            Float fall = FALL.remove(f);
            if (fall != null && fall < -0.35f) {
                dust(mc, f, (int) (10 + w * 10), w * 0.7);
                if (h > 2.2) shake(mc, f.position(), Math.min(0.9f, -fall * 0.6f));
            }
        }
    }

    private static void scraps(Minecraft mc, FpeEntity f, int n, double speed) {
        RandomSource r = f.getRandom();
        ItemParticleOption paper = new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.PAPER));
        for (int i = 0; i < n; i++) mc.level.addParticle(paper, f.getRandomX(0.6), f.getY() + f.getBbHeight() * (0.35 + r.nextDouble() * 0.5), f.getRandomZ(0.6),
                r.nextGaussian() * speed, 0.05 + r.nextDouble() * speed, r.nextGaussian() * speed);
    }

    private static void dust(Minecraft mc, Entity e, int n, double radius) {
        BlockState s = mc.level.getBlockState(e.getOnPos());
        if (s.isAir() || s.getRenderShape() == RenderShape.INVISIBLE) return;
        BlockParticleOption p = new BlockParticleOption(ParticleTypes.BLOCK, s);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n, c = Math.cos(a), d = Math.sin(a);
            mc.level.addParticle(p, e.getX() + c * radius, e.getY() + 0.1, e.getZ() + d * radius, c * 0.25, 0.12, d * 0.25);
        }
    }

    // ---------------------------------------------------------------- camera
    private static void shake(Minecraft mc, Vec3 at, float power) {
        if (mc.player == null) return;
        float near = 1 - (float) mc.player.position().distanceTo(at) / 18f;
        if (near > 0) shake = Math.min(1.2f, Math.max(shake, power * near));
    }

    /** scaled by the vanilla "Distortion Effects" accessibility slider; 0 turns it off */
    @SubscribeEvent
    public static void camera(ViewportEvent.ComputeCameraAngles e) {
        float k = shake * Minecraft.getInstance().options.screenEffectScale().get().floatValue();
        if (k < 0.01f || Minecraft.getInstance().player == null) return;
        float t = Minecraft.getInstance().player.tickCount + (float) e.getPartialTick();
        e.setPitch(e.getPitch() + Mth.sin(t * 2.9f) * k * 1.6f);
        e.setYaw(e.getYaw() + Mth.sin(t * 2.3f + 1) * k * 1.1f);
        e.setRoll(e.getRoll() + Mth.sin(t * 1.9f + 2) * k * 1.8f);
    }

    // ---------------------------------------------------------------- boss bar
    private static final int W = 182;

    /** bosses are recognised by the entity type their bar title carries, so renamed ones keep the look */
    @SubscribeEvent
    public static void boss(CustomizeGuiOverlayEvent.BossEventProgress e) {
        HoverEvent hover = e.getBossEvent().getName().getStyle().getHoverEvent();
        HoverEvent.EntityTooltipInfo who = hover == null ? null : hover.getValue(HoverEvent.Action.SHOW_ENTITY);
        if (who == null || !BuiltInRegistries.ENTITY_TYPE.getKey(who.type).getNamespace().equals(FpeMod.MODID)) return;
        e.setCanceled(true);
        e.setIncrement(21);
        GuiGraphics g = e.getGuiGraphics();
        Minecraft mc = Minecraft.getInstance();
        int x = e.getX(), y = e.getY(), rgb = switch (e.getBossEvent().getColor()) {
            case PINK -> 0xE85A9C; case BLUE -> 0x4C86E8; case RED -> 0xD8283A; case GREEN -> 0x58B848; case YELLOW -> 0xE0B030; case WHITE -> 0xD8D8E0; default -> 0x9A4AD0; };
        float hp = Mth.clamp(e.getBossEvent().getProgress(), 0, 1);
        float[] lost = LOST.computeIfAbsent(e.getBossEvent(), k -> new float[] {hp});
        lost[0] = lost[0] < hp ? hp : Math.max(hp, lost[0] - Math.max(0.0015f, (lost[0] - hp) * 0.05f) * mc.getDeltaFrameTime());
        int full = (int) (W * hp), pale = (int) (W * lost[0]);
        g.fill(x - 2, y - 2, x + W + 2, y + 8, 0xFF0C0A10);
        g.fill(x - 1, y - 1, x + W + 1, y + 7, 0xFFE6E0D0);       // paper edge
        g.fill(x, y, x + W, y + 6, 0xFF1A1620);
        g.fill(x + full, y, x + pale, y + 6, 0xFFF4ECD8);
        float beat = hp < 0.5f ? 0.88f + 0.12f * Mth.sin((mc.gui.getGuiTicks() + mc.getFrameTime()) * 0.42f) : 1;
        g.fillGradient(x, y, x + full, y + 6, tone(rgb, 1.15f * beat), tone(rgb, 0.62f * beat));
        g.fill(x, y + 1, x + full, y + 2, 0x50FFFFFF);
        for (int i = 1; i < 10; i++) g.fill(x + W * i / 10, i == 5 ? y : y + 4, x + W * i / 10 + 1, y + 6, i == 5 ? 0xC0E6E0D0 : 0x90000000); // ruler ticks, half marked
        int w = mc.font.width(e.getBossEvent().getName());
        g.drawString(mc.font, e.getBossEvent().getName(), x + W / 2 - w / 2, y - 11, 0xF4EFE2);
    }

    private static int tone(int rgb, float k) {
        return 0xFF000000 | Math.min(255, (int) ((rgb >> 16 & 255) * k)) << 16 | Math.min(255, (int) ((rgb >> 8 & 255) * k)) << 8 | Math.min(255, (int) ((rgb & 255) * k));
    }
}
