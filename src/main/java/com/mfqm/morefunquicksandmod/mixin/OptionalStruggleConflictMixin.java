package com.mfqm.morefunquicksandmod.mixin;

import com.mfqm.morefunquicksandmod.client.MfqmClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.controls.KeyBindsList;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A hidden action must not mark vanilla F as a duplicate in the controls menu. */
@Mixin(KeyBindsList.KeyEntry.class)
abstract class OptionalStruggleConflictMixin {
    @Redirect(method = "refreshEntry", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/Options;keyMappings:[Lnet/minecraft/client/KeyMapping;",
            opcode = Opcodes.GETFIELD))
    private KeyMapping[] mfqm$visibleConflicts(Options options) {
        return MfqmClient.visibleKeyMappings(options.keyMappings);
    }
}
