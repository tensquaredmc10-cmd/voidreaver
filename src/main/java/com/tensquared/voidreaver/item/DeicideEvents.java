package com.tensquared.voidreaver.item;

import com.tensquared.voidreaver.combat.Facing;
import com.tensquared.voidreaver.registry.ModContent;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.*;

/** What Deicide does in a fight. Server only. */
public final class DeicideEvents {
    private DeicideEvents() {}

    public static final int MARK_TICKS = 30;

    private record Verdict(ServerPlayer owner, LivingEntity target, ItemStack blade, int[] left) {}

    private static final Map<UUID, Verdict> VERDICTS = new HashMap<>();
    private static final Map<UUID, Long> REFUSED = new HashMap<>();
    private static final Set<UUID> CHARGED = new HashSet<>();
    private static boolean judging;

    private static boolean wields(LivingEntity e) {
        return e.getMainHandItem().getItem() instanceof DeicideItem;
    }

    /** The living thing under the crosshair, if nothing blocks the view. */
    public static LivingEntity lookedAt(ServerPlayer p, double range) {
        LivingEntity best = null;
        double bestDot = 0.97;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range), x -> x != p && x.isAlive() && !x.isSpectator() && !x.isInvisible())) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(p.getEyePosition());
            if (to.length() > range || !p.hasLineOfSight(e) || e instanceof Player o && (o.isCreative() || !p.canHarmPlayer(o))) continue;
            double dot = to.normalize().dot(p.getLookAngle());
            if (dot > bestDot) {
                bestDot = dot;
                best = e;
            }
        }
        return best;
    }

    /** Everyone can see and hear who is marked. */
    public static void mark(ServerPlayer p, LivingEntity t, ItemStack blade) {
        blade.set(ModContent.SOULS.get(), 0);
        p.getCooldowns().addCooldown(blade, DeicideItem.VERDICT_COOLDOWN);
        VERDICTS.put(p.getUUID(), new Verdict(p, t, blade, new int[]{MARK_TICKS}));
        t.addEffect(new MobEffectInstance(MobEffects.GLOWING, MARK_TICKS + 5, 0, false, false));
        p.level().playSound(null, t.blockPosition(), ModContent.CUES.get(com.tensquared.voidreaver.combat.Move.FINAL_VERDICT).get(), SoundSource.PLAYERS, 2f, 1.1f);
        if (t instanceof ServerPlayer v) v.displayClientMessage(Component.translatable("message.voidreaver.verdict", p.getDisplayName()).withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        for (Verdict v : List.copyOf(VERDICTS.values())) {
            LivingEntity t = v.target;
            ServerPlayer p = v.owner;
            if (!p.isAlive() || p.hasDisconnected() || !t.isAlive() || t.level() != p.level() || p.distanceTo(t) > 20 || !wields(p)) {
                cancel(p);
                continue;
            }
            ServerLevel level = p.level();
            level.sendParticles(ModContent.VOID_EMBER.get(), t.getX(), t.getY() + t.getBbHeight() + 0.5, t.getZ(), 2, 0.3, 0.2, 0.3, 0.02);
            if (--v.left[0] > 0) continue;
            VERDICTS.remove(p.getUUID());
            strike(level, p, t);
        }
    }

    private static void strike(ServerLevel level, ServerPlayer p, LivingEntity t) {
        boolean player = t instanceof Player;
        // a shield raised toward where you stand turns the verdict aside
        double facing = Math.abs(com.tensquared.voidreaver.combat.Strike.wrap(Facing.yawTo(p.getX() - t.getX(), p.getZ() - t.getZ()) - t.getYRot()));
        boolean blocked = player && t.isBlocking() && facing < 80;
        double r = Math.toRadians(t.getYRot() + 180);
        Vec3 at = new Vec3(t.getX() - Math.sin(r) * (t.getBbWidth() / 2 + 1.2), t.getY(), t.getZ() + Math.cos(r) * (t.getBbWidth() / 2 + 1.2));
        level.sendParticles(ModContent.VOID_EMBER.get(), p.getX(), p.getY() + 1, p.getZ(), 40, 0.3, 0.7, 0.3, 0.06);
        if (level.noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(at)))
            p.teleportTo(level, at.x, at.y, at.z, Set.of(), (float) Facing.yawTo(t.getX() - at.x, t.getZ() - at.z), 10, true);
        level.sendParticles(ModContent.BLADE_GLINT.get(), t.getX(), t.getY() + t.getBbHeight() * 0.6, t.getZ(), 8, 0.4, 0.4, 0.4, 0);
        if (blocked) {
            level.playSound(null, t.blockPosition(), ModContent.PARRIED.get(), SoundSource.PLAYERS, 1.5f, 1f);
            return;
        }
        level.playSound(null, t.blockPosition(), ModContent.EXECUTE.get(), SoundSource.PLAYERS, 2f, 1f);
        float amount = player ? (t.getHealth() <= t.getMaxHealth() * 0.3f ? 12 : 8) : 100;
        t.invulnerableTime = 0;
        judging = true;
        try {
            t.hurtServer(level, player ? new net.minecraft.world.damagesource.DamageSource(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getOrThrow(ModContent.VERDICT), p) : level.damageSources().playerAttack(p), amount);
        } finally {
            judging = false;
        }
    }

    /** Who the Awakening may hurt: never yourself, your pets, your team, armor stands, or players it is not allowed to. */
    public static boolean canSmite(ServerPlayer p, LivingEntity t) {
        if (t == p || !t.isAlive() || t.isSpectator() || t instanceof net.minecraft.world.entity.decoration.ArmorStand || t.isAlliedTo(p)) return false;
        if (t instanceof net.minecraft.world.entity.TamableAnimal pet && pet.isOwnedBy(p)) return false;
        return !(t instanceof Player o) || com.tensquared.voidreaver.VRConfig.DEICIDE_PVP.get() && !o.isCreative() && p.canHarmPlayer(o);
    }

    /** Awakening damage. Players get their own, much smaller number; {@code pierce} makes it ignore their armor. */
    public static void smite(ServerLevel level, ServerPlayer p, LivingEntity t, float mob, float player, boolean pierce) {
        boolean human = t instanceof Player;
        if (!human) t.invulnerableTime = 0;
        judging = true;
        try {
            t.hurtServer(level, human && pierce ? new net.minecraft.world.damagesource.DamageSource(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getOrThrow(ModContent.VERDICT), p)
                    : level.damageSources().playerAttack(p), human ? player : mob);
        } finally {
            judging = false;
        }
    }

    private static void cancel(ServerPlayer p) {
        if (VERDICTS.remove(p.getUUID()) != null) p.displayClientMessage(Component.translatable("message.voidreaver.verdict_broken").withStyle(ChatFormatting.GRAY), true);
    }

    /** Remembers whether this swing was fully charged; the attack resets the meter before damage is dealt. */
    @SubscribeEvent
    public static void swing(AttackEntityEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (wields(p) && p.getAttackStrengthScale(0.5f) > 0.9f) CHARGED.add(p.getUUID());
        else CHARGED.remove(p.getUUID());
    }

    @SubscribeEvent
    public static void incoming(LivingIncomingDamageEvent e) {
        if (judging || e.getEntity() instanceof Player) return;
        if (e.getSource().getEntity() instanceof ServerPlayer p && e.getSource().getDirectEntity() == p && wields(p)) e.setAmount(e.getAmount() * 2);
    }

    @SubscribeEvent
    public static void landed(LivingDamageEvent.Post e) {
        if (e.getNewDamage() <= 0) return;
        if (!judging && e.getSource().getEntity() instanceof ServerPlayer p && e.getSource().getDirectEntity() == p && wields(p) && CHARGED.remove(p.getUUID()))
{
            DeicideItem.addSouls(p.getMainHandItem(), 1);
            Awakening.addCharge(p, p.getMainHandItem());
        }
        if (e.getEntity() instanceof ServerPlayer p && e.getSource().getEntity() instanceof LivingEntity a && a != p) {
            if (wields(p)) DeicideItem.addSouls(p.getMainHandItem(), -1);
            cancel(p);                                                                              // hitting the wielder breaks the mark
        }
    }

    /** Refusal: only against the world, never against another player. */
    @SubscribeEvent
    public static void refuse(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !wields(p) || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (e.getSource().getEntity() instanceof Player || e.getSource().is(ModContent.EXECUTION)) return;
        long now = p.level().getServer().overworld().getGameTime();
        Long last = REFUSED.get(p.getUUID());
        if (last != null && now >= last && now - last < DeicideItem.REFUSAL_COOLDOWN) return;
        REFUSED.put(p.getUUID(), now);
        e.setCanceled(true);
        p.setHealth(8);
        p.level().sendParticles(ModContent.VOID_EMBER.get(), p.getX(), p.getY() + 1, p.getZ(), 120, 0.5, 0.8, 0.5, 0.3);
        p.level().playSound(null, p.blockPosition(), ModContent.LAST_BREATH.get(), SoundSource.PLAYERS, 1f, 1.4f);
        p.displayClientMessage(Component.translatable("message.voidreaver.refusal").withStyle(ChatFormatting.GOLD), true);
    }
}
