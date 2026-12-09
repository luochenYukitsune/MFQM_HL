package com.mfqm.morefunquicksandmod.mixin;

import com.mfqm.morefunquicksandmod.entity.BlobEntity;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraftforge.common.util.ITeleporter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ordinary captured mobs use Entity's travel path; ServerPlayer overrides it. */
@Mixin(Entity.class)
abstract class CaptureEntityTeleportMixin {
    @Inject(method="changeDimension(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraftforge/common/util/ITeleporter;)Lnet/minecraft/world/entity/Entity;",
            at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/Entity;unRide()V"))
    private void mfqm$releaseCaptureBeforeChangeDimension(ServerLevel destination, ITeleporter teleporter, CallbackInfoReturnable<Entity> callback) {
        var entity = (Entity)(Object)this;
        if (entity.getVehicle() instanceof BlobEntity blob) blob.releasePassenger(entity);
    }

    @Inject(method="teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z",at=@At("HEAD"))
    private void mfqm$releaseCaptureBeforeTeleport(ServerLevel level, double x, double y, double z, Set<RelativeMovement> relative, float yaw, float pitch, CallbackInfoReturnable<Boolean> callback) {
        var entity = (Entity)(Object)this;
        if (entity.getVehicle() instanceof BlobEntity blob) blob.releasePassenger(entity);
    }
}
