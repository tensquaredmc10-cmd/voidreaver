package com.tensquared.voidreaver.client;

import com.tensquared.voidreaver.VoidReaver;
import com.tensquared.voidreaver.registry.ModContent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

/** Client only. A dedicated server never loads this package. */
@Mod(value = VoidReaver.MODID, dist = Dist.CLIENT)
public final class VoidReaverClient {
    public VoidReaverClient(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modBus.addListener(VoidReaverClient::renderers);
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, VoidReaver.id("boss_bar"), new BossBar()));
        modBus.addListener((RegisterParticleProvidersEvent e) -> {
            e.registerSpriteSet(ModContent.VOID_EMBER.get(), s -> new GlowParticle.Provider(s, false));
            e.registerSpriteSet(ModContent.BLADE_GLINT.get(), s -> new GlowParticle.Provider(s, true));
        });
        NeoForge.EVENT_BUS.register(BattleScreen.class);
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(ModContent.EXECUTIONER.get(), ExecutionerRenderer::new);
        e.registerEntityRenderer(ModContent.SHADOW_CLONE.get(), CloneRenderer::new);
        e.registerEntityRenderer(ModContent.RETURNING_BLADE.get(), EffectRenderers.Blade::new);
        e.registerEntityRenderer(ModContent.MARKER.get(), EffectRenderers.Marker::new);
        e.registerEntityRenderer(ModContent.ARENA_BARRIER.get(), EffectRenderers.Barrier::new);
    }
}
