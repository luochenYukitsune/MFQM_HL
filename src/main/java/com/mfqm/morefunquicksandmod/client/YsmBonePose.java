package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;

/**
 * Pure-Java 14-joint articulated skeletal pose math for Yes Steve Model (YSM) 2.6.5.
 *
 * <p>YSM 2.6.5 local bone frame: {@code +Y = UP}, {@code -Z = FRONT}, {@code +X = PLAYER RIGHT},
 * {@code -X = PLAYER LEFT}, with Euler rotation {@code Quaternionf.rotateZYX(rotZ, rotY, rotX)} in radians.
 * Relative to vanilla {@code ModelPart} ({@code scale(-1, -1, 1)}):
 * {@code ysmRotX = -vanillaRotX}, {@code ysmRotY = -vanillaRotY}, {@code ysmRotZ = +vanillaRotZ}.
 *
 * <p>All 15 rotation vectors in {@link Frame} (the 14 torso/limb targets and {@link Frame#headAdditive()})
 * are unscaled full-strength pose deltas (derived by unscaling {@link StrugglePose.BodyPose} by
 * {@code 1 / weight}) so {@link #blendToTarget}, {@link #blendShoulderZ}, and {@link #blendAdditive}
 * perform exact linear blending via {@link Frame#weight()} without {@code w^2} sag.
 * Only {@link Frame#allBodyPosY()} remains pre-scaled by {@code weight} in model pixels so
 * {@link #blendPosY} linearly replaces native vertical offsets without double-stacking or {@code w^2} sag.
 */
public final class YsmBonePose {
    public record Vec3(double x, double y, double z) {
        public static final Vec3 ZERO = new Vec3(0.0, 0.0, 0.0);
    }

    public record Frame(
            double weight,
            double allBodyPosY, // model pixels (+Y UP), capped [-1.50, 1.40]
            Vec3 upBody,        // 60% torso baseline (or 100% if UpperBody absent; style-modulated with pulse)
            Vec3 upperBody,     // 40% torso baseline (style-modulated with pulse)
            Vec3 headAdditive,  // unscaled additive delta on top of YSM head look (applied via blendAdditive(..., weight))
            Vec3 rightArm,
            Vec3 rightForeArm,
            Vec3 rightHand,
            Vec3 leftArm,
            Vec3 leftForeArm,
            Vec3 leftHand,
            Vec3 rightLeg,
            Vec3 rightLowerLeg,
            Vec3 rightFoot,
            Vec3 leftLeg,
            Vec3 leftLowerLeg,
            Vec3 leftFoot
    ) {
        public static final Frame ZERO = new Frame(
                0.0, 0.0,
                Vec3.ZERO, Vec3.ZERO, Vec3.ZERO,
                Vec3.ZERO, Vec3.ZERO, Vec3.ZERO,
                Vec3.ZERO, Vec3.ZERO, Vec3.ZERO,
                Vec3.ZERO, Vec3.ZERO, Vec3.ZERO,
                Vec3.ZERO, Vec3.ZERO, Vec3.ZERO
        );

        public boolean isZero() {
            return !Double.isFinite(weight) || weight <= 1.0e-4;
        }
    }

    /**
     * Converts a vanilla-frame {@link StrugglePose.BodyPose} and {@link StrugglePose.MaterialFeel}
     * into a full 14-joint articulated YSM 2.6.5 skeletal pose frame using neutral action context,
     * {@link StrugglePose.Style#KNEE_YANK}, and no idle vignette.
     */
    public static Frame fromBodyPose(StrugglePose.BodyPose pose, StrugglePose.MaterialFeel feel) {
        return fromBodyPose(pose, feel, StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK, null, 0.0);
    }

    /**
     * Converts a vanilla-frame {@link StrugglePose.BodyPose}, {@link StrugglePose.MaterialFeel},
     * and {@link StrugglePose.ActionContext} into a full 14-joint articulated YSM 2.6.5 skeletal pose frame
     * using {@link StrugglePose.Style#KNEE_YANK} and no idle vignette.
     */
    public static Frame fromBodyPose(
            StrugglePose.BodyPose pose,
            StrugglePose.MaterialFeel feel,
            StrugglePose.ActionContext action
    ) {
        return fromBodyPose(pose, feel, action, StrugglePose.Style.KNEE_YANK, null, 0.0);
    }

    /**
     * Converts a vanilla-frame {@link StrugglePose.BodyPose}, {@link StrugglePose.MaterialFeel},
     * {@link StrugglePose.ActionContext}, and {@link StrugglePose.Style} into a full 14-joint articulated
     * YSM 2.6.5 skeletal pose frame with no idle vignette. All 18 style-specific 14-joint offsets scale cleanly
     * by {@code pulse} (invariant at {@code pulse == 0}) and remain unscaled by blend weight {@code w}.
     */
    public static Frame fromBodyPose(
            StrugglePose.BodyPose pose,
            StrugglePose.MaterialFeel feel,
            StrugglePose.ActionContext action,
            StrugglePose.Style style
    ) {
        return fromBodyPose(pose, feel, action, style, null, 0.0);
    }

