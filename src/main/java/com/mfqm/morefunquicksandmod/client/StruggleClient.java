package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.gameplay.AdhesionController;
import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import com.mojang.math.Axis;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.MapItem;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;

/** Captures synchronized server actions for player models, PlayerAnimator, YSM, first-person hands, and camera tilt. */
public final class StruggleClient {
    private record ModelPose(WeakReference<LivingEntity> entity, StrugglePose.BodyPose pose) {}
    private static final class BlendState {
        double lastTime = Double.NaN;
        double blend;
        double moveLean;
        StrugglePose.Stage lastActiveStage = StrugglePose.Stage.NONE;
    }

    private static final Map<HumanoidModel<?>, ModelPose> POSES = new WeakHashMap<>();
    private static final Map<Entity, BlendState> BLENDS = new WeakHashMap<>();

    public static StrugglePose.Frame snapshot(Entity entity, float partialTick) {
        var state = QuicksandPhysics.state(entity);
        double elapsed = state.struggleAnimationTick == Long.MIN_VALUE ? -1 :
                (double) entity.level().getGameTime() - state.struggleAnimationTick + partialTick;
        return StrugglePose.sample(elapsed, state.depth, state.struggleSide);
    }

    /** Evaluates the smoothly blended full-body trapped/struggle pose shared across vanilla, PlayerAnimator, and YSM. */
    public static StrugglePose.BodyPose bodyPose(Entity entity, float partialTick) {
        if (entity == null || entity.level() == null || !ModConfig.CLIENT.struggleAnimation.get()) {
            return StrugglePose.BodyPose.ZERO;
        }
        if (entity instanceof LivingEntity living) {
            if (!living.isAlive() || living.isFallFlying() || living.isPassenger()
                    || living.isSpectator() || AdhesionController.exempt(living)) {
                BLENDS.remove(entity);
                return StrugglePose.BodyPose.ZERO;
            }
        }
        var state = QuicksandPhysics.state(entity);
        StrugglePose.Stage rawStage = StrugglePose.classify(state.material, state.depth, state.adhesiveConnections > 0);
        boolean active = rawStage != StrugglePose.Stage.NONE;

        double now = (double) entity.level().getGameTime() + partialTick;
        BlendState tracker = BLENDS.computeIfAbsent(entity, ignored -> new BlendState());
        double dt = Double.isFinite(tracker.lastTime) && now >= tracker.lastTime ? Math.min(4.0, now - tracker.lastTime) : 1.0;
        tracker.lastTime = now;
        tracker.blend = StrugglePose.nextBlend(tracker.blend, active, dt);
        if (active) {
            tracker.lastActiveStage = rawStage;
        }
        if (tracker.blend <= 1.0e-4) {
            tracker.lastActiveStage = StrugglePose.Stage.NONE;
            tracker.moveLean = 0.0;
            return StrugglePose.BodyPose.ZERO;
        }

        boolean tryingToMove = false;
        if (entity instanceof LocalPlayer local && local.input != null) {
            tryingToMove = local.input.up || local.input.down || local.input.left || local.input.right;
        } else if (entity instanceof LivingEntity living) {
            tryingToMove = living.walkAnimation.speed() > 0.05F || state.movingInput;
        }
        tracker.moveLean = StrugglePose.nextBlend(tracker.moveLean, active && tryingToMove, dt);

        int food = entity instanceof Player player ? player.getFoodData().getFoodLevel() : 20;
        double stamina = StrugglePose.staminaFactor(food);
        double elapsed = state.struggleAnimationTick == Long.MIN_VALUE ? -1.0 : now - state.struggleAnimationTick;
        double ageTicks = entity.tickCount + partialTick;
        StrugglePose.Stage stage = active ? rawStage : tracker.lastActiveStage;

        return StrugglePose.evaluate(stage, ageTicks, elapsed, state.struggleSide, state.depth, stamina, tracker.moveLean, tracker.blend);
    }

