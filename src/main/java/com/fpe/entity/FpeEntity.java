package com.fpe.entity;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Base of every FPE character. Subclasses only declare attributes + abilities
 * (override {@link #registerAbilities}); AI, target selection, ability scheduling and animation
 * syncing are handled here.
 */
public abstract class FpeEntity extends Monster {
    public static final int DEATH_TICKS = 40;

    /** Which side a character is on; see {@link #hostile}. FPE characters fight members of hostile factions. */
    public enum Faction { MISS, DANGER, INFECTED, ALICE, DANGER_ALICE, STUDENT, GREEN_TEACHER, MUTANT, OUTSIDER, WILD, INSANITY, PAPERBLIGHT, PAPERBLIGHT_CLAIRE, SURVIVOR, ZOMBIE_AU }

    private static final Faction[][] FEUDS = {
            {Faction.MISS, Faction.INFECTED}, {Faction.MISS, Faction.DANGER}, {Faction.MISS, Faction.DANGER_ALICE},
            {Faction.DANGER, Faction.INFECTED}, {Faction.DANGER, Faction.ALICE},
            {Faction.DANGER_ALICE, Faction.INFECTED}, {Faction.DANGER_ALICE, Faction.ALICE},
            {Faction.ALICE, Faction.INFECTED},
            {Faction.STUDENT, Faction.INFECTED}, {Faction.STUDENT, Faction.DANGER}, {Faction.STUDENT, Faction.DANGER_ALICE},
            {Faction.GREEN_TEACHER, Faction.MUTANT}, {Faction.GREEN_TEACHER, Faction.INFECTED}, {Faction.GREEN_TEACHER, Faction.DANGER},
            {Faction.GREEN_TEACHER, Faction.DANGER_ALICE}, {Faction.GREEN_TEACHER, Faction.ALICE},
            {Faction.MUTANT, Faction.INFECTED}, {Faction.MUTANT, Faction.MISS}, {Faction.MUTANT, Faction.DANGER},
            {Faction.OUTSIDER, Faction.GREEN_TEACHER}, {Faction.OUTSIDER, Faction.MUTANT}, {Faction.OUTSIDER, Faction.MISS}, {Faction.OUTSIDER, Faction.DANGER},
            {Faction.WILD, Faction.MISS}, {Faction.WILD, Faction.DANGER}, {Faction.WILD, Faction.DANGER_ALICE}, {Faction.WILD, Faction.ALICE}, {Faction.WILD, Faction.STUDENT},
            {Faction.WILD, Faction.INFECTED}, {Faction.WILD, Faction.GREEN_TEACHER}, {Faction.WILD, Faction.MUTANT}, {Faction.WILD, Faction.OUTSIDER}};

    public static boolean hostile(Faction a, Faction b) {
        if (a == Faction.PAPERBLIGHT_CLAIRE || b == Faction.PAPERBLIGHT_CLAIRE) return a != b;
        if (a == Faction.PAPERBLIGHT || b == Faction.PAPERBLIGHT) return a != b;
        if (a == Faction.ZOMBIE_AU || b == Faction.ZOMBIE_AU) return a != b;
        if (a == Faction.SURVIVOR || b == Faction.SURVIVOR) {
            Faction other = a == Faction.SURVIVOR ? b : a;
            return other == Faction.INFECTED || other == Faction.MUTANT || other == Faction.DANGER
                    || other == Faction.DANGER_ALICE || other == Faction.INSANITY || other == Faction.WILD;
        }
        // Insanity Circle keeps the original teachers' feuds, but fights teachers
        // from the normal, Danger and Green groups in both directions.
        if ((a == Faction.INSANITY && isTeacher(b)) || (b == Faction.INSANITY && isTeacher(a))) return true;
        if (a == Faction.INSANITY) a = Faction.MISS;
        if (b == Faction.INSANITY) b = Faction.MISS;
        for (Faction[] f : FEUDS) if ((f[0] == a && f[1] == b) || (f[0] == b && f[1] == a)) return true;
        return false;
    }

    private static boolean isTeacher(Faction faction) {
        return faction == Faction.MISS || faction == Faction.DANGER || faction == Faction.GREEN_TEACHER;
    }

    public boolean protectsPlayer(Player player) { return false; }

    public Faction faction() { return Faction.MISS; }

    protected static final EntityDataAccessor<Integer> ANIM = SynchedEntityData.defineId(FpeEntity.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Integer> STANCE = SynchedEntityData.defineId(FpeEntity.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(FpeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STEP = SynchedEntityData.defineId(FpeEntity.class, EntityDataSerializers.INT);
    private final CombatFootwork footwork = new CombatFootwork();

    public int combatStep() { return entityData.get(STEP); }
    void syncStep(int value) { entityData.set(STEP, value); }

    /** ticks since current ability started (client counts locally, server authoritative) */
    public int animTime;
    /** client only: render-side motion state (com.fpe.client.model.Motion); untyped so a dedicated server never loads client classes */
    @Nullable public Object clientMotion;
    private List<Ability> abilities;
    private int[] cooldowns;
    @Nullable private Ability current;
    @Nullable private LivingEntity abilityTarget;
    private int abilitySequence;
    private int rest = 30, evadeRest;
    @Nullable private ServerBossEvent bossEvent;

    protected FpeEntity(EntityType<? extends FpeEntity> type, Level level) {
        super(type, level);
        this.xpReward = 30;
    }

    // ------------------------------------------------------------------ attributes helper
    public static AttributeSupplier.Builder baseAttributes(double health, double damage, double speed, double armor, double kbResist) {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, health)
                .add(Attributes.ATTACK_DAMAGE, damage)
                .add(Attributes.MOVEMENT_SPEED, speed)
                .add(Attributes.ARMOR, armor)
                .add(Attributes.KNOCKBACK_RESISTANCE, kbResist)
                .add(Attributes.FOLLOW_RANGE, 40.0)
                .add(Attributes.ATTACK_KNOCKBACK, 0.5);
    }

    // ------------------------------------------------------------------ abilities
    /** Declare all abilities (both phases for multi-phase mobs; use Ability.when for gating). Index+1 is the synced anim id. */
    protected abstract void registerAbilities(List<Ability> out);

    public final List<Ability> abilities() {
        if (abilities == null) { abilities = new ArrayList<>(); registerAbilities(abilities); cooldowns = new int[abilities.size()]; }
        return abilities;
    }

    /** damage helper: attack-damage attribute * multiplier */
    public float dmg(float mult) { return (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * mult; }

    public boolean isEnraged() { return getHealth() < getMaxHealth() * 0.5f; }

    /** ticks of idle between two abilities */
    protected int restTicks() { return isEnraged() ? 8 : 18; }

    /** preferred standoff distance while approaching (0 = melee range) */
    public double preferredDistance() { return 2.0; }

    /** melee-focused characters keep closing in (only gap closers are chosen while far) instead of shooting from afar */
    public boolean meleeFocus() { return false; }
    /** distance above which a melee-focused character only walks/uses gap closers */
    public double engageRange() { return 6.0; }
    private int farTicks;

    /** body stance synced to the client (0 = normal, 1 = e.g. quadruped); models switch to quad_* animations */
    public int getStance() { return entityData.get(STANCE); }
    public void setStance(int s) { if (s != getStance()) { entityData.set(STANCE, s); refreshDimensions(); } }

    public int getVariant() { return entityData.get(VARIANT); }
    public void setVariant(int v) { entityData.set(VARIANT, v); }

    public String currentAbilityId() {
        int id = entityData.get(ANIM);
        List<Ability> a = abilities();
        return id > 0 && id <= a.size() ? a.get(id - 1).id : "";
    }

    public int currentAbilityDuration() {
        int id = entityData.get(ANIM);
        List<Ability> a = abilities();
        return id > 0 && id <= a.size() ? a.get(id - 1).duration : 1;
    }

    public boolean isRooted() { return current != null && current.rooted; }
    public boolean isBusy() { return current != null; }

    /** Server-authoritative original victim, only before a declared grab contact. */
    @Nullable public LivingEntity pendingGrabVictim() {
        if (level().isClientSide || !isAlive() || current == null || current.grabContact < 0
                || animTime >= current.grabContact || !validAbilityTarget(abilityTarget)
                || distanceTo(abilityTarget) > current.max + .5 || !hasLineOfSight(abilityTarget)) return null;
        return abilityTarget;
    }

    /** A reached rescuer may interrupt a windup; never an unrelated or established grab. */
    public boolean interruptGrabWindup(LivingEntity victim) {
        if (victim == null || pendingGrabVictim() != victim) return false;
        cancelAbility(); return true;
    }

    /** force-start an ability by id (server) e.g. for phase transitions. Ignores range/cooldown. */
    public boolean forceAbility(String id) {
        if (level().isClientSide) return false;
        List<Ability> a = abilities();
        for (int i = 0; i < a.size(); i++) if (a.get(i).id.equals(id)) return beginAbility(i, getTarget());
        return false;
    }

    public void cancelAbility() {
        footwork.stop(this);
        abilitySequence++;
        abilityTarget = null;
        if (current != null) { current = null; animTime = 0; entityData.set(ANIM, 0); }
    }

    private boolean validAbilityTarget(@Nullable LivingEntity target) {
        return target != null && target.level() == level() && FpeUtil.canHurt(this, target);
    }

    private static boolean animationOnly(Ability a) {
        return a.onStart == null && a.onTick == null && a.onEnd == null;
    }

    private boolean beginAbility(int idx, @Nullable LivingEntity target) {
        Ability started = abilities().get(idx);
        if (!validAbilityTarget(target) && !animationOnly(started)) return false;
        footwork.reset(this);
        current = started;
        abilityTarget = target;
        int sequence = ++abilitySequence;
        animTime = 0;
        cooldowns[idx] = current.cooldown;
        entityData.set(ANIM, idx + 1);
        if (current.onStart != null && target != null) current.onStart.run(this, target, 0);
        if (abilitySequence == sequence) {
            if (validAbilityTarget(target)) onAbilityStart(started, target);
            else if (!animationOnly(started)) cancelAbility();
        }
        return true;
    }

    /** hook for voice lines etc.; called on the server when an ability begins */
    protected void onAbilityStart(Ability a, LivingEntity target) {}

    private void endAbility(@Nullable LivingEntity target) {
        Ability a = current;
        current = null; abilityTarget = null; abilitySequence++; animTime = 0; rest = restTicks();
        entityData.set(ANIM, 0);
        if (a != null && a.onEnd != null && target != null) a.onEnd.run(this, target, a.duration);
    }

    private void serverAbilityTick() {
        List<Ability> list = abilities();
        for (int i = 0; i < cooldowns.length; i++) if (cooldowns[i] > 0) cooldowns[i]--;
        // An attack commits to its initial victim. Aggro changes affect the next
        // attack, never transfer an active grab to someone who was not hit.
        LivingEntity target = combatTarget();
        boolean valid = validAbilityTarget(target);
        setAggressive(valid); // synced: the client takes a fighting stance
        if (evadeRest > 0) evadeRest--;
        if (current != null) {
            Ability a = current;
            boolean animationOnly = animationOnly(a);
            if (!valid && !animationOnly) { endAbility(null); return; }
            if (valid && animTime < a.faceUntil) snapFace(target);
            int sequence = abilitySequence;
            if (a.onTick != null) a.onTick.run(this, target, animTime);
            if (abilitySequence != sequence) return;
            valid = validAbilityTarget(target);
            if (!valid && !animationOnly) { endAbility(null); return; }
            if (a.rooted) getNavigation().stop();
            animTime++;
            if (animTime >= a.duration) endAbility(valid ? target : null);
            return;
        }
        footwork.recover(this, valid ? target : null, rest);
        if (rest > 0) { rest--; return; }
        if (!valid) return;
        double dist = distanceTo(target);
        boolean sight = hasLineOfSight(target);
        boolean far = meleeFocus() && dist > engageRange();
        farTicks = far ? farTicks + 1 : 0;
        int total = 0;
        int[] w = new int[list.size()];
        for (int i = 0; i < list.size(); i++) {
            Ability a = list.get(i);
            if (cooldowns[i] > 0 || dist < a.min || dist > a.max || (a.needsSight && !sight) || !a.cond.test(this)) continue;
            if (far && !a.closer && a.max > engageRange() && farTicks < 100) continue;
            w[i] = a.weight; total += a.weight;
        }
        if (total <= 0) return;
        int r = random.nextInt(total);
        for (int i = 0; i < w.length; i++) {
            if (w[i] == 0) continue;
            if (r < w[i]) { beginAbility(i, target); return; }
            r -= w[i];
        }
    }

    @Nullable
    private LivingEntity combatTarget() { return current != null ? abilityTarget : getTarget(); }

    // ------------------------------------------------------------------ movement helpers for abilities
    /** instantly face the target (yaw + head) */
    public void snapFace(LivingEntity t) {
        double dx = t.getX() - getX(), dz = t.getZ() - getZ();
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        setYRot(yaw); yBodyRot = yaw; yHeadRot = yaw;
        double dy = t.getEyeY() - getEyeY();
        setXRot((float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));
    }

    /** degrees the upper body leans down over a smaller victim during an attack; the renderer draws it, muzzle points follow it */
    public float stoop() { return getBbHeight() > 6.8f || getBbWidth() > 1.4f ? 0 : Mth.clamp(getXRot(), 0, 40) * 0.55f; }

    /** horizontal impulse toward a point (lunges, leaps). vy>0 adds a jump. */
    public void dashToward(Vec3 to, double speed, double vy) {
        Vec3 d = new Vec3(to.x - getX(), 0, to.z - getZ());
        if (d.lengthSqr() < 1.0E-4) d = calculateViewVector(0, getYRot());
        d = d.normalize().scale(speed);
        setDeltaMovement(d.x, vy, d.z);
        hasImpulse = true;
    }

    /** impulse along facing direction */
    public void dashForward(double speed, double vy) {
        Vec3 d = calculateViewVector(0, getYRot()).scale(speed);
        setDeltaMovement(d.x, vy, d.z);
        hasImpulse = true;
    }

    // ------------------------------------------------------------------ AI
    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new ApproachGoal(this));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false, t -> !(t instanceof FpeEntity f) || hostile(faction(), f.faction())));
    }

    /** chases the target, then circles it: steps out while recovering, steps in to strike. Never attacks itself (abilities do) */
    static final class ApproachGoal extends Goal {
        private final FpeEntity e;
        private int repath, beat, held, side = 1;
        private float pace;
        private boolean spar;
        ApproachGoal(FpeEntity e) { this.e = e; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean canUse() {
            return !e.footwork.moving() && e.validAbilityTarget(e.combatTarget()) && !e.isRooted();
        }
        @Override public boolean canContinueToUse() { return canUse(); }
        /** the strafe input outlives the goal and would slide the body through the next attack */
        @Override public void stop() { spar = false; e.setXxa(0); e.setZza(0); }
        @Override public void tick() {
            if (e.footwork.moving()) return;
            LivingEntity t = e.combatTarget();
            if (!e.validAbilityTarget(t)) return;
            e.getLookControl().setLookAt(t, 30f, 30f);
            double d = e.distanceTo(t);
            boolean near = !e.isBusy() && d < e.preferredDistance() + (spar ? 2.2 : 0.8) && Math.abs(e.getY() - t.getY()) < 1.5 && e.hasLineOfSight(t);
            if (spar && !near) stop();
            spar = near;
            if (spar) { circle(t, d); return; }
            if (--repath <= 0) {
                repath = 4 + e.random.nextInt(4);
                if (d > e.preferredDistance()) e.getNavigation().moveTo(t, e.meleeFocus() && d > e.engageRange() ? 1.3 : 1.0);
                else e.getNavigation().stop();
            }
        }
        private void circle(LivingEntity t, double d) {
            e.getNavigation().stop();
            held++;
            boolean wall = e.horizontalCollision && held > 8;
            if (--beat <= 0 || wall) {
                beat = 25 + e.random.nextInt(40); held = 0;
                pace = e.random.nextInt(4) == 0 ? 0 : 0.45f + e.random.nextFloat() * 0.4f; // now and then it just stands its ground
                side = wall ? -side : flank(t);
            }
            double want = e.preferredDistance() + (e.rest > 4 ? 1.0 : -0.2);
            e.lookAt(t, 30f, 30f);
            e.getMoveControl().strafe((float) Mth.clamp((d - want) * 0.8, -0.6, 0.9), pace * side);
        }
        /** away from a comrade on the same target, so a group surrounds it; +1 = to its own left */
        private int flank(LivingEntity t) {
            for (FpeEntity o : e.level().getEntitiesOfClass(FpeEntity.class, t.getBoundingBox().inflate(6), o -> o != e && o.getTarget() == t))
                return (o.getX() - t.getX()) * (e.getZ() - t.getZ()) - (o.getZ() - t.getZ()) * (e.getX() - t.getX()) > 0 ? 1 : -1;
            return e.random.nextBoolean() ? 1 : -1;
        }
    }

    /** hops back and to one side after a hit, if there is floor to land on */
    private void evade(LivingEntity foe) {
        if (hasEffect(com.fpe.registry.ModEffects.ROOTED.get())) return;
        if (evadeRest > 0 || isNoAi() || isBusy() || !onGround() || isInWater() || isPassenger() || getBbWidth() > 1.45f || random.nextFloat() > (isEnraged() ? 0.5f : 0.3f)) return;
        Vec3 away = new Vec3(getX() - foe.getX(), 0, getZ() - foe.getZ());
        if (away.lengthSqr() < 1.0E-4) return;
        away = away.normalize();
        int first = random.nextBoolean() ? 1 : -1;
        for (int s : new int[] {first, -first}) {
            Vec3 dir = away.add(-away.z * s, 0, away.x * s).normalize();
            AABB to = getBoundingBox().move(dir.scale(2.2));
            if (!level().noCollision(this, getBoundingBox().expandTowards(dir.scale(2.2))) || level().noCollision(this, to.move(0, -1.1, 0))) continue;
            setDeltaMovement(dir.x * 0.42, 0.3, dir.z * 0.42);
            hasImpulse = true;
            evadeRest = 70;
            return;
        }
    }

    // ------------------------------------------------------------------ boss bar
    protected boolean hasBossBar() { return false; }
    protected BossEvent.BossBarColor bossColor() { return BossEvent.BossBarColor.PURPLE; }

    @Override public void startSeenByPlayer(ServerPlayer p) { super.startSeenByPlayer(p); if (hasBossBar()) bossBar().addPlayer(p); }
    @Override public void stopSeenByPlayer(ServerPlayer p) { super.stopSeenByPlayer(p); if (bossEvent != null) bossEvent.removePlayer(p); }

    private ServerBossEvent bossBar() {
        if (bossEvent == null) bossEvent = new ServerBossEvent(getDisplayName(), bossColor(), BossEvent.BossBarOverlay.PROGRESS);
        return bossEvent;
    }

    @Override public void setCustomName(@Nullable Component n) { super.setCustomName(n); if (bossEvent != null) bossEvent.setName(getDisplayName()); }

    // ------------------------------------------------------------------ lifecycle
    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(ANIM, 0);
        entityData.define(VARIANT, 0);
        entityData.define(STANCE, 0);
        entityData.define(STEP, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ANIM.equals(key)) animTime = 0;
        if (VARIANT.equals(key)) refreshDimensions();
    }

    @Override
    public void tick() {
        if (!level().isClientSide) footwork.beforeTravel(this);
        super.tick();
        if (level().isClientSide) {
            if (entityData.get(ANIM) != 0) animTime++; else animTime = 0;
        } else {
            if (isAlive()) serverAbilityTick();
            else footwork.stop(this);
            if (bossEvent != null) bossEvent.setProgress(getHealth() / getMaxHealth());
        }
    }

    @Override
    protected void tickDeath() {
        ++deathTime;
        if (deathTime >= DEATH_TICKS && !level().isClientSide() && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(RemovalReason.KILLED);
        }
    }

    @Override public boolean removeWhenFarAway(double d) { return false; }

    @Override
    public boolean hurt(DamageSource s, float amount) {
        if (s.getEntity() instanceof FpeEntity f && !hostile(faction(), f.faction())) return false;
        boolean hurt = super.hurt(s, amount);
        if (hurt && !level().isClientSide) {
            footwork.stop(this);
            if (isAlive() && s.getEntity() instanceof LivingEntity foe) evade(foe);
        }
        return hurt;
    }

    @Override public boolean canAttack(LivingEntity t) { return (!(t instanceof Player p) || !protectsPlayer(p)) && (!(t instanceof FpeEntity f) || hostile(faction(), f.faction())) && super.canAttack(t); }

    @Override
    public void addAdditionalSaveData(CompoundTag t) { super.addAdditionalSaveData(t); t.putInt("FpeVariant", getVariant()); t.putInt("FpeStance", getStance()); }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        setVariant(t.getInt("FpeVariant")); setStance(t.getInt("FpeStance"));
        if (bossEvent != null) bossEvent.setName(getDisplayName());
    }
}
