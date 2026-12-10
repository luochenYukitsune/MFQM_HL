package com.mfqm.morefunquicksandmod.mixin;

import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
abstract class ItemEntityMixin {
    // Forge lets ItemStack supply the whole update and return before the vanilla tail.
    @Inject(method = "tick()V", at = @At("RETURN"))
    private void mfqm$onItemTickPost(CallbackInfo callback) {
        QuicksandPhysics.onItemTickPost((ItemEntity)(Object)this);
    }
}
