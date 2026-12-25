package com.fpe.client.model;

import java.util.List;
import java.util.regex.Pattern;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.fpe.entity.FpeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;

/**
 * Per-entity client motion on top of the authored clips: cross-fades between clips, inertia for hair / cloth / tails, body lean, flinches
 * and swing trails. Purely cosmetic: the server never reads it, and attack timing stays on the clip's own clock.
 */
public final class Motion {
    /** hanging or springy bones; whole-head hair shells ("hair", "coat", "hair_top") are left rigid so they cannot leave the skull */
    private static final Pattern SOFT = Pattern.compile("hair_[lrbcft]\\d?|hair_back|bangs?|lock(_[lr])?|ahoge|ah\\d|sprout|ear_[lr]|tail\\d?|tail_tip|band_tail|mane_[bst]|pony2?|tuft(_[lr])?|"
            + "coat_.+|skirt_.+|dress_.+|hem_.+|cape(_.)?|cloak(_.)?|poncho_.|fringe_.|scarf|tatters|sash|tie|bow|flap_.|pendant|ornament|l[fpt]_[lr]\\d|antenna");
    private static final Pattern TIP = Pattern.compile("weapon(_l)?|knife(_[lr])?|scythe_[lr]|kama|hammer(_r)?|axe2?|crowbar|claws_[lr]|hand_[lr]|hand_\\d_[lr]|foot_[lr]|shin_[lr]|tail_tip|whip5");
    private static final int SAMPLES = 32;
    private static final float TRAIL_LIFE = 4.5f, RAD = (float) (Math.PI / 180);

    /** precomputed per model */
    static final class Rig {
        final BoneMesh mesh;
        final float[] soft, share; final Vector3f[] arm, out;
        int chest = -1, head = -1, tracked;
        Rig(BoneMesh mesh) {
            this.mesh = mesh;
            int n = mesh.bones.size();
            soft = new float[n]; share = new float[n]; arm = new Vector3f[n]; out = new Vector3f[n];
            int body = -1;
            for (int i = 0; i < n; i++) {
                BoneMesh.Bone b = mesh.bones.get(i);
                if (b.name.equals("chest")) chest = i; else if (b.name.equals("head")) head = i; else if (b.name.equals("body")) body = i;
                Vector3f r = new Vector3f(b.centre).sub(b.pivot);
                if (SOFT.matcher(b.name).matches() && r.length() > 0.4f) {
                    soft[i] = b.name.startsWith("bang") ? 0.3f : b.name.startsWith("ear") ? 0.5f : b.name.startsWith("tail") ? 0.6f : b.name.equals("pendant") ? 1.4f : 0.85f;
                    arm[i] = r.normalize();
                    out[i] = new Vector3f(b.centre.x, 0, b.centre.z);
                    if (out[i].length() < 0.5f) out[i].set(0); else out[i].normalize();
                }
            }
            for (BoneMesh.Bone b : mesh.bones) shareSwing(b, 0);
            if (chest < 0) chest = body;
            for (BoneMesh.Bone b : mesh.bones) if (TIP.matcher(b.name).matches() && b.tip.length() > 0.08f && !holdsTip(b)) b.track = tracked++;
            mesh.capture = new float[tracked * 6];
        }
        /** links of one strand add up, so each gets a share; returns the number of soft links below and including b */
        private int shareSwing(BoneMesh.Bone b, int above) {
            int i = mesh.bones.indexOf(b), below = 0;
            boolean isSoft = soft[i] != 0;
            if (above == 0 && share[i] != 0) return 0; // already reached from its parent
            for (BoneMesh.Bone k : b.kids) below = Math.max(below, shareSwing(k, above + (isSoft ? 1 : 0)));
            share[i] = 1 / (1 + 0.5f * Math.max(0, above + below + (isSoft ? 1 : 0) - 1));
            return below + (isSoft ? 1 : 0);
        }
        /** a hand holding a tracked weapon gives its trail to the weapon */
        private static boolean holdsTip(BoneMesh.Bone b) {
            for (BoneMesh.Bone k : b.kids) if (TIP.matcher(k.name).matches() || holdsTip(k)) return true;
            return false;
        }
    }

    final Rig rig;
    private final float[] snap, last, off, vel;
    private String clip;
    private float blendFrom, blendLen, time = Float.NaN, pitch, bank;
    // trails: ring buffer of world positions
    private final double[][] pts;
    private final float[][] when, power;
    private final float[] prev;
    private int head;
    private float trailTime = Float.NaN;

