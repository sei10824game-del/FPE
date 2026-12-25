package com.fpe.client.render;

import java.util.EnumMap;
import java.util.Map;

import com.fpe.client.model.ModelSpec;
import com.fpe.client.model.SpecModel;
import com.fpe.client.spec.ProjectileSpecs;
import com.fpe.entity.FpeProjectile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.VertexConsumer;

public class FpeProjectileRenderer extends EntityRenderer<FpeProjectile> {
    private final Map<FpeProjectile.Kind, SpecModel<FpeProjectile>> models = new EnumMap<>(FpeProjectile.Kind.class);

    public FpeProjectileRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        for (FpeProjectile.Kind k : FpeProjectile.Kind.values()) {
            ModelSpec s = ProjectileSpecs.get(k);
            models.put(k, new SpecModel<>(ctx.bakeLayer(s.layer()), s));
        }
    }

    @Override
    public void render(FpeProjectile e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        FpeProjectile.Kind k = e.kind();
        SpecModel<FpeProjectile> m = models.get(k);
        ps.pushPose();
        ps.translate(0, e.getBbHeight() / 2, 0);
        float spin = (e.ageTicks() + pt) * k.spin;
        ps.mulPose(Axis.YP.rotationDegrees(180f - Mth.rotLerp(pt, e.yRotO, e.getYRot())));
        if (k.spin == 0f) {
            ps.mulPose(Axis.XP.rotationDegrees(-Mth.lerp(pt, e.xRotO, e.getXRot())));
        } else {
            switch (k) {
                case COMPASS, DIAMOND, SHADOW_ORB -> ps.mulPose(Axis.YP.rotationDegrees(spin));
                case ABC_BLOCK -> { ps.mulPose(Axis.XP.rotationDegrees(spin)); ps.mulPose(Axis.ZP.rotationDegrees(spin * 0.6f)); }
                default -> ps.mulPose(Axis.XP.rotationDegrees(spin));
            }
        }
        ps.scale(-1f, -1f, 1f);
        ps.translate(0, -0.0, 0); // models are authored around their own pivot (0,0,0)
        m.setupAnim(e, 0, 0, e.tickCount + pt, 0, 0);
        m.renderToBuffer(ps, buf.getBuffer(RenderType.entityCutoutNoCull(m.spec.texture())), 0xF000F0, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f);
        if (m.spec.hasGlow()) m.renderGlow(ps, buf.getBuffer(RenderType.eyes(m.spec.glowTexture())), 1f);
        ps.popPose();
        streak(e, k, pt, ps, buf, m.spec.accent());
    }

    /** light streak behind the projectile: two crossed ribbons that end where it was a moment ago */
    private static void streak(FpeProjectile e, FpeProjectile.Kind k, float pt, PoseStack ps, MultiBufferSource buf, int argb) {
        Vec3 v = new Vec3(e.getX() - e.xo, e.getY() - e.yo, e.getZ() - e.zo);
        double speed = v.length();
        if (speed < 0.08 || e.tickCount < 1) return;
        float width = switch (k) { case BULLET -> 0.045f; case PENCIL, KNIFE -> 0.06f; case ROCKET, FIREBALL, SHADOW_ORB, BLADE_WAVE -> 0.24f; default -> 0.13f; };
        double length = Math.min(speed * (k == FpeProjectile.Kind.BULLET ? 1.5 : 2.6), Math.min(4, (e.tickCount + pt) * speed));
        Vec3 dir = v.scale(1 / speed), back = dir.scale(-length), side = dir.cross(Math.abs(dir.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), up = side.cross(dir);
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
        VertexConsumer c = buf.getBuffer(RenderType.lightning());
        ps.pushPose();
        ps.translate(0, e.getBbHeight() / 2, 0);
        Matrix4f m = ps.last().pose();
        for (Vec3 axis : new Vec3[] {side, up}) for (int half = -1; half <= 1; half += 2) {
            Vec3 o = axis.scale(width * half);
            Vec3[] q = {Vec3.ZERO, o, back.add(o.scale(0.2)), back};
            int[] a = {190, 0, 0, 0};
            for (int i : new int[] {0, 1, 2, 3, 3, 2, 1, 0}) c.vertex(m, (float) q[i].x, (float) q[i].y, (float) q[i].z).color(r, g, b, a[i]).endVertex();
        }
        ps.popPose();
    }

    @Override public ResourceLocation getTextureLocation(FpeProjectile e) { return ProjectileSpecs.get(e.kind()).texture(); }
}
