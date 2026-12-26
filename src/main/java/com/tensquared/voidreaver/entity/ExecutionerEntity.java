package com.tensquared.voidreaver.entity;

import com.tensquared.voidreaver.VRConfig;
import com.tensquared.voidreaver.combat.*;
import com.tensquared.voidreaver.fight.ArenaFight;
import com.tensquared.voidreaver.registry.ModContent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.manager.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.*;

/**
 * The Last Executioner.
 *
 * <p>All decisions, hits and movement run on the server in {@link #customServerAiStep}. The client only gets the state, the
 * current move and the speed, and plays the matching animation.</p>
 *
 * <p>How a move works: {@link Move} lists its blows. For each blow the boss turns toward its target, stops turning
 * {@code lock} ticks before the blow lands (that is the dodge), lands it, and goes on to the next one. After the last blow it
 * stands still for {@code recover} ticks: the punish window.</p>
 */
public class ExecutionerEntity extends Monster implements GeoEntity {
    public enum State { DORMANT, INTRO, IDLE, MOVE, RECOVER, STAGGER, PHASE, VANISHING, HIDDEN, GRAB_HOLD, PARRY_HIT, DEATH }

    private static final State[] STATES = State.values();
    private static final double[] PHASE_ENDS = {0.70, 0.40, 0.10};
    private static final int[] INTRO_TICKS = {70}, PHASE_TICKS = {0, 0, 60, 64, 90}, PHASE_BLAST = {0, 0, 28, 33, 56};
    /** Damage (after armor) during Marked Execution that breaks it: about three clean sword crits. Grows with the player count. */
    public static final float INTERRUPT_DAMAGE = 20f;
    private static final int MACE_WINDOW = 200;

    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(ExecutionerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MOVE = SynchedEntityData.defineId(ExecutionerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(ExecutionerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> GAIT = SynchedEntityData.defineId(ExecutionerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> PACE = SynchedEntityData.defineId(ExecutionerEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> WINDOW = SynchedEntityData.defineId(ExecutionerEntity.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Boolean> NIGHTMARE = SynchedEntityData.defineId(ExecutionerEntity.class, EntityDataSerializers.BOOLEAN);

    public static final byte SHAKE_LIGHT = 101, SHAKE_HEAVY = 102, SHAKE_QUAKE = 103;

    // ---- animations
    private static final Map<String, RawAnimation> LOOPS = new HashMap<>(), HOLDS = new HashMap<>();
    private static RawAnimation loop(String n) { return LOOPS.computeIfAbsent(n, k -> RawAnimation.begin().thenLoop(k)); }
    private static RawAnimation hold(String n) { return HOLDS.computeIfAbsent(n, k -> RawAnimation.begin().thenPlayAndHold(k)); }

    private record Wave(Vec3 center, double speed, double hearts, double[] r, Set<UUID> hit) {}
    private record Zone(Vec3 center, double radius, double growth, int[] age, int life) {}

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final ArenaFight fight = new ArenaFight(this);

    // ---- server-side fight state
    private Vec3 home = Vec3.ZERO;
    private int stateTicks, gap, chainLeft, strike;
    private double clock, strikeEnd, yaw;
    private @Nullable Move lastMove, moveBefore;
    private final EnumMap<Move, Integer> cooldowns = new EnumMap<>(Move.class);
    private final EnumMap<Move, Integer> uses = new EnumMap<>(Move.class);
    private Vec3 lineFrom = Vec3.ZERO, spot = Vec3.ZERO, leapFrom = Vec3.ZERO;
    private @Nullable MarkerEntity spotMarker;
    private @Nullable UUID prey, held;
    private int switchTimer, stuck, strafeTicks, strafeSide = 1, hiddenFor;
    private float interrupt;
    private boolean lastBreathUsed, surfacing;
    private int delay;
    private boolean followed;
    private final List<Integer> maceHits = new ArrayList<>(), shots = new ArrayList<>(), totems = new ArrayList<>();
    private final Map<UUID, int[]> habits = new HashMap<>();      // per player: 0 healing, 1 running, 2 shielding, 3 pillaring
    private final Map<UUID, Vec3> seenAt = new HashMap<>(), seenSpeed = new HashMap<>();
    private final List<Wave> waves = new ArrayList<>();
    private final List<Zone> zones = new ArrayList<>();
    private @Nullable DamageSource killingBlow;

    public ExecutionerEntity(EntityType<? extends ExecutionerEntity> type, Level level) {
        super(type, level);
        this.xpReward = 1000;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 1000).add(Attributes.ARMOR, 20).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 1.2).add(Attributes.SAFE_FALL_DISTANCE, 1024);
    }

    /** Creates the boss at a spot and starts the fight. */
    public static @Nullable ExecutionerEntity summon(ServerLevel level, Vec3 at, @Nullable Player by) {
        return summon(level, at, by, VRConfig.ALWAYS_NIGHTMARE.get());
    }

    public static @Nullable ExecutionerEntity summon(ServerLevel level, Vec3 at, @Nullable Player by, boolean nightmare) {
        ExecutionerEntity b = ModContent.EXECUTIONER.get().create(level, EntitySpawnReason.TRIGGERED);
        if (b == null) return null;
        b.entityData.set(NIGHTMARE, nightmare);
        b.home = at;
        b.setPos(at);
        if (by != null) b.yaw = Facing.yawTo(by.getX() - at.x, by.getZ() - at.z);
        b.face();
        b.refill(1);
        level.addFreshEntity(b);
        b.begin(level);
        return b;
    }

    // ================================================================== state the client can read

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(STATE, State.DORMANT.ordinal());
        b.define(MOVE, -1);
        b.define(PHASE, 1);
        b.define(GAIT, 0);
        b.define(PACE, 1f);
        b.define(WINDOW, 0);
        b.define(NIGHTMARE, false);
    }

    public State state() { return STATES[Mth.clamp(entityData.get(STATE), 0, STATES.length - 1)]; }
    public @Nullable Move move() { return Move.byId(entityData.get(MOVE)); }
    public int phase() { return entityData.get(PHASE); }
    public boolean nightmare() { return entityData.get(NIGHTMARE); }
    public boolean fighting() { return isAlive() && state() != State.DORMANT; }
    /** True while it is open to be punished (drives the glint on the boss bar). */
    public boolean open() { State s = state(); return s == State.RECOVER || s == State.STAGGER; }
    public ArenaFight fight() { return fight; }
    /** 0..4: how far the cracks have spread. */
    public int crackStage() {
        if (isDeadOrDying()) return 4;
        float f = getHealth() / getMaxHealth();
        return phase() == 4 ? 4 : f > 0.85f ? 0 : f > 0.70f ? 1 : f > 0.40f ? 2 : 3;
    }

    private void setState(State s) {
        entityData.set(STATE, s.ordinal());
        stateTicks = 0;
        if (s != State.MOVE && s != State.RECOVER) entityData.set(MOVE, -1);
    }

    // ================================================================== animation

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<ExecutionerEntity>("main", 2, test -> {
            test.controller().setAnimationSpeed(state() == State.MOVE || state() == State.RECOVER ? entityData.get(PACE) : 1);
            Move m = move();
            return test.setAndContinue(switch (state()) {
                case DORMANT -> loop("kneel");
                case INTRO -> hold("intro");
                case MOVE, RECOVER -> hold(m == null ? "idle" : m.animation);
                case STAGGER -> hold("stagger");
                case PHASE -> hold("phase_" + Mth.clamp(phase(), 2, 4));
                case VANISHING, HIDDEN -> hold("vanish");
                case GRAB_HOLD -> hold("grab_hold");
                case PARRY_HIT -> hold("parry_hit");
                case DEATH -> hold("death");
                case IDLE -> loop(entityData.get(GAIT) == 2 ? "run" : entityData.get(GAIT) == 1 ? "walk" : "idle");
            });
        }));
        controllers.add(new AnimationController<ExecutionerEntity>("cloak", 8, test ->
                test.setAndContinue(loop(state() == State.DORMANT || state() == State.IDLE && entityData.get(GAIT) == 0 ? "cloak_calm" : "cloak_wild"))));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return geoCache; }

    @Override
    public void handleEntityEvent(byte id) {
        switch (id) {
            case SHAKE_LIGHT -> ShakeHub.request(getX(), getY(), getZ(), 0.5f, 8);
            case SHAKE_HEAVY -> ShakeHub.request(getX(), getY(), getZ(), 1.3f, 16);
            case SHAKE_QUAKE -> ShakeHub.request(getX(), getY(), getZ(), 2.4f, 32);
            default -> super.handleEntityEvent(id);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide() && !isInvisible() && random.nextInt(state() == State.DORMANT ? 6 : 5 - phase()  + 1) == 0)
            level().addParticle(ModContent.VOID_EMBER.get(), getRandomX(0.9), getY() + random.nextDouble() * 3.6, getRandomZ(0.9), 0, 0.02 + random.nextDouble() * 0.03, 0);
    }

    // ================================================================== the brain

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (home == Vec3.ZERO) home = position();
        State s = state();
        stateTicks++;
        if (s == State.DORMANT) {
            hold();
            ServerPlayer near = (ServerPlayer) level.getNearestPlayer(getX(), getY(), getZ(), 7, e -> e instanceof ServerPlayer p && !p.isCreative() && !p.isSpectator() && p.isAlive());
            if (near != null && stateTicks > 60) begin(level);
            return;
        }
        if (!fight.tick(level)) {
            reset(level);
            return;
        }
        keepHealthInStep();
        tickWaves(level);
        tickZones(level);
        prune(maceHits, MACE_WINDOW);
        prune(shots, 60);
        prune(totems, 300);
        cooldowns.replaceAll((m, v) -> Math.max(0, v - 1));
        entityData.set(PACE, delaying() ? 0.02f : pace(move()));
        ServerPlayer target = target(level);
        trackPlayers(level);
        if (target != null) readHabits(level);
        freeItself(level, target);

        switch (s) {
            case INTRO -> tickIntro(level, target);
            case IDLE -> tickIdle(level, target);
            case MOVE -> tickMove(level, target);
            case RECOVER -> {
                hold();
                if (uppercutReady(level)) startMove(level, Move.RISING_UPPERCUT);
                else {
                    clock += pace(move());
                    if (clock >= strikeEnd) idle(gapLength());
                }
            }
            case STAGGER -> { hold(); if (stateTicks >= 40) idle(4); }
            case PARRY_HIT -> { hold(); if (stateTicks >= 12) idle(2); }
            case PHASE -> tickPhase(level);
            case VANISHING -> {
                hold();
                if (stateTicks >= 7) {
                    setState(State.HIDDEN);
                    setInvisible(true);
                    hiddenFor = 14 + random.nextInt(14);
                }
            }
            case HIDDEN -> {
                hold();
                if (target == null) appear(level, home);
                else if (stateTicks >= hiddenFor) {
                    appear(level, behind(level, target));
                    yaw = Facing.yawTo(target.getX() - getX(), target.getZ() - getZ());
                    face();
                    surfacing = true;
                    startMove(level, Move.VANISH_STRIKE);
                    surfacing = false;
                }
            }
            case GRAB_HOLD -> tickGrab(level);
            default -> {}
        }
        if (tickCount % 90 == 0 && s == State.IDLE) say(level, ModContent.BREATH.get(), 1.2f, 1f);
    }