    Motion(Rig rig) {
        this.rig = rig;
        int n = rig.mesh.bones.size();
        snap = new float[n * 9]; last = new float[n * 9]; off = new float[n * 3]; vel = new float[n * 3];
        pts = new double[rig.tracked][SAMPLES * 6]; when = new float[rig.tracked][SAMPLES]; power = new float[rig.tracked][SAMPLES];
        prev = new float[rig.tracked * 3];
        for (float[] w : when) java.util.Arrays.fill(w, -1e6f);
    }

    /** call after the animator posed the bones */
    void apply(FpeEntity e, AnimCtx c) {
        float dt = c.age - time;
        boolean fresh = !(dt >= 0 && dt < 10); // first sight, or it was off screen for a while
        time = c.age;
        blend(c, fresh);
        if (c.death > 0) { dt = Math.min(dt, 1); }
        dynamics(e, c, fresh ? 0 : dt, fresh);
    }

    // ---------------------------------------------------------------- cross-fade
    private void blend(AnimCtx c, boolean fresh) {
        String now = c.death > 0 ? "\0death" : c.ability + "|" + c.stance;
        if (!now.equals(clip)) {
            if (clip != null && !fresh) {
                System.arraycopy(last, 0, snap, 0, last.length);
                blendFrom = c.age;
                // attacks snap in quickly so the wind-up stays readable; recoveries settle
                blendLen = c.death > 0 ? 3f : c.ability.isEmpty() ? 5f : 2.5f;
            } else blendLen = 0;
            clip = now;
        }
        float k = blendLen <= 0 ? 1 : Anim.smooth(Mth.clamp((c.age - blendFrom) / blendLen, 0, 1));
        List<BoneMesh.Bone> bones = rig.mesh.bones;
        for (int i = 0, o = 0; i < bones.size(); i++, o += 9) {
            ModelPart p = bones.get(i).part;
            if (k < 1) {
                p.xRot = turn(snap[o], p.xRot, k); p.yRot = turn(snap[o + 1], p.yRot, k); p.zRot = turn(snap[o + 2], p.zRot, k);
                p.x = Mth.lerp(k, snap[o + 3], p.x); p.y = Mth.lerp(k, snap[o + 4], p.y); p.z = Mth.lerp(k, snap[o + 5], p.z);
                p.xScale = Mth.lerp(k, snap[o + 6], p.xScale); p.yScale = Mth.lerp(k, snap[o + 7], p.yScale); p.zScale = Mth.lerp(k, snap[o + 8], p.zScale);
            }
            last[o] = p.xRot; last[o + 1] = p.yRot; last[o + 2] = p.zRot; last[o + 3] = p.x; last[o + 4] = p.y; last[o + 5] = p.z;
            last[o + 6] = p.xScale; last[o + 7] = p.yScale; last[o + 8] = p.zScale;
        }
    }

    /** shortest way round, so a finished 360 degree spin does not unwind */
    static float turn(float from, float to, float k) {
        float d = (to - from) % Mth.TWO_PI;
        if (d > Mth.PI) d -= Mth.TWO_PI; else if (d < -Mth.PI) d += Mth.TWO_PI;
        return to - d * (1 - k);
    }

