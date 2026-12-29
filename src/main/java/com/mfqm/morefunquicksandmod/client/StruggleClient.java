package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.gameplay.AdhesionController;
import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import com.mfqm.morefunquicksandmod.gameplay.SinkingState;
import com.mojang.math.Axis;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EndermanModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.piglin.PiglinArmPose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.UseAnim;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;

/** Captures synchronized server actions for player/mob models, PlayerAnimator, YSM, first-person hands, and camera tilt. */
public final class StruggleClient {
    private record ModelPose(
            WeakReference<LivingEntity> entity,
            StrugglePose.BodyPose pose,
            double rightArmScale,
            double leftArmScale
    ) {}

    private record RawInputs(
            double forward,
            double strafe,
            double sprint,
            double jump,
            double crouch,
            double rescue,
            double flinch,
            double lookPitch
    ) {
        static final RawInputs ZERO = new RawInputs(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    }

    private static final class BlendState {
        double prevBlend;
        double blend;
        double prevMoveLean;
        double moveLean;
        double prevMoveForward;
        double moveForward;
        double prevMoveStrafe;
        double moveStrafe;
        double prevSprint;
        double sprint;
        double prevJumpStrain;
        double jumpStrain;
        double prevCrouch;
        double crouch;
        double prevRescue;
        double rescue;
        double prevHurtFlinch;
        double hurtFlinch;
        double prevLookPitch;
        double lookPitch;
        double prevGaitPhase;
        double gaitPhase;
        double prevMainUseFactor = 1.0;
        double mainUseFactor = 1.0;
        double prevOffUseFactor = 1.0;
        double offUseFactor = 1.0;
        StrugglePose.Stage lastActiveStage = StrugglePose.Stage.NONE;
        StrugglePose.MaterialFeel lastActiveFeel;
        long latchedStruggleTick = Long.MIN_VALUE;
        StrugglePose.Style latchedStyle = StrugglePose.Style.KNEE_YANK;
        long lastTickedGameTime = Long.MIN_VALUE;
    }

    private static final Map<HumanoidModel<?>, ModelPose> POSES = new WeakHashMap<>();
    private static final Map<HumanoidModel<?>, ModelPose> MOB_POSES = new WeakHashMap<>();
    private static final Map<HumanoidModel<?>, WeakReference<LivingEntity>> ACTIVE_MOB_MODELS = new WeakHashMap<>();
    private static final Map<Entity, BlendState> BLENDS = new WeakHashMap<>();
    private static final Map<HumanoidModel<?>, Boolean> DIRTY_MODELS = new WeakHashMap<>();

    public static StrugglePose.Frame snapshot(Entity entity, float partialTick) {
        if (entity == null || entity.level() == null) return StrugglePose.sample(-1, 0, 0);
        var state = QuicksandPhysics.state(entity);
        double elapsed = state.struggleAnimationTick == Long.MIN_VALUE ? -1 :
                (double) entity.level().getGameTime() - state.struggleAnimationTick + partialTick;
        return StrugglePose.sample(elapsed, state.depth, state.struggleSide);
    }

    /** Advances fixed-tick blend, lean, and first-person item-use smoothing once per client tick. */
    public static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        if (level == null) {
            clear();
            return;
        }
        long gameTime = level.getGameTime();
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living)) continue;
            if (!supportsProceduralPose(living)) {
                if (!BLENDS.isEmpty()) BLENDS.remove(living);
                continue;
            }
            var state = QuicksandPhysics.state(living);
            StrugglePose.Stage rawStage = classifyStage(living, state);
            boolean active = rawStage != StrugglePose.Stage.NONE;
            LocalPlayer local = living == minecraft.player && living instanceof LocalPlayer lp ? lp : null;
            boolean localUsing = local != null && local.isUsingItem();
            BlendState tracker = BLENDS.get(living);
            if (!active && tracker == null && !localUsing) {
                continue;
            }
            if (tracker == null) {
                tracker = new BlendState();
                BLENDS.put(living, tracker);
            }
            if (tracker.lastTickedGameTime == gameTime) {
                continue;
            }
            RawInputs raw = active ? sampleRawInputs(living, state, minecraft) : RawInputs.ZERO;

            tracker.prevBlend = tracker.blend;
            tracker.blend = StrugglePose.nextBlend(tracker.blend, active, 1.0);
            tracker.prevMoveForward = tracker.moveForward;
            tracker.moveForward = StrugglePose.nextSmooth(tracker.moveForward, raw.forward(), 1.0 / 4.0, 1.0);
            tracker.prevMoveStrafe = tracker.moveStrafe;
            tracker.moveStrafe = StrugglePose.nextSmooth(tracker.moveStrafe, raw.strafe(), 1.0 / 4.0, 1.0);
            tracker.prevSprint = tracker.sprint;
            tracker.sprint = CompatMath.clamp(StrugglePose.nextSmooth(tracker.sprint, raw.sprint(), 1.0 / 4.0, 1.0), 0.0, 1.0);
            tracker.prevJumpStrain = tracker.jumpStrain;
            tracker.jumpStrain = CompatMath.clamp(StrugglePose.nextSmooth(tracker.jumpStrain, raw.jump(), 1.0 / 3.0, 1.0), 0.0, 1.0);
            tracker.prevCrouch = tracker.crouch;
            tracker.crouch = CompatMath.clamp(StrugglePose.nextSmooth(tracker.crouch, raw.crouch(), 1.0 / 4.0, 1.0), 0.0, 1.0);
            tracker.prevRescue = tracker.rescue;
            tracker.rescue = CompatMath.clamp(StrugglePose.nextSmooth(tracker.rescue, raw.rescue(), 1.0 / 3.0, 1.0), 0.0, 1.0);
            tracker.prevHurtFlinch = tracker.hurtFlinch;
            double flinchRate = raw.flinch() > tracker.hurtFlinch ? (1.0 / 2.0) : (1.0 / 5.0);
            tracker.hurtFlinch = CompatMath.clamp(StrugglePose.nextSmooth(tracker.hurtFlinch, raw.flinch(), flinchRate, 1.0), 0.0, 1.0);
            tracker.prevLookPitch = tracker.lookPitch;
            tracker.lookPitch = StrugglePose.nextSmooth(tracker.lookPitch, raw.lookPitch(), 1.0 / 5.0, 1.0);

            double moveMag = Math.min(1.0, Math.hypot(tracker.moveForward, tracker.moveStrafe));
            tracker.prevMoveLean = tracker.moveLean;
            tracker.moveLean = moveMag;

            tracker.prevGaitPhase = tracker.gaitPhase;
            if (active && moveMag > 0.05) {
                double stamina = StrugglePose.staminaFactor(foodLevel(living, state));
                tracker.gaitPhase += StrugglePose.gaitStepRate(stamina, tracker.sprint, tracker.crouch);
                if (tracker.gaitPhase > 1.0e6) {
                    double wrap = Math.PI * 2.0 * Math.floor(tracker.gaitPhase / (Math.PI * 2.0));
                    tracker.gaitPhase -= wrap;
                    tracker.prevGaitPhase -= wrap;
                }
            }
            if (active) {
                tracker.lastActiveStage = rawStage;
                StrugglePose.MaterialFeel currentFeel = StrugglePose.feelOf(effectiveMaterial(state));
                tracker.lastActiveFeel = currentFeel;
                if (state != null
                        && state.struggleAnimationTick != Long.MIN_VALUE
                        && state.struggleAnimationTick != tracker.latchedStruggleTick) {
                    StrugglePose.ActionContext onsetCtx = onsetActionContext(raw, tracker);
                    double stamina = StrugglePose.staminaFactor(foodLevel(living, state));
                    double airRatio = CompatMath.clamp(state.air / 300.0, 0.0, 1.0);
                    tracker.latchedStruggleTick = state.struggleAnimationTick;
                    tracker.latchedStyle = StrugglePose.selectStyle(
                            rawStage, currentFeel, onsetCtx, stamina, airRatio, styleSequence(state));
                }
            } else if (tracker.blend <= 1.0e-4 && tracker.prevBlend <= 1.0e-4) {
                tracker.lastActiveStage = StrugglePose.Stage.NONE;
                tracker.lastActiveFeel = null;
                tracker.latchedStruggleTick = Long.MIN_VALUE;
                tracker.latchedStyle = StrugglePose.Style.KNEE_YANK;
            } else if (tracker.lastActiveStage != StrugglePose.Stage.NONE
                    && state != null
                    && state.struggleAnimationTick != Long.MIN_VALUE
                    && state.struggleAnimationTick != tracker.latchedStruggleTick) {
                // Latch a final rip-free struggle arriving during exit fade-out (e.g. sticky_board release)
                // so decaying movement channels never snap activeStyle mid-pull.
                StrugglePose.MaterialFeel fadeFeel = tracker.lastActiveFeel != null
                        ? tracker.lastActiveFeel
                        : StrugglePose.feelOf(effectiveMaterial(state));
                StrugglePose.ActionContext onsetCtx = onsetActionContext(RawInputs.ZERO, tracker);
                double stamina = StrugglePose.staminaFactor(foodLevel(living, state));
                double airRatio = CompatMath.clamp(state.air / 300.0, 0.0, 1.0);
                tracker.latchedStruggleTick = state.struggleAnimationTick;
                tracker.latchedStyle = StrugglePose.selectStyle(
                        tracker.lastActiveStage, fadeFeel, onsetCtx, stamina, airRatio, styleSequence(state));
            }
            if (local != null) {
                boolean usingMain = localUsing && local.getUsedItemHand() == InteractionHand.MAIN_HAND;
                boolean usingOff = localUsing && local.getUsedItemHand() == InteractionHand.OFF_HAND;
                tracker.prevMainUseFactor = tracker.mainUseFactor;
                tracker.mainUseFactor = StruggleFirstPerson.nextUseFactor(tracker.mainUseFactor, usingMain, 1.0);
                tracker.prevOffUseFactor = tracker.offUseFactor;
                tracker.offUseFactor = StruggleFirstPerson.nextUseFactor(tracker.offUseFactor, usingOff, 1.0);
            }
            tracker.lastTickedGameTime = gameTime;
        }
        BLENDS.entrySet().removeIf(entry -> {
            Entity entity = entry.getKey();
            BlendState tracker = entry.getValue();
            if (entity == null || entity.isRemoved() || entity.level() != level
                    || tracker.lastTickedGameTime != gameTime) {
                return true;
            }
            if (!(entity instanceof LivingEntity living) || !supportsProceduralPose(living)) {
                return true;
            }
            boolean active = classifyStage(living, QuicksandPhysics.state(living)) != StrugglePose.Stage.NONE;
            if (active) return false;
            return tracker.blend <= 1.0e-4 && tracker.prevBlend <= 1.0e-4
                    && tracker.mainUseFactor >= 0.999 && tracker.prevMainUseFactor >= 0.999
                    && tracker.offUseFactor >= 0.999 && tracker.prevOffUseFactor >= 0.999;
        });
    }

    /** Pure, read-only evaluation of the smoothly blended full-body trapped/struggle pose. */
    public static StrugglePose.BodyPose bodyPose(Entity entity, float partialTick) {
        return evaluatePose(entity, partialTick, true);
    }

    /**
     * Converts server's 1-based monotonic struggle counter (0 at rest, 1 on first accepted struggle)
     * into {@link StrugglePose#selectStyle}'s 0-based sequence index so the player's very first struggle
     * press always receives the primary signature choreography for its stage and direction.
     */
    private static int styleSequence(SinkingState state) {
        return state != null && state.struggleSide > 0 ? state.struggleSide - 1 : 0;
    }

    /**
     * Pure, read-only query of the entity's active struggle choreography ({@link StrugglePose.Style}).
     * Latched once per struggle impulse in {@link #tick()} so releasing a movement key mid-pull never
     * snaps the active choreography; also evaluates read-only if a struggle sync packet arrives on a
     * render frame before the next client tick.
     */
    public static StrugglePose.Style activeStyle(Entity entity) {
        if (entity == null) {
            return StrugglePose.Style.KNEE_YANK;
        }
        SinkingState state = QuicksandPhysics.state(entity);
        BlendState tracker = BLENDS.get(entity);
        if (tracker != null) {
            if (state != null && state.struggleAnimationTick != Long.MIN_VALUE) {
                if (state.struggleAnimationTick == tracker.latchedStruggleTick) {
                    return tracker.latchedStyle != null ? tracker.latchedStyle : StrugglePose.Style.KNEE_YANK;
                }
                StrugglePose.Stage rawStage = classifyStage(entity, state);
                StrugglePose.Stage stage = rawStage != StrugglePose.Stage.NONE ? rawStage : tracker.lastActiveStage;
                if (stage == null || stage == StrugglePose.Stage.NONE) {
                    return tracker.latchedStyle != null ? tracker.latchedStyle : StrugglePose.Style.KNEE_YANK;
                }
                StrugglePose.MaterialFeel feel = rawStage != StrugglePose.Stage.NONE
                        ? StrugglePose.feelOf(effectiveMaterial(state))
                        : (tracker.lastActiveFeel != null
                                ? tracker.lastActiveFeel
                                : StrugglePose.feelOf(effectiveMaterial(state)));
                RawInputs raw = rawStage != StrugglePose.Stage.NONE
                        ? sampleRawInputs(entity, state, Minecraft.getInstance())
                        : RawInputs.ZERO;
                StrugglePose.ActionContext onsetCtx = onsetActionContext(raw, tracker);
                double stamina = StrugglePose.staminaFactor(foodLevel(entity, state));
                double airRatio = CompatMath.clamp(state.air / 300.0, 0.0, 1.0);
                return StrugglePose.selectStyle(stage, feel, onsetCtx, stamina, airRatio, styleSequence(state));
            }
            return tracker.latchedStyle != null ? tracker.latchedStyle : StrugglePose.Style.KNEE_YANK;
        }
        if (!entity.isAddedToWorld()) {
            // Preserve StruggleVisualChecks standing-vs-crouching exact leg-translation parity on synthetic actors.
            if (state == null || state.struggleSide <= 1) {
                return StrugglePose.Style.KNEE_YANK;
            }
            StrugglePose.Stage stage = classifyStage(entity, state);
            if (stage == StrugglePose.Stage.NONE) {
                return StrugglePose.Style.KNEE_YANK;
            }
            StrugglePose.MaterialFeel feel = StrugglePose.feelOf(effectiveMaterial(state));
            StrugglePose.ActionContext ctx = actionContext(entity, 0.0F);
            double stamina = StrugglePose.staminaFactor(foodLevel(entity, state));
            double airRatio = CompatMath.clamp(state.air / 300.0, 0.0, 1.0);
            return StrugglePose.selectStyle(stage, feel, ctx, stamina, airRatio, styleSequence(state));
        }
        if (state != null && state.struggleAnimationTick != Long.MIN_VALUE) {
            StrugglePose.Stage stage = classifyStage(entity, state);
            if (stage != StrugglePose.Stage.NONE) {
                StrugglePose.MaterialFeel feel = StrugglePose.feelOf(effectiveMaterial(state));
                RawInputs raw = sampleRawInputs(entity, state, Minecraft.getInstance());
                StrugglePose.ActionContext onsetCtx = onsetActionContext(raw, null);
                double stamina = StrugglePose.staminaFactor(foodLevel(entity, state));
                double airRatio = CompatMath.clamp(state.air / 300.0, 0.0, 1.0);
                return StrugglePose.selectStyle(stage, feel, onsetCtx, stamina, airRatio, styleSequence(state));
            }
        }
        return StrugglePose.Style.KNEE_YANK;
    }

    /**
     * Pure, read-only query of the entity's active living trapped-idle vignette ({@link StrugglePose.IdleAct}).
     * Returns {@link StrugglePose.IdleAct#SCAN_FOR_HELP} when {@code entity == null}, off-world/synthetic
     * ({@code !entity.isAddedToWorld()}), hard-excluded, or not actively trapped so off-world synthetic
     * visual checks remain untouched.
     */
    public static StrugglePose.IdleAct activeIdleAct(Entity entity, float partialTick) {
        if (entity == null || !entity.isAddedToWorld() || entity.level() == null) {
            return StrugglePose.IdleAct.SCAN_FOR_HELP;
        }
        if (entity instanceof LivingEntity living && isHardExcluded(living)) {
            return StrugglePose.IdleAct.SCAN_FOR_HELP;
        }
        SinkingState state = QuicksandPhysics.state(entity);
        StrugglePose.Stage rawStage = classifyStage(entity, state);
        BlendState tracker = BLENDS.get(entity);
        StrugglePose.Stage stage = rawStage != StrugglePose.Stage.NONE
                ? rawStage
                : (tracker != null ? tracker.lastActiveStage : StrugglePose.Stage.NONE);
        if (stage == null || stage == StrugglePose.Stage.NONE) {
            return StrugglePose.IdleAct.SCAN_FOR_HELP;
        }
        StrugglePose.MaterialFeel feel = rawStage != StrugglePose.Stage.NONE
                ? StrugglePose.feelOf(effectiveMaterial(state))
                : (tracker != null && tracker.lastActiveFeel != null
                        ? tracker.lastActiveFeel
                        : StrugglePose.feelOf(effectiveMaterial(state)));
        double pt = Double.isFinite(partialTick) ? CompatMath.clamp(partialTick, 0.0, 1.0) : 0.0;
        double ageTicks = entity.tickCount + pt;
        double stamina = StrugglePose.staminaFactor(foodLevel(entity, state));
        double airRatio = state != null ? CompatMath.clamp(state.air / 300.0, 0.0, 1.0) : 1.0;
        return StrugglePose.selectIdleAct(stage, feel, ageTicks, stamina, airRatio);
    }

    /**
     * Pure, read-only query of the entity's living trapped-idle vignette strength in {@code [0, 1]},
     * combining the C1 vignette envelope with directional movement attenuation.
     * Returns {@code 0.0} when {@code entity == null}, off-world/synthetic ({@code !entity.isAddedToWorld()}),
     * hard-excluded, or not actively trapped so off-world synthetic visual checks remain untouched.
     */
    public static double idleActStrength(Entity entity, float partialTick) {
        if (entity == null || !entity.isAddedToWorld() || entity.level() == null) {
            return 0.0;
        }
        if (entity instanceof LivingEntity living && isHardExcluded(living)) {
            return 0.0;
        }
        SinkingState state = QuicksandPhysics.state(entity);
        StrugglePose.Stage rawStage = classifyStage(entity, state);
        BlendState tracker = BLENDS.get(entity);
        StrugglePose.Stage stage = rawStage != StrugglePose.Stage.NONE
                ? rawStage
                : (tracker != null ? tracker.lastActiveStage : StrugglePose.Stage.NONE);
        if (stage == null || stage == StrugglePose.Stage.NONE) {
            return 0.0;
        }
        double pt = Double.isFinite(partialTick) ? CompatMath.clamp(partialTick, 0.0, 1.0) : 0.0;
        double ageTicks = entity.tickCount + pt;
        double env = StrugglePose.idleActEnvelope(ageTicks);
        if (env <= 1.0e-5) {
            return 0.0;
        }
        StrugglePose.ActionContext action = actionContext(entity, partialTick);
        double moveAtten = 1.0 - 0.65 * action.moveMagnitude();
        return CompatMath.clamp(env * moveAtten, 0.0, 1.0);
    }

    /**
     * Pure, read-only snapshot of the entity's smoothed multi-directional movement, posture, rescue,
     * damage flinch, look pitch, live per-arm swing weights, and continuous sticky-trudge gait phase.
     */
    public static StrugglePose.ActionContext actionContext(Entity entity, float partialTick) {
        if (entity == null) {
            return StrugglePose.ActionContext.NEUTRAL;
        }
        float fpt = Float.isFinite(partialTick) ? CompatMath.clamp(partialTick, 0.0F, 1.0F) : 0.0F;
        double pt = fpt;

        double swingRight = 0.0;
        double swingLeft = 0.0;
        if (entity instanceof LivingEntity living) {
            float swing = living.getAttackAnim(fpt);
            if (swing > 0.001F && swing < 0.999F) {
                double swingWeight = CompatMath.clamp(Math.sin(Math.PI * swing), 0.0, 1.0);
                InteractionHand swingHand = living.swingingArm != null ? living.swingingArm : InteractionHand.MAIN_HAND;
                if (isHandOnArm(living, swingHand, true)) {
                    swingRight = swingWeight;
                } else {
                    swingLeft = swingWeight;
                }
            }
        }

        BlendState tracker = BLENDS.get(entity);
        if (tracker != null) {
            return new StrugglePose.ActionContext(
                    Mth.lerp(pt, tracker.prevMoveForward, tracker.moveForward),
                    Mth.lerp(pt, tracker.prevMoveStrafe, tracker.moveStrafe),
                    Mth.lerp(pt, tracker.prevSprint, tracker.sprint),
                    Mth.lerp(pt, tracker.prevJumpStrain, tracker.jumpStrain),
                    Mth.lerp(pt, tracker.prevCrouch, tracker.crouch),
                    Mth.lerp(pt, tracker.prevRescue, tracker.rescue),
                    Mth.lerp(pt, tracker.prevHurtFlinch, tracker.hurtFlinch),
                    Mth.lerp(pt, tracker.prevLookPitch, tracker.lookPitch),
                    swingRight,
                    swingLeft,
                    Mth.lerp(pt, tracker.prevGaitPhase, tracker.gaitPhase)
            );
        }

        if (!entity.isAddedToWorld()) {
            SinkingState state = QuicksandPhysics.state(entity);
            double rawFwd = 0.0;
            double rawStrafe = 0.0;
            double rawSprint = 0.0;
            double rawJump = 0.0;
            double rawCrouch = 0.0;
            double rawRescue = 0.0;
            if (state != null) {
                rawStrafe = CompatMath.clamp(state.moveStrafeInput, -1, 1);
                if (state.moveForwardInput != 0) {
                    rawFwd = CompatMath.clamp(state.moveForwardInput, -1, 1);
                } else if (rawStrafe == 0.0 && (state.movingInput
                        || (!(entity instanceof Player) && entity instanceof LivingEntity living && living.walkAnimation.speed() > 0.05F))) {
                    rawFwd = 1.0;
                }
                rawJump = state.jumpInput ? 1.0 : 0.0;
                rawCrouch = state.sneakInput ? 1.0 : 0.0;
                rawSprint = rawCrouch == 0.0 && !entity.isCrouching()
                        && !(entity instanceof LivingEntity living && living.isUsingItem())
                        && (state.sprintInput || entity.isSprinting())
                        && (rawFwd != 0.0 || rawStrafe != 0.0) ? 1.0 : 0.0;
                rawRescue = state.rescueTicks > 0 ? 1.0 : 0.0;
            }
            double rawFlinch = entity instanceof LivingEntity living && living.hurtTime > 0
                    ? CompatMath.clamp(living.hurtTime / 10.0, 0.0, 1.0)
                    : 0.0;
            double rawLookPitch = CompatMath.clamp(entity.getXRot() / 90.0, -1.0, 1.0);
            return new StrugglePose.ActionContext(
                    rawFwd, rawStrafe, rawSprint, rawJump, rawCrouch, rawRescue, rawFlinch, rawLookPitch,
                    swingRight, swingLeft, Double.NaN
            );
        }

        if (swingRight > 0.0 || swingLeft > 0.0) {
            return new StrugglePose.ActionContext(
                    0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, swingRight, swingLeft, Double.NaN
            );
        }
        return StrugglePose.ActionContext.NEUTRAL;
    }

    /**
     * Returns the procedural struggle pose blend scale in {@code [0, 1]} for one arm:
     * {@code 1.0} applies full procedural struggle pose; {@code 0.0} yields cleanly to vanilla item use
     * (both arms for two-handed items, used arm only for single-handed items) or smoothly yields along a
     * sine bell during an active swing on that arm.
     */
    public static double armPreserveScale(LivingEntity entity, boolean rightArm, float partialTick) {
        if (entity == null) {
            return 1.0;
        }
        if (isChargedCrossbow(entity.getMainHandItem()) || isChargedCrossbow(entity.getOffhandItem())) {
            return 0.0;
        }
        double scale = 1.0;
        if (entity.isUsingItem()) {
            ItemStack useItem = entity.getUseItem();
            UseAnim anim = useItem.isEmpty() ? UseAnim.NONE : useItem.getUseAnimation();
            boolean twoHanded = anim == UseAnim.BOW
                    || anim == UseAnim.CROSSBOW
                    || anim == UseAnim.SPEAR
                    || anim == UseAnim.SPYGLASS
                    || anim == UseAnim.TOOT_HORN
                    || anim == UseAnim.BLOCK
                    || useItem.getItem() instanceof ShieldItem;
            if (twoHanded) {
                return 0.0;
            }
            if (isHandOnArm(entity, entity.getUsedItemHand(), rightArm)) {
                return 0.0;
            }
        }
        float pt = Float.isFinite(partialTick) ? CompatMath.clamp(partialTick, 0.0F, 1.0F) : 0.0F;
        float swing = entity.getAttackAnim(pt);
        if (swing > 0.001F && swing < 0.999F) {
            InteractionHand swingHand = entity.swingingArm != null ? entity.swingingArm : InteractionHand.MAIN_HAND;
            if (isHandOnArm(entity, swingHand, rightArm)) {
                double swingWeight = CompatMath.clamp(Math.sin(Math.PI * swing), 0.0, 1.0);
                scale *= CompatMath.clamp(1.0 - swingWeight, 0.0, 1.0);
            }
        }
        return CompatMath.clamp(scale, 0.0, 1.0);
    }

    private static StrugglePose.BodyPose evaluatePose(Entity entity, float partialTick, boolean requireAnimationConfig) {
        if (entity == null || entity.level() == null) {
            return StrugglePose.BodyPose.ZERO;
        }
        if (requireAnimationConfig && !animationEnabled()) {
            return StrugglePose.BodyPose.ZERO;
        }
        if (entity instanceof LivingEntity living && isHardExcluded(living)) {
            return StrugglePose.BodyPose.ZERO;
        }
        var state = QuicksandPhysics.state(entity);
        StrugglePose.Stage rawStage = classifyStage(entity, state);
        BlendState tracker = BLENDS.get(entity);
        if (tracker == null && rawStage == StrugglePose.Stage.NONE) {
            return StrugglePose.BodyPose.ZERO;
        }

        double pt = Double.isFinite(partialTick) ? CompatMath.clamp(partialTick, 0.0, 1.0) : 0.0;
        double w;
        StrugglePose.Stage stage;
        if (tracker != null) {
            w = Mth.lerp(pt, tracker.prevBlend, tracker.blend);
            stage = rawStage != StrugglePose.Stage.NONE ? rawStage : tracker.lastActiveStage;
        } else {
            if (!entity.isAddedToWorld()) {
                // Synthetic/off-world entities (e.g., visual checks) evaluate directly without waiting for tick().
                w = 1.0;
                stage = rawStage;
            } else {
                // Real world entity on its first render frame before tick(): wait for tick() to ease in from 0.
                return StrugglePose.BodyPose.ZERO;
            }
        }
        if (w <= 1.0e-4 || stage == null || stage == StrugglePose.Stage.NONE) {
            return StrugglePose.BodyPose.ZERO;
        }

        double stamina = StrugglePose.staminaFactor(foodLevel(entity, state));
        double airRatio = CompatMath.clamp(state.air / 300.0, 0.0, 1.0);
        StrugglePose.MaterialFeel feel = rawStage != StrugglePose.Stage.NONE
                ? StrugglePose.feelOf(effectiveMaterial(state))
                : (tracker != null && tracker.lastActiveFeel != null
                        ? tracker.lastActiveFeel
                        : StrugglePose.feelOf(effectiveMaterial(state)));
        double rawHeight = entity.getBbHeight();
        double h = Double.isFinite(rawHeight) ? CompatMath.clamp(rawHeight, 0.5, 3.0) : 1.8;
        double effectiveDepth = Double.isFinite(state.depth) ? Math.max(0.0, state.depth) * (1.8 / h) : 0.0;
        double now = (double) entity.level().getGameTime() + pt;
        double elapsed = state.struggleAnimationTick == Long.MIN_VALUE ? -1.0 : now - state.struggleAnimationTick;
        double ageTicks = entity.tickCount + pt;
        StrugglePose.ActionContext action = actionContext(entity, partialTick);
        StrugglePose.Style style = activeStyle(entity);
        return StrugglePose.evaluate(
                stage, feel, ageTicks, elapsed, state.struggleSide, effectiveDepth, stamina, action, airRatio, w, style);
    }

    public static boolean supportsMobPose(LivingEntity entity) {
        if (!(entity instanceof Mob)
                || entity instanceof ArmorStand
                || entity instanceof EnderMan
                || entity.getBbHeight() > 3.0F
                || isHardExcluded(entity)) {
            return false;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) return false;
        var dispatcher = minecraft.getEntityRenderDispatcher();
        if (dispatcher == null) return false;
        var renderer = dispatcher.getRenderer(entity);
        return renderer instanceof LivingEntityRenderer<?, ?> livingRenderer
                && livingRenderer.getModel() instanceof HumanoidModel<?>
                && !(livingRenderer.getModel() instanceof EndermanModel<?>);
    }

    public static boolean supportsProceduralPose(LivingEntity entity) {
        return (entity instanceof Player && !isHardExcluded(entity)) || supportsMobPose(entity);
    }

    public static void capture(LivingEntity entity, HumanoidModel<?> model, float partialTick) {
        if (model == null) return;
        MOB_POSES.remove(model);
        ACTIVE_MOB_MODELS.remove(model);
        if (entity == null || !animationEnabled() || isHardExcluded(entity)) {
            POSES.remove(model);
            return;
        }
        StrugglePose.BodyPose pose = bodyPose(entity, partialTick);
        double rightScale = armPreserveScale(entity, true, partialTick);
        double leftScale = armPreserveScale(entity, false, partialTick);
        setModelPose(model, entity, pose, rightScale, leftScale);
    }

    public static void captureMob(LivingEntity entity, HumanoidModel<?> model, float partialTick) {
        if (model == null) return;
        POSES.remove(model);
        if (model instanceof EndermanModel<?> || !supportsMobPose(entity) || !animationEnabled()) {
            MOB_POSES.remove(model);
            ACTIVE_MOB_MODELS.remove(model);
            return;
        }
        StrugglePose.BodyPose pose = bodyPose(entity, partialTick);
        if (pose.weight() <= 1.0e-4) {
            MOB_POSES.remove(model);
            ACTIVE_MOB_MODELS.remove(model);
            return;
        }
        boolean ranged = isAimingRanged(entity, model);
        double rightScale = ranged ? 0.0 : armPreserveScale(entity, true, partialTick);
        double leftScale = ranged ? 0.0 : armPreserveScale(entity, false, partialTick);
        MOB_POSES.put(model, new ModelPose(new WeakReference<>(entity), pose, rightScale, leftScale));
        boolean aggressiveArmed = entity instanceof Mob mob && mob.isAggressive() && !mob.getMainHandItem().isEmpty();
        if (!aggressiveArmed && shouldClearArmPoses(pose)) {
            if (rightScale > 0.99) {
                model.rightArmPose = HumanoidModel.ArmPose.EMPTY;
            }
            if (leftScale > 0.99) {
                model.leftArmPose = HumanoidModel.ArmPose.EMPTY;
            }
        }
        model.swimAmount = 0.0F;
    }

    public static void clearModelPose(HumanoidModel<?> model) {
        if (model != null) {
            POSES.remove(model);
            MOB_POSES.remove(model);
            ACTIVE_MOB_MODELS.remove(model);
        }
    }

    public static void beforeSetupAnim(HumanoidModel<?> model, LivingEntity entity) {
        if (model == null) return;
        resetDirtyModel(model);
        if (entity == null) return;
        ModelPose playerPose = POSES.get(model);
        if (playerPose != null && playerPose.entity().get() == entity
                && !YsmCompatibility.replaces(entity, false)
                && !PlayerAnimatorCompatibility.isAnimating(entity)) {
            model.swimAmount = 0.0F;
            return;
        }
        ModelPose mobPose = MOB_POSES.get(model);
        if (mobPose != null && mobPose.entity().get() == entity && supportsMobPose(entity)) {
            model.swimAmount = 0.0F;
        }
    }

    public static void resetDirtyModel(HumanoidModel<?> model) {
        if (model == null || DIRTY_MODELS.remove(model) == null) return;
        zeroDirtyAxes(model);
    }

    private static void zeroDirtyAxes(HumanoidModel<?> model) {
        if (model == null) return;
        model.head.zRot = 0.0F;
        model.hat.zRot = 0.0F;
        model.body.zRot = 0.0F;
        if (model instanceof PlayerModel<?> playerModel) {
            playerModel.jacket.zRot = 0.0F;
        }
    }

    static void setModelPose(HumanoidModel<?> model, LivingEntity entity, StrugglePose.Frame frame) {
        setModelPose(model, entity, fromLegacyFrame(frame), 1.0, 1.0);
    }

    static void setModelPose(HumanoidModel<?> model, LivingEntity entity, StrugglePose.BodyPose pose) {
        setModelPose(model, entity, pose, 1.0, 1.0);
    }

    static void setModelPose(
            HumanoidModel<?> model,
            LivingEntity entity,
            StrugglePose.BodyPose pose,
            double rightArmScale,
            double leftArmScale
    ) {
        if (model == null) return;
        MOB_POSES.remove(model);
        if (pose != null && pose.weight() > 1.0e-4 && !PlayerAnimatorCompatibility.isAnimating(entity)) {
            double safeRight = Double.isFinite(rightArmScale) ? CompatMath.clamp(rightArmScale, 0.0, 1.0) : 1.0;
            double safeLeft = Double.isFinite(leftArmScale) ? CompatMath.clamp(leftArmScale, 0.0, 1.0) : 1.0;
            POSES.put(model, new ModelPose(new WeakReference<>(entity), pose, safeRight, safeLeft));
            boolean aggressiveArmed = entity instanceof Mob mob && mob.isAggressive() && !mob.getMainHandItem().isEmpty();
            if (!aggressiveArmed && shouldClearArmPoses(pose)) {
                if (safeRight > 0.99) {
                    model.rightArmPose = HumanoidModel.ArmPose.EMPTY;
                }
                if (safeLeft > 0.99) {
                    model.leftArmPose = HumanoidModel.ArmPose.EMPTY;
                }
            }
            model.swimAmount = 0.0F; // Vanilla swim interpolation would overwrite the custom legs and arms.
        } else {
            POSES.remove(model);
        }
    }

    static void applyModelPose(HumanoidModel<?> model, StrugglePose.Frame frame) {
        applyModelPose(model, fromLegacyFrame(frame), false, 1.0, 1.0);
    }

    static void applyModelPose(HumanoidModel<?> model, StrugglePose.BodyPose pose) {
        applyModelPose(model, pose, false, 1.0, 1.0);
    }

    static void applyModelPose(HumanoidModel<?> model, StrugglePose.BodyPose pose, boolean firstPersonCamera) {
        applyModelPose(model, pose, firstPersonCamera, 1.0, 1.0);
    }

    private static StrugglePose.BodyPose fromLegacyFrame(StrugglePose.Frame frame) {
        if (frame == null || frame.amplitude() <= 0.0) return StrugglePose.BodyPose.ZERO;
        double amp = frame.amplitude();
        return new StrugglePose.BodyPose(
                StrugglePose.Stage.SHALLOW, 1.0, amp,
                0, 0, 0,
                0, frame.bodyYaw(), 0, 0,
                frame.armPitch(), 0, 0.18 * amp,
                frame.armPitch(), 0, -0.18 * amp,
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
        boolean ranged = isAimingRanged(entity, model);
        double rightScale = ranged ? 0.0 : pose.rightArmScale();
        double leftScale = ranged ? 0.0 : pose.leftArmScale();
        applyModelPose(model, pose.pose(), FirstPersonCompatibility.camera(entity), rightScale, leftScale);
        return true;
    }

    public static boolean applyMobPose(HumanoidModel<?> model, LivingEntity entity) {
        if (model == null) return false;
        var pose = MOB_POSES.remove(model);
        if (pose == null || pose.entity().get() != entity || !supportsMobPose(entity)) {
            ACTIVE_MOB_MODELS.remove(model);
            return false;
        }
        if (pose.pose() == null || pose.pose().weight() <= 1.0e-4) {
            ACTIVE_MOB_MODELS.remove(model);
            return false;
        }
        boolean ranged = isAimingRanged(entity, model);
        double rightScale = ranged ? 0.0 : pose.rightArmScale();
        double leftScale = ranged ? 0.0 : pose.leftArmScale();
        applyModelPose(model, pose.pose(), false, rightScale, leftScale);
        ACTIVE_MOB_MODELS.put(model, new WeakReference<>(entity));
        return true;
    }

    public static void syncMobOuterLayer(EntityModel<?> parentModel, EntityModel<?> layerModel, LivingEntity entity) {
        if (!(parentModel instanceof HumanoidModel<?> parent)
                || !(layerModel instanceof HumanoidModel<?> layer)
                || entity == null) {
            return;
        }
        WeakReference<LivingEntity> activeEntity = ACTIVE_MOB_MODELS.get(parent);
        if (activeEntity == null || activeEntity.get() != entity) {
            return;
        }
        layer.leftArmPose = parent.leftArmPose;
        layer.rightArmPose = parent.rightArmPose;
        layer.crouching = parent.crouching;
        layer.swimAmount = 0.0F;
        layer.head.copyFrom(parent.head);
        layer.hat.copyFrom(parent.hat);
        layer.body.copyFrom(parent.body);
        layer.rightArm.copyFrom(parent.rightArm);
        layer.leftArm.copyFrom(parent.leftArm);
        layer.rightLeg.copyFrom(parent.rightLeg);
        layer.leftLeg.copyFrom(parent.leftLeg);
        if (parent instanceof PlayerModel<?> parentPlayer && layer instanceof PlayerModel<?> layerPlayer) {
            layerPlayer.jacket.copyFrom(parentPlayer.jacket);
            layerPlayer.rightSleeve.copyFrom(parentPlayer.rightSleeve);
            layerPlayer.leftSleeve.copyFrom(parentPlayer.leftSleeve);
            layerPlayer.rightPants.copyFrom(parentPlayer.rightPants);
            layerPlayer.leftPants.copyFrom(parentPlayer.leftPants);
        }
        DIRTY_MODELS.put(layer, Boolean.TRUE);
    }

    private static void applyModelPose(
            HumanoidModel<?> model,
            StrugglePose.BodyPose pose,
            boolean firstPersonCamera,
            double rightArmScale,
            double leftArmScale
    ) {
        if (model == null || pose == null) return;
        float w = (float) CompatMath.clamp(pose.weight(), 0.0, 1.0);
        if (w <= 1.0e-4F) return;

        DIRTY_MODELS.put(model, Boolean.TRUE);
        model.swimAmount = 0.0F;

        // Head offsets are additive and already pre-scaled by weight in StrugglePose.BodyPose.
        model.head.xRot += (float) pose.headPitch();
        model.head.yRot += (float) pose.headYaw();
        model.head.zRot += (float) pose.headRoll();

        // Preserve vanilla crouching forward lean instead of pulling crouched torso upright,
        // while clamping pitch so Shift + W cannot over-pitch the torso past the crouched hips.
        model.body.xRot = model.crouching
                ? Mth.clamp(model.body.xRot + (float) (pose.bodyPitch() * 0.45), -0.35F, 0.68F)
                : blendWeighted(model.body.xRot, pose.bodyPitch(), w);
        model.body.yRot = blendWeighted(model.body.yRot, pose.bodyYaw(), w);
        model.body.zRot = blendWeighted(model.body.zRot, pose.bodyRoll(), w);

        // Keep vanilla HumanoidModel shoulder pivots attached to the twisted torso (vanilla arms are not children of body).
        float rShoulderRadius = (float) Math.hypot(model.rightArm.x, model.rightArm.z);
        float lShoulderRadius = (float) Math.hypot(model.leftArm.x, model.leftArm.z);
        float rRad = Float.isFinite(rShoulderRadius) && rShoulderRadius > 0.1F ? rShoulderRadius : 5.0F;
        float lRad = Float.isFinite(lShoulderRadius) && lShoulderRadius > 0.1F ? lShoulderRadius : 5.0F;
        float sinBody = Mth.sin(model.body.yRot);
        float cosBody = Mth.cos(model.body.yRot);
        model.rightArm.z = sinBody * rRad;
        model.rightArm.x = -cosBody * rRad;
        model.leftArm.z = -sinBody * lRad;
        model.leftArm.x = cosBody * lRad;

        double rs = Double.isFinite(rightArmScale) ? CompatMath.clamp(rightArmScale, 0.0, 1.0) : 1.0;
        float rightW = (float) (w * rs);
        if (rightW > 1.0e-4F) {
            model.rightArm.xRot = blendWeighted(model.rightArm.xRot, pose.rightArmPitch() * rs, rightW);
            model.rightArm.yRot = blendWeighted(model.rightArm.yRot, pose.rightArmYaw() * rs, rightW);
            model.rightArm.zRot = blendWeighted(model.rightArm.zRot, pose.rightArmRoll() * rs, rightW);
        }

        double ls = Double.isFinite(leftArmScale) ? CompatMath.clamp(leftArmScale, 0.0, 1.0) : 1.0;
        float leftW = (float) (w * ls);
        if (leftW > 1.0e-4F) {
            model.leftArm.xRot = blendWeighted(model.leftArm.xRot, pose.leftArmPitch() * ls, leftW);
            model.leftArm.yRot = blendWeighted(model.leftArm.yRot, pose.leftArmYaw() * ls, leftW);
            model.leftArm.zRot = blendWeighted(model.leftArm.zRot, pose.leftArmRoll() * ls, leftW);
        }

        model.rightLeg.xRot = blendWeighted(model.rightLeg.xRot, pose.rightLegPitch(), w);
        model.rightLeg.zRot = blendWeighted(model.rightLeg.zRot, pose.rightLegRoll(), w);
        model.leftLeg.xRot = blendWeighted(model.leftLeg.xRot, pose.leftLegPitch(), w);
        model.leftLeg.zRot = blendWeighted(model.leftLeg.zRot, pose.leftLegRoll(), w);

        // Vertical upward leg lift on 1-bone vanilla legs (ModelPart -Y is upward), avoiding straight-leg forward kicks.
        double rightLiftPx = Double.isFinite(pose.rightLegLift()) ? CompatMath.clamp(pose.rightLegLift() * 3.2, 0.0, 3.2) : 0.0;
        double leftLiftPx = Double.isFinite(pose.leftLegLift()) ? CompatMath.clamp(pose.leftLegLift() * 3.2, 0.0, 3.2) : 0.0;
        if (rightLiftPx > 1.0e-5) {
            model.rightLeg.y -= (float) rightLiftPx;
        }
        if (leftLiftPx > 1.0e-5) {
            model.leftLeg.y -= (float) leftLiftPx;
        }

        // Capped upper-body bob: ModelPart +Y is downward, while world bodyBobY > 0 is upward.
        // Upper-body bob never displaces legs; only explicit legLift raises the actively pulling leg.
        double rawBob = Double.isFinite(pose.bodyBobY()) ? pose.bodyBobY() * 14.0 : 0.0;
        double bobPx = CompatMath.clamp(rawBob, -0.45, 0.60);
        if (firstPersonCamera) {
            bobPx *= 0.5;
        }
        if (Math.abs(bobPx) > 1.0e-5) {
            float offset = (float) bobPx;
            model.head.y -= offset;
            model.body.y -= offset;
            model.rightArm.y -= offset;
            model.leftArm.y -= offset;
        }

        model.hat.copyFrom(model.head);
        if (model instanceof PlayerModel<?> playerModel) {
            playerModel.jacket.copyFrom(playerModel.body);
            playerModel.rightSleeve.copyFrom(playerModel.rightArm);
            playerModel.leftSleeve.copyFrom(playerModel.leftArm);
            playerModel.rightPants.copyFrom(playerModel.rightLeg);
            playerModel.leftPants.copyFrom(playerModel.leftLeg);
        }
    }

    /** Linear blend for BodyPose fields that are already pre-scaled by {@code w} (avoids {@code w^2} sag). */
    private static float blendWeighted(float vanilla, double weightedTarget, float w) {
        return vanilla * (1.0F - w) + (float) weightedTarget;
    }

    public static void hand(RenderHandEvent event) {
        var player = Minecraft.getInstance().player;
        if (player == null || !animationEnabled() || player.isInvisible() || player.isScoping()
                || isHardExcluded(player)) {
            return;
        }
        if (YsmCompatibility.replaces(player, true)) return;
        ItemStack stack = event.getItemStack();
        if (event.getHand() == InteractionHand.OFF_HAND && stack.isEmpty()) return;

        double pt = Double.isFinite(event.getPartialTick()) ? CompatMath.clamp(event.getPartialTick(), 0.0, 1.0) : 0.0;
        BlendState tracker = BLENDS.get(player);
        double useFactor;
        if (tracker != null) {
            double mainUse = Mth.lerp(pt, tracker.prevMainUseFactor, tracker.mainUseFactor);
            double offUse = Mth.lerp(pt, tracker.prevOffUseFactor, tracker.offUseFactor);
            double thisUse = event.getHand() == InteractionHand.MAIN_HAND ? mainUse : offUse;
            double otherUse = event.getHand() == InteractionHand.MAIN_HAND ? offUse : mainUse;
            useFactor = thisUse * (0.35 + 0.65 * otherUse);
        } else {
            useFactor = player.isUsingItem()
                    ? (player.getUsedItemHand() == event.getHand() ? 0.0 : 0.35)
                    : 1.0;
        }
        if (useFactor <= 0.01) return;

        var poseState = bodyPose(player, event.getPartialTick());
        if (poseState.weight() <= 0.02) return;

        var arm = event.getHand() == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        boolean isRight = arm == HumanoidArm.RIGHT;
        boolean heldItem = !stack.isEmpty();
        boolean twoHandedCentered = (stack.getItem() instanceof MapItem && player.getOffhandItem().isEmpty())
                || (event.getHand() == InteractionHand.MAIN_HAND
                        && stack.getItem() instanceof CrossbowItem
                        && CrossbowItem.isCharged(stack));
        boolean shield = stack.getItem() instanceof ShieldItem || stack.getUseAnimation() == UseAnim.BLOCK;

        var action = actionContext(player, event.getPartialTick());
        var style = activeStyle(player);
        var idleAct = activeIdleAct(player, event.getPartialTick());
        double idleStrength = idleActStrength(player, event.getPartialTick());
        var transform = StruggleFirstPerson.computeHand(
                poseState, isRight, heldItem, twoHandedCentered, shield, useFactor, action, style, idleAct, idleStrength);
        if (transform == null || transform.equals(StruggleFirstPerson.HandTransform.ZERO) || transform.isZero()) {
            return;
        }

        var pose = event.getPoseStack();
        pose.pushPose();
        try {
            pose.translate(transform.shiftX(), transform.liftY(), transform.pullZ());
            pose.mulPose(Axis.XP.rotationDegrees(transform.pitchDeg()));
            pose.mulPose(Axis.YP.rotationDegrees(transform.yawDeg()));
            pose.mulPose(Axis.ZP.rotationDegrees(transform.rollDeg()));
            Minecraft.getInstance().gameRenderer.itemInHandRenderer.renderArmWithItem(
                    player, event.getPartialTick(), event.getInterpolatedPitch(),
                    event.getHand(), event.getSwingProgress(), stack,
                    event.getEquipProgress(), pose, event.getMultiBufferSource(), event.getPackedLight());
        } finally {
            pose.popPose();
        }
        event.setCanceled(true);
    }

    public static void camera(ViewportEvent.ComputeCameraAngles event) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.screen != null
                || !minecraft.options.getCameraType().isFirstPerson()
                || minecraft.player.isScoping()
                || !cameraEnabled()) {
            return;
        }
        var poseState = evaluatePose(minecraft.player, (float) event.getPartialTick(), false);
        if (poseState.weight() <= 1.0e-4) return;
        var state = QuicksandPhysics.state(minecraft.player);
        double airRatio = CompatMath.clamp(state.air / 300.0, 0.0, 1.0);
        var action = actionContext(minecraft.player, (float) event.getPartialTick());
        var style = activeStyle(minecraft.player);
        var delta = StruggleFirstPerson.computeCamera(poseState, airRatio, state.eyesCovered, action, style);
        if (delta == null || delta.equals(StruggleFirstPerson.CameraDelta.ZERO) || delta.isZero()) {
            return;
        }
        event.setPitch(StruggleFirstPerson.clampPitch(event.getPitch(), delta.pitchDeg()));
        event.setRoll(event.getRoll() + delta.rollDeg());
    }

    public static void clear() {
        for (HumanoidModel<?> model : DIRTY_MODELS.keySet()) {
            zeroDirtyAxes(model);
        }
        POSES.clear();
        MOB_POSES.clear();
        ACTIVE_MOB_MODELS.clear();
        BLENDS.clear();
        DIRTY_MODELS.clear();
    }

    private static boolean animationEnabled() {
        return !ModConfig.CLIENT_SPEC.isLoaded() || ModConfig.CLIENT.struggleAnimation.get();
    }

    private static boolean cameraEnabled() {
        return !ModConfig.CLIENT_SPEC.isLoaded() || ModConfig.CLIENT.struggleCamera.get();
    }

    private static boolean isHardExcluded(LivingEntity living) {
        return !living.isAlive()
                || living.isSleeping()
                || living.isAutoSpinAttack()
                || living.onClimbable()
                || living.isVisuallySwimming()
                || living.isFallFlying()
                || living.isPassenger()
                || living.isSpectator()
                || living instanceof ArmorStand
                || AdhesionController.exempt(living);
    }

    private static StrugglePose.Stage classifyStage(Entity entity, SinkingState state) {
        if (state == null) return StrugglePose.Stage.NONE;
        String mat = state.material == null ? "" : state.material;
        if (state.boardReleased && (mat.isEmpty() || mat.equals("sticky_board"))) {
            return StrugglePose.Stage.NONE;
        }
        double height = entity != null ? entity.getBbHeight() : 1.8;
        return StrugglePose.classifyForEntity(mat, state.depth, state.adhesiveConnections > 0, height, state.eyesCovered);
    }

    private static String effectiveMaterial(SinkingState state) {
        if (state == null) return "";
        if (state.material != null && !state.material.isEmpty()) return state.material;
        if (state.adhesiveConnections > 0 && state.adhesiveMaterial != null && !state.adhesiveMaterial.isEmpty()) {
            return state.adhesiveMaterial;
        }
        return "";
    }

    private static int foodLevel(Entity entity, SinkingState state) {
        if (entity instanceof LocalPlayer local) {
            return local.getFoodData().getFoodLevel();
        }
        if (entity instanceof Player) {
            return state != null ? CompatMath.clamp(state.syncedFoodLevel, 0, 20) : 20;
        }
        return 20;
    }

    private static boolean isChargedCrossbow(ItemStack stack) {
        return stack != null && stack.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(stack);
    }

    private static boolean isHandOnArm(LivingEntity entity, InteractionHand hand, boolean rightArm) {
        HumanoidArm main = entity.getMainArm();
        HumanoidArm targetArm = hand == InteractionHand.OFF_HAND ? main.getOpposite() : main;
        return rightArm ? targetArm == HumanoidArm.RIGHT : targetArm == HumanoidArm.LEFT;
    }

    private static boolean shouldClearArmPoses(StrugglePose.BodyPose pose) {
        return pose.pulse() > 0.05
                || pose.stage() == StrugglePose.Stage.WAIST
                || pose.stage() == StrugglePose.Stage.CHEST
                || pose.stage() == StrugglePose.Stage.SUBMERGED
                || pose.stage() == StrugglePose.Stage.WEB;
    }

    private static boolean isAimingRanged(LivingEntity entity, HumanoidModel<?> model) {
        if (model == null || !(entity instanceof Mob mob)) return false;
        if (mob instanceof AbstractPiglin piglin) {
            PiglinArmPose armPose = piglin.getArmPose();
            if (armPose == PiglinArmPose.CROSSBOW_HOLD || armPose == PiglinArmPose.CROSSBOW_CHARGE) {
                return true;
            }
        }
        if (isAlwaysRangedArmPose(model.rightArmPose) || isAlwaysRangedArmPose(model.leftArmPose)) {
            return true;
        }
        return mob.isAggressive()
                && (isRangedArmPose(model.rightArmPose) || isRangedArmPose(model.leftArmPose));
    }

    private static boolean isAlwaysRangedArmPose(HumanoidModel.ArmPose pose) {
        return pose == HumanoidModel.ArmPose.THROW_SPEAR
                || pose == HumanoidModel.ArmPose.CROSSBOW_HOLD
                || pose == HumanoidModel.ArmPose.CROSSBOW_CHARGE;
    }

    private static boolean isRangedArmPose(HumanoidModel.ArmPose pose) {
        return pose == HumanoidModel.ArmPose.BOW_AND_ARROW || isAlwaysRangedArmPose(pose);
    }

    private static RawInputs sampleRawInputs(Entity entity, SinkingState state, Minecraft minecraft) {
        if (!(entity instanceof LivingEntity living) || state == null) {
            return RawInputs.ZERO;
        }
        double rawFwd = 0.0;
        double rawStrafe = 0.0;
        double rawSprint = 0.0;
        double rawJump = 0.0;
        double rawCrouch = 0.0;
        LocalPlayer local = minecraft != null && living == minecraft.player && living instanceof LocalPlayer lp ? lp : null;
        if (local != null) {
            if (minecraft.screen == null && local.input != null) {
                rawFwd = (local.input.up ? 1.0 : 0.0) - (local.input.down ? 1.0 : 0.0);
                rawStrafe = (local.input.right ? 1.0 : 0.0) - (local.input.left ? 1.0 : 0.0);
                rawJump = local.input.jumping ? 1.0 : 0.0;
                rawCrouch = (local.input.shiftKeyDown || local.isCrouching()) ? 1.0 : 0.0;
                boolean sprintKeyActive = minecraft.options != null
                        && minecraft.options.keySprint.isDown()
                        && (!Boolean.TRUE.equals(minecraft.options.toggleSprint().get()) || rawFwd > 0.0);
                rawSprint = rawCrouch == 0.0 && !local.isUsingItem()
                        && (rawFwd != 0.0 || rawStrafe != 0.0)
                        && (local.isSprinting() || sprintKeyActive) ? 1.0 : 0.0;
            } else {
                rawCrouch = local.isCrouching() ? 1.0 : 0.0;
            }
        } else if (living instanceof Player) {
            rawStrafe = CompatMath.clamp(state.moveStrafeInput, -1, 1);
            if (state.moveForwardInput != 0) {
                rawFwd = CompatMath.clamp(state.moveForwardInput, -1, 1);
            } else if (rawStrafe == 0.0 && state.movingInput) {
                rawFwd = 1.0;
            }
            rawJump = state.jumpInput ? 1.0 : 0.0;
            rawCrouch = (state.sneakInput || living.isCrouching()) ? 1.0 : 0.0;
            rawSprint = rawCrouch == 0.0 && !living.isUsingItem()
                    && (rawFwd != 0.0 || rawStrafe != 0.0)
                    && (state.sprintInput || living.isSprinting()) ? 1.0 : 0.0;
        } else {
            rawFwd = living.walkAnimation.speed() > 0.05F ? 1.0 : 0.0;
            rawStrafe = 0.0;
            rawJump = 0.0;
            rawCrouch = living.isCrouching() ? 1.0 : 0.0;
            rawSprint = rawCrouch == 0.0 && !living.isUsingItem() && rawFwd != 0.0 && living.isSprinting() ? 1.0 : 0.0;
        }
        double rawRescue = state.rescueTicks > 0 ? 1.0 : 0.0;
        double rawFlinch = living.hurtTime > 0 ? CompatMath.clamp(living.hurtTime / 10.0, 0.0, 1.0) : 0.0;
        double rawLookPitch = CompatMath.clamp(living.getXRot() / 90.0, -1.0, 1.0);
        return new RawInputs(rawFwd, rawStrafe, rawSprint, rawJump, rawCrouch, rawRescue, rawFlinch, rawLookPitch);
    }

    private static StrugglePose.ActionContext onsetActionContext(RawInputs raw, BlendState tracker) {
        if (tracker == null) {
            return new StrugglePose.ActionContext(
                    raw.forward(), raw.strafe(), raw.sprint(), raw.jump(),
                    raw.crouch(), raw.rescue(), raw.flinch(), raw.lookPitch(),
                    0.0, 0.0, Double.NaN
            );
        }
        return new StrugglePose.ActionContext(
                preferNonZero(raw.forward(), tracker.moveForward),
                preferNonZero(raw.strafe(), tracker.moveStrafe),
                preferNonZero(raw.sprint(), tracker.sprint),
                preferNonZero(raw.jump(), tracker.jumpStrain),
                preferNonZero(raw.crouch(), tracker.crouch),
                preferNonZero(raw.rescue(), tracker.rescue),
                preferNonZero(raw.flinch(), tracker.hurtFlinch),
                raw == RawInputs.ZERO ? tracker.lookPitch : raw.lookPitch(),
                0.0,
                0.0,
                tracker.gaitPhase
        );
    }

    private static double preferNonZero(double raw, double smoothed) {
        return Math.abs(raw) > 1.0e-4 ? raw : smoothed;
    }

    private StruggleClient() {}
}
