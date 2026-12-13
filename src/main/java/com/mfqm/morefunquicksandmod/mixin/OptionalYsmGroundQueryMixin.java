package com.mfqm.morefunquicksandmod.mixin;

import com.mfqm.morefunquicksandmod.client.YsmCompatibility;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Let a custom pose already in free fall exit via q.is_on_ground without changing Entity.onGround. */
@Pseudo
@Mixin(targets = "com.elfmcys.yesstevemodel.o0000OOo0000oo000OOOo0o0", remap = false)
abstract class OptionalYsmGroundQueryMixin {
    @Redirect(method = "oOOooo0000oOOOO00oOoOOOo(Lcom/elfmcys/yesstevemodel/oo0oOO0000o0Ooooo0OoOo0O;)Ljava/lang/Object;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;onGround()Z", remap = true),
            require = 0)
    private static boolean mfqm$groundPose(Entity entity) {
        return entity.onGround() || entity instanceof Player player && YsmCompatibility.suppressJump(player);
    }
}
