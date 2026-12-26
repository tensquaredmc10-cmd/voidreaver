package com.tensquared.voidreaver.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.tensquared.voidreaver.entity.DivineEntity;
import com.tensquared.voidreaver.item.Awakening;
import com.tensquared.voidreaver.item.DeicideItem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** The Awakening on your side of the screen: the key, the meter, the golden dark, and wings that stay on the player. */
public final class DivineScreen {
    private DivineScreen() {}

    public static final KeyMapping AWAKEN = new KeyMapping("key.voidreaver.awaken", InputConstants.KEY_R, KeyMapping.Category.GAMEPLAY);
    private static float dark, darkOld;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        darkOld = dark;
        if (mc.level == null || mc.player == null) {
            dark = darkOld = 0;
            return;
        }
        while (AWAKEN.consumeClick()) if (mc.player.getMainHandItem().getItem() instanceof DeicideItem) ClientPacketDistributor.sendToServer(new Awakening.Press());
        boolean near = false;
        for (Entity x : mc.level.entitiesForRendering()) if (x instanceof DivineEntity.Aura a) {
            if (a.distanceToSqr(mc.player) < 70 * 70) near = true;
            Player p = a.owner();
            if (p == null) continue;
            a.setPos(p.position());                                                               // exactly where the player is drawn
            a.xo = a.xOld = p.xOld;
            a.yo = a.yOld = p.yOld;
            a.zo = a.zOld = p.zOld;
        }
        dark = Mth.approach(dark, near ? 1 : 0, 0.06f);
    }

    public static void hud(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.player.isSpectator()) return;
        ItemStack s = mc.player.getMainHandItem();
        if (!(s.getItem() instanceof DeicideItem)) return;
        DivineEntity.Aura a = Awakening.aura(mc.player);
        float f = a != null ? 1 - Math.min(1, a.tickCount / (float) Awakening.DURATION) : Awakening.charge(s) / (float) Awakening.CHARGE;
        int x = g.guiWidth() / 2 + 122, y = g.guiHeight() - 10;
        g.fill(x - 1, y - 1, x + 61, y + 5, 0xD0100C06);
        g.fill(x, y, x + Math.round(60 * f), y + 4, a != null ? 0xFFFFF0B0 : f >= 1 ? 0xFFFFD040 : 0xFFB87414);
        Component text = a != null ? Component.translatable("hud.voidreaver.awakened") : f >= 1 ? Component.translatable("hud.voidreaver.ready", AWAKEN.getTranslatedKeyMessage()) : Component.translatable("hud.voidreaver.awakening");
        g.drawString(mc.font, text, x, y - 11, f >= 1 || a != null ? 0xFFFFD768 : 0xFFB9A27A);
    }

    private static float amount(double partial) {
        return Mth.lerp((float) partial, darkOld, dark);
    }

    @SubscribeEvent
    public static void fog(ViewportEvent.RenderFog e) {
        float d = amount(e.getPartialTick());
        if (d <= 0) return;
        e.setNearPlaneDistance(Mth.lerp(d, e.getNearPlaneDistance(), Math.min(e.getNearPlaneDistance(), 20)));
        e.setFarPlaneDistance(Mth.lerp(d, e.getFarPlaneDistance(), Math.min(e.getFarPlaneDistance(), 70)));
    }

    @SubscribeEvent
    public static void fogColor(ViewportEvent.ComputeFogColor e) {
        float d = amount(e.getPartialTick());
        if (d <= 0) return;
        e.setRed(Mth.lerp(d, e.getRed(), 0.16f));
        e.setGreen(Mth.lerp(d, e.getGreen(), 0.09f));
        e.setBlue(Mth.lerp(d, e.getBlue(), 0.02f));
    }
}