    // ---------------------------------------------------------------- inertia, lean, flinch
    private void dynamics(FpeEntity e, AnimCtx c, float dt, boolean fresh) {
        float yaw = Mth.rotLerp(c.partial, e.yBodyRotO, e.yBodyRot) * RAD, sin = Mth.sin(yaw), cos = Mth.cos(yaw);
        float vx = (float) (e.getX() - e.xo), vy = (float) (e.getY() - e.yo), vz = (float) (e.getZ() - e.zo);
        float speed = Mth.sqrt(vx * vx + vy * vy + vz * vz), cap = speed > 0.8f ? 0.8f / speed : 1;
        if (speed > 6) cap = 0; // teleport
        vx *= cap; vy *= cap; vz *= cap;
        float fwd = -vx * sin + vz * cos, left = vx * cos + vz * sin;
        float omega = Mth.clamp(Mth.wrapDegrees(e.yBodyRot - e.yBodyRotO) * RAD, -0.5f, 0.5f);

        List<BoneMesh.Bone> bones = rig.mesh.bones;
        if (fresh) { java.util.Arrays.fill(off, 0); java.util.Arrays.fill(vel, 0); pitch = bank = 0; }
        int steps = Math.max(1, (int) Math.ceil(dt / 0.25f));
        float h = dt / steps, life = 1 - c.death;
        for (int i = 0, o = 0; i < bones.size(); i++, o += 3) {
            if (rig.soft[i] == 0) continue;
            BoneMesh.Bone b = bones.get(i);
            float px = b.centre.x / 16, pz = b.centre.z / 16;
            // air drag in model space (x left, y down, z back) = minus the velocity of this strand
            float tx = -(left + pz * omega), ty = vy, tz = fwd + px * omega;
            for (int s = 0; s < steps && h > 0; s++) {
                vel[o] += ((tx - off[o]) * 0.30f - vel[o] * 0.34f) * h; vel[o + 1] += ((ty - off[o + 1]) * 0.30f - vel[o + 1] * 0.34f) * h; vel[o + 2] += ((tz - off[o + 2]) * 0.30f - vel[o + 2] * 0.34f) * h;
                off[o] += vel[o] * h; off[o + 1] += vel[o + 1] * h; off[o + 2] += vel[o + 2] * h;
            }
            Vector3f d = new Vector3f(off[o], off[o + 1], off[o + 2]);
            float into = d.dot(rig.out[i]);
            if (into < 0) d.sub(new Vector3f(rig.out[i]).mul(into * 0.85f)); // do not swing through the body
            Vector3f w = new Vector3f(rig.arm[i]).cross(d).mul(1.25f * rig.soft[i] * rig.share[i] * life);
            float len = w.length(), max = 0.42f * rig.share[i];
            if (len > max) w.mul(max / len);
            ModelPart p = b.part;
            p.xRot += w.x; p.yRot += w.y; p.zRot += w.z;
        }

        float ease = 1 - (float) Math.exp(-0.3f * dt), weight = life * (c.stance == 1 ? 0 : c.ability.isEmpty() ? 1 : 0.3f);
        pitch += (Mth.clamp(fwd * 0.7f, -0.1f, 0.16f) - pitch) * ease;
        bank += (Mth.clamp(-omega * (0.25f + fwd * 2.5f), -0.14f, 0.14f) - bank) * ease;
        float flinch = 0;
        if (e.hurtTime > 0 && c.death <= 0) {
            float k = Mth.clamp((e.hurtTime - c.partial) / 10f, 0, 1);
            flinch = 6.75f * (1 - k) * k * k * (c.ability.isEmpty() ? 1 : 0.45f);
        }
        if (rig.chest >= 0) {
            ModelPart p = bones.get(rig.chest).part;
            p.xRot += pitch * weight - 0.2f * flinch;
            p.yRot += ((e.getId() + e.tickCount + e.hurtTime & 1) == 0 ? 0.13f : -0.13f) * flinch;
            p.zRot += bank * weight;
        }
        if (rig.head >= 0) {
            ModelPart p = bones.get(rig.head).part;
            p.xRot += -pitch * weight * 0.7f + 0.16f * flinch;
            p.zRot += -bank * weight * 0.6f;
        }
    }

    // ---------------------------------------------------------------- swing trails
    /** the capture buffer is shared by every entity of this model; bones that are hidden this frame must not inherit someone else's tip */
    public void beginFrame() { java.util.Arrays.fill(rig.mesh.capture, Float.NaN); }

