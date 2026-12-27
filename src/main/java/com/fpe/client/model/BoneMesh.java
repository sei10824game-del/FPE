package com.fpe.client.model;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.geom.ModelPart;

/**
 * Render-ready form of a {@link ModelSpec}: one node per moving bone with all of its static cubes merged in, plus baked contact shading.
 * We draw this ourselves instead of using ModelPart.render: optimisation mods (Embeddium/Sodium) replace the vanilla cube drawing with
 * their own box-UV copy, which would ignore per-face UVs. Merging also saves one matrix push per cube (up to 786 on one model).
 */
public final class BoneMesh {
    /** floats per vertex: x y z u v nx ny nz shade */
    private static final int S = 9;
    private static final float AO_REACH = 3.5f, AO_STRENGTH = 0.5f, SPLIT = 5f;

    public static final class Bone {
        public final ModelPart part;
        public final String name;
        final List<Bone> kids = new ArrayList<>();
        private Bone parent;
        float[] verts, glow;
        /** rest-pose pivot and geometry centre in model pixels (y down, ground 24), subtree included */
        public final Vector3f pivot = new Vector3f(), centre = new Vector3f();
        /** farthest corner of the subtree from the pivot, bone-local blocks */
        public final Vector3f tip = new Vector3f();
        /** index into the trail capture arrays, -1 = not tracked */
        public int track = -1;
        private final Matrix4f rest = new Matrix4f();
        private final List<float[]> quads = new ArrayList<>(), lit = new ArrayList<>();
        Bone(ModelPart part, String name) { this.part = part; this.name = name; }
    }

    private record Box(Matrix4f inv, float x0, float y0, float z0, float x1, float y1, float z1, Vector3f centre, float radius) {}

    public final List<Bone> bones = new ArrayList<>();
    public final Footing footing;
    private final List<Bone> roots = new ArrayList<>();
    /** view-space positions written while drawing: tip xyz, pivot xyz per tracked bone */
    public float[] capture = new float[0];

    public static BoneMesh of(ModelSpec spec, ModelParts parts) { return new BoneMesh(spec, parts); }