    /**
     * Converts a vanilla-frame {@link StrugglePose.BodyPose}, {@link StrugglePose.MaterialFeel},
     * {@link StrugglePose.ActionContext}, {@link StrugglePose.Style}, and living trapped-idle vignette
     * ({@link StrugglePose.IdleAct}) into a full 14-joint articulated YSM 2.6.5 skeletal pose frame.
     *
     * <p>All 18 style-specific 14-joint offsets scale cleanly by {@code pulse} (invariant at {@code pulse == 0}),
     * all 10 idle vignette offsets gate cleanly to exact {@code 0.0} when {@code idleAct == null}, non-finite,
     * {@code idleStrength <= 1e-5}, crouching, being rescued, or actively struggling, and every rotational target
     * remains strictly unscaled by blend weight {@code w}.
     */
    public static Frame fromBodyPose(
            StrugglePose.BodyPose pose,
            StrugglePose.MaterialFeel feel,
            StrugglePose.ActionContext action,
            StrugglePose.Style style,
            StrugglePose.IdleAct idleAct,
            double idleActStrength
    ) {
        if (pose == null || pose.stage() == null || pose.stage() == StrugglePose.Stage.NONE
                || !Double.isFinite(pose.weight()) || pose.weight() <= 1.0e-4) {
            return Frame.ZERO;
        }

        StrugglePose.Stage stage = pose.stage();
        StrugglePose.MaterialFeel safeFeel = feel == null ? StrugglePose.MaterialFeel.GRANULAR : feel;
        StrugglePose.ActionContext ctx = action == null ? StrugglePose.ActionContext.NEUTRAL : action;
        StrugglePose.Style safeStyle = style == null ? StrugglePose.Style.KNEE_YANK : style;
        double w = CompatMath.clamp(pose.weight(), 0.0, 1.0);
        double invW = 1.0 / w;
        double pulse = CompatMath.clamp(finiteOrZero(pose.pulse()), 0.0, 1.0);

        // Sanitize multi-directional movement & action channels (strictly finite and unscaled by w).
        double rawFwd = Double.isFinite(ctx.moveForward()) ? CompatMath.clamp(ctx.moveForward(), -1.0, 1.0) : 0.0;
        double rawStrafe = Double.isFinite(ctx.moveStrafe()) ? CompatMath.clamp(ctx.moveStrafe(), -1.0, 1.0) : 0.0;
        double rawMag = Math.hypot(rawFwd, rawStrafe);
        double normFwd = rawMag > 1.0 ? rawFwd / rawMag : rawFwd;
        double normStrafe = rawMag > 1.0 ? rawStrafe / rawMag : rawStrafe;
        double back = Math.max(0.0, -normFwd);
        double strafeRight = Math.max(0.0, normStrafe); // D (+1)
        double strafeLeft = Math.max(0.0, -normStrafe); // A (-1)
        double sprint = Double.isFinite(ctx.sprint()) ? CompatMath.clamp(ctx.sprint(), 0.0, 1.0) : 0.0;
        double jumpStrain = Double.isFinite(ctx.jumpStrain()) ? CompatMath.clamp(ctx.jumpStrain(), 0.0, 1.0) : 0.0;
        double crouch = Double.isFinite(ctx.crouch()) ? CompatMath.clamp(ctx.crouch(), 0.0, 1.0) : 0.0;
        double rescue = Double.isFinite(ctx.rescue()) ? CompatMath.clamp(ctx.rescue(), 0.0, 1.0) : 0.0;
        double flinch = Double.isFinite(ctx.hurtFlinch()) ? CompatMath.clamp(ctx.hurtFlinch(), 0.0, 1.0) : 0.0;
        double rawIdleStrength = (idleAct == null || !Double.isFinite(idleActStrength))
                ? 0.0
                : CompatMath.clamp(idleActStrength, 0.0, 1.0)
                        * (1.0 - crouch)
                        * (1.0 - Math.min(1.0, rescue * 2.0))
                        * (1.0 - Math.min(1.0, pulse * 2.5));
        double idleStrength = rawIdleStrength > 1.0e-5 ? rawIdleStrength : 0.0;
        StrugglePose.IdleAct safeIdleAct = idleStrength > 0.0 ? idleAct : null;

        // 1. Torso (unscaled, 60% UpBody / 40% UpperBody baseline modulated smoothly by active style pulse and idle act)
        //    and expressive AllBody vertical heave (scaled by w).
        double tx = CompatMath.clamp(-unscale(pose.bodyPitch(), invW), -0.68, 0.68);
        double ty = CompatMath.clamp(-unscale(pose.bodyYaw(), invW), -0.80, 0.80);
        double tz = CompatMath.clamp(unscale(pose.bodyRoll(), invW), -0.48, 0.48);
        double upXFrac = 0.60;
        double upYFrac = 0.60;
        double rollShear = 0.0;
        double upperPitchDelta = 0.0;
        double stylePosY = 0.0;
        if (pulse > 0.0) {
            switch (safeStyle) {
                case BOTH_ARMS_HEAVE -> {
                    upXFrac = lerp(0.60, 0.45, pulse);
                    stylePosY = 0.22 * pulse;
                }
                case TORSO_WRENCH -> {
                    upYFrac = lerp(0.60, 0.42, pulse);
                    rollShear = CompatMath.clamp((0.14 * tz + 0.08 * ty) * pulse, -0.18, 0.18);
                }
                case HEEL_DRAG_PULL -> upXFrac = lerp(0.60, 0.70, pulse);
                case FRANTIC_THRASH -> stylePosY = 0.18 * pulse;
                case EXHAUSTED_SLUMP_PULL -> {
                    upperPitchDelta = -0.14 * pulse;
                    stylePosY = -0.24 * pulse * (1.0 - rescue);
                }
                case BREASTSTROKE_SWEEP -> {
                    upXFrac = lerp(0.60, 0.52, pulse);
                    stylePosY = 0.14 * pulse;
                }
                case CROSS_REACH_LUNGE -> {
                    upXFrac = lerp(0.60, 0.48, pulse);
                    upYFrac = lerp(0.60, 0.38, pulse);
                    rollShear = CompatMath.clamp((-0.12 * tz + 0.14 * ty) * pulse, -0.18, 0.18);
                }
                case HIGH_FLAIL_REACH -> {
                    upXFrac = lerp(0.60, 0.46, pulse);
                    stylePosY = 0.28 * pulse;
                }
                case CROUCH_SPRING_SURGE -> {
                    double surgeDrive = CompatMath.clamp(tx / 0.35, -1.0, 1.0);
                    upXFrac = lerp(0.60, 0.50, pulse);
                    double rawSurgePosY = (-0.12 + 0.36 * surgeDrive) * pulse;
                    stylePosY = rawSurgePosY < 0.0 ? rawSurgePosY * (1.0 - rescue) : rawSurgePosY;
                }
                case BACK_ARCH_THRUST -> {
                    upXFrac = lerp(0.60, 0.35, pulse);
                    upperPitchDelta = 0.12 * pulse;
                    stylePosY = 0.24 * pulse;
                }
                case TRIPLE_STUTTER_TUG -> {
                    upYFrac = lerp(0.60, 0.50, pulse);
                    stylePosY = 0.12 * pulse;
                }
                case SHOULDER_SHOVE_ROLL -> {
                    upXFrac = lerp(0.60, 0.50, pulse);
                    upYFrac = lerp(0.60, 0.45, pulse);
                    rollShear = CompatMath.clamp((0.32 * tz + 0.12 * ty) * pulse, -0.22, 0.22);
                    stylePosY = -0.10 * pulse * (1.0 - rescue);
                }
                case DESPERATE_CLIMB_SCRAMBLE -> {
                    upXFrac = lerp(0.60, 0.54, pulse);
                    stylePosY = 0.20 * pulse;
                }
                default -> {
                    // Baseline 60/40 torso split and zero extra vertical heave.
                }
            }
        }
        double idlePosY = 0.0;
        if (safeIdleAct != null) {
            switch (safeIdleAct) {
                case SCAN_FOR_HELP -> {
                    upYFrac = lerp(upYFrac, 0.46, idleStrength);
                    idlePosY = 0.10 * idleStrength;
                }
                case TEST_FOOT_TUG -> {
                    upXFrac = lerp(upXFrac, 0.68, idleStrength);
                    idlePosY = 0.08 * idleStrength;
                }
                case BALANCE_WINDMILL -> {
                    rollShear = CompatMath.clamp(rollShear + 0.16 * tz * idleStrength, -0.22, 0.22);
                    idlePosY = -0.08 * idleStrength;
                }
                case SURFACE_PAT_CHECK -> {
                    upXFrac = lerp(upXFrac, 0.48, idleStrength);
                    idlePosY = -0.10 * idleStrength;
                }
                case EXHAUSTED_SLUMP_SIGH -> {
                    upperPitchDelta -= 0.16 * idleStrength;
                    idlePosY = -0.20 * idleStrength;
                }
                case SHOULDER_TWIST_TEST -> {
                    upYFrac = lerp(upYFrac, 0.38, idleStrength);
                    rollShear = CompatMath.clamp(rollShear + (0.20 * tz + 0.14 * ty) * idleStrength, -0.22, 0.22);
                }
                case WIPE_OR_SHIELD_FACE -> {
                    upYFrac = lerp(upYFrac, 0.52, idleStrength);
                    rollShear = CompatMath.clamp(rollShear - 0.10 * ty * idleStrength, -0.22, 0.22);
                }
                case DESPERATE_WAVE_UP -> {
                    upXFrac = lerp(upXFrac, 0.45, idleStrength);
                    idlePosY = 0.18 * idleStrength;
                }
                case WEB_SHIVER_PICK -> upperPitchDelta -= 0.06 * idleStrength;
                case ANKLE_SHIFT_ROCK -> {
                    rollShear = CompatMath.clamp(rollShear - 0.14 * tz * idleStrength, -0.22, 0.22);
                    idlePosY = 0.06 * idleStrength;
                }
            }
        }
        double upX = tx * upXFrac;
        double upperX = upperPitchDelta != 0.0
                ? CompatMath.clamp(tx * (1.0 - upXFrac) + upperPitchDelta, -0.44, 0.46)
                : tx * (1.0 - upXFrac);
        Vec3 upBody = new Vec3(upX, ty * upYFrac, tz * 0.60 + rollShear);
        Vec3 upperBody = new Vec3(upperX, ty * (1.0 - upYFrac), tz * 0.40 - rollShear);
        // StrugglePose.bodyBobY already includes crouch squat (-0.040 * crouch * (1 - rescue)) and rescue lift (+0.055 * rescue).
        // Add only a calibrated refinement so pure crouch lands near geometric leg squat shortening (~-0.97 px grounded)
        // and rescue cancels crouch drop completely across all ageTicks and material feels.
        double rawPosY = unscale(pose.bodyBobY(), invW) * 18.0
                - 0.25 * crouch * (1.0 - rescue)
                + 0.30 * rescue
                + stylePosY
                + idlePosY;
        double allBodyPosY = CompatMath.clamp(rawPosY, -1.50, 1.40) * w;

        // 2. Head additive offset (unscaled; applied via blendAdditive(..., frame.weight()) so live mouse look stays responsive without w^2 sag).
        Vec3 headAdditive = new Vec3(
                CompatMath.clamp(-unscale(pose.headPitch(), invW) * 0.82, -0.75, 0.75),
                CompatMath.clamp(-unscale(pose.headYaw(), invW) * 0.75, -0.65, 0.65),
                CompatMath.clamp(unscale(pose.headRoll(), invW) * 0.90, -0.52, 0.52)
        );

        // 3. Shoulders (moderate rotZ below horizontal to preserve wide bind poses such as Wine Fox +-18 deg).
        Vec3 rightArm = armTarget(pose.rightArmPitch(), pose.rightArmYaw(), pose.rightArmRoll(), invW, stage);
        Vec3 leftArm = armTarget(pose.leftArmPitch(), pose.leftArmYaw(), pose.leftArmRoll(), invW, stage);
        if (safeIdleAct == StrugglePose.IdleAct.SCAN_FOR_HELP) {
            rightArm = applyScanShoulder(true, rightArm, headAdditive.y(), idleStrength, stage);
            leftArm = applyScanShoulder(false, leftArm, headAdditive.y(), idleStrength, stage);
        }

        // 4. Elbows (rotX strictly >= 0: natural forward-up flexion; never hyperextends backward).
        Vec3 rightForeArm = foreArmTarget(true, rightArm.x(), leftArm.x(), tx, ty, tz, headAdditive.y(), pulse,
                back, strafeRight, strafeLeft, sprint, jumpStrain, crouch, rescue, flinch,
                stage, safeFeel, safeStyle, safeIdleAct, idleStrength);
        Vec3 leftForeArm = foreArmTarget(false, leftArm.x(), rightArm.x(), tx, ty, tz, headAdditive.y(), pulse,
                back, strafeLeft, strafeRight, sprint, jumpStrain, crouch, rescue, flinch,
                stage, safeFeel, safeStyle, safeIdleAct, idleStrength);

        // 5. Hands (expressive wrist pitch in [-0.26, +0.36] and flick synced to pulse, stage, action context, and idle act).
        Vec3 rightHand = handTarget(true, rightArm.x(), leftArm.x(), tx, ty, tz, pulse,
                back, strafeRight, strafeLeft, sprint, jumpStrain, crouch, rescue, flinch,
                stage, safeFeel, safeStyle, safeIdleAct, idleStrength);
        Vec3 leftHand = handTarget(false, leftArm.x(), rightArm.x(), tx, ty, tz, pulse,
                back, strafeLeft, strafeRight, sprint, jumpStrain, crouch, rescue, flinch,
                stage, safeFeel, safeStyle, safeIdleAct, idleStrength);

        // 6. Hips: drive high-knee vertical upward pull from legLift while keeping the bracing leg planted (no forward kick).
        double rightLift = CompatMath.clamp(unscale(pose.rightLegLift(), invW), 0.0, 1.0);
        double leftLift = CompatMath.clamp(unscale(pose.leftLegLift(), invW), 0.0, 1.0);
        double avgArmX = 0.5 * (rightArm.x() + leftArm.x());
        double immersionDeep = smoothstep(0.45, 0.82, avgArmX);
        double kneeFlexDeep = smoothstep(0.20, 0.40, avgArmX);
        Vec3 rightLeg = legTarget(true, pose.rightLegPitch(), pose.rightLegRoll(), rightLift, leftLift, tz, invW,
                immersionDeep, pulse, strafeRight, crouch, rescue, stage, safeStyle, safeIdleAct, idleStrength);
        Vec3 leftLeg = legTarget(false, pose.leftLegPitch(), pose.leftLegRoll(), leftLift, rightLift, tz, invW,
                immersionDeep, pulse, strafeLeft, crouch, rescue, stage, safeStyle, safeIdleAct, idleStrength);

        // 7. Knees (rotX strictly <= 0): deep ~1.90x backward shin tuck keeps the foot directly beneath the hip for pure vertical lift.
        Vec3 rightLowerLeg = lowerLegTarget(true, rightLeg.x(), rightLift, leftLift, tz, immersionDeep, kneeFlexDeep, pulse,
                jumpStrain, crouch, rescue, stage, safeFeel, safeStyle, safeIdleAct, idleStrength);
        Vec3 leftLowerLeg = lowerLegTarget(false, leftLeg.x(), leftLift, rightLift, tz, immersionDeep, kneeFlexDeep, pulse,
                jumpStrain, crouch, rescue, stage, safeFeel, safeStyle, safeIdleAct, idleStrength);

        // 8. Ankles (-rotX points toe downward under adhesive drag; +rotX flattens the bracing sole on the floor).
        Vec3 rightFoot = footTarget(true, rightLeg.x(), rightLift, leftLift, tz, immersionDeep, pulse, crouch, rescue,
                stage, safeFeel, safeStyle, safeIdleAct, idleStrength);
        Vec3 leftFoot = footTarget(false, leftLeg.x(), leftLift, rightLift, tz, immersionDeep, pulse, crouch, rescue,
                stage, safeFeel, safeStyle, safeIdleAct, idleStrength);

        return new Frame(
                w, allBodyPosY,
                upBody, upperBody, headAdditive,
                rightArm, rightForeArm, rightHand,
                leftArm, leftForeArm, leftHand,
                rightLeg, rightLowerLeg, rightFoot,
                leftLeg, leftLowerLeg, leftFoot
        );
    }

