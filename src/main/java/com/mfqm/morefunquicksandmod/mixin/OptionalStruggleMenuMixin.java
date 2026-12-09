package com.mfqm.morefunquicksandmod.mixin;

import com.mfqm.morefunquicksandmod.client.MfqmClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.controls.KeyBindsList;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Keep the disabled optional action out of the controls list without changing stored bindings. */
@Mixin(KeyBindsList.class)
abstract class OptionalStruggleMenuMixin {
    @Redirect(method = "<init>", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/Options;keyMappings:[Lnet/minecraft/client/KeyMapping;",
            opcode = Opcodes.GETFIELD))
    private KeyMapping[] mfqm$visibleBindings(Options options) {
        return MfqmClient.visibleKeyMappings(options.keyMappings);
    }
}
