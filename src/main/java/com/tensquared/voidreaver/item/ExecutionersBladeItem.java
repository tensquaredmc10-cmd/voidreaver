package com.tensquared.voidreaver.item;

import com.tensquared.voidreaver.combat.Facing;
import com.tensquared.voidreaver.combat.Strike;
import com.tensquared.voidreaver.registry.ModContent;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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
 * Executioner's Blade. Netherite-sword stats, plus:
 * a short shadow dash (right click, about 4 blocks, 12 s cooldown, no invulnerability, ground only) and
 * +25% damage from behind, at most +3. Small on purpose: strong in a duel, no instant kills on an SMP.
 */
public class ExecutionersBladeItem extends Item {
    public static final int DASH_COOLDOWN = 240;
    public static final float BACKSTAB = 1.25f, BACKSTAB_MAX_BONUS = 3f;

    public ExecutionersBladeItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        // a shield in the other hand always wins, and there is no dashing out of a fall
        if (hand != InteractionHand.MAIN_HAND || !player.onGround() || player.isPassenger()) return InteractionResult.PASS;
        ItemStack stack = player.getItemInHand(hand);
        Vec3 dir = new Vec3(player.getLookAngle().x, 0, player.getLookAngle().z);
        if (dir.lengthSqr() < 1e-4) return InteractionResult.PASS;
        dir = dir.normalize();
        player.setDeltaMovement(dir.x * 1.35, 0.16, dir.z * 1.35);
        player.getCooldowns().addCooldown(stack, DASH_COOLDOWN);
        if (level instanceof ServerLevel server) {
            server.sendParticles(ModContent.VOID_EMBER.get(), player.getX(), player.getY() + 0.9, player.getZ(), 24, 0.3, 0.6, 0.3, 0.03);
            level.playSound(null, player.blockPosition(), ModContent.DASH.get(), SoundSource.PLAYERS, 0.9f, 1f);
        }
        return InteractionResult.SUCCESS;
    }

    /** Is the attacker standing in the 120 degrees behind the victim? */
    public static boolean fromBehind(LivingEntity victim, LivingEntity attacker) {
        double yaw = Facing.yawTo(attacker.getX() - victim.getX(), attacker.getZ() - victim.getZ());
        return Math.abs(Strike.wrap(yaw - victim.getYRot())) > 120;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
        out.accept(Component.translatable("item.voidreaver.executioners_blade.dash").withStyle(ChatFormatting.LIGHT_PURPLE));
        out.accept(Component.translatable("item.voidreaver.executioners_blade.backstab").withStyle(ChatFormatting.LIGHT_PURPLE));
    }
}
