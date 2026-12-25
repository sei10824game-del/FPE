package com.fpe.client;

import com.fpe.FpeMod;
import com.fpe.client.model.ModelSpec;
import com.fpe.client.render.FpeFxRenderer;
import com.fpe.client.render.FpeProjectileRenderer;
import com.fpe.client.render.FpeRenderer;
import com.fpe.client.spec.*;
import com.fpe.registry.ModEntities;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = FpeMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        for (ModelSpec s : Specs.all()) e.registerLayerDefinition(s.layer(), s::layerDefinition);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(ModEntities.MISS_CIRCLE.get(), c -> new FpeRenderer<>(c, MissCircleSpec.SPEC));
        e.registerEntityRenderer(ModEntities.MISS_THAVEL.get(), c -> new FpeRenderer<>(c, MissThavelSpec.SPEC));
        e.registerEntityRenderer(ModEntities.MISS_BLOOMIE.get(), c -> new FpeRenderer<>(c, MissBloomieSpec.SPEC));
        e.registerEntityRenderer(ModEntities.ALICE.get(), c -> new FpeRenderer<>(c, AliceSpec.PHASE1, AliceSpec.PHASE2));
        e.registerEntityRenderer(ModEntities.RED_CIRCLE.get(), c -> new FpeRenderer<>(c, RedCircleSpec.SPEC));
        e.registerEntityRenderer(ModEntities.DANGER_THAVEL.get(), c -> new FpeRenderer<>(c, DangerThavelSpec.SPEC));
        e.registerEntityRenderer(ModEntities.DANGER_BLOOMIE.get(), c -> new FpeRenderer<>(c, DangerBloomieSpec.SPEC));
        e.registerEntityRenderer(ModEntities.INFECTED_BLOOMIE.get(), c -> new FpeRenderer<>(c, InfectedBloomieSpec.SPEC));
        e.registerEntityRenderer(ModEntities.INFECTED_ZIP.get(), c -> new FpeRenderer<>(c, InfectedZipSpec.SPEC));
        e.registerEntityRenderer(ModEntities.DANGER_ALICE.get(), c -> new FpeRenderer<>(c, DangerAliceSpec.SPEC, DangerAliceSpec.PHASE2));
        e.registerEntityRenderer(ModEntities.CRAZY_ONE.get(), c -> new FpeRenderer<>(c, CrazyOneSpec.SPEC));
        e.registerEntityRenderer(ModEntities.WILD_WOLF.get(), c -> new FpeRenderer<>(c, WildWolfSpec.SPEC));
        e.registerEntityRenderer(ModEntities.INSANITY_CIRCLE.get(), c -> new FpeRenderer<>(c, InsanityCircleSpec.SPEC));
        e.registerEntityRenderer(ModEntities.FEN.get(), c -> new FpeRenderer<>(c, FenSpec.SPEC));
        e.registerEntityRenderer(ModEntities.AIDEN.get(), c -> new FpeRenderer<>(c, AidenSpec.SPEC));
        e.registerEntityRenderer(ModEntities.MUTANT_CLAIRE.get(), c -> new FpeRenderer<>(c, MutantClaireSpec.SPEC));
        e.registerEntityRenderer(ModEntities.MUTANT_ENGEL.get(), c -> new FpeRenderer<>(c, MutantEngelSpec.SPEC));
        e.registerEntityRenderer(ModEntities.MUTANT_BUBBLE.get(), c -> new FpeRenderer<>(c, MutantBubbleSpec.SPEC));
        e.registerEntityRenderer(ModEntities.MUTANT_LANA.get(), c -> new FpeRenderer<>(c, MutantLanaSpec.SPEC));
        e.registerEntityRenderer(ModEntities.MUTANT_ABBIE.get(), c -> new FpeRenderer<>(c, MutantAbbieSpec.SPEC));
        e.registerEntityRenderer(ModEntities.GREEN_THAVEL.get(), c -> new FpeRenderer<>(c, GreenThavelSpec.SPEC));
        e.registerEntityRenderer(ModEntities.GREEN_BLOOMIE.get(), c -> new FpeRenderer<>(c, GreenBloomieSpec.SPEC));
        e.registerEntityRenderer(ModEntities.GREEN_ALICE.get(), c -> new FpeRenderer<>(c, GreenAliceSpec.PHASE1, GreenAliceSpec.PHASE2));
        e.registerEntityRenderer(ModEntities.GREEN_CIRCLE.get(), c -> new FpeRenderer<>(c, GreenCircleSpec.SPEC));
        e.registerEntityRenderer(ModEntities.HANSEL_JUVENILE.get(), c -> new FpeRenderer<>(c, HanselJuvenileSpec.SPEC));
        e.registerEntityRenderer(ModEntities.LORD_HANSEL.get(), c -> new FpeRenderer<>(c, LordHanselSpec.MATURED, LordHanselSpec.PREMATURE, LordHanselSpec.TRUE_FORM));
        e.registerEntityRenderer(ModEntities.RILEY.get(), c -> new FpeRenderer<>(c, RileySpec.SPEC));
        e.registerEntityRenderer(ModEntities.DANIEL_BARREL.get(), c -> new FpeRenderer<>(c, DanielBarrelSpec.PHASE1, DanielBarrelSpec.PHASE2));
        e.registerEntityRenderer(ModEntities.PAPERBLIGHT.get(), c -> new FpeRenderer<>(c, PaperblightSpec.FIRST, PaperblightSpec.SECOND, PaperblightSpec.THIRD));
        e.registerEntityRenderer(ModEntities.HOST_LANA.get(), c -> new FpeRenderer<>(c, PaperblightHostsSpec.LANA));
        e.registerEntityRenderer(ModEntities.HOST_EDWARD.get(), c -> new FpeRenderer<>(c, PaperblightHostsSpec.EDWARD));
        e.registerEntityRenderer(ModEntities.HOST_OLIVER.get(), c -> new FpeRenderer<>(c, PaperblightHostsSpec.OLIVER));
        e.registerEntityRenderer(ModEntities.HOST_THAVEL.get(), c -> new FpeRenderer<>(c, PaperblightHostsSpec.THAVEL));
        e.registerEntityRenderer(ModEntities.PAPERBLIGHT_CLAIRE.get(), c -> new FpeRenderer<>(c, PaperblightHostsSpec.CLAIRE));
        ModEntities.ZOMBIE_AU.forEach((role, type) -> e.registerEntityRenderer(type.get(), c -> new FpeRenderer<>(c, ZombieAuSpec.MODELS.get(role))));
        e.registerEntityRenderer(ModEntities.HOST_ZIP.get(), c -> new FpeRenderer<>(c, PaperblightHostsSpec.ZIP));
        e.registerEntityRenderer(ModEntities.PROJECTILE.get(), FpeProjectileRenderer::new);
        e.registerEntityRenderer(ModEntities.FX.get(), FpeFxRenderer::new);
    }

    /** (re)creates all procedural textures on every resource reload */
    @SubscribeEvent
    public static void reload(RegisterClientReloadListenersEvent e) {
        e.registerReloadListener((ResourceManagerReloadListener) rm -> registerTextures());
    }

    static void registerTextures() {
        Minecraft mc = Minecraft.getInstance();
        for (ModelSpec s : Specs.all()) {
            s.bake();
            mc.getTextureManager().register(s.texture(), new DynamicTexture(image(s.pixels(), s.texW, s.texH)));
            if (s.hasGlow()) mc.getTextureManager().register(s.glowTexture(), new DynamicTexture(image(s.glowPixels(), s.texW, s.texH)));
            int glErr = com.mojang.blaze3d.platform.GlStateManager._getError();
            org.slf4j.LoggerFactory.getLogger("fpe").info("FPE texture {} {}x{} glow={} glError={}", s.name, s.texW, s.texH, s.hasGlow(), glErr);
        }
        int[] white = new int[16 * 16];
        java.util.Arrays.fill(white, 0xFFFFFFFF);
        mc.getTextureManager().register(FxSpecs.WHITE, new DynamicTexture(image(white, 16, 16)));
        mc.getTextureManager().register(FxSpecs.NOISE, new DynamicTexture(image(noise(512), 512, 512)));
    }

    /** tiling two-octave value noise in alpha, spread over 5..255 so a threshold of 0..1 removes the area evenly */
    static int[] noise(int size) {
        java.util.Random r = new java.util.Random(11);
        float[][] grid = new float[2][];
        int[] cells = {64, 256};
        for (int o = 0; o < 2; o++) { grid[o] = new float[cells[o] * cells[o]]; for (int i = 0; i < grid[o].length; i++) grid[o][i] = r.nextFloat(); }
        float[] v = new float[size * size];
        Integer[] order = new Integer[v.length];
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
            int n = cells[0]; float fx = x * n / (float) size, fy = y * n / (float) size;
            int x0 = (int) fx, y0 = (int) fy, x1 = (x0 + 1) % n, y1 = (y0 + 1) % n; fx -= x0; fy -= y0;
            float top = grid[0][y0 * n + x0] * (1 - fx) + grid[0][y0 * n + x1] * fx, low = grid[0][y1 * n + x0] * (1 - fx) + grid[0][y1 * n + x1] * fx;
            int i = y * size + x;
            v[i] = (top * (1 - fy) + low * fy) * 0.72f + grid[1][(y * cells[1] / size) * cells[1] + x * cells[1] / size] * 0.28f;
            order[i] = i;
        }
        java.util.Arrays.sort(order, (a, b) -> Float.compare(v[a], v[b]));
        int[] px = new int[v.length];
        for (int i = 0; i < order.length; i++) px[order[i]] = (5 + (int) (250L * i / order.length)) << 24 | 0x2A2126; // scorched paper: this colour shows wherever the body's own colour is not laid on top
        return px;
    }

    private static NativeImage image(int[] argb, int w, int h) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, w, h, true);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = argb[y * w + x];
            int a = c >>> 24, r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            img.setPixelRGBA(x, y, a << 24 | b << 16 | g << 8 | r);
        }
        return img;
    }
}
