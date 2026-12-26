package com.tensquared.voidreaver.selftest;

import com.mojang.authlib.GameProfile;
import com.tensquared.voidreaver.combat.*;
import com.tensquared.voidreaver.entity.*;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.*;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** A real ServerPlayer driven by code: walks, jumps and swings with vanilla speeds. */
final class Bot {
    enum Mind { IDLE, COUNTER, FIGHT }

    final ServerPlayer p;
    private final ServerLevel level;
    private final Connection connection;
    Mind mind = Mind.IDLE;
    private double vy;
    int side = 1;
    private Move seen;
    private int since, dodgeKey = -1;
    private Vec3 dodge = Vec3.ZERO;

    Bot(ServerLevel level, String name, Vec3 at) {
        this.level = level;
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUIDUtil.createOfflinePlayerUUID(name), name), false);
        p = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
        connection = new Connection(PacketFlow.SERVERBOUND) {
            @Override public boolean isMemoryConnection() { return true; }
            @Override public void send(Packet<?> packet, ChannelFutureListener l, boolean flush) {
                super.send(packet, l, flush);
                if (packet instanceof ClientboundKeepAlivePacket k) p.connection.handleKeepAlive(new ServerboundKeepAlivePacket(k.getId()));
                if (channel() instanceof EmbeddedChannel c) c.releaseOutbound();
            }
        };
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, p, cookie);
        level.getServer().getConnection().getConnections().add(connection);
        p.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        p.connection.markClientLoaded();
        place(at);
        gear();
    }

    void leave() {
        level.getServer().getConnection().getConnections().remove(connection);
        level.getServer().getPlayerList().remove(p);
    }

    void place(Vec3 at) {
        p.teleportTo(at.x, at.y, at.z);
        ack();
        p.setDeltaMovement(Vec3.ZERO);
        vy = 0;
    }

    /** Answers the "did you arrive" question every teleport asks. */
    private void ack() { p.connection.resetPosition(); }

    void gear() {
        p.setItemSlot(EquipmentSlot.HEAD, ench(Items.NETHERITE_HELMET, Enchantments.PROTECTION, 4));
        p.setItemSlot(EquipmentSlot.CHEST, ench(Items.NETHERITE_CHESTPLATE, Enchantments.PROTECTION, 4));
        p.setItemSlot(EquipmentSlot.LEGS, ench(Items.NETHERITE_LEGGINGS, Enchantments.PROTECTION, 4));
        p.setItemSlot(EquipmentSlot.FEET, ench(Items.NETHERITE_BOOTS, Enchantments.PROTECTION, 4));
        p.setItemSlot(EquipmentSlot.MAINHAND, ench(Items.NETHERITE_SWORD, Enchantments.SHARPNESS, 5));
        p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        heal();
    }

    void heal() {
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(17);
        p.invulnerableTime = 0;
    }

    ItemStack ench(Item item, ResourceKey<Enchantment> e, int lvl) {
        ItemStack s = new ItemStack(item);
        Holder<Enchantment> h = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(e);
        s.enchant(h, lvl);
        return s;
    }

    void jump() { if (p.onGround()) vy = 0.42; }

    /** One tick of thinking and walking. Called right before the server ticks. */
    void step(ExecutionerEntity boss) {
        if (!p.isAlive()) return;
        Vec3 want = Vec3.ZERO;
        if (boss != null && mind != Mind.IDLE) want = think(boss);
        Vec3 kick = p.getDeltaMovement();
        if (p.hurtMarked) { vy = kick.y; p.hurtMarked = false; }
        vy = (vy - 0.08) * 0.98;
        if (p.onGround() && vy < 0) vy = -0.08;
        p.move(MoverType.SELF, new Vec3(want.x + kick.x, vy, want.z + kick.z));
        double f = p.onGround() ? 0.546 : 0.91;
        p.setDeltaMovement(Math.abs(kick.x * f) < 0.003 ? 0 : kick.x * f, 0, Math.abs(kick.z * f) < 0.003 ? 0 : kick.z * f);
        p.fallDistance = 0;
        ack();
    }

    private Vec3 think(ExecutionerEntity b) {
        Vec3 d = p.position().subtract(b.position());
        double flat = Math.max(0.01, Math.hypot(d.x, d.z));
        Vec3 out = new Vec3(d.x / flat, 0, d.z / flat), sideways = new Vec3(-out.z * side, 0, out.x * side);
        p.setYRot((float) Facing.yawTo(-d.x, -d.z));
        Move m = b.state() == ExecutionerEntity.State.MOVE ? b.move() : null;
        if (m != seen) { seen = m; since = 0; } else since++;

        // things on the ground come first
        Vec3 push = Vec3.ZERO;
        for (MarkerEntity k : level.getEntitiesOfClass(MarkerEntity.class, p.getBoundingBox().inflate(40))) {
            Vec3 q = p.position().subtract(k.position());
            double r = Math.hypot(q.x, q.z);
            if (k.kind() == MarkerEntity.WAVE) {
                double gap = r - k.radius(0);
                if (gap > 0 && gap < 1.9) jump();
            } else if ((k.kind() == MarkerEntity.ZONE || k.kind() == MarkerEntity.WARNING && m != Move.LOW_REAP) && r < k.radius(0) + 0.7)
                push = push.add((r < 0.05 ? sideways : new Vec3(q.x / r, 0, q.z / r)).scale(k.radius(0) + 0.8 - r));
        }
        if (push.lengthSqr() > 1e-4) return push.normalize().scale(0.28);
        for (ReturningBladeEntity k : level.getEntitiesOfClass(ReturningBladeEntity.class, p.getBoundingBox().inflate(9))) {
            Vec3 q = p.position().subtract(k.position());
            if (k.getY() < b.getY() + 0.7 && Math.hypot(q.x, q.z) < 3.2) { jump(); continue; }
            Vec3 v = k.position().subtract(new Vec3(k.xOld, k.yOld, k.zOld));
            double cross = v.x * q.z - v.z * q.x;
            Vec3 away = new Vec3(-v.z, 0, v.x);
            double speed = Math.hypot(v.x, v.z);
            if (speed > 0.1 && v.x * q.x + v.z * q.z > 0 && Math.abs(cross) / speed < 1.3) return away.normalize().scale(cross >= 0 ? 0.28 : -0.28);
        }
        for (ShadowCloneEntity c : level.getEntitiesOfClass(ShadowCloneEntity.class, p.getBoundingBox().inflate(3.2))) {
            p.attack(c);
            break;
        }

        if (m != null && since > 4) {
            Strike s = m.strikes.get(Math.min(b.blow(), m.strikes.size() - 1));
            int left = b.ticksLeft(), key = m.ordinal() * 100 + b.blow();
            if (left <= Math.max(7, s.lock()) && dodgeKey != key) { dodgeKey = key; dodge = sideways; }                 // pick a side once per blow
            if (left > Math.max(7, s.lock())) dodgeKey = -1;
            boolean dash = s.lunge() > 2;
            switch (s.shape()) {
                case RING -> { if (left == 5) jump(); return Vec3.ZERO; }
                case IMPACT -> { if (left > s.lock()) { dodgeKey = -1; return Vec3.ZERO; } if (dodgeKey != key) { dodgeKey = key; dodge = sideways; } return dodge.scale(0.28); }
                case COLUMN, CAST -> { if (s.lock() > 0 && left <= s.lock()) return sideways.scale(0.28); return mind == Mind.FIGHT && m != Move.PARRY_STANCE && flat > 3 ? out.scale(-0.2) : Vec3.ZERO; }
                default -> {
                    if (s.shape() == Strike.Shape.ARC && s.width() >= 60) return out.scale(m == Move.VANISH_STRIKE ? 0.28 : 0.2158);
                    return left <= Math.max(7, s.lock()) ? (dash ? dodge : sideways).scale(0.28) : Vec3.ZERO;
                }
            }
        }
        if (mind != Mind.FIGHT) return Vec3.ZERO;
        // punish: crit when it is open
        if (flat > 2.6) return out.scale(-0.28);
        if (b.open() || b.state() == ExecutionerEntity.State.IDLE || m == Move.MARKED_EXECUTION) {
            if (p.getAttackStrengthScale(0.5f) > 0.95f) {
                if (p.onGround()) jump();
                else if (vy < -0.05) { p.fallDistance = 0.3; hit(b); p.fallDistance = 0; }
            }
        }
        return Vec3.ZERO;
    }

    void hit(Entity e) {
        p.attack(e);
        p.swing(InteractionHand.MAIN_HAND);
    }
}
