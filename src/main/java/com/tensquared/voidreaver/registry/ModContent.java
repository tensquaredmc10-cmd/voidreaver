package com.tensquared.voidreaver.registry;

import com.tensquared.voidreaver.VoidReaver;
import com.tensquared.voidreaver.combat.Move;
import com.tensquared.voidreaver.entity.*;
import com.tensquared.voidreaver.item.*;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.*;

import java.util.EnumMap;
import java.util.Map;

/** Everything the mod registers. */
public final class ModContent {
    private ModContent() {}

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(VoidReaver.MODID);
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(VoidReaver.MODID);
    public static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities(VoidReaver.MODID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, VoidReaver.MODID);
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, VoidReaver.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, VoidReaver.MODID);

    // ---- entities
    public static final DeferredHolder<EntityType<?>, EntityType<ExecutionerEntity>> EXECUTIONER = ENTITIES.registerEntityType("last_executioner", ExecutionerEntity::new, MobCategory.MONSTER,
            b -> b.sized(1.1f, 3.9f).eyeHeight(3.5f).fireImmune().clientTrackingRange(10).updateInterval(1));
    public static final DeferredHolder<EntityType<?>, EntityType<ShadowCloneEntity>> SHADOW_CLONE = ENTITIES.registerEntityType("shadow_clone", ShadowCloneEntity::new, MobCategory.MONSTER,
            b -> b.sized(1.1f, 3.9f).eyeHeight(3.5f).fireImmune().noSave().clientTrackingRange(8).updateInterval(1));
    public static final DeferredHolder<EntityType<?>, EntityType<ReturningBladeEntity>> RETURNING_BLADE = ENTITIES.registerEntityType("returning_blade", ReturningBladeEntity::new, MobCategory.MISC,
            b -> b.sized(1.2f, 0.4f).fireImmune().noSave().clientTrackingRange(8).updateInterval(1));
    public static final DeferredHolder<EntityType<?>, EntityType<MarkerEntity>> MARKER = ENTITIES.registerEntityType("marker", MarkerEntity::new, MobCategory.MISC,
            b -> b.sized(0.5f, 0.1f).fireImmune().noSave().clientTrackingRange(10).updateInterval(1));
    public static final DeferredHolder<EntityType<?>, EntityType<ArenaBarrierEntity>> ARENA_BARRIER = ENTITIES.registerEntityType("arena_barrier", ArenaBarrierEntity::new, MobCategory.MISC,
            b -> b.sized(0.5f, 0.5f).fireImmune().noSave().clientTrackingRange(10).updateInterval(20));

    public static final DeferredHolder<EntityType<?>, EntityType<DivineEntity.Aura>> DIVINE_AURA = ENTITIES.registerEntityType("divine_aura", DivineEntity.Aura::new, MobCategory.MISC,
            b -> b.sized(0.6f, 1.8f).fireImmune().noSave().clientTrackingRange(8).updateInterval(1));
    public static final DeferredHolder<EntityType<?>, EntityType<DivineEntity.Slash>> GOLDEN_SLASH = ENTITIES.registerEntityType("golden_slash", DivineEntity.Slash::new, MobCategory.MISC,
            b -> b.sized(1f, 0.4f).fireImmune().noSave().clientTrackingRange(8).updateInterval(1));
    public static final DeferredHolder<EntityType<?>, EntityType<DivineEntity.FallingBlade>> JUDGEMENT_BLADE = ENTITIES.registerEntityType("judgement_blade", DivineEntity.FallingBlade::new, MobCategory.MISC,
            b -> b.sized(1f, 4f).fireImmune().noSave().clientTrackingRange(8).updateInterval(1));

    // ---- items and blocks
    public static final DeferredBlock<TrophyBlock> TROPHY = BLOCKS.registerBlock("executioners_trophy", TrophyBlock::new,
            () -> BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(3f, 1200f).sound(SoundType.DEEPSLATE_BRICKS).lightLevel(s -> 7).noOcclusion());
    public static final DeferredItem<BlockItem> TROPHY_ITEM = ITEMS.registerSimpleBlockItem("executioners_trophy", TROPHY, () -> new Item.Properties().rarity(Rarity.EPIC).fireResistant());
    public static final DeferredItem<DeathWarrantItem> DEATH_WARRANT = ITEMS.registerItem("death_warrant", DeathWarrantItem::new, () -> new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    /** Same 8 damage and 1.6 speed as a netherite sword: the dash and the backstab are what you win. */
    public static final DeferredItem<ExecutionersBladeItem> EXECUTIONERS_BLADE = ITEMS.registerItem("executioners_blade", ExecutionersBladeItem::new,
            () -> new Item.Properties().sword(ToolMaterial.NETHERITE, 3f, -2.4f).rarity(Rarity.EPIC).fireResistant());

    /** Dropped only by the Nightmare fight. See {@link DeicideItem}. */
    public static final DeferredItem<DeicideItem> DEICIDE = ITEMS.registerItem("deicide", DeicideItem::new,
            () -> new Item.Properties().sword(ToolMaterial.NETHERITE, 4f, -2.4f).rarity(Rarity.EPIC).fireResistant().component(net.minecraft.core.component.DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE));
    public static final DeferredRegister.DataComponents DATA = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, VoidReaver.MODID);
    public static final DeferredHolder<net.minecraft.core.component.DataComponentType<?>, net.minecraft.core.component.DataComponentType<Integer>> SOULS = DATA.registerComponentType("souls",
            b -> b.persistent(com.mojang.serialization.Codec.intRange(0, 5)).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT));

    public static final DeferredHolder<net.minecraft.core.component.DataComponentType<?>, net.minecraft.core.component.DataComponentType<Integer>> WRATH = DATA.registerComponentType("wrath",
            b -> b.persistent(com.mojang.serialization.Codec.intRange(0, 20)).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT));
    public static final DeferredRegister<net.neoforged.neoforge.attachment.AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, VoidReaver.MODID);
    /** Game time at which this player may awaken again. Survives death and relogging. */
    public static final DeferredHolder<net.neoforged.neoforge.attachment.AttachmentType<?>, net.neoforged.neoforge.attachment.AttachmentType<Long>> AWAKEN_READY = ATTACHMENTS.register("awaken_ready",
            () -> net.neoforged.neoforge.attachment.AttachmentType.builder(() -> 0L).serialize(com.mojang.serialization.Codec.LONG.fieldOf("time")).copyOnDeath().build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.voidreaver")).icon(() -> new ItemStack(EXECUTIONERS_BLADE.get()))
            .displayItems((params, out) -> {
                out.accept(DEATH_WARRANT.get());
                out.accept(EXECUTIONERS_BLADE.get());
                out.accept(DEICIDE.get());
                out.accept(TROPHY_ITEM.get());
            }).build());

    // ---- particles
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> VOID_EMBER = PARTICLES.register("void_ember", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> GOLD_EMBER = PARTICLES.register("gold_ember", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> BLADE_GLINT = PARTICLES.register("blade_glint", () -> new SimpleParticleType(true));

    // ---- sounds: one cue per attack, plus everything else
    public static final Map<Move, DeferredHolder<SoundEvent, SoundEvent>> CUES = new EnumMap<>(Move.class);
    public static final DeferredHolder<SoundEvent, SoundEvent> SWING = boss("swing"), SWING_HEAVY = boss("swing_heavy"), HIT = boss("hit"), GLINT = boss("glint"), SLAM = boss("slam"),
            EXECUTE = boss("execute"), PARRIED = boss("parried"), DEFLECT = boss("deflect"), VANISH = boss("vanish"), CLONE_DEATH = boss("clone_death"), ZONE_BURST = boss("zone_burst"),
            CHAIN_HIT = boss("chain_hit"), STAGGER = boss("stagger"), HURT = boss("hurt"), BREATH = boss("breath"), STEP = boss("step"), AWAKEN = boss("awaken"), ROAR = boss("roar"),
            LAST_BREATH = boss("last_breath"), DEATH = boss("death"), BARRIER = boss("barrier"), DASH = boss("dash"),
            DIVINE_AWAKEN = sound("divine.awaken"), DIVINE_SLASH = sound("divine.slash"), DIVINE_FALL = sound("divine.fall"), DIVINE_IMPACT = sound("divine.impact"), DIVINE_FINISHER = sound("divine.finisher");
    public static final java.util.List<DeferredHolder<SoundEvent, SoundEvent>> MUSIC = java.util.List.of(sound("music.phase_1"), sound("music.phase_2"), sound("music.phase_3"), sound("music.phase_4"));

    static {
        for (Move m : Move.ALL) CUES.put(m, sound("cue." + m.animation));
    }

    // ---- damage types (data/voidreaver/damage_type)
    /** Blockable cuts. */ public static final ResourceKey<DamageType> SLASH = damage("slash");
    /** Goes through shields: grab, guard breaker, chain. */ public static final ResourceKey<DamageType> UNBLOCKABLE = damage("unblockable");
    /** Kills through everything except a totem. */ public static final ResourceKey<DamageType> EXECUTION = damage("execution");
    /** Your own hit, thrown back by the parry stance. */ public static final ResourceKey<DamageType> REFLECTED = damage("reflected");
    /** Standing in a shadow zone. */ public static final ResourceKey<DamageType> SHADOW = damage("shadow");

    /** Deicide's Final Verdict on a player: the same hearts whatever they wear. */ public static final ResourceKey<DamageType> VERDICT = damage("verdict");

    private static ResourceKey<DamageType> damage(String n) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, VoidReaver.id(n));
    }

    private static DeferredHolder<SoundEvent, SoundEvent> boss(String n) {
        return sound("boss." + n);
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String n) {
        return SOUNDS.register(n, id -> SoundEvent.createVariableRangeEvent(id));
    }

    public static void register(IEventBus bus) {
        DATA.register(bus);
        ATTACHMENTS.register(bus);
        bus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent e) -> e.registrar("1").playToServer(Awakening.Press.TYPE, Awakening.Press.CODEC,
                (m, ctx) -> { if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer p) Awakening.start(p); }));
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        PARTICLES.register(bus);
        TABS.register(bus);
        bus.addListener((EntityAttributeCreationEvent e) -> {
            e.put(EXECUTIONER.get(), ExecutionerEntity.createAttributes().build());
            e.put(SHADOW_CLONE.get(), ShadowCloneEntity.createAttributes().build());
        });
    }
}