    public static void capture(LivingEntity entity, HumanoidModel<?> model, float partialTick) {
        StrugglePose.BodyPose pose = ModConfig.CLIENT.struggleAnimation.get()
                ? bodyPose(entity, partialTick)
                : StrugglePose.BodyPose.ZERO;
        // Preserve rescue, bows, consumables and other real use animations.
        if (entity.isUsingItem() || entity.isFallFlying() || entity.isPassenger() || entity.isSpectator()) {
            pose = StrugglePose.BodyPose.ZERO;
        }
        setModelPose(model, entity, pose);
    }

    static void setModelPose(HumanoidModel<?> model, LivingEntity entity, StrugglePose.Frame frame) {
        setModelPose(model, entity, fromLegacyFrame(frame));
    }

    static void setModelPose(HumanoidModel<?> model, LivingEntity entity, StrugglePose.BodyPose pose) {
        if (pose.weight() > 1.0e-4 && !PlayerAnimatorCompatibility.isAnimating(entity)) {
            POSES.put(model, new ModelPose(new WeakReference<>(entity), pose));
            if (pose.pulse() > 0.05 || pose.stage() == StrugglePose.Stage.WAIST
                    || pose.stage() == StrugglePose.Stage.CHEST
                    || pose.stage() == StrugglePose.Stage.SUBMERGED
                    || pose.stage() == StrugglePose.Stage.WEB) {
                model.rightArmPose = HumanoidModel.ArmPose.EMPTY;
                model.leftArmPose = HumanoidModel.ArmPose.EMPTY;
            }
            model.swimAmount = 0.0F; // Vanilla swim interpolation would overwrite the custom legs and arms.
        } else {
            POSES.remove(model);
        }
    }

    static void applyModelPose(HumanoidModel<?> model, StrugglePose.Frame frame) {
        applyModelPose(model, fromLegacyFrame(frame));
    }

    private static StrugglePose.BodyPose fromLegacyFrame(StrugglePose.Frame frame) {
        if (frame == null || frame.amplitude() <= 0.0) return StrugglePose.BodyPose.ZERO;
        double amp = frame.amplitude();
        return new StrugglePose.BodyPose(
                StrugglePose.Stage.SHALLOW, 1.0, amp,
                0, 0, 0,
                0, frame.bodyYaw(), 0, 0,
                frame.armPitch(), 0, -0.18 * amp,
                frame.armPitch(), 0, 0.18 * amp,
                frame.rightLeg(), 0,
                frame.leftLeg(), 0,
                frame.cameraPitch(), 0
        );
    }

    public static boolean applyRightArm(HumanoidModel<?> model, LivingEntity entity) {
        var pose = POSES.remove(model);
        if (pose == null || pose.entity().get() != entity
                || YsmCompatibility.replaces(entity, false)
                || PlayerAnimatorCompatibility.isAnimating(entity)) {
            return false;
        }
        applyModelPose(model, pose.pose());
        return true;
    }