    /**
     * Linearly blends a bone's current animated rotation toward {@code bind + targetDelta},
     * preserving non-zero model bind poses (such as Wine Fox's arms and 21_saint's 22.5-degree heels).
     */
    public static float blendToTarget(float current, float bind, double targetDelta, double weight) {
        double safeBind = Float.isFinite(bind) ? (double) bind : 0.0;
        return blendToTargetDouble(current, safeBind, targetDelta, weight);
    }

    /**
     * Blends shoulder {@code rotZ} while smoothly attenuating downward bind-pose {@code bindZ} by
     * {@code clamp(cos(targetArmRotX), 0, 1)} as the arm rises toward and past horizontal, preventing
     * non-zero downward shoulder bind poses (e.g. Wine Fox's +-18 deg) from angling arms inward overhead.
     */
    public static float blendShoulderZ(
            float current,
            float bindZ,
            double targetArmRotX,
            double targetDeltaZ,
            double weight
    ) {
        double safeRotX = Double.isFinite(targetArmRotX)
                ? CompatMath.clamp(targetArmRotX, -Math.PI, Math.PI)
                : 0.0;
        double bindScale = CompatMath.clamp(Math.cos(safeRotX), 0.0, 1.0);
        double safeBindZ = Float.isFinite(bindZ) ? (double) bindZ : 0.0;
        return blendToTargetDouble(current, safeBindZ * bindScale, targetDeltaZ, weight);
    }

    /**
     * Applies a weighted additive rotation delta on top of a bone's current animated value
     * (used to layer subtle struggle offsets over live head mouse look).
     */
    public static float blendAdditive(float current, double delta, double weight) {
        double c = Float.isFinite(current) ? (double) current : 0.0;
        double w = Double.isFinite(weight) ? CompatMath.clamp(weight, 0.0, 1.0) : 0.0;
        if (w <= 0.0) {
            return (float) c;
        }
        double d = Double.isFinite(delta) ? delta : 0.0;
        double result = c + d * w;
        return toFiniteFloat(result, (float) c);
    }

    /**
     * Linearly blends {@code AllBody.posY} from its current animated offset toward the trapped vertical offset.
     * Because {@code weightedPosY} is already pre-scaled by {@code weight}, {@code current * (1 - w) + weightedPosY}
     * smoothly replaces YSM's native {@code sneak} drop without double-stacking underground or introducing {@code w^2} sag.
     */
    public static float blendPosY(float current, double weightedPosY, double weight) {
        double c = Float.isFinite(current) ? (double) current : 0.0;
        double w = Double.isFinite(weight) ? CompatMath.clamp(weight, 0.0, 1.0) : 0.0;
        if (w <= 0.0) {
            return (float) c;
        }
        double targetWeighted = Double.isFinite(weightedPosY) ? weightedPosY : 0.0;
        double result = c * (1.0 - w) + targetWeighted;
        return toFiniteFloat(result, (float) c);
    }

    private static float blendToTargetDouble(float current, double effectiveBind, double targetDelta, double weight) {
        double c = Float.isFinite(current) ? (double) current : 0.0;
        double w = Double.isFinite(weight) ? CompatMath.clamp(weight, 0.0, 1.0) : 0.0;
        if (w <= 0.0) {
            return (float) c;
        }
        double d = Double.isFinite(targetDelta) ? targetDelta : 0.0;
        double target = effectiveBind + d;
        double result = c * (1.0 - w) + target * w;
        return toFiniteFloat(result, (float) c);
    }

    private static Vec3 armTarget(
            double vanillaPitch,
            double vanillaYaw,
            double vanillaRoll,
            double invW,
            StrugglePose.Stage stage
    ) {
        double rotX = CompatMath.clamp(-unscale(vanillaPitch, invW), -0.85, 3.05);
        double rotY = CompatMath.clamp(-unscale(vanillaYaw, invW), -0.65, 0.65);
        // Below horizontal, models like Wine Fox already carry +-18 deg downward bindZ; attenuate rotZ delta to 0.65x
        // while keeping full 1.0x outward splay overhead where blendShoulderZ attenuates bindZ cleanly to zero.
        double zScale = stage == StrugglePose.Stage.WEB
                ? 0.85
                : (1.0 - 0.35 * CompatMath.clamp(Math.cos(CompatMath.clamp(rotX, -Math.PI, Math.PI)), 0.0, 1.0));
        double rotZ = CompatMath.clamp(unscale(vanillaRoll, invW) * zScale, -0.65, 0.65);
        return new Vec3(rotX, rotY, rotZ);
    }

    private static Vec3 applyScanShoulder(
            boolean isRight,
            Vec3 arm,
            double headYawYsm,
            double idleStrength,
            StrugglePose.Stage stage
    ) {
        double sideSign = isRight ? 1.0 : -1.0;
        double sideHead = Math.max(0.0, CompatMath.clamp(sideSign * (-headYawYsm) / 0.35, -1.0, 1.0));
        double rotX = CompatMath.clamp(arm.x() + (0.08 + 0.08 * sideHead) * idleStrength, -0.85, 3.05);
        double yawScale = stage == StrugglePose.Stage.WEB ? 0.25 : 1.0;
        double rotY = CompatMath.clamp(
                arm.y() - sideSign * (0.04 + 0.06 * sideHead) * yawScale * idleStrength,
                -0.65, 0.65
        );
        return new Vec3(rotX, rotY, arm.z());
    }

