package com.tensquared.voidreaver.client;

import com.tensquared.voidreaver.VoidReaver;
import com.tensquared.voidreaver.entity.ExecutionerEntity;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.gui.GuiLayer;

/** The boss bar: a forged frame, a cracked bar that turns crimson in the last phase, and a white trail behind every hit. */
public final class BossBar implements GuiLayer {
    private static final Identifier TEXTURE = VoidReaver.id("textures/gui/boss_bar.png");
    private float trail = 1;

    @Override
    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        ExecutionerEntity b = BattleScreen.boss();
        if (b == null || !b.fighting() || mc.options.hideGui) {
            trail = 1;
            return;
        }
        float f = Math.max(0, Math.min(1, b.getHealth() / b.getMaxHealth()));
        trail = f > trail ? f : Math.max(f, trail - 0.004f);
        int x = (g.guiWidth() - 206) / 2, y = 16;
        g.drawCenteredString(mc.font, Component.translatable(b.nightmare() ? "entity.voidreaver.last_executioner.nightmare" : "entity.voidreaver.last_executioner"), g.guiWidth() / 2, 5, b.nightmare() ? 0xFFFFC24A : b.phase() == 4 ? 0xFFFF5560 : 0xFFE3C8FF);
        g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0f, 0f, 206, 20, 256, 64);
        int w = Math.round(182 * f), tw = Math.round(182 * trail);
        if (tw > w) g.fill(x + 12 + w, y + 6, x + 12 + tw, y + 14, 0xC0FFFFFF);
        if (w > 0) g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x + 12, y + 6, 0f, b.nightmare() ? 44f : b.phase() == 4 ? 34f : 24f, w, 8, 256, 64);
        for (float n : new float[]{0.70f, 0.40f, 0.10f}) {
            int nx = x + 12 + Math.round(182 * n);
            g.fill(nx, y + 6, nx + 1, y + 14, 0xFF0C0812);
        }
    }
}
