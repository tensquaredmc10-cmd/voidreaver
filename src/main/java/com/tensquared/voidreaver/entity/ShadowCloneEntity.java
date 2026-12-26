package com.tensquared.voidreaver.entity;

import com.tensquared.voidreaver.combat.Facing;
import com.tensquared.voidreaver.combat.Move;
import com.tensquared.voidreaver.combat.Strike;
import com.tensquared.voidreaver.registry.ModContent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.manager.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** Looks like the boss but has no glowing cracks. Dies to one hit; cuts once and fades if you let it. */
public class ShadowCloneEntity extends Monster implements GeoEntity {
    private static final EntityDataAccessor<Boolean> CUTTING = SynchedEntityData.defineId(ShadowCloneEntity.class, EntityDataSerializers.BOOLEAN);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle"), CUT = RawAnimation.begin().thenPlayAndHold("guard_breaker"), CLOAK = RawAnimation.begin().thenLoop("cloak_wild");
    /** Same swing as Guard Breaker, so the timing you learned there works here. */
    private static final Strike BLOW = Strike.line(Move.GUARD_BREAKER.strikes.getFirst().windup(), 4.4, 0.8, 2, 6, 0);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int owner = -1, wait = 10, age;
    private double yaw;

    public ShadowCloneEntity(EntityType<? extends ShadowCloneEntity> type, Level level) {
        super(type, level);
        this.xpReward = 0;
        setNoAi(false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 1).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.STEP_HEIGHT, 1.2);
    }

    public static void spawn(ServerLevel level, ExecutionerEntity owner, Vec3 at, int wait) {
        ShadowCloneEntity c = ModContent.SHADOW_CLONE.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        if (c == null) return;
        c.owner = owner.getId();
        c.wait = wait;
        c.setPos(at);
        level.addFreshEntity(c);
        level.sendParticles(ModContent.VOID_EMBER.get(), at.x, at.y + 2, at.z, 30, 0.4, 1, 0.4, 0.04);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(CUTTING, false);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        ExecutionerEntity boss = EffectEntity.boss(level, owner);
        if (boss == null || !boss.fighting() || age > wait + 32) {
            fade(level);
            return;
        }
        age++;
        ServerPlayer t = boss.fight().nearest(level, position());
        if (t == null) return;
        int left = wait + BLOW.windup() - age;
        double dx = t.getX() - getX(), dz = t.getZ() - getZ();
        if (left > BLOW.lock()) yaw = age == 1 ? Facing.yawTo(dx, dz) : Facing.turn(yaw, Facing.yawTo(dx, dz), 9);
        setYRot((float) yaw);
        yBodyRot = yHeadRot = (float) yaw;
        double r = Math.toRadians(yaw);
        Vec3 fwd = new Vec3(-Math.sin(r), 0, Math.cos(r));
        boolean walk = age < wait && dx * dx + dz * dz > 9;
        setDeltaMovement(walk ? fwd.x * 0.26 : 0, getDeltaMovement().y, walk ? fwd.z * 0.26 : 0);
        if (age == wait) {
            entityData.set(CUTTING, true);
            level.playSound(null, blockPosition(), ModContent.CUES.get(Move.GUARD_BREAKER).get(), SoundSource.HOSTILE, 1.2f, 1.35f);
        }
        if (left == 0) {
            level.playSound(null, blockPosition(), ModContent.SWING.get(), SoundSource.HOSTILE, 1.4f, 0.8f);
            for (ServerPlayer p : boss.fight().active(level))
                if (BLOW.hits(yaw, p.getX() - getX(), p.getY() - getY(), p.getZ() - getZ(), p.getBbWidth() / 2, p.getBbHeight(), ExecutionerEntity.airborne(p)))
                    boss.strikePlayer(level, p, ModContent.SLASH, BLOW.hearts(), 0.3, this);
        }
    }

    private void fade(ServerLevel level) {
        level.sendParticles(ModContent.VOID_EMBER.get(), getX(), getY() + 2, getZ(), 40, 0.4, 1, 0.4, 0.06);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.6, getZ(), 14, 0.3, 0.9, 0.3, 0.02);
        discard();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (!(source.getEntity() instanceof Player) || amount <= 0) return false;
        level.playSound(null, blockPosition(), ModContent.CLONE_DEATH.get(), SoundSource.HOSTILE, 1.5f, 1f);
        fade(level);
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<ShadowCloneEntity>("main", 3, test -> test.setAndContinue(entityData.get(CUTTING) ? CUT : IDLE)));
        controllers.add(new AnimationController<ShadowCloneEntity>("cloak", 5, test -> test.setAndContinue(CLOAK)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
