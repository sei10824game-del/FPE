package com.fpe.entity;

import javax.annotation.Nullable;

import com.fpe.entity.characters.*;
import com.fpe.registry.ModEffects;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * One short movement inside an existing recovery, never an ability or an extra attack.
 * On the server each impulse is relative to the current line to the original opponent.
 * Ordinary mob travel still handles gravity, block collision and friction.
 */
public final class CombatFootwork {
    public enum Style {
        NONE(0), ORBIT(17), FEINT(16), CUTBACK(15), VEIL(12), SIGHT(16),
        GUARD(15), STALK(14), WING(16), STAGGER(15), PIVOT(16), SLIP(8);

        public final int ticks;
        Style(int ticks) { this.ticks = ticks; }

        public static Style of(FpeEntity e) {
            if (e instanceof ZombieAuCharacter z) return switch (z.role()) {
                case SURVIVOR_GRACE, SURVIVOR_LIZZY, SURVIVOR_SASHA, SURVIVOR_BUBBLE, SURVIVOR_DEMI -> SIGHT;
                case SURVIVOR_BLOOMIE, SURVIVOR_RILEY, SURVIVOR_OLIVER -> CUTBACK;
                case SURVIVOR_ALICE -> VEIL;
                case SURVIVOR_THAVEL -> FEINT;
                case SURVIVOR_CIRCLE, SURVIVOR_KEVIN -> GUARD;
                case ZOMBIE_SKELL, ZOMBIE_ZIP -> WING;
                case ZOMBIE_ABBIE, ZOMBIE_CUBBIE -> PIVOT;
                default -> STAGGER;
            };
            if (e instanceof PaperblightHost host) return switch (host.role()) {
                case ZIP -> WING;
                case CLAIRE -> VEIL;
                case THAVEL, LANA -> FEINT;
                case OLIVER -> CUTBACK;
                case EDWARD -> STAGGER;
            };
            if (e instanceof Paperblight) return e.getVariant() == 2 ? WING : e.getVariant() == 1 ? VEIL : STAGGER;
            if (e instanceof Alice || e instanceof DangerAlice || e instanceof GreenAlice)
                return e.getStance() != 0 ? STALK : e.getVariant() == 0 ? VEIL : PIVOT;
            if (e instanceof MissCircle || e instanceof GreenCircle || e instanceof RedCircle) return ORBIT;
            if (e instanceof MissThavel || e instanceof GreenThavel || e instanceof MutantLana) return FEINT;
            if (e instanceof MissBloomie || e instanceof GreenBloomie || e instanceof Riley
                    || e instanceof HanselJuvenile || e instanceof MutantAbbie) return CUTBACK;
            if (e instanceof DangerBloomie || e instanceof DangerThavel || e instanceof DanielBarrel) return SIGHT;
            if (e instanceof MutantEngel || e instanceof CrazyOne) return VEIL;
            if (e instanceof InfectedZip) return WING;
            if (e instanceof LordHansel || e instanceof InsanityCircle || e instanceof MutantBubble) return PIVOT;
            if (e instanceof Aiden || e instanceof InfectedBloomie) return GUARD;
            return STALK;
        }
    }

    // One update on entry and one on exit. The world clock also works for clients joining mid-step.
    private static final Style[] STYLES = Style.values();
    public static Style style(int packed) { return STYLES[packed & 15]; }
    public static int side(int packed) { return (packed & 16) == 0 ? 1 : -1; }
    public static float progress(int packed, long time, float partial) {
        int elapsed = (short) (time - (packed >>> 16));
        return Mth.clamp((elapsed + partial) / Math.max(1, packed >> 5 & 31), 0, 1);
    }

    private Style active = Style.NONE;
    @Nullable private LivingEntity opponent;
    private int side, tick, length, nextSlip;
    private double floor;
    private Vec3 issued;
    private boolean spent;

    boolean moving() { return active != Style.NONE; }

    void beforeTravel(FpeEntity e) {
        if (moving() && (!free(e) || opponent == null || e.getTarget() != opponent
                || !FpeUtil.canHurt(e, opponent))) stop(e);
    }

    void stop(FpeEntity e) {
        if (!moving()) return;
        // Withdraw only an unconsumed step. A later hit, launch or pull owns its own impulse.
        if (e.getDeltaMovement() == issued)
            e.setDeltaMovement(0, active == Style.WING && tick == 3 ? 0 : issued.y, 0);
        issued = null;
        active = Style.NONE;
        opponent = null;
        e.syncStep(0);
    }

    void reset(FpeEntity e) {
        stop(e);
        spent = false;
    }

    private static boolean free(FpeEntity e) {
        return e.isAlive() && !e.isNoAi() && !e.isBusy() && !e.isPassenger() && !e.isInWaterOrBubble()
                && !e.isInLava() && !e.hasEffect(ModEffects.ROOTED.get()) && !e.isNoGravity()
                && e.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0 && e.hurtTime == 0;
    }

