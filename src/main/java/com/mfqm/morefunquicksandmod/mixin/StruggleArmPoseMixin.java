package com.mfqm.morefunquicksandmod.mixin;

import com.mfqm.morefunquicksandmod.client.StruggleClient;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class StruggleArmPoseMixin {
    // Reset rotation axes that vanilla HumanoidModel.setupAnim never clears (head.zRot, hat.zRot, body.zRot,
    // jacket.zRot) when dirty, and clear prepareMobModel's swimAmount before vanilla setupAnim runs.
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void mfqm$resetDirtyModel(LivingEntity entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo callback) {
        StruggleClient.beforeSetupAnim((HumanoidModel<?>) (Object) this, entity);
    }

    // Apply after HumanoidModel.setupAnim finishes (past poseRightArm, poseLeftArm, crouching body.xRot reset, and bobArms)
    // so full-body trapped idle and active struggle poses are never overwritten.
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void mfqm$applyStrugglePose(LivingEntity entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo callback) {
        StruggleClient.applyRightArm((HumanoidModel<?>) (Object) this, entity);
    }
}
