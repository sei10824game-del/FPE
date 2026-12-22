package com.fpe.tools;

import com.fpe.client.model.*;
import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.ArrayList;
import java.util.Arrays;
import java.awt.Color;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

/** Samples the renderer's native hierarchy and animation at authoritative shot ticks. */
public final class GunPoseExport {
    public static void main(String[] args) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        Path output = Path.of("src/main/resources/data/fpe/gun_muzzles.json");
        JsonObject document = new JsonObject();
        document.addProperty("version", 1);
        JsonObject profiles = new JsonObject();
        boolean preview=Arrays.asList(args).contains("--preview");
        var frames=new ArrayList<BufferedImage>();
        document.add("profiles", profiles);
        for (String name : new String[]{"survivor_grace", "survivor_lizzy"}) {
            ModelSpec spec = BbModel.load(name);
            boolean grace = name.equals("survivor_grace");
            ModelSpec.Part muzzle = spec.get(grace ? "barrel_muzzle" : "pistol_muzzle");
            if (muzzle == null || !muzzle.hasBox) throw new IllegalStateException("Missing muzzle: " + name);
            CRC32 crc = new CRC32();
            try (var input = GunPoseExport.class.getResourceAsStream("/assets/fpe/bbmodels/" + name + ".bbmodel")) {
                if (input == null) throw new IllegalStateException("Missing resource: " + name);
                crc.update(input.readAllBytes());
            }
            JsonObject profile = new JsonObject();
            profile.addProperty("model_crc32", String.format("%08x", crc.getValue()));
            JsonObject shots = new JsonObject();
            profile.add("shots", shots);
            profiles.add(name, profile);
            for (String ability : new String[]{"volley", "signature"}) {
                JsonObject samples = new JsonObject();
                shots.add(ability, samples);
                int[] ticks = ability.equals("volley") ? new int[]{18,24,30} : new int[]{24,32};
                for (int tick : ticks) {
                    var root = spec.layerDefinition().bakeRoot();
                    ModelParts parts = new ModelParts(root, spec);
                    AnimCtx ctx = new AnimCtx();
                    ctx.ability = ability; ctx.t = tick; ctx.age = tick;
                    ctx.dur = ability.equals("volley") ? 42 : 54;
                    spec.animator.animate(parts, ctx);
                    PoseStack stack = new PoseStack();
                    for (String part : spec.path(muzzle.name)) parts.get(part).translateAndRotate(stack);
                    // Native model UP is -Y; NORTH is -Z. Face centers use the actual cube bounds.
                    Vector3f point = new Vector3f((muzzle.ox + muzzle.w / 2) / 16,
                            (muzzle.oy + (grace ? 0 : muzzle.h / 2)) / 16,
                            (muzzle.oz + (grace ? muzzle.d / 2 : 0)) / 16);
                    stack.last().pose().transformPosition(point);
                    Vector3f axis = new Vector3f(0, grace ? -1 : 0, grace ? 0 : -1);
                    stack.last().pose().transformDirection(axis).normalize();
                    if (-axis.z() < .9995f) throw new IllegalStateException("Muzzle is not aligned forward: " + name + "/" + ability + "/" + tick + " " + axis);
                    // MobRenderer yaw=0: rotateY(180), scale(-1,-1,1), translate(0,-1.501,0).
                    // World X=modelX; entity right=-worldX. Match MobRenderer's 1.501 translation.
                    JsonArray position = new JsonArray();
                    position.add(round(-point.x())); position.add(round(1.501 - point.y())); position.add(round(-point.z()));
                    samples.add(Integer.toString(tick), position);
                    if(preview) {
                        float[] bounds=Preview.bounds(root,parts,spec,0,0,ctx);
                        float scale=Math.min((Preview.FH-40)/(Math.max(24,bounds[3]-bounds[2])*1.15f),
                            (Preview.FW-16)/(Math.max(8,bounds[1]-bounds[0])*1.15f));
                        float ground=Preview.FH-22;int yaw=40;
                        var image=Preview.frame(root,parts,spec,yaw,scale,ground,ctx,name.replace("survivor_","")+" "+ability+" "+tick);
                        var graphics=image.createGraphics();double angle=Math.toRadians(yaw);float k=scale*16;
                        int nx=(int)Math.round(Preview.FW/2.0+(point.x()*Math.cos(angle)+point.z()*Math.sin(angle))*k);
                        int ny=Math.round(ground+(point.y()-1.5f)*k);
                        double oldHeight=com.fpe.entity.characters.ZombieAuCharacter.Role.byId(name).height*.7;
                        int ox=(int)Math.round(Preview.FW/2.0-.5*Math.sin(angle)*k);
                        int oy=(int)Math.round(ground+(.001-oldHeight)*k);
                        graphics.setColor(new Color(255,85,85));graphics.drawOval(ox-4,oy-4,8,8);
                        graphics.setColor(new Color(255,215,70));graphics.drawOval(nx-4,ny-4,8,8);
                        graphics.drawLine(nx-6,ny,nx+6,ny);graphics.drawLine(nx,ny-6,nx,ny+6);
                        graphics.dispose();frames.add(image);
                    }
                    System.out.println(name + "/" + ability + "/" + tick + " position=" + position + " native axis=" + axis);
                }
            }
        }
        if (Arrays.asList(args).contains("--check")) {
            if (!Files.exists(output) || !JsonParser.parseString(Files.readString(output)).equals(document))
                throw new IllegalStateException("Gun poses are stale; run exportGunPoses");
            System.out.println("Gun poses match native models and animations");
        } else {
            Files.createDirectories(output.getParent());
            Files.writeString(output, new GsonBuilder().setPrettyPrinting().create().toJson(document) + "\n", StandardCharsets.UTF_8);
        }
        if(preview) {
            var sheet=new BufferedImage(Preview.FW*5,Preview.FH*2+24,BufferedImage.TYPE_INT_RGB);
            var graphics=sheet.createGraphics();graphics.setColor(new Color(38,40,50));graphics.fillRect(0,0,sheet.getWidth(),sheet.getHeight());
            graphics.setColor(Color.WHITE);graphics.drawString("YELLOW: native muzzle / RED: previous chest origin (headless diagnostic)",8,16);
            for(int i=0;i<frames.size();i++)graphics.drawImage(frames.get(i),i%5*Preview.FW,24+i/5*Preview.FH,null);
            graphics.dispose();Path image=Path.of("docs/preview/pistol-muzzle-alignment.png");Files.createDirectories(image.getParent());
            ImageIO.write(sheet,"png",image.toFile());
        }
    }
    private static double round(double value) { return Math.round(value * 1_000_000) / 1_000_000.0; }
}
