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
}
