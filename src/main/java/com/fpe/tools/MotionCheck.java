package com.fpe.tools;

import java.util.List;

import com.fpe.client.model.AnimCtx;
import com.fpe.client.model.BoneMesh;
import com.fpe.client.model.ModelParts;
import com.fpe.client.model.ModelSpec;
import com.fpe.client.spec.Specs;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.geom.ModelPart;

/** ./gradlew checkMotion - the merged render mesh must land exactly where the vanilla part tree does, with sane contact shading. */
public final class MotionCheck {
    private static final class Bounds implements VertexConsumer {
        final float[] b = {1e9f, 1e9f, 1e9f, -1e9f, -1e9f, -1e9f};
        float dark = 1, bright = 0;
        long count;
        @Override public VertexConsumer vertex(double x, double y, double z) {
            float[] p = {(float) x, (float) y, (float) z};
            for (int i = 0; i < 3; i++) { b[i] = Math.min(b[i], p[i]); b[i + 3] = Math.max(b[i + 3], p[i]); }
            return this;
        }
        @Override public VertexConsumer color(int r, int g, int bl, int a) { dark = Math.min(dark, r / 255f); bright = Math.max(bright, r / 255f); return this; }
        @Override public VertexConsumer uv(float u, float v) { return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
        @Override public void endVertex() { count++; }
        @Override public void defaultColor(int r, int g, int bl, int a) { }
        @Override public void unsetDefaultColor() { }
    }

    public static void main(String[] args) {
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        List<String> bad = Specs.all().parallelStream().map(MotionCheck::check).filter(s -> !s.isEmpty()).toList();
        bad.forEach(System.out::println);
        if (!bad.isEmpty()) throw new AssertionError(bad.size() + " models differ");
        System.out.println("MOTION OK " + Specs.all().size() + " models");
        if (args.length > 0) cost();
    }

    /** --cost: vertices and CPU time of one body + glow pass over all models, vanilla part tree vs merged mesh */
    private static void cost() {
        List<ModelSpec> specs = Specs.all().stream().filter(s -> s.parts.stream().anyMatch(p -> p.faceUv != null)).toList();
        List<ModelPart> roots = new java.util.ArrayList<>(); List<BoneMesh> meshes = new java.util.ArrayList<>();
        for (ModelSpec s : specs) { ModelPart r = s.layerDefinition().bakeRoot(); roots.add(r); meshes.add(BoneMesh.of(s, new ModelParts(r, s))); }
        for (int round = 0; round < 3; round++) {
            Bounds a = new Bounds(), b = new Bounds();
            long t0 = System.nanoTime();
            for (int i = 0; i < 20; i++) for (ModelPart r : roots) for (int pass = 0; pass < 2; pass++) r.render(new PoseStack(), a, 0, 0, 1, 1, 1, 1);
            long t1 = System.nanoTime();
            for (int i = 0; i < 20; i++) for (BoneMesh m : meshes) for (int pass = 0; pass < 2; pass++) m.draw(new PoseStack(), b, pass == 1, 0, 0, 1, 1, 1, 1);
            long t2 = System.nanoTime();
            if (round == 2) System.out.printf("COST per model: tree %d vertices %.3f ms, mesh %d vertices %.3f ms%n", a.count / 20 / specs.size(), (t1 - t0) / 2e7 / specs.size(), b.count / 20 / specs.size(), (t2 - t1) / 2e7 / specs.size());
        }
    }

