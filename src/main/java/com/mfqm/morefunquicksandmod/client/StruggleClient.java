package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.MapItem;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;

/** Captures synchronized server actions for player models, first-person hands, and camera tilt. */
public final class StruggleClient {
    private static final Map<Entity, StrugglePose.Frame> POSES = new WeakHashMap<>();

    public static StrugglePose.Frame snapshot(Entity entity, float partialTick) {
        var state = QuicksandPhysics.state(entity);
        double elapsed = state.struggleAnimationTick == Long.MIN_VALUE ? -1 :
                (double) entity.level().getGameTime() - state.struggleAnimationTick + partialTick;
        return StrugglePose.sample(elapsed, state.depth, state.struggleSide);
    }

    public static void setPose(Entity entity, StrugglePose.Frame frame) {
        if (entity == null) return;
        if (frame == null) POSES.remove(entity);
        else POSES.put(entity, frame);
    }

    public static void clearPose(Entity entity) {
        if (entity != null) POSES.remove(entity);
    }

    public static void capture(Entity entity, HumanoidModel<?> model, float partialTick) {
        var frame = ModConfig.CLIENT.struggleAnimation.get()
                ? snapshot(entity, partialTick)
                : StrugglePose.sample(-1, 0, 0);
        // Preserve rescue, bows, consumables and other real use animations.
        if (entity instanceof LivingEntity living && (living.isUsingItem() || living.isFallFlying() || living.isPassenger() || living.isSpectator())) {
            frame = StrugglePose.sample(-1, 0, 0);
        }
        POSES.put(entity, frame);
        if (frame.amplitude() > 0) {
            model.rightArmPose = StruggleEnumParams.STRUGGLE;
            model.leftArmPose = HumanoidModel.ArmPose.EMPTY;
            model.swimAmount = 0.0F; // Vanilla swim interpolation would overwrite the custom legs and arms.
        }
    }

    public static void apply(HumanoidModel<?> model, LivingEntity entity) {
        var frame = POSES.get(entity);
        if (frame == null && entity != null && ModConfig.CLIENT.struggleAnimation.get()) {
            frame = snapshot(entity, Minecraft.getInstance().getFrameTime());
        }
        if (frame == null || frame.amplitude() <= 0) return;
        model.swimAmount = 0.0F;
        model.rightLeg.xRot = (float) frame.rightLeg();
        model.leftLeg.xRot = (float) frame.leftLeg();
        model.body.yRot = (float) frame.bodyYaw();
        model.rightArm.xRot = (float) frame.armPitch();
        model.leftArm.xRot = (float) frame.armPitch();
        model.rightArm.zRot = (float) (-0.18 * frame.amplitude());
        model.leftArm.zRot = (float) (0.18 * frame.amplitude());
    }

    public static void hand(RenderHandEvent event) {
        var player = Minecraft.getInstance().player;
        if (player == null || !ModConfig.CLIENT.struggleAnimation.get() || player.isUsingItem() || player.isInvisible()) return;
        // Vanilla's two-handed map already submits both arms during the main-hand event.
        if (event.getHand() == InteractionHand.OFF_HAND && event.getItemStack().isEmpty()
                && player.getMainHandItem().getItem() instanceof MapItem) return;
        var frame = snapshot(player, event.getPartialTick());
        if (frame.amplitude() <= 0) return;
        if (!event.getItemStack().isEmpty()) {
            var heldPose = event.getPoseStack();
            heldPose.pushPose();
            try {
                heldPose.translate(0, -0.045 * frame.amplitude(), -0.07 * frame.amplitude());
                heldPose.mulPose(Axis.XP.rotationDegrees((float) (-8 * frame.amplitude())));
                Minecraft.getInstance().gameRenderer.itemInHandRenderer.renderArmWithItem(
                        player, event.getPartialTick(), event.getInterpolatedPitch(),
                        event.getHand(), event.getSwingProgress(), event.getItemStack(),
                        event.getEquipProgress(), heldPose, event.getMultiBufferSource(), event.getPackedLight());
            } finally {
                heldPose.popPose();
            }
            event.setCanceled(true);
            return;
        }
        // RenderHand fires outside vanilla's per-hand push/pop. Submit an empty arm in our own
        // scope rather than leaving transforms on the shared main/off-hand pose stack.
        var arm = event.getHand() == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        float sign = arm == HumanoidArm.RIGHT ? 1 : -1;
        var pose = event.getPoseStack();
        pose.pushPose();
        try {
            pose.translate(sign * 0.64, -0.6 - event.getEquipProgress() * 0.6 - 0.045 * frame.amplitude(), -0.72 - 0.07 * frame.amplitude());
            pose.mulPose(Axis.XP.rotationDegrees((float) (-8 * frame.amplitude())));
            pose.mulPose(Axis.YP.rotationDegrees(sign * 45));
            pose.translate(-sign, 3.6, 3.5);
            pose.mulPose(Axis.ZP.rotationDegrees(sign * 120));
            pose.mulPose(Axis.XP.rotationDegrees(200));
            pose.mulPose(Axis.YP.rotationDegrees(-sign * 135));
            pose.translate(sign * 5.6, 0, 0);
            if (Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer) {
                if (arm == HumanoidArm.RIGHT) {
                    renderer.renderRightHand(pose, event.getMultiBufferSource(), event.getPackedLight(), player);
                } else {
                    renderer.renderLeftHand(pose, event.getMultiBufferSource(), event.getPackedLight(), player);
                }
            }
        } finally {
            pose.popPose();
        }
        event.setCanceled(true);
    }

    public static void camera(ViewportEvent.ComputeCameraAngles event) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.screen != null || !minecraft.options.getCameraType().isFirstPerson()
                || !ModConfig.CLIENT.struggleCamera.get()) return;
        var frame = snapshot(minecraft.player, (float) event.getPartialTick());
        event.setPitch(event.getPitch() + (float) frame.cameraPitch());
    }

    private StruggleClient() {}
}