    static void applyModelPose(HumanoidModel<?> model, StrugglePose.BodyPose pose) {
        float w = (float) CompatMath.clamp(pose.weight(), 0.0, 1.0);
        if (w <= 1.0e-4F) return;
        model.swimAmount = 0.0F;

        model.head.xRot += (float) pose.headPitch();
        model.head.yRot += (float) pose.headYaw();
        model.head.zRot += (float) pose.headRoll();

        model.body.xRot = lerp(model.body.xRot, (float) pose.bodyPitch(), w);
        model.body.yRot = lerp(model.body.yRot, (float) pose.bodyYaw(), w);
        model.body.zRot = lerp(model.body.zRot, (float) pose.bodyRoll(), w);

        model.rightArm.xRot = lerp(model.rightArm.xRot, (float) pose.rightArmPitch(), w);
        model.rightArm.yRot = lerp(model.rightArm.yRot, (float) pose.rightArmYaw(), w);
        model.rightArm.zRot = lerp(model.rightArm.zRot, (float) pose.rightArmRoll(), w);

        model.leftArm.xRot = lerp(model.leftArm.xRot, (float) pose.leftArmPitch(), w);
        model.leftArm.yRot = lerp(model.leftArm.yRot, (float) pose.leftArmYaw(), w);
        model.leftArm.zRot = lerp(model.leftArm.zRot, (float) pose.leftArmRoll(), w);

        model.rightLeg.xRot = lerp(model.rightLeg.xRot, (float) pose.rightLegPitch(), w);
        model.rightLeg.zRot = lerp(model.rightLeg.zRot, (float) pose.rightLegRoll(), w);
        model.leftLeg.xRot = lerp(model.leftLeg.xRot, (float) pose.leftLegPitch(), w);
        model.leftLeg.zRot = lerp(model.leftLeg.zRot, (float) pose.leftLegRoll(), w);

        model.hat.copyFrom(model.head);
        if (model instanceof PlayerModel<?> playerModel) {
            playerModel.jacket.copyFrom(playerModel.body);
            playerModel.rightSleeve.copyFrom(playerModel.rightArm);
            playerModel.leftSleeve.copyFrom(playerModel.leftArm);
            playerModel.rightPants.copyFrom(playerModel.rightLeg);
            playerModel.leftPants.copyFrom(playerModel.leftLeg);
        }
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    public static void hand(RenderHandEvent event) {
        var player = Minecraft.getInstance().player;
        if (player == null || !ModConfig.CLIENT.struggleAnimation.get() || player.isUsingItem() || player.isInvisible()) return;
        if (YsmCompatibility.replaces(player, true)) return;
        // Vanilla's two-handed map already submits both arms during the main-hand event.
        if (event.getHand() == InteractionHand.OFF_HAND && event.getItemStack().isEmpty()
                && player.getMainHandItem().getItem() instanceof MapItem) return;
        var poseState = bodyPose(player, event.getPartialTick());
        if (poseState.weight() <= 0.02) return;

        var arm = event.getHand() == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        boolean isRight = arm == HumanoidArm.RIGHT;
        double armPitch = isRight ? poseState.rightArmPitch() : poseState.leftArmPitch();
        double armRoll = isRight ? poseState.rightArmRoll() : poseState.leftArmRoll();
        double liftY = CompatMath.clamp(-armPitch * 0.045, -0.08, 0.14);
        double pullZ = -0.06 * poseState.pulse() - 0.02 * poseState.weight();
        float pitchDeg = (float) CompatMath.clamp(-armPitch * 7.5 - 6.0 * poseState.pulse(), -24.0, 20.0);
        float rollDeg = (float) CompatMath.clamp(armRoll * 16.0, -18.0, 18.0);

        if (!event.getItemStack().isEmpty()) {
            var heldPose = event.getPoseStack();
            heldPose.pushPose();
            try {
                heldPose.translate(0, liftY * 0.55 - 0.03 * poseState.pulse(), pullZ);
                heldPose.mulPose(Axis.XP.rotationDegrees(pitchDeg * 0.6F));
                heldPose.mulPose(Axis.ZP.rotationDegrees(rollDeg * 0.5F));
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
        float sign = isRight ? 1 : -1;
        var pose = event.getPoseStack();
        pose.pushPose();
        try {
            pose.translate(sign * 0.64, -0.6 - event.getEquipProgress() * 0.6 + liftY, -0.72 + pullZ);
            pose.mulPose(Axis.XP.rotationDegrees(pitchDeg));
            pose.mulPose(Axis.ZP.rotationDegrees(rollDeg));
            pose.mulPose(Axis.YP.rotationDegrees(sign * 45));
            pose.translate(-sign, 3.6, 3.5);
            pose.mulPose(Axis.ZP.rotationDegrees(sign * 120));
            pose.mulPose(Axis.XP.rotationDegrees(200));
            pose.mulPose(Axis.YP.rotationDegrees(-sign * 135));
            pose.translate(sign * 5.6, 0, 0);
            if (Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer) {
                if (isRight) {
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
        var poseState = bodyPose(minecraft.player, (float) event.getPartialTick());
        if (poseState.weight() <= 1.0e-4) return;
        event.setPitch(event.getPitch() + (float) poseState.cameraPitch());
        event.setRoll(event.getRoll() + (float) poseState.cameraRoll());
    }

    static void clear() {
        POSES.clear();
        BLENDS.clear();
    }

    private StruggleClient() {}
}
