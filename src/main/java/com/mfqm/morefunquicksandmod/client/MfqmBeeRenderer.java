package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.entity.MfqmBeeEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class MfqmBeeRenderer extends MobRenderer<MfqmBeeEntity, LegacyBeeModel> {
    private static final ResourceLocation TEXTURE = MFQM.id("textures/entity/bee.png");

    public MfqmBeeRenderer(EntityRendererProvider.Context context) {
        super(context, new LegacyBeeModel(context.bakeLayer(MfqmClient.BEE_MODEL)), 0.2375F);
    }

    @Override
    public ResourceLocation getTextureLocation(MfqmBeeEntity entity) {
        return TEXTURE;
    }
}