    private static Vec3 foreArmTarget(
            boolean isRight,
            double thisArmX,
            double otherArmX,
            double bodyPitchYsm,
            double bodyYawYsm,
            double bodyRollYsm,
            double headYawYsm,
            double pulse,
            double back,
            double thisSideStrafe,
            double oppSideStrafe,
            double sprint,
            double jumpStrain,
            double crouch,
            double rescue,
            double flinch,
            StrugglePose.Stage stage,
            StrugglePose.MaterialFeel feel,
            StrugglePose.Style style,
            StrugglePose.IdleAct idleAct,
            double idleStrength
    ) {
        double sideSign = isRight ? 1.0 : -1.0;
        double armDiff = thisArmX - otherArmX;
        double feelFlex = feelElbowFlex(feel);
        double bend;
        double foreYaw;
        double foreRoll;

        switch (stage) {
            case STICKY_BOARD -> {
                double reach = CompatMath.clamp(armDiff / 0.85, -1.0, 1.0);
                double posReach = Math.max(0.0, reach);
                double negReach = Math.max(0.0, -reach);
                double depthBridge = 0.20 * smoothstep(0.20, 0.55, thisArmX) * (1.0 - 0.60 * posReach);
                double baseBend = 0.32 + depthBridge + 0.08 * pulse * feelFlex;
                bend = CompatMath.clamp(
                        baseBend
                                - 0.22 * posReach * (0.45 + 0.55 * pulse)
                                + 0.36 * negReach * feelFlex,
                        0.18, 0.82
                );
                foreYaw = sideSign * CompatMath.clamp(0.05 + 0.07 * negReach * pulse, 0.0, 0.14);
                foreRoll = -sideSign * (0.06 + 0.05 * pulse);
            }
            case SHALLOW, WAIST, CHEST, SUBMERGED -> {
                double avgArmX = 0.5 * (thisArmX + otherArmX);
                double wDeep = smoothstep(0.45, 0.82, avgArmX);
                double wSub = smoothstep(1.62, 1.94, avgArmX);
                double wShallow = 1.0 - wDeep;
                double wStroke = wDeep * (1.0 - wSub);

                double reachSh = CompatMath.clamp(armDiff / 0.85, -1.0, 1.0);
                double posSh = Math.max(0.0, reachSh);
                double negSh = Math.max(0.0, -reachSh);
                double depthBridgeSh = 0.20 * smoothstep(0.20, 0.55, thisArmX) * (1.0 - 0.60 * posSh);
                double bendSh = CompatMath.clamp(
                        0.32 + depthBridgeSh + 0.08 * pulse * feelFlex
                                - 0.22 * posSh * (0.45 + 0.55 * pulse)
                                + 0.36 * negSh * feelFlex,
                        0.18, 0.82
                );
                double yawSh = sideSign * CompatMath.clamp(0.05 + 0.07 * negSh * pulse, 0.0, 0.14);
                double rollSh = -sideSign * (0.06 + 0.05 * pulse);

                double reachSt = CompatMath.clamp(armDiff / 1.0, -1.0, 1.0);
                double posSt = Math.max(0.0, reachSt);
                double negSt = Math.max(0.0, -reachSt);
                double depthRise = smoothstep(0.45, 0.90, thisArmX);
                double overheadEase = smoothstep(1.35, 2.05, thisArmX);
                double bendSt = CompatMath.clamp(
                        (0.54 + 0.12 * depthRise - 0.14 * overheadEase) * feelFlex + 0.08 * pulse
                                - 0.30 * posSt * (0.50 + 0.50 * pulse)
                                + 0.42 * negSt * feelFlex,
                        0.25, 1.18
                );
                double yawSt = sideSign * CompatMath.clamp(0.06 + 0.12 * negSt + 0.02 * pulse, 0.0, 0.20);
                double rollSt = -sideSign * (0.05 + 0.06 * negSt);

                double reachSu = CompatMath.clamp(armDiff / 0.60, -1.0, 1.0);
                double posSu = Math.max(0.0, reachSu);
                double negSu = Math.max(0.0, -reachSu);
                double tremorRipple = 0.055 * Math.sin(armDiff * 5.0 + (-sideSign * bodyRollYsm) * 6.0);
                double bendSu = CompatMath.clamp(
                        0.44 * feelFlex + 0.06 * pulse
                                - 0.22 * posSu * (0.45 + 0.55 * pulse)
                                + 0.28 * negSu * (0.45 + 0.55 * pulse) * feelFlex
                                + tremorRipple,
                        0.22, 0.78
                );
                double yawSu = sideSign * CompatMath.clamp(0.06 + 0.08 * negSu - 0.03 * posSu, 0.0, 0.16);
                double rollSu = -sideSign * (0.03 + 0.04 * pulse);

                bend = wShallow * bendSh + wStroke * bendSt + wSub * bendSu;
                foreYaw = wShallow * yawSh + wStroke * yawSt + wSub * yawSu;
                foreRoll = wShallow * rollSh + wStroke * rollSt + wSub * rollSu;
            }
            case WEB -> {
                double tug = CompatMath.clamp(armDiff / 0.45, -1.0, 1.0);
                bend = CompatMath.clamp(
                        0.96 + 0.16 * pulse * feelFlex - 0.08 * tug
                                + 0.06 * CompatMath.clamp(thisArmX - 0.74, -0.30, 0.50),
                        0.88, 1.26
                );
                foreYaw = sideSign * CompatMath.clamp(0.22 + 0.04 * pulse - 0.02 * tug, 0.18, 0.28);
                foreRoll = -sideSign * (0.09 + 0.04 * pulse);
            }
            default -> {
                return Vec3.ZERO;
            }
        }

        double styleBend = 0.0;
        double styleYaw = 0.0;
        double styleRoll = 0.0;
        double minBend = 0.10;
        double maxForeRoll = 0.22;
        if (pulse > 0.0) {
            switch (style) {
                case BOTH_ARMS_HEAVE -> {
                    styleBend = 0.26 * pulse;
                    styleRoll = -sideSign * 0.06 * pulse;
                }
                case TORSO_WRENCH -> {
                    double twistAsym = CompatMath.clamp(sideSign * (-bodyYawYsm) / 0.45, -1.0, 1.0);
                    styleBend = (0.10 + 0.16 * twistAsym) * pulse;
                    styleYaw = sideSign * (0.06 + 0.04 * twistAsym) * pulse;
                    styleRoll = -sideSign * 0.05 * pulse;
                }
                case DOUBLE_JERK -> {
                    styleBend = 0.28 * pulse;
                    styleYaw = sideSign * 0.04 * pulse;
                    styleRoll = -sideSign * 0.04 * pulse;
                }
                case SURFACE_CLAW -> {
                    double clawReach = CompatMath.clamp(armDiff / 0.25, -1.0, 1.0);
                    double clawLead = Math.max(0.0, clawReach);
                    double clawTrail = Math.max(0.0, -clawReach);
                    styleBend = (-0.24 * clawLead + 0.22 * clawTrail) * pulse;
                    minBend = lerp(0.10, 0.08, pulse);
                }
                case HEEL_DRAG_PULL -> styleBend = 0.14 * pulse;
                case LATERAL_PRY -> {
                    double pryDiff = CompatMath.clamp(armDiff / 0.28, -1.0, 1.0);
                    double highArm = Math.max(0.0, pryDiff);
                    double lowArm = Math.max(0.0, -pryDiff);
                    styleBend = (0.26 * highArm - 0.18 * lowArm) * pulse;
                    styleRoll = -sideSign * 0.06 * lowArm * pulse;
                }
                case FRANTIC_THRASH -> {
                    styleBend = 0.24 * pulse;
                    styleYaw = sideSign * 0.04 * pulse;
                    styleRoll = -sideSign * 0.06 * pulse;
                }
                case EXHAUSTED_SLUMP_PULL -> {
                    styleBend = -0.18 * pulse;
                    if (stage != StrugglePose.Stage.WEB) {
                        foreYaw *= (1.0 - 0.25 * pulse);
                        foreRoll *= (1.0 - 0.30 * pulse);
                    }
                    minBend = lerp(0.10, 0.06, pulse);
                }
                case SILK_RIP_SHRED -> {
                    styleBend = 0.24 * pulse;
                    styleYaw = -sideSign * 0.04 * pulse;
                    styleRoll = -sideSign * 0.14 * pulse;
                    maxForeRoll = lerp(0.22, 0.28, pulse);
                }
                case BREASTSTROKE_SWEEP -> {
                    styleBend = 0.16 * pulse;
                    styleYaw = -sideSign * 0.12 * pulse;
                    styleRoll = -sideSign * 0.16 * pulse;
                    maxForeRoll = lerp(0.22, 0.28, pulse);
                }
                case CROSS_REACH_LUNGE -> {
                    double lungeReach = CompatMath.clamp(armDiff / 0.28, -1.0, 1.0);
                    double leadArm = Math.max(0.0, lungeReach);
                    double trailArm = Math.max(0.0, -lungeReach);
                    styleBend = (-0.28 * leadArm + 0.38 * trailArm) * pulse;
                    styleYaw = sideSign * (-0.06 * leadArm + 0.10 * trailArm) * pulse;
                    styleRoll = -sideSign * (0.04 * leadArm + 0.08 * trailArm) * pulse;
                    minBend = lerp(0.10, 0.06, pulse);
                }
                case HIGH_FLAIL_REACH -> {
                    styleBend = -0.22 * pulse;
                    styleYaw = -sideSign * 0.08 * pulse;
                    styleRoll = -sideSign * 0.08 * pulse;
                    minBend = lerp(0.10, 0.08, pulse);
                }
                case CROUCH_SPRING_SURGE -> {
                    double surgeDrive = CompatMath.clamp(bodyPitchYsm / 0.35, -1.0, 1.0);
                    styleBend = (0.32 - 0.10 * surgeDrive) * pulse;
                    styleYaw = sideSign * 0.08 * pulse;
                    styleRoll = -sideSign * 0.04 * pulse;
                }
                case BACK_ARCH_THRUST -> {
                    styleBend = -0.14 * pulse;
                    styleYaw = -sideSign * 0.10 * pulse;
                    styleRoll = sideSign * 0.06 * pulse;
                    minBend = lerp(0.10, 0.08, pulse);
                }
                case TRIPLE_STUTTER_TUG -> {
                    styleBend = 0.36 * pulse;
                    styleYaw = sideSign * 0.10 * pulse;
                    styleRoll = -sideSign * 0.08 * pulse;
                }
                case SHOULDER_SHOVE_ROLL -> {
                    double shoveDiff = CompatMath.clamp(armDiff / 0.28, -1.0, 1.0);
                    double highCounter = Math.max(0.0, shoveDiff);
                    double lowRam = Math.max(0.0, -shoveDiff);
                    styleBend = (-0.16 * highCounter + 0.34 * lowRam) * pulse;
                    styleYaw = sideSign * (-0.08 * highCounter + 0.12 * lowRam) * pulse;
                    styleRoll = -sideSign * 0.14 * highCounter * pulse;
                    minBend = lerp(0.10, 0.08, pulse);
                    maxForeRoll = lerp(0.22, 0.28, pulse);
                }
                case DESPERATE_CLIMB_SCRAMBLE -> {
                    double climbDiff = CompatMath.clamp(armDiff / 0.25, -1.0, 1.0);
                    double highClimb = Math.max(0.0, climbDiff);
                    double pullClimb = Math.max(0.0, -climbDiff);
                    styleBend = (0.14 * highClimb + 0.34 * pullClimb) * pulse;
                    styleYaw = sideSign * (0.04 * highClimb + 0.08 * pullClimb) * pulse;
                    styleRoll = -sideSign * 0.08 * pulse;
                }
                default -> {
                    // KNEE_YANK baseline: zero extra delta.
                }
            }
        }

        double idleBend = 0.0;
        double idleYaw = 0.0;
        double idleRoll = 0.0;
        if (idleAct != null && idleStrength > 0.0) {
            switch (idleAct) {
                case SCAN_FOR_HELP -> {
                    double searchLead = Math.max(0.0, CompatMath.clamp(armDiff / 0.25, -1.0, 1.0));
                    double headTurn = Math.max(0.0, CompatMath.clamp(-sideSign * headYawYsm / 0.35, -1.0, 1.0));
                    idleBend = (0.14 + 0.20 * Math.max(searchLead, headTurn)) * idleStrength;
                    idleYaw = sideSign * (0.06 + 0.06 * searchLead) * idleStrength;
                }
                case TEST_FOOT_TUG -> idleBend = 0.12 * idleStrength;
                case BALANCE_WINDMILL -> {
                    idleBend = -0.22 * idleStrength;
                    idleYaw = -sideSign * 0.12 * idleStrength;
                    idleRoll = -sideSign * 0.16 * idleStrength;
                    minBend = Math.min(minBend, lerp(0.10, 0.08, idleStrength));
                    maxForeRoll = Math.max(maxForeRoll, lerp(0.22, 0.28, idleStrength));
                }
                case SURFACE_PAT_CHECK -> {
                    idleBend = 0.28 * idleStrength;
                    idleYaw = sideSign * 0.08 * idleStrength;
                    idleRoll = -sideSign * 0.04 * idleStrength;
                }
                case EXHAUSTED_SLUMP_SIGH -> {
                    idleBend = -0.20 * idleStrength;
                    if (stage != StrugglePose.Stage.WEB) {
                        foreYaw *= (1.0 - 0.30 * idleStrength);
                        foreRoll *= (1.0 - 0.30 * idleStrength);
                    }
                    minBend = Math.min(minBend, lerp(0.10, 0.06, idleStrength));
                }
                case SHOULDER_TWIST_TEST -> {
                    double twistAsym = CompatMath.clamp(sideSign * (-bodyYawYsm) / 0.40, -1.0, 1.0);
                    idleBend = (0.08 + 0.18 * twistAsym) * idleStrength;
                    idleYaw = sideSign * (0.08 + 0.06 * twistAsym) * idleStrength;
                    idleRoll = -sideSign * 0.06 * idleStrength;
                }
                case WIPE_OR_SHIELD_FACE -> {
                    double wipeDiff = CompatMath.clamp(armDiff / 0.25, -1.0, 1.0);
                    double wipeLead = Math.max(0.0, wipeDiff);
                    double wipeLow = Math.max(0.0, -wipeDiff);
                    idleBend = (0.16 + 0.36 * wipeLead - 0.08 * wipeLow) * idleStrength;
                    idleYaw = sideSign * (0.04 + 0.14 * wipeLead) * idleStrength;
                    idleRoll = -sideSign * 0.12 * wipeLead * idleStrength;
                }
                case DESPERATE_WAVE_UP -> {
                    double waveDiff = CompatMath.clamp(armDiff / 0.25, -1.0, 1.0);
                    double waveLead = Math.max(0.0, waveDiff);
                    double waveLow = Math.max(0.0, -waveDiff);
                    idleBend = (0.20 + 0.18 * waveLead - 0.10 * waveLow) * idleStrength;
                    idleYaw = -sideSign * 0.10 * waveLead * idleStrength;
                    idleRoll = sideSign * 0.10 * waveLead * idleStrength;
                }
                case WEB_SHIVER_PICK -> {
                    idleBend = 0.34 * idleStrength;
                    idleYaw = sideSign * 0.14 * idleStrength;
                    idleRoll = -sideSign * 0.10 * idleStrength;
                }
                case ANKLE_SHIFT_ROCK -> {
                    double rockSide = CompatMath.clamp(sideSign * bodyRollYsm / 0.25, -1.0, 1.0);
                    idleBend = (0.08 + 0.10 * rockSide) * idleStrength;
                }
            }
        }

        double actionBend = 0.24 * crouch
                + 0.22 * back
                - 0.18 * thisSideStrafe
                + 0.24 * oppSideStrafe
                + 0.22 * jumpStrain
                + 0.32 * flinch
                + 0.08 * sprint;
        foreYaw += styleYaw + idleYaw + sideSign * (0.05 * oppSideStrafe + 0.06 * flinch + 0.04 * crouch);
        foreRoll += styleRoll + idleRoll;
        if (stage == StrugglePose.Stage.WEB) {
            bend = CompatMath.clamp(bend + styleBend + idleBend + 0.45 * actionBend, 0.72, 1.48);
        } else {
            bend = bend + styleBend + idleBend + actionBend;
            if (rescue > 0.0) {
                bend = lerp(bend, 0.22, 0.72 * rescue);
                foreYaw = lerp(foreYaw, sideSign * 0.04, 0.55 * rescue);
                foreRoll = lerp(foreRoll, 0.0, 0.55 * rescue);
            }
            bend = CompatMath.clamp(bend, minBend, 1.48);
        }
        foreYaw = CompatMath.clamp(foreYaw, -0.32, 0.32);
        foreRoll = CompatMath.clamp(foreRoll, -maxForeRoll, maxForeRoll);
        return new Vec3(bend, foreYaw, foreRoll);
    }