    void recover(FpeEntity e, @Nullable LivingEntity target, int rest) {
        if (rest <= 0 || target == null || !free(e) || (moving() && opponent != target)
                || Math.abs(e.getY() - target.getY()) > 1.75 || (!e.onGround() && active != Style.WING)) {
            stop(e);
            return;
        }
        double distance = e.position().subtract(target.position()).horizontalDistance();
        if (distance < .55 || distance > Math.max(6.5, e.preferredDistance() + 2.5) || !e.hasLineOfSight(target)) {
            stop(e);
            return;
        }
        if (!moving() && (spent || rest < 6)) return;
        Vec3 ahead = target.position().subtract(e.position()).multiply(1, 0, 1).normalize();
        Vec3 right = new Vec3(-ahead.z, 0, ahead.x);
        Style style = Style.of(e);
        boolean agile = style == Style.SIGHT || style == Style.CUTBACK || style == Style.VEIL;
        int dodge = 0;
        if (agile && rest >= Style.SLIP.ticks && e.tickCount >= nextSlip && e.tickCount % 2 == 0
                && e.getBbWidth() < 1.4f) dodge = incoming(e, right);
        if (dodge != 0 || !moving()) {
            Style chosen = dodge != 0 ? Style.SLIP : style;
            if (rest > chosen.ticks && dodge == 0) return;
            if (chosen == Style.WING && rest < 10) chosen = Style.ORBIT;
            int first = dodge != 0 ? dodge : chooseSide(e, target, right, chosen);
            floor = e.getY();
            double probe = chosen == Style.SLIP ? 1.65 : chosen == Style.PIVOT ? .65 : 1.1;
            if (!clear(e, right.scale(first * probe), chosen == Style.WING)) {
                first = -first;
                if (!clear(e, right.scale(first * probe), chosen == Style.WING)) {
                    spent = true;
                    stop(e);
                    return;
                }
            }
            e.getNavigation().stop();
            e.setXxa(0);
            e.setZza(0);
            opponent = target;
            side = first;
            active = chosen;
            tick = 0;
            length = Math.min(rest, chosen.ticks);
            spent = true;
            e.syncStep(((int)e.level().getGameTime() << 16) | length << 5 | (side < 0 ? 16 : 0) | active.ordinal());
            if (active == Style.SLIP) nextSlip = e.tickCount + 80;
        }
        e.snapFace(target);
        drive(e, ahead, right, distance);
    }

    // Open the flank for a partner, then prefer the outside of the opponent's trajectory.
    private int chooseSide(FpeEntity e, LivingEntity t, Vec3 right, Style chosen) {
        int lead = chosen == Style.CUTBACK ? -1 : 1;
        double nearest = 25, partner = 0;
        for (FpeEntity ally : e.level().getEntitiesOfClass(FpeEntity.class, e.getBoundingBox().inflate(5, 2, 5))) {
            if (ally == e || !ally.isAlive() || ally.getTarget() != t || !FpeUtil.isAlly(e, ally)) continue;
            Vec3 offset = ally.position().subtract(e.position());
            double d2 = offset.horizontalDistanceSqr(), projection = offset.dot(right);
            if (d2 < nearest && Math.abs(projection) > .28) {
                nearest = d2;
                partner = projection;
            }
        }
        if (partner != 0) return partner > 0 ? -lead : lead;
        double lateral = t.getDeltaMovement().dot(right);
        if (Math.abs(lateral) > .09) return lateral > .09 ? -lead : lead;
        if (side != 0) return -side;
        return (e.getId() & 1) == 0 ? 1 : -1;
    }

