package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;

/**
 * Pure first-person hand transform and camera delta math derived from {@link StrugglePose.BodyPose}.
 *
 * <p>Coordinate conventions match Minecraft's first-person {@code PoseStack} prior to {@code renderArmWithItem}:
 * <ul>
 *   <li>{@code +X} = right on screen, {@code -X} = left on screen</li>
 *   <li>{@code +Y} = up on screen, {@code -Y} = down on screen</li>
 *   <li>{@code -Z} = forward (away from camera), {@code +Z} = backward (toward camera)</li>
 *   <li>{@code +pitchDeg} ({@code Axis.XP}) tilts the forward hand tip upward</li>
 *   <li>{@code +yawDeg} ({@code Axis.YP}) rotates the forward tip left (inward for right hand, outward for left)</li>
 *   <li>{@code +rollDeg} ({@code Axis.ZP}) rolls counter-clockwise (inward for right hand, outward for left)</li>
 * </ul>
 *
 * <p>Because {@link StrugglePose.BodyPose} pre-scales limb and torso offsets by {@code pose.weight()}, all
 * regime thresholds and clamps operate on unscaled kinematics and re-apply {@code weight} linearly at the end so
 * blend entry/exit is strictly continuous with zero mid-blend pops.
 */
public final class StruggleFirstPerson {
    private static final double MIN_WEIGHT_HAND = 0.02;
    private static final double MIN_WEIGHT_CAMERA = 1.0e-4;
    private static final double MIN_USE_FACTOR = 0.01;
    private static final double OVERHEAD_PITCH_THRESHOLD = -Math.PI * 0.5;

    private static final double MAX_SHIFT_X = 0.14;
    private static final double MIN_LIFT_Y = -0.08;
    private static final double MAX_LIFT_Y = 0.14;
    private static final double MAX_SHIELD_LIFT_Y = 0.035;
    private static final double MIN_PULL_Z = -0.14;
    private static final double MAX_PULL_Z = 0.06;
    private static final double MAX_PITCH_DEG = 22.0;
    private static final double MAX_YAW_DEG = 18.0;
    private static final double MAX_ROLL_DEG = 18.0;

    private static final double HELD_TRANSLATION_SCALE = 0.65;
    private static final double HELD_ROTATION_SCALE = 0.62;
    private static final double TWO_HANDED_SCALE = 0.35;

    private static final double IDLE_CAM_MAX_DEG = 0.35;
    private static final double RESCUE_CAM_PITCH_MAX_DEG = 1.2;
    private static final double FLINCH_CAM_MAX_DEG = 1.8;
    private static final double ACTIVE_CAM_PITCH_MAX_DEG = 2.2;
    private static final double ACTIVE_CAM_ROLL_MAX_DEG = 2.4;
    private static final double DISTRESS_CAM_PITCH_MAX_DEG = 2.8;
    private static final double DISTRESS_CAM_ROLL_MAX_DEG = 3.0;

    public record HandTransform(
            double shiftX,
            double liftY,
            double pullZ,
            float pitchDeg,
            float yawDeg,
            float rollDeg
    ) {
        public static final HandTransform ZERO = new HandTransform(0.0, 0.0, 0.0, 0.0F, 0.0F, 0.0F);

        public boolean isZero() {
            return Math.abs(shiftX) <= 1.0e-6
                    && Math.abs(liftY) <= 1.0e-6
                    && Math.abs(pullZ) <= 1.0e-6
                    && Math.abs(pitchDeg) <= 1.0e-4F
                    && Math.abs(yawDeg) <= 1.0e-4F
                    && Math.abs(rollDeg) <= 1.0e-4F;
        }
    }

    public record CameraDelta(float pitchDeg, float rollDeg) {
        public static final CameraDelta ZERO = new CameraDelta(0.0F, 0.0F);

        public boolean isZero() {
            return Math.abs(pitchDeg) <= 1.0e-4F && Math.abs(rollDeg) <= 1.0e-4F;
        }
    }

    private record RawHand(
            double shiftX,
            double liftY,
            double pullZ,
            double pitchDeg,
            double yawDeg,
            double rollDeg
    ) {}

    /**
     * Computes a bounded, stage-distinct first-person hand transform from the full-body struggle pose
     * using {@link StrugglePose.ActionContext#NEUTRAL}.
     *
     * @param pose              evaluated full-body struggle pose
     * @param isRight           {@code true} for the right arm, {@code false} for the left arm
     * @param heldItem          {@code true} when holding a regular item/tool/block in this hand
     * @param twoHandedCentered {@code true} for centered two-handed items (e.g. filled maps, charged crossbows)
     * @param shield            {@code true} when this hand holds a shield (strictly protects crosshair visibility)
     * @param useFactor         smooth item-use suppression multiplier in {@code [0, 1]} from {@link #nextUseFactor}
     */
    public static HandTransform computeHand(
            StrugglePose.BodyPose pose,
            boolean isRight,
            boolean heldItem,
            boolean twoHandedCentered,
            boolean shield,
            double useFactor
    ) {
        return computeHand(pose, isRight, heldItem, twoHandedCentered, shield, useFactor,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK);
    }

    /**
     * Computes a bounded, stage-distinct first-person hand transform from the full-body struggle pose
     * layered with multi-directional movement and action feedback (strafe counter-sway, backward brace,
     * jump heave, crouch guard, rescue reach, and hurt flinch) using {@link StrugglePose.Style#KNEE_YANK}.
     *
     * @param pose              evaluated full-body struggle pose
     * @param isRight           {@code true} for the right arm, {@code false} for the left arm
     * @param heldItem          {@code true} when holding a regular item/tool/block in this hand
     * @param twoHandedCentered {@code true} for centered two-handed items (e.g. filled maps, charged crossbows)
     * @param shield            {@code true} when this hand holds a shield (strictly protects crosshair visibility)
     * @param useFactor         smooth item-use suppression multiplier in {@code [0, 1]} from {@link #nextUseFactor}
     * @param action            multi-directional/action context ({@code null} defaults to {@link StrugglePose.ActionContext#NEUTRAL})
     */
    public static HandTransform computeHand(
            StrugglePose.BodyPose pose,
            boolean isRight,
            boolean heldItem,
            boolean twoHandedCentered,
            boolean shield,
            double useFactor,
            StrugglePose.ActionContext action
    ) {
        return computeHand(pose, isRight, heldItem, twoHandedCentered, shield, useFactor,
                action, StrugglePose.Style.KNEE_YANK);
    }