    /** Wakes up: the ring closes and the entrance plays. */
    private void begin(ServerLevel level) {
        fight.center = home;
        fight.start(level);
        cooldowns.clear();
        uses.clear();
        habits.clear();
        seenAt.clear();
        seenSpeed.clear();
        lastMove = moveBefore = null;
        lastBreathUsed = false;
        entityData.set(PHASE, 1);
        setState(State.INTRO);
        ArenaBarrierEntity wall = ModContent.ARENA_BARRIER.get().create(level, EntitySpawnReason.TRIGGERED);
        if (wall != null) {
            wall.setup(this, fight.radius);
            wall.setPos(home.x, home.y - 1, home.z);
            level.addFreshEntity(wall);
        }
        say(level, ModContent.AWAKEN.get(), 4f, 1f);
        say(level, ModContent.BARRIER.get(), 4f, 1f);
    }

    /** Everyone died or left: full health, back to the middle, kneeling until someone comes close. */
    public void reset(ServerLevel level) {
        fight.stop();
        endLeap();
        setInvisible(false);
        waves.clear();
        zones.clear();
        maceHits.clear();
        shots.clear();
        totems.clear();
        chainLeft = 0;
        lastBreathUsed = false;
        entityData.set(PHASE, 1);
        setPos(home);
        refill(1);
        setState(State.DORMANT);
        say(level, ModContent.VANISH.get(), 2f, 0.8f);
    }

    private void tickIntro(ServerLevel level, @Nullable ServerPlayer target) {
        hold();
        if (target != null && stateTicks > 20) turnTo(target, 8);
        if (stateTicks == 48) {
            say(level, ModContent.SWING_HEAVY.get(), 3f, 0.8f);
            level.broadcastEntityEvent(this, SHAKE_HEAVY);
            burst(level, position().add(0, 1.5, 0), 60, 0.25);
        }
        if (stateTicks >= INTRO_TICKS[0]) idle(10);
    }

    private void idle(int wait) {
        endLeap();
        setState(State.IDLE);
        gap = wait;
    }

    private int gapLength() {
        int base = switch (phase()) { case 1 -> 14; case 2 -> 11; case 3 -> 7; default -> 4; };
        if (nightmare()) return Math.max(2, base / 3) + random.nextInt(4);
        return base + random.nextInt(base);
    }

    /** Totems used against it make it faster (10% for 15 s each). Lethal attacks never speed up. */
    private float pace(@Nullable Move m) {
        if (m != null && m.lethal()) return 1;
        return (float) (VRConfig.SPEED.get() * (1 + 0.10 * Math.min(5, totems.size())));
    }

    // ---- standing, walking, circling

    private void tickIdle(ServerLevel level, @Nullable ServerPlayer target) {
        if (target == null) { hold(); entityData.set(GAIT, 0); return; }
        turnTo(target, 14);
        double dist = flat(target);
        double speed = (nightmare() ? 0.30 : phase() >= 3 ? 0.27 : 0.23) * pace(null);
        Vec3 to = dir(target);
        Vec3 go;
        if (dist > 9) { go = to.scale(speed * 1.45); entityData.set(GAIT, 2); }
        else if (dist > 3.6) { go = to.scale(speed); entityData.set(GAIT, 1); }
        else {                                                                                   // close: circle like a duelist
            if (--strafeTicks <= 0) { strafeTicks = 14 + random.nextInt(20); strafeSide = random.nextBoolean() ? 1 : -1; }
            go = new Vec3(-to.z, 0, to.x).scale(strafeSide * speed * 0.55).add(to.scale(dist < 2.2 ? -speed * 0.5 : 0));
            entityData.set(GAIT, 1);
        }
        glide(go);
        if (tickCount % (entityData.get(GAIT) == 2 ? 6 : 11) == 0) say(level, ModContent.STEP.get(), 0.9f, 0.9f + random.nextFloat() * 0.2f);
        if (uppercutReady(level)) { startMove(level, Move.RISING_UPPERCUT); return; }
        if (gap > 100_000) return;
        Move answer = punish(target, dist);
        if (answer != null) { startMove(level, answer); return; }
        if (--gap > 0) return;
        Move next = choose(target, dist);
        if (next == null) { gap = 4; return; }
        if (phase() == 4 && chainLeft == 0 && random.nextFloat() < 0.45f && !next.lethal()) {      // Last Rites: three moves without a pause
            chainLeft = 3;
            tell(level, "message.voidreaver.last_rites", ChatFormatting.DARK_RED);
        }
        startMove(level, next);
    }

