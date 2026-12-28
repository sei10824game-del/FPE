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
import net.minecraft.world.phys.Vec3;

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
        /** root, then thigh / shin / foot of each side; without knees (-1) the stance is skipped */
        final int[] legs = {-1, -1, -1, -1, -1, -1, -1};
        float upper, lower;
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
            for (int i = 0; i < n; i++) switch (mesh.bones.get(i).name) {
                case "root" -> legs[0] = i;
                case "leg_r", "thigh_r" -> legs[1] = i; case "shin_r" -> legs[2] = i; case "foot_r" -> legs[3] = i;
                case "leg_l", "thigh_l" -> legs[4] = i; case "shin_l" -> legs[5] = i; case "foot_l" -> legs[6] = i;
                default -> { }
            }
            // Some rigs retain empty knee sockets below a robe or a single rigid leg.
            // A procedural crouch would lower the entire model through the ground.
            if (legs[0] >= 0 && legs[1] >= 0 && legs[2] >= 0 && legs[4] >= 0 && legs[5] >= 0
                    && mesh.bones.get(legs[2]).tip.lengthSquared() > 0 && mesh.bones.get(legs[5]).tip.lengthSquared() > 0) {
                float hip = mesh.bones.get(legs[1]).pivot.y, knee = mesh.bones.get(legs[2]).pivot.y;
                if (knee - hip > 1 && 24 - knee > 1) { upper = knee - hip; lower = 24 - knee; }
                for (int f = 3; f <= 6; f += 3) if (legs[f] >= 0 && !mesh.bones.get(legs[f - 1]).kids.contains(mesh.bones.get(legs[f]))) legs[f] = -1;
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
    /** World-space positions from the animated face. A late effect can also use last frame's pose. */
    public record Eyes(Vec3 left, Vec3 right, float age) {}
    public Eyes eyes;
    private final float[] snap, last, off, vel;
    private String clip;
    private float blendFrom, blendLen, time = Float.NaN, pitch, bank;
    // footwork
    private float phase, lastLimb = Float.NaN, hip, ready, tuck, squat, squatVel, fall, lean;
    // afterimages: position, yaw, time and pose of the last few dash frames
    private static final int GHOSTS = 6;
    private static final float GHOST_LIFE = 9f;
    private final double[][] ghostAt = new double[GHOSTS][3];
    private final float[] ghostYaw = new float[GHOSTS], ghostTime = new float[GHOSTS];
    private final float[][] ghostPose = new float[GHOSTS][];
    private float[] livePose;
    private int ghost;
    // trails: ring buffer of world positions
    private final double[][] pts;
    private final float[][] when, power;
    private final float[] prev;
    private int head;
    private float trailTime = Float.NaN;
    private double trailX, trailY, trailZ;
    private final Vector3f tip = new Vector3f(), base = new Vector3f();
    private final float[] ribbon = new float[12];

    Motion(Rig rig) {
        this.rig = rig;
        int n = rig.mesh.bones.size();
        snap = new float[n * 9]; last = new float[n * 9]; off = new float[n * 3]; vel = new float[n * 3];
        pts = new double[rig.tracked][SAMPLES * 6]; when = new float[rig.tracked][SAMPLES]; power = new float[rig.tracked][SAMPLES];
        prev = new float[rig.tracked * 3];
        for (float[] w : when) java.util.Arrays.fill(w, -1e6f);
        java.util.Arrays.fill(ghostTime, -1e6f);
    }

    /** walk phase that runs backwards while backing off; also finds which way the legs have to point */
    float gait(FpeEntity e, AnimCtx c) {
        float step = c.limbSwing - lastLimb, dt = Mth.clamp(c.age - time, 0, 2);
        lastLimb = c.limbSwing;
        if (!(Math.abs(step) < 4)) { phase = c.limbSwing; step = 0; hip = 0; }
        float yaw = Mth.rotLerp(c.partial, e.yBodyRotO, e.yBodyRot) * RAD, sin = Mth.sin(yaw), cos = Mth.cos(yaw);
        float vx = (float) (e.getX() - e.xo), vz = (float) (e.getZ() - e.zo), aim = 0;
        if (vx * vx + vz * vz > 4e-4f) {
            aim = (float) Mth.atan2(vx * cos + vz * sin, -vx * sin + vz * cos); // 0 = ahead, + = to its left
            if (Math.abs(aim) > 1.9f) { aim -= Math.copySign(Mth.PI, aim); step = -step; }
        }
        hip += (Mth.clamp(aim, -1.2f, 1.2f) * 0.75f - hip) * (1 - (float) Math.exp(-0.35f * (Float.isNaN(dt) ? 0 : dt)));
        phase += step * (rig.upper > 0 ? Math.min(1, 22 / (rig.upper + rig.lower)) : 1); // long legs take slow, wide strides
        return phase;
    }

    /** fighting stance, sidestepping legs, knees that give on landing and tuck in the air */
    private void stance(FpeEntity e, AnimCtx c, float dt, boolean fresh, float life) {
        if (rig.upper <= 0) return;
        if (fresh) { ready = tuck = squat = squatVel = fall = lean = 0; }
        boolean free = c.ability.isEmpty() && c.stance == 0, air = !e.onGround();
        float ease = 1 - (float) Math.exp(-0.22f * dt), still = 1 - c.walk();
        ready += ((free && e.isAggressive() ? 1 : 0) - ready) * ease;
        tuck += ((free && air && e.getY() - e.yo != 0 ? 1 : 0) - tuck) * ease * 1.6f;
        if (air) fall = Math.min(fall, (float) (e.getY() - e.yo));
        else { if (fall < -0.2f) squatVel += Math.min(0.2f, -fall * 0.3f); fall = 0; }
        int steps = Math.max(1, (int) Math.ceil(dt / 0.25f));
        for (int s = 0; s < steps; s++) { float h = dt / steps; squatVel += (-0.25f * squat - 0.5f * squatVel) * h; squat = Math.max(0, squat + squatVel * h); }
        lean += (e.stoop() * RAD * (c.ability.isEmpty() ? 0.4f * ready : 1) - lean) * (1 - (float) Math.exp(-0.4f * dt));
        List<BoneMesh.Bone> bones = rig.mesh.bones;
        float beat = Mth.sin(c.age * 0.3f + e.getId()), on = ready * life * (1 - tuck);
        // knees: with both feet kept where they are, the thighs lean by a and the shins make up for it by b
        // Let the stride take over the knee flexion; adding the full guard on top doubles the bend.
        float share = (0.05f + 0.012f * beat) * still * still * on + squat * life * (c.stance != 0 ? 0 : free ? 1 : 0.5f);
        share += c.stepBend * (1 - tuck);
        float a = (float) Math.acos(1 - Mth.clamp(share, 0, 0.3f)), b = (float) Math.asin(Mth.clamp(rig.upper * Mth.sin(a) / rig.lower, 0, 0.95f));
        bones.get(rig.legs[0]).part.y += rig.upper * (1 - Mth.cos(a)) + rig.lower * (1 - Mth.cos(b));
        float side = hip * life * (free ? 1 : 0);
        for (int l = 1; l <= 4; l += 3) {
            float lift = tuck * life * (l == 1 ? 0.75f : 0.3f);
            ModelPart thigh = bones.get(rig.legs[l]).part, shin = bones.get(rig.legs[l + 1]).part;
            thigh.xRot -= a + lift; thigh.yRot -= side;
            shin.xRot += a + b + lift * 1.5f;
            if (rig.legs[l + 2] >= 0) bones.get(rig.legs[l + 2]).part.xRot -= b;
        }
        if (rig.chest >= 0) {
            ModelPart p = bones.get(rig.chest).part;
            p.xRot += 0.08f * on + 0.5f * squat * life + lean * life; p.yRot += (0.13f + 0.04f * Mth.sin(c.age * 0.11f) * still) * on - side * 0.2f;
        }
        if (rig.head >= 0) {
            ModelPart p = bones.get(rig.head).part;
            p.xRot -= 0.08f * on + 0.3f * squat * life + (c.ability.isEmpty() ? lean * life : 0); p.yRot -= 0.13f * on - side * 0.2f;
        }
    }

    // ---------------------------------------------------------------- afterimages
    /** @param dashing leave a new image every other tick; they are plain copies of the pose that just got drawn */
    public void ghosts(FpeEntity e, float age, float pt, boolean dashing, java.util.function.BiConsumer<float[], Float> draw) {
        double x = Mth.lerp(pt, e.xo, e.getX()), y = Mth.lerp(pt, e.yo, e.getY()), z = Mth.lerp(pt, e.zo, e.getZ());
        List<BoneMesh.Bone> bones = rig.mesh.bones;
        int newest = Math.floorMod(ghost - 1, GHOSTS);
        float since = age - ghostTime[newest];
        if (!dashing && (since < 0 || since >= GHOST_LIFE)) return;
        if (livePose == null) livePose = new float[last.length];
        // Save the actual rendered pose, including stance and cloth, separately from the blend inputs.
        for (int i = 0, o = 0; i < bones.size(); i++, o += 9) save(bones.get(i).part, livePose, o);
        try {
            drawGhosts(age, draw, x, y, z);
        } finally {
            restore(livePose);
        }
        double dx = x - ghostAt[newest][0], dz = z - ghostAt[newest][2];
        if (!dashing || (since >= 0 && since < GHOST_LIFE && (since < 1.5f || dx * dx + dz * dz < 0.25))) return;
        ghostAt[ghost][0] = x; ghostAt[ghost][1] = y; ghostAt[ghost][2] = z;
        ghostYaw[ghost] = Mth.rotLerp(pt, e.yBodyRotO, e.yBodyRot); ghostTime[ghost] = age;
        if (ghostPose[ghost] == null) ghostPose[ghost] = new float[last.length];
        System.arraycopy(livePose, 0, ghostPose[ghost], 0, last.length);
        ghost = (ghost + 1) % GHOSTS;
    }

    private static void save(ModelPart p, float[] dst, int o) {
        dst[o] = p.xRot; dst[o + 1] = p.yRot; dst[o + 2] = p.zRot;
        dst[o + 3] = p.x; dst[o + 4] = p.y; dst[o + 5] = p.z;
        dst[o + 6] = p.xScale; dst[o + 7] = p.yScale; dst[o + 8] = p.zScale;
    }

    private void restore(float[] s) {
        List<BoneMesh.Bone> bones = rig.mesh.bones;
        for (int i = 0, o = 0; i < bones.size(); i++, o += 9) {
            ModelPart p = bones.get(i).part;
            p.xRot = s[o]; p.yRot = s[o + 1]; p.zRot = s[o + 2];
            p.x = s[o + 3]; p.y = s[o + 4]; p.z = s[o + 5];
            p.xScale = s[o + 6]; p.yScale = s[o + 7]; p.zScale = s[o + 8];
        }
    }

    private void drawGhosts(float age, java.util.function.BiConsumer<float[], Float> draw, double x, double y, double z) {
        for (int g = 0; g < GHOSTS; g++) {
            float old = age - ghostTime[g];
            if (old < 0 || old >= GHOST_LIFE) continue;
            restore(ghostPose[g]);
            float k = 1 - old / GHOST_LIFE;
            draw.accept(new float[] {(float) (ghostAt[g][0] - x), (float) (ghostAt[g][1] - y), (float) (ghostAt[g][2] - z), ghostYaw[g]}, 0.28f * k * k);
        }
    }

    /** call after the animator posed the bones */
    void apply(FpeEntity e, AnimCtx c) {
        float dt = c.age - time;
        boolean fresh = !(dt >= 0 && dt < 10); // first sight, or it was off screen for a while
        time = c.age;
        blend(c, fresh);
        if (c.death > 0) { dt = Math.min(dt, 1); }
        dynamics(e, c, fresh ? 0 : dt, fresh);
        if (rig.mesh.footing != null && c.idle() && c.death == 0 && c.stance == 0
                && e.onGround() && !e.isPassenger() && !e.isInWater() && !e.isNoGravity()) {
            float offset = rig.mesh.footing.correction() * blendWeight(c.age);
            rig.mesh.footing.shift(offset);
            // When winding up, fade from the corrected height, not a missing frame of suspension.
            last[rig.legs[0] * 9 + 4] += offset;
        }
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
        float k = blendWeight(c.age);
        List<BoneMesh.Bone> bones = rig.mesh.bones;
        for (int i = 0, o = 0; i < bones.size(); i++, o += 9) {
            ModelPart p = bones.get(i).part;
            if (k < 1) {
                p.xRot = turn(snap[o], p.xRot, k); p.yRot = turn(snap[o + 1], p.yRot, k); p.zRot = turn(snap[o + 2], p.zRot, k);
                p.x = Mth.lerp(k, snap[o + 3], p.x); p.y = Mth.lerp(k, snap[o + 4], p.y); p.z = Mth.lerp(k, snap[o + 5], p.z);
                p.xScale = Mth.lerp(k, snap[o + 6], p.xScale); p.yScale = Mth.lerp(k, snap[o + 7], p.yScale); p.zScale = Mth.lerp(k, snap[o + 8], p.zScale);
            }
            save(p, last, o);
        }
    }

    private float blendWeight(float age) {
        return blendLen <= 0 ? 1 : Anim.smooth(Mth.clamp((age - blendFrom) / blendLen, 0, 1));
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

        stance(e, c, dt, fresh, life);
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

    /** Do not connect a disappearing weapon to the place where it reappears. */
    public void breakTrails() {
        if (Float.isNaN(trailTime)) return;
        for (float[] w : when) java.util.Arrays.fill(w, -1e6f);
        java.util.Arrays.fill(prev, Float.NaN);
        trailTime = Float.NaN;
    }

    /** @param toWorldAxes inverse of the pose before the body rotation, i.e. view space -> offset from the entity */
    public void trails(FpeEntity e, float age, float pt, Matrix4f toWorldAxes, PoseStack ps, MultiBufferSource buf, int argb) {
        if (rig.tracked == 0) return;
        double ex = Mth.lerp(pt, e.xo, e.getX()), ey = Mth.lerp(pt, e.yo, e.getY()), ez = Mth.lerp(pt, e.zo, e.getZ());
        float dt = age - trailTime;
        boolean swinging = !e.currentAbilityId().isEmpty() && e.isAlive();
        double dx = ex - trailX, dy = ey - trailY, dz = ez - trailZ;
        if (!(dt >= 0 && dt < 5) || dx * dx + dy * dy + dz * dz > 16) {
            breakTrails();
            // Seed the endpoints without drawing a cut on the first frame.
            dt = 1;
            swinging = false;
        }
        if (dt > 0.05f) {
            trailTime = age;
            trailX = ex; trailY = ey; trailZ = ez;
            head = (head + 1) % SAMPLES;
            for (int t = 0; t < rig.tracked; t++) {
                Vector3f a = toWorldAxes.transformPosition(tip.set(rig.mesh.capture[t * 6], rig.mesh.capture[t * 6 + 1], rig.mesh.capture[t * 6 + 2]));
                Vector3f b = toWorldAxes.transformPosition(base.set(rig.mesh.capture[t * 6 + 3], rig.mesh.capture[t * 6 + 4], rig.mesh.capture[t * 6 + 5]));
                float v = a.distance(prev[t * 3], prev[t * 3 + 1], prev[t * 3 + 2]) / dt; // relative to the body: dashes alone leave none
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
                // Both edges of the ribbon share the same interpolation and wrap indices.
                for (int j = 0; j < 6; j++) {
                    double origin = switch (j % 3) { case 0 -> ex; case 1 -> ey; default -> ez; };
                    float a = (float) (p[sp * 6 + j] - origin), b = (float) (p[s0 * 6 + j] - origin);
                    float c = (float) (p[s1 * 6 + j] - origin), d = (float) (p[sn * 6 + j] - origin);
                    ribbon[j] = Mth.catmullrom(u0, a, b, c, d);
                    ribbon[j < 3 ? j + 9 : j + 3] = Mth.catmullrom(u1, a, b, c, d);
                }
                for (int k = 0; k < 8; k++) {
                    int j = (k < 4 ? k : 7-k) * 3;
                    vc.vertex(m, ribbon[j], ribbon[j+1], ribbon[j+2]).color(r, g, bl, j == 0 ? a0 : j == 9 ? a1 : 0).endVertex();
                }
            }
        }
    }

}
