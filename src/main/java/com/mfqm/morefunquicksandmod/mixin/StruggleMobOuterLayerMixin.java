package com.mfqm.morefunquicksandmod.mixin;

import com.mfqm.morefunquicksandmod.client.StruggleClient;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderLayer.class)
abstract class StruggleMobOuterLayerMixin {
    // Keep separate humanoid outer-layer models (DrownedOuterLayer, StrayClothingLayer, etc.)
    // synchronized with the struggled parent model after coloredCutoutModelCopyLayerRender runs layerModel.setupAnim.
    @Inject(
            method = "coloredCutoutModelCopyLayerRender(Lnet/minecraft/client/model/EntityModel;Lnet/minecraft/client/model/EntityModel;Lnet/minecraft/resources/ResourceLocation;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFFFFF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V",
                    shift = At.Shift.AFTER
            )
    )
    private static void mfqm$syncMobOuterLayer(
            EntityModel<?> parentModel,
            EntityModel<?> layerModel,
            ResourceLocation texture,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            LivingEntity entity,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks,
            float netHeadYaw,
            float headPitch,
            float partialTick,
            float red,
            float green,
            float blue,
            CallbackInfo callback
    ) {
        StruggleClient.syncMobOuterLayer(parentModel, layerModel, entity);
    }
}
