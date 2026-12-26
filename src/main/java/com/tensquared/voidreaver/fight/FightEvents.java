package com.tensquared.voidreaver.fight;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.tensquared.voidreaver.entity.ExecutionerEntity;
import com.tensquared.voidreaver.item.ExecutionersBladeItem;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.*;

import java.util.Comparator;

/** Game events the fight listens to, and the /executioner command. */
public final class FightEvents {
    private FightEvents() {}

    /** Damage cap: after armor, before health is lost. LOWEST so no other mod raises it afterwards. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeDamage(LivingDamageEvent.Pre e) {
        if (e.getEntity() instanceof ExecutionerEntity boss) e.setNewDamage(boss.limitDamage(e.getSource(), e.getNewDamage()));
    }

    @SubscribeEvent
    public static void afterDamage(LivingDamageEvent.Post e) {
        if (e.getNewDamage() <= 0 || !(e.getEntity().level() instanceof ServerLevel level)) return;
        if (e.getEntity() instanceof ExecutionerEntity boss) boss.afterDamage(level, e.getNewDamage());
        else if (e.getEntity() instanceof ServerPlayer p && e.getSource().getEntity() instanceof ExecutionerEntity boss) {
            boss.fight().markHit(p);
            if (boss.nightmare()) WOUNDED.put(p.getUUID(), level.getGameTime() + 100);
        }
    }

    private static final java.util.Map<java.util.UUID, Long> WOUNDED = new java.util.HashMap<>();

    /** Nightmare: for five seconds after he cuts you, healing works at half strength. */
    @SubscribeEvent
    public static void heal(LivingHealEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Long until = WOUNDED.get(p.getUUID());
        if (until == null) return;
        if (p.level().getGameTime() > until || until - p.level().getGameTime() > 200) WOUNDED.remove(p.getUUID());
        else e.setAmount(e.getAmount() * 0.5f);
    }

    /** Backstab bonus of the Executioner's Blade: +25% from behind, at most +3. */
    @SubscribeEvent
    public static void backstab(LivingIncomingDamageEvent e) {
        if (e.getSource().getEntity() instanceof Player p && e.getSource().getDirectEntity() == p && p.getMainHandItem().getItem() instanceof ExecutionersBladeItem
                && ExecutionersBladeItem.fromBehind(e.getEntity(), p))
            e.setAmount(Math.min(e.getAmount() * ExecutionersBladeItem.BACKSTAB, e.getAmount() + ExecutionersBladeItem.BACKSTAB_MAX_BONUS));
    }

    @SubscribeEvent
    public static void totem(LivingUseTotemEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !(p.level() instanceof ServerLevel level)) return;
        for (ExecutionerEntity b : level.getEntitiesOfClass(ExecutionerEntity.class, p.getBoundingBox().inflate(130)))
            if (b.fight().isFighter(p)) {
                b.fight().markHit(p);
                b.onTotemUsed(level);
            }
    }

    /** No boats, no minecarts, no riding of any kind. */
    @SubscribeEvent
    public static void mount(EntityMountEvent e) {
        if (e.isMounting() && (e.getEntityMounting() instanceof ExecutionerEntity || e.getEntityBeingMounted() instanceof ExecutionerEntity)) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("executioner").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("spawn").executes(c -> {
                    CommandSourceStack s = c.getSource();
                    ExecutionerEntity b = ExecutionerEntity.summon(s.getLevel(), s.getPosition(), s.getPlayer());
                    if (b == null) return 0;
                    s.sendSuccess(() -> Component.translatable("commands.voidreaver.spawn"), true);
                    return 1;
                }).then(Commands.literal("nightmare").executes(c -> {
                    CommandSourceStack s = c.getSource();
                    if (ExecutionerEntity.summon(s.getLevel(), s.getPosition(), s.getPlayer(), true) == null) return 0;
                    s.sendSuccess(() -> Component.translatable("commands.voidreaver.spawn"), true);
                    return 1;
                })))
                .then(Commands.literal("phase").then(Commands.argument("phase", IntegerArgumentType.integer(1, 4)).executes(c -> {
                    int p = IntegerArgumentType.getInteger(c, "phase");
                    return withBoss(c.getSource(), b -> b.forcePhase(c.getSource().getLevel(), p), Component.translatable("commands.voidreaver.phase", p));
                })))
                .then(Commands.literal("reset").executes(c -> withBoss(c.getSource(), b -> b.reset(c.getSource().getLevel()), Component.translatable("commands.voidreaver.reset")))));
    }

    private static int withBoss(CommandSourceStack s, java.util.function.Consumer<ExecutionerEntity> action, Component done) {
        ExecutionerEntity b = s.getLevel().getEntitiesOfClass(ExecutionerEntity.class, AABB.ofSize(s.getPosition(), 256, 256, 256), e -> e.isAlive()).stream()
                .min(Comparator.comparingDouble(x -> x.distanceToSqr(s.getPosition()))).orElse(null);
        if (b == null) {
            s.sendFailure(Component.translatable("commands.voidreaver.none"));
            return 0;
        }
        action.accept(b);
        s.sendSuccess(() -> done, true);
        return 1;
    }
}
