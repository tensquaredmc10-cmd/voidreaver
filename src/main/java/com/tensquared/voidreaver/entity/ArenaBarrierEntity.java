package com.tensquared.voidreaver.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.manager.AnimatableManager;

/** The visible wall. Keeping players in is done by {@code ArenaFight}; this only shows where it is. */
public class ArenaBarrierEntity extends EffectEntity {
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(ArenaBarrierEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(ArenaBarrierEntity.class, EntityDataSerializers.INT);

    public ArenaBarrierEntity(EntityType<? extends ArenaBarrierEntity> type, Level level) {
        super(type, level);
    }

    public void setup(ExecutionerEntity owner, double radius) {
        entityData.set(OWNER, owner.getId());
        entityData.set(RADIUS, (float) radius);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(RADIUS, 30f);
        b.define(OWNER, -1);
    }

    public float radius() {
        return entityData.get(RADIUS);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            ExecutionerEntity b = boss(level(), entityData.get(OWNER));
            if (b == null || !b.fighting()) discard();
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}
}
