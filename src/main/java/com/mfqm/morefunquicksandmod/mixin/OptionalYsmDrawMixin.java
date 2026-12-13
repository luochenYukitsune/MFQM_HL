package com.mfqm.morefunquicksandmod.mixin;

import com.mfqm.morefunquicksandmod.client.YsmCompatibility;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe the 2.6.5 Java draw boundary. Never redirect the native call or substitute its arguments. */
@Pseudo
@Mixin(targets = "com.elfmcys.yesstevemodel.ooOOo000OOO0ooO0oo0ooooO", remap = false)
abstract class OptionalYsmDrawMixin {
    private static final String DRAW = "Oo0Oo0o00O00Oo0OOoOOoooo(Lcom/mojang/blaze3d/vertex/VertexConsumer;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/elfmcys/yesstevemodel/OOoOoooOOooO0o0000o0O0o0;[F[FIIIIFFFF)V";

    @Inject(method = DRAW, at = @At("HEAD"), require = 0)
    private static void mfqm$beforeBody(VertexConsumer consumer, PoseStack.Pose pose, @Coerce Object mesh,
            float[] bones, float[] colors, int texture, int part, int light, int overlay,
            float red, float green, float blue, float alpha, CallbackInfo ci) {
        YsmCompatibility.beforeDraw(consumer, pose, mesh);
    }

    @Inject(method = DRAW, at = @At("RETURN"), require = 0)
    private static void mfqm$afterBody(VertexConsumer consumer, PoseStack.Pose pose, @Coerce Object mesh,
            float[] bones, float[] colors, int texture, int part, int light, int overlay,
            float red, float green, float blue, float alpha, CallbackInfo ci) {
        YsmCompatibility.afterDraw(consumer, mesh);
    }
}
