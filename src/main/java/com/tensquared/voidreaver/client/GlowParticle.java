package com.tensquared.voidreaver.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;

/** A small glowing particle: drifting embers, or the short sharp glint that says "the blow is committed". */
public class GlowParticle extends SingleQuadParticle {
    private final SpriteSet sprites;
    private final boolean glint;

    GlowParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites, boolean glint, boolean gold, RandomSource random) {
        super(level, x, y, z, sprites.first());
        this.sprites = sprites;
        this.glint = glint;
        this.xd = dx;
        this.yd = dy;
        this.zd = dz;
        this.hasPhysics = false;
        this.friction = 0.92f;
        this.lifetime = glint ? 7 : 14 + random.nextInt(14);
        this.quadSize = glint ? 0.75f : 0.07f + random.nextFloat() * 0.07f;
        if (!glint && !gold) setColor(0.75f + random.nextFloat() * 0.25f, 0.35f + random.nextFloat() * 0.25f, 1f);
        setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        setSpriteFromAge(sprites);
        if (!glint) alpha = 1f - (float) age / lifetime;
    }

    @Override
    protected int getLightColor(float partialTick) {
        return 0xF000F0;
    }

    @Override
    protected Layer getLayer() {
        return Layer.TRANSLUCENT;
    }

    record Provider(SpriteSet sprites, boolean glint, boolean gold) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz, RandomSource random) {
            return new GlowParticle(level, x, y, z, dx, dy, dz, sprites, glint, gold, random);
        }
    }
}
