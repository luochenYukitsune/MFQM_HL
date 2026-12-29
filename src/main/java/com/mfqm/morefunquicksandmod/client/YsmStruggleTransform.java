package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;
import org.joml.Matrix4f;

/**
 * Pure rigid-body struggle transform and side-effect-free query math for Yes Steve Model 2.6.5.
 * Kept free of Minecraft and Forge types so it can be verified directly against JOML on the test classpath.
 */
public final class YsmStruggleTransform {
    public record Parameters(double bobY, double yawRad, double pitchRad, double rollRad, double pivotY) {
        public static final Parameters ZERO = new Parameters(0.0, 0.0, 0.0, 0.0, 0.0);

        public boolean isZero() {
            return Math.abs(finiteOrZero(bobY)) <= 1.0e-9
                    && Math.abs(finiteOrZero(yawRad)) <= 1.0e-9
                    && Math.abs(finiteOrZero(pitchRad)) <= 1.0e-9
                    && Math.abs(finiteOrZero(rollRad)) <= 1.0e-9;
        }
    }

    /**
     * Selects the local pivot height (blocks above player origin) for the rigid body transform:
     * keeps feet planted on {@link StrugglePose.Stage#STICKY_BOARD}/{@link StrugglePose.Stage#SHALLOW},
     * and pivots around the submerged waist/chest in deeper stages so the head does not whip wildly.
     */
    public static double pivotY(StrugglePose.Stage stage, double depth) {
        if (stage == null || stage == StrugglePose.Stage.NONE
                || stage == StrugglePose.Stage.STICKY_BOARD
                || stage == StrugglePose.Stage.SHALLOW) {
            return 0.0;
        }
        return CompatMath.clamp(Double.isFinite(depth) ? depth * 0.65 : 0.0, 0.0, 0.85);
    }

    /**
     * Extracts sanitized, bounded rigid-body transform parameters from a {@link StrugglePose.BodyPose}.
     * Returns {@link Parameters#ZERO} when inactive or non-finite.
     */
    public static Parameters fromPose(StrugglePose.BodyPose pose, double depth) {
        if (pose == null || pose.stage() == null || pose.stage() == StrugglePose.Stage.NONE
                || !Double.isFinite(pose.weight()) || pose.weight() <= 1.0e-4) {
            return Parameters.ZERO;
        }
        double pulse = finiteOrZero(pose.pulse());
        double swayBoost = pulse > 0.01 ? 1.0 : 1.35;
        double bobY = CompatMath.clamp(finiteOrZero(pose.bodyBobY()) * 1.25, -0.06, 0.08);
        double yawRad = CompatMath.clamp(finiteOrZero(pose.bodyYaw()) * 1.1, -0.55, 0.55);
        double pitchRad = CompatMath.clamp(finiteOrZero(pose.bodyPitch()) * 1.0, -0.45, 0.45);
        double rollRad = CompatMath.clamp(finiteOrZero(pose.bodyRoll()) * 1.15 * swayBoost, -0.38, 0.38);
        double pivot = pivotY(pose.stage(), depth);
        return new Parameters(bobY, yawRad, pitchRad, rollRad, pivot);
    }

    /**
     * Builds the player-facing-local rigid transform conjugated by {@code bodyRotDeg} ({@code yBodyRot}):
     * {@code T(0, bobY + pivotY, 0) * Ry(-bodyRotRad) * Ry(yaw) * Rx(pitch) * Rz(roll) * Ry(+bodyRotRad) * T(0, -pivotY, 0)}.
     * Non-finite {@code bodyRotDeg} safely falls back to {@code 0}.
     */
    public static Matrix4f localMatrix(float bodyRotDeg, Parameters params) {
        Matrix4f matrix = new Matrix4f();
        if (params == null) {
            return matrix;
        }
        float bobY = finiteFloatOrZero(params.bobY());
        float yaw = finiteFloatOrZero(params.yawRad());
        float pitch = finiteFloatOrZero(params.pitchRad());
        float roll = finiteFloatOrZero(params.rollRad());
        float pivotY = finiteFloatOrZero(params.pivotY());
        if (Math.abs(bobY) <= 1.0e-9f && Math.abs(yaw) <= 1.0e-9f
                && Math.abs(pitch) <= 1.0e-9f && Math.abs(roll) <= 1.0e-9f) {
            return matrix;
        }
        float bodyRotRad = Float.isFinite(bodyRotDeg) ? (float) Math.toRadians(bodyRotDeg) : 0.0f;
        return matrix.translate(0.0f, bobY + pivotY, 0.0f)
                .rotateY(-bodyRotRad)
                .rotateY(yaw)
                .rotateX(pitch)
                .rotateZ(roll)
                .rotateY(bodyRotRad)
                .translate(0.0f, -pivotY, 0.0f);
    }