    private static String check(ModelSpec s) {
        ModelPart root = s.layerDefinition().bakeRoot();
        ModelParts parts = new ModelParts(root, s);
        BoneMesh mesh = BoneMesh.of(s, parts);
        if (s.name.equals("insanity_circle")) checkTendril(s, parts);
        boolean noShoes = List.of("zombie_skell", "zombie_abbie", "zombie_cubbie").contains(s.name);
        if (noShoes && mesh.footing != null) throw new AssertionError(s.name + " must keep the authored hem height");
        if (mesh.footing == null && (s.name.startsWith("host_") || s.name.startsWith("paperblight")
                || s.name.startsWith("survivor_") || s.name.startsWith("zombie_") && !noShoes))
            throw new AssertionError(s.name + " missing paired shoes");
        if (mesh.footing != null) checkFooting(s, parts, mesh.footing);
        for (String clip : new String[] {"", "sweep", "walk", "death"}) for (float t : new float[] {0, 7.3f, 16}) {
            AnimCtx c = new AnimCtx();
            c.dur = 34; c.t = t; c.age = t; c.ability = clip.equals("sweep") ? clip : ""; c.death = clip.equals("death") ? t / 16 : 0; c.limbSwing = t; c.limbAmt = clip.equals("walk") ? 1 : 0;
            parts.resetAll();
            if (s.animator != null) s.animator.animate(parts, c);
            // props scaled away to nothing are skipped by the mesh; the vanilla tree would still count them as a point
            for (ModelPart p : parts.all()) p.visible = Math.max(Math.abs(p.xScale), Math.max(Math.abs(p.yScale), Math.abs(p.zScale))) >= 0.004f;
            Bounds a = new Bounds(), b = new Bounds();
            root.render(new PoseStack(), a, 0, 0, 1, 1, 1, 1);
            mesh.draw(new PoseStack(), b, false, 0, 0, 1, 1, 1, 1);
            for (int i = 0; i < 6; i++) if (Math.abs(a.b[i] - b.b[i]) > 0.01f) return s.name + " " + clip + " t=" + t + " axis " + i + ": " + a.b[i] + " vs " + b.b[i];
            if (b.dark < 0.35f || b.bright < 0.9f) return s.name + " shading " + b.dark + ".." + b.bright;
        }
        return "";
    }

    private static void checkTendril(ModelSpec s, ModelParts parts) {
        float lowest = -Float.MAX_VALUE;
        for (int frame = 0; frame < 192; frame++) {
            AnimCtx c = new AnimCtx();
            c.age = frame * 1.29f;
            c.limbSwing = frame * .33f;
            c.limbAmt = frame < 64 ? 0 : frame < 128 ? .34f : 1;
            parts.resetAll();
            s.animator.animate(parts, c);
            Bounds feet = new Bounds();
            subtree(s, parts, "bootR", feet);
            subtree(s, parts, "bootL", feet);
            float y = 16 * feet.b[4];
            if (Math.abs(24 - y) > .01f) throw new AssertionError("Insanity footfall " + frame + ": " + y);
            Bounds curl = new Bounds();
            subtree(s, parts, "tent0", curl);
            lowest = Math.max(lowest, 16 * curl.b[4]);
        }
        if (!(lowest > 0 && lowest <= 24)) throw new AssertionError("Insanity arm below ground " + lowest);
        System.out.println("TENDRIL worst ground clearance " + (24 - lowest));
    }

    private static void subtree(ModelSpec s, ModelParts parts, String name, Bounds b) {
        PoseStack pose = new PoseStack();
        for (String ancestor : s.path(name)) {
            if (ancestor.equals(name)) break;
            parts.get(ancestor).translateAndRotate(pose);
        }
        parts.get(name).render(pose, b, 0, 0);
    }

    /** Independent reference: render both vanilla foot subtrees at partial strides and measure their actual vertices. */
    private static void checkFooting(ModelSpec s, ModelParts parts, BoneMesh.Footing feet) {
        float before = 0, after = 0;
        for (int i = 0; i < 48; i++) {
            AnimCtx c = new AnimCtx();
            c.limbAmt = i < 8 ? 0 : i < 16 ? .32f : 1;
            c.limbSwing = i * (float) (Math.PI * 2 / (.6662 * 32));
            c.age = i * 1.47f;
            parts.resetAll();
            if (s.animator != null) s.animator.animate(parts, c);
            float gap = floorGap(s, parts);
            float dy = feet.correction();
            feet.shift(dy);
            float rest = floorGap(s, parts);
            if (!Float.isFinite(rest) || Math.abs(rest) > Math.abs(gap) + .003f || Math.abs(rest - gap + dy) > .003f)
                throw new AssertionError(s.name + " sole " + i + ": " + gap + " offset " + dy + " -> " + rest);
            before = Math.max(before, Math.abs(gap));
            after = Math.max(after, Math.abs(rest));
        }
        if (after > .025f) throw new AssertionError(s.name + " residual floor gap " + after);
        System.out.println("FOOTING " + s.name + " " + before + " -> " + after);
    }

    private static float floorGap(ModelSpec s, ModelParts parts) {
        Bounds b = new Bounds();
        for (String foot : List.of("foot_l", "foot_r")) subtree(s, parts, foot, b);
        return 24 - 16 * b.b[4];
    }
}
