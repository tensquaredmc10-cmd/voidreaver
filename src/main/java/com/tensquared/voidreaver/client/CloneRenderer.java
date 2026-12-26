package com.tensquared.voidreaver.client;

import com.tensquared.voidreaver.VoidReaver;
import com.tensquared.voidreaver.entity.ShadowCloneEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.base.GeoRenderState;
import software.bernie.geckolib.renderer.layer.builtin.AutoGlowingGeoLayer;

/** Same body as the boss, no cracks. */
public class CloneRenderer<R extends LivingEntityRenderState & GeoRenderState> extends GeoEntityRenderer<ShadowCloneEntity, R> {
    public CloneRenderer(EntityRendererProvider.Context context) {
        super(context, new DefaultedEntityGeoModel<ShadowCloneEntity>(VoidReaver.id("last_executioner")) {
            private final Identifier texture = VoidReaver.id("textures/entity/shadow_clone.png");

            @Override
            public Identifier getTextureResource(GeoRenderState state) {
                return texture;
            }
        });
        withRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.shadowRadius = 0.9f;
    }

    /** Never darker than torchlight: you must be able to read him at night. */
    @Override
    protected int getBlockLightLevel(ShadowCloneEntity e, net.minecraft.core.BlockPos pos) {
        return Math.max(10, super.getBlockLightLevel(e, pos));
    }
}
