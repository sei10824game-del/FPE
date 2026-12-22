package com.fpe.entity;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import com.fpe.entity.characters.ZombieAuCharacter;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Compact native-model pose samples; safe to load on a dedicated server. */
public final class GunMuzzles {
    private GunMuzzles() {}
    private record Profile(String crc, Map<String,Map<Integer,Vec3>> shots) {}
    private static final Map<String,Profile> PROFILES=load();
    private static Map<String,Profile> load() {
        try(var input=GunMuzzles.class.getResourceAsStream("/data/fpe/gun_muzzles.json")) {
            if(input==null)throw new IllegalStateException("Missing gun muzzle samples");
            var document=JsonParser.parseReader(new InputStreamReader(input,StandardCharsets.UTF_8)).getAsJsonObject();
            if(document.get("version").getAsInt()!=1)throw new IllegalStateException("Unknown muzzle format");
            Map<String,Profile> profiles=new HashMap<>();
            for(var entry:document.getAsJsonObject("profiles").entrySet()) {
                JsonObject p=entry.getValue().getAsJsonObject();Map<String,Map<Integer,Vec3>> moves=new HashMap<>();
                for(var move:p.getAsJsonObject("shots").entrySet()) {
                    Map<Integer,Vec3> points=new HashMap<>();
                    for(var sample:move.getValue().getAsJsonObject().entrySet()) {
                        var a=sample.getValue().getAsJsonArray();
                        if(a.size()!=3)throw new IllegalStateException("Invalid muzzle point");
                        var v=new Vec3(a.get(0).getAsDouble(),a.get(1).getAsDouble(),a.get(2).getAsDouble());
                        if(!Double.isFinite(v.x)||!Double.isFinite(v.y)||!Double.isFinite(v.z)
                            ||Math.abs(v.x)>2||v.y<0||v.y>4||Math.abs(v.z)>3)
                            throw new IllegalStateException("Muzzle point outside character bounds");
                        points.put(Integer.parseInt(sample.getKey()),v);
                    }
                    moves.put(move.getKey(),Map.copyOf(points));
                }
                profiles.put(entry.getKey(),new Profile(p.get("model_crc32").getAsString(),Map.copyOf(moves)));
            }
            return Map.copyOf(profiles);
        } catch(Exception ex) {
            org.slf4j.LoggerFactory.getLogger(GunMuzzles.class).error("Cannot load native pistol muzzle poses; pistol shots disabled",ex);
            return Map.of();
        }
    }
    public static String modelCrc(String role) {
        Profile p=PROFILES.get(role);return p==null?"":p.crc;
    }
    public static Optional<Vec3> position(ZombieAuCharacter actor,String ability,int tick) {
        Profile p=PROFILES.get(actor.role().id);if(p==null)return Optional.empty();
        Vec3 local=p.shots.getOrDefault(ability,Map.of()).get(tick);
        if(local==null)return Optional.empty();
        Vec3 forward=Vec3.directionFromRotation(0,actor.yBodyRot);
        Vec3 right=new Vec3(-forward.z,0,forward.x);
        return Optional.of(actor.position().add(right.scale(local.x)).add(0,local.y,0).add(forward.scale(local.z)));
    }
    public static boolean clear(ZombieAuCharacter actor,Vec3 muzzle) {
        Vec3 anchor=actor.position().add(0,actor.getBbHeight()*.7,0);
        var trace=actor.level().clip(new ClipContext(anchor,muzzle,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,actor));
        if(trace.getType()!=HitResult.Type.MISS)return false;
        return !actor.level().getBlockCollisions(actor,new AABB(muzzle,muzzle).inflate(.06)).iterator().hasNext();
    }
}
