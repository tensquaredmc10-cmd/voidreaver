package com.tensquared.voidreaver.fight;

import com.tensquared.voidreaver.VRConfig;
import com.tensquared.voidreaver.VoidReaver;
import com.tensquared.voidreaver.entity.ExecutionerEntity;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Who is in the fight and where it happens. Server only.
 * Players inside the ring when it starts (or who walk in later) are fighters. The wall keeps fighters in and keeps players
 * who died or left out. When no fighter is left for five seconds, the boss resets.
 */
public final class ArenaFight {
    private static final int EMPTY_LIMIT = 100;
    /** Pushed further out than this (teleport, pearl), a fighter counts as gone. */
    private static final double LEFT_DISTANCE = 12;

    private final ExecutionerEntity boss;
    public Vec3 center = Vec3.ZERO;
    public double radius = 30;
    private boolean running;
    private int empty, most;
    private final Set<UUID> fighters = new LinkedHashSet<>(), out = new HashSet<>(), wasHit = new HashSet<>(), present = new HashSet<>();

    public ArenaFight(ExecutionerEntity boss) {
        this.boss = boss;
    }

    public boolean running() {
        return running;
    }

    public void start(ServerLevel level) {
        running = true;
        radius = VRConfig.ARENA_SIZE.get() / 2;
        empty = most = 0;
        fighters.clear();
        out.clear();
        wasHit.clear();
        present.clear();
        recruit(level);
        present.addAll(fighters);
    }

    public void stop() {
        running = false;
        fighters.clear();
    }

    /** Alive survival/adventure fighters who are in the arena right now. */
    public List<ServerPlayer> active(ServerLevel level) {
        List<ServerPlayer> list = new ArrayList<>();
        if (!running) return list;
        for (UUID id : fighters)
            if (level.getPlayerByUUID(id) instanceof ServerPlayer p && playable(p)) list.add(p);
        return list;
    }

    public ServerPlayer nearest(ServerLevel level, Vec3 to) {
        return active(level).stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(to))).orElse(null);
    }

    public boolean isFighter(ServerPlayer p) {
        return running && fighters.contains(p.getUUID());
    }

    /** The largest number of players this attempt has had. Health never scales back down when someone dies. */
    public int players() {
        return Math.max(1, most);
    }

    public void markHit(ServerPlayer p) {
        wasHit.add(p.getUUID());
    }

    /** @return false when everyone is gone and the boss should reset */
    public boolean tick(ServerLevel level) {
        recruit(level);
        for (UUID id : List.copyOf(fighters)) {
            if (!(level.getPlayerByUUID(id) instanceof ServerPlayer p)) continue;               // logged out or changed dimension: may come back within the limit
            if (!p.isAlive()) {
                fighters.remove(id);
                out.add(id);
                continue;
            }
            if (!playable(p)) continue;
            double dx = p.getX() - center.x, dz = p.getZ() - center.z, d = Math.sqrt(dx * dx + dz * dz);
            if (d > radius + LEFT_DISTANCE || Math.abs(p.getY() - center.y) > 60) {
                fighters.remove(id);
                out.add(id);
            } else if (d > radius - 0.6) {
                double in = radius - 1.2;
                if (p.isPassenger()) p.stopRiding();
                if (d > radius) p.teleportTo(center.x + dx / d * in, p.getY(), center.z + dz / d * in);
                p.setDeltaMovement(-dx / d * 0.35, Math.min(0.1, p.getDeltaMovement().y), -dz / d * 0.35);
                p.hurtMarked = true;
            } else if (p.isFallFlying()) {
                p.stopFallFlying();                                                              // no circling overhead
            }
        }
        for (ServerPlayer p : level.players())                                                   // the fallen and other latecomers stay outside
            if (out.contains(p.getUUID()) && playable(p)) {
                double dx = p.getX() - center.x, dz = p.getZ() - center.z, d = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
                if (d < radius + 0.5 && Math.abs(p.getY() - center.y) < 40) {
                    if (d < radius - 1) p.teleportTo(center.x + dx / d * (radius + 1.5), p.getY() + 0.5, center.z + dz / d * (radius + 1.5));
                    p.setDeltaMovement(dx / d * 0.4, 0.1, dz / d * 0.4);
                    p.hurtMarked = true;
                }
            }
        most = Math.max(most, active(level).size());
        empty = active(level).isEmpty() ? empty + 1 : 0;
        return empty < EMPTY_LIMIT;
    }

    private void recruit(ServerLevel level) {
        for (ServerPlayer p : level.players()) {
            if (!playable(p) || fighters.contains(p.getUUID()) || out.contains(p.getUUID())) continue;
            double dx = p.getX() - center.x, dz = p.getZ() - center.z;
            if (dx * dx + dz * dz < (radius - 1) * (radius - 1) && Math.abs(p.getY() - center.y) < 30) fighters.add(p.getUUID());
        }
    }

    private static boolean playable(ServerPlayer p) {
        return p.isAlive() && !p.isCreative() && !p.isSpectator();
    }

    /** Win: everyone still standing gets the advancement; the hidden one needs a whole fight without a scratch. */
    public void reward(ServerLevel level) {
        for (ServerPlayer p : active(level)) {
            grant(level, p, "executioner_slain");
            if (boss.nightmare()) grant(level, p, "nightmare_slain");
            if (present.contains(p.getUUID()) && !wasHit.contains(p.getUUID())) grant(level, p, "flawless");
        }
    }

    private static void grant(ServerLevel level, ServerPlayer p, String name) {
        AdvancementHolder a = level.getServer().getAdvancements().get(VoidReaver.id(name));
        if (a != null) p.getAdvancements().award(a, "won");
    }
}
