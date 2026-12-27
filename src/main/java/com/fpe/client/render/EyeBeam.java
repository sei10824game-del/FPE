package com.fpe.client.render;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.fpe.client.model.Anim;
import com.fpe.client.model.ModelSpec;
import com.fpe.client.model.Motion;
import com.fpe.client.model.SpecModel;
import com.fpe.client.spec.FxSpecs;
import com.fpe.entity.FpeEntity;
import com.fpe.entity.FpeFx;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Two moving pupils feed a single server-aimed beam. All shading is in view space. */
final class EyeBeam {
    private EyeBeam() {}

    static void focus(SpecModel<?> model, FpeEntity actor, float pt, PoseStack ps, MultiBufferSource buf, Matrix4f inverse) {
        float t = actor.animTime + pt;
        if (t < 2 || t >= 41) return;
        ModelSpec.Part plate = model.spec.get("open_visible_eyes");
        if (plate == null) return;
        ps.pushPose();
        for (String part : model.spec.path(plate.name)) model.parts.get(part).translateAndRotate(ps);
        Matrix4f m = ps.last().pose();
        // The centres on Claire's eye panel are 28% and 74% across, 40% down.
        Vector3f a = pupil(m, plate, .28f), b = pupil(m, plate, .74f);
        ps.popPose();
        Vec3 pos = actor.getPosition(pt);
        model.motion(actor).eyes = new Motion.Eyes(world(inverse, pos, a), world(inverse, pos, b), actor.tickCount + pt);
        float charge = Anim.smooth((t - 2) / 21) * (1 - Anim.smooth((t - 35) / 6));
        float spark = charge * (.88f + .12f * Mth.sin(.83f * t));
        VertexConsumer glow = buf.getBuffer(RenderType.lightning());
        gleam(glow, a, spark);
        gleam(glow, b, spark);
    }

    private static Vector3f pupil(Matrix4f m, ModelSpec.Part plate, float u) {
        return m.transformPosition(new Vector3f(plate.ox + plate.w * u, plate.oy + plate.h * .4f, plate.oz - .05f).div(16f));
    }

    private static Vec3 world(Matrix4f inverse, Vec3 pos, Vector3f p) {
        Vector3f d = inverse.transformPosition(p, new Vector3f());
        return pos.add(d.x, d.y, d.z);
    }

    private static void gleam(VertexConsumer c, Vector3f p, float charge) {
        float size = .016f + charge * .068f;
        int intensity = (int) (225 * charge);
        for (int i = 0; i < 8; i++) {
            float a = Mth.TWO_PI * i / 8, b = Mth.TWO_PI * (i + 1) / 8;
            float inner = size * .14f, r0 = size * (i % 2 == 0 ? 1.15f : .55f), r1 = size * 1.7f - r0;
            c.vertex(p.x + inner * Mth.cos(a), p.y + inner * Mth.sin(a), p.z).color(250, 225, 255, intensity).endVertex();
            c.vertex(p.x + r0 * Mth.cos(a), p.y + r0 * Mth.sin(a), p.z).color(165, 72, 255, 0).endVertex();
            c.vertex(p.x + r1 * Mth.cos(b), p.y + r1 * Mth.sin(b), p.z).color(165, 72, 255, 0).endVertex();
            c.vertex(p.x + inner * Mth.cos(b), p.y + inner * Mth.sin(b), p.z).color(250, 225, 255, intensity).endVertex();
        }
    }

    static void render(FpeFx beam, PoseStack ps, MultiBufferSource buf, float pt) {
        float length = beam.param();
        if (!(length > .001f)) return;
        Matrix4f m = ps.last().pose();
        float phase = Mth.clamp((beam.tickCount + pt) / Math.max(1, beam.life()), 0, 1);
        float radius = Math.max(.025f, beam.radius()) * (.76f - .15f * Anim.smooth(phase));
        Vec3 axis = Vec3.directionFromRotation(beam.getXRot(), beam.getYRot());
        Vector3f end = view(m, axis.scale(length));
        Vector3f start = m.getTranslation(new Vector3f());
        int tint = beam.color();
        VertexConsumer c = buf.getBuffer(RenderType.entityTranslucentEmissive(FxSpecs.WHITE));
        Vector3f focus = null;
        if (beam.level().getEntity(beam.emitterId()) instanceof FpeEntity owner && owner.clientMotion instanceof Motion motion) {
            Motion.Eyes eyes = motion.eyes;
            Vec3 origin = beam.getPosition(pt);
            if (eyes != null && Math.abs(owner.tickCount + pt - eyes.age()) < 2 && length > .45f
                    && eyes.left().distanceToSqr(origin) < .36 && eyes.right().distanceToSqr(origin) < .36) {
                // Never extend the join beyond the server's first block intersection.
                float join = Math.min(length, .84f);
                focus = view(m, axis.scale(join));
                float initial = radius * .42f;
                strand(c, view(m, eyes.left().subtract(origin)), focus, .022f, initial, tint);
                strand(c, view(m, eyes.right().subtract(origin)), focus, .022f, initial, tint);
                start = view(m, axis.scale(Math.min(length, join + .52f)));
                strand(c, focus, start, initial, radius, tint);
            }
        }
        strand(c, start, end, radius, radius, tint);
        // A blade viewed along its own axis is edge-on. Keep the point of convergence visible.
        if (focus != null && focus.z < 0) gleam(buf.getBuffer(RenderType.lightning()), focus, .95f);
    }

    private static Vector3f view(Matrix4f m, Vec3 v) {
        return m.transformPosition(new Vector3f((float) v.x, (float) v.y, (float) v.z));
    }

    // A single camera-facing cross section keeps the core legible at oblique angles
    // without adding the brightness of four overlapping walls.
    private static void strand(VertexConsumer c, Vector3f a, Vector3f b, float wa, float wb, int tint) {
        if (a.distanceSquared(b) < 1e-8f) return;
        Vector3f side = new Vector3f(a).cross(b);
        if (side.lengthSquared() < 1e-10f) side.set(1, 0, 0);
        else side.normalize();
        for (int sign = -1; sign <= 1; sign += 2) {
            band(c, a, b, side, wa, wb, 0, .28f * sign, 0xFFFFFFFF, tint);
            band(c, a, b, side, wa, wb, .28f * sign, .78f * sign, tint, 0xDB9C53ED);
            band(c, a, b, side, wa, wb, .78f * sign, 1.52f * sign, 0xAD883AF4, 0x00883AF4);
        }
    }

    private static void band(VertexConsumer c, Vector3f a, Vector3f b, Vector3f side, float wa, float wb,
                             float inner, float outer, int ca, int cb) {
        point(c, a, side, wa * inner, ca);
        point(c, a, side, wa * outer, cb);
        point(c, b, side, wb * outer, cb);
        point(c, b, side, wb * inner, ca);
    }

    private static void point(VertexConsumer c, Vector3f p, Vector3f side, float d, int color) {
        c.vertex(p.x + d * side.x, p.y + d * side.y, p.z + d * side.z)
                .color(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24)
                .uv(.5f, .5f).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(0, 1, 0).endVertex();
    }
}