    /** @param toWorldAxes inverse of the pose before the body rotation, i.e. view space -> offset from the entity */
    public void trails(FpeEntity e, float age, float pt, Matrix4f toWorldAxes, PoseStack ps, MultiBufferSource buf, int argb) {
        if (rig.tracked == 0) return;
        double ex = Mth.lerp(pt, e.xo, e.getX()), ey = Mth.lerp(pt, e.yo, e.getY()), ez = Mth.lerp(pt, e.zo, e.getZ());
        float dt = age - trailTime;
        boolean swinging = !e.currentAbilityId().isEmpty() && e.isAlive();
        if (!(dt >= 0 && dt < 5)) { trailTime = age; for (float[] w : when) java.util.Arrays.fill(w, -1e6f); dt = 0; swinging = false; }
        if (dt > 0.05f) {
            trailTime = age;
            head = (head + 1) % SAMPLES;
            for (int t = 0; t < rig.tracked; t++) {
                Vector3f a = toWorldAxes.transformPosition(new Vector3f(rig.mesh.capture[t * 6], rig.mesh.capture[t * 6 + 1], rig.mesh.capture[t * 6 + 2]));
                Vector3f b = toWorldAxes.transformPosition(new Vector3f(rig.mesh.capture[t * 6 + 3], rig.mesh.capture[t * 6 + 4], rig.mesh.capture[t * 6 + 5]));
                float v = new Vector3f(prev[t * 3], prev[t * 3 + 1], prev[t * 3 + 2]).distance(a) / dt; // relative to the body: dashes alone leave none
                prev[t * 3] = a.x; prev[t * 3 + 1] = a.y; prev[t * 3 + 2] = a.z;
                b.lerp(a, Math.max(0.35f, 1 - 0.55f / Math.max(0.01f, a.distance(b)))); // ribbon at most about half a block wide
                int o = head * 6;
                pts[t][o] = ex + a.x; pts[t][o + 1] = ey + a.y; pts[t][o + 2] = ez + a.z; pts[t][o + 3] = ex + b.x; pts[t][o + 4] = ey + b.y; pts[t][o + 5] = ez + b.z;
                boolean seen = !Float.isNaN(a.x);
                when[t][head] = seen ? age : -1e6f;
                power[t][head] = seen && swinging && !Float.isNaN(v) ? Anim.smooth(Mth.clamp((v - 0.28f) / 0.5f, 0, 1)) : 0;
            }
        }
        VertexConsumer vc = null;
        Matrix4f m = ps.last().pose();
        int r = argb >> 16 & 255, g = argb >> 8 & 255, bl = argb & 255;
        for (int t = 0; t < rig.tracked; t++) for (int i = 0; i < SAMPLES - 1; i++) {
            int s1 = Math.floorMod(head - i, SAMPLES), s0 = Math.floorMod(s1 - 1, SAMPLES);
            float f1 = power[t][s1] * (1 - (age - when[t][s1]) / TRAIL_LIFE), f0 = power[t][s0] * (1 - (age - when[t][s0]) / TRAIL_LIFE);
            if (age - when[t][s0] > TRAIL_LIFE) break;
            if (when[t][s1] < -1e5f) continue;
            if (f0 <= 0.01f && f1 <= 0.01f) continue;
            if (vc == null) vc = buf.getBuffer(RenderType.lightning());
            // curved between samples (Catmull-Rom), so swings stay round at low frame rates
            int sp = Math.floorMod(s0 - 1, SAMPLES), sn = i == 0 || when[t][Math.floorMod(s1 + 1, SAMPLES)] < -1e5f ? s1 : Math.floorMod(s1 + 1, SAMPLES);
            if (when[t][sp] < -1e5f) sp = s0;
            int cuts = when[t][s1] - when[t][s0] > 0.4f ? 4 : 1;
            for (int q = 0; q < cuts; q++) {
                float u0 = q / (float) cuts, u1 = (q + 1) / (float) cuts;
                int a0 = (int) (105 * Mth.clamp(Mth.lerp(u0, f0, f1), 0, 1)), a1 = (int) (105 * Mth.clamp(Mth.lerp(u1, f0, f1), 0, 1));
                double[] p = pts[t];
                float[] tip0 = at(p, sp, s0, s1, sn, 0, u0, ex, ey, ez), tip1 = at(p, sp, s0, s1, sn, 0, u1, ex, ey, ez), in0 = at(p, sp, s0, s1, sn, 3, u0, ex, ey, ez), in1 = at(p, sp, s0, s1, sn, 3, u1, ex, ey, ez);
                float[][] quad = {tip0, in0, in1, tip1};
                int[] alpha = {a0, 0, 0, a1};
                for (int k = 0; k < 4; k++) vc.vertex(m, quad[k][0], quad[k][1], quad[k][2]).color(r, g, bl, alpha[k]).endVertex();
                for (int k = 3; k >= 0; k--) vc.vertex(m, quad[k][0], quad[k][1], quad[k][2]).color(r, g, bl, alpha[k]).endVertex();
            }
        }
    }

    private static float[] at(double[] p, int a, int b, int c, int d, int o, float u, double ex, double ey, double ez) {
        double[] base = {ex, ey, ez};
        float[] r = new float[3];
        for (int j = 0; j < 3; j++) r[j] = Mth.catmullrom(u, (float) (p[a * 6 + o + j] - base[j]), (float) (p[b * 6 + o + j] - base[j]), (float) (p[c * 6 + o + j] - base[j]), (float) (p[d * 6 + o + j] - base[j]));
        return r;
    }
}