    private BoneMesh(ModelSpec spec, ModelParts parts) {
        List<Box> boxes = new ArrayList<>();
        java.util.Map<String, Matrix4f> world = new java.util.HashMap<>();
        for (ModelSpec.Part p : spec.parts) {
            ModelSpec.Part par = p.parent == null ? null : spec.get(p.parent);
            Matrix4f m = par == null ? new Matrix4f() : new Matrix4f(world.get(par.name));
            m.translate(p.px - (par == null ? 0 : par.px), p.py - (par == null ? 0 : par.py), p.pz - (par == null ? 0 : par.pz)).rotateZYX(p.rz, p.ry, p.rx);
            world.put(p.name, m);
            if (!p.hasBox) continue;
            float i = p.inflate, x0 = p.ox - i, y0 = p.oy - i, z0 = p.oz - i, x1 = p.ox + p.w + i, y1 = p.oy + p.h + i, z1 = p.oz + p.d + i;
            if (Math.min(x1 - x0, Math.min(y1 - y0, z1 - z0)) < 0.4f) continue; // seams, prints and other thin overlays cast no shadow
            Vector3f c = m.transformPosition(new Vector3f((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2));
            boxes.add(new Box(new Matrix4f(m).invert(), x0, y0, z0, x1, y1, z1, c, new Vector3f(x1 - x0, y1 - y0, z1 - z0).length() / 2));
        }
        int[] glow = spec.hasGlow() ? spec.glowPixels() : null;
        for (ModelSpec.Part p : parts.children.getOrDefault("", List.of())) build(p, null, spec, parts, world, boxes, glow);
        for (Bone b : roots) finish(b, new ArrayList<>());
        footing = Footing.find(this);
    }

    private void build(ModelSpec.Part p, Bone parent, ModelSpec spec, ModelParts parts, java.util.Map<String, Matrix4f> world, List<Box> boxes, int[] glow) {
        Matrix4f m = world.get(p.name);
        // cubes loaded from a .bbmodel never move by themselves (animations address groups only)
        Bone b = p.faceUv != null && parent != null ? parent : new Bone(parts.get(p.name), p.name);
        if (b != parent) {
            b.parent = parent;
            b.rest.set(m); m.getTranslation(b.pivot);
            bones.add(b); (parent == null ? roots : parent.kids).add(b);
        }
        if (p.hasBox) {
            ModelPart.Polygon[] polys = parts.polys.containsKey(p.name) ? parts.polys.get(p.name) : parts.get(p.name).cubes.get(0).polygons;
            Matrix4f local = new Matrix4f(b.rest).invert().mul(m);
            List<Box> near = new ArrayList<>();
            Vector3f c = m.transformPosition(new Vector3f(p.ox + p.w / 2, p.oy + p.h / 2, p.oz + p.d / 2));
            float reach = new Vector3f(p.w, p.h, p.d).length() / 2 + p.inflate + AO_REACH;
            for (Box o : boxes) if (o.centre.distance(c) < reach + o.radius) near.add(o);
            Cloth cloth = Cloth.forPanel(spec.name, p.name);
            for (ModelPart.Polygon q : polys) quad(b, q, local, m, near, spec, glow, cloth);
        }
        for (ModelSpec.Part ch : parts.children.getOrDefault(p.name, List.of())) build(ch, b, spec, parts, world, boxes, glow);
    }

    /** Normals of the continuous surface behind the narrow horizontal Blockbench slices.
     * Without these, each tiny upward-facing ledge catches the sun as a separate white stripe. */
    private record Cloth(float centreZ, float aspect, float flare) {
        private static final Cloth SKIRT = new Cloth(.55f, .62f, .25f);
        private static final Cloth COAT = new Cloth(.15f, .58f, .06f);
        private static final Cloth CHEEK = new Cloth(.2f, .67f, -.14f);

        static Cloth forPanel(String model, String part) {
            if (part.startsWith("fold_lining")) return SKIRT;
            if (part.startsWith("fold_skull_") || part.startsWith("fold_face_")) return CHEEK;
            if (model.startsWith("survivor_") || model.startsWith("zombie_")) {
                if (model.equals("survivor_alice") && (part.startsWith("head_volume_") || part.startsWith("jaw_fold"))) return CHEEK;
                if (part.startsWith("ragged_skirt_") || part.startsWith("skirt_")
                        || part.startsWith("flared_split_lower_") || part.startsWith("broad_poncho_")) return SKIRT;
                if (part.startsWith("torso") || part.startsWith("coat_tail_") || part.startsWith("lab_coat_")
                        || part.startsWith("coat_panel_") || part.startsWith("long_dark_coat_")
                        || part.startsWith("long_ragged_uniform_") || part.startsWith("torn_tunic_")) return COAT;
                return null;
            }
            if (!model.startsWith("host_")) return null;
            if (part.startsWith("ragged_skirt_")) return SKIRT;
            return part.startsWith("white_tunic_volume_") || part.startsWith("tapered_jumpsuit_")
                    || part.startsWith("pale_jacket_") ? COAT : null;
        }

        Vector3f normal(Vector3f localPos, Bone bone, Vector3f fallback) {
            Vector3f v = bone.rest.transformPosition(new Vector3f(localPos));
            v.set(v.x * aspect * aspect, 0, v.z - centreZ);
            if (v.lengthSquared() < .01f) return fallback;
            v.normalize().y = -flare;
            // Rest transforms are rigid. Transposing the rotation takes the normal back to the bone.
            return new Matrix3f(bone.rest).transpose().transform(v).normalize();
        }
    }

    private static void quad(Bone b, ModelPart.Polygon poly, Matrix4f local, Matrix4f world, List<Box> near, ModelSpec spec, int[] glow, Cloth cloth) {
        Vector3f[] v = new Vector3f[4];
        float[] u = new float[4], w = new float[4];
        for (int i = 0; i < 4; i++) { v[i] = new Vector3f(poly.vertices[i].pos); u[i] = poly.vertices[i].u; w[i] = poly.vertices[i].v; }
        float eu = v[0].distance(v[1]), ev = v[1].distance(v[2]);
        if (eu < 1e-4f || ev < 1e-4f) return;
        boolean lit = glow != null && lit(u, w, spec, glow);
        Vector3f n = local.transformDirection(new Vector3f(poly.normal)).normalize(), wn = world.transformDirection(new Vector3f(poly.normal)).normalize();
        Vector3f mid = new Vector3f(v[0]).add(v[1]).add(v[2]).add(v[3]).mul(0.25f);
        float lo = 1, hi = 0;
        for (Vector3f c : v) { float s = shade(c, mid, wn, world, near); lo = Math.min(lo, s); hi = Math.max(hi, s); }
        // big faces with uneven contact shading are split so the shadow stays near the contact
        boolean split = hi - lo > 0.08f || shade(mid, mid, wn, world, near) < hi - 0.08f;
        int nu = split ? Math.min(4, (int) Math.ceil(eu / SPLIT)) : 1, nv = split ? Math.min(4, (int) Math.ceil(ev / SPLIT)) : 1;
        for (int i = 0; i < nu; i++) for (int j = 0; j < nv; j++) {
            float[] out = new float[4 * S];
            float[][] st = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
            for (int k = 0; k < 4; k++) {
                float s = st[k][0] / nu, t = st[k][1] / nv;
                float a = (1 - s) * (1 - t), c = s * (1 - t), d = s * t, e = (1 - s) * t;
                Vector3f pos = new Vector3f(v[0]).mul(a).add(new Vector3f(v[1]).mul(c)).add(new Vector3f(v[2]).mul(d)).add(new Vector3f(v[3]).mul(e));
                float sh = shade(pos, mid, wn, world, near);
                Vector3f lp = local.transformPosition(new Vector3f(pos));
                int o = k * S;
                out[o] = lp.x / 16; out[o + 1] = lp.y / 16; out[o + 2] = lp.z / 16;
                out[o + 3] = u[0] * a + u[1] * c + u[2] * d + u[3] * e; out[o + 4] = w[0] * a + w[1] * c + w[2] * d + w[3] * e;
                Vector3f normal = cloth == null ? n : cloth.normal(lp, b, n);
                out[o + 5] = normal.x; out[o + 6] = normal.y; out[o + 7] = normal.z;
                out[o + 8] = cloth == null ? sh : .8f + .2f * sh;
            }
            b.quads.add(out);
            if (lit) b.lit.add(out);
        }
    }

    /** true when the face covers at least one emissive texel */
    private static boolean lit(float[] u, float[] v, ModelSpec spec, int[] glow) {
        float u0 = Math.min(u[0], u[2]), u1 = Math.max(u[0], u[2]), v0 = Math.min(v[0], v[2]), v1 = Math.max(v[0], v[2]);
        int x0 = Math.max(0, (int) Math.floor(u0 * spec.texW)), x1 = Math.min(spec.texW - 1, (int) Math.ceil(u1 * spec.texW));
        int y0 = Math.max(0, (int) Math.floor(v0 * spec.texH)), y1 = Math.min(spec.texH - 1, (int) Math.ceil(v1 * spec.texH));
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) if ((glow[y * spec.texW + x] & 0xFFFFFF) != 0) return true;
        return false;
    }

