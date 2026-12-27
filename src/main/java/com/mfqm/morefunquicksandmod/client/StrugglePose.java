package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;

/** Pure animation math shared by body poses, camera, PlayerAnimator, YSM and foot tether endpoints. */
public final class StrugglePose {
    public enum Stage {
        NONE,
        STICKY_BOARD,
        SHALLOW,
        WAIST,
        CHEST,
        SUBMERGED,
        WEB
    }

    public record Frame(double amplitude, double rightLeg, double leftLeg, double bodyYaw, double armPitch, double cameraPitch) {}
    public record Point(double x, double y, double z) {}

    /**
     * Full-body procedural pose offsets (radians) applied cleanly on top of vanilla or YSM rigs.
     * {@code weight} is the smooth overall trapped blend in [0, 1]; {@code pulse} is the active struggle wave in [0, 1].
     */
    public record BodyPose(
            Stage stage,
            double weight,
            double pulse,
            double headPitch,
            double headYaw,
            double headRoll,
            double bodyPitch,
            double bodyYaw,
            double bodyRoll,
            double bodyBobY,
            double rightArmPitch,
            double rightArmYaw,
            double rightArmRoll,
            double leftArmPitch,
            double leftArmYaw,
            double leftArmRoll,
            double rightLegPitch,
            double rightLegRoll,
            double leftLegPitch,
            double leftLegRoll,
            double cameraPitch,
            double cameraRoll
    ) {
        public static final BodyPose ZERO = new BodyPose(
                Stage.NONE, 0, 0,
                0, 0, 0,
                0, 0, 0, 0,
                0, 0, 0,
                0, 0, 0,
                0, 0, 0, 0,
                0, 0
        );
    }

    public static Stage classify(String material, double depth, boolean tethered) {
        String mat = material == null ? "" : material;
        boolean immersed = !mat.isEmpty() && Double.isFinite(depth) && depth > 0.0;
        if (!immersed && !tethered) return Stage.NONE;
        if (mat.equals("sticky_board")) return Stage.STICKY_BOARD;
        if (mat.equals("dense_web")) return Stage.WEB;
        if (!immersed) return Stage.SHALLOW;
        if (depth >= 1.35) return Stage.SUBMERGED;
        if (depth >= 0.85) return Stage.CHEST;
        if (depth >= 0.35) return Stage.WAIST;
        return Stage.SHALLOW;
    }

    /** Smoothly interpolates trapped pose weight: fast ease-in (~6 ticks), gentle ease-out (~8 ticks). */
    public static double nextBlend(double current, boolean active, double deltaTicks) {
        double safeCurrent = Double.isFinite(current) ? CompatMath.clamp(current, 0.0, 1.0) : 0.0;
        if (!Double.isFinite(deltaTicks) || deltaTicks <= 0.0) return safeCurrent;
        double rate = active ? (1.0 / 6.0) : (1.0 / 8.0);
        double target = active ? 1.0 : 0.0;
        double step = Math.min(1.0, deltaTicks * rate);
        return CompatMath.clamp(safeCurrent + (target - safeCurrent) * step, 0.0, 1.0);
    }

    /** Maps player food level (0..20) to struggle vigor in [0.45, 1.0], mirroring StruggleRules fatigue. */
    public static double staminaFactor(int foodLevel) {
        double ratio = CompatMath.clamp(foodLevel / 20.0, 0.0, 1.0);
        return 0.45 + 0.55 * ratio;
    }

    /** Duration (ticks) of one struggle impulse: crisp when fresh (12 ticks), heavier when exhausted (16 ticks). */
    public static double struggleDuration(double stamina) {
        double s = Double.isFinite(stamina) ? CompatMath.clamp(stamina, 0.45, 1.0) : 1.0;
        return 12.0 + (1.0 - s) * 7.2;
    }

