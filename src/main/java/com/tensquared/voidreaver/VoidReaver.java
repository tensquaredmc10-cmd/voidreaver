package com.tensquared.voidreaver;

import com.tensquared.voidreaver.fight.FightEvents;
import com.tensquared.voidreaver.registry.ModContent;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(VoidReaver.MODID)
public final class VoidReaver {
    public static final String MODID = "voidreaver";
    public static final Logger LOG = LoggerFactory.getLogger(MODID);

    public VoidReaver(IEventBus modBus, ModContainer container) {
        ModContent.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, VRConfig.COMMON_SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, VRConfig.CLIENT_SPEC);
        NeoForge.EVENT_BUS.register(FightEvents.class);
        NeoForge.EVENT_BUS.register(com.tensquared.voidreaver.item.DeicideEvents.class);
        NeoForge.EVENT_BUS.register(com.tensquared.voidreaver.item.Awakening.class);
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }
}
