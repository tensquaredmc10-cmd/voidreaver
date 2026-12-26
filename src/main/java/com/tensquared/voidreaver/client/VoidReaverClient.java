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
            e.registerSpriteSet(ModContent.VOID_EMBER.get(), s -> new GlowParticle.Provider(s, false, false));
            e.registerSpriteSet(ModContent.GOLD_EMBER.get(), s -> new GlowParticle.Provider(s, false, true));
            e.registerSpriteSet(ModContent.BLADE_GLINT.get(), s -> new GlowParticle.Provider(s, true, false));
        });
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent e) -> e.register(DivineScreen.AWAKEN));
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerAbove(VanillaGuiLayers.HOTBAR, VoidReaver.id("awakening"), DivineScreen::hud));
        NeoForge.EVENT_BUS.register(BattleScreen.class);
        NeoForge.EVENT_BUS.register(DivineScreen.class);
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(ModContent.EXECUTIONER.get(), ExecutionerRenderer::new);
        e.registerEntityRenderer(ModContent.SHADOW_CLONE.get(), CloneRenderer::new);
        e.registerEntityRenderer(ModContent.RETURNING_BLADE.get(), EffectRenderers.Blade::new);
        e.registerEntityRenderer(ModContent.MARKER.get(), EffectRenderers.Marker::new);
        e.registerEntityRenderer(ModContent.DIVINE_AURA.get(), EffectRenderers.Aura::new);
        e.registerEntityRenderer(ModContent.GOLDEN_SLASH.get(), c -> new EffectRenderers.Divine<>(c, "golden_slash"));
        e.registerEntityRenderer(ModContent.JUDGEMENT_BLADE.get(), c -> new EffectRenderers.Divine<>(c, "judgement_blade"));
        e.registerEntityRenderer(ModContent.ARENA_BARRIER.get(), EffectRenderers.Barrier::new);
    }
}
