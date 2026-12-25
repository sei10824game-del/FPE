package com.fpe.client.render;

import com.fpe.client.model.Anim;
import com.fpe.client.model.SpecModel;
import com.fpe.client.spec.FxSpecs;
import com.fpe.entity.FpeFx;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

public class FpeFxRenderer extends EntityRenderer<FpeFx> {
    private final SpecModel<FpeFx> spike, tentacle;

    public FpeFxRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        spike = new SpecModel<>(ctx.bakeLayer(FxSpecs.SPIKE.layer()), FxSpecs.SPIKE);
        tentacle = new SpecModel<>(ctx.bakeLayer(FxSpecs.TENTACLE.layer()), FxSpecs.TENTACLE);
    }

    @Override
    public void render(FpeFx e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        float age = e.tickCount + pt;
        int warm = e.warmup();
        switch (e.kind()) {
            case SPIKE -> {
                telegraph(e, ps, buf, age, warm, 1.2f);
                float up = Anim.easeOut((age - warm) / 3f);
                float down = 1f - Anim.easeIn((age - (e.life() - 8)) / 8f);
                float h = e.param() > 0 ? e.param() : 1f;
                if (age >= warm) model(spike, e, ps, buf, 1f + (h - 1f) * 0.4f, up * down * h, light, age);
            }
            case TENTACLE -> {
                telegraph(e, ps, buf, age, warm, 1.5f);
                float up = Anim.easeOut((age - warm) / 6f);
                float down = 1f - Anim.easeIn((age - (e.life() - 10)) / 10f);
                float h = e.param() > 0 ? e.param() : 1f;
                if (age >= warm) model(tentacle, e, ps, buf, h, up * down * h, light, age);
            }
            case RING_TRAP -> ring(e, ps, buf, age);
            case RING_SHOCK -> shock(e, ps, buf, age);
            case ARC -> arc(e, ps, buf, age, pt);
            case BEAM -> beam(e, ps, buf, age);
            case RIFT -> rift(e, ps, buf, age);
        }
    }

    private void model(SpecModel<FpeFx> m, FpeFx e, PoseStack ps, MultiBufferSource buf, float sxz, float sy, int light, float age) {
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(180f - e.getYRot()));
        ps.scale(-sxz, -Math.max(0.001f, sy), sxz);
        ps.translate(0, -1.501, 0);
        m.setupAnim(e, 0, 0, age, 0, 0);
        m.renderToBuffer(ps, buf.getBuffer(RenderType.entityCutoutNoCull(m.spec.texture())), light, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f);
        if (m.spec.hasGlow()) m.renderGlow(ps, buf.getBuffer(RenderType.eyes(m.spec.glowTexture())), 1f);
        ps.popPose();
    }

    // ---------------------------------------------------------------- flat geometry helpers
    private static VertexConsumer vc(MultiBufferSource buf) { return buf.getBuffer(RenderType.entityTranslucentEmissive(FxSpecs.WHITE)); }

    private static void quad(PoseStack ps, VertexConsumer c, float x1, float z1, float x2, float z2, float x3, float z3, float x4, float z4, float y, int argb) {
        Matrix4f m = ps.last().pose(); Matrix3f n = ps.last().normal();
        int a = argb >>> 24, r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
        float[][] p = {{x1, z1}, {x2, z2}, {x3, z3}, {x4, z4}};
        for (float[] v : p) c.vertex(m, v[0], y, v[1]).color(r, g, b, a).uv(0.5f, 0.5f).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(n, 0, 1, 0).endVertex();
        for (int i = 3; i >= 0; i--) { float[] v = p[i]; c.vertex(m, v[0], y, v[1]).color(r, g, b, a).uv(0.5f, 0.5f).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(n, 0, -1, 0).endVertex(); }
    }

    /** annular sector between radii r0..r1 from angle a0..a1 (radians, math angles in XZ plane) */
    private static void sector(PoseStack ps, VertexConsumer c, float r0, float r1, float a0, float a1, float y, int argb, int segs) {
        for (int i = 0; i < segs; i++) {
            float s = Mth.lerp(i / (float) segs, a0, a1), t = Mth.lerp((i + 1) / (float) segs, a0, a1);
            quad(ps, c, r0 * Mth.cos(s), r0 * Mth.sin(s), r1 * Mth.cos(s), r1 * Mth.sin(s), r1 * Mth.cos(t), r1 * Mth.sin(t), r0 * Mth.cos(t), r0 * Mth.sin(t), y, argb);
        }
    }

    private static int alpha(int argb, float a) { return ((int) Mth.clamp((argb >>> 24) * a, 0, 255) << 24) | (argb & 0xFFFFFF); }

    private static VertexConsumer add(MultiBufferSource buf) { return buf.getBuffer(RenderType.lightning()); }

    /** additive (light-only) quad with a colour per corner, visible from both sides */
    private static void glowQuad(PoseStack ps, VertexConsumer c, float[] a, float[] b, float[] d, float[] e, int ca, int cb, int cd, int ce) {
        Matrix4f m = ps.last().pose();
        float[][] p = {a, b, d, e}; int[] col = {ca, cb, cd, ce};
        for (int i : new int[] {0, 1, 2, 3, 3, 2, 1, 0}) c.vertex(m, p[i][0], p[i][1], p[i][2]).color(col[i] >> 16 & 255, col[i] >> 8 & 255, col[i] & 255, col[i] >>> 24).endVertex();
    }

    private static float[] polar(float r, float a, float y) { return new float[] {r * Mth.cos(a), y, r * Mth.sin(a)}; }

    /** additive ring whose colour runs from the inner to the outer edge */
    private static void glowRing(PoseStack ps, VertexConsumer c, float r0, float r1, float y0, float y1, int in, int out, int segs) {
        for (int i = 0; i < segs; i++) {
            float s = Mth.TWO_PI * i / segs, t = Mth.TWO_PI * (i + 1) / segs;
            glowQuad(ps, c, polar(r0, s, y0), polar(r1, s, y1), polar(r1, t, y1), polar(r0, t, y0), in, out, out, in);
        }
    }

    /** dark colours vanish in additive light, so effects tinted almost black keep a readable violet rim */
    private static int light(int argb) {
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255, m = Math.max(r, Math.max(g, b));
        if (m < 40) return 0xFF6A3C8C;
        float k = Math.max(1, 190f / m);
        return 0xFF000000 | Math.min(255, (int) (r * k)) << 16 | Math.min(255, (int) (g * k)) << 8 | Math.min(255, (int) (b * k));
    }

    private void telegraph(FpeFx e, PoseStack ps, MultiBufferSource buf, float age, int warm, float r) {
        if (age >= warm) return;
        float k = Mth.clamp(age / Math.max(1, warm), 0, 1);
        VertexConsumer c = vc(buf);
        sector(ps, c, 0f, r * (0.4f + 0.6f * k), 0, Mth.TWO_PI, 0.03f, 0x60000000 | 0x300010, 24);
        sector(ps, c, r * 0.93f, r, 0, Mth.TWO_PI, 0.04f, alpha(0xFFC01830, 0.6f + 0.4f * Mth.sin(age * 0.8f)), 28);
        // a second ring closes in and meets the rim exactly when the attack erupts
        float close = r * (1 + 1.1f * (1 - k));
        glowRing(ps, add(buf), close, close + 0.16f, 0.05f, 0.05f, alpha(0xFFFF4050, 0.75f * k), 0x00FF4050, 28);
    }

    private void ring(FpeFx e, PoseStack ps, MultiBufferSource buf, float age) {
        float R = e.radius();
        int warm = e.warmup();
        int col = e.color(), lit = light(col);
        VertexConsumer c = vc(buf);
        float draw = Mth.clamp(age / Math.max(1f, warm * 0.6f), 0, 1); // compass draws the circle
        float end = Mth.TWO_PI * draw;
        float fade = age > warm ? 1f - Mth.clamp((age - warm) / Math.max(1f, e.life() - warm), 0, 1) : 1f;
        float pulse = age < warm ? 0.55f + 0.45f * Mth.sin(age * 0.9f) : 1f;
        sector(ps, c, R - 0.2f, R, -Mth.HALF_PI, -Mth.HALF_PI + end, 0.05f, alpha(col, fade * pulse), Math.max(2, (int) (draw * 64)));
        if (age < warm) {
            sector(ps, c, 0, R - 0.2f, 0, Mth.TWO_PI, 0.03f, alpha(col, 0.12f + 0.1f * pulse), 32);
            if (draw >= 1f) for (int i = 0; i < 4; i++) { float a = i * Mth.HALF_PI + age * 0.05f; sector(ps, c, 0.2f, R - 0.3f, a - 0.02f, a + 0.02f, 0.045f, alpha(col, 0.4f * pulse), 1); }
            VertexConsumer g = add(buf);
            if (draw < 1f) { // bright point where the line is being drawn
                float a = -Mth.HALF_PI + end;
                glowQuad(ps, g, polar(R - 0.35f, a - 0.35f / R, 0.07f), polar(R + 0.15f, a - 0.35f / R, 0.07f), polar(R + 0.15f, a, 0.07f), polar(R - 0.35f, a, 0.07f), alpha(lit, 0), alpha(lit, 0), 0xFFFFFFFF, 0xFFFFFFFF);
            } else glowRing(ps, g, R, R, 0.03f, 0.45f + 0.15f * pulse, alpha(lit, 0.4f * pulse), alpha(lit, 0), 48);
        } else {
            float f = Mth.clamp(1f - (age - warm) / 7f, 0, 1);
            if (f > 0) {
                VertexConsumer g = add(buf);
                glowRing(ps, g, 0, R, 0.06f, 0.06f, alpha(0xFFFFFFFF, f * f * 0.35f), alpha(lit, f * 0.9f), 48);
                glowRing(ps, g, R * 0.98f, R * (1.02f - 0.1f * f), 0.05f, 2.4f * (1 - f * f * 0.6f), alpha(lit, f), alpha(lit, 0), 48);
            }
        }
    }

    private void shock(FpeFx e, PoseStack ps, MultiBufferSource buf, float age) {
        float R = e.radius();
        float cur = R * Mth.clamp(age / Math.max(1, e.life() - 4), 0, 1);
        float fade = 1f - Mth.clamp(age / (float) e.life(), 0, 1) * 0.8f;
        int lit = light(e.color());
        sector(ps, vc(buf), Math.max(0, cur - 0.35f), cur, 0, Mth.TWO_PI, 0.06f, alpha(e.color(), fade), 48);
        VertexConsumer g = add(buf);
        glowRing(ps, g, Math.max(0, cur - 2.2f), cur, 0.05f, 0.07f, alpha(lit, 0), alpha(lit, fade * 0.7f), 48);
        glowRing(ps, g, cur, Math.min(R, cur + 0.12f), 0.06f, 0.95f * fade, alpha(lit, fade * 0.75f), alpha(lit, 0), 48); // rolling crest
    }

    /** slash crescent: entity yaw = centre direction, radius = outer radius, param = sweep in degrees */
    private void arc(FpeFx e, PoseStack ps, MultiBufferSource buf, float age, float pt) {
        float life = Math.max(1, e.life());
        float k = Mth.clamp(age / life, 0, 1);
        float sweep = Mth.DEG_TO_RAD * (e.param() <= 0 ? 160f : e.param());
        float R = e.radius();
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-Mth.lerp(pt, e.yRotO, e.getYRot())));
        ps.mulPose(Axis.XP.rotationDegrees(Mth.lerp(pt, e.xRotO, e.getXRot()))); // tilt
        float head = Anim.easeOut(k * 2.2f);             // the leading edge sweeps fast
        float tail = Anim.easeIn(Mth.clamp((k - 0.15f) * 1.4f, 0, 1));
        float a0 = Mth.HALF_PI - sweep / 2 + sweep * tail, a1 = Mth.HALF_PI - sweep / 2 + sweep * head;
        float fade = 1f - Anim.easeIn(k);
        if (a1 > a0) {
            int n = 22, lit = light(e.color());
            VertexConsumer c = vc(buf);
            for (int pass = 0; pass < 2; pass++) {
                if (pass == 1) c = add(buf);
                for (int i = 0; i < n; i++) {
                    float u = i / (float) n, v = (i + 1) / (float) n, s = Mth.lerp(u, a0, a1), t = Mth.lerp(v, a0, a1);
                    // blade shape: hair-thin at the tail, widest just behind the leading edge
                    float wu = R * 0.42f * width(u), wv = R * 0.42f * width(v);
                    if (pass == 0) quad(ps, c, (R - wu) * Mth.cos(s), (R - wu) * Mth.sin(s), R * Mth.cos(s), R * Mth.sin(s), R * Mth.cos(t), R * Mth.sin(t), (R - wv) * Mth.cos(t), (R - wv) * Mth.sin(t), 0f, alpha(e.color(), fade * 0.55f * v));
                    else {
                        glowQuad(ps, c, polar(R - wu, s, 0.01f), polar(R, s, 0.01f), polar(R, t, 0.01f), polar(R - wv, t, 0.01f), alpha(lit, 0), alpha(lit, fade * u), alpha(lit, fade * v), alpha(lit, 0));
                        glowQuad(ps, c, polar(R - wu * 0.22f, s, 0.02f), polar(R * 1.03f, s, 0.02f), polar(R * 1.03f, t, 0.02f), polar(R - wv * 0.22f, t, 0.02f), alpha(0xFFFFFFFF, fade * u * 0.5f), alpha(0xFFFFFFFF, 0), alpha(0xFFFFFFFF, 0), alpha(0xFFFFFFFF, fade * v * 0.5f));
                    }
                }
            }
        }
        ps.popPose();
    }

    /** a cut left hanging in the air: a thin shivering line that tightens, then bursts open */
    private void rift(FpeFx e, PoseStack ps, MultiBufferSource buf, float age) {
        float warm = e.warmup(), open = Mth.clamp((age - warm) / Math.max(1, e.life() - warm), 0, 1), near = Mth.clamp(age / warm, 0, 1);
        boolean burst = age >= warm;
        float half = e.radius() * (burst ? 0.85f + 0.25f * Anim.easeOut(open) : 0.8f);
        float thick = burst ? 0.26f * (1 - open) : 0.035f + 0.04f * near * near + 0.012f * Mth.sin(age * 2.3f);
        float power = burst ? 0.5f * (1 - Anim.easeIn(open)) : 0.3f + 0.35f * near * near;
        int lit = light(e.color());
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-e.getYRot()));
        ps.mulPose(Axis.ZP.rotationDegrees(-e.param()));
        VertexConsumer c = add(buf);
        int n = 14;
        for (int plane = 0; plane < 2; plane++) { // two crossed sheets, so it reads from every side
            for (int i = 0; i < n; i++) {
                float u = i / (float) n * 2 - 1, v = (i + 1) / (float) n * 2 - 1, wu = thick * (1 - u * u), wv = thick * (1 - v * v);
                for (int s = -1; s <= 1; s += 2) {
                    glowQuad(ps, c, sheet(plane, u * half, 0, u), sheet(plane, u * half, s * wu * 2.2f, u), sheet(plane, v * half, s * wv * 2.2f, v), sheet(plane, v * half, 0, v),
                            alpha(lit, power), alpha(lit, 0), alpha(lit, 0), alpha(lit, power));
                    glowQuad(ps, c, sheet(plane, u * half, 0, u), sheet(plane, u * half, s * wu, u), sheet(plane, v * half, s * wv, v), sheet(plane, v * half, 0, v),
                            alpha(0xFFFFFFFF, power), alpha(0xFFFFFFFF, 0), alpha(0xFFFFFFFF, 0), alpha(0xFFFFFFFF, power));
                }
            }
        }
        ps.popPose();
    }

    /** the line bows away from whoever cut it */
    private static float[] sheet(int plane, float along, float off, float u) {
        float bow = 0.55f * (1 - u * u);
        return plane == 0 ? new float[] {along, off, bow} : new float[] {along, 0, bow + off};
    }

    private static float width(float u) { return u < 0.8f ? (float) Math.pow(u / 0.8f, 0.7) : 1 - (u - 0.8f) * 2.5f; }

    private void beam(FpeFx e, PoseStack ps, MultiBufferSource buf, float age) {
        float length = Math.max(0, e.param());
        float radius = Math.max(.025f, e.radius());
        float fade = 1 - Mth.clamp(age / Math.max(1, e.life()), 0, 1) * .5f;
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-e.getYRot()));
        ps.mulPose(Axis.XP.rotationDegrees(e.getXRot()));
        beamTube(ps, vc(buf), length, radius * (.9f + .1f * Mth.sin(age * 2.6f)), alpha(e.color(), fade * .8f));
        beamTube(ps, vc(buf), length, radius * .35f, alpha(0xFFFFFFFF, fade));
        VertexConsumer g = add(buf);
        int lit = light(e.color()), halo = alpha(lit, fade * .55f), none = alpha(lit, 0);
        for (int i = 0; i < 4; i++) { // soft halo: four blades around the axis, fading outward
            float a = i * Mth.HALF_PI + Mth.PI / 4, x = Mth.cos(a) * radius * 2.6f, y = Mth.sin(a) * radius * 2.6f;
            glowQuad(ps, g, new float[] {0, 0, 0}, new float[] {x, y, 0}, new float[] {x, y, length}, new float[] {0, 0, length}, halo, none, none, halo);
        }
        ps.popPose();
    }

    private static void beamTube(PoseStack ps, VertexConsumer c, float length, float radius, int color) {
        float[][] corners = {{-radius, -radius}, {radius, -radius}, {radius, radius}, {-radius, radius}};
        Matrix4f pose = ps.last().pose();
        Matrix3f normal = ps.last().normal();
        for (int side = 0; side < 4; side++) {
            float[] a = corners[side], b = corners[(side + 1) % 4];
            float[][] points = {{a[0], a[1], 0}, {b[0], b[1], 0}, {b[0], b[1], length}, {a[0], a[1], length}};
            for (int i : new int[] {0, 1, 2, 3, 3, 2, 1, 0}) {
                float[] p = points[i];
                c.vertex(pose, p[0], p[1], p[2]).color(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24)
                        .uv(.5f, .5f).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(normal, 0, 1, 0).endVertex();
            }
        }
        for (float z : new float[] {0, length}) {
            for (int i : new int[] {0, 1, 2, 3, 3, 2, 1, 0}) {
                float[] p = corners[i];
                c.vertex(pose, p[0], p[1], z).color(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24)
                        .uv(.5f, .5f).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(normal, 0, 0, 1).endVertex();
            }
        }
    }

    @Override public ResourceLocation getTextureLocation(FpeFx e) { return FxSpecs.WHITE; }
}
