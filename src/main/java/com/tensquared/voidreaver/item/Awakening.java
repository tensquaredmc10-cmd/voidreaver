package com.tensquared.voidreaver.item;

import com.tensquared.voidreaver.VRConfig;
import com.tensquared.voidreaver.VoidReaver;
import com.tensquared.voidreaver.entity.DivineEntity;
import com.tensquared.voidreaver.entity.ExecutionerEntity;
import com.tensquared.voidreaver.registry.ModContent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.*;

/**
 * Deicide's Awakening: 12 seconds as a god. Charged by 20 fully charged hits, started with a key (R), 10 minutes apart.
 * While it lasts: flight, every swing throws a golden slash, right click calls Judgement, sneak + right click is the Finisher.
 * Everyone nearby sees and hears it, and the wielder is left weak and slow for 10 seconds afterwards.
 */
public final class Awakening {
    private Awakening() {}

    public static final int CHARGE = 20, DURATION = 240, COOLDOWN = 12000, WEAK = 200, JUDGEMENT_COOLDOWN = 80, FINISHER_WINDUP = 20;
    private static final net.minecraft.resources.Identifier FLIGHT = VoidReaver.id("awakening_flight");

    /** "I pressed the key." The server decides whether anything happens. */
    public record Press() implements CustomPacketPayload {
        public static final Type<Press> TYPE = new Type<>(VoidReaver.id("awaken"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Press> CODEC = StreamCodec.unit(new Press());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static final class Form {
        final ServerPlayer p;
        final DivineEntity.Aura aura;
        int left = DURATION, slash, judge, finishing;

        Form(ServerPlayer p, DivineEntity.Aura aura) {
            this.p = p;
            this.aura = aura;
        }
    }

    private static final Map<UUID, Form> FORMS = new HashMap<>();

    /** Works on both sides: the wings are the proof. */
    public static boolean awakened(Player p) {
        if (!p.level().isClientSide()) return FORMS.containsKey(p.getUUID());
        return aura(p) != null;
    }

    public static DivineEntity.Aura aura(Player p) {
        for (DivineEntity.Aura a : p.level().getEntitiesOfClass(DivineEntity.Aura.class, p.getBoundingBox().inflate(6))) if (a.owner() == p) return a;
        return null;
    }

    public static int charge(ItemStack s) {
        return s.getOrDefault(ModContent.WRATH.get(), 0);
    }

    public static void addCharge(ServerPlayer p, ItemStack s) {
        if (awakened(p) || charge(s) >= CHARGE) return;
        s.set(ModContent.WRATH.get(), charge(s) + 1);
        if (charge(s) == CHARGE) p.displayClientMessage(Component.translatable("message.voidreaver.awaken_ready").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
    }

    private static long now(ServerPlayer p) {
        return p.level().getServer().overworld().getGameTime();
    }

    public static boolean start(ServerPlayer p) {
        ItemStack s = p.getMainHandItem();
        if (!(s.getItem() instanceof DeicideItem) || !p.isAlive() || p.isSpectator() || awakened(p) || p.isPassenger()) return false;
        if (!p.hasInfiniteMaterials()) {                                                          // creative players may try it freely
            long wait = p.getData(ModContent.AWAKEN_READY) - now(p);
            if (wait > 0 && wait <= COOLDOWN) {
                p.displayClientMessage(Component.translatable("message.voidreaver.awaken_wait", wait / 1200, String.format("%02d", wait / 20 % 60)).withStyle(ChatFormatting.GRAY), true);
                return false;
            }
            if (charge(s) < CHARGE) {
                p.displayClientMessage(Component.translatable("message.voidreaver.awaken_charge", charge(s), CHARGE).withStyle(ChatFormatting.GRAY), true);
                return false;
            }
            p.setData(ModContent.AWAKEN_READY, now(p) + COOLDOWN);
        }
        ServerLevel level = p.level();
        DivineEntity.Aura aura = DivineEntity.Aura.spawn(level, p);
        if (aura == null) return false;
        s.set(ModContent.WRATH.get(), 0);
        p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(s));
        FORMS.put(p.getUUID(), new Form(p, aura));
        AttributeInstance fly = p.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (fly != null) fly.addOrUpdateTransientModifier(new AttributeModifier(FLIGHT, 1, AttributeModifier.Operation.ADD_VALUE));
        p.setDeltaMovement(p.getDeltaMovement().x, 0.7, p.getDeltaMovement().z);
        p.hurtMarked = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        say(level, p.position(), ModContent.DIVINE_AWAKEN.get(), 5f);
        level.sendParticles(ModContent.GOLD_EMBER.get(), p.getX(), p.getY() + 1, p.getZ(), 220, 0.6, 1, 0.6, 0.45);
        com.tensquared.voidreaver.entity.MarkerEntity.spawnFree(level, p.position(), 1, 0.9, 26);
        for (ServerPlayer o : level.players()) if (o != p && o.distanceTo(p) < 64) o.displayClientMessage(Component.translatable("message.voidreaver.awaken_seen", p.getDisplayName()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
        return true;
    }

    /** Every swing, hit or miss. */
    public static void swing(ServerPlayer p) {
        Form f = FORMS.get(p.getUUID());
        if (f == null || f.slash > 0 || f.finishing > 0) return;
        f.slash = 9;
        ServerLevel level = p.level();
        Vec3 dir = p.getLookAngle();
        DivineEntity.Slash.spawn(level, p, p.getEyePosition().add(dir.scale(0.8)).add(0, -0.45, 0), dir, 2.0, 1.7, 16, false, 0);
        say(level, p.position(), ModContent.DIVINE_SLASH.get(), 1.4f);
    }

    /** Right click: Judgement. Seven blades on the place you look at, the first after one second. */
    public static void judgement(ServerPlayer p) {
        Form f = FORMS.get(p.getUUID());
        if (f == null || f.judge > 0 || f.finishing > 0) return;
        f.judge = JUDGEMENT_COOLDOWN;
        ServerLevel level = p.level();
        Vec3 aim = p.pick(36, 0, false).getLocation();
        say(level, aim, ModContent.DIVINE_FALL.get(), 3f);
        for (int i = 0; i < 7; i++) {
            double a = i * 2.4, r = i == 0 ? 0 : 2.6 + (i % 3) * 1.4;
            DivineEntity.FallingBlade.spawn(level, p, floor(level, new Vec3(aim.x + Math.cos(a) * r, aim.y, aim.z + Math.sin(a) * r), 24), 20 + i * 4);
        }
    }

    /** Sneak + right click: hold still for a second, then one slash that ends the form. */
    public static void finisher(ServerPlayer p) {
        Form f = FORMS.get(p.getUUID());
        if (f == null || f.finishing > 0) return;
        f.finishing = FINISHER_WINDUP;
        f.left = Math.max(f.left, FINISHER_WINDUP + 2);
        say(p.level(), p.position(), ModContent.DIVINE_FINISHER.get(), 5f);
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        for (Form f : List.copyOf(FORMS.values())) {
            ServerPlayer p = f.p;
            if (f.slash > 0) f.slash--;
            if (f.judge > 0) f.judge--;
            if (p.hasDisconnected() || !p.isAlive() || p.isRemoved() || f.aura.level() != p.level() || !(p.getMainHandItem().getItem() instanceof DeicideItem) || --f.left <= 0) {
                end(f);
                continue;
            }
            if (f.finishing > 0) {
                p.setDeltaMovement(Vec3.ZERO);
                p.hurtMarked = true;
                p.level().sendParticles(ModContent.GOLD_EMBER.get(), p.getX(), p.getY() + 2.4, p.getZ(), 10, 0.5, 0.5, 0.5, 0.08);
                if (--f.finishing == 0) {
                    release(p);
                    end(f);
                }
            }
        }
    }

    private static void release(ServerPlayer p) {
        ServerLevel level = p.level();
        double r = Math.toRadians(p.getYRot());
        Vec3 dir = new Vec3(-Math.sin(r), 0, Math.cos(r)), ground = floor(level, p.position(), 14);
        boolean grounded = p.getY() - ground.y < 13;
        double y = grounded ? ground.y : p.getY();
        DivineEntity.Slash.spawn(level, p, new Vec3(p.getX(), y + 1.3, p.getZ()).add(dir), dir, 5.0, 1.9, 21, true, grounded ? y : Double.NaN);
        say(level, p.position(), ModContent.EXECUTE.get(), 4f);
    }

    /** Cuts a trench along the Finisher's path. Skips hard blocks, anything with contents, and blocks another mod protects. */
    public static void splitGround(ServerLevel level, ServerPlayer p, Vec3 from, Vec3 step, double floor) {
        if (Double.isNaN(floor) || !VRConfig.AWAKENING_BREAKS.get() || !p.mayBuild()) return;
        if (!level.getEntitiesOfClass(ExecutionerEntity.class, p.getBoundingBox().inflate(100), ExecutionerEntity::fighting).isEmpty()) return;     // the arena floor stays
        Vec3 f = step.normalize();
        Set<BlockPos> seen = new HashSet<>();
        for (double d = 1.5; d <= step.length() + 1.5; d += 0.5) for (double w = -1; w <= 1; w += 0.5) for (int dy = -4; dy <= 2; dy++) {
            if (dy < -1 && Math.abs(w) > 0.6) continue;                                             // narrows toward the bottom
            BlockPos b = BlockPos.containing(from.x + f.x * d - f.z * w, floor + dy + 0.01, from.z + f.z * d + f.x * w);
            if (!seen.add(b)) continue;
            BlockState s = level.getBlockState(b);
            float hard = s.getDestroySpeed(level, b);
            if (s.isAir() || hard < 0 || hard >= 50 || s.hasBlockEntity() || !s.getFluidState().isEmpty()) continue;
            if (NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, b, s, p)).isCanceled()) continue;
            if (level.random.nextInt(5) == 0) level.destroyBlock(b, false, p);
            else level.setBlock(b, Blocks.AIR.defaultBlockState(), 3);
        }
        level.sendParticles(ModContent.GOLD_EMBER.get(), from.x, floor + 0.2, from.z, 24, 1, 0.6, 1, 0.15);
    }

    private static void end(Form f) {
        FORMS.remove(f.p.getUUID());
        ServerPlayer p = f.p;
        f.aura.discard();
        AttributeInstance fly = p.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (fly != null) fly.removeModifier(FLIGHT);
        if (p.hasDisconnected() || !p.isAlive()) return;
        if (!p.getAbilities().mayfly) p.getAbilities().flying = false;
        p.onUpdateAbilities();
        p.fallDistance = 0;
        p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, false, false));
        if (!p.hasInfiniteMaterials()) {
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, WEAK, 1));
            p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, WEAK, 0));
        }
        say(p.level(), p.position(), ModContent.VANISH.get(), 1.5f);
    }

    /** The top of the ground under a point, or the point itself when there is none within {@code depth} blocks. */
    private static Vec3 floor(ServerLevel level, Vec3 at, int depth) {
        BlockPos b = BlockPos.containing(at.x, at.y + 1, at.z);
        for (int i = 0; i <= depth; i++, b = b.below()) {
            var shape = level.getBlockState(b.below()).getCollisionShape(level, b.below());
            if (!shape.isEmpty() && level.getBlockState(b).getCollisionShape(level, b).isEmpty()) return new Vec3(at.x, b.getY() - 1 + shape.max(net.minecraft.core.Direction.Axis.Y), at.z);
        }
        return at.add(0, -depth, 0);
    }

    private static void say(ServerLevel level, Vec3 at, SoundEvent s, float volume) {
        level.playSound(null, at.x, at.y + 1, at.z, s, SoundSource.PLAYERS, volume, 1f);
    }
}
