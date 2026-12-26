package com.tensquared.voidreaver.selftest;

import com.tensquared.voidreaver.VoidReaver;
import com.tensquared.voidreaver.combat.Move;
import com.tensquared.voidreaver.entity.ExecutionerEntity;
import com.tensquared.voidreaver.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;

import java.nio.file.*;

/** Server side of the real-client test: two actual game clients join, watch every phase, and one is kicked and rejoins. */
final class ClientShow {
    private static int t = -1, wait;
    private static ExecutionerEntity boss;
    private static boolean left, back, done;

    static {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.LivingDeathEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) { p.setHealth(20); e.setCanceled(true); }                       // the camera crew must survive
        });
    }

    static void tick(MinecraftServer s) {
        ServerLevel level = s.overworld();
        var players = level.players();
        if (t < 0) {
            if (players.size() < 2 && !(players.size() == 1 && ++wait > 4000) || players.isEmpty()) return;
            if (++wait < 100) return;
            VoidReaver.LOG.info("[selftest] clients online: {}", players.size());
            s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "time set 13000");
            s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "weather clear");
            for (String g : new String[]{"spawn_mobs", "spawn_monsters"}) s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "gamerule " + g + " false");
            s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "kill @e[type=!player]");
            Vec3 mid = Vec3.atBottomCenterOf(new BlockPos(8, -60, 8));
            for (int i = 0; i < players.size(); i++) {
                ServerPlayer p = players.get(i);
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.teleportTo(level, mid.x + (i == 0 ? 0 : 3), mid.y, mid.z + 7, java.util.Set.of(), 180, -8, true);
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100000, 20, true, false));
                p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 100000, 3, true, false));
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModContent.EXECUTIONERS_BLADE.get()));
                p.getInventory().add(new ItemStack(ModContent.DEATH_WARRANT.get()));
                p.getInventory().add(new ItemStack(ModContent.TROPHY_ITEM.get()));
            }
            level.setBlockAndUpdate(BlockPos.containing(mid.add(-4, 0, 3)), ModContent.TROPHY.get().defaultBlockState());
            boss = ExecutionerEntity.summon(level, mid, players.getFirst());
            t = 0;
            return;
        }
        if (done) return;
        t++;
        for (ServerPlayer p : players) if (p.isAlive()) {
            Vec3 d = boss.position().subtract(p.position());
            double r = Math.hypot(d.x, d.z);
            if (t % 20 == 0 && r > 0.1 && t < 1500) {                                              // keep the camera on him
                double k = Math.max(0, r - 7) / r;
                p.teleportTo(level, p.getX() + d.x * k, p.getY(), p.getZ() + d.z * k, java.util.Set.of(), (float) com.tensquared.voidreaver.combat.Facing.yawTo(d.x, d.z), -6, true);
            }
        }
        Move[] show = {Move.THREE_CUT, Move.LOW_REAP, Move.RETURNING_BLADES, Move.SHADOW_CLONES, Move.SHADOW_ZONES, Move.ARENA_SHOCKWAVE, Move.FINAL_VERDICT, Move.PARRY_STANCE};
        if (t == 80) boss.calm();
        if (t >= 100 && t < 900 && t % 100 == 0) boss.practice(level, show[t / 100 - 1]);
        if (t == 880) { boss.discard(); boss = ExecutionerEntity.summon(level, Vec3.atBottomCenterOf(new BlockPos(8, -60, 8)), players.getFirst(), true); for (ServerPlayer p : players) p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModContent.DEICIDE.get())); }
        if (t == 900) boss.forcePhase(level, 2);
        if (t == 1000) boss.forcePhase(level, 3);
        if (t == 1120) boss.forcePhase(level, 4);
        if (t == 1300) for (ServerPlayer p : java.util.List.copyOf(players)) if (p.getName().getString().equals("TesterTwo")) { left = true; p.connection.disconnect(Component.literal("selftest relog")); }
        if (left && !back && t > 1360) for (ServerPlayer p : players) if (p.getName().getString().equals("TesterTwo") && boss.fighting()) { back = true; VoidReaver.LOG.info("[selftest] CLIENT RELOG OK fighter={} phase={}", boss.fight().isFighter(p), boss.phase()); t = Math.max(t, 5000); }
        if (t > 1400 && t < 5000 && !boss.fighting()) { VoidReaver.LOG.info("[selftest] boss reset while waiting"); t = 5000; }
        if (players.isEmpty()) return;
        if (t == 5100 || t == 9000 && !back) { boss.setHealth(1); boss.hurtServer(level, level.damageSources().playerAttack(players.getFirst()), 50); }
        if (boss.isRemoved() && t > 5100) {
            done = true;
            VoidReaver.LOG.info("[selftest] CLIENT SHOW DONE clients={} relog={}", players.size(), back);
            try { Files.writeString(Path.of("clients_result.txt"), "done relog=" + back); } catch (Exception ignored) {}
            s.halt(false);
        }
    }
}
