package com.mfqm.morefunquicksandmod.mixin;

import com.mfqm.morefunquicksandmod.client.StruggleClient;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
abstract class StruggleMobPoseMixin {
    @Shadow
    protected EntityModel<?> model;

    // Apply humanoid mob struggle poses after subclass setupAnim overrides (AbstractZombieModel, ZombieVillagerModel,
    // DrownedModel, PiglinModel, SkeletonModel, etc.) finish, immediately before renderToBuffer and render layers.
    @Inject(
            method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V",
                    shift = At.Shift.AFTER
            )
    )
    private void mfqm$applyMobStrugglePose(LivingEntity entity, float entityYaw, float partialTicks,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, CallbackInfo callback) {
        if (this.model instanceof HumanoidModel<?> humanoid) {
            StruggleClient.applyMobPose(humanoid, entity);
        }
    }
}
