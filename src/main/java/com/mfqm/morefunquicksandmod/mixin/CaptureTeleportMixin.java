package com.mfqm.morefunquicksandmod.mixin;

import com.mfqm.morefunquicksandmod.entity.BlobEntity;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraftforge.common.util.ITeleporter;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Release only after the final travel-event decision and only for independent travel. */
@Mixin(ServerPlayer.class)
abstract class CaptureTeleportMixin {
    @Unique
    private void mfqm$releaseCapture() {
        var player = (ServerPlayer)(Object)this;
        if (player.getVehicle() instanceof BlobEntity blob) blob.releasePassenger(player);
    }

    @Inject(method="changeDimension(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraftforge/common/util/ITeleporter;)Lnet/minecraft/world/entity/Entity;",
            at=@At(value="FIELD",target="Lnet/minecraft/server/level/ServerPlayer;isChangingDimension:Z",opcode=Opcodes.PUTFIELD))
    private void mfqm$releaseCaptureBeforeChangeDimension(ServerLevel destination, ITeleporter teleporter, CallbackInfoReturnable<Entity> callback) {
        mfqm$releaseCapture();
    }

    @Inject(method="teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z",
            at=@At(value="INVOKE",target="Lnet/minecraft/server/level/ServerPlayer;stopRiding()V"))
    private void mfqm$releaseCaptureBeforeRelativeTeleport(ServerLevel level, double x, double y, double z, Set<RelativeMovement> relative, float yaw, float pitch, CallbackInfoReturnable<Boolean> callback) {
        mfqm$releaseCapture();
    }

    @Inject(method="teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDFF)V",
            at=@At(value="INVOKE",target="Lnet/minecraft/server/network/ServerGamePacketListenerImpl;teleport(DDDFF)V",ordinal=0))
    private void mfqm$releaseCaptureBeforeSameLevelTeleport(ServerLevel level, double x, double y, double z, float yaw, float pitch, CallbackInfo callback) {
        mfqm$releaseCapture();
    }

    @Inject(method="teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDFF)V",
            at=@At(value="INVOKE",target="Lnet/minecraft/server/level/ServerLevel;removePlayerImmediately(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/Entity$RemovalReason;)V"))
    private void mfqm$releaseCaptureBeforeCrossLevelTeleport(ServerLevel level, double x, double y, double z, float yaw, float pitch, CallbackInfo callback) {
        mfqm$releaseCapture();
    }
}
