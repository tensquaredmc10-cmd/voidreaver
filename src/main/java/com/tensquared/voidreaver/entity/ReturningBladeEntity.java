package com.tensquared.voidreaver.entity;

import com.tensquared.voidreaver.registry.ModContent;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.manager.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * A thrown execution blade. Goes out at chest height (step aside), hangs for a moment, and comes back at ankle height
 * (jump). A straight one (Snap Throw) does not return.
 */
public class ReturningBladeEntity extends EffectEntity {
    private static final RawAnimation SPIN = RawAnimation.begin().thenLoop("spin");
    private static final int OUT = 14, HANG = 9;

    private int owner = -1, age;
    private boolean returns, comingBack;
    private double hearts, ground;
    private Vec3 velocity = Vec3.ZERO;
    private final Set<UUID> hit = new HashSet<>();

    public ReturningBladeEntity(EntityType<? extends ReturningBladeEntity> type, Level level) {
        super(type, level);
    }

    public static void spawn(ServerLevel level, ExecutionerEntity owner, Vec3 direction, double speed, double hearts, boolean returns) {
        ReturningBladeEntity b = ModContent.RETURNING_BLADE.get().create(level, EntitySpawnReason.TRIGGERED);
        if (b == null) return;
        b.owner = owner.getId();
        b.ground = owner.getY();
        b.velocity = direction.normalize().scale(speed);
        b.hearts = hearts;
        b.returns = returns;
        Vec3 at = owner.position().add(b.velocity.normalize().scale(0.9));
        b.setPos(at.x, owner.getY() + 1.1, at.z);
        level.addFreshEntity(b);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {}

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            level().addParticle(ModContent.VOID_EMBER.get(), getX(), getY() + 0.3, getZ(), 0, 0, 0);
            return;
        }
        ExecutionerEntity boss = boss(level, owner);
        age++;
        if (boss == null || !boss.fighting() || age > 70) {
            discard();
            return;
        }
        if (!returns) {
            if (age > 30) discard();
        } else if (age == OUT) {
            velocity = Vec3.ZERO;
        } else if (age > OUT && age < OUT + HANG) {
            setPos(getX(), Math.max(ground + 0.35, getY() - 0.09), getZ());                        // drops to ankle height
        } else if (age >= OUT + HANG) {
            if (!comingBack) {
                comingBack = true;
                hit.clear();
                level.playSound(null, blockPosition(), ModContent.SWING.get(), SoundSource.HOSTILE, 1.4f, 1.5f);
            }
            Vec3 to = boss.position().subtract(position()).multiply(1, 0, 1);
            if (to.lengthSqr() < 1.7) {
                discard();
                return;
            }
            velocity = to.normalize().scale(1.05);
        }
        Vec3 from = position();
        setPos(from.add(velocity));
        for (ServerPlayer p : boss.fight().active(level)) {
            if (hit.contains(p.getUUID())) continue;
            if (distanceToPath(from, position(), p.position()) > 1.0) continue;
            double feet = p.getY() - getY();
            if (feet > 0.35 || feet + p.getBbHeight() < -0.2) continue;                               // jumped over, or passed under
            hit.add(p.getUUID());
            boss.strikePlayer(level, p, ModContent.SLASH, hearts, 0.4, this);
        }
    }

    private static double distanceToPath(Vec3 a, Vec3 b, Vec3 p) {
        double dx = b.x - a.x, dz = b.z - a.z, len = dx * dx + dz * dz;
        double t = len < 1e-6 ? 0 : Math.max(0, Math.min(1, ((p.x - a.x) * dx + (p.z - a.z) * dz) / len));
        return Math.hypot(p.x - a.x - dx * t, p.z - a.z - dz * t);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<ReturningBladeEntity>("spin", 0, test -> test.setAndContinue(SPIN)));
    }
}