    private static Vec3 handTarget(
            boolean isRight,
            double thisArmX,
            double otherArmX,
            double bodyPitchYsm,
            double bodyYawYsm,
            double bodyRollYsm,
            double pulse,
            double back,
            double thisSideStrafe,
            double oppSideStrafe,
            double sprint,
            double jumpStrain,
            double crouch,
            double rescue,
            double flinch,
            StrugglePose.Stage stage,
            StrugglePose.MaterialFeel feel,
            StrugglePose.Style style,
            StrugglePose.IdleAct idleAct,
            double idleStrength
    ) {
        double sideSign = isRight ? 1.0 : -1.0;
        double armDiff = thisArmX - otherArmX;
        double feelWrist = feelWristEffort(feel);
        double pitch;
        double yaw;
        double roll;

        switch (stage) {
            case STICKY_BOARD -> {
                double reach = CompatMath.clamp(armDiff / 0.85, -1.0, 1.0);
                double posReach = Math.max(0.0, reach);
                double negReach = Math.max(0.0, -reach);
                pitch = 0.04 + 0.06 * pulse + 0.18 * negReach * feelWrist
                        - 0.18 * posReach * (0.40 + 0.60 * pulse);
                yaw = sideSign * (0.04 + 0.06 * negReach + 0.03 * pulse);
                roll = -sideSign * (0.03 + 0.05 * pulse * feelWrist);
            }
            case SHALLOW, WAIST, CHEST, SUBMERGED -> {
                double avgArmX = 0.5 * (thisArmX + otherArmX);
                double wDeep = smoothstep(0.45, 0.82, avgArmX);
                double wSub = smoothstep(1.62, 1.94, avgArmX);
                double wShallow = 1.0 - wDeep;
                double wStroke = wDeep * (1.0 - wSub);

                double reachSh = CompatMath.clamp(armDiff / 0.85, -1.0, 1.0);
                double posSh = Math.max(0.0, reachSh);
                double negSh = Math.max(0.0, -reachSh);
                double pitchSh = 0.04 + 0.06 * pulse + 0.18 * negSh * feelWrist
                        - 0.18 * posSh * (0.40 + 0.60 * pulse);
                double yawSh = sideSign * (0.04 + 0.06 * negSh + 0.03 * pulse);
                double rollSh = -sideSign * (0.03 + 0.05 * pulse * feelWrist);

                double reachSt = CompatMath.clamp(armDiff / 1.0, -1.0, 1.0);
                double posSt = Math.max(0.0, reachSt);
                double negSt = Math.max(0.0, -reachSt);
                double pitchSt = 0.02 + 0.06 * pulse + 0.22 * negSt * feelWrist
                        - 0.20 * posSt * (0.45 + 0.55 * pulse);
                double yawSt = sideSign * (0.05 + 0.07 * negSt);
                double rollSt = -sideSign * (0.04 + 0.05 * pulse * feelWrist);

                double reachSu = CompatMath.clamp(armDiff / 0.60, -1.0, 1.0);
                double posSu = Math.max(0.0, reachSu);
                double negSu = Math.max(0.0, -reachSu);
                double flick = 0.04 * Math.sin(armDiff * 5.0 + (-sideSign * bodyRollYsm) * 6.0);
                double pitchSu = -0.10 - 0.10 * posSu * (0.40 + 0.60 * pulse)
                        + 0.16 * negSu * pulse + flick;
                double yawSu = sideSign * (0.03 + 0.04 * negSu);
                double rollSu = -sideSign * (0.02 + 0.04 * pulse);

                pitch = wShallow * pitchSh + wStroke * pitchSt + wSub * pitchSu;
                yaw = wShallow * yawSh + wStroke * yawSt + wSub * yawSu;
                roll = wShallow * rollSh + wStroke * rollSt + wSub * rollSu;
            }
            case WEB -> {
                double tug = CompatMath.clamp(armDiff / 0.45, -1.0, 1.0);
                pitch = 0.18 + 0.12 * pulse * feelWrist - 0.03 * tug;
                yaw = sideSign * (0.14 + 0.06 * pulse);
                roll = -sideSign * (0.10 + 0.05 * pulse);
            }
            default -> {
                return Vec3.ZERO;
            }
        }
        if (pulse > 0.0) {
            switch (style) {
                case BOTH_ARMS_HEAVE -> pitch -= 0.18 * pulse;
                case TORSO_WRENCH -> {
                    double twistAsym = CompatMath.clamp(sideSign * (-bodyYawYsm) / 0.45, -1.0, 1.0);
                    pitch += (0.14 + 0.06 * twistAsym) * pulse;
                    yaw += sideSign * 0.05 * pulse;
                }
                case DOUBLE_JERK -> {
                    pitch += 0.16 * pulse;
                    yaw += sideSign * 0.04 * pulse;
                }
                case SURFACE_CLAW -> {
                    double clawReach = CompatMath.clamp(armDiff / 0.25, -1.0, 1.0);
                    double clawLead = Math.max(0.0, clawReach);
                    pitch += 0.20 * pulse * clawLead;
                    yaw += sideSign * 0.08 * pulse * clawLead;
                }
                case HEEL_DRAG_PULL -> pitch += 0.22 * pulse;
                case LATERAL_PRY -> {
                    double pryDiff = CompatMath.clamp(armDiff / 0.28, -1.0, 1.0);
                    double highArm = Math.max(0.0, pryDiff);
                    double lowArm = Math.max(0.0, -pryDiff);
                    pitch += (0.08 * highArm - 0.10 * lowArm) * pulse;
                }
                case FRANTIC_THRASH -> {
                    pitch += 0.18 * pulse;
                    yaw += sideSign * 0.06 * pulse;
                    roll -= sideSign * 0.08 * pulse;
                }
                case EXHAUSTED_SLUMP_PULL -> pitch -= 0.20 * pulse;
                case SILK_RIP_SHRED -> {
                    pitch += 0.18 * pulse;
                    roll -= sideSign * 0.06 * pulse;
                }
                case BREASTSTROKE_SWEEP -> {
                    pitch -= 0.16 * pulse;
                    yaw -= sideSign * 0.14 * pulse;
                    roll += sideSign * 0.12 * pulse;
                }
                case CROSS_REACH_LUNGE -> {
                    double lungeReach = CompatMath.clamp(armDiff / 0.28, -1.0, 1.0);
                    double leadArm = Math.max(0.0, lungeReach);
                    double trailArm = Math.max(0.0, -lungeReach);
                    pitch += (-0.16 * leadArm + 0.16 * trailArm) * pulse;
                    yaw += sideSign * (-0.06 * leadArm + 0.08 * trailArm) * pulse;
                }
                case HIGH_FLAIL_REACH -> {
                    pitch -= 0.22 * pulse;
                    yaw -= sideSign * 0.10 * pulse;
                    roll += sideSign * 0.08 * pulse;
                }
                case CROUCH_SPRING_SURGE -> {
                    double surgeDrive = CompatMath.clamp(bodyPitchYsm / 0.35, -1.0, 1.0);
                    pitch += (0.12 - 0.08 * surgeDrive) * pulse;
                    yaw += sideSign * 0.06 * pulse;
                }
                case BACK_ARCH_THRUST -> {
                    pitch -= 0.12 * pulse;
                    roll += sideSign * 0.08 * pulse;
                }
                case TRIPLE_STUTTER_TUG -> {
                    pitch += 0.24 * pulse;
                    yaw += sideSign * 0.10 * pulse;
                    roll -= sideSign * 0.05 * pulse;
                }
                case SHOULDER_SHOVE_ROLL -> {
                    double shoveDiff = CompatMath.clamp(armDiff / 0.28, -1.0, 1.0);
                    double highCounter = Math.max(0.0, shoveDiff);
                    double lowRam = Math.max(0.0, -shoveDiff);
                    pitch += (-0.14 * highCounter + 0.18 * lowRam) * pulse;
                    roll += sideSign * 0.06 * highCounter * pulse;
                }
                case DESPERATE_CLIMB_SCRAMBLE -> {
                    double climbDiff = CompatMath.clamp(armDiff / 0.25, -1.0, 1.0);
                    double highClimb = Math.max(0.0, climbDiff);
                    double pullClimb = Math.max(0.0, -climbDiff);
                    pitch += (0.24 * highClimb + 0.14 * pullClimb) * pulse;
                    yaw += sideSign * 0.08 * highClimb * pulse;
                }
                default -> {
                    // KNEE_YANK baseline: zero extra delta.
                }
            }
        }
        if (idleAct != null && idleStrength > 0.0) {
            switch (idleAct) {
                case SCAN_FOR_HELP -> {
                    double searchLead = Math.max(0.0, CompatMath.clamp(armDiff / 0.25, -1.0, 1.0));
                    pitch += (0.08 + 0.08 * searchLead) * idleStrength;
                    yaw += sideSign * 0.06 * idleStrength;
                }
                case TEST_FOOT_TUG -> pitch += 0.10 * idleStrength;
                case BALANCE_WINDMILL -> {
                    pitch -= 0.16 * idleStrength;
                    yaw -= sideSign * 0.10 * idleStrength;
                    roll += sideSign * 0.10 * idleStrength;
                }
                case SURFACE_PAT_CHECK -> {
                    pitch = lerp(pitch, -0.22, 0.85 * idleStrength);
                    roll += sideSign * 0.06 * idleStrength;
                }
                case EXHAUSTED_SLUMP_SIGH -> {
                    pitch -= 0.18 * idleStrength;
                    if (stage != StrugglePose.Stage.WEB) {
                        yaw *= (1.0 - 0.30 * idleStrength);
                        roll *= (1.0 - 0.30 * idleStrength);
                    }
                }
                case SHOULDER_TWIST_TEST -> {
                    double twistAsym = CompatMath.clamp(sideSign * (-bodyYawYsm) / 0.40, -1.0, 1.0);
                    pitch += (0.08 + 0.08 * twistAsym) * idleStrength;
                    yaw += sideSign * 0.07 * idleStrength;
                }
                case WIPE_OR_SHIELD_FACE -> {
                    double wipeDiff = CompatMath.clamp(armDiff / 0.25, -1.0, 1.0);
                    double wipeLead = Math.max(0.0, wipeDiff);
                    double wipeLow = Math.max(0.0, -wipeDiff);
                    pitch += (-0.18 * wipeLead + 0.06 * wipeLow) * idleStrength;
                    yaw -= sideSign * (0.06 + 0.16 * wipeLead) * idleStrength;
                    roll += sideSign * (0.04 + 0.14 * wipeLead) * idleStrength;
                }
                case DESPERATE_WAVE_UP -> {
                    double waveLead = Math.max(0.0, CompatMath.clamp(armDiff / 0.25, -1.0, 1.0));
                    double waveFlick = Math.sin(thisArmX * 7.0 + (-sideSign * bodyRollYsm) * 5.0);
                    pitch += (0.14 * waveLead + 0.08 * waveFlick * waveLead) * idleStrength;
                    yaw += sideSign * (0.10 * waveLead + 0.08 * waveFlick) * idleStrength;
                    roll -= sideSign * 0.12 * waveLead * idleStrength;
                }
                case WEB_SHIVER_PICK -> {
                    pitch += 0.22 * idleStrength;
                    yaw += sideSign * 0.12 * idleStrength;
                    roll -= sideSign * 0.08 * idleStrength;
                }
                case ANKLE_SHIFT_ROCK -> {
                    double rockSide = CompatMath.clamp(sideSign * bodyRollYsm / 0.25, -1.0, 1.0);
                    pitch += 0.06 * rockSide * idleStrength;
                }
            }
        }
        pitch += 0.12 * back
                + 0.12 * jumpStrain
                + 0.14 * flinch
                + 0.06 * crouch
                - 0.06 * thisSideStrafe
                + 0.08 * oppSideStrafe
                + 0.05 * sprint;
        if (rescue > 0.0) {
            pitch = lerp(pitch, 0.26, 0.85 * rescue);
        }
        return new Vec3(
                CompatMath.clamp(pitch, -0.26, 0.36),
                CompatMath.clamp(yaw, -0.28, 0.28),
                CompatMath.clamp(roll, -0.22, 0.22)
        );
    }

