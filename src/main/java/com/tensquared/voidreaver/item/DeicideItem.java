package com.tensquared.voidreaver.item;

import com.tensquared.voidreaver.VRConfig;
import com.tensquared.voidreaver.registry.ModContent;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/**
 * Deicide, the Nightmare reward. A god against monsters, a duelist's weapon against players.
 * <ul>
 *   <li>9 damage, 1.6 speed, never breaks. Double damage to everything that is not a player.</li>
 *   <li>Souls: a fully charged hit earns one (5 at most), being hit by anyone costs one.</li>
 *   <li>Right click: Shadow Step, about 6 blocks, 7 s cooldown.</li>
 *   <li>Sneak + right click with 5 souls: Final Verdict. Marks who you look at (16 blocks) for 1.5 s, then you appear behind
 *       them and strike. Mobs take 100. Players lose 4 hearts through any armor, 6 below 30% health, and can stop it: hit you,
 *       get 20 blocks away, or face you with a shield. Totems work. 45 s cooldown.</li>
 *   <li>Awakening: see {@link Awakening}.</li>
 *   <li>Refusal: once every 10 minutes, a killing blow that did not come from a player leaves you at 4 hearts.</li>
 * </ul>
 */
public class DeicideItem extends Item {
    public static final int MAX_SOULS = 5, STEP_COOLDOWN = 140, VERDICT_COOLDOWN = 900, REFUSAL_COOLDOWN = 12000;

    public DeicideItem(Properties props) {
        super(props);
    }

    public static int souls(ItemStack s) {
        return s.getOrDefault(ModContent.SOULS.get(), 0);
    }

    public static void addSouls(ItemStack s, int n) {
        s.set(ModContent.SOULS.get(), Math.max(0, Math.min(MAX_SOULS, souls(s) + n)));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        ItemStack stack = player.getItemInHand(hand);
        if (Awakening.awakened(player)) {
            if (player instanceof ServerPlayer p) { if (p.isShiftKeyDown()) Awakening.finisher(p); else Awakening.judgement(p); }
            return InteractionResult.SUCCESS;
        }
        if (player.isShiftKeyDown()) {
            if (souls(stack) < MAX_SOULS) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p) {
                LivingEntity t = DeicideEvents.lookedAt(p, 16);
                if (t == null) p.displayClientMessage(Component.translatable("message.voidreaver.no_target").withStyle(ChatFormatting.GRAY), true);
                else if (t instanceof Player && !VRConfig.DEICIDE_PVP.get()) p.displayClientMessage(Component.translatable("message.voidreaver.no_pvp").withStyle(ChatFormatting.GRAY), true);
                else DeicideEvents.mark(p, t, stack);
            }
            return InteractionResult.SUCCESS;
        }
        if (!player.onGround() || player.isPassenger()) return InteractionResult.PASS;
        Vec3 dir = new Vec3(player.getLookAngle().x, 0, player.getLookAngle().z);
        if (dir.lengthSqr() < 1e-4) return InteractionResult.PASS;
        dir = dir.normalize().scale(1.75);
        player.setDeltaMovement(dir.x, 0.2, dir.z);
        player.getCooldowns().addCooldown(stack, STEP_COOLDOWN);
        if (level instanceof ServerLevel s) {
            s.sendParticles(ModContent.VOID_EMBER.get(), player.getX(), player.getY() + 0.9, player.getZ(), 40, 0.3, 0.7, 0.3, 0.05);
            s.playSound(null, player.blockPosition(), ModContent.DASH.get(), SoundSource.PLAYERS, 1f, 0.8f);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean onEntitySwing(ItemStack stack, LivingEntity entity, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND && entity instanceof ServerPlayer p) Awakening.swing(p);
        return false;
    }

    // the soul meter is shown where durability would be
    @Override public boolean isBarVisible(ItemStack s) { return souls(s) > 0; }
    @Override public int getBarWidth(ItemStack s) { return Math.round(13f * souls(s) / MAX_SOULS); }
    @Override public int getBarColor(ItemStack s) { return souls(s) == MAX_SOULS ? 0xFFF2B0 : 0xE08A1E; }
    @Override public boolean isFoil(ItemStack s) { return souls(s) == MAX_SOULS || super.isFoil(s); }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack from, ItemStack to, boolean slotChanged) {
        return slotChanged || !from.is(to.getItem());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
        out.accept(Component.translatable("item.voidreaver.deicide.lore").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        out.accept(Component.translatable("item.voidreaver.deicide.souls", souls(stack), MAX_SOULS).withStyle(ChatFormatting.GOLD));
        for (String k : new String[]{"mobs", "step", "verdict", "refusal", "awakening"}) out.accept(Component.translatable("item.voidreaver.deicide." + k).withStyle(ChatFormatting.YELLOW));
    }
}