    /**
     * Computes a bounded, stage- and choreography-distinct first-person hand transform from the full-body
     * struggle pose layered with multi-directional movement, action feedback, and pulse-gated choreography
     * feel for all 18 {@link StrugglePose.Style} variants.
     *
     * @param pose              evaluated full-body struggle pose
     * @param isRight           {@code true} for the right arm, {@code false} for the left arm
     * @param heldItem          {@code true} when holding a regular item/tool/block in this hand
     * @param twoHandedCentered {@code true} for centered two-handed items (e.g. filled maps, charged crossbows)
     * @param shield            {@code true} when this hand holds a shield (strictly protects crosshair visibility)
     * @param useFactor         smooth item-use suppression multiplier in {@code [0, 1]} from {@link #nextUseFactor}
     * @param action            multi-directional/action context ({@code null} defaults to {@link StrugglePose.ActionContext#NEUTRAL})
     * @param style             active struggle choreography ({@code null} defaults to {@link StrugglePose.Style#KNEE_YANK})
     */
    public static HandTransform computeHand(
            StrugglePose.BodyPose pose,
            boolean isRight,
            boolean heldItem,
            boolean twoHandedCentered,
            boolean shield,
            double useFactor,
            StrugglePose.ActionContext action,
            StrugglePose.Style style
    ) {
        return computeHand(pose, isRight, heldItem, twoHandedCentered, shield, useFactor,
                action, style, null, 0.0);
    }

    /**
     * Computes a bounded, stage-, choreography-, and living-idle-distinct first-person hand transform
     * supporting all 18 {@link StrugglePose.Style} choreographies and all 10 {@link StrugglePose.IdleAct}
     * living trapped-idle vignettes.
     *
     * <p>Idle vignette accents are strictly gated by crouch, rescue, and active struggle {@code pulse},
     * yielding bit-for-bit identical output to the 8-arg overload whenever {@code idleAct == null} or
     * effective {@code idleStrength <= 1e-5}.
     *
     * @param pose              evaluated full-body struggle pose
     * @param isRight           {@code true} for the right arm, {@code false} for the left arm
     * @param heldItem          {@code true} when holding a regular item/tool/block in this hand
     * @param twoHandedCentered {@code true} for centered two-handed items (e.g. filled maps, charged crossbows)
     * @param shield            {@code true} when this hand holds a shield (strictly protects crosshair visibility)
     * @param useFactor         smooth item-use suppression multiplier in {@code [0, 1]} from {@link #nextUseFactor}
     * @param action            multi-directional/action context ({@code null} defaults to {@link StrugglePose.ActionContext#NEUTRAL})
     * @param style             active struggle choreography ({@code null} defaults to {@link StrugglePose.Style#KNEE_YANK})
     * @param idleAct           active living trapped-idle vignette ({@code null} disables idle accent)
     * @param idleActStrength   vignette envelope strength in {@code [0, 1]} (non-finite or {@code <= 0} disables idle accent)
     */
    public static HandTransform computeHand(
            StrugglePose.BodyPose pose,
            boolean isRight,
            boolean heldItem,
            boolean twoHandedCentered,
            boolean shield,
            double useFactor,
            StrugglePose.ActionContext action,
            StrugglePose.Style style,
            StrugglePose.IdleAct idleAct,
            double idleActStrength
    ) {
        if (pose == null || pose.stage() == null || pose.stage() == StrugglePose.Stage.NONE) {
            return HandTransform.ZERO;
        }
        double rawWeight = pose.weight();
        if (!Double.isFinite(rawWeight) || rawWeight <= MIN_WEIGHT_HAND) {
            return HandTransform.ZERO;
        }
        if (!Double.isFinite(useFactor) || useFactor <= MIN_USE_FACTOR) {
            return HandTransform.ZERO;
        }

        double w = CompatMath.clamp(rawWeight, 0.0, 1.0);
        double pulse = CompatMath.clamp(finite(pose.pulse()), 0.0, 1.0);
        double uf = CompatMath.clamp(useFactor, 0.0, 1.0);
        double sideSign = isRight ? 1.0 : -1.0;
        StrugglePose.ActionContext ctx = action == null ? StrugglePose.ActionContext.NEUTRAL : action;
        StrugglePose.Style safeStyle = style == null ? StrugglePose.Style.KNEE_YANK : style;

        double shiftX;
        double liftY;
        double pullZ;
        double pitchDeg;
        double yawDeg;
        double rollDeg;

        if (twoHandedCentered) {
            // Centered two-handed items average left and right arms with zero lateral/yaw bias so maps remain readable.
            RawHand rightRaw = evaluateBareHand(pose, true, w, pulse, ctx, safeStyle, idleAct, idleActStrength);
            RawHand leftRaw = evaluateBareHand(pose, false, w, pulse, ctx, safeStyle, idleAct, idleActStrength);
            shiftX = 0.0;
            liftY = 0.5 * (rightRaw.liftY + leftRaw.liftY) * TWO_HANDED_SCALE;
            pullZ = 0.5 * (rightRaw.pullZ + leftRaw.pullZ) * TWO_HANDED_SCALE;
            pitchDeg = 0.5 * (rightRaw.pitchDeg + leftRaw.pitchDeg) * TWO_HANDED_SCALE;
            yawDeg = 0.0;
            rollDeg = 0.5 * (rightRaw.rollDeg + leftRaw.rollDeg) * TWO_HANDED_SCALE;
        } else {
            RawHand raw = evaluateBareHand(pose, isRight, w, pulse, ctx, safeStyle, idleAct, idleActStrength);
            double transScale = heldItem ? HELD_TRANSLATION_SCALE : 1.0;
            double rotScale = heldItem ? HELD_ROTATION_SCALE : 1.0;
            shiftX = raw.shiftX * transScale;
            liftY = raw.liftY * transScale;
            pullZ = raw.pullZ * transScale;
            pitchDeg = raw.pitchDeg * rotScale;
            yawDeg = raw.yawDeg * rotScale;
            rollDeg = raw.rollDeg * rotScale;
        }

        if (shield) {
            // Dampen inward shift/yaw and strictly cap lift/upward pitch so shields never block the crosshair.
            if (shiftX * sideSign < 0.0) {
                shiftX = CompatMath.clamp(shiftX * 0.25, -0.020, 0.020);
            }
            if (yawDeg * sideSign > 0.0) {
                yawDeg *= 0.35;
            }
            if (pitchDeg > 8.0) {
                pitchDeg = 8.0;
            }
            liftY = Math.min(liftY, MAX_SHIELD_LIFT_Y);
        }

        // Clamp before multiplying by useFactor so scaling with useFactor stays strictly linear and bounded.
        double clampedShiftX = CompatMath.clamp(shiftX, -MAX_SHIFT_X, MAX_SHIFT_X);
        double clampedLiftY = CompatMath.clamp(liftY, MIN_LIFT_Y, shield ? MAX_SHIELD_LIFT_Y : MAX_LIFT_Y);
        double clampedPullZ = CompatMath.clamp(pullZ, MIN_PULL_Z, MAX_PULL_Z);
        double clampedPitch = CompatMath.clamp(pitchDeg, -MAX_PITCH_DEG, MAX_PITCH_DEG);
        double clampedYaw = CompatMath.clamp(yawDeg, -MAX_YAW_DEG, MAX_YAW_DEG);
        double clampedRoll = CompatMath.clamp(rollDeg, -MAX_ROLL_DEG, MAX_ROLL_DEG);

        return new HandTransform(
                clampedShiftX * uf,
                clampedLiftY * uf,
                clampedPullZ * uf,
                (float) (clampedPitch * uf),
                (float) (clampedYaw * uf),
                (float) (clampedRoll * uf)
        );
    }