    /**
     * Evaluates combined trapped-idle + active-struggle full-body pose.
     *
     * @param stage           classified trapping stage
     * @param ageTicks        continuous entity age in ticks (for idle breathing/sway)
     * @param elapsedStruggle ticks since last accepted struggle press (< 0 when idle)
     * @param side            alternating struggle side (0 = right, 1 = left)
     * @param depth           sinking depth in blocks
     * @param stamina         vigor multiplier in [0.45, 1.0]
     * @param moveLean        0..1 forward effort while trying to walk against restraint
     * @param blend           0..1 smooth entry/exit weight
     */
    public static BodyPose evaluate(
            Stage stage,
            double ageTicks,
            double elapsedStruggle,
            int side,
            double depth,
            double stamina,
            double moveLean,
            double blend
    ) {
        if (stage == null || stage == Stage.NONE || !Double.isFinite(blend) || blend <= 1.0e-4) {
            return BodyPose.ZERO;
        }
        double w = CompatMath.clamp(blend, 0.0, 1.0);
        double t = Double.isFinite(ageTicks) ? ageTicks : 0.0;
        double s = Double.isFinite(stamina) ? CompatMath.clamp(stamina, 0.45, 1.0) : 1.0;
        double lean = Double.isFinite(moveLean) ? CompatMath.clamp(moveLean, 0.0, 1.0) : 0.0;
        double d = Double.isFinite(depth) ? Math.max(0.0, depth) : 0.0;
        double sign = (side & 1) == 0 ? 1.0 : -1.0;

        double duration = struggleDuration(s);
        double pulse = 0.0;
        double phase = 0.0;
        if (Double.isFinite(elapsedStruggle) && elapsedStruggle >= 0.0 && elapsedStruggle < duration) {
            phase = elapsedStruggle / duration;
            // Snappy pull, heavier recovery
            pulse = Math.pow(Math.sin(Math.PI * phase), 0.85) * s;
        }

        double breathe = Math.sin(t * 0.14);
        double sway = Math.sin(t * 0.09);
        double tremor = Math.sin(t * 0.65);

        double headPitch = 0, headYaw = 0, headRoll = 0;
        double bodyPitch = 0, bodyYaw = 0, bodyRoll = 0, bodyBobY = 0;
        double rArmX = 0, rArmY = 0, rArmZ = 0;
        double lArmX = 0, lArmY = 0, lArmZ = 0;
        double rLegX = 0, rLegZ = 0, lLegX = 0, lLegZ = 0;
        double camPitch = 0, camRoll = 0;

        switch (stage) {
            case STICKY_BOARD -> {
                // Braced stance: subtle balance spread, forward lean when pulling against board, strong single-leg yank
                headPitch = 0.16 + 0.05 * breathe - 0.18 * pulse;
                headYaw = sign * 0.10 * pulse;
                headRoll = -sign * 0.08 * pulse;
                bodyPitch = -0.06 + 0.24 * lean - 0.18 * pulse;
                bodyYaw = sign * 0.20 * pulse;
                bodyRoll = 0.04 * sway - sign * 0.14 * pulse;
                bodyBobY = 0.035 * pulse;
                rArmX = -0.14 - 0.18 * lean + (sign > 0 ? 0.35 : -0.45) * pulse;
                lArmX = -0.14 - 0.18 * lean + (sign < 0 ? 0.35 : -0.45) * pulse;
                rArmZ = -0.26 - 0.05 * breathe - 0.22 * pulse;
                lArmZ = 0.26 + 0.05 * breathe + 0.22 * pulse;
                double yank = -1.02 * pulse;
                double brace = 0.14 * pulse + 0.08 * lean;
                rLegX = sign > 0 ? yank : brace;
                lLegX = sign < 0 ? yank : brace;
                rLegZ = -0.06 - (sign > 0 ? 0.12 * pulse : 0.0);
                lLegZ = 0.06 + (sign < 0 ? 0.12 * pulse : 0.0);
                camPitch = 0.32 * Math.sin(Math.PI * 2.0 * phase) * pulse;
                camRoll = -sign * 0.85 * pulse;
            }
            case SHALLOW -> {
                // Knee-deep: arms slightly out for balance, forward lean when moving, strong alternating leg pull
                headPitch = 0.10 + 0.04 * breathe - 0.14 * pulse;
                headYaw = sign * 0.12 * pulse;
                bodyPitch = 0.04 + 0.22 * lean - 0.14 * pulse;
                bodyYaw = sign * 0.24 * pulse;
                bodyRoll = 0.035 * sway - sign * 0.11 * pulse;
                bodyBobY = 0.028 * pulse;
                rArmX = -0.26 - 0.12 * lean + (sign > 0 ? 0.22 : -0.52) * pulse;
                lArmX = -0.26 - 0.12 * lean + (sign < 0 ? 0.22 : -0.52) * pulse;
                rArmZ = -0.24 - 0.06 * breathe - 0.20 * pulse;
                lArmZ = 0.24 + 0.06 * breathe + 0.20 * pulse;
                double lift = -0.88 * pulse;
                rLegX = sign > 0 ? lift : 0.12 * pulse;
                lLegX = sign < 0 ? lift : 0.12 * pulse;
                camPitch = 0.28 * Math.sin(Math.PI * 2.0 * phase) * pulse;
                camRoll = -sign * 0.65 * pulse;
            }
            case WAIST -> {
                // Waist-deep: arms naturally lifted above surface, alternating swimming/clawing strokes on struggle
                headPitch = -0.06 + 0.04 * breathe - 0.12 * pulse;
                headYaw = sign * 0.16 * pulse;
                headRoll = -sign * 0.06 * pulse;
                bodyPitch = 0.06 * lean - 0.08 * pulse;
                bodyYaw = 0.05 * sway + sign * 0.34 * pulse;
                bodyRoll = 0.04 * sway - sign * 0.09 * pulse;
                bodyBobY = 0.022 * pulse + 0.008 * breathe;
                double strokeLead = -0.82 * pulse;
                double strokeTrail = 0.32 * pulse;
                rArmX = -0.78 + 0.08 * breathe + (sign > 0 ? strokeLead : strokeTrail);
                lArmX = -0.78 - 0.08 * breathe + (sign < 0 ? strokeLead : strokeTrail);
                rArmY = -0.12 - (sign > 0 ? 0.24 : -0.14) * pulse;
                lArmY = 0.12 + (sign < 0 ? 0.24 : -0.14) * pulse;
                rArmZ = -0.34 - 0.06 * breathe - 0.18 * pulse;
                lArmZ = 0.34 + 0.06 * breathe + 0.18 * pulse;
                rLegX = sign > 0 ? -0.46 * pulse : 0.22 * pulse;
                lLegX = sign < 0 ? -0.46 * pulse : 0.22 * pulse;
                camPitch = 0.35 * Math.sin(Math.PI * 2.0 * phase) * pulse;
                camRoll = -sign * 0.75 * pulse;
            }
            case CHEST -> {
                // Chest-deep: arms held high, head tilted back to breathe, vigorous alternating clawing strokes
                headPitch = -0.22 + 0.05 * breathe - 0.14 * pulse;
                headYaw = sign * 0.20 * pulse;
                headRoll = -sign * 0.08 * pulse;
                bodyPitch = -0.08 - 0.06 * pulse;
                bodyYaw = 0.06 * sway + sign * 0.38 * pulse;
                bodyRoll = 0.05 * sway - sign * 0.10 * pulse;
                bodyBobY = 0.018 * pulse + 0.010 * breathe;
                double lead = -0.72 * pulse;
                double trail = 0.42 * pulse;
                rArmX = -1.52 + 0.10 * breathe + (sign > 0 ? lead : trail);
                lArmX = -1.52 - 0.10 * breathe + (sign < 0 ? lead : trail);
                rArmY = -0.16 - (sign > 0 ? 0.28 : -0.12) * pulse;
                lArmY = 0.16 + (sign < 0 ? 0.28 : -0.12) * pulse;
                rArmZ = -0.30 - 0.08 * breathe - 0.20 * pulse;
                lArmZ = 0.30 + 0.08 * breathe + 0.20 * pulse;
                rLegX = sign > 0 ? -0.32 * pulse : 0.16 * pulse;
                lLegX = sign < 0 ? -0.32 * pulse : 0.16 * pulse;
                camPitch = 0.40 * Math.sin(Math.PI * 2.0 * phase) * pulse;
                camRoll = -sign * 0.95 * pulse;
            }
            case SUBMERGED -> {
                // Nearly/fully submerged: frantic upward reaching arms, rapid shallow tremors
                headPitch = -0.34 + 0.06 * tremor - 0.10 * pulse;
                headYaw = 0.06 * sway + sign * 0.22 * pulse;
                headRoll = -sign * 0.10 * pulse;
                bodyPitch = -0.10 - 0.05 * pulse;
                bodyYaw = 0.08 * sway + sign * 0.40 * pulse;
                bodyRoll = 0.06 * tremor - sign * 0.11 * pulse;
                bodyBobY = 0.012 * pulse + 0.008 * tremor;
                double frantic = Math.sin(Math.PI * 3.0 * phase) * 0.35 * pulse;
                rArmX = -2.42 + 0.12 * tremor + (sign > 0 ? -0.35 * pulse + frantic : 0.28 * pulse - frantic);
                lArmX = -2.42 - 0.12 * tremor + (sign < 0 ? -0.35 * pulse + frantic : 0.28 * pulse - frantic);
                rArmZ = -0.22 - 0.10 * pulse;
                lArmZ = 0.22 + 0.10 * pulse;
                rLegX = sign > 0 ? -0.24 * pulse : 0.14 * pulse;
                lLegX = sign < 0 ? -0.24 * pulse : 0.14 * pulse;
                camPitch = 0.42 * Math.sin(Math.PI * 2.0 * phase) * pulse;
                camRoll = -sign * 1.10 * pulse;
            }
            case WEB -> {
                // Dense web: arms bound closer to torso, tight rapid high-frequency thrashing against silk
                double twitch = Math.sin(Math.PI * 4.0 * phase) * pulse;
                double depthLift = CompatMath.clamp(d * 0.45, 0.0, 0.55);
                headPitch = 0.04 - 0.12 * depthLift + 0.08 * twitch;
                headYaw = sign * 0.14 * pulse + 0.06 * twitch;
                headRoll = -sign * 0.10 * pulse;
                bodyPitch = 0.05 + 0.12 * lean - 0.08 * pulse;
                bodyYaw = 0.04 * tremor + sign * 0.22 * pulse + 0.08 * twitch;
                bodyRoll = 0.03 * tremor - sign * 0.08 * pulse;
                bodyBobY = 0.014 * Math.abs(twitch);
                rArmX = -0.56 - depthLift + (sign > 0 ? -0.26 * pulse : 0.18 * pulse) + 0.14 * twitch;
                lArmX = -0.56 - depthLift + (sign < 0 ? -0.26 * pulse : 0.18 * pulse) - 0.14 * twitch;
                rArmY = 0.32 - 0.10 * pulse;
                lArmY = -0.32 + 0.10 * pulse;
                rArmZ = -0.10 - 0.08 * pulse;
                lArmZ = 0.10 + 0.08 * pulse;
                rLegX = sign > 0 ? -0.42 * pulse : 0.10 * pulse;
                lLegX = sign < 0 ? -0.42 * pulse : 0.10 * pulse;
                camPitch = 0.26 * twitch;
                camRoll = -sign * 0.70 * pulse + 0.25 * twitch;
            }
            default -> {
                return BodyPose.ZERO;
            }
        }

        return new BodyPose(
                stage, w, pulse,
                headPitch * w, headYaw * w, headRoll * w,
                bodyPitch * w, bodyYaw * w, bodyRoll * w, bodyBobY * w,
                rArmX * w, rArmY * w, rArmZ * w,
                lArmX * w, lArmY * w, lArmZ * w,
                rLegX * w, rLegZ * w,
                lLegX * w, lLegZ * w,
                camPitch * w, camRoll * w
        );
    }