    /** 16 cosine-ish hemisphere directions (golden spiral) */
    private static final float[][] RAYS = new float[16][];
    static {
        for (int i = 0; i < RAYS.length; i++) {
            float z = (float) Math.sqrt(1 - (i + 0.5f) / RAYS.length), r = (float) Math.sqrt(1 - z * z), a = i * 2.399963f;
            RAYS[i] = new float[] {r * (float) Math.cos(a), r * (float) Math.sin(a), z};
        }
    }

    /** contact shading (1 = open) of a point on a face, from the neighbouring boxes in the rest pose */
    private static float shade(Vector3f at, Vector3f mid, Vector3f n, Matrix4f world, List<Box> near) {
        // pulled slightly toward the face centre: corners buried inside a joint would darken the whole visible face
        Vector3f o = world.transformPosition(new Vector3f(at).lerp(mid, 0.14f)).add(n.x * 0.06f, n.y * 0.06f, n.z * 0.06f);
        Vector3f t = Math.abs(n.y) < 0.9f ? new Vector3f(0, 1, 0).cross(n).normalize() : new Vector3f(1, 0, 0).cross(n).normalize(), s = new Vector3f(n).cross(t);
        float occ = 0;
        for (float[] r : RAYS) {
            float dx = t.x * r[0] + s.x * r[1] + n.x * r[2], dy = t.y * r[0] + s.y * r[1] + n.y * r[2], dz = t.z * r[0] + s.z * r[1] + n.z * r[2];
            float best = AO_REACH;
            for (Box b : near) best = Math.min(best, hit(b, o, dx, dy, dz, best));
            occ += 1 - best / AO_REACH;
        }
        occ /= RAYS.length;
        return 1 - AO_STRENGTH * occ * occ * (3 - 2 * occ); // light contact barely tints, deep creases go dark
    }

