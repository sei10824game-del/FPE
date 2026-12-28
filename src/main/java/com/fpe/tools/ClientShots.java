package com.fpe.tools;

import java.util.ArrayList;
import java.util.List;

import com.fpe.FpeMod;
import com.fpe.entity.CombatFootwork;
import com.fpe.entity.CombatTechniques;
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
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Dev only: drives a real client and saves screenshots to run/shots/screenshots/fpe.
 * ./gradlew runClient -Pshots="miss_circle:sweep,alice:#death,fen:#idle"   (headless: xvfb-run -a ./gradlew ...)
 * Each entry spawns the character on a flat world and shoots every other tick of the ability; #idle, #walk, #fight and #death are built in.
 * "fen+alice+riley:#line" stands them next to a husk (1.95 blocks) before a wall with one stripe per block, to compare heights.
 * "#turn" holds the front, three-quarter, side and back views for a material/pose inspection.
 * "#orbit" moves from the front to a three-quarter view. Use -PshotStep=1 for a frame every tick.
 * "#face" inspects the expression from the front and a shallow side angle.
 * "#step" observes natural opening footwork. "#arrow" fires a live arrow during that opening.
 * "#pair" stages the selected teacher alongside Thavel, both with one target.
 */
public final class ClientShots {
    private static final List<String[]> SCENES = new ArrayList<>();
    private static final int FRAME_STEP = Math.max(1, Integer.getInteger("fpe.shotStep", 2));
    private static final int[] VIEWS = {0, 40, 90, 180};
    static { for (String s : System.getProperty("fpe.shots", "").split(",")) if (s.contains(":")) SCENES.add(s.split(":")); }

