package com.fpe.client.model;

import com.fpe.entity.FpeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;

public class SpecModel<T extends Entity> extends EntityModel<T> {
    public final ModelPart root;
    public final ModelSpec spec;
    public final ModelParts parts;
    private float partial;
    /** contact shading takes a moment on big models, so it is baked in the background while the game loads */
    private final java.util.concurrent.CompletableFuture<Motion.Rig> pending;
    private Motion.Rig rig;
    /** the red hurt tint fades early in the death clip instead of covering all of it */
    private boolean dying;

    public SpecModel(ModelPart root, ModelSpec spec) {
        this.root = root;
        this.spec = spec;
        this.parts = new ModelParts(root, spec);
        this.pending = java.util.concurrent.CompletableFuture.supplyAsync(() -> new Motion.Rig(BoneMesh.of(spec, parts)));
    }

    @Override
    public void prepareMobModel(T e, float limbSwing, float limbAmt, float partial) { this.partial = partial; }

    @Override
    public void setupAnim(T e, float limbSwing, float limbAmt, float age, float headYaw, float headPitch) {
        parts.resetAll();
        if (spec.animator == null) return;
        AnimCtx c = new AnimCtx();
        c.entity = e; c.age = age; c.limbSwing = limbSwing; c.limbAmt = limbAmt; c.headYaw = headYaw; c.headPitch = headPitch; c.partial = partial;
        if (e instanceof FpeEntity f) {
            c.fpe = f;
            c.ability = f.currentAbilityId();
            c.dur = Math.max(1, f.currentAbilityDuration());
            c.t = f.animTime + partial;
            c.variant = f.getVariant(); c.stance = f.getStance();
            c.death = f.deathTime > 0 ? Math.min(1f, (f.deathTime + partial) / FpeEntity.DEATH_TICKS) : 0f;
        }
        if (c.fpe != null) c.limbSwing = motion(c.fpe).gait(c.fpe, c);
        spec.animator.animate(parts, c);
        if (c.fpe != null) FootworkPose.apply(parts, c);
        dying = c.death > 0.2f;
        if (c.fpe != null) motion(c.fpe).apply(c.fpe, c);
    }

    @Override
    public void renderToBuffer(PoseStack ps, VertexConsumer vc, int light, int overlay, float r, float g, float b, float a) {
        rig().mesh.draw(ps, vc, false, light, dying ? net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY : overlay, r, g, b, a);
    }

    /** only the faces that have emissive texels */
    public void renderGlow(PoseStack ps, VertexConsumer vc, float power) {
        rig().mesh.draw(ps, vc, true, 0xF000F0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, power, power, power, 1f);
    }

    private Motion.Rig rig() { if (rig == null) { rig = pending.join(); } return rig; }

    /** motion state of this entity for this model (a phase change swaps the model and starts over) */
    public Motion motion(FpeEntity e) {
        if (e.clientMotion instanceof Motion m && m.rig == rig()) return m;
        Motion m = new Motion(rig());
        e.clientMotion = m;
        return m;
    }
}