    /** Weighted pick. Recently used moves are less likely, and never the same one three times in a row. */
    private @Nullable Move choose(ServerPlayer target, double dist) {
        double total = 0;
        double[] w = new double[Move.ALL.length];
        for (Move m : Move.ALL) {
            if (m.group == Move.Group.PUNISHER || m.phase > phase() + (nightmare() ? 1 : 0) || cooldowns.getOrDefault(m, 0) > 0) continue;
            if (dist < m.minRange || dist > m.maxRange) continue;
            if (m == lastMove && m == moveBefore) continue;
            if (chainLeft > 0 && (m == lastMove || m.lethal() || m == Move.PARRY_STANCE || m == Move.SHADOW_ZONES)) continue;
            double v = m.weight * (m.phase == phase() ? 1.5 : 1);
            if (m == lastMove) v *= 0.25;
            v /= 1 + 0.25 * uses.getOrDefault(m, 0) / (1.0 + minUses());
            total += w[m.ordinal()] = v;
        }
        if (total <= 0) return null;
        double r = random.nextDouble() * total;
        for (Move m : Move.ALL) if ((r -= w[m.ordinal()]) < 0 && w[m.ordinal()] > 0) return m;
        return null;
    }

    private int minUses() {
        return uses.values().stream().mapToInt(i -> i).min().orElse(0);
    }

    // ---- reading the player

    /** How far each player really moved since the last tick. */
    private void trackPlayers(ServerLevel level) {
        for (ServerPlayer p : fight.active(level)) {
            Vec3 was = seenAt.put(p.getUUID(), p.position());
            seenSpeed.put(p.getUUID(), was == null ? Vec3.ZERO : p.position().subtract(was));
        }
    }

    private void readHabits(ServerLevel level) {
        for (ServerPlayer p : fight.active(level)) {
            int[] h = habits.computeIfAbsent(p.getUUID(), k -> new int[4]);
            ItemStack use = p.isUsingItem() ? p.getUseItem() : ItemStack.EMPTY;
            boolean eating = !use.isEmpty() && use.has(DataComponents.CONSUMABLE);
            h[0] = eating ? h[0] + 1 : 0;
            boolean away = flat(p) > 12 || flat(p) > 7 && p.isSprinting() && dir(p).dot(seenSpeed.getOrDefault(p.getUUID(), Vec3.ZERO)) > 0.15;
            h[1] = Mth.clamp(h[1] + (away ? 1 : -2), 0, 80);
            h[2] = Mth.clamp(h[2] + (p.isBlocking() ? 2 : -1), 0, 120);
            boolean pillar = p.onGround() && p.getY() > getY() + 2.4 && flat(p) < 12;
            h[3] = Mth.clamp(h[3] + (pillar ? 1 : -2), 0, 60);
        }
    }

    /** Healing, running, turtling and pillaring all get a specific, dodgeable answer. Never during a punish window. */
    private @Nullable Move punish(ServerPlayer p, double dist) {
        int[] h = habits.getOrDefault(p.getUUID(), new int[4]);
        if (h[3] > 20 && ready(Move.PILLAR_CLEAVE)) return Move.PILLAR_CLEAVE;
        if (h[0] > (nightmare() ? 2 : 5) && dist > 2.5 && ready(Move.SNAP_THROW)) return Move.SNAP_THROW;
        if (h[2] > (nightmare() ? 30 : 70) && dist < 5 && ready(Move.GUARD_BREAKER)) { h[2] = 0; return Move.GUARD_BREAKER; }
        if (h[1] > 24 && dist > 6 && dist < 17 && ready(Move.CHAIN_PULL)) { h[1] = 0; return Move.CHAIN_PULL; }
        return null;
    }

    private boolean ready(Move m) {
        return cooldowns.getOrDefault(m, 0) <= 0;
    }

    /** Three smashes in ten seconds, and the next one is on its way down: meet it in the air. */
    private boolean uppercutReady(ServerLevel level) {
        if (maceHits.size() < (nightmare() ? 1 : 3) || !ready(Move.RISING_UPPERCUT)) return false;
        for (ServerPlayer p : fight.active(level)) {
            double fall = -seenSpeed.getOrDefault(p.getUUID(), Vec3.ZERO).y, h = p.getY() - (getY() + getBbHeight());
            if (p.getMainHandItem().is(Items.MACE) && !p.onGround() && fall > 0.25 && h > 1 && flat(p) < 4.5 && h / fall < Move.RISING_UPPERCUT.activeTicks() + 3) {
                prey = p.getUUID();
                return true;
            }
        }
        return false;
    }

    // ================================================================== running a move

