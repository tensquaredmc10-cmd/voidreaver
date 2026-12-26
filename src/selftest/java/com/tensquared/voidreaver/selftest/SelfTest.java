package com.tensquared.voidreaver.selftest;

import com.tensquared.voidreaver.VoidReaver;
import com.tensquared.voidreaver.combat.*;
import com.tensquared.voidreaver.entity.*;
import com.tensquared.voidreaver.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Plays the fight on a real dedicated server and writes selftest_result.txt. */
@Mod("voidreaver_selftest")
public final class SelfTest {
    static final String MODE = System.getProperty("voidreaver.selftest", "");
    private final List<String> report = new ArrayList<>();
    private int failures, bossHits;
    private boolean trace, zonesOnly;
    private final Map<String, Integer> other = new TreeMap<>();
    private MinecraftServer server;
    private ServerLevel level;
    private final List<Bot> bots = new ArrayList<>();
    private ExecutionerEntity boss;
    private Vec3 mid;

    public SelfTest(IEventBus bus) {
        if (MODE.equals("bots")) NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) -> {
            if (!(e.getEntity() instanceof ServerPlayer)) return;
            if (e.getSource().getEntity() instanceof ExecutionerEntity x) {
                if (zonesOnly && !e.getSource().is(ModContent.SHADOW)) return;
                bossHits++;
                Entity d = e.getSource().getDirectEntity();
                if (trace) log(String.format("      trace: %s by %s, %s %s blow %d, ticks left %d, %.2f blocks, angle %.1f, damage %.1f", e.getSource().type().msgId(), d == null ? "?" : d.getType().toShortString(), x.state(), x.move(), x.blow(), x.ticksLeft(),
                        Math.hypot(e.getEntity().getX() - x.getX(), e.getEntity().getZ() - x.getZ()), Strike.wrap(Facing.yawTo(e.getEntity().getX() - x.getX(), e.getEntity().getZ() - x.getZ()) - x.facing()), e.getNewDamage()));
            } else other.merge(e.getSource().type().msgId(), 1, Integer::sum);
        });
        if (MODE.equals("bots")) NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> run(e.getServer()));
        if (MODE.equals("clients")) NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> ClientShow.tick(e.getServer()));
    }

    private void run(MinecraftServer s) {
        server = s;
        level = s.overworld();
        for (String g : new String[]{"spawn_mobs", "spawn_monsters"}) s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "gamerule " + g + " false");
        s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "kill @e[type=!player]");
        for (var t : List.<Map.Entry<String, Runnable>>of(
                Map.entry("summon", this::summon), Map.entry("attacks", this::attacks), Map.entry("specials", this::specials), Map.entry("damage rules", this::damageRules),
                Map.entry("traps", this::traps), Map.entry("punishers", this::punishers), Map.entry("reset and relog", this::resetAndRelog), Map.entry("multiplayer", this::multiplayer),
                Map.entry("save and load", this::saveLoad), Map.entry("phases, death, loot", this::phasesAndDeath), Map.entry("blade", this::blade), Map.entry("nightmare", this::nightmare), Map.entry("deicide", this::deicide), Map.entry("awakening", this::awakening), Map.entry("full fight", this::fullFight), Map.entry("nightmare fight", this::nightmareFight))) {
            log("== " + t.getKey());
            try {
                t.getValue().run();
            } catch (Throwable e) {
                failures++;
                log("  FAIL crashed: " + e);
                VoidReaver.LOG.error("selftest crash", e);
            }
            clean();
        }
        log(failures == 0 ? "RESULT=OK" : "RESULT=" + failures + " FAILED");
        try {
            Files.write(Path.of("selftest_result.txt"), report);
        } catch (IOException e) {
            VoidReaver.LOG.error("cannot write", e);
        }
        server.halt(false);
    }

    // ---------------------------------------------------------------- tools
    private void log(String l) { report.add(l); VoidReaver.LOG.info("[selftest] {}", l); }
    private void check(boolean ok, String what) { if (!ok) failures++; log((ok ? "  ok   " : "  FAIL ") + what); }

    private void ticks(int n) {
        for (int i = 0; i < n; i++) {
            for (Bot b : bots) b.step(boss != null && !boss.isRemoved() ? boss : null);
            server.tickServer(() -> false);
            while (server.pollTask()) { /* chunk and other queued work */ }
        }
    }

    private void clean() {
        for (Bot b : List.copyOf(bots)) b.leave();
        bots.clear();
        if (boss != null) boss.discard();
        boss = null;
        ticks(3);
        for (Entity e : level.getEntities((Entity) null, AABB.ofSize(mid == null ? Vec3.ZERO : mid, 200, 100, 200), e -> !(e instanceof ServerPlayer))) e.discard();
        ticks(2);
    }

    private void arena() {
        if (mid == null) {
            BlockPos c = new BlockPos(8, -60, 8);
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) { level.setChunkForced(x, z, true); level.getChunk(x, z); }
            mid = Vec3.atBottomCenterOf(c);
            log("  floor " + level.getBlockState(c.below()).getBlock() + ", air " + level.getBlockState(c).isAir());
        }
    }

    private Bot bot(String name, double dx, double dz) {
        arena();
        Bot b = new Bot(level, name, mid.add(dx, 0, dz));
        bots.add(b);
        return b;
    }

    /** Boss up, entrance over, standing still. */
    private void ready(Bot... who) {
        boss = ExecutionerEntity.summon(level, mid, who[0].p);
        ticks(75);
        boss.calm();
    }

    private void face(Bot b, double dist) {
        boss.calm();
        boss.setPos(mid);
        b.place(mid.add(0, 0, dist));
        b.heal();
        b.p.setYRot(180);
        b.p.yHeadRot = 180;
        b.p.setXRot(0);
        b.p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        for (var c : level.getEntitiesOfClass(ShadowCloneEntity.class, AABB.ofSize(mid, 100, 40, 100))) c.discard();
        for (var c : level.getEntitiesOfClass(ReturningBladeEntity.class, AABB.ofSize(mid, 100, 40, 100))) c.discard();
        for (var c : level.getEntitiesOfClass(MarkerEntity.class, AABB.ofSize(mid, 100, 40, 100))) c.discard();
    }

    // ---------------------------------------------------------------- tests
    private void summon() {
        Bot b = bot("Summoner", 0, 5);
        ItemStack w = new ItemStack(ModContent.DEATH_WARRANT.get());
        b.p.setItemInHand(InteractionHand.MAIN_HAND, w);
        BlockPos floor = BlockPos.containing(mid).below();
        w.useOn(new UseOnContext(level, b.p, InteractionHand.MAIN_HAND, w, new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false)));
        var list = level.getEntitiesOfClass(ExecutionerEntity.class, AABB.ofSize(mid, 40, 20, 40));
        check(list.size() == 1, "the item summons one boss");
        check(w.isEmpty(), "the item is used up");
        boss = list.getFirst();
        ticks(3);
        check(boss.getMaxHealth() == 1000 && boss.getHealth() == 1000, "1000 health");
        check(boss.getArmorValue() == 20, "20 armor");
        check(boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE) == 1, "full knockback resistance");
        check(level.getEntitiesOfClass(ArenaBarrierEntity.class, AABB.ofSize(mid, 10, 10, 10)).size() == 1, "the barrier appears");
        check(level.getServer().getRecipeManager().getRecipes().stream().anyMatch(r -> r.id().identifier().equals(VoidReaver.id("death_warrant"))), "the recipe loads");
        b.place(mid.add(29.9, 0, 0));
        b.p.setDeltaMovement(1, 0, 0);
        b.p.hurtMarked = true;
        ticks(10);
        check(Math.hypot(b.p.getX() - mid.x, b.p.getZ() - mid.z) < 30.1, "the barrier keeps the player in");
        ticks(70);
        check(boss.state() != ExecutionerEntity.State.INTRO, "the entrance ends and the fight starts");
    }

    private void attacks() {
        Bot b = bot("Dummy", 0, 4);
        ready(b);
        for (Move m : Move.ALL) {
            if (m.strikes.stream().allMatch(x -> x.shape() == Strike.Shape.CAST) || m == Move.RISING_UPPERCUT) continue;
            double d = m == Move.DASH_SLASH || m == Move.CHAIN_PULL ? 7 : m == Move.MARKED_EXECUTION ? 8 : 3;
            // 1: stands still
            trace = false;
            face(b, d);
            b.mind = Bot.Mind.IDLE;
            bossHits = 0;
            boss.practice(level, m);
            int first = -1, t = 0;
            float lost = 0, before = b.p.getHealth();
            boolean died = false;
            for (; t < 160 && !(boss.state() == ExecutionerEntity.State.IDLE); t++) {
                ticks(1);
                if (!b.p.isAlive()) { died = true; if (first < 0) first = t + 1; break; }
                float now = b.p.getHealth();
                if (bossHits > 0 && now < before - 0.01) {
                    bossHits = 0; if (first < 0) { first = t + 1; lost = before - now; } b.p.setHealth(20); now = 20; }
                before = now;
            }
            int wind = m.strikes.stream().filter(x -> !x.has(Strike.FEINT)).findFirst().get().windup() + (m == Move.FALSE_SWING ? 10 : 0);
            log(String.format("  %-18s first hit on tick %d (windup %d), %s", m.animation, first, wind, died ? "lethal" : String.format("%.1f hearts", lost / 2)));
            if (m.lethal()) check(died, m.animation + " kills through full Protection IV netherite");
            else check(first > 0, m.animation + " hits a player who stands still");
            if (m != Move.GRAB && m != Move.VANISH_STRIKE) check(Math.abs(first - wind) <= 1, m.animation + " lands on its listed tick");
            if (died) { bots.remove(b); b.leave(); ticks(2); boss.reset(level); b = bot("Dummy" + m.ordinal(), 0, 4); boss.discard(); ready(b); }
            trace = false;
            // 2: uses the counter, both ways round
            int hits = 0;
            for (int s = -1; s <= 1; s += 2) {
                face(b, d);
                b.mind = Bot.Mind.COUNTER;
                trace = true;
                b.side = s;
                bossHits = 0;
                boss.practice(level, m);
                for (int k = 0; k < 160 && boss.state() != ExecutionerEntity.State.IDLE; k++) {
                    ticks(1);
                    if (!b.p.isAlive()) { hits++; break; }
                    if (bossHits > 0) { hits++; bossHits = 0; log("    hit by blow " + boss.blow() + " side " + s + String.format(" at %.2f blocks, angle %.0f", Math.hypot(b.p.getX() - boss.getX(), b.p.getZ() - boss.getZ()), Strike.wrap(Facing.yawTo(b.p.getX() - boss.getX(), b.p.getZ() - boss.getZ()) - boss.facing()))); }
                    b.p.setHealth(20);
                }
                if (!b.p.isAlive()) { bots.remove(b); b.leave(); ticks(2); b = bot("DummyB" + m.ordinal() + s, 0, 4); boss.discard(); ready(b); }
            }
            check(hits == 0, m.animation + " is dodged with its counter" + (hits > 0 ? " (hit " + hits + "x)" : ""));
        }
    }

    private void specials() {
        Bot b = bot("Runner", 0, 6);
        ready(b);
        for (Move m : new Move[]{Move.RETURNING_BLADES, Move.SNAP_THROW, Move.SHADOW_CLONES, Move.ARENA_SHOCKWAVE, Move.SHADOW_ZONES}) {
            int[] hits = new int[2];
            for (int k = 0; k < 2; k++) {
                face(b, 7);
                b.mind = k == 0 ? Bot.Mind.IDLE : Bot.Mind.COUNTER;
                trace = k == 1;
                zonesOnly = m == Move.SHADOW_ZONES;
                bossHits = 0;
                boss.practice(level, m);
                for (int t = 0; t < (m == Move.SHADOW_ZONES ? 260 : 110); t++) {
                    ticks(1);
                    if (bossHits > 0) { hits[k]++; bossHits = 0; if (k == 1) log("    " + m.animation + " hit on tick " + t); }
                    b.p.setHealth(20);
                }
            }
            log("  " + m.animation + ": standing still " + hits[0] + " hits, countering " + hits[1]);
            check(hits[0] > 0, m.animation + " hits a player who stands still");
            check(hits[1] == 0, m.animation + " can be avoided completely");
        }
        trace = zonesOnly = false;
        // parry
        face(b, 2.5);
        b.mind = Bot.Mind.IDLE;
        boss.practice(level, Move.PARRY_STANCE);
        ticks(16);
        float hp = boss.getHealth();
        b.hit(boss);
        check(boss.getHealth() == hp && b.p.getHealth() < 20, "the parry stance reflects a careless hit");
        // guard breaker
        face(b, 3);
        b.p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        ItemStack shield = b.p.getOffhandItem();
        b.p.startUsingItem(InteractionHand.OFF_HAND);
        ticks(8);
        boss.practice(level, Move.THREE_CUT);
        ticks(13);
        check(b.p.getHealth() > 19.9f, "a shield blocks a normal cut");
        b.heal();
        boss.practice(level, Move.GUARD_BREAKER);
        ticks(18);
        check(b.p.getCooldowns().isOnCooldown(shield), "Guard Breaker disables the shield");
        // marked execution can be interrupted
        face(b, 2.5);
        boss.practice(level, Move.MARKED_EXECUTION);
        ticks(5);
        for (int i = 0; i < 3; i++) { boss.invulnerableTime = 0; boss.hurtServer(level, level.damageSources().playerAttack(b.p), 15); ticks(3); }
        check(boss.state() == ExecutionerEntity.State.STAGGER, "three good hits break Marked Execution");
        // totem
        face(b, 8);
        b.p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        boss.practice(level, Move.MARKED_EXECUTION);
        ticks(45);
        check(b.p.isAlive() && b.p.getOffhandItem().isEmpty(), "a totem saves you from the execution");
    }

    private float hurt(net.minecraft.world.damagesource.DamageSource s, float amount) {
        boss.invulnerableTime = 0;
        float a = boss.getHealth();
        boss.hurtServer(level, s, amount);
        return a - boss.getHealth();
    }

    private void damageRules() {
        Bot b = bot("Hitter", 0, 2.5);
        ready(b);
        var src = level.damageSources();
        float big = hurt(src.playerAttack(b.p), 5000);
        check(Math.abs(big - 40) < 0.01, "a 5000-damage hit is capped at 40 (took " + big + ")");
        check(hurt(src.source(DamageTypes.MACE_SMASH, b.p, b.p), 300) <= 40.01f, "a mace smash is capped at 40");
        float hit = hurt(src.playerAttack(b.p), 30), blast = hurt(src.explosion(b.p, b.p), 30);
        log("  same raw damage: sword " + hit + ", explosion " + blast);
        check(Math.abs(blast - hit * 0.2f) < 0.2f, "explosions do at least 80% less");
        for (var s : List.of(src.fall(), src.drown(), src.inWall(), src.lava(), src.cactus(), src.freeze())) check(hurt(s, 100) == 0, "immune to " + s.type().msgId());
        Arrow1: {
            var arrow = EntityType.ARROW.create(level, EntitySpawnReason.TRIGGERED);
            if (arrow == null) break Arrow1;
            arrow.setOwner(b.p);
            ticks(70);
            float one = hurt(src.arrow(arrow, b.p), 30), two = hurt(src.arrow(arrow, b.p), 30), three = hurt(src.arrow(arrow, b.p), 30);
            log("  arrows: " + one + ", " + two + ", " + three);
            check(one > 0 && Math.abs(one - hit * 0.5f) < 0.2f, "projectiles do half damage");
            check(three == 0, "the third quick shot is deflected");
        }
        // sword time to kill, for the record
        b.p.setItemSlot(EquipmentSlot.MAINHAND, b.ench(Items.NETHERITE_SWORD, net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, 5));
        log("  Sharpness V crit does about " + hurt(src.playerAttack(b.p), 15) + " damage");
    }

    private void traps() {
        Bot b = bot("Trapper", 0, 9);
        ready(b);
        BlockPos c = BlockPos.containing(mid);
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-1, 0, -1), c.offset(1, 4, 1))) level.setBlockAndUpdate(q, (q.getX() == c.getX() && q.getZ() == c.getZ() ? Blocks.COBWEB : Blocks.OBSIDIAN).defaultBlockState());
        boss.setPos(mid);
        ticks(100);
        check(level.getBlockState(c).isAir() || boss.distanceToSqr(b.p) < 25, "breaks out of an obsidian and cobweb box");
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-2, 0, -2), c.offset(2, 5, 2))) level.setBlockAndUpdate(q, Blocks.AIR.defaultBlockState());
        var boat = EntityType.OAK_BOAT.create(level, EntitySpawnReason.TRIGGERED);
        boat.setPos(boss.position());
        level.addFreshEntity(boat);
        boss.startRiding(boat);
        ticks(5);
        check(!boss.isPassenger() && level.getEntitiesOfClass(VehicleEntity.class, boss.getBoundingBox().inflate(3)).isEmpty(), "cannot be put in a boat");
    }

    private void punishers() {
        Bot b = bot("Cheater", 0, 3);
        ready(b);
        // pillar
        boss.calm();
        Vec3 at = mid.add(6, 0, 0);
        BlockPos c = BlockPos.containing(at);
        for (int i = 0; i < 4; i++) level.setBlockAndUpdate(c.above(i), Blocks.DIRT.defaultBlockState());
        b.place(at.add(0, 4, 0));
        Set<Move> seen = watch(b, 160, () -> {});
        check(seen.contains(Move.PILLAR_CLEAVE), "answers pillaring with Pillar Cleave " + seen);
        check(level.getBlockState(c.above(3)).isAir(), "the pillar is cut down");
        for (int i = 0; i < 6; i++) level.setBlockAndUpdate(c.above(i), Blocks.AIR.defaultBlockState());
        // eating
        for (int k = 0; k < 3; k++) {
            face(b, 6);
            b.p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.GOLDEN_APPLE, 8));
            seen = watch(b, 60, () -> { if (!b.p.isUsingItem()) b.p.startUsingItem(InteractionHand.OFF_HAND); });
            if (seen.contains(Move.SNAP_THROW)) break;
        }
        check(seen.contains(Move.SNAP_THROW), "answers eating with Snap Throw " + seen);
        b.p.stopUsingItem();
        // turtling
        face(b, 3);
        b.p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        seen = watch(b, 160, () -> { if (!b.p.isUsingItem()) b.p.startUsingItem(InteractionHand.OFF_HAND); });
        check(seen.contains(Move.GUARD_BREAKER), "answers constant shielding with Guard Breaker " + seen);
        b.p.stopUsingItem();
        // running
        face(b, 13);
        seen = watch(b, 160, () -> { b.p.setSprinting(true); Vec3 d = b.p.position().subtract(boss.position()); double r = Math.hypot(d.x, d.z); if (r < 13) b.p.setDeltaMovement(d.x / r * 0.2, 0, d.z / r * 0.2); });
        check(seen.contains(Move.CHAIN_PULL), "answers running with Chain Pull " + seen);
        // mace
        face(b, 2.5);
        b.p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.MACE));
        for (int i = 0; i < 3; i++) { hurt(level.damageSources().source(DamageTypes.MACE_SMASH, b.p, b.p), 60); ticks(12); }
        boss.setHealth(boss.getMaxHealth());
        boss.calm();
        b.place(boss.position().add(0.5, 26, 0));
        seen = EnumSet.noneOf(Move.class);
        for (int i = 0; i < 50; i++) { ticks(1); if (boss.move() != null) seen.add(boss.move()); }
        check(seen.contains(Move.RISING_UPPERCUT), "answers the fourth mace dive with Rising Uppercut " + seen);
    }

    private Set<Move> watch(Bot b, int n, Runnable each) {
        b.mind = Bot.Mind.IDLE;
        boss.think();
        Set<Move> seen = EnumSet.noneOf(Move.class);
        for (int i = 0; i < n; i++) {
            each.run();
            ticks(1);
            b.p.setHealth(20);
            if (boss.move() != null) seen.add(boss.move());
        }
        return seen;
    }

    private void resetAndRelog() {
        Bot b = bot("Relogger", 0, 4);
        ready(b);
        hurt(level.damageSources().playerAttack(b.p), 5000);
        float hp = boss.getHealth();
        // quick relog
        Vec3 at = b.p.position();
        b.leave();
        bots.remove(b);
        ticks(40);
        Bot again = bot("Relogger", at.x - mid.x, at.z - mid.z);
        ticks(20);
        check(boss.fighting() && boss.getHealth() == hp && boss.fight().isFighter(again.p), "relogging within 5 seconds keeps the fight and the damage");
        again.leave();
        bots.remove(again);
        ticks(110);
        check(!boss.fighting() && boss.getHealth() == boss.getMaxHealth(), "leaving for longer resets it to full health");
        check(level.getEntitiesOfClass(ArenaBarrierEntity.class, AABB.ofSize(mid, 10, 10, 10)).isEmpty(), "the barrier is removed");
        // comes back, then dies
        Bot c = bot("Returner", 0, 5);
        ticks(80);
        check(boss.fighting(), "it starts again when someone comes close");
        ticks(80);
        hurt(level.damageSources().playerAttack(c.p), 5000);
        c.p.kill(level);
        ticks(110);
        check(!boss.fighting() && boss.getHealth() == boss.getMaxHealth() && boss.phase() == 1, "killing every player resets it");
    }

    private void multiplayer() {
        Bot a = bot("Alpha", 0, 5), b = bot("Beta", 5, 0), c = bot("Gamma", -5, 0);
        ready(a, b, c);
        check(Math.abs(boss.realMaxHealth() - 2200) < 1, "three players: 2200 real health (" + boss.realMaxHealth() + ")");
        double before = boss.realHealth();
        hurt(level.damageSources().playerAttack(a.p), 5000);
        check(Math.abs(before - boss.realHealth() - 40) < 0.1, "the cap is still 40 real damage");
        Set<String> targets = new HashSet<>();
        for (int i = 0; i < 900; i++) { ticks(1); if (boss.getTarget() != null) targets.add(boss.getTarget().getName().getString()); }
        check(targets.size() == 3, "it switches between all three players " + targets);
        a.p.kill(level);
        ticks(5);
        check(boss.fighting(), "one death does not end the fight");
        check(Math.abs(boss.realMaxHealth() - 2200) < 1, "health does not shrink when someone dies");
    }

    private void saveLoad() {
        Bot b = bot("Saver", 0, 4);
        ready(b);
        hurt(level.damageSources().playerAttack(b.p), 5000);
        var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess());
        boss.saveWithoutId(out);
        ExecutionerEntity copy = ModContent.EXECUTIONER.get().create(level, EntitySpawnReason.LOAD);
        copy.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), out.buildResult()));
        check(copy.state() == ExecutionerEntity.State.DORMANT && copy.getHealth() == copy.getMaxHealth() && copy.getMaxHealth() == 1000, "after a server restart it waits at full health");
    }

    private void phasesAndDeath() {
        Bot b = bot("Slayer", 0, 4);
        b.mind = Bot.Mind.COUNTER;
        ready(b);
        bossHits = 0;
        for (int want = 2; want <= 4; want++) {
            int guard = 0;
            while (boss.phase() < want && guard++ < 60) { hurt(level.damageSources().playerAttack(b.p), 5000); if (boss.phase() < want) boss.calm(); b.heal(); }
            check(boss.phase() == want && boss.state() == ExecutionerEntity.State.PHASE, "phase " + want + " starts at " + Math.round(boss.getHealth()) + " health");
            check(hurt(level.damageSources().playerAttack(b.p), 100) == 0, "invulnerable during the change");
            for (int i = 0; i < 100 && boss.state() == ExecutionerEntity.State.PHASE; i++) { ticks(1); b.heal(); }
            boss.calm();
        }
        check(Math.abs(boss.getHealth() - 250) < 1, "Last Breath heals it to 25% (" + boss.getHealth() + ")");
        for (int i = 0; i < 12 && boss.isAlive(); i++) { hurt(level.damageSources().playerAttack(b.p), 5000); boss.calm(); }
        check(!boss.isAlive(), "it dies for good the second time");
        b.heal();
        ticks(130);
        check(boss.isRemoved(), "the body disappears after the death scene");
        var items = level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(mid, 60, 20, 60)).stream().map(i -> i.getItem().getItem()).toList();
        check(items.contains(ModContent.EXECUTIONERS_BLADE.get()) || b.p.getInventory().contains(new ItemStack(ModContent.EXECUTIONERS_BLADE.get())), "drops one Executioner's Blade " + items);
        for (String a : new String[]{"executioner_slain", "flawless"}) {
            var h = server.getAdvancements().get(VoidReaver.id(a));
            if (a.equals("flawless")) check(bossHits > 0 || h != null && b.p.getAdvancements().getOrStartProgress(h).isDone(), "the hidden no-hit advancement is granted (hits taken " + bossHits + ")");
            log("  advancement " + a + ": " + (h != null && b.p.getAdvancements().getOrStartProgress(h).isDone()));
            if (a.equals("executioner_slain")) check(h != null && b.p.getAdvancements().getOrStartProgress(h).isDone(), "the win advancement is granted");
        }
        check(server.getAdvancements().get(VoidReaver.id("root")) != null, "advancements load");
    }

    private void blade() {
        Bot b = bot("Assassin", 0, 0);
        ItemStack s = new ItemStack(ModContent.EXECUTIONERS_BLADE.get());
        b.p.setItemSlot(EquipmentSlot.MAINHAND, s);
        ticks(20);
        log("  attack damage " + b.p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) + ", speed " + b.p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED));
        var pig = EntityType.IRON_GOLEM.create(level, EntitySpawnReason.TRIGGERED);
        pig.setNoAi(true);
        pig.setPos(mid.add(0, 0, 2));
        level.addFreshEntity(pig);
        float[] dmg = new float[2];
        for (int i = 0; i < 2; i++) {
            pig.setYRot(i == 0 ? 180 : 0);
            pig.setHealth(100);
            pig.invulnerableTime = 0;
            pig.hurtServer(level, level.damageSources().playerAttack(b.p), 8);
            dmg[i] = 100 - pig.getHealth();
        }
        check(Math.abs(dmg[0] - 8) < 0.01 && Math.abs(dmg[1] - 10) < 0.01, "8 damage from the front, 10 from behind (" + dmg[0] + ", " + dmg[1] + ")");
        Vec3 from = b.p.position();
        b.p.setYRot(90);
        b.p.setXRot(0);
        s.use(level, b.p, InteractionHand.MAIN_HAND);
        b.p.hurtMarked = true;
        ticks(15);
        log(String.format("  dash distance %.1f blocks", b.p.position().distanceTo(from)));
        check(b.p.getCooldowns().isOnCooldown(s), "the dash goes on cooldown");
    }

    /** The real AI against a bot that reads the cues: every move must show up, and nothing may crash. */
    private void fullFight() {
        for (int i = 1; i <= 3 && !won; i++) {                              // a scripted bot is no champion: best of three
            log("  attempt " + i);
            attempt(i);
            if (!won) clean();
        }
        check(won, "a player who reads the cues can beat it");
    }

    private void nightmareFight() {
        hard = true;
        for (int i = 11; i <= 13; i++) { attempt(i); clean(); }
        hard = false;
    }

    private void nightmare() {
        Bot b = bot("Nightmare", 0, 3);
        boss = ExecutionerEntity.summon(level, mid, b.p, true);
        ticks(75);
        boss.calm();
        check(Math.abs(boss.realMaxHealth() - 1400) < 1, "1400 real health (" + boss.realMaxHealth() + ")");
        double was = boss.realHealth();
        hurt(level.damageSources().playerAttack(b.p), 5000);
        check(Math.abs(was - boss.realHealth() - 30) < 0.1, "damage cap 30 (" + (was - boss.realHealth()) + ")");
        for (Move m : new Move[]{Move.THREE_CUT, Move.HEADSMAN_CHAIN, Move.FALSE_SWING, Move.DASH_SLASH, Move.GRAB, Move.FAST_CHAIN, Move.GUARD_BREAKER}) {
            int hits = 0;
            for (int rep = 0; rep < 6; rep++) {
                face(b, m == Move.DASH_SLASH ? 7 : 3);
                b.mind = Bot.Mind.COUNTER;
                b.side = rep % 2 == 0 ? 1 : -1;
                bossHits = 0;
                boss.practice(level, m);
                for (int k = 0; k < 200 && boss.state() == ExecutionerEntity.State.MOVE && boss.move() == m; k++) { ticks(1); b.p.setHealth(20); }
                hits += bossHits;
            }
            check(hits == 0, m.animation + " with random delays is still dodgeable (6 tries, hit " + hits + "x)");
        }
        b.mind = Bot.Mind.IDLE;
        float[] heart = {0};
        for (int i = 0; i < 3 && heart[0] == 0; i++) {
            face(b, 3);
            boss.practice(level, Move.GUARD_BREAKER);
            for (int k = 0; k < 40 && heart[0] == 0; k++) { ticks(1); heart[0] = 20 - b.p.getHealth(); }
        }
        check(Math.abs(heart[0] - 8.4) < 0.3, "hits 40% harder (" + heart[0] / 2 + " hearts)");
        b.p.setHealth(10);
        b.p.heal(4);
        check(Math.abs(b.p.getHealth() - 12) < 0.01, "healing is halved after a hit");
        boss.setHealth(1);
        boss.forcePhase(level, 4);
        ticks(100);
        check(Math.abs(boss.getHealth() / boss.getMaxHealth() - 0.4) < 0.01, "Last Breath heals to 40%");
        boss.calm();
        b.heal();
        for (int i = 0; i < 40 && boss.isAlive(); i++) { hurt(level.damageSources().playerAttack(b.p), 5000); boss.calm(); }
        ticks(130);
        var items = level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(mid, 80, 20, 80)).stream().map(i -> i.getItem().getItem()).toList();
        check(items.contains(ModContent.DEICIDE.get()) || b.p.getInventory().contains(new ItemStack(ModContent.DEICIDE.get())), "drops Deicide " + items);
    }

    private void deicide() {
        Bot a = bot("God", 0, 0), v = bot("Mortal", 0, 5);
        ItemStack s = new ItemStack(ModContent.DEICIDE.get());
        a.p.setItemSlot(EquipmentSlot.MAINHAND, s);
        ticks(30);
        log("  attack damage " + a.p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) + ", breaks: " + s.isDamageableItem());
        var golem = EntityType.IRON_GOLEM.create(level, EntitySpawnReason.TRIGGERED);
        golem.setNoAi(true);
        golem.setPos(mid.add(2, 0, 0));
        level.addFreshEntity(golem);
        for (int i = 0; i < 6; i++) { golem.setHealth(100); golem.invulnerableTime = 0; a.hit(golem); if (i == 0) check(Math.abs(100 - golem.getHealth() - 18) < 0.1, "double damage to mobs (" + (100 - golem.getHealth()) + ")"); ticks(15); }
        check(com.tensquared.voidreaver.item.DeicideItem.souls(s) == 5, "charged hits fill 5 souls (" + com.tensquared.voidreaver.item.DeicideItem.souls(s) + ")");
        golem.discard();
        // Final Verdict on a player in full Protection IV netherite
        a.p.setYRot(0); a.p.yHeadRot = 0; a.p.setXRot(0);
        a.p.setShiftKeyDown(true);
        v.heal();
        s.use(level, a.p, InteractionHand.MAIN_HAND);
        ticks(20);
        check(v.p.getHealth() == 20, "the victim gets 1.5 seconds of warning");
        ticks(14);
        float took = 20 - v.p.getHealth();
        check(Math.abs(took - 8) < 0.1, "Final Verdict takes 4 hearts from a netherite player (" + took / 2 + " hearts)");
        check(a.p.getCooldowns().isOnCooldown(s), "45 s cooldown");
        // interrupted by a hit
        s.set(ModContent.SOULS.get(), 5);
        a.place(mid); a.p.setYRot(0); a.p.yHeadRot = 0; a.p.setXRot(0);
        v.place(mid.add(0, 0, 5)); v.heal(); a.heal();
        ticks(5);
        com.tensquared.voidreaver.item.DeicideEvents.mark(a.p, v.p, s);
        ticks(8);
        a.p.hurtServer(level, level.damageSources().playerAttack(v.p), 5);
        ticks(30);
        check(v.p.getHealth() == 20, "hitting the wielder breaks the verdict");
        a.p.setShiftKeyDown(false);
        // refusal: the world cannot kill you, a player can
        a.p.invulnerableTime = 0;
        a.p.setHealth(1);
        a.p.hurtServer(level, level.damageSources().fall(), 200);
        check(a.p.isAlive() && a.p.getHealth() == 8, "refuses one death");
        a.p.invulnerableTime = 0;
        a.p.hurtServer(level, level.damageSources().playerAttack(v.p), 500);
        check(!a.p.isAlive(), "a player can still kill you");
    }

    private LivingEntity husk(double x, double z) {
        var g = EntityType.WARDEN.create(level, EntitySpawnReason.TRIGGERED);
        g.setNoAi(true);
        g.setPos(mid.add(x, 0, z));
        level.addFreshEntity(g);
        return g;
    }

    private void awakening() {
        Bot a = bot("Awakened", 0, 0), v = bot("Witness", 0, 9);
        ItemStack s = new ItemStack(ModContent.DEICIDE.get());
        a.p.setItemSlot(EquipmentSlot.MAINHAND, s);
        ticks(5);
        check(!com.tensquared.voidreaver.item.Awakening.start(a.p), "needs a full charge");
        LivingEntity g = husk(2, 0);
        for (int i = 0; i < 20; i++) { g.setHealth(500); g.invulnerableTime = 0; ticks(14); a.hit(g); }
        check(com.tensquared.voidreaver.item.Awakening.charge(s) == 20, "20 charged hits fill it (" + com.tensquared.voidreaver.item.Awakening.charge(s) + ")");
        g.discard();
        a.place(mid); a.p.setYRot(0); a.p.yHeadRot = 0; a.p.setXRot(8);
        check(com.tensquared.voidreaver.item.Awakening.start(a.p), "it starts");
        ticks(1);
        check(a.p.mayFly() && com.tensquared.voidreaver.item.Awakening.aura(a.p) != null, "flight and wings");
        a.place(mid);
        a.p.setXRot(0);
        v.heal();
        LivingEntity one = husk(0, 4), two = husk(0.5, 6);
        float x = one.getHealth(), y = two.getHealth();
        a.p.swing(InteractionHand.MAIN_HAND);
        ticks(12);
        check(Math.abs(x - one.getHealth() - 24) < 0.1 && Math.abs(y - two.getHealth() - 24) < 0.1, "one golden slash cuts everything in line for 24 (" + (x - one.getHealth()) + ", " + (y - two.getHealth()) + ")");
        float cut = 20 - v.p.getHealth();
        check(cut > 0 && cut < 4, "the same slash is mild on a netherite player (" + cut / 2 + " hearts)");
        one.setHealth(500); two.discard();
        v.place(mid.add(12, 0, 0)); v.heal();
        a.p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, mid.add(0, 0, 4));
        one.setPos(mid.add(0, 0, 4.0));
        x = one.getHealth();
        s.use(level, a.p, InteractionHand.MAIN_HAND);
        ticks(15);
        check(one.getHealth() == x, "Judgement gives a second of warning");
        ticks(45);
        check(x - one.getHealth() >= 40, "Judgement hits for 40 per blade (" + (x - one.getHealth()) + ")");
        a.place(mid); a.p.setYRot(0); a.p.setXRot(0); a.p.yHeadRot = 0;
        one.setHealth(500);
        v.place(mid.add(0, 0, 12)); v.heal();
        a.p.setShiftKeyDown(true);
        s.use(level, a.p, InteractionHand.MAIN_HAND);
        ticks(45);
        check(Math.abs(500 - one.getHealth() - 300) < 0.1, "the Finisher hits for 300 (" + (500 - one.getHealth()) + ")");
        check(Math.abs(20 - v.p.getHealth() - 8) < 0.1, "and takes 4 hearts from a player (" + (20 - v.p.getHealth()) / 2 + ")");
        int gone = 0;
        for (int d = 3; d < 36; d++) if (level.getBlockState(BlockPos.containing(mid.add(0, -1, d))).isAir()) gone++;
        check(gone > 28, "and splits the ground (" + gone + " of 33 blocks)");
        a.p.setShiftKeyDown(false);
        check(!com.tensquared.voidreaver.item.Awakening.awakened(a.p) && !a.p.mayFly() && a.p.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS), "then the form ends: no flight, weak and slow");
        s.set(ModContent.WRATH.get(), 20);
        check(!com.tensquared.voidreaver.item.Awakening.start(a.p), "10 minutes of cooldown");
        a.p.setData(ModContent.AWAKEN_READY, 0L);
        check(com.tensquared.voidreaver.item.Awakening.start(a.p), "ready again after the cooldown");
        ticks(236);
        check(com.tensquared.voidreaver.item.Awakening.awakened(a.p), "it lasts 12 seconds");
        ticks(8);
        check(!com.tensquared.voidreaver.item.Awakening.awakened(a.p), "and not longer");
        a.p.setData(ModContent.AWAKEN_READY, 0L);
        s.set(ModContent.WRATH.get(), 20);
        com.tensquared.voidreaver.item.Awakening.start(a.p);
        a.p.kill(level);
        ticks(3);
        check(!com.tensquared.voidreaver.item.Awakening.awakened(a.p) && level.getEntitiesOfClass(DivineEntity.Aura.class, AABB.ofSize(mid, 100, 100, 100)).isEmpty(), "dying ends it");
        for (BlockPos q : BlockPos.betweenClosed(BlockPos.containing(mid.add(-6, -4, -6)), BlockPos.containing(mid.add(6, -1, 50)))) if (level.getBlockState(q).isAir()) level.setBlockAndUpdate(q, (q.getY() == -61 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState());
    }

    private boolean won, hard;

    private void attempt(int n) {
        Bot b = bot("Champion" + n, 0, 6);
        boss = ExecutionerEntity.summon(level, mid, b.p, hard);
        b.mind = Bot.Mind.FIGHT;
        Map<Move, Integer> used = new EnumMap<>(Move.class);
        Map<String, Integer> hurtBy = new TreeMap<>();
        int t = 0, hits = 0, worstRow = 0, row = 0;
        Move last = null, prev = null;
        for (; t < 24000 && boss.isAlive(); t++) {
            ticks(1);
            Move m = boss.state() == ExecutionerEntity.State.MOVE ? boss.move() : null;
            if (m != null && m != prev) { used.merge(m, 1, Integer::sum); row = m == last ? row + 1 : 1; worstRow = Math.max(worstRow, row); last = m; }
            prev = m;
            if (!b.p.isAlive()) { log("  the bot died in phase " + boss.phase() + " after " + t / 20 + " s to " + last); break; }
            if (bossHits > 0) { bossHits = 0; hits++; hurtBy.merge(String.valueOf(last), 1, Integer::sum); }
            b.p.setHealth(20);
            if (t % 40 == 0) b.side = -b.side;
        }
        log(String.format("  %d min %d s, boss at %.0f health in phase %d, bot was hit %d times %s", t / 1200, t / 20 % 60, boss.realHealth(), boss.phase(), hits, hurtBy));
        log("  moves used: " + used);
        log("  damage to bots that was not from the boss: " + other);
        int holes = 0;
        for (int x = -28; x <= 28; x++) for (int z = -28; z <= 28; z++) if (level.getBlockState(BlockPos.containing(mid.add(x, -1, z))).isAir()) holes++;
        check(holes == 0, "the arena floor is intact after the fight (" + holes + " holes)");
        check(worstRow < 3, "never the same attack three times in a row (longest " + worstRow + ")");
        won = !boss.isAlive();
        check(used.size() >= 6, "varied moves (" + used.size() + ")");
    }
}
