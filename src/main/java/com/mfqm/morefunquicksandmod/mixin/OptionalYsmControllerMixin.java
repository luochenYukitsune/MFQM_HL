package com.mfqm.morefunquicksandmod.mixin;

import com.mfqm.morefunquicksandmod.client.YsmCompatibility;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Custom 2.6.5 Molang controllers evaluate ctrl.run and ctrl.jump separately from the default player. */
@Pseudo
@Mixin(targets = "com.elfmcys.yesstevemodel.OoOOOOOo0oo0000oooOOOoOO", remap = false)
abstract class OptionalYsmControllerMixin {
    private static final String PREDICATE = "(Lnet/minecraft/world/entity/LivingEntity;)Z";

    @Inject(method = "OOOOo0O0oO0OOo0O0O0Oo0O0" + PREDICATE, at = @At("RETURN"), cancellable = true, require = 0)
    private static void mfqm$run(LivingEntity entity, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && YsmCompatibility.suppressRun(entity)) result.setReturnValue(false);
    }

    @Inject(method = "oooooooOOoOOoO00OooOo00O" + PREDICATE, at = @At("RETURN"), cancellable = true, require = 0)
    private static void mfqm$jump(LivingEntity entity, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && YsmCompatibility.suppressJump(entity)) result.setReturnValue(false);
    }
}
