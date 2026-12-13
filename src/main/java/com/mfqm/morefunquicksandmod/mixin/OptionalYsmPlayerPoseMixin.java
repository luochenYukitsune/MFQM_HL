package com.mfqm.morefunquicksandmod.mixin;

import com.mfqm.morefunquicksandmod.client.YsmCompatibility;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** YSM 2.6.5 Forge's default player controller. Only veto false positives in its run/jump predicates. */
@Pseudo
@Mixin(targets = "com.elfmcys.yesstevemodel.OOoOOoOO00ooo0Ooo0o000O0", remap = false)
abstract class OptionalYsmPlayerPoseMixin {
    private static final String PREDICATE = "(Lnet/minecraft/world/entity/player/Player;"
            + "Lcom/elfmcys/yesstevemodel/OO00O0o0OooOOOo00OO00o00;)Z";

    @Inject(method = "O00OOOooOoooOoo0o0o0oO0O" + PREDICATE, at = @At("RETURN"), cancellable = true, require = 0)
    private static void mfqm$run(Player player, @Coerce Object event, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && YsmCompatibility.suppressRun(player)) result.setReturnValue(false);
    }

    @Inject(method = "Ooooo0oooO0oooOOOoO0000O" + PREDICATE, at = @At("RETURN"), cancellable = true, require = 0)
    private static void mfqm$jump(Player player, @Coerce Object event, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && YsmCompatibility.suppressJump(player)) result.setReturnValue(false);
    }
}