    private static RawHand evaluateBareHand(
            StrugglePose.BodyPose pose,
            boolean isRight,
            double w,
            double pulse,
            StrugglePose.ActionContext action,
            StrugglePose.Style style,
            StrugglePose.IdleAct idleAct,
            double idleActStrength
    ) {
        double sideSign = isRight ? 1.0 : -1.0;
        double invW = 1.0 / w;

        // Recover unscaled limb/torso kinematics from w-scaled BodyPose channels before evaluating thresholds/clamps.
        double rawArmPitch = unscale(isRight ? pose.rightArmPitch() : pose.leftArmPitch(), invW);
        double rawOtherArmPitch = unscale(isRight ? pose.leftArmPitch() : pose.rightArmPitch(), invW);
        double rawArmYaw = unscale(isRight ? pose.rightArmYaw() : pose.leftArmYaw(), invW);
        double rawArmRoll = unscale(isRight ? pose.rightArmRoll() : pose.leftArmRoll(), invW);
        double rawHeadPitch = unscale(pose.headPitch(), invW);
        double rawHeadRoll = unscale(pose.headRoll(), invW);
        double rawBodyRoll = unscale(pose.bodyRoll(), invW);
        double rawBodyBobY = unscale(pose.bodyBobY(), invW);

        // Positive when THIS hand is the leading/forward-reaching arm, negative when trailing/bracing.
        double rawLead = rawOtherArmPitch - rawArmPitch;

        // Compare UNSCALED arm pitch against -PI/2 so outwardRoll keeps the exact correct sign for all w in (0.02, 1].
        // StrugglePose.outwardArmRoll crosses zero smoothly at rawArmPitch = -PI/2, making outwardRoll C^0 continuous.
        double rawOutwardRoll = rawArmPitch < OVERHEAD_PITCH_THRESHOLD ? -rawArmRoll : rawArmRoll;
        double outwardYawAssist = Math.max(0.0, sideSign * rawArmYaw) * sideSign;

        double shiftX;
        double liftY;
        double pullZ;
        double pitchDeg;
        double yawDeg;
        double rollDeg;

        switch (pose.stage()) {
            case STICKY_BOARD -> {
                // Grounded low brace with counterbalance dip/heave while yanking a glued foot.
                shiftX = rawArmYaw * 0.14 + sideSign * (0.012 + 0.014 * pulse);
                liftY = -0.015
                        + CompatMath.clamp(-rawArmPitch * 0.025, -0.020, 0.030)
                        + 0.020 * rawLead
                        + rawBodyBobY * 0.45
                        - 0.018 * pulse;
                pullZ = 0.012 + 0.022 * pulse - 0.038 * rawLead;
                pitchDeg = -2.5 - rawArmPitch * 4.0 + 4.2 * rawLead;
                yawDeg = -rawArmYaw * 24.0 + sideSign * (2.5 * rawLead);
                rollDeg = -rawOutwardRoll * 20.0 - outwardYawAssist * 8.0 + rawBodyRoll * 6.0;
                if (rawOutwardRoll * sideSign >= -1.0e-6) {
                    rollDeg = isRight ? Math.min(0.0, rollDeg) : Math.max(0.0, rollDeg);
                }
            }
            case WEB -> {
                // Hands bound noticeably inward toward screen center with tight rapid silk-tug micro-jerks.
                shiftX = -sideSign * 0.032 + rawArmYaw * 0.16;
                liftY = 0.016
                        + CompatMath.clamp(-rawArmPitch * 0.026, -0.010, 0.045)
                        + 0.014 * rawLead
                        + rawBodyBobY * 0.35;
                pullZ = -0.020 - 0.018 * pulse - 0.030 * rawLead;
                pitchDeg = 2.0 - 6.5 * rawLead + rawHeadPitch * 6.0;
                yawDeg = sideSign * 4.5 - rawArmYaw * 26.0 + sideSign * (3.0 * rawLead);
                rollDeg = -rawOutwardRoll * 18.0 + rawBodyRoll * 10.0;
            }
            case SHALLOW, WAIST, CHEST, SUBMERGED -> {
                // Unified continuous immersion kinematics parameterized smoothly by average unscaled arm elevation,
                // eliminating discrete stage-switch jumps across SHALLOW -> WAIST -> CHEST -> SUBMERGED boundaries.
                double u = -0.5 * (rawArmPitch + rawOtherArmPitch);
                double wShallow = 1.0 - smoothstep(0.22, 0.82, u);
                double wReach = smoothstep(1.75, 2.30, u);
                double wClaw = Math.max(0.0, 1.0 - wShallow - wReach);

                double yawShiftGain = 0.16 * wShallow + 0.19 * wClaw + 0.22 * wReach;
                double yawDegGain = 24.0 * wShallow + 22.0 * wClaw + 24.0 * wReach;
                double baseShiftSide = (0.010 * wShallow + 0.013 * wClaw + 0.010 * wReach) + 0.012 * wShallow * pulse;
                double leadShiftSide = -(0.015 * wClaw + 0.012 * wReach) * rawLead;

                shiftX = rawArmYaw * yawShiftGain
                        + sideSign * (baseShiftSide + leadShiftSide)
                        + 0.12 * wReach * rawBodyRoll;

                double baseLift = 0.002 + 0.049 * CompatMath.clamp(u, -0.30, 2.55);
                double leadLift = (0.018 * wShallow + 0.024 * wClaw + 0.020 * wReach) * rawLead;
                liftY = baseLift + leadLift + rawBodyBobY * (0.35 + 0.25 * wReach);

                double basePullZ = 0.006 - 0.032 * smoothstep(0.20, 2.40, u);
                double pulsePullZ = -(0.010 * wShallow + 0.028 * wClaw + 0.036 * wReach) * pulse;
                double leadPullZ = -(0.042 * wShallow + 0.052 * wClaw + 0.040 * wReach) * rawLead;
                pullZ = basePullZ + pulsePullZ + leadPullZ;

                double basePitch = -1.2
                        + 4.4 * CompatMath.clamp(u, -0.50, 2.70)
                        + 3.8 * wReach
                        + 2.0 * smoothstep(2.15, 2.75, u);
                double strokePitch = (4.5 * wShallow - 8.6 * wClaw + 5.0 * wReach) * rawLead
                        - 2.0 * wClaw * pulse
                        - 12.0 * wReach * sideSign * rawHeadRoll;
                pitchDeg = basePitch + strokePitch;

                yawDeg = -rawArmYaw * yawDegGain
                        + sideSign * ((2.8 * wShallow + 4.0 * wClaw + 3.5 * wReach) * rawLead)
                        + 10.0 * wReach * rawHeadRoll;

                rollDeg = -rawOutwardRoll * (20.0 + 2.0 * wReach)
                        - outwardYawAssist * 10.0
                        + rawBodyRoll * (6.0 + 4.0 * wReach);
                if (rawOutwardRoll * sideSign >= -1.0e-6) {
                    rollDeg = isRight ? Math.min(0.0, rollDeg) : Math.max(0.0, rollDeg);
                }
            }
            default -> {
                return new RawHand(0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
            }
        }

        // Style-specific first-person hand choreography feel (strictly gated by pulse so idle is invariant).
        if (pulse > 0.0 && style != null && style != StrugglePose.Style.KNEE_YANK) {
            double leadFactor = CompatMath.clamp(rawLead * 1.5, -1.0, 1.0);
            switch (style) {
                case BOTH_ARMS_HEAVE -> {
                    // Symmetrical outward-downward surface push-off dip.
                    shiftX += sideSign * 0.025 * pulse;
                    liftY -= 0.025 * pulse;
                    pullZ += 0.020 * pulse;
                    pitchDeg -= 4.5 * pulse;
                }
                case TORSO_WRENCH -> {
                    // Dynamic corkscrew yaw/roll twist.
                    yawDeg += sideSign * 5.0 * pulse;
                    rollDeg -= sideSign * 5.5 * pulse;
                }
                case DOUBLE_JERK -> {
                    // Sharper high-tension double-pump grip.
                    liftY += 0.022 * pulse;
                    pullZ += 0.028 * pulse;
                    pitchDeg += 4.0 * pulse;
                }
                case SURFACE_CLAW -> {
                    // Aggressive forward-reaching clawing dig.
                    liftY += 0.030 * pulse;
                    pullZ -= 0.045 * pulse;
                    pitchDeg += 5.5 * pulse;
                }
                case HEEL_DRAG_PULL -> {
                    // Both hands flung forward-upward as counterweight.
                    liftY += 0.036 * pulse;
                    pullZ -= 0.032 * pulse;
                    pitchDeg += 6.0 * pulse;
                }
                case LATERAL_PRY -> {
                    // Wide lateral leverage pry.
                    shiftX += sideSign * 0.038 * pulse;
                    rollDeg -= sideSign * 6.5 * pulse;
                }
                case FRANTIC_THRASH -> {
                    // High-energy raised hand pump.
                    shiftX += sideSign * 0.024 * pulse;
                    liftY += 0.035 * pulse;
                    rollDeg -= sideSign * 4.5 * pulse;
                }
                case EXHAUSTED_SLUMP_PULL -> {
                    // Heavy downward hand sag.
                    liftY -= 0.036 * pulse;
                    pullZ += 0.018 * pulse;
                    pitchDeg -= 5.5 * pulse;
                }
                case SILK_RIP_SHRED -> {
                    // Crisp outward chest-rip hand flare.
                    shiftX += sideSign * 0.042 * pulse;
                    yawDeg -= sideSign * 5.0 * pulse;
                    rollDeg -= sideSign * 4.0 * pulse;
                }
                case BREASTSTROKE_SWEEP -> {
                    // Wide lateral outward-sweep swimming glide with gentle outward yaw/roll.
                    shiftX += sideSign * 0.044 * pulse;
                    liftY += 0.012 * pulse;
                    pullZ -= 0.026 * pulse;
                    pitchDeg -= 2.2 * pulse;
                    yawDeg -= sideSign * 4.2 * pulse;
                    rollDeg -= sideSign * 3.4 * pulse;
                }
                case CROSS_REACH_LUNGE -> {
                    // Committed forward-inward diagonal lunge on lead hand, pullback brace on trailing hand.
                    shiftX += sideSign * (0.008 - 0.034 * leadFactor) * pulse;
                    liftY += (0.010 + 0.020 * leadFactor) * pulse;
                    pullZ += (0.004 - 0.048 * leadFactor) * pulse;
                    pitchDeg += (1.5 + 3.8 * leadFactor) * pulse;
                    yawDeg += sideSign * (1.2 + 5.8 * leadFactor) * pulse;
                    rollDeg += sideSign * (-1.2 + 4.4 * leadFactor) * pulse;
                }
                case HIGH_FLAIL_REACH -> {
                    // Elevated skyward lifting reach (strictly capped below MAX_LIFT_Y & MAX_SHIELD_LIFT_Y).
                    shiftX += sideSign * 0.016 * pulse;
                    liftY += 0.052 * pulse;
                    pullZ -= 0.020 * pulse;
                    pitchDeg += 7.8 * pulse;
                    yawDeg -= sideSign * 2.2 * pulse;
                    rollDeg -= sideSign * 2.8 * pulse;
                }
                case CROUCH_SPRING_SURGE -> {
                    // Coiled downward-to-upward spring punch coupled to torso vertical surge.
                    double springDrive = CompatMath.clamp(rawBodyBobY * 16.0, -1.0, 1.0);
                    shiftX -= sideSign * 0.018 * pulse;
                    liftY += (-0.014 + 0.044 * springDrive) * pulse;
                    pullZ += (0.024 - 0.016 * springDrive) * pulse;
                    pitchDeg += (-1.8 + 6.4 * springDrive) * pulse;
                    yawDeg += sideSign * 3.4 * pulse;
                    rollDeg += sideSign * 2.8 * pulse;
                }
                case BACK_ARCH_THRUST -> {
                    // Strong backward-pulling open-chest outward flare with chest-up leverage.
                    shiftX += sideSign * 0.040 * pulse;
                    liftY += 0.010 * pulse;
                    pullZ += 0.056 * pulse;
                    pitchDeg += 3.2 * pulse;
                    yawDeg -= sideSign * 4.8 * pulse;
                    rollDeg -= sideSign * 5.2 * pulse;
                }
                case TRIPLE_STUTTER_TUG -> {
                    // Crisp energetic staccato jolt accents on pitch, roll, and taut pullback.
                    shiftX += sideSign * 0.012 * pulse;
                    liftY += 0.028 * pulse;
                    pullZ += 0.032 * pulse;
                    pitchDeg += 6.4 * pulse;
                    yawDeg += sideSign * 3.8 * pulse;
                    rollDeg -= sideSign * 6.8 * pulse;
                }
                case SHOULDER_SHOVE_ROLL -> {
                    // Asymmetric low-shove lead hand vs high-wide counterbalance trailing hand.
                    shiftX += sideSign * (0.014 - 0.032 * leadFactor) * pulse;
                    liftY += (0.004 - 0.036 * leadFactor) * pulse;
                    pullZ += (-0.008 - 0.026 * leadFactor) * pulse;
                    pitchDeg += (-0.8 - 6.4 * leadFactor) * pulse;
                    yawDeg += sideSign * (-1.6 + 5.0 * leadFactor) * pulse;
                    rollDeg += sideSign * (-2.6 + 6.4 * leadFactor) * pulse;
                }
                case DESPERATE_CLIMB_SCRAMBLE -> {
                    // Vigorous high alternating hand-over-hand climbing reach & downward pull.
                    shiftX += sideSign * (0.018 - 0.016 * leadFactor) * pulse;
                    liftY += (0.034 + 0.024 * leadFactor) * pulse;
                    pullZ += (-0.014 - 0.034 * leadFactor) * pulse;
                    pitchDeg += (3.8 + 4.8 * leadFactor) * pulse;
                    yawDeg += sideSign * (2.6 * leadFactor) * pulse;
                    rollDeg -= sideSign * (3.6 + 2.2 * leadFactor) * pulse;
                }
                default -> {
                    // KNEE_YANK baseline adds zero extra offset.
                }
            }
        }

        // Directional movement & action layers (strictly zero when ActionContext.NEUTRAL).
        double rawFwd = action != null && Double.isFinite(action.moveForward())
                ? CompatMath.clamp(action.moveForward(), -1.0, 1.0) : 0.0;
        double rawStrafe = action != null && Double.isFinite(action.moveStrafe())
                ? CompatMath.clamp(action.moveStrafe(), -1.0, 1.0) : 0.0;
        double rawMag = Math.hypot(rawFwd, rawStrafe);
        double normFwd = rawMag > 1.0 ? rawFwd / rawMag : rawFwd;
        double normStrafe = rawMag > 1.0 ? rawStrafe / rawMag : rawStrafe;
        double back = Math.max(0.0, -normFwd);
        double jumpStrain = action != null && Double.isFinite(action.jumpStrain())
                ? CompatMath.clamp(action.jumpStrain(), 0.0, 1.0) : 0.0;
        double crouch = action != null && Double.isFinite(action.crouch())
                ? CompatMath.clamp(action.crouch(), 0.0, 1.0) : 0.0;
        double rescue = action != null && Double.isFinite(action.rescue())
                ? CompatMath.clamp(action.rescue(), 0.0, 1.0) : 0.0;
        double flinch = action != null && Double.isFinite(action.hurtFlinch())
                ? CompatMath.clamp(action.hurtFlinch(), 0.0, 1.0) : 0.0;

        // Lateral counter-sway on strafe, backward brace pull-up, upward jump heave, steady lowered crouch guard,
        // high upward grasping reach on rescue, and crisp defensive recoil jolt on hurt flinch.
        shiftX += -0.026 * normStrafe
                + sideSign * (0.010 * back - 0.010 * crouch - 0.014 * rescue - 0.012 * flinch);
        liftY += 0.022 * back + 0.028 * jumpStrain - 0.026 * crouch + 0.048 * rescue + 0.024 * flinch;
        pullZ += 0.018 * back - 0.012 * jumpStrain + 0.014 * crouch - 0.028 * rescue + 0.026 * flinch;
        pitchDeg += 3.4 * back + 4.0 * jumpStrain - 3.5 * crouch + 7.5 * rescue + 5.2 * flinch;
        yawDeg += 3.2 * normStrafe + sideSign * (3.0 * rescue);
        rollDeg += 3.6 * normStrafe - sideSign * (4.2 * flinch);

        // Living trapped-idle vignette first-person hand accents (strictly gated & zero when inactive).
        double idleStrength = (idleAct == null || !Double.isFinite(idleActStrength))
                ? 0.0
                : CompatMath.clamp(idleActStrength, 0.0, 1.0)
                        * (1.0 - crouch)
                        * (1.0 - Math.min(1.0, rescue * 2.0))
                        * (1.0 - Math.min(1.0, pulse * 2.5));
        if (idleStrength > 1.0e-5) {
            double idleLead = CompatMath.clamp(rawLead * 1.5, -1.0, 1.0);
            switch (idleAct) {
                case SCAN_FOR_HELP -> {
                    // Subtle raised attentive poise while scanning surroundings for help.
                    shiftX += sideSign * 0.012 * idleStrength;
                    liftY += 0.014 * idleStrength;
                    pullZ -= 0.008 * idleStrength;
                    pitchDeg += 2.2 * idleStrength;
                    yawDeg -= sideSign * 2.0 * idleStrength;
                }
                case TEST_FOOT_TUG -> {
                    // Subtle braced counterbalance dip-back while tentatively testing a stuck foot.
                    shiftX += sideSign * 0.016 * idleStrength;
                    liftY -= 0.010 * idleStrength;
                    pullZ += 0.016 * idleStrength;
                    pitchDeg -= 2.4 * idleStrength;
                    rollDeg -= sideSign * 2.2 * idleStrength;
                }
                case BALANCE_WINDMILL -> {
                    // Wide lateral stabilizer flare during momentary balance recovery.
                    shiftX += sideSign * 0.028 * idleStrength;
                    liftY += 0.008 * idleStrength;
                    yawDeg -= sideSign * 2.6 * idleStrength;
                    rollDeg -= sideSign * 4.4 * idleStrength;
                }
                case SURFACE_PAT_CHECK -> {
                    // Forward palms-down pat/press testing the surrounding surface resistance.
                    liftY -= 0.016 * idleStrength;
                    pullZ -= 0.022 * idleStrength;
                    pitchDeg -= 4.2 * idleStrength;
                    yawDeg += sideSign * 1.6 * idleStrength;
                }
                case EXHAUSTED_SLUMP_SIGH -> {
                    // Heavy defeated shoulder/hand droop during an exhausted sigh.
                    shiftX -= sideSign * 0.008 * idleStrength;
                    liftY -= 0.024 * idleStrength;
                    pullZ += 0.014 * idleStrength;
                    pitchDeg -= 4.6 * idleStrength;
                    rollDeg += sideSign * 1.6 * idleStrength;
                }
                case SHOULDER_TWIST_TEST -> {
                    // Corkscrew yaw/roll torque probe testing how tightly the restraint holds.
                    pullZ += 0.010 * idleStrength;
                    yawDeg += sideSign * 3.8 * idleStrength;
                    rollDeg -= sideSign * 3.4 * idleStrength;
                }
                case WIPE_OR_SHIELD_FACE -> {
                    // Elevated hand lift & outward flick shaking sticky residue off (accented on raised arm).
                    shiftX += sideSign * (0.018 + 0.010 * idleLead) * idleStrength;
                    liftY += (0.020 + 0.012 * idleLead) * idleStrength;
                    pullZ += (0.012 - 0.010 * idleLead) * idleStrength;
                    pitchDeg += (3.6 + 1.8 * idleLead) * idleStrength;
                    yawDeg += sideSign * (2.6 - 1.4 * idleLead) * idleStrength;
                    rollDeg -= sideSign * (3.2 + 1.6 * idleLead) * idleStrength;
                }
                case DESPERATE_WAVE_UP -> {
                    // High upward-forward reach waving for help (accented on raised arm, shield-capped later).
                    shiftX += sideSign * (0.010 + 0.008 * idleLead) * idleStrength;
                    liftY += (0.030 + 0.012 * idleLead) * idleStrength;
                    pullZ -= (0.018 + 0.008 * idleLead) * idleStrength;
                    pitchDeg += (4.8 + 1.6 * idleLead) * idleStrength;
                    yawDeg -= sideSign * (2.8 + 1.0 * idleLead) * idleStrength;
                    rollDeg -= sideSign * (1.8 + 1.2 * idleLead) * idleStrength;
                }
                case WEB_SHIVER_PICK -> {
                    // Taut inward-forward strain picking at tight cobweb silk strands in front of chest.
                    shiftX -= sideSign * 0.020 * idleStrength;
                    liftY += 0.012 * idleStrength;
                    pullZ -= 0.016 * idleStrength;
                    pitchDeg += 1.6 * idleStrength;
                    yawDeg += sideSign * 4.2 * idleStrength;
                    rollDeg += sideSign * 2.4 * idleStrength;
                }
                case ANKLE_SHIFT_ROCK -> {
                    // Low grounded counterweight sway rocking side-to-side to loosen stuck boots.
                    shiftX -= sideSign * 0.014 * idleStrength;
                    liftY -= 0.006 * idleStrength;
                    pullZ += 0.006 * idleStrength;
                    pitchDeg += 1.2 * idleStrength;
                    yawDeg -= sideSign * 2.8 * idleStrength;
                    rollDeg += sideSign * 3.8 * idleStrength;
                }
            }
        }

        // Re-apply blend weight linearly across every channel so w -> 0 smoothly approaches ZERO with no snap.
        return new RawHand(
                shiftX * w,
                liftY * w,
                pullZ * w,
                pitchDeg * w,
                yawDeg * w,
                rollDeg * w
        );
    }

    /**
     * Computes comfortable first-person camera pitch and roll offsets (degrees) for the current struggle pose
     * and breathing distress state using {@link StrugglePose.ActionContext#NEUTRAL}.
     *
     * @param pose        evaluated full-body struggle pose
     * @param airRatio    remaining air supply ratio in {@code [0, 1]}
     * @param eyesCovered {@code true} when the player's eyes are submerged/covered by quicksand
     */
    public static CameraDelta computeCamera(StrugglePose.BodyPose pose, double airRatio, boolean eyesCovered) {
        return computeCamera(pose, airRatio, eyesCovered,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK);
    }

    /**
     * Computes comfortable first-person camera pitch and roll offsets (degrees) for the current struggle pose,
     * breathing distress state, and action context (gentle upward rescue tilt and brief involuntary hurt flinch recoil)
     * using {@link StrugglePose.Style#KNEE_YANK}.
     *
     * @param pose        evaluated full-body struggle pose
     * @param airRatio    remaining air supply ratio in {@code [0, 1]}
     * @param eyesCovered {@code true} when the player's eyes are submerged/covered by quicksand
     * @param action      multi-directional/action context ({@code null} defaults to {@link StrugglePose.ActionContext#NEUTRAL})
     */
    public static CameraDelta computeCamera(
            StrugglePose.BodyPose pose,
            double airRatio,
            boolean eyesCovered,
            StrugglePose.ActionContext action
    ) {
        return computeCamera(pose, airRatio, eyesCovered, action, StrugglePose.Style.KNEE_YANK);
    }

    /**
     * Computes comfortable first-person camera pitch and roll offsets (degrees) for the current struggle pose,
     * breathing distress state, action context, and active struggle choreography. All style-specific accents
     * are strictly gated by active struggle {@code pulse} so idle remains {@code <= 0.35} deg and style-invariant.
     *
     * @param pose        evaluated full-body struggle pose
     * @param airRatio    remaining air supply ratio in {@code [0, 1]}
     * @param eyesCovered {@code true} when the player's eyes are submerged/covered by quicksand
     * @param action      multi-directional/action context ({@code null} defaults to {@link StrugglePose.ActionContext#NEUTRAL})
     * @param style       active struggle choreography ({@code null} defaults to {@link StrugglePose.Style#KNEE_YANK})
     */
    public static CameraDelta computeCamera(
            StrugglePose.BodyPose pose,
            double airRatio,
            boolean eyesCovered,
            StrugglePose.ActionContext action,
            StrugglePose.Style style
    ) {
        if (pose == null || pose.stage() == null || pose.stage() == StrugglePose.Stage.NONE) {
            return CameraDelta.ZERO;
        }
        double rawWeight = pose.weight();
        if (!Double.isFinite(rawWeight) || rawWeight <= MIN_WEIGHT_CAMERA) {
            return CameraDelta.ZERO;
        }

        double w = CompatMath.clamp(rawWeight, 0.0, 1.0);
        double invW = 1.0 / w;
        double pulse = CompatMath.clamp(finite(pose.pulse()), 0.0, 1.0);
        StrugglePose.Style safeStyle = style == null ? StrugglePose.Style.KNEE_YANK : style;
        double rawCamPitch = unscale(pose.cameraPitch(), invW);
        double rawCamRoll = unscale(pose.cameraRoll(), invW);
        double rawHeadPitch = unscale(pose.headPitch(), invW);
        double rawHeadRoll = unscale(pose.headRoll(), invW);
        double rawBodyRoll = unscale(pose.bodyRoll(), invW);
        double rawBodyBobY = unscale(pose.bodyBobY(), invW);

        double rescue = action != null && Double.isFinite(action.rescue())
                ? CompatMath.clamp(action.rescue(), 0.0, 1.0) : 0.0;
        double flinch = action != null && Double.isFinite(action.hurtFlinch())
                ? CompatMath.clamp(action.hurtFlinch(), 0.0, 1.0) : 0.0;

        double safeAir = Double.isFinite(airRatio) ? CompatMath.clamp(airRatio, 0.0, 1.0) : 1.0;
        double distress = (eyesCovered && safeAir < 0.5)
                ? CompatMath.clamp((0.5 - safeAir) / 0.5, 0.0, 1.0)
                : 0.0;

        // Ultra-subtle breathing when idle so standing trapped never induces motion sickness.
        double idlePitch = CompatMath.clamp(rawCamPitch * 0.55 - rawBodyBobY * 4.0, -IDLE_CAM_MAX_DEG, IDLE_CAM_MAX_DEG);
        double idleRoll = CompatMath.clamp(rawCamRoll * 0.55 + rawBodyRoll * 2.2, -IDLE_CAM_MAX_DEG, IDLE_CAM_MAX_DEG);

        // Crisp struggle pull pitch & directional roll during active struggle pulses, accented by active choreography.
        double rawActivePitch = rawCamPitch * 1.45 - rawBodyBobY * 9.0 * pulse;
        double rawActiveRoll = rawCamRoll * 1.25 + rawBodyRoll * 3.0 * pulse;
        if (pulse > 0.0 && safeStyle != StrugglePose.Style.KNEE_YANK) {
            switch (safeStyle) {
                case BOTH_ARMS_HEAVE -> {
                    // Upward camera lift with steadier symmetrical push-off roll.
                    rawActivePitch -= 0.45 * pulse;
                    rawActiveRoll *= (1.0 - 0.12 * pulse);
                }
                case TORSO_WRENCH -> {
                    // Pronounced corkscrew roll twist (* 1.18 at peak pulse).
                    rawActiveRoll *= (1.0 + 0.18 * pulse);
                }
                case DOUBLE_JERK -> {
                    // Crisp double-pump camera punch (* 1.15 at peak pulse).
                    rawActivePitch *= (1.0 + 0.15 * pulse);
                    rawActiveRoll *= (1.0 + 0.15 * pulse);
                }
                case SURFACE_CLAW -> {
                    // Forward-leaning downward nod toward the surface.
                    rawActivePitch += 0.35 * pulse;
                }
                case HEEL_DRAG_PULL -> {
                    // Backward camera lean while counter-pulling stuck feet.
                    rawActivePitch -= 0.40 * pulse;
                }
                case LATERAL_PRY -> {
                    // Stronger sideways leverage tilt.
                    rawActivePitch += 0.08 * pulse;
                    rawActiveRoll *= (1.0 + 0.28 * pulse);
                }
                case FRANTIC_THRASH -> {
                    // Urgent multi-beat camera shake amplified from head tremor (strictly clamped below).
                    rawActivePitch = rawActivePitch * (1.0 + 0.20 * pulse) + rawHeadPitch * 0.90 * pulse - 0.18 * pulse;
                    rawActiveRoll = rawActiveRoll * (1.0 + 0.22 * pulse) + rawHeadRoll * 2.4 * pulse;
                }
                case EXHAUSTED_SLUMP_PULL -> {
                    // Tired downward camera sag with damped lateral vigor.
                    rawActivePitch += 0.38 * pulse;
                    rawActiveRoll *= (1.0 - 0.18 * pulse);
                }
                case SILK_RIP_SHRED -> {
                    // Taut chest-expansion rip kick.
                    rawActivePitch = rawActivePitch * (1.0 + 0.10 * pulse) - 0.14 * pulse;
                    rawActiveRoll *= (1.0 + 0.12 * pulse);
                }
                case BREASTSTROKE_SWEEP -> {
                    // Smooth symmetric swim surge: gentle upward bow rise with calmed lateral roll.
                    rawActivePitch -= 0.24 * pulse;
                    rawActiveRoll *= (1.0 - 0.30 * pulse);
                }
                case CROSS_REACH_LUNGE -> {
                    // Crisp diagonal lunge forward pitch nod and pronounced directional roll.
                    rawActivePitch += 0.24 * pulse;
                    rawActiveRoll *= (1.0 + 0.34 * pulse);
                }
                case HIGH_FLAIL_REACH -> {
                    // Skyward upward camera tilt reaching for air or rim.
                    rawActivePitch -= 0.56 * pulse;
                    rawActiveRoll *= (1.0 + 0.06 * pulse);
                }
                case CROUCH_SPRING_SURGE -> {
                    // Coiled downward-to-upward spring pitch punch coupled to vertical torso surge.
                    double springDrive = CompatMath.clamp(rawBodyBobY * 16.0, -1.0, 1.0);
                    rawActivePitch += (0.34 - 0.82 * springDrive) * pulse;
                    rawActiveRoll *= (1.0 - 0.24 * pulse);
                }
                case BACK_ARCH_THRUST -> {
                    // Dramatic reverse-arch upward camera pitch tilt with chest-out lift.
                    rawActivePitch -= 0.66 * pulse;
                    rawActiveRoll *= (1.0 - 0.16 * pulse);
                }
                case TRIPLE_STUTTER_TUG -> {
                    // Crisp energetic staccato camera pitch jolt & punchy roll kick.
                    rawActivePitch = rawActivePitch * (1.0 + 0.32 * pulse) + 0.32 * pulse;
                    rawActiveRoll *= (1.0 + 0.24 * pulse);
                }
                case SHOULDER_SHOVE_ROLL -> {
                    // Strong directional shoulder-ram camera roll with forward weight dip.
                    rawActivePitch += 0.16 * pulse;
                    rawActiveRoll *= (1.0 + 0.44 * pulse);
                }
                case DESPERATE_CLIMB_SCRAMBLE -> {
                    // Lively alternating climbing surge with energetic upward reach pitch & active roll.
                    rawActivePitch = rawActivePitch * (1.0 + 0.16 * pulse) - 0.44 * pulse + rawHeadPitch * 0.55 * pulse;
                    rawActiveRoll = rawActiveRoll * (1.0 + 0.16 * pulse) + rawHeadRoll * 1.2 * pulse;
                }
                default -> {
                    // KNEE_YANK baseline adds zero extra offset.
                }
            }
        }
        double activePitch = CompatMath.clamp(rawActivePitch, -ACTIVE_CAM_PITCH_MAX_DEG, ACTIVE_CAM_PITCH_MAX_DEG);
        double activeRoll = CompatMath.clamp(rawActiveRoll, -ACTIVE_CAM_ROLL_MAX_DEG, ACTIVE_CAM_ROLL_MAX_DEG);

        double activeMix = CompatMath.clamp((pulse - 0.01) / 0.14, 0.0, 1.0);
        double pitch = lerp(idlePitch, activePitch, activeMix);
        double roll = lerp(idleRoll, activeRoll, activeMix);

        if (distress > 0.0) {
            // Low-air distress adds subtle desperate heave and high-frequency head/body tremor.
            double distressPitch = (rawHeadPitch * 1.15 - 0.25 * (1.0 - 0.5 * activeMix)) * distress;
            double distressRoll = (rawHeadRoll * 3.8 + rawBodyRoll * 3.2) * distress;
            pitch = pitch * (1.0 + 0.22 * distress) + distressPitch;
            roll = roll * (1.0 + 0.22 * distress) + distressRoll;
        }

        if (rescue > 0.0) {
            // Gentle upward tilt toward the rescuer/rope overhead (negative pitch tilts camera up).
            pitch -= 0.85 * rescue;
        }
        if (flinch > 0.0) {
            // Brief involuntary recoil kick during damage flinch.
            pitch -= 1.15 * flinch;
            roll += 1.20 * flinch;
        }

        double baseMaxPitch = lerp(IDLE_CAM_MAX_DEG, ACTIVE_CAM_PITCH_MAX_DEG, activeMix)
                + (DISTRESS_CAM_PITCH_MAX_DEG - ACTIVE_CAM_PITCH_MAX_DEG) * distress;
        double baseMaxRoll = lerp(IDLE_CAM_MAX_DEG, ACTIVE_CAM_ROLL_MAX_DEG, activeMix)
                + (DISTRESS_CAM_ROLL_MAX_DEG - ACTIVE_CAM_ROLL_MAX_DEG) * distress;
        double rescueMaxPitch = lerp(IDLE_CAM_MAX_DEG, RESCUE_CAM_PITCH_MAX_DEG, rescue);
        double flinchMax = lerp(IDLE_CAM_MAX_DEG, FLINCH_CAM_MAX_DEG, flinch);

        double maxPitch = Math.min(DISTRESS_CAM_PITCH_MAX_DEG,
                Math.max(baseMaxPitch, Math.max(rescueMaxPitch, flinchMax)));
        double maxRoll = Math.min(DISTRESS_CAM_ROLL_MAX_DEG,
                Math.max(baseMaxRoll, flinchMax));

        float finalPitch = (float) (CompatMath.clamp(pitch, -maxPitch, maxPitch) * w);
        float finalRoll = (float) (CompatMath.clamp(roll, -maxRoll, maxRoll) * w);
        return new CameraDelta(finalPitch, finalRoll);
    }

    /** Clamps {@code basePitch + deltaPitch} strictly to {@code [-90, 90]} while guarding non-finite inputs. */
    public static float clampPitch(float basePitch, float deltaPitch) {
        if (!Float.isFinite(basePitch)) {
            return 0.0F;
        }
        if (!Float.isFinite(deltaPitch)) {
            return CompatMath.clamp(basePitch, -90.0F, 90.0F);
        }
        double sum = (double) basePitch + (double) deltaPitch;
        return (float) CompatMath.clamp(sum, -90.0, 90.0);
    }

    /**
     * Smoothly ramps the first-person hand suppression factor to {@code 0.0} over ~3 ticks while using an item,
     * and back to {@code 1.0} over ~4 ticks after release.
     */
    public static double nextUseFactor(double current, boolean usingItem, double deltaTicks) {
        double safe = Double.isNaN(current)
                ? (usingItem ? 0.0 : 1.0)
                : CompatMath.clamp(current, 0.0, 1.0);
        if (!Double.isFinite(deltaTicks) || deltaTicks <= 0.0) {
            return safe;
        }
        double target = usingItem ? 0.0 : 1.0;
        double rate = usingItem ? (1.0 / 3.0) : (1.0 / 4.0);
        double maxStep = deltaTicks * rate;
        double diff = target - safe;
        if (Math.abs(diff) <= maxStep + 1.0e-12) {
            return target;
        }
        return CompatMath.clamp(safe + Math.copySign(maxStep, diff), 0.0, 1.0);
    }

    private static double finite(double value) {
        return Double.isFinite(value) ? value : 0.0;
    }

    private static double unscale(double value, double invW) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        double scaled = value * invW;
        return Double.isFinite(scaled) ? CompatMath.clamp(scaled, -100.0, 100.0) : 0.0;
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        double t = CompatMath.clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private StruggleFirstPerson() {}
}