    private static float hit(Box b, Vector3f o, float dx, float dy, float dz, float max) {
        Matrix4f m = b.inv;
        float ox = m.m00() * o.x + m.m10() * o.y + m.m20() * o.z + m.m30(), oy = m.m01() * o.x + m.m11() * o.y + m.m21() * o.z + m.m31(), oz = m.m02() * o.x + m.m12() * o.y + m.m22() * o.z + m.m32();
        float lx = m.m00() * dx + m.m10() * dy + m.m20() * dz, ly = m.m01() * dx + m.m11() * dy + m.m21() * dz, lz = m.m02() * dx + m.m12() * dy + m.m22() * dz;
        float t0 = 0, t1 = max;
        float[] p = {ox, oy, oz}, d = {lx, ly, lz}, lo = {b.x0, b.y0, b.z0}, hi = {b.x1, b.y1, b.z1};
        for (int i = 0; i < 3; i++) {
            if (Math.abs(d[i]) < 1e-6f) { if (p[i] < lo[i] || p[i] > hi[i]) return max; continue; }
            float a = (lo[i] - p[i]) / d[i], c = (hi[i] - p[i]) / d[i];
            t0 = Math.max(t0, Math.min(a, c)); t1 = Math.min(t1, Math.max(a, c));
            if (t0 >= t1) return max;
        }
        return t0 <= 0 ? max : t0; // a point buried inside a neighbour is a joint, not a crease
    }

    /** flattens the quads and collects centre / tip over the subtree; {@code out} receives the subtree's rest-pose points */
    private static void finish(Bone b, List<Vector3f> out) {
        List<Vector3f> mine = new ArrayList<>();
        for (float[] q : b.quads) for (int k = 0; k < 4; k++) mine.add(b.rest.transformPosition(new Vector3f(q[k * S] * 16, q[k * S + 1] * 16, q[k * S + 2] * 16)));
        for (Bone k : b.kids) finish(k, mine);
        b.verts = flat(b.quads); b.glow = flat(b.lit);
        b.quads.clear(); b.lit.clear();
        b.centre.set(b.pivot);
        if (!mine.isEmpty()) {
            b.centre.set(0);
            Vector3f far = mine.get(0);
            for (Vector3f v : mine) { b.centre.add(v); if (v.distanceSquared(b.pivot) > far.distanceSquared(b.pivot)) far = v; }
            b.centre.div(mine.size());
            new Matrix4f(b.rest).invert().transformPosition(far, b.tip).div(16);
        }
        out.addAll(mine);
    }

    /**
     * Lowest visible shoe vertex in the current pose. Work in model pixels (down is positive).
     * No world queries: the entity's interpolated origin is already the surface it stands on.
     * Only conventional paired feet at rest on the ground qualify. Robes and floating rigs opt out.
     */
    public static final class Footing {
        private final Bone root, right, left;
        private final float limit;
        private final Matrix4f transform = new Matrix4f();

        private Footing(Bone root, Bone right, Bone left, float height) {
            this.root = root;
            this.right = right;
            this.left = left;
            this.limit = Math.min(3.2f, height * .17f);
        }

        private static Footing find(BoneMesh mesh) {
            Bone root = null, right = null, left = null;
            for (Bone b : mesh.bones) switch (b.name) {
                case "root" -> root = b;
                case "foot_r" -> right = b;
                case "foot_l" -> left = b;
            }
            if (root == null || root.parent != null || !shoe(right, root, "_r") || !shoe(left, root, "_l")) return null;
            return new Footing(root, right, left, 24 - right.parent.parent.pivot.y);
        }

        private static boolean shoe(Bone b, Bone root, String side) {
            if (b == null || b.verts.length == 0 || b.parent == null || !b.parent.name.equals("shin" + side)) return false;
            Bone thigh = b.parent.parent;
            if (thigh == null || !(thigh.name.equals("leg" + side) || thigh.name.equals("thigh" + side))) return false;
            Bone top = thigh;
            while (top.parent != null) top = top.parent;
            return top == root && thigh.pivot.y < 20 && Math.abs(sole(b, b.rest) - 24) < .65f;
        }

