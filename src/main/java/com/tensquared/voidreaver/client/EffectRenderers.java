package com.tensquared.voidreaver.client;

import com.tensquared.voidreaver.VoidReaver;
import com.tensquared.voidreaver.entity.*;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.constant.dataticket.DataTicket;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.base.GeoRenderState;
import software.bernie.geckolib.renderer.base.RenderPassInfo;
import software.bernie.geckolib.renderer.layer.builtin.AutoGlowingGeoLayer;

/** Thrown blade, ground markers and the arena wall. */
public final class EffectRenderers {
    private EffectRenderers() {}

    private static final DataTicket<Float> SIZE = DataTicket.create("voidreaver_size", Float.class);
    private static final DataTicket<Integer> KIND = DataTicket.create("voidreaver_kind", Integer.class);
    private static final DataTicket<Float> TALL = DataTicket.create("voidreaver_tall", Float.class);

    public static class Blade<R extends EntityRenderState & GeoRenderState> extends GeoEntityRenderer<ReturningBladeEntity, R> {
        public Blade(EntityRendererProvider.Context context) {
            super(context, new DefaultedEntityGeoModel<>(VoidReaver.id("returning_blade")));
            withRenderLayer(new AutoGlowingGeoLayer<>(this));
        }
    }

    /** Flat or huge see-through things, always fully lit, never culled while you stand inside them. */
    private abstract static class Glow<T extends EffectEntity, R extends EntityRenderState & GeoRenderState> extends GeoEntityRenderer<T, R> {
        Glow(EntityRendererProvider.Context context, DefaultedEntityGeoModel<T> model) {
            super(context, model);
        }

        @Override
        public RenderType getRenderType(R state, Identifier texture) {
            return RenderTypes.entityTranslucentEmissive(texture);
        }

        @Override
        public void scaleModelForRender(RenderPassInfo<R> pass, float width, float height) {
            Float s = pass.renderState().getGeckolibData(SIZE), t = pass.renderState().getGeckolibData(TALL);
            super.scaleModelForRender(pass, width * (s == null ? 1 : s), height * (t == null ? 1 : t));
        }

        protected void light(R state) {
            state.addGeckolibData(DataTickets.PACKED_LIGHT, LightTexture.FULL_BRIGHT);
        }
    }

    public static class Marker<R extends EntityRenderState & GeoRenderState> extends Glow<MarkerEntity, R> {
        private static final Identifier[] TEXTURES = {VoidReaver.id("textures/entity/marker_warning.png"), VoidReaver.id("textures/entity/marker_zone.png"),
                VoidReaver.id("textures/entity/marker_mark.png"), VoidReaver.id("textures/entity/marker_wave.png"), VoidReaver.id("textures/entity/marker_gold.png")};

        public Marker(EntityRendererProvider.Context context) {
            super(context, new DefaultedEntityGeoModel<>(VoidReaver.id("marker")) {
                @Override
                public Identifier getTextureResource(GeoRenderState state) {
                    Integer k = state.getGeckolibData(KIND);
                    return TEXTURES[k == null ? 0 : Math.max(0, Math.min(4, k))];
                }
            });
        }

        @Override
        public void addRenderData(MarkerEntity m, Void related, R state, float partialTick) {
            state.addGeckolibData(SIZE, m.radius(partialTick));
            state.addGeckolibData(TALL, 1f);
            state.addGeckolibData(KIND, m.kind());
            light(state);
        }

        @Override
        protected AABB getBoundingBoxForCulling(MarkerEntity m) {
            return m.getBoundingBox().inflate(m.radius(1) + 1, 1, m.radius(1) + 1);
        }
    }

    /** Golden slash and falling blade. */
    public static class Divine<T extends DivineEntity, R extends EntityRenderState & GeoRenderState> extends Glow<T, R> {
        public Divine(EntityRendererProvider.Context context, String model) {
            super(context, new DefaultedEntityGeoModel<T>(VoidReaver.id(model)));
        }

        @Override
        public void addRenderData(T e, Void related, R state, float partialTick) {
            state.addGeckolibData(SIZE, e.size());
            state.addGeckolibData(TALL, e.size());
            light(state);
        }

        @Override
        protected AABB getBoundingBoxForCulling(T e) {
            return e.getBoundingBox().inflate(e.size() * 2 + 2);
        }
    }

    /** Wings and halo. Hidden from the wearer in first person. */
    public static class Aura<R extends EntityRenderState & GeoRenderState> extends Divine<DivineEntity.Aura, R> {
        public Aura(EntityRendererProvider.Context context) {
            super(context, "divine_aura");
        }

        @Override
        public boolean shouldRender(DivineEntity.Aura a, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            return !(a.owner() == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) && super.shouldRender(a, frustum, x, y, z);
        }

        @Override
        public void addRenderData(DivineEntity.Aura a, Void related, R state, float partialTick) {
            super.addRenderData(a, related, state, partialTick);
            if (a.owner() != null) state.addGeckolibData(DataTickets.ENTITY_BODY_YAW, net.minecraft.util.Mth.rotLerp(partialTick, a.owner().yBodyRotO, a.owner().yBodyRot));
        }
    }

    public static class Barrier<R extends EntityRenderState & GeoRenderState> extends Glow<ArenaBarrierEntity, R> {
        public Barrier(EntityRendererProvider.Context context) {
            super(context, new DefaultedEntityGeoModel<>(VoidReaver.id("arena_barrier")));
        }

        @Override
        public void addRenderData(ArenaBarrierEntity b, Void related, R state, float partialTick) {
            float rise = Math.min(1, (b.tickCount + partialTick) / 40f);
            state.addGeckolibData(SIZE, b.radius());
            state.addGeckolibData(TALL, 14f * rise * (2 - rise));
            light(state);
        }

        @Override
        protected AABB getBoundingBoxForCulling(ArenaBarrierEntity b) {
            return b.getBoundingBox().inflate(b.radius() + 1, 16, b.radius() + 1);
        }
    }
}