    private static Vec3 legTarget(
            boolean isRight,
            double vanillaPitch,
            double vanillaRoll,
            double thisLift,
            double otherLift,
            double bodyRollYsm,
            double invW,
            double immersionDeep,
            double pulse,
            double thisSideStrafe,
            double crouch,
            double rescue,
            StrugglePose.Stage stage,
            StrugglePose.Style style,
            StrugglePose.IdleAct idleAct,
            double idleStrength
    ) {
        double sideSign = isRight ? 1.0 : -1.0;
        double rawX = -unscale(vanillaPitch, invW);
        double liftMix = smoothstep(0.0, 0.08, thisLift);
        // Grounded supporting leg cushions slightly forward on shallow/board instead of swinging backward like a running stride,
        // blending smoothly across SHALLOW->WAIST so immersion depth seams never jump.
        double shallowBrace = 0.16 * otherLift + Math.min(0.0, rawX) * 0.20;
        double braceX = stage == StrugglePose.Stage.STICKY_BOARD
                ? shallowBrace
                : (stage == StrugglePose.Stage.WEB ? rawX : lerp(shallowBrace, rawX, immersionDeep));
        if (rescue > 0.0) {
            braceX = lerp(braceX, rawX, rescue);
        }
        braceX += 0.30 * crouch * (1.0 - rescue);
        if (pulse > 0.0 && style == StrugglePose.Style.CROUCH_SPRING_SURGE) {
            braceX += 0.14 * pulse * (1.0 - rescue);
        }
        // Vertical upward high-knee drive: thigh rises cleanly up to ~+78 deg while deep knee tuck keeps foot under hip,
        // never dropping below the crouched/bracing baseline when initiating a step.
        double liftSlope = 1.36;
        if (pulse > 0.0) {
            switch (style) {
                case HEEL_DRAG_PULL -> liftSlope += 0.06 * pulse;
                case CROUCH_SPRING_SURGE, BACK_ARCH_THRUST, DESPERATE_CLIMB_SCRAMBLE -> liftSlope += 0.08 * pulse;
                default -> {
                    // Baseline vertical thigh lift slope.
                }
            }
        }
        if (idleAct == StrugglePose.IdleAct.TEST_FOOT_TUG && idleStrength > 0.0) {
            liftSlope += 0.08 * idleStrength;
        }
        double liftX = Math.max(braceX, Math.max(liftSlope * thisLift, rawX));
        double rotX = CompatMath.clamp(braceX + (liftX - braceX) * liftMix, -0.55, 1.44);
        // Subtle outward knee turnout (-rotY for right/+X leg, +rotY for left/-X leg) prevents thigh/skirt overlap
        // when lifting high and opens the leading hip cleanly during sideways strafing, wrenching, or prying.
        double styleYaw = 0.0;
        if (pulse > 0.0) {
            switch (style) {
                case TORSO_WRENCH -> styleYaw = -sideSign * 0.14 * pulse;
                case LATERAL_PRY -> styleYaw = -sideSign * 0.18 * pulse * smoothstep(0.0, 0.25, thisLift);
                case BREASTSTROKE_SWEEP -> styleYaw = -sideSign * 0.16 * pulse;
                case TRIPLE_STUTTER_TUG -> styleYaw = -sideSign * 0.12 * pulse * smoothstep(0.0, 0.25, thisLift);
                case SHOULDER_SHOVE_ROLL -> styleYaw = -sideSign * 0.10 * pulse;
                default -> {
                    // Baseline hip yaw.
                }
            }
        }
        double idleYaw = 0.0;
        double idleRoll = 0.0;
        if (idleAct != null && idleStrength > 0.0) {
            switch (idleAct) {
                case TEST_FOOT_TUG -> idleYaw = -sideSign * 0.10 * idleStrength * smoothstep(0.0, 0.20, thisLift);
                case BALANCE_WINDMILL -> idleYaw = -sideSign * 0.08 * idleStrength;
                case SHOULDER_TWIST_TEST -> idleYaw = -sideSign * 0.14 * idleStrength;
                case ANKLE_SHIFT_ROCK -> {
                    double rockSide = CompatMath.clamp(sideSign * bodyRollYsm / 0.25, -1.0, 1.0);
                    idleYaw = -sideSign * (0.10 + 0.08 * rockSide) * idleStrength;
                    idleRoll = sideSign * 0.06 * idleStrength;
                }
                default -> {
                    // Baseline idle hip orientation.
                }
            }
        }
        double rotY = CompatMath.clamp(
                -sideSign * (0.10 * thisLift + 0.09 * thisSideStrafe) + styleYaw + idleYaw,
                -0.45, 0.45
        );
        double rotZ = CompatMath.clamp(
                unscale(vanillaRoll, invW) + sideSign * (0.06 * thisLift) + idleRoll,
                -0.45, 0.45
        );
        return new Vec3(rotX, rotY, rotZ);
    }

