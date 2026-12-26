package com.tensquared.voidreaver.client;

import com.tensquared.voidreaver.VRConfig;
import com.tensquared.voidreaver.entity.ExecutionerEntity;
import com.tensquared.voidreaver.entity.ShakeHub;
import com.tensquared.voidreaver.registry.ModContent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** What the fight does to your screen and speakers: camera shake, the darkness of the last phase, and the music. */
public final class BattleScreen {
    private BattleScreen() {}

    private static ExecutionerEntity boss;
    private static long seen;
    private static int left, total = 1;
    private static float amp, dark, darkOld;
    private static Track track;

    /** The boss you are close enough to fight, or null. */
    public static ExecutionerEntity boss() {
        return boss;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        boss = null;
        if (mc.level == null || mc.player == null) {
            left = 0;
            dark = darkOld = 0;
            return;
        }
        double best = 75 * 75;
        for (Entity x : mc.level.entitiesForRendering())
            if (x instanceof ExecutionerEntity b && b.distanceToSqr(mc.player) < best) {
                best = b.distanceToSqr(mc.player);
                boss = b;
            }
        if (mc.isPaused()) return;
        // shake
        if (ShakeHub.serial != seen) {
            seen = ShakeHub.serial;
            float d = (float) Math.sqrt(mc.player.distanceToSqr(ShakeHub.x, ShakeHub.y, ShakeHub.z)), a = ShakeHub.strength * Math.max(0, 1 - d / 40);
            if (a * ShakeHub.ticks > amp * left) {
                amp = a;
                left = total = ShakeHub.ticks;
            }
        }
        if (left > 0) left--;
        // darkness
        darkOld = dark;
        dark = Mth.approach(dark, boss != null && boss.fighting() && boss.phase() == 4 ? 1 : 0, 0.02f);
        // music
        if (boss != null && boss.fighting() && !boss.isDeadOrDying()) {
            mc.getMusicManager().stopPlaying();
            if (track == null || track.isStopped() || track.phase != boss.phase()) {
                if (track != null) track.ending = true;
                track = new Track(boss.phase());
                mc.getSoundManager().play(track);
            }
        } else if (track != null) track.ending = true;
    }

    /** Only the view moves, never your aim. */
    @SubscribeEvent
    public static void camera(ViewportEvent.ComputeCameraAngles e) {
        if (left <= 0 || !VRConfig.SCREEN_SHAKE.get()) return;
        double t = (total - left + e.getPartialTick()) * 1.9;
        float k = (float) (amp * Math.max(0, left - e.getPartialTick()) / total * VRConfig.SHAKE_STRENGTH.get());
        e.setYaw(e.getYaw() + (float) Math.sin(t * 1.7) * k);
        e.setPitch(e.getPitch() + (float) Math.sin(t * 2.3 + 1) * k * 0.8f);
        e.setRoll(e.getRoll() + (float) Math.sin(t * 1.3 + 2) * k * 0.9f);
    }

    private static float darkness(double partial) {
        return Mth.lerp((float) partial, darkOld, dark);
    }

    /** Last Breath: the world beyond the arena goes black, but everything within sword range stays readable. */
    @SubscribeEvent
    public static void fog(ViewportEvent.RenderFog e) {
        float d = darkness(e.getPartialTick());
        if (d <= 0) return;
        e.setNearPlaneDistance(Mth.lerp(d, e.getNearPlaneDistance(), Math.min(e.getNearPlaneDistance(), 12)));
        e.setFarPlaneDistance(Mth.lerp(d, e.getFarPlaneDistance(), Math.min(e.getFarPlaneDistance(), 44)));
    }

    @SubscribeEvent
    public static void fogColor(ViewportEvent.ComputeFogColor e) {
        float d = darkness(e.getPartialTick());
        if (d <= 0) return;
        e.setRed(Mth.lerp(d, e.getRed(), 0.05f));
        e.setGreen(Mth.lerp(d, e.getGreen(), 0.005f));
        e.setBlue(Mth.lerp(d, e.getBlue(), 0.02f));
    }

    private static final class Track extends AbstractTickableSoundInstance {
        final int phase;
        boolean ending;
        private float fade;

        Track(int phase) {
            super(ModContent.MUSIC.get(phase - 1).get(), SoundSource.MUSIC, RandomSource.create());
            this.phase = phase;
            this.looping = true;
            this.delay = 0;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = 0.01f;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            if (Minecraft.getInstance().level == null) ending = true;
            fade = Mth.clamp(fade + (ending ? -0.03f : 0.04f), 0, 1);
            volume = Math.max(0.001f, fade * VRConfig.MUSIC_VOLUME.get().floatValue());
            if (ending && fade <= 0) stop();
        }
    }
}
