package com.mfqm.morefunquicksandmod.mixin;

import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.fluids.FluidType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forge's fluid jump adds upward velocity even when canSwim is false. Prevent
 * just that vanilla impulse before travel moves the entity, on both logical sides.
 * Raw jumping/input remains intact for struggle rules; rescue velocity is untouched.
 */
@Mixin(LivingEntity.class)
abstract class GlueJumpMixin implements QuicksandPhysics.JumpState {
    @Shadow protected boolean jumping;
    @Shadow protected abstract void jumpFromGround();

    @Override
    public boolean mfqm$isJumping() {
        return this.jumping;
    }

    @Inject(method="tick()V",at=@At("TAIL"))
    private void mfqm$onLivingTickPost(CallbackInfo callback) {
        QuicksandPhysics.onLivingTickPost((LivingEntity)(Object)this);
    }

    @ModifyVariable(method="travel(Lnet/minecraft/world/phys/Vec3;)V",at=@At("HEAD"),argsOnly=true)
    private Vec3 mfqm$applyResidualDrag(Vec3 input) {
        return QuicksandPhysics.applyResidualDragInput((LivingEntity)(Object)this,input);
    }

    @Inject(method="travel(Lnet/minecraft/world/phys/Vec3;)V",at=@At("HEAD"),cancellable=true)
    private void mfqm$travelInSinkingMedium(Vec3 input,CallbackInfo callback) {
        if(QuicksandPhysics.travel((LivingEntity)(Object)this,input))callback.cancel();
    }

    @Inject(method="travel(Lnet/minecraft/world/phys/Vec3;)V",at=@At("TAIL"))
    private void mfqm$keepBondsPastMediumEdge(Vec3 input,CallbackInfo callback) {
        QuicksandPhysics.predictOutsidePull((LivingEntity)(Object)this);
    }

    @Redirect(method="aiStep()V",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/LivingEntity;jumpInFluid(Lnet/minecraftforge/fluids/FluidType;)V"),
            require=3,expect=3)
    private void mfqm$redirectFluidJump(LivingEntity entity,FluidType type) {
        if(!QuicksandPhysics.isJumpHeld(entity)) {
            entity.jumpInFluid(type);
        }
    }

    @Redirect(method="aiStep()V",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/LivingEntity;jumpFromGround()V"),require=1)
    private void mfqm$redirectGroundJump(LivingEntity entity) {
        if(!QuicksandPhysics.isJumpHeld(entity)) {
            ((GlueJumpMixin)(Object)entity).jumpFromGround();
        }
    }

    @Inject(method="jumpFromGround()V",at=@At("TAIL"))
    private void mfqm$dampenResidualJump(CallbackInfo callback) {
        QuicksandPhysics.applyResidualJumpDamping((LivingEntity)(Object)this);
    }
}
