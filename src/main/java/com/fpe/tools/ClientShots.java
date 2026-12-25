package com.fpe.tools;

import java.util.ArrayList;
import java.util.List;

import com.fpe.FpeMod;
import com.fpe.entity.FpeEntity;
import com.fpe.entity.MotionArts;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Dev only: drives a real client and saves screenshots to run/screenshots/fpe.
 * ./gradlew runClient -Pshots="miss_circle:sweep,alice:#death,fen:#idle"   (headless: xvfb-run -a ./gradlew ...)
 * Each entry spawns the character on a flat world and shoots every other tick of the ability; #idle, #walk, #fight and #death are built in.
 */
public final class ClientShots {
    private static final List<String[]> SCENES = new ArrayList<>();
    static { for (String s : System.getProperty("fpe.shots", "").split(",")) if (s.contains(":")) SCENES.add(s.split(":")); }

    private static int scene, clock = -1, shot, frames, warm;
    private static long started;
    private static boolean asked, ready;
    private static String pending;
    private static volatile int id;
    private static volatile int length = 40;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.phase != TickEvent.Phase.END) return;
        if (!asked) { if (mc.screen instanceof TitleScreen) { asked = true; open(mc); } return; }
        if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) return;
        if (!ready) { if (++warm == 1) mc.setScreen(null); if (warm < 60) return; ready = true; mc.setScreen(null); mc.options.pauseOnLostFocus = false; mc.options.renderDistance().set(4); mc.gui.getChat().clearMessages(false); mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN); prepare(mc.getSingleplayerServer()); return; }
        if (scene >= SCENES.size()) { mc.stop(); return; }
        String what = SCENES.get(scene)[1];
        clock++;
        if (clock == 0) { mc.getSingleplayerServer().execute(() -> stage(mc.getSingleplayerServer(), SCENES.get(scene)[0], what)); started = System.nanoTime(); frames = 0; }
        int from = what.equals("#walk") ? 4 : 40;
        if (clock == from) { mc.getSingleplayerServer().execute(() -> act(mc.getSingleplayerServer(), what)); shot = 0; }
        if (clock >= from && (clock - from) % 2 == 0) pending = SCENES.get(scene)[0] + "_" + what.replace("#", "") + "_" + String.format("%02d", shot++);
        if (clock > from + length + 6) {
            System.out.printf("SHOTS %s %s %.1f fps%n", SCENES.get(scene)[0], what, frames / ((System.nanoTime() - started) / 1e9));
            scene++; clock = -1;
        }
    }

    @SubscribeEvent
    public static void frame(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        frames++;
        if (pending == null) return;
        Minecraft mc = Minecraft.getInstance();
        java.io.File dir = new java.io.File(mc.gameDirectory, "screenshots/fpe");
        dir.mkdirs();
        Screenshot.grab(mc.gameDirectory, "fpe/" + pending + ".png", mc.getMainRenderTarget(), c -> { });
        pending = null;
    }

    private static void open(Minecraft mc) {
        GameRules rules = new GameRules();
        mc.createWorldOpenFlows().createFreshLevel("fpe_shots_" + System.currentTimeMillis(), new LevelSettings("fpe_shots", GameType.CREATIVE, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT),
                new WorldOptions(1, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions());
    }

    private static void prepare(MinecraftServer s) {
        s.execute(() -> {
            for (String c : new String[] {"gamerule doMobSpawning false", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "time set 3000", "weather clear", "gamemode spectator @a", "tp @a 3.7 -58.0 3.9 facing 0.1 -58.7 0.9"})
                s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), c);
        });
    }

    private static void stage(MinecraftServer s, String who, String what) {
        ServerLevel l = s.overworld();
        List<Entity> old = new ArrayList<>();
        l.getAllEntities().forEach(old::add);
        for (Entity x : old) if (!(x instanceof net.minecraft.world.entity.player.Player)) x.discard();
        FpeEntity f = (FpeEntity) BuiltInRegistries.ENTITY_TYPE.get(new ResourceLocation(FpeMod.MODID, who)).create(l);
        boolean walk = what.equals("#walk"), fight = what.equals("#fight");
        f.moveTo(walk ? -2 : 0, -60, walk ? 2.4 : 0, 0, 0);
        f.setNoAi(!walk && !fight);
        l.addFreshEntity(f);
        id = f.getId();
        length = what.equals("#death") ? FpeEntity.DEATH_TICKS : fight ? 120 : 30;
        for (var a : f.abilities()) if (a.id.equals(what)) length = a.duration;
        Mob dummy = EntityType.IRON_GOLEM.create(l);
        dummy.moveTo(walk ? 7 : 0, -60, walk ? -8.4 : moves(what) ? 4.5 : 2.6, 180, 0);
        dummy.setNoAi(true);
        dummy.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        if (walk || fight || !what.startsWith("#")) { l.addFreshEntity(dummy); f.setTarget(dummy); }
    }

    private static boolean moves(String what) { return what.equals(MotionArts.RUSH) || what.equals(MotionArts.DROP); }

    private static void act(MinecraftServer s, String what) {
        if (!(s.overworld().getEntity(id) instanceof FpeEntity f)) return;
        if (moves(what)) f.setNoAi(false); // a body without AI cannot dash or leap
        if (what.equals("#death")) f.kill();
        else if (what.equals("#hurt")) f.hurt(f.damageSources().generic(), 1);
        else if (!what.startsWith("#") && !f.forceAbility(what)) System.out.println("SHOTS cannot start " + what);
    }
}
