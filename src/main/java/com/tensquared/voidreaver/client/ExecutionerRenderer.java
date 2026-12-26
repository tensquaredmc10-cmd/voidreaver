package com.tensquared.voidreaver.client;

import com.tensquared.voidreaver.VoidReaver;
import com.tensquared.voidreaver.entity.ExecutionerEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import software.bernie.geckolib.constant.dataticket.DataTicket;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.base.GeoRenderState;
import software.bernie.geckolib.renderer.layer.builtin.AutoGlowingGeoLayer;

/** Five textures: the glowing cracks spread and turn from violet to crimson as it loses health. */
public class ExecutionerRenderer<R extends LivingEntityRenderState & GeoRenderState> extends GeoEntityRenderer<ExecutionerEntity, R> {
    private static final DataTicket<Integer> CRACKS = DataTicket.create("voidreaver_cracks", Integer.class);

    public ExecutionerRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        withRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.shadowRadius = 0.9f;
    }

    /** Never darker than torchlight: you must be able to read him at night. */
    @Override
    protected int getBlockLightLevel(ExecutionerEntity e, net.minecraft.core.BlockPos pos) {
        return Math.max(10, super.getBlockLightLevel(e, pos));
    }

    @Override
    public void addRenderData(ExecutionerEntity boss, Void related, R state, float partialTick) {
        state.addGeckolibData(CRACKS, boss.crackStage() + (boss.nightmare() ? 5 : 0));
    }

    @Override
    protected float getDeathMaxRotation(GeoRenderState state) {
        return 0; // it has its own death animation
    }

    private static final class Model extends DefaultedEntityGeoModel<ExecutionerEntity> {
        private static final Identifier[] TEXTURES = new Identifier[10];

        static {
            for (int i = 0; i < 10; i++) TEXTURES[i] = VoidReaver.id("textures/entity/" + (i < 5 ? "last_executioner_" : "nightmare_") + i % 5 + ".png");
        }

        Model() {
            super(VoidReaver.id("last_executioner"));
        }

        @Override
        public Identifier getTextureResource(GeoRenderState state) {
            Integer c = state.getGeckolibData(CRACKS);
            return TEXTURES[c == null ? 0 : Math.max(0, Math.min(9, c))];
        }
    }
}