    /** Only a hostile shot on a collision course, with enough warning to move. No immunity frames. */
    private static int incoming(FpeEntity e, Vec3 right) {
        AABB box = e.getBoundingBox().inflate(.16);
        double soonest = 7;
        int dodge = 0;
        for (Projectile p : e.level().getEntitiesOfClass(Projectile.class, box.inflate(10, 4, 10))) {
            if (!(p instanceof AbstractArrow || p instanceof FpeProjectile)
                    || !(p.getOwner() instanceof LivingEntity shooter) || !FpeUtil.canHurt(shooter, e)
                    || e.isAlliedTo(shooter) || !FpeUtil.canHurt(e, shooter)) continue;
            Vec3 v = p.getDeltaMovement();
            if (v.horizontalDistanceSqr() < .09 || Math.abs(v.dot(right)) > .72 * v.horizontalDistance()) continue;
            Vec3 from = p.position();
            var hit = box.clip(from, from.add(v.scale(soonest)));
            if (hit.isEmpty()) continue;
            double eta = from.distanceTo(hit.get()) / v.length();
            if (eta < 2 || eta >= soonest) continue;
            if (e.level().clip(new ClipContext(from, hit.get(), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS) continue;
            soonest = eta;
            dodge = hit.get().subtract(e.position()).dot(right) >= 0 ? -1 : 1;
        }
        return dodge;
    }

    private static double pulse(double t, double start, double end) {
        return t <= start || t >= end ? 0 : Math.sin(Math.PI * (t - start) / (end - start));
    }

    private void drive(FpeEntity e, Vec3 ahead, Vec3 right, double distance) {
        if (tick >= length) {
            stop(e);
            return;
        }
        double t = (tick + .5) / length;
        double carry = pulse(t, 0, 1);
        double reach = e.preferredDistance();
        if (e instanceof ZombieAuCharacter z && z.role().medic()) reach = 3.15;
        double gap = distance - Math.max(reach, e.getBbWidth() * .65 + .8);
        double close = Mth.clamp(gap * .19, -.23, .21);
        double forward, lateral;
        boolean hop = false;
        switch (active) {
            case ORBIT -> {
                forward = (close + .017) * carry;
                lateral = .285 * carry;
            }
            case FEINT -> { // Show the leading claw, draw back, step through.
                forward = close * .72 * carry + .165 * pulse(t, 0, .26)
                        - .26 * pulse(t, .25, .60) + .23 * pulse(t, .64, .98);
                lateral = .19 * pulse(t, .17, .71) - .085 * pulse(t, .73, 1);
            }
            case CUTBACK -> {
                double plant = pulse(t, 0, .36), cross = pulse(t, .38, .97);
                forward = close * carry - .16 * plant + .11 * cross;
                lateral = .27 * plant - .39 * cross;
            }
            case VEIL -> {
                double sweep = pulse(t, .07, .90);
                forward = close * carry + .16 * sweep * Math.cos(t * Math.PI);
                lateral = .46 * sweep;
            }
            case SIGHT -> { // Two steps, then settle the sights before a shot.
                double beat = pulse(t, 0, .44) + .73 * pulse(t, .46, .80);
                forward = Math.min(close, .06) * beat;
                lateral = .23 * beat;
            }
            case GUARD -> {
                forward = close * carry + .21 * pulse(t, .34, .85);
                lateral = .13 * pulse(t, 0, .39);
            }
            case STALK -> {
                forward = close * carry - .11 * pulse(t, 0, .38) + .33 * pulse(t, .5, .96);
                lateral = .14 * pulse(t, 0, .37) + .22 * pulse(t, .48, .98);
            }
            case WING -> {
                forward = close * carry - .14 * pulse(t, 0, .55) + .09 * pulse(t, .55, 1);
                lateral = .31 * pulse(t, .08, .96);
                hop = tick == 2;
            }
            case STAGGER -> {
                double drag = pulse(t, 0, .30), surge = pulse(t, .48, .96);
                forward = close * carry + .16 * surge;
                lateral = -.125 * drag + .26 * surge;
            }
            case PIVOT -> {
                forward = .68 * close * carry;
                lateral = .155 * pulse(t, .21, .85);
            }
            case SLIP -> {
                forward = -.065 * carry;
                lateral = .445 * pulse(t, 0, .78);
            }
            default -> { return; }
        }

        double speed = Mth.clamp(e.getAttributeValue(Attributes.MOVEMENT_SPEED)
                / Math.max(.01, e.getAttributeBaseValue(Attributes.MOVEMENT_SPEED)), 0, 1.12);
        Vec3 move = ahead.scale(forward).add(right.scale(lateral * side)).scale(speed);
        if (!clear(e, move.scale(e.onGround() && !hop ? 1.9 : 2.7), active == Style.WING)) {
            e.setDeltaMovement(0, e.getDeltaMovement().y, 0);
            stop(e);
            return;
        }
        e.setDeltaMovement(move.x, hop ? .255 : e.getDeltaMovement().y, move.z);
        issued = e.getDeltaMovement();
        e.hasImpulse = true;
        if (hop) FpeUtil.sound(e, SoundEvents.PHANTOM_FLAP, .6f, 1.24f);
        if (active == Style.SLIP && tick == 1) FpeUtil.sound(e, SoundEvents.PLAYER_ATTACK_WEAK, .48f, 1.46f);
        tick++;
    }

    /** Test the swept body and ground under the route, including narrow gaps. */
    private boolean clear(FpeEntity e, Vec3 path, boolean wing) {
        AABB box = e.getBoundingBox().move(0, floor - e.getY(), 0);
        if (!e.level().noCollision(e, box.expandTowards(path).expandTowards(0, wing ? .68 : 0, 0))) return false;
        int count = Math.max(1, Mth.ceil(path.length() / .36));
        for (int i = 1; i <= count; i++) {
            double x = e.getX() + path.x * i / count, z = e.getZ() + path.z * i / count;
            BlockPos feet = BlockPos.containing(x, floor + .02, z);
            if (!e.level().getFluidState(feet).isEmpty() || e.level().getBlockState(feet).is(net.minecraft.tags.BlockTags.FIRE))
                return false;
            AABB support = new AABB(x - .1, floor - .24, z - .1, x + .1, floor + .01, z + .1);
            if (!e.level().getBlockCollisions(e, support).iterator().hasNext()) return false;
        }
        return true;
    }
}