    private static Vec3 lowerLegTarget(
            boolean isRight,
            double legX,
            double thisLift,
            double otherLift,
            double bodyRollYsm,
            double immersionDeep,
            double kneeFlexDeep,
            double pulse,
            double jumpStrain,
            double crouch,
            double rescue,
            StrugglePose.Stage stage,
            StrugglePose.MaterialFeel feel,
            StrugglePose.Style style,
            StrugglePose.IdleAct idleAct,
            double idleStrength
    ) {
        double sideSign = isRight ? 1.0 : -1.0;
        double crouchThigh = 0.30 * crouch * (1.0 - rescue);
        double crouchKnee = 0.55 * crouch * (1.0 - rescue);
        double jumpKnee = 0.10 * jumpStrain * (1.0 - rescue);
        double thighUp = Math.max(0.0, legX);
        double baseThighUp = Math.max(0.0, thighUp - crouchThigh);
        double drag = feelLegDrag(feel);
        double liftMix = smoothstep(0.0, 0.08, thisLift);
        double styleExtraTuck = 0.0;
        double styleBraceExtra = 0.0;
        double maxFlexDelta = 0.0;
        if (pulse > 0.0) {
            switch (style) {
                case HEEL_DRAG_PULL -> {
                    styleExtraTuck = 0.22 * pulse;
                    maxFlexDelta = -0.08 * pulse;
                }
                case BREASTSTROKE_SWEEP -> {
                    styleExtraTuck = 0.16 * pulse;
                    styleBraceExtra = 0.10 * pulse * (1.0 - rescue);
                    maxFlexDelta = -0.04 * pulse;
                }
                case CROUCH_SPRING_SURGE -> {
                    styleExtraTuck = 0.16 * pulse * (1.0 - rescue);
                    styleBraceExtra = 0.24 * pulse * (1.0 - rescue);
                    maxFlexDelta = -0.06 * pulse;
                }
                case BACK_ARCH_THRUST -> {
                    styleExtraTuck = 0.16 * pulse;
                    maxFlexDelta = -0.06 * pulse;
                }
                case DESPERATE_CLIMB_SCRAMBLE -> {
                    styleExtraTuck = 0.20 * pulse;
                    maxFlexDelta = -0.06 * pulse;
                }
                default -> {
                    // Baseline knee flexion.
                }
            }
        }
        double idleExtraTuck = 0.0;
        double idleBraceExtra = 0.0;
        if (idleAct != null && idleStrength > 0.0) {
            switch (idleAct) {
                case TEST_FOOT_TUG -> {
                    idleExtraTuck = 0.14 * idleStrength;
                    maxFlexDelta -= 0.04 * idleStrength;
                }
                case EXHAUSTED_SLUMP_SIGH -> idleBraceExtra = 0.08 * idleStrength;
                case ANKLE_SHIFT_ROCK -> {
                    double rockSide = CompatMath.clamp(sideSign * bodyRollYsm / 0.25, -1.0, 1.0);
                    idleBraceExtra = 0.12 * (0.5 + 0.5 * rockSide) * idleStrength;
                }
                default -> {
                    // Baseline idle knee flexion.
                }
            }
        }
        // Universal vertical-lift knee tuck (~1.90x thigh angle, capped inside YSM's official [-142 deg] comfortable bend):
        // keeps foot directly below hip (z_foot ~ 0) so leg pulls straight UP instead of kicking forward.
        double verticalFold = (-0.14 - 1.90 * baseThighUp) * drag - crouchKnee - jumpKnee - styleExtraTuck - idleExtraTuck;
        double braceKnee;
        double maxFlex;
        switch (stage) {
            case STICKY_BOARD -> {
                braceKnee = -0.14 - 0.34 * Math.max(otherLift, pulse);
                maxFlex = -2.44;
            }
            case SHALLOW, WAIST, CHEST, SUBMERGED -> {
                double braceSh = -0.14 - 0.34 * Math.max(otherLift, pulse);
                double braceDp = (-0.24 - 1.45 * baseThighUp - 0.18 * pulse) * drag;
                braceKnee = lerp(braceSh, braceDp, immersionDeep);
                maxFlex = lerp(-2.44, -2.28, kneeFlexDeep);
            }
            case WEB -> {
                braceKnee = (-0.28 - 1.50 * baseThighUp - 0.10 * pulse) * drag;
                maxFlex = -2.18;
            }
            default -> {
                return Vec3.ZERO;
            }
        }
        maxFlex = Math.max(-2.52, maxFlex + maxFlexDelta);
        if (styleBraceExtra > 0.0 || idleBraceExtra > 0.0) {
            braceKnee = CompatMath.clamp(braceKnee - styleBraceExtra - idleBraceExtra, maxFlex, -0.10);
        }
        if (crouchKnee > 0.0 || jumpKnee > 0.0) {
            double squatFloor = Math.min(-1.35, braceKnee);
            braceKnee = CompatMath.clamp(braceKnee - crouchKnee - jumpKnee, squatFloor, -0.10);
        }
        verticalFold = Math.min(braceKnee, verticalFold);
        double kneeX = CompatMath.clamp(braceKnee + (verticalFold - braceKnee) * liftMix, maxFlex, -0.10);
        if (rescue > 0.0) {
            kneeX = CompatMath.clamp(lerp(kneeX, -0.26, 0.75 * rescue), maxFlex, -0.10);
        }
        return new Vec3(kneeX, 0.0, 0.0);
    }

