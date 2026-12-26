package com.tensquared.voidreaver.item;

import com.tensquared.voidreaver.entity.ExecutionerEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Used on the ground in an open area, it calls The Last Executioner. */
public class DeathWarrantItem extends Item {
    public DeathWarrantItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (!(ctx.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        Player player = ctx.getPlayer();
        BlockPos at = ctx.getClickedPos().relative(ctx.getClickedFace());
        String problem = problemAt(level, at);
        if (problem != null) {
            if (player != null) player.displayClientMessage(Component.translatable(problem).withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        boolean nightmare = com.tensquared.voidreaver.VRConfig.ALWAYS_NIGHTMARE.get() || player != null && player.isShiftKeyDown();
        ExecutionerEntity.summon(level, Vec3.atBottomCenterOf(at), player, nightmare);
        if (player == null || !player.hasInfiniteMaterials()) ctx.getItemInHand().shrink(1);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, TooltipContext ctx, net.minecraft.world.item.component.TooltipDisplay display, java.util.function.Consumer<Component> out, net.minecraft.world.item.TooltipFlag flag) {
        out.accept(Component.translatable("item.voidreaver.death_warrant.use").withStyle(ChatFormatting.GRAY));
        out.accept(Component.translatable("item.voidreaver.death_warrant.nightmare").withStyle(ChatFormatting.GOLD));
    }

    /** Null when the boss may be summoned here, otherwise the translation key of what is wrong. */
    public static String problemAt(ServerLevel level, BlockPos at) {
        if (!level.getEntitiesOfClass(ExecutionerEntity.class, new AABB(at).inflate(140), e -> e.isAlive()).isEmpty()) return "message.voidreaver.already_here";
        int blocked = 0, total = 0;
        for (int dx = -12; dx <= 12; dx += 2) for (int dz = -12; dz <= 12; dz += 2) for (int dy = 2; dy <= 8; dy += 2) {
            total++;
            BlockPos p = at.offset(dx, dy, dz);
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) blocked++;
        }
        return blocked > total / 12 ? "message.voidreaver.not_open" : null;
    }
}