    private void startMove(ServerLevel level, Move m) {
        if (m == Move.VANISH_STRIKE && !surfacing) {                                    // first it has to disappear
            cooldowns.put(m, m.cooldown);
            setState(State.VANISHING);
            say(level, ModContent.VANISH.get(), 2.5f, 1f);
            burst(level, position().add(0, 2, 0), 60, 0.08);
            return;
        }
        moveBefore = lastMove;
        lastMove = m;
        uses.merge(m, 1, Integer::sum);
        cooldowns.put(m, m.cooldown);
        setState(State.MOVE);
        entityData.set(MOVE, m.ordinal());
        clock = 0;
        strike = 0;
        interrupt = 0;
        strikeEnd = m.strikes.getFirst().windup();
        rollDelay(m);
        lineFrom = leapFrom = position();
        ServerPlayer t = target(level);
        spot = t == null ? position() : t.position();
        say(level, ModContent.CUES.get(m).get(), m.lethal() ? 4f : 2.6f, 1f);
        spotMarker = switch (m) {
            case FINAL_VERDICT, PILLAR_CLEAVE -> MarkerEntity.spawn(level, this, MarkerEntity.WARNING, ground(level, spot), m.strikes.getFirst().range() + 0.3, 0, m.activeTicks() + 2);
            case MARKED_EXECUTION -> MarkerEntity.spawn(level, this, MarkerEntity.MARK, ground(level, spot), 1.6, 0, m.activeTicks() + 2);
            case LOW_REAP -> MarkerEntity.spawn(level, this, MarkerEntity.WARNING, position(), m.strikes.getFirst().range() + 0.3, 0, m.activeTicks() + 1);
            default -> null;
        };
        if (m == Move.MARKED_EXECUTION && t != null) t.displayClientMessage(Component.translatable("message.voidreaver.marked").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
    }

    private void tickMove(ServerLevel level, @Nullable ServerPlayer target) {
        Move m = move();
        if (m == null) { idle(5); return; }
        Strike s = m.strikes.get(strike);
        float pace = pace(m);
        if (delaying()) {                                                                       // Nightmare: he waits, and keeps watching you
            delay--;
            hold();
            if (target != null) turnTo(target, 9);
            return;
        }
        clock += pace;
        int left = Math.max(0, Mth.ceil(strikeEnd - clock));
        if (target != null) turnTo(target, Facing.turnRate(s, strike, left) * pace);

        // where the blow will land follows the target until the lock, then stays put
        if ((s.shape() == Strike.Shape.IMPACT || s.has(Strike.LETHAL)) && target != null && left >= s.lock()) {
            spot = target.position();
            if (spotMarker != null) {
                Vec3 g = ground(level, spot);
                spotMarker.setPos(g.x, g.y + 0.04, g.z);
            }
        }
        if (left == s.lock() && (s.shape() != Strike.Shape.CAST || s.lock() > 0) && !s.has(Strike.FEINT)) glint(level, m.lethal());

        if (m == Move.FINAL_VERDICT || m == Move.PILLAR_CLEAVE) leap(m, left);
        else if (s.lunge() > 0 && left < Facing.LUNGE_TICKS) {
            Vec3 f = forward();
            double step = s.lunge() / Facing.LUNGE_TICKS * pace;
            if (m == Move.MARKED_EXECUTION || m == Move.DASH_SLASH) level.sendParticles(ModContent.VOID_EMBER.get(), getX(), getY() + 1.6, getZ(), 14, 0.3, 0.9, 0.3, 0.02);
            glide(keepInside(f.scale(step)));
        } else hold();

        if (m == Move.PARRY_STANCE && strike == 1 && tickCount % 4 == 0) {
            Vec3 at = position().add(forward().scale(0.9));
            level.sendParticles(ModContent.BLADE_GLINT.get(), at.x, at.y + 2.2, at.z, 2, 0.4, 0.7, 0.4, 0);
        }
        if (m == Move.MARKED_EXECUTION) for (int i = 0; i < 2; i++) level.sendParticles(ModContent.VOID_EMBER.get(), getX(), getY() + 4.4, getZ(), 1, 0.5, 0.5, 0.5, 0.05);

        if (clock < strikeEnd) return;
        land(level, m, s, target);
        if (state() != State.MOVE || move() != m) return;                                          // grabbed someone, died, changed phase
        if (++strike < m.strikes.size()) {
            strikeEnd += m.strikes.get(strike).windup();
            rollDelay(m);
            lineFrom = position();
            return;
        }
        endLeap();
        if (chainLeft > 0 && --chainLeft > 0 && target != null) {
            Move next = choose(target, flat(target));
            if (next != null && next != Move.VANISH_STRIKE) {
                startMove(level, next);
                return;
            }
        }
        if (nightmare() && chainLeft == 0 && target != null && !followed && m.group == Move.Group.NORMAL && m != Move.PARRY_STANCE && random.nextFloat() < 0.18f + 0.06f * phase()) {
            Move next = choose(target, flat(target));                                              // no opening after all: straight into another move
            if (next != null && next != m && next != Move.VANISH_STRIKE && !next.lethal()) {
                followed = true;
                startMove(level, next);
                return;
            }
        }
        followed = false;
        boolean endedChain = lastMove == m && chainLeft == 0 && phase() == 4 && m.group == Move.Group.NORMAL;
        setState(State.RECOVER);
        entityData.set(WINDOW, m.recover);
        clock = 0;
        strikeEnd = phase() == 4 ? Math.max(12, m.recover * (endedChain ? 0.65 : 0.8)) : m.recover;
        if (nightmare()) strikeEnd = Math.max(13, m.recover * 0.75);                                // just enough for one clean hit, two if you are sharp
        chainLeft = 0;
    }

    /** Nightmare: some blows come late. The whole windup still plays after the pause, so watch the blade and not the beat. */
    private void rollDelay(Move m) {
        Strike s = m.strikes.get(strike);
        boolean cut = s.shape() == Strike.Shape.ARC || s.shape() == Strike.Shape.LINE;
        delay = nightmare() && cut && !m.lethal() && random.nextFloat() < 0.4f ? 4 + random.nextInt(8) : 0;
    }

    private boolean delaying() {
        return state() == State.MOVE && delay > 0 && strikeEnd - clock <= 12;
    }

    /** The blow lands on this tick. */
    private void land(ServerLevel level, Move m, Strike s, @Nullable ServerPlayer target) {
        if (s.has(Strike.FEINT)) {
            say(level, ModContent.SWING.get(), 0.9f, 1.4f);
            return;
        }
        switch (m) {
            case RETURNING_BLADES -> {
                say(level, ModContent.SWING_HEAVY.get(), 2f, 1.2f);
                for (int a = -28; a <= 28; a += 28) ReturningBladeEntity.spawn(level, this, forward().yRot((float) Math.toRadians(a)), 1.0, 2.5, true);
                return;
            }
            case SNAP_THROW -> {
                say(level, ModContent.SWING.get(), 2f, 1.3f);
                ReturningBladeEntity.spawn(level, this, forward(), 1.5, 3, false);
                if (nightmare()) for (int a = -24; a <= 24; a += 48) ReturningBladeEntity.spawn(level, this, forward().yRot((float) Math.toRadians(a)), 1.5, 3, false);
                return;
            }
            case SHADOW_CLONES -> {
                split(level, target);
                return;
            }
            case SHADOW_ZONES -> {
                castZones(level, target);
                return;
            }
            case ARENA_SHOCKWAVE -> {
                slam(level, 1.2);
                shockwave(level, position(), 4);
                if (phase() == 4) waves.add(new Wave(position(), 0.75, 4, new double[]{-8}, new HashSet<>()));        // a second ring right behind the first
                return;
            }
            case PARRY_STANCE -> {
                return;
            }
            default -> {}
        }
        boolean heavy = s.has(Strike.HEAVY);
        say(level, (s.has(Strike.LETHAL) ? ModContent.EXECUTE : heavy ? ModContent.SWING_HEAVY : ModContent.SWING).get(), heavy ? 2.4f : 1.8f, 0.95f + random.nextFloat() * 0.1f);
        trail(level, s);
        if (s.has(Strike.LETHAL) || m == Move.GUARD_BREAKER || m == Move.PILLAR_CLEAVE) slam(level, s.has(Strike.LETHAL) ? 1.6 : 0.8);
        else if (heavy) level.broadcastEntityEvent(this, SHAKE_LIGHT);
        if (m == Move.PILLAR_CLEAVE) cutPillar(level);

        Vec3 from = s.shape() == Strike.Shape.IMPACT ? spot : s.shape() == Strike.Shape.LINE ? lineFrom : position();
        ServerPlayer caught = null;
        for (ServerPlayer p : fight.active(level)) {
            if (!s.hits(yaw, p.getX() - from.x, p.getY() - from.y, p.getZ() - from.z, p.getBbWidth() / 2, p.getBbHeight(), airborne(p))) continue;
            if (s.has(Strike.GRAB)) {
                if (caught == null || p.distanceToSqr(this) < caught.distanceToSqr(this)) caught = p;
                continue;
            }
            if (s.has(Strike.LETHAL)) {
                execute(level, p);
                continue;
            }
            if (s.has(Strike.BREAKS_SHIELD) && p.isBlocking()) breakShield(level, p);
            if (s.has(Strike.PULL)) {
                say(level, ModContent.CHAIN_HIT.get(), 2f, 1f);
                Vec3 to = position().add(forward().scale(2.6)).subtract(p.position());
                strikePlayer(level, p, ModContent.UNBLOCKABLE, s.hearts(), 0, this);
                p.setDeltaMovement(to.x * 0.24, 0.32, to.z * 0.24);
                p.hurtMarked = true;
                continue;
            }
            strikePlayer(level, p, s.has(Strike.UNBLOCKABLE) ? ModContent.UNBLOCKABLE : ModContent.SLASH, s.hearts(), m == Move.RISING_UPPERCUT ? 0 : heavy ? 0.9 : 0.35, this);
            if (m == Move.RISING_UPPERCUT) {
                p.setDeltaMovement(forward().x * 0.9, 0.55, forward().z * 0.9);
                p.hurtMarked = true;
            }
        }
        if (caught != null) {
            held = caught.getUUID();
            caught.stopUsingItem();
            say(level, ModContent.CHAIN_HIT.get(), 2f, 0.7f);
            setState(State.GRAB_HOLD);
        }
    }

    // ================================================================== special moves

    private void leap(Move m, int left) {
        int total = m.activeTicks(), rise = m == Move.FINAL_VERDICT ? 8 : 5, t = total - left;
        if (t < rise) { hold(); leapFrom = position(); return; }
        noPhysics = true;
        setNoGravity(true);
        double k = Mth.clamp((t - rise) / (double) (total - rise), 0, 1);
        double height = m == Move.FINAL_VERDICT ? 7.5 : 3.5;
        Vec3 to = spot.subtract(forward().scale(0.4));
        double x = Mth.lerp(k, leapFrom.x, to.x), z = Mth.lerp(k, leapFrom.z, to.z), y = Mth.lerp(k, leapFrom.y, to.y) + Math.sin(Math.pow(k, 0.7) * Math.PI) * height;
        setDeltaMovement(Vec3.ZERO);
        setPos(x, y, z);
    }

    private void endLeap() {
        if (noPhysics && level() instanceof ServerLevel sl) {                                       // land on the ground, never a hair inside it
            Vec3 g = ground(sl, position());
            if (g.y > getY() - 0.5 && g.y < getY() + 1.5) setPos(getX(), g.y, getZ());
        }
        noPhysics = false;
        setNoGravity(false);
        fallDistance = 0;
    }

    private void appear(ServerLevel level, Vec3 at) {
        setPos(at);
        setInvisible(false);
        burst(level, at.add(0, 2, 0), 50, 0.1);
        if (state() == State.HIDDEN) setState(State.IDLE);
    }

    /** A free spot 2.4 blocks behind the player's back, or the nearest free spot around them. */
    private Vec3 behind(ServerLevel level, ServerPlayer p) {
        for (int turn : new int[]{0, 30, -30, 60, -60, 100, -100, 150, -150}) {
            double r = Math.toRadians(p.getYRot() + 180 + turn);
            for (double dy : new double[]{0, 1, -1, 2}) {
                Vec3 at = new Vec3(p.getX() - Math.sin(r) * 2.4, p.getY() + dy, p.getZ() + Math.cos(r) * 2.4);
                if (inside(at, 1) && level.noCollision(this, getDimensions(getPose()).makeBoundingBox(at)) && !level.noCollision(this, getDimensions(getPose()).makeBoundingBox(at.add(0, -1.1, 0)))) return at;
            }
        }
        return position();
    }

    private void split(ServerLevel level, @Nullable ServerPlayer target) {
        say(level, ModContent.VANISH.get(), 2f, 1.3f);
        Vec3 mid = target == null ? position() : target.position();
        double start = random.nextDouble() * Math.PI * 2;
        burst(level, position().add(0, 2, 0), 60, 0.12);
        for (int i = 0; i < 4; i++) {                                                             // four places on a circle: one is the real boss
            double a = start + i * Math.PI / 2;
            Vec3 at = ground(level, new Vec3(mid.x + Math.cos(a) * 5.5, mid.y, mid.z + Math.sin(a) * 5.5));
            if (!inside(at, 1.5) || !level.noCollision(this, getDimensions(getPose()).makeBoundingBox(at.add(0, 0.1, 0)))) continue;
            if (i == 0) setPos(at); else ShadowCloneEntity.spawn(level, this, at, 6 + i * 13);
        }
    }

    private void shockwave(ServerLevel level, Vec3 at, double hearts) {
        waves.add(new Wave(at, 0.75, hearts, new double[]{1}, new HashSet<>()));
        MarkerEntity.spawn(level, this, MarkerEntity.WAVE, at, 1, 0.75, (int) (fight.radius / 0.75) + 2);
    }

    private void tickWaves(ServerLevel level) {
        for (Iterator<Wave> it = waves.iterator(); it.hasNext(); ) {
            Wave w = it.next();
            double before = w.r[0];
            w.r[0] += w.speed;
            if (before < 1 && w.r[0] >= 1) MarkerEntity.spawn(level, this, MarkerEntity.WAVE, w.center, 1, w.speed, (int) (fight.radius / w.speed) + 2);
            if (w.r[0] > fight.radius + 1) { it.remove(); continue; }
            if (w.r[0] < 0) continue;
            for (int i = 0; i < 28; i++) {
                double a = i / 28.0 * Math.PI * 2 + w.r[0];
                level.sendParticles(ModContent.VOID_EMBER.get(), w.center.x + Math.cos(a) * w.r[0], w.center.y + 0.3, w.center.z + Math.sin(a) * w.r[0], 1, 0.1, 0.1, 0.1, 0);
            }
            for (ServerPlayer p : fight.active(level)) {
                double d = Math.hypot(p.getX() - w.center.x, p.getZ() - w.center.z);
                if (d + 0.3 < before || d - 0.3 > w.r[0] || w.hit.contains(p.getUUID()) || airborne(p) || Math.abs(p.getY() - w.center.y) > 6) continue;
                w.hit.add(p.getUUID());
                strikePlayer(level, p, ModContent.UNBLOCKABLE, w.hearts, 0.5, this);
            }
        }
    }

    private void castZones(ServerLevel level, @Nullable ServerPlayer target) {
        slam(level, 0.6);
        List<Vec3> at = new ArrayList<>();
        if (target != null) at.add(target.position());
        int want = phase() == 4 ? 7 : 6;
        for (int tries = 0; at.size() < want && tries < 60; tries++) {
            double a = random.nextDouble() * Math.PI * 2, r = Math.sqrt(random.nextDouble()) * (fight.radius - 5);
            Vec3 p = fight.center.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            if (at.stream().allMatch(q -> q.distanceTo(p) > 11.8)) at.add(p);
        }
        for (Vec3 p : at) {
            Vec3 g = ground(level, p);
            zones.add(new Zone(g, 3.2, 0.010, new int[]{0}, 230));
            MarkerEntity.spawn(level, this, MarkerEntity.WARNING, g, 3.2, 0, 30);
        }
    }

    private void tickZones(ServerLevel level) {
        for (Iterator<Zone> it = zones.iterator(); it.hasNext(); ) {
            Zone z = it.next();
            int t = ++z.age[0];
            if (t > z.life) { it.remove(); continue; }
            if (t < 30) continue;
            if (t == 30) {
                MarkerEntity.spawn(level, this, MarkerEntity.ZONE, z.center, z.radius, z.growth, z.life - 30);
                level.playSound(null, BlockPos.containing(z.center), ModContent.ZONE_BURST.get(), SoundSource.HOSTILE, 1.3f, 1f);
            }
            double r = z.radius + z.growth * (t - 30);                                              // the safe ground shrinks while it burns
            if (t % 3 == 0) level.sendParticles(ParticleTypes.SMOKE, z.center.x, z.center.y + 0.2, z.center.z, 2, r * 0.5, 0.1, r * 0.5, 0.01);
            if (t % 10 == 0) for (ServerPlayer p : fight.active(level))
                if (Math.hypot(p.getX() - z.center.x, p.getZ() - z.center.z) < r - 0.3 && Math.abs(p.getY() - z.center.y) < 2.5)
                    strikePlayer(level, p, ModContent.SHADOW, 0.75, 0, this);
        }
    }

    private void tickGrab(ServerLevel level) {
        hold();
        ServerPlayer p = held != null && level.getPlayerByUUID(held) instanceof ServerPlayer q && q.isAlive() ? q : null;
        if (p == null) { idle(6); return; }
        Vec3 hand = position().add(forward().scale(1.5)).add(0, 1.7, 0);
        if (stateTicks < 15) {
            Vec3 d = hand.subtract(p.position());
            p.setDeltaMovement(d.scale(0.5));
            p.hurtMarked = true;
            p.fallDistance = 0;
        } else if (stateTicks == 15) {
            say(level, ModContent.EXECUTE.get(), 2f, 1.2f);
            strikePlayer(level, p, ModContent.UNBLOCKABLE, Move.GRAB.strikes.getFirst().hearts(), 0, this);
            p.setDeltaMovement(forward().x * 1.2, 0.4, forward().z * 1.2);
            p.hurtMarked = true;
        } else if (stateTicks >= 24) idle(8);
    }

    // ================================================================== phases

    private void startPhase(ServerLevel level, int next) {
        endLeap();
        setInvisible(false);
        chainLeft = 0;
        waves.clear();
        entityData.set(PHASE, next);
        setState(State.PHASE);
        say(level, (next == 4 ? ModContent.LAST_BREATH : ModContent.STAGGER).get(), 4f, 1f);
        tell(level, "message.voidreaver.phase_" + next, next == 4 ? ChatFormatting.DARK_RED : ChatFormatting.LIGHT_PURPLE);
    }

    private void tickPhase(ServerLevel level) {
        hold();
        int p = phase();
        if (stateTicks % 2 == 0) level.sendParticles(ModContent.VOID_EMBER.get(), getX(), getY() + 2, getZ(), 5, 0.6, 1.2, 0.6, 0.08);
        if (p == 4 && stateTicks < PHASE_BLAST[4] && !lastBreathUsed) {                             // it refuses to die: back up to 25%
            float from = getMaxHealth() * 0.10f, to = getMaxHealth() * lastBreath();
            setHealth(Mth.lerp(stateTicks / (float) PHASE_BLAST[4], from, to));
        }
        if (stateTicks == PHASE_BLAST[p]) {
            if (p == 4 && !lastBreathUsed) {
                lastBreathUsed = true;
                setHealth(getMaxHealth() * lastBreath());
            }
            if (p != 4) say(level, ModContent.ROAR.get(), 4f, p == 3 ? 0.85f : 1f);
            burst(level, position().add(0, 2, 0), 140, 0.45);
            level.broadcastEntityEvent(this, SHAKE_QUAKE);
            shockwave(level, position(), 3);
        }
        if (stateTicks >= PHASE_TICKS[p]) idle(6);
    }

    private float lastBreath() { return nightmare() ? 0.40f : 0.25f; }

    /** /executioner phase: jumps straight into a phase, at the health it starts with. */
    public void forcePhase(ServerLevel level, int p) {
        if (state() == State.DORMANT) begin(level);
        zones.clear();
        lastBreathUsed = false;
        if (p == 1) {
            entityData.set(PHASE, 1);
            setHealth(getMaxHealth());
            idle(10);
            return;
        }
        setHealth(Math.max(1, (float) (getMaxHealth() * PHASE_ENDS[p - 2])));
        startPhase(level, p);
    }

    // ---- used by the automated tests (src/selftest)
    public void practice(ServerLevel level, Move m) {
        waves.clear();
        zones.clear();
        chainLeft = 0;
        cooldowns.clear();
        surfacing = m != Move.VANISH_STRIKE;
        idle(0);
        ServerPlayer t = target(level);
        if (t != null) turnTo(t, 360);
        startMove(level, m);
        surfacing = false;
    }
    /** Stops it from choosing attacks on its own. */
    public void calm() { chainLeft = 0; idle(1_000_000); }
    /** Lets it think again after {@link #calm()}. */
    public void think() { idle(30); }
    public int blow() { return strike; }
    public int ticksLeft() { return Math.max(0, Mth.ceil(strikeEnd - clock)); }
    public Vec3 blowSpot() { return spot; }
    public double facing() { return yaw; }
    public double realHealth() { return getHealth() * healthScale(); }
    public double realMaxHealth() { return getMaxHealth() * healthScale(); }

    // ================================================================== taking damage

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, amount);   // /kill and the void still work
        Entity attacker = source.getEntity();
        boolean blast = source.is(DamageTypeTags.IS_EXPLOSION);
        if (!(attacker instanceof LivingEntity) && !blast) return false;                         // fall, lava, drowning, suffocation, cactus, freezing...
        State s = state();
        if (s == State.DORMANT) {
            if (attacker instanceof ServerPlayer p && !p.isCreative()) begin(level);
            return false;
        }
        if (s == State.INTRO || s == State.PHASE || s == State.VANISHING || s == State.HIDDEN || s == State.DEATH) return false;
        if (attacker instanceof ServerPlayer p && !p.isCreative() && !fight.isFighter(p)) return false;     // no sniping from outside the ring

