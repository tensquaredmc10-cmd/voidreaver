package com.tensquared.voidreaver;

import net.neoforged.neoforge.common.ModConfigSpec;

/** config/voidreaver-common.toml (the fight, decided by the server) and config/voidreaver-client.toml (your own screen and speakers). */
public final class VRConfig {
    private VRConfig() {}

    public static final ModConfigSpec COMMON_SPEC, CLIENT_SPEC;
    public static final ModConfigSpec.DoubleValue HEALTH, HEALTH_PER_PLAYER, DAMAGE, SPEED, DAMAGE_CAP, ARENA_SIZE;
    public static final ModConfigSpec.BooleanValue BLOCK_BREAKING, ALWAYS_NIGHTMARE, DEICIDE_PVP, AWAKENING_BREAKS;
    public static final ModConfigSpec.BooleanValue SCREEN_SHAKE;
    public static final ModConfigSpec.DoubleValue SHAKE_STRENGTH, MUSIC_VOLUME;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        HEALTH = b.comment("Health of The Last Executioner for one player").defineInRange("health", 1000.0, 1.0, 100000.0);
        HEALTH_PER_PLAYER = b.comment("Extra health for every player after the first (0.6 = +60%)").defineInRange("healthPerExtraPlayer", 0.6, 0.0, 10.0);
        DAMAGE = b.comment("Damage multiplier for every attack (the two lethal attacks always kill)").defineInRange("damageMultiplier", 1.0, 0.0, 10.0);
        SPEED = b.comment("Speed multiplier for movement and attack windups. Above 1.0 the listed windups get shorter.").defineInRange("speedMultiplier", 1.0, 0.25, 3.0);
        DAMAGE_CAP = b.comment("The most health one hit can take from the boss").defineInRange("damageCapPerHit", 40.0, 1.0, 100000.0);
        ARENA_SIZE = b.comment("Width of the arena in blocks").defineInRange("arenaSize", 60.0, 24.0, 128.0);
        BLOCK_BREAKING = b.comment("May the boss break blocks that trap it or that players pillar up on? Broken blocks drop as items.").define("blockBreaking", true);
        ALWAYS_NIGHTMARE = b.comment("Every summon is Nightmare. When false, sneak while using the Death Warrant to choose Nightmare.").define("alwaysNightmare", false);
        DEICIDE_PVP = b.comment("May Deicide's Final Verdict and Awakening hurt players?").define("deicideVerdictOnPlayers", true);
        AWAKENING_BREAKS = b.comment("Does the Awakening Finisher split the ground? Never touches containers, obsidian-hard blocks or protected land. No drops.").define("awakeningBreaksGround", true);
        COMMON_SPEC = b.build();

        ModConfigSpec.Builder c = new ModConfigSpec.Builder();
        SCREEN_SHAKE = c.comment("Shake the camera on heavy blows").define("screenShake", true);
        SHAKE_STRENGTH = c.comment("How strong the shake is").defineInRange("screenShakeStrength", 1.0, 0.0, 3.0);
        MUSIC_VOLUME = c.comment("Battle music volume, on top of Minecraft's Music slider").defineInRange("battleMusicVolume", 0.6, 0.0, 1.0);
        CLIENT_SPEC = c.build();
    }
}