    private static Vec3 footTarget(
            boolean isRight,
            double legX,
            double thisLift,
            double otherLift,
            double bodyRollYsm,
            double immersionDeep,
            double pulse,
            double crouch,
            double rescue,
            StrugglePose.Stage stage,
            StrugglePose.MaterialFeel feel,
            StrugglePose.Style style,
            StrugglePose.IdleAct idleAct,
            double idleStrength
    ) {
        double sideSign = isRight ? 1.0 : -1.0;
        double springThigh = (pulse > 0.0 && style == StrugglePose.Style.CROUCH_SPRING_SURGE)
                ? 0.14 * pulse * (1.0 - rescue)
                : 0.0;
        double baseLegX = legX - springThigh;
        double thighUp = Math.max(0.0, baseLegX);
        double thighBack = Math.max(0.0, -baseLegX);
        double drag = feelAnkleDrag(feel);
        double liftMix = smoothstep(0.0, 0.08, thisLift);
        double braceFoot;
        double toePull;
        switch (stage) {
            case STICKY_BOARD -> {
                // Match supporting knee flexion (+0.18 * otherLift + 0.25 * crouch) so the bracing sole stays flat on the ground.
                braceFoot = 0.06 + 0.18 * otherLift + 0.25 * crouch;
                // Deep shin tuck already angles shin ~-60 deg backward; gentle downward drag stretches toe straight down (~-80 deg world).
                toePull = -0.32 * thisLift * drag;
            }
            case SHALLOW, WAIST, CHEST, SUBMERGED -> {
                double braceSh = 0.06 + 0.18 * otherLift + 0.25 * crouch;
                double braceDp = (-0.20 * thighUp + 0.14 * thighBack) * drag + 0.25 * crouch;
                braceFoot = lerp(braceSh, braceDp, immersionDeep);
                toePull = lerp(-0.32, -0.26, immersionDeep) * thisLift * drag;
            }
            case WEB -> {
                braceFoot = (-0.20 * thighUp + 0.14 * thighBack) * drag + 0.25 * crouch;
                toePull = -0.26 * thisLift * drag;
            }
            default -> {
                return Vec3.ZERO;
            }
        }
        if (pulse > 0.0) {
            switch (style) {
                case DOUBLE_JERK -> toePull -= 0.08 * pulse;
                case HIGH_FLAIL_REACH -> toePull -= 0.06 * pulse;
                case CROUCH_SPRING_SURGE -> braceFoot += 0.14 * pulse * (1.0 - rescue);
                case BACK_ARCH_THRUST -> toePull -= 0.12 * pulse;
                case TRIPLE_STUTTER_TUG -> toePull -= 0.14 * pulse;
                case DESPERATE_CLIMB_SCRAMBLE -> toePull -= 0.10 * pulse;
                default -> {
                    // Baseline ankle flexion.
                }
            }
        }
        if (idleAct != null && idleStrength > 0.0) {
            switch (idleAct) {
                case TEST_FOOT_TUG -> toePull -= 0.14 * idleStrength;
                case ANKLE_SHIFT_ROCK -> {
                    double rockSide = CompatMath.clamp(sideSign * bodyRollYsm / 0.25, -1.0, 1.0);
                    braceFoot += 0.16 * rockSide * idleStrength;
                    toePull += (0.10 * rockSide - 0.12 * smoothstep(0.0, 0.15, thisLift)) * idleStrength;
                }
                default -> {
                    // Baseline idle ankle flexion.
                }
            }
        }
        double footX = CompatMath.clamp(braceFoot + (toePull - braceFoot) * liftMix, -0.44, 0.35);
        if (rescue > 0.0) {
            footX = CompatMath.clamp(lerp(footX, -0.38, 0.80 * rescue), -0.44, 0.35);
        }
        return new Vec3(footX, 0.0, 0.0);
    }

    private static double feelElbowFlex(StrugglePose.MaterialFeel feel) {
        return switch (feel) {
            case VISCOUS -> 1.08;
            case BOARD -> 1.05;
            case MUD -> 1.04;
            case WEB -> 1.03;
            case LIQUID -> 0.90;
            default -> 1.00;
        };
    }

    private static double feelWristEffort(StrugglePose.MaterialFeel feel) {
        return switch (feel) {
            case LIQUID -> 1.15;
            case VISCOUS -> 1.12;
            case BOARD -> 1.08;
            case WEB -> 1.06;
            case MUD -> 1.05;
            default -> 1.00;
        };
    }

    private static double feelLegDrag(StrugglePose.MaterialFeel feel) {
        return switch (feel) {
            case VISCOUS -> 1.08;
            case BOARD -> 1.05;
            case MUD -> 1.04;
            case WEB -> 1.02;
            case LIQUID -> 0.90;
            default -> 1.00;
        };
    }

    private static double feelAnkleDrag(StrugglePose.MaterialFeel feel) {
        return switch (feel) {
            case BOARD -> 1.12;
            case VISCOUS -> 1.10;
            case MUD -> 1.05;
            case WEB -> 0.98;
            case LIQUID -> 0.88;
            default -> 1.00;
        };
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        double t = CompatMath.clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static double unscale(double weightedValue, double invW) {
        if (!Double.isFinite(weightedValue)) return 0.0;
        double scaled = weightedValue * invW;
        if (Double.isFinite(scaled)) return scaled;
        return Math.copySign(100.0, weightedValue);
    }

    private static double finiteOrZero(double value) {
        return Double.isFinite(value) ? value : 0.0;
    }

    private static float toFiniteFloat(double value, float fallback) {
        if (!Double.isFinite(value)) return Float.isFinite(fallback) ? fallback : 0.0f;
        float f = (float) value;
        return Float.isFinite(f) ? f : (Float.isFinite(fallback) ? fallback : 0.0f);
    }

    private YsmBonePose() {}
}
