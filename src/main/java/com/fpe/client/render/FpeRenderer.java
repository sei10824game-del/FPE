package com.fpe.client.render;

import com.fpe.client.model.ModelSpec;
import com.fpe.client.model.SpecModel;
import com.fpe.client.spec.FxSpecs;
import com.fpe.entity.FpeEntity;
import com.fpe.entity.CombatFootwork;
import com.fpe.entity.MotionArts;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import org.joml.Matrix4f;

/** Renders an FpeEntity with one ModelSpec per variant (entity.getVariant()). */
public class FpeRenderer<T extends FpeEntity> extends MobRenderer<T, SpecModel<T>> {
    private final ModelSpec[] specs;
    private final SpecModel<T>[] models;

    @SuppressWarnings("unchecked")
    public FpeRenderer(EntityRendererProvider.Context ctx, ModelSpec... specs) {
        super(ctx, new SpecModel<T>(ctx.bakeLayer(specs[0].layer()), specs[0]), specs[0].shadow);
        this.specs = specs;
        this.models = new SpecModel[specs.length];
        for (int i = 0; i < specs.length; i++) models[i] = i == 0 ? model : new SpecModel<T>(ctx.bakeLayer(specs[i].layer()), specs[i]);
        addLayer(new Surface<>(this));
    }

    private int idx(T e) { return Math.min(specs.length - 1, Math.max(0, e.getVariant())); }

    private float partial;
    private final Matrix4f toWorldAxes = new Matrix4f();

    @Override
    public void render(T e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        int i = idx(e);
        this.model = models[i];
        this.partial = pt;
        this.shadowRadius = specs[i].shadow * (1 - dissolve(e, pt));
        toWorldAxes.set(ps.last().pose()).invert();
        model.motion(e).beginFrame();
        super.render(e, yaw, pt, ps, buf, light);
        if (e.isInvisible() || dissolve(e, pt) >= 1) {
            model.motion(e).breakTrails();
            return;
        }
        if (e.isAlive()) TechniqueMarks.draw(e, pt, ps, buf);
        model.motion(e).trails(e, e.tickCount + pt, pt, toWorldAxes, ps, buf, specs[i].accent());
        int tint = specs[i].accent();
        boolean trail = e.currentAbilityId().equals(MotionArts.RUSH)
                || CombatFootwork.style(e.combatStep()) == CombatFootwork.Style.VEIL;
        model.motion(e).ghosts(e, e.tickCount + pt, pt, e.isAlive() && trail, (at, power) -> {
            ps.pushPose();
            ps.translate(at[0], at[1], at[2]);
            ps.mulPose(Axis.YP.rotationDegrees(180 - at[3])); // same frame as LivingEntityRenderer
            ps.scale(-1, -1, 1);
            ps.translate(0, -1.501f, 0);
            model.renderToBuffer(ps, buf.getBuffer(RenderType.eyes(specs[i].texture())), 0xF000F0, OverlayTexture.NO_OVERLAY,
                    (tint >> 16 & 255) / 255f * power, (tint >> 8 & 255) / 255f * power, (tint & 255) / 255f * power, 1f);
            ps.popPose();
        });
    }

    /** 0 = solid, 1 = gone; the last part of the death clip burns the body away like scorched paper */
    static float dissolve(FpeEntity e, float pt) {
        if (e.deathTime == 0) return e.currentAbilityId().equals(MotionArts.FADE) ? MotionArts.faded(e.animTime + pt) : 0;
        return Mth.clamp((e.deathTime + pt - (FpeEntity.DEATH_TICKS - 17)) / 16f, 0, 1);
    }

    @Override
    protected RenderType getRenderType(T e, boolean visible, boolean ghost, boolean outline) {
        return visible && dissolve(e, partial) > 0 ? null : super.getRenderType(e, visible, ghost, outline); // drawn by Surface instead
    }

    @Override public ResourceLocation getTextureLocation(T e) { return specs[idx(e)].texture(); }
    @Override protected float getFlipDegrees(T e) { return 0f; }
    @Override protected boolean isShaking(T e) { return false; }

    /** emissive faces with a pulse, and the dissolving body */
    static final class Surface<T extends FpeEntity> extends RenderLayer<T, SpecModel<T>> {
        private final FpeRenderer<T> renderer;
        Surface(FpeRenderer<T> renderer) { super(renderer); this.renderer = renderer; }

        @Override
        public void render(PoseStack ps, MultiBufferSource buf, int light, T e, float ls, float la, float pt, float age, float hy, float hp) {
            if (e.isInvisible()) return;
            SpecModel<T> m = getParentModel();
            float gone = dissolve(e, pt);
            if (m.spec.name.equals("paperblight_claire") && e.currentAbilityId().equals("eye_ray") && e.isAlive())
                EyeBeam.focus(m, e, pt, ps, buf, renderer.toWorldAxes);
            if (gone > 0) {
                // vanilla's dragon-death pair: noise with an alpha threshold lays down depth, the decal pass paints the body on what is left
                m.renderToBuffer(ps, buf.getBuffer(RenderType.dragonExplosionAlpha(FxSpecs.NOISE)), light, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, gone);
                m.renderToBuffer(ps, buf.getBuffer(RenderType.entityDecal(m.spec.texture())), light, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f);
            }
            if (!m.spec.hasGlow()) return;
            float power = pulse(e, age, pt) * (e.deathTime > 0 ? 1 - Mth.clamp((e.deathTime + pt) / 20f, 0, 1) : 1 - gone);
            if (power > 0.02f) m.renderGlow(ps, buf.getBuffer(RenderType.eyes(m.spec.glowTexture())), power);
        }

        /** slow breathing glow; full power while attacking, a quick heartbeat below half health */
        private static float pulse(FpeEntity e, float age, float pt) {
            float rest = 0.86f + 0.09f * Mth.sin(age * 0.11f + e.getId());
            if (e.isEnraged()) { float b = Math.max(0, Mth.sin(age * 0.42f)); rest = 0.8f + 0.2f * b * b * b; }
            return e.currentAbilityId().isEmpty() ? rest : Mth.lerp(Mth.clamp((e.animTime + pt) / 5f, 0, 1), rest, 1f);
        }
    }
}
