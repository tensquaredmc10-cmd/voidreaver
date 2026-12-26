package com.tensquared.voidreaver.entity;

import com.tensquared.voidreaver.registry.ModContent;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.manager.AnimatableManager;

/** A drawing on the ground that shows exactly where an attack will hit. */
public class MarkerEntity extends EffectEntity {
    public static final int WARNING = 0, ZONE = 1, MARK = 2, WAVE = 3, GOLD = 4;
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(MarkerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(MarkerEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> GROWTH = SynchedEntityData.defineId(MarkerEntity.class, EntityDataSerializers.FLOAT);

    private int life = 40, age, owner = -1;

    public MarkerEntity(EntityType<? extends MarkerEntity> type, Level level) {
        super(type, level);
    }

    public static MarkerEntity spawn(ServerLevel level, ExecutionerEntity owner, int kind, Vec3 at, double radius, double growth, int life) {
        MarkerEntity m = ModContent.MARKER.get().create(level, EntitySpawnReason.TRIGGERED);
        if (m == null) return null;
        m.setPos(at.x, at.y + 0.02 + owner.getRandom().nextFloat() * 0.03, at.z);
        m.entityData.set(KIND, kind);
        m.entityData.set(RADIUS, (float) radius);
        m.entityData.set(GROWTH, (float) growth);
        m.life = life;
        m.owner = owner.getId();
        level.addFreshEntity(m);
        return m;
    }

    /** A golden marker that belongs to no boss. */
    public static void spawnFree(ServerLevel level, Vec3 at, double radius, double growth, int life) {
        MarkerEntity m = ModContent.MARKER.get().create(level, EntitySpawnReason.TRIGGERED);
        if (m == null) return;
        m.setPos(at.x, at.y + 0.04, at.z);
        m.entityData.set(KIND, GOLD);
        m.entityData.set(RADIUS, (float) radius);
        m.entityData.set(GROWTH, (float) growth);
        m.life = life;
        level.addFreshEntity(m);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(KIND, WARNING);
        b.define(RADIUS, 1f);
        b.define(GROWTH, 0f);
    }

    public int kind() {
        return entityData.get(KIND);
    }

    /** Radius now, smooth between ticks. */
    public float radius(float partial) {
        return Math.max(0.05f, entityData.get(RADIUS) + entityData.get(GROWTH) * (tickCount + partial));
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && (++age >= life || owner >= 0 && boss(level(), owner) == null)) discard();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}
}
