package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.entity.StuckBootsEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Draws the synchronized real equipment model, including its NBT-driven appearance and glint. */
public final class StuckBootsRenderer extends EntityRenderer<StuckBootsEntity> {
    private final ItemRenderer items;

    public StuckBootsRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.items = context.getItemRenderer();
        this.shadowRadius = 0.2F;
    }

    @Override
    public void render(StuckBootsEntity entity, float entityYaw, float partialTick,
                       PoseStack pose, MultiBufferSource buffer, int packedLight) {
        ItemStack stack = entity.stack();
        if (!stack.isEmpty()) {
            pose.pushPose();
            pose.translate(0.0, 0.04, 0.0);
            pose.mulPose(Axis.XP.rotationDegrees(90.0F));
            pose.scale(0.8F, 0.8F, 0.8F);
            this.items.renderStatic(stack, ItemDisplayContext.GROUND, packedLight, OverlayTexture.NO_OVERLAY,
                    pose, buffer, entity.level(), entity.getId());
            pose.popPose();
        }
        super.render(entity, entityYaw, partialTick, pose, buffer, packedLight);
    }

    @Override
    @SuppressWarnings("deprecation")
    public ResourceLocation getTextureLocation(StuckBootsEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