    /**
     * Computes {@code preStruggleInverse * drawPose} without mutating either input.
     * Capturing {@code preStruggleInverse = M_world^-1} before pushing struggle transform {@code S}
     * preserves {@code S * M_model} for both foot/tether sampling and horizontal world-space coating clipping.
     */
    public static Matrix4f capturedModelMatrix(Matrix4f preStruggleInverse, Matrix4f drawPose) {
        if (preStruggleInverse == null && drawPose == null) {
            return new Matrix4f();
        }
        if (preStruggleInverse == null) {
            return new Matrix4f(drawPose);
        }
        if (drawPose == null) {
            return new Matrix4f(preStruggleInverse);
        }
        return new Matrix4f(preStruggleInverse).mul(drawPose);
    }

    /**
     * Pure, side-effect-free check for whether a struggle impulse is currently active.
     * Returns {@code true} inclusively on tick 0 ({@code gameTime == struggleAnimationTick})
     * through {@code < StrugglePose.struggleDuration(stamina)} whenever {@code stage != NONE}.
     */
    public static boolean isStrugglingActive(
            StrugglePose.Stage stage,
            long struggleAnimationTick,
            long gameTime,
            int foodLevel
    ) {
        if (stage == null || stage == StrugglePose.Stage.NONE
                || struggleAnimationTick == Long.MIN_VALUE
                || gameTime < struggleAnimationTick) {
            return false;
        }
        long elapsedTicks = gameTime - struggleAnimationTick;
        if (elapsedTicks < 0L) {
            return false;
        }
        double stamina = StrugglePose.staminaFactor(foodLevel);
        return (double) elapsedTicks < StrugglePose.struggleDuration(stamina);
    }

    /**
     * Pure, side-effect-free evaluation of the continuous struggle exertion pulse in {@code [0, 1]}
     * with {@code blend = 1.0}, without reading or mutating any client {@code BlendState}.
     */
    public static double strugglePulseAt(
            StrugglePose.Stage stage,
            StrugglePose.MaterialFeel feel,
            long struggleAnimationTick,
            long gameTime,
            float partialTick,
            int foodLevel,
            double depth
    ) {
        if (stage == null || stage == StrugglePose.Stage.NONE
                || struggleAnimationTick == Long.MIN_VALUE
                || gameTime < struggleAnimationTick) {
            return 0.0;
        }
        long elapsedTicks = gameTime - struggleAnimationTick;
        if (elapsedTicks < 0L) {
            return 0.0;
        }
        double pt = Float.isFinite(partialTick) ? CompatMath.clamp((double) partialTick, 0.0, 1.0) : 0.0;
        double elapsed = (double) elapsedTicks + pt;
        double stamina = StrugglePose.staminaFactor(foodLevel);
        double duration = StrugglePose.struggleDuration(stamina);
        if (!Double.isFinite(elapsed) || elapsed <= 0.0 || elapsed >= duration) {
            return 0.0;
        }
        double safeDepth = Double.isFinite(depth) ? Math.max(0.0, depth) : 0.0;
        return StrugglePose.evaluate(stage, feel, 0.0, elapsed, 0, safeDepth, stamina, 0.0, 1.0, 1.0).pulse();
    }

    private static double finiteOrZero(double value) {
        return Double.isFinite(value) ? value : 0.0;
    }

    private static float finiteFloatOrZero(double value) {
        if (!Double.isFinite(value)) return 0.0f;
        float f = (float) value;
        return Float.isFinite(f) ? f : 0.0f;
    }

    private YsmStruggleTransform() {}
}
