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
    // The Forge arm switch table can already exist when a client first struggles.
    // Replace only our prepared right-arm action, at the same point as the old enum extension.
    @Inject(method = "poseRightArm(Lnet/minecraft/world/entity/LivingEntity;)V", at = @At("HEAD"), cancellable = true)
    private void mfqm$applyStrugglePose(LivingEntity entity, CallbackInfo callback) {
        if (StruggleClient.applyRightArm((HumanoidModel<?>)(Object)this, entity)) callback.cancel();
    }
}