    private static int scene, clock = -1, shot, frames, warm;
    private static long started;
    private static boolean asked, ready;
    private static String pending;
    private static volatile int id;
    private static volatile int partnerId;
    private static volatile int length = 40;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.phase != TickEvent.Phase.END) return;
        if (!asked) { if (mc.screen instanceof TitleScreen) { asked = true; open(mc); } return; }
        if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) return;
        if (!ready) { if (++warm == 1) mc.setScreen(null); if (warm < 60) return; ready = true; mc.setScreen(null); mc.options.pauseOnLostFocus = false; mc.options.hideGui = true; mc.options.renderDistance().set(4); mc.gui.getChat().clearMessages(false); mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN); prepare(mc.getSingleplayerServer()); return; }
        if (scene >= SCENES.size()) { mc.stop(); return; }
        String what = SCENES.get(scene)[1];
        clock++;
        String who = SCENES.get(scene)[0];
        if (clock == 0) { mc.getSingleplayerServer().execute(() -> stage(mc.getSingleplayerServer(), who, what)); started = System.nanoTime(); frames = 0; }
        boolean face = what.equals("#face");
        int from = what.equals("#walk") || steps(what) ? 4 : face ? 18 : 40;
        int elapsed = clock - from;
        boolean orbit = what.equals("#orbit");
        if (elapsed >= 0 && elapsed < 64 && (orbit || face && (elapsed == 0 || elapsed == 16)
                || what.equals("#turn") && elapsed % 16 == 0)) {
            double angle = Math.toRadians(orbit ? 19 - 32 * Math.cos(Math.PI * elapsed / 63)
                    : face ? elapsed == 0 ? 0 : 29 : VIEWS[elapsed / 16]);
            MinecraftServer server = mc.getSingleplayerServer();
            server.execute(() -> {
                Entity model = server.overworld().getEntity(id);
                if (model == null) return;
                double h = model.getBbHeight();
                double distance = h * (face ? .75 : who.equals("paperblight@2") ? 2.84 : 2.24);
                // Use exact decimal coordinates. "facing 0 y 0" targets the centre of block (0,0).
                double y = model.getY() + h * (face ? .87 : .57) - 1.62;
                run(server, String.format(java.util.Locale.ROOT, "tp @a %.4f %.4f %.4f %.4f 0",
                        model.getX() + distance * Math.sin(angle), y, model.getZ() + distance * Math.cos(angle),
                        180 - Math.toDegrees(angle)));
            });
        }
        if (clock == from) { mc.getSingleplayerServer().execute(() -> act(mc.getSingleplayerServer(), what)); shot = 0; }
        if (steps(what) && elapsed >= 0 && elapsed <= 38) {
            MinecraftServer server = mc.getSingleplayerServer();
            server.execute(() -> traceStep(server.overworld(), who, what, elapsed));
        }
        if (what.equals(CombatTechniques.BOOK) && elapsed == 11) {
            MinecraftServer server = mc.getSingleplayerServer();
            server.execute(() -> {
                if (server.overworld().getEntity(id) instanceof FpeEntity f && f.getTarget() instanceof Mob foe)
                    foe.doHurtTarget(f);
            });
        }
        if (elapsed >= 0 && elapsed % FRAME_STEP == 0) pending = who + "_" + what.replace("#", "") + "_" + String.format("%02d", shot++);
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
        run(s, "fill -16 -60 -3 16 -48 -3 minecraft:air");
        boolean line = what.equals("#line");
        boolean portrait = what.equals("#turn") || what.equals("#orbit") || what.equals("#face");
        boolean close = who.equals("paperblight_claire") && what.equals("eye_ray");
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().options.fov().set(line || close ? 30 : portrait ? 34 : 70));
        if (line) { line(s, l, who.split("\\+")); return; }
        FpeEntity f = (FpeEntity) make(l, who);
        float k = Math.max(1, f.getBbHeight() / 3); // step back for giants
        run(s, String.format("tp @a %.2f %.2f %.2f facing %.2f %.2f %.2f", 3.7 * k, -60 + 2 * k, 3.9 * k, 0.1 * k, -60 + 1.3 * k, 0.9 * k));
        if (close) run(s, "tp @a 2.65 -59.5 2.75 facing 0.0 -60.03 0.50");
        double spacing = switch (what) {
            case CombatTechniques.RIM, CombatTechniques.CROSS -> 3.5;
            case CombatTechniques.BEATS -> 3;
            case CombatTechniques.DRAFT -> 4.4;
            case CombatTechniques.LIFT -> 2.25;
            case CombatTechniques.BOOK -> 1.82;
            default -> 0;
        };
        if (spacing > 0) {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().options.fov().set(50));
            // Command-facing uses the feet anchor. Offset the aim by spectator eye height.
            run(s, switch (what) {
                case CombatTechniques.DRAFT -> "tp @a 6.0 -56.95 5.6 facing 0.0 -59.45 1.64";
                case CombatTechniques.CROSS -> "tp @a 3.85 -55.85 6.75 facing 0.0 -60.81 2.03";
                case CombatTechniques.BEATS -> "tp @a 2.69 -56.9 7.10 facing 0.0 -60.12 1.81";
                case CombatTechniques.BOOK -> "tp @a 3.01 -59.55 2.57 facing 0.0 -60.49 0.90";
                case CombatTechniques.LIFT -> "tp @a 5.76 -57.99 3.79 facing 0.0 -59.46 1.09";
                default -> "tp @a 5.49 -57.25 5.01 facing 0.0 -59.77 1.69";
            });
        }
        boolean walk = what.equals("#walk"), fight = what.equals("#fight");
        f.moveTo(walk ? -2 : 0, -60, walk ? 2.4 : 0, 0, 0);
        f.setNoAi(!walk && !fight);
        l.addFreshEntity(f);
        id = f.getId();
        length = what.equals("#death") ? FpeEntity.DEATH_TICKS : fight ? 120
                : what.equals("#face") ? 32 : portrait ? 64 : 30;
        if (steps(what)) {
            length = 29;
            double range = what.equals("#arrow") ? 5.4 : Math.max(2.75, Math.min(5, f.preferredDistance() + .42));
            f.setTarget(trainingPartner(l, 0, range));
            f.getRandom().setSeed(20261228L);
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().options.fov().set(46));
            if (what.equals("#pair")) {
                f.moveTo(-1.1, -60, 0, -17, 0);
                var ally = (FpeEntity)make(l, "miss_thavel");
                ally.moveTo(1.1, -60, 0, 17, 0);
                ally.setNoAi(true);
                ally.getRandom().setSeed(20261228L);
                l.addFreshEntity(ally);
                ally.setTarget(f.getTarget());
                partnerId = ally.getId();
                run(s, "tp @a 0.0 -54.8 8.85 facing 0.0 -60.60 1.66");
                return;
            }
            double scale = Math.max(.84, f.getBbHeight() / 3.8);
            run(s, String.format(java.util.Locale.ROOT, "tp @a %.3f %.3f %.3f facing 0.0 %.3f %.3f",
                    5.45 * scale, -60 + 2.10 * scale, range * .53 + 5.19 * scale, -61.15 + 1.43 * scale, range * .36));
            return;
        }
        for (var a : f.abilities()) if (a.id.equals(what)) length = a.duration;
        if (spacing > 0) {
            Mob partner = trainingPartner(l, 0, spacing);
            if (what.equals(CombatTechniques.LIFT) || what.equals(CombatTechniques.DRAFT)
                    || what.equals(CombatTechniques.RIM)) {
                partner.setNoAi(false);
                partner.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            }
            f.setTarget(partner);
            if (what.equals(CombatTechniques.BEATS)) {
                trainingPartner(l, -2.24, 2.5);
                trainingPartner(l, 2.24, 2.5);
            }
            return;
        }
        Mob dummy = EntityType.IRON_GOLEM.create(l);
        dummy.moveTo(walk ? 7 : 0, -60, walk ? -8.4 : moves(what) ? 4.5 : 2.6, 180, 0);
        dummy.setNoAi(true);
        dummy.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        if (walk || fight || !what.startsWith("#")) { l.addFreshEntity(dummy); f.setTarget(dummy); }
    }

    /** A grounded opponent that can actually be launched, pulled or turned aside. Only in the shot world. */
    private static Mob trainingPartner(ServerLevel level, double x, double z) {
        Mob mob = EntityType.HUSK.create(level);
        mob.moveTo(x, -60, z, 180, 0);
        mob.setNoAi(true);
        mob.setYHeadRot(180);
        mob.setYBodyRot(180);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        mob.setHealth(200);
        level.addFreshEntity(mob);
        return mob;
    }

    private static void run(MinecraftServer s, String command) { s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), command); }

    private static void line(MinecraftServer s, ServerLevel l, String[] who) {
        List<Mob> row = new ArrayList<>();
        row.add(EntityType.HUSK.create(l));
        for (String w : who) row.add(make(l, w));
        double wide = 0, x = 0;
        for (Mob m : row) wide += gap(m);
        for (Mob m : row) {
            m.moveTo(x + gap(m) / 2 - wide / 2, -60, 0, 0, 0); m.setYHeadRot(0); m.setYBodyRot(0); x += gap(m);
            m.setNoAi(true); l.addFreshEntity(m);
        }
        for (int y = 0; y < 12; y++) run(s, "fill -16 " + (y - 60) + " -3 16 " + (y - 60) + " -3 minecraft:" + (y % 2 == 0 ? "light_blue" : "cyan") + "_concrete");
        double far = Math.max(wide, 9) * 1.1;
        double eye = -60 + far * 0.24 - 1.62;
        run(s, String.format("tp @a 0 %.2f %.2f facing 0 %.2f 0", eye, far, eye));
        length = 4;
    }

    /** "id" or "id@form" */
    private static Mob make(ServerLevel l, String who) {
        String[] p = who.split("@");
        Mob m = (Mob) BuiltInRegistries.ENTITY_TYPE.get(new ResourceLocation(FpeMod.MODID, p[0])).create(l);
        if (p.length > 1) { ((FpeEntity) m).setVariant(Integer.parseInt(p[1])); m.refreshDimensions(); }
        return m;
    }

    private static double gap(Mob m) { return Math.max(1.7, m.getBbHeight() * 0.62); }

    private static boolean steps(String what) {
        return what.equals("#step") || what.equals("#arrow") || what.equals("#pair");
    }

    private static void traceStep(ServerLevel level, String who, String what, int t) {
        if (!(level.getEntity(id) instanceof FpeEntity f)) return;
        if (t == 6 && what.equals("#arrow") && f.getTarget() instanceof Mob foe) {
            Arrow arrow = new Arrow(level, foe);
            arrow.setPos(foe.getX(), foe.getY() + 1.32, foe.getZ() - .55);
            arrow.shoot(f.getX() - arrow.getX(), .52, f.getZ() - arrow.getZ(), .83f, 0);
            level.addFreshEntity(arrow);
        }
        if (what.equals("#pair") && level.getEntity(partnerId) instanceof FpeEntity ally)
            tracePosition(level, ally, "miss_thavel", what, t);
        tracePosition(level, f, who, what, t);
    }

    private static void tracePosition(ServerLevel level, FpeEntity f, String who, String what, int t) {
        int step = f.combatStep();
        System.out.printf(java.util.Locale.ROOT, "STYLE %s %s %02d %s %.3f %.3f %.3f %.3f %.1f %s%n",
                who, what, t, CombatFootwork.style(step), f.getX(), f.getY(), f.getZ(),
                step == 0 ? 0 : CombatFootwork.progress(step, level.getGameTime(), 0), f.getHealth(), f.currentAbilityId());
    }

    private static boolean moves(String what) { return what.equals(MotionArts.RUSH) || what.equals(MotionArts.DROP); }

    private static void act(MinecraftServer s, String what) {
        if (!(s.overworld().getEntity(id) instanceof FpeEntity f)) return;
        if (moves(what) || steps(what)) f.setNoAi(false); // a body without AI cannot dash or leap
        if (what.equals("#pair") && s.overworld().getEntity(partnerId) instanceof FpeEntity ally) ally.setNoAi(false);
        if (what.equals("#death")) f.kill();
        else if (what.equals("#hurt")) f.hurt(f.damageSources().generic(), 1);
        else if (!what.startsWith("#") && !f.forceAbility(what)) System.out.println("SHOTS cannot start " + what);
    }
}