        if (source.is(DamageTypeTags.IS_PROJECTILE)) {
            shots.add(tickCount);
            if (shots.size() > 2) {                                                             // spam gets swatted
                say(level, ModContent.DEFLECT.get(), 1.8f, 0.9f + random.nextFloat() * 0.3f);
                level.sendParticles(ModContent.BLADE_GLINT.get(), getX(), getY() + 2.4, getZ(), 4, 0.6, 0.6, 0.6, 0);
                return false;
            }
        } else if (attacker instanceof ServerPlayer p && source.getDirectEntity() == p) {
            if (move() == Move.PARRY_STANCE && s == State.MOVE && strike == 1 && inFront(p)) {
                parry(level, p, amount);
                return false;
            }
            if (source.is(DamageTypes.MACE_SMASH)) maceHits.add(tickCount);
        }
        return super.hurtServer(level, source, amount);
    }

    /** Called after armor and enchantments: one hit takes at most the cap, and never skips a phase. */
    public float limitDamage(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
        if (source.is(DamageTypeTags.IS_EXPLOSION) || !(source.getEntity() instanceof Player)) amount *= 0.2f;
        else if (source.is(DamageTypeTags.IS_PROJECTILE)) amount *= 0.5f;
        if (nightmare() && !open() && move() != Move.MARKED_EXECUTION) amount *= 0.8f;                 // his guard is up: only openings do full damage
        amount = (float) (Math.min(amount, VRConfig.DAMAGE_CAP.get() * (nightmare() ? 0.75 : 1)) / healthScale());
        if (phase() < 4) amount = Math.min(amount, Math.max(0, getHealth() - (float) (getMaxHealth() * PHASE_ENDS[phase() - 1])));
        return amount;
    }

    /** Called once the damage is taken. */
    public void afterDamage(ServerLevel level, float taken) {
        if (isDeadOrDying()) return;
        if (tickCount % 3 == 0) say(level, ModContent.HURT.get(), 1.2f, 0.9f + random.nextFloat() * 0.2f);
        burst(level, position().add(0, 2.2, 0), 6, 0.06);
        if (phase() < 4 && getHealth() <= getMaxHealth() * PHASE_ENDS[phase() - 1] + 0.01f) {
            startPhase(level, phase() + 1);
            return;
        }
        if (state() == State.MOVE && move() == Move.MARKED_EXECUTION && clock < strikeEnd) {
            interrupt += (float) (taken * healthScale());
            if (interrupt >= INTERRUPT_DAMAGE * (1 + 0.6f * (fight.players() - 1))) {
                if (spotMarker != null) spotMarker.discard();
                say(level, ModContent.STAGGER.get(), 3f, 1f);
                tell(level, "message.voidreaver.interrupted", ChatFormatting.AQUA);
                setState(State.STAGGER);
            }
        }
    }

    private void parry(ServerLevel level, ServerPlayer p, float amount) {
        say(level, ModContent.PARRIED.get(), 2.5f, 1f);
        level.broadcastEntityEvent(this, SHAKE_LIGHT);
        Vec3 at = position().add(forward().scale(1)).add(0, 2.1, 0);
        level.sendParticles(ModContent.BLADE_GLINT.get(), at.x, at.y, at.z, 8, 0.4, 0.4, 0.4, 0);
        p.hurtServer(level, source(level, ModContent.REFLECTED, this), Math.min(amount * 0.6f, Damage.raw(3)));
        Vec3 away = dir(p).scale(0.9);
        p.setDeltaMovement(away.x, 0.3, away.z);
        p.hurtMarked = true;
        setState(State.PARRY_HIT);
    }

    public void onTotemUsed(ServerLevel level) {
        totems.add(tickCount);
        if (nightmare() && !isDeadOrDying()) {
            float top = phase() == 1 ? 1 : (float) PHASE_ENDS[phase() - 2];                          // never back into an earlier phase
            if (phase() < 4) setHealth(Math.min(getHealth() + getMaxHealth() * 0.05f, Math.max(getHealth(), getMaxHealth() * top)));
            else setHealth(getHealth() + getMaxHealth() * 0.05f);
        }
        say(level, ModContent.ROAR.get(), 2.5f, 1.3f);
        tell(level, "message.voidreaver.totem", ChatFormatting.RED);
    }

    // ================================================================== dealing damage

    public void strikePlayer(ServerLevel level, ServerPlayer p, ResourceKey<DamageType> type, double hearts, double push, Entity direct) {
        float amount = (float) (Damage.raw(hearts * (nightmare() ? 1.4 : 1)) * VRConfig.DAMAGE.get());
        if (amount <= 0) return;
        boolean hurt = p.hurtServer(level, source(level, type, direct), amount);
        if (!hurt) return;
        if (type != ModContent.SHADOW) say(level, ModContent.HIT.get(), 1.6f, 0.95f + random.nextFloat() * 0.1f);
        if (push > 0) p.knockback(push, direct.getX() - p.getX(), direct.getZ() - p.getZ());
    }

    private void execute(ServerLevel level, ServerPlayer p) {
        p.hurtServer(level, source(level, ModContent.EXECUTION, this), 100000f);
    }

    private DamageSource source(ServerLevel level, ResourceKey<DamageType> type, Entity direct) {
        return new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(type), direct, this);
    }

    private void breakShield(ServerLevel level, ServerPlayer p) {
        ItemStack shield = p.getUseItem();
        BlocksAttacks b = shield.get(DataComponents.BLOCKS_ATTACKS);
        if (b != null) b.disable(level, p, nightmare() ? 8f : 5f, shield);
        p.stopUsingItem();
    }

    /** Feet clear of the ground by about a third of a block: that is a jump. Works on slopes and pillars too. */
    public static boolean airborne(ServerPlayer p) {
        return !p.onGround() && p.level().noCollision(p, p.getBoundingBox().move(0, -0.35, 0));
    }

    // ================================================================== health pool

    /** Minecraft stops max health at 1024. Above that, damage is scaled down instead, so the real pool is as big as it should be. */
    private double pool() {
        return VRConfig.HEALTH.get() * (nightmare() ? 1.4 : 1) * (1 + VRConfig.HEALTH_PER_PLAYER.get() * (fight.players() - 1));
    }

    private double healthScale() {
        return Math.max(1, pool() / getMaxHealth());
    }

    private void refill(double fraction) {
        AttributeInstance hp = getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(Math.min(1000, pool()));
        setHealth((float) (getMaxHealth() * fraction));
    }

    private void keepHealthInStep() {
        double want = Math.min(1000, pool());
        if (Math.abs(getMaxHealth() - want) > 0.5) refill(getHealth() / getMaxHealth());
    }

    // ================================================================== not getting stuck

    private void freeItself(ServerLevel level, @Nullable ServerPlayer target) {
        if (noPhysics || isInvisible()) return;
        for (VehicleEntity v : level.getEntitiesOfClass(VehicleEntity.class, getBoundingBox().inflate(1.2))) v.hurtServer(level, damageSources().mobAttack(this), 1000);
        if (isPassenger()) stopRiding();
        if (tickCount % 4 == 0 && VRConfig.BLOCK_BREAKING.get()) breakBlocks(level, getBoundingBox().inflate(0.15, 0, 0.15).contract(0, -0.05, 0), false);
        boolean wants = state() == State.IDLE && target != null && (flat(target) > 4 || Math.abs(target.getY() - getY()) > 3);
        boolean moved = Math.hypot(getX() - xOld, getZ() - zOld) > 0.04;
        stuck = wants && !moved ? stuck + 1 : 0;
        if (stuck > 8 && stuck % 6 == 0 && VRConfig.BLOCK_BREAKING.get()) breakBlocks(level, getBoundingBox().move(forward().scale(0.9)).inflate(0.2, 0, 0.2).expandTowards(0, 0.4, 0), true);
        if (stuck > 50 && target != null) {                                                        // still stuck: step through the shadows
            stuck = 0;
            say(level, ModContent.VANISH.get(), 2f, 1f);
            burst(level, position().add(0, 2, 0), 40, 0.1);
            setPos(behind(level, target));
        }
        if (!inside(position(), 0)) setPos(keepIn(position()));
    }

    /** Breaks what holds it: solid blocks, cobwebs, powder snow. Never bedrock-like blocks. Drops items. */
    private void breakBlocks(ServerLevel level, AABB box, boolean all) {
        boolean any = false;
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY + 0.01, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            BlockState b = level.getBlockState(p);
            if (b.isAir() || b.getDestroySpeed(level, p) < 0) continue;
            boolean floor = p.getY() < Mth.floor(home.y + 0.5);                                    // it never digs: out of a pit it steps through the shadows
            boolean sticky = b.is(Blocks.COBWEB) || b.is(Blocks.POWDER_SNOW) || b.is(Blocks.SWEET_BERRY_BUSH);
            boolean solid = !floor && !b.getCollisionShape(level, p).isEmpty() && (all || b.getCollisionShape(level, p).bounds().move(p).intersects(getBoundingBox().deflate(0.01)));
            if (sticky || solid) any |= level.destroyBlock(p.immutable(), true, this);
        }
        if (any) say(level, ModContent.SWING_HEAVY.get(), 1.5f, 0.8f);
    }

    /** Pillar Cleave: cuts out the column under the target's feet. */
    private void cutPillar(ServerLevel level) {
        if (!VRConfig.BLOCK_BREAKING.get()) return;
        BlockPos c = BlockPos.containing(spot);
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-2, -4, -2), c.offset(2, 0, 2))) {
            if (p.getY() < Mth.floor(home.y + 0.5)) continue;                                      // the arena floor stays
            BlockState b = level.getBlockState(p);
            if (!b.isAir() && b.getDestroySpeed(level, p) >= 0) level.destroyBlock(p.immutable(), true, this);
        }
    }

    // ================================================================== small helpers

    private @Nullable ServerPlayer target(ServerLevel level) {
        List<ServerPlayer> all = fight.active(level);
        if (all.isEmpty()) return null;
        ServerPlayer now = prey == null ? null : all.stream().filter(p -> p.getUUID().equals(prey)).findFirst().orElse(null);
        boolean busy = state() == State.MOVE || state() == State.GRAB_HOLD || state() == State.HIDDEN;
        if (now == null || !busy && --switchTimer <= 0) {                                           // someone else's turn
            ServerPlayer keep = now;
            List<ServerPlayer> others = all.stream().filter(p -> p != keep).toList();
            now = others.isEmpty() ? all.getFirst() : others.get(random.nextInt(others.size()));
            prey = now.getUUID();
            switchTimer = 120 + random.nextInt(100);
        }
        setTarget(now);
        return now;
    }

    private void prune(List<Integer> times, int keep) { times.removeIf(t -> tickCount - t > keep); }
    private double flat(Entity e) { return Math.hypot(e.getX() - getX(), e.getZ() - getZ()); }
    private Vec3 dir(Entity e) { Vec3 v = new Vec3(e.getX() - getX(), 0, e.getZ() - getZ()); return v.lengthSqr() < 1e-6 ? forward() : v.normalize(); }
    private Vec3 forward() { double r = Math.toRadians(yaw); return new Vec3(-Math.sin(r), 0, Math.cos(r)); }
    private void hold() { setDeltaMovement(0, noPhysics ? 0 : getDeltaMovement().y, 0); if (state() == State.IDLE) entityData.set(GAIT, 0); face(); }
    private void glide(Vec3 v) { v = keepInside(v); setDeltaMovement(v.x, getDeltaMovement().y, v.z); face(); }
    private void turnTo(Entity e, double rate) { yaw = Facing.turn(yaw, Facing.yawTo(e.getX() - getX(), e.getZ() - getZ()), rate); face(); }
    private void face() { setYRot((float) yaw); yBodyRot = yHeadRot = (float) yaw; }
    private boolean inFront(Entity e) { return dir(e).dot(forward()) > -0.2; }
    private boolean inside(Vec3 p, double margin) { double r = fight.radius - margin; return !fight.running() || (p.x - fight.center.x) * (p.x - fight.center.x) + (p.z - fight.center.z) * (p.z - fight.center.z) < r * r; }
    private Vec3 keepInside(Vec3 v) { return inside(position().add(v), 1) ? v : Vec3.ZERO; }
    private Vec3 keepIn(Vec3 p) { Vec3 d = new Vec3(p.x - fight.center.x, 0, p.z - fight.center.z).normalize().scale(fight.radius - 1.5); return new Vec3(fight.center.x + d.x, Math.max(p.y, home.y), fight.center.z + d.z); }

    /** The floor under a point, looking a few blocks up and down. */
    private static Vec3 ground(ServerLevel level, Vec3 at) {
        BlockPos p = BlockPos.containing(at.x, at.y + 2, at.z);
        for (int i = 0; i < 10; i++, p = p.below())
            if (level.getBlockState(p).getCollisionShape(level, p).isEmpty() && !level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty())
                return new Vec3(at.x, p.getY() - 1 + level.getBlockState(p.below()).getCollisionShape(level, p.below()).max(net.minecraft.core.Direction.Axis.Y), at.z);
        return at;
    }

    private void say(ServerLevel level, SoundEvent sound, float volume, float pitch) { level.playSound(null, getX(), getY() + 2, getZ(), sound, SoundSource.HOSTILE, volume, pitch); }
    private void tell(ServerLevel level, String key, ChatFormatting color) { for (ServerPlayer p : fight.active(level)) p.displayClientMessage(Component.translatable(key).withStyle(color), true); }
    private void burst(ServerLevel level, Vec3 at, int n, double speed) { level.sendParticles(ModContent.VOID_EMBER.get(), at.x, at.y, at.z, n, 0.5, 1, 0.5, speed); }

    /** The moment the boss commits. Move now. */
    private void glint(ServerLevel level, boolean lethal) {
        Vec3 at = position().add(forward().scale(0.6)).add(0, lethal ? 4.6 : 3.2, 0);
        ParticleOptions g = ModContent.BLADE_GLINT.get();
        level.sendParticles(g, at.x, at.y, at.z, lethal ? 10 : 2, lethal ? 0.5 : 0.1, 0.2, lethal ? 0.5 : 0.1, 0);
        say(level, ModContent.GLINT.get(), lethal ? 3f : 1.1f, lethal ? 0.7f : 1.1f);
    }

    private void slam(ServerLevel level, double size) {
        say(level, ModContent.SLAM.get(), 3f, 1f);
        level.broadcastEntityEvent(this, size > 1 ? SHAKE_HEAVY : SHAKE_LIGHT);
        Vec3 at = position().add(forward().scale(1.8));
        burst(level, at, (int) (60 * size), 0.25);
        level.sendParticles(ParticleTypes.SMOKE, at.x, at.y + 0.2, at.z, (int) (30 * size), 1.2, 0.1, 1.2, 0.04);
    }

    private void trail(ServerLevel level, Strike s) {
        if (s.shape() == Strike.Shape.ARC || s.shape() == Strike.Shape.RING) {
            double half = s.shape() == Strike.Shape.RING ? 180 : Math.max(35, s.width()), y = s.shape() == Strike.Shape.RING ? 0.4 : 1.6;
            for (double a = -half; a <= half; a += 9) {
                double r = Math.toRadians(yaw + a);
                level.sendParticles(ModContent.VOID_EMBER.get(), getX() - Math.sin(r) * s.range() * 0.85, getY() + y, getZ() + Math.cos(r) * s.range() * 0.85, 1, 0.05, 0.12, 0.05, 0);
            }
        } else if (s.shape() == Strike.Shape.LINE) {
            Vec3 f = forward();
            for (double d = 0.8; d < s.range(); d += 0.6) level.sendParticles(ModContent.VOID_EMBER.get(), lineFrom.x + f.x * d, lineFrom.y + 1.3, lineFrom.z + f.z * d, 1, 0.08, 0.3, 0.08, 0);
        } else if (s.shape() == Strike.Shape.COLUMN) level.sendParticles(ModContent.VOID_EMBER.get(), getX(), getY() + 6, getZ(), 60, 0.7, 2.5, 0.7, 0.05);
    }

    // ================================================================== death

    @Override
    public void die(DamageSource source) {
        if (isRemoved() || dead) return;
        killingBlow = source;
        super.die(source);
        if (!(level() instanceof ServerLevel level) || !dead) return;
        endLeap();
        setInvisible(false);
        waves.clear();
        zones.clear();
        setState(State.DEATH);
        say(level, ModContent.DEATH.get(), 4f, 1f);
        fight.reward(level);
        tell(level, "message.voidreaver.slain", ChatFormatting.GOLD);
        fight.stop();
        level.broadcastEntityEvent(this, SHAKE_QUAKE);
    }

    /** Loot waits until the body is gone. */
    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {}

    @Override
    protected void tickDeath() {
        deathTime++;
        setDeltaMovement(0, getDeltaMovement().y, 0);
        if (!(level() instanceof ServerLevel level)) return;
        level.sendParticles(ModContent.VOID_EMBER.get(), getX(), getY() + 1.8, getZ(), deathTime > 84 ? 16 : 3, 0.5, 1, 0.5, 0.06);
        if (deathTime < 110 || isRemoved()) return;
        burst(level, position().add(0, 2, 0), 160, 0.5);
        level.broadcastEntityEvent(this, SHAKE_HEAVY);
        super.dropAllDeathLoot(level, killingBlow == null ? damageSources().generic() : killingBlow);
        if (nightmare()) spawnAtLocation(level, new ItemStack(ModContent.DEICIDE.get()), 1f);
        remove(RemovalReason.KILLED);
    }

    /** The drops are first come, first served, but they do not burn, despawn or roll away. */
    @Override
    public @Nullable ItemEntity spawnAtLocation(ServerLevel level, ItemStack stack, float yOffset) {
        ItemEntity item = super.spawnAtLocation(level, stack, yOffset);
        if (item != null) {
            item.setUnlimitedLifetime();
            item.setGlowingTag(true);
            item.setDeltaMovement(0, 0.2, 0);
        }
        return item;
    }

    // ================================================================== immunities and vanilla rules

    @Override protected boolean isAlwaysExperienceDropper() { return true; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public void checkDespawn() {}
    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity other) {}
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public void makeStuckInBlock(BlockState state, Vec3 slow) {}
    @Override public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) { return false; }
    @Override public boolean canUsePortal(boolean passengers) { return false; }
    @Override public boolean isPickable() { return super.isPickable() && !isInvisible(); }
    @Override protected @Nullable SoundEvent getHurtSound(DamageSource source) { return null; }
    @Override protected @Nullable SoundEvent getDeathSound() { return null; }
    @Override protected @Nullable SoundEvent getAmbientSound() { return null; }

    // ================================================================== saving

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putBoolean("Nightmare", nightmare());
        out.putDouble("HomeX", home.x);
        out.putDouble("HomeY", home.y);
        out.putDouble("HomeZ", home.z);
    }

    /** A saved fight never resumes: if the chunk was unloaded, everybody had left. */
    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        entityData.set(NIGHTMARE, in.getBooleanOr("Nightmare", false));
        home = new Vec3(in.getDoubleOr("HomeX", getX()), in.getDoubleOr("HomeY", getY()), in.getDoubleOr("HomeZ", getZ()));
        setInvisible(false);
        setNoGravity(false);
        if (getHealth() > 0) {
            entityData.set(PHASE, 1);
            setPos(home);
            refill(1);
            setState(State.DORMANT);
        }
    }
}
