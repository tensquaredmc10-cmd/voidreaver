package com.tensquared.voidreaver.entity;

import com.tensquared.voidreaver.item.Awakening;
import com.tensquared.voidreaver.item.DeicideEvents;
import com.tensquared.voidreaver.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.manager.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;

import java.util.HashSet;
import java.util.Set;

/** The three things Deicide's Awakening puts into the world: the wings, the flying slashes and the falling blades. */
public abstract class DivineEntity extends EffectEntity {
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(DivineEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(DivineEntity.class, EntityDataSerializers.FLOAT);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");

    protected DivineEntity(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(OWNER, -1);
        b.define(SIZE, 1f);
    }

    public Player owner() {
        return level().getEntity(entityData.get(OWNER)) instanceof Player p ? p : null;
    }

    public float size() {
        return entityData.get(SIZE);
    }

    protected void setup(Player owner, double size) {
        entityData.set(OWNER, owner.getId());
        entityData.set(SIZE, (float) size);
    }

    @Override
    public float getVisualRotationYInDegrees() {
        return getYRot();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<DivineEntity>("main", 0, test -> test.setAndContinue(IDLE)));
    }

    // ------------------------------------------------------------------ wings and halo, glued to the player
    public static final class Aura extends DivineEntity {
        public Aura(EntityType<? extends Aura> type, Level level) {
            super(type, level);
        }

        public static Aura spawn(ServerLevel level, ServerPlayer p) {
            Aura a = ModContent.DIVINE_AURA.get().create(level, EntitySpawnReason.TRIGGERED);
            if (a == null) return null;
            a.setup(p, 1);
            a.setPos(p.position());
            level.addFreshEntity(a);
            return a;
        }

        @Override
        public void tick() {
            super.tick();
            Player p = owner();
            if (level().isClientSide()) {
                if (p != null) for (int i = 0; i < 2; i++)
                    level().addParticle(ModContent.GOLD_EMBER.get(), p.getRandomX(1.4), p.getY() + random.nextDouble() * (p.isLocalPlayer() ? 0.4 : 2.2), p.getRandomZ(1.4), 0, 0.04, 0);
                return;
            }
            if (p == null || !p.isAlive() || tickCount > Awakening.DURATION + 40) discard();
            else setPos(p.position());
        }
    }

    // ------------------------------------------------------------------ a crescent that flies straight and cuts everything once
    public static final class Slash extends DivineEntity {
        private Vec3 velocity = Vec3.ZERO;
        private int life = 16;
        private boolean finisher;
        private double floor;
        private final Set<Integer> hit = new HashSet<>();

        public Slash(EntityType<? extends Slash> type, Level level) {
            super(type, level);
        }

        public static void spawn(ServerLevel level, ServerPlayer p, Vec3 at, Vec3 dir, double size, double speed, int life, boolean finisher, double floor) {
            Slash s = ModContent.GOLDEN_SLASH.get().create(level, EntitySpawnReason.TRIGGERED);
            if (s == null) return;
            s.setup(p, size);
            s.velocity = dir.normalize().scale(speed);
            s.life = life;
            s.finisher = finisher;
            s.floor = floor;
            s.setPos(at);
            s.setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
            level.addFreshEntity(s);
        }

        @Override
        public void tick() {
            super.tick();
            if (!(level() instanceof ServerLevel level)) {
                for (int i = 0; i < 3; i++) level().addParticle(ModContent.GOLD_EMBER.get(), getRandomX(size() * 3), getY() + random.nextDouble() * 0.4, getRandomZ(size() * 3), 0, 0, 0);
                return;
            }
            if (!(owner() instanceof ServerPlayer p) || !p.isAlive() || tickCount > life) {
                discard();
                return;
            }
            Vec3 from = position(), to = from.add(velocity);
            if (finisher) Awakening.splitGround(level, p, from, velocity, floor);
            else {
                BlockPos b = BlockPos.containing(to);
                if (!level.getBlockState(b).getCollisionShape(level, b).isEmpty()) {
                    level.sendParticles(ModContent.GOLD_EMBER.get(), from.x, from.y, from.z, 14, 0.4, 0.4, 0.4, 0.1);
                    discard();
                    return;
                }
            }
            setPos(to);
            Vec3 f = velocity.normalize();
            double tall = finisher ? 5 : 1.4;
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(size() + 1, tall, size() + 1), x -> DeicideEvents.canSmite(p, x))) {
                if (hit.contains(e.getId())) continue;
                Vec3 d = e.position().subtract(from);
                double along = d.x * f.x + d.z * f.z, across = Math.abs(d.x * f.z - d.z * f.x);
                if (along < -1 || along > velocity.length() + 1 || across > size() + e.getBbWidth() / 2) continue;
                hit.add(e.getId());
                if (finisher) DeicideEvents.smite(level, p, e, 300, 8, true);
                else DeicideEvents.smite(level, p, e, 24, 8, false);
                level.sendParticles(ModContent.BLADE_GLINT.get(), e.getX(), e.getY() + e.getBbHeight() * 0.6, e.getZ(), 3, 0.3, 0.3, 0.3, 0);
            }
        }
    }

    // ------------------------------------------------------------------ an execution blade that falls on a marked spot
    public static final class FallingBlade extends DivineEntity {
        private static final double HEIGHT = 18;
        private static final int FALL = 6;
        private int delay = 20;
        private double ground;

        public FallingBlade(EntityType<? extends FallingBlade> type, Level level) {
            super(type, level);
        }

        public static void spawn(ServerLevel level, ServerPlayer p, Vec3 at, int delay) {
            FallingBlade b = ModContent.JUDGEMENT_BLADE.get().create(level, EntitySpawnReason.TRIGGERED);
            if (b == null) return;
            b.setup(p, 1.3);
            b.delay = delay;
            b.ground = at.y;
            b.setPos(at.x, at.y + HEIGHT, at.z);
            b.setYRot(b.random.nextFloat() * 360);
            level.addFreshEntity(b);
            MarkerEntity.spawnFree(level, at, 2.6, 0, delay + 2);
        }

        @Override
        public void tick() {
            super.tick();
            if (!(level() instanceof ServerLevel level)) return;
            if (!(owner() instanceof ServerPlayer p) || tickCount > delay + 26) {
                discard();
                return;
            }
            int left = delay - tickCount;
            if (left < 0) return;
            setPos(getX(), ground + HEIGHT * Math.min(1, left / (double) FALL), getZ());
            if (left > 0) return;
            level.playSound(null, blockPosition(), ModContent.DIVINE_IMPACT.get(), SoundSource.PLAYERS, 1.6f, 0.9f + random.nextFloat() * 0.2f);
            level.sendParticles(ModContent.GOLD_EMBER.get(), getX(), ground + 0.4, getZ(), 40, 1, 0.3, 1, 0.2);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(position(), position()).inflate(3, 4, 3), x -> DeicideEvents.canSmite(p, x)))
                if (Math.hypot(e.getX() - getX(), e.getZ() - getZ()) < 2.6 + e.getBbWidth() / 2) DeicideEvents.smite(level, p, e, 40, 14, false);
        }
    }
}
