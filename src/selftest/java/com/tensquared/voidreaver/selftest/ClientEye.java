package com.tensquared.voidreaver.selftest;

import com.tensquared.voidreaver.VoidReaver;
import com.tensquared.voidreaver.entity.ExecutionerEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client side of the test: takes a picture every second while a boss is there, and closes the game when it is disconnected. */
@Mod(value = "voidreaver_selftest", dist = Dist.CLIENT)
public final class ClientEye {
    private int t, n, gone;

    public ClientEye() {
        if (SelfTest.MODE.startsWith("client")) NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
    }

    private void tick() {
        Minecraft mc = Minecraft.getInstance();
        t++;
        mc.options.pauseOnLostFocus = false;
        if (mc.player != null) mc.options.setCameraType(t / 15 % 4 == 3 ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT : net.minecraft.client.CameraType.FIRST_PERSON);
        if (mc.screen instanceof DisconnectedScreen && ++gone > 40) mc.stop();
        if (mc.level == null || mc.player == null) return;
        if (t % 200 == 0) VoidReaver.LOG.info("[selftest] client in world, fps {}", mc.getFps());
        for (var e : mc.level.entitiesForRendering())
            if (e instanceof com.tensquared.voidreaver.entity.DivineEntity.Slash a && a.size() > 4) {
                if (t % 3 == 0) Screenshot.grab(mc.gameDirectory, String.format("awaken_9%02d.png", a.tickCount), mc.getMainRenderTarget(), 1, c -> {});
                return;
            }
        for (var e : mc.level.entitiesForRendering())
            if (e instanceof com.tensquared.voidreaver.entity.DivineEntity.Aura a) {
                if (t % 7 == 0 && mc.screen == null) Screenshot.grab(mc.gameDirectory, String.format("awaken_%03d.png", a.tickCount), mc.getMainRenderTarget(), 1, c -> {});
                return;
            }
        for (var e : mc.level.entitiesForRendering())
            if (e instanceof ExecutionerEntity b) {
                if (t % 15 == 0 && n < 160 && mc.screen == null) {
                    n++;
                    String name = String.format("%03d_p%d_%s_%s.png", n, b.phase(), b.state(), b.move() == null ? "none" : b.move().animation);
                    Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), 1, c -> {});
                }
                if (n == 20) mc.setScreen(new InventoryScreen(mc.player));
                if (n == 20 || mc.screen instanceof InventoryScreen) if (t % 40 == 0) { Screenshot.grab(mc.gameDirectory, "inventory.png", mc.getMainRenderTarget(), 1, c -> {}); mc.setScreen(null); n++; }
                break;
            }
    }
}
