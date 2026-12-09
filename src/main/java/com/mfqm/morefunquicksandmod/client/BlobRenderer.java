package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.entity.BlobEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class BlobRenderer extends MobRenderer<BlobEntity, LegacyBlobModel> {
    public BlobRenderer(EntityRendererProvider.Context context) {
        super(context, new LegacyBlobModel(context.bakeLayer(MfqmClient.BLOB_MODEL)), 0.75F);
    }

    @Override
    protected void scale(BlobEntity entity, PoseStack pose, float partialTick) {
        float squish = Mth.lerp(partialTick, entity.oldSquish, entity.squish) / 2.5F;
        float horizontal = 1.0F / (1.0F + squish);
        pose.scale(horizontal * 3.75F, 2.8125F / horizontal, horizontal * 3.75F);
    }

    @Override
    public ResourceLocation getTextureLocation(BlobEntity entity) {
        return MFQM.id("textures/entity/" + switch (entity.kind()) {
            case VORE -> "voreslime";
            case MUD -> "muddyblob";
            case SAND -> "sandyblob";
            case TAR -> "tarslime";
        } + ".png");
    }
}