        private static float sole(Bone b, Matrix4f m) {
            float y = Float.NEGATIVE_INFINITY;
            float[] v = b.verts;
            for (int i = 0; i < v.length; i += S)
                y = Math.max(y, m.m01()*v[i] + m.m11()*v[i+1] + m.m21()*v[i+2]);
            return m.m31() + 16*y;
        }

        private boolean pose(Bone b) {
            if (b.parent != null && !pose(b.parent)) return false;
            ModelPart p = b.part;
            if (!p.visible || p.skipDraw || Math.min(p.xScale, Math.min(p.yScale, p.zScale)) < .01f) return false;
            transform.translate(p.x, p.y, p.z).rotateZYX(p.zRot, p.yRot, p.xRot).scale(p.xScale, p.yScale, p.zScale);
            return true;
        }

        /** Bounded vertical correction only. Never change reach, foot spacing or the raised foot's arc. */
        public float correction() {
            transform.identity();
            if (!pose(right)) return 0;
            float y = sole(right, transform);
            transform.identity();
            if (!pose(left)) return 0;
            float delta = 24 - Math.max(y, sole(left, transform));
            return Math.max(-limit, Math.min(limit, delta));
        }

        public void shift(float pixels) { root.part.y += pixels; }
    }

    private static float[] flat(List<float[]> quads) {
        float[] r = new float[quads.size() * 4 * S];
        for (int i = 0; i < quads.size(); i++) System.arraycopy(quads.get(i), 0, r, i * 4 * S, 4 * S);
        return r;
    }

    public void draw(PoseStack ps, VertexConsumer vc, boolean glowOnly, int light, int overlay, float r, float g, float b, float a) {
        for (Bone k : roots) draw(k, ps, vc, glowOnly, light, overlay, r, g, b, a);
    }

    private void draw(Bone b, PoseStack ps, VertexConsumer vc, boolean glowOnly, int light, int overlay, float cr, float cg, float cb, float ca) {
        ModelPart mp = b.part;
        // props are hidden by scaling them away
        if (!mp.visible || Math.max(Math.abs(mp.xScale), Math.max(Math.abs(mp.yScale), Math.abs(mp.zScale))) < 0.004f) return;
        ps.pushPose();
        mp.translateAndRotate(ps);
        Matrix4f m = ps.last().pose();
        float[] v = glowOnly ? b.glow : b.verts;
        if (v.length > 0) {
            Matrix3f nm = ps.last().normal();
            for (int i = 0; i < v.length; i += S) {
                float x = v[i], y = v[i + 1], z = v[i + 2], nx = v[i + 5], ny = v[i + 6], nz = v[i + 7];
                float s = glowOnly ? 1 : v[i + 8], sb = glowOnly ? 1 : s + (1 - s) * 0.18f; // shadows lean slightly cool, like ink on paper
                vc.vertex(m.m00() * x + m.m10() * y + m.m20() * z + m.m30(), m.m01() * x + m.m11() * y + m.m21() * z + m.m31(), m.m02() * x + m.m12() * y + m.m22() * z + m.m32(),
                        cr * s, cg * s, cb * sb, ca, v[i + 3], v[i + 4], overlay, light,
                        nm.m00() * nx + nm.m10() * ny + nm.m20() * nz, nm.m01() * nx + nm.m11() * ny + nm.m21() * nz, nm.m02() * nx + nm.m12() * ny + nm.m22() * nz);
            }
        }
        if (b.track >= 0 && !glowOnly) {
            int o = b.track * 6;
            Vector3f t = b.tip;
            capture[o] = m.m00() * t.x + m.m10() * t.y + m.m20() * t.z + m.m30(); capture[o + 1] = m.m01() * t.x + m.m11() * t.y + m.m21() * t.z + m.m31(); capture[o + 2] = m.m02() * t.x + m.m12() * t.y + m.m22() * t.z + m.m32();
            capture[o + 3] = m.m30(); capture[o + 4] = m.m31(); capture[o + 5] = m.m32();
        }
        for (Bone k : b.kids) draw(k, ps, vc, glowOnly, light, overlay, cr, cg, cb, ca);
        ps.popPose();
    }
}