    public static Frame sample(double elapsed, double depth, int side) {
        if (!Double.isFinite(elapsed) || elapsed < 0 || elapsed >= 12) return new Frame(0, 0, 0, 0, 0, 0);
        double amplitude = Math.sin(Math.PI * elapsed / 12);
        double deep = Double.isFinite(depth) ? CompatMath.clamp((depth - .35) / .85, 0, 1) : 0;
        double leg = -amplitude * (.95 - .65 * deep);
        return new Frame(amplitude, side == 0 ? leg : 0, side == 1 ? leg : 0,
                (side == 0 ? 1 : -1) * .32 * deep * amplitude, -amplitude * (.25 + .9 * deep),
                .4 * Math.sin(Math.PI * elapsed / 6) * amplitude);
    }

    public static Frame walking(double position, double speed) {
        if (!Double.isFinite(position) || !Double.isFinite(speed)) return sample(-1, 0, 0);
        double amplitude = 1.4 * CompatMath.clamp(speed, 0, 1);
        return new Frame(0, Math.cos(position * .6662) * amplitude, Math.cos(position * .6662 + Math.PI) * amplitude, 0, 0, 0);
    }

    public static Point foot(Frame frame, int side, double yaw, double width) {
        double angle = side == 0 ? frame.rightLeg : frame.leftLeg;
        double lateral = (side == 0 ? -1 : 1) * CompatMath.clamp(Double.isFinite(width) ? width : .6, .1, 2) * .21;
        double lift = .75 * (1 - Math.cos(angle));
        double forward = -.75 * Math.sin(angle);
        double radians = Math.toRadians(Double.isFinite(yaw) ? yaw : 0);
        return new Point(lateral * Math.cos(radians) - forward * Math.sin(radians), .05 + lift,
                lateral * Math.sin(radians) + forward * Math.cos(radians));
    }

    public static double width(String material, double distance) {
        boolean thick = java.util.Set.of("mud", "bog", "morass", "mire", "moor", "wet_peat", "brown_clay", "sinking_clay", "slurry").contains(material == null ? "" : material);
        double stretch = Double.isFinite(distance) ? Math.max(0, distance) : 0;
        return (thick ? .065 : .038) / (1 + .65 * stretch);
    }

    private StrugglePose() {}
}
