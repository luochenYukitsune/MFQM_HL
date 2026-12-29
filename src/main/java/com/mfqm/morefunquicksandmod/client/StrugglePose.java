package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;
import java.util.Set;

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

    /** Material tactile category shaping exertion curves, counter-lean, buoyancy, and micro-motion. */
    public enum MaterialFeel {
        BOARD,
        VISCOUS,
        GRANULAR,
        MUD,
        WEB,
        LIQUID
    }

    /**
     * Eighteen distinctive full-body struggle choreographies selected automatically by trapping stage,
     * material feel, 8-directional/look/action inputs, fatigue/air distress, and consecutive struggle cycle.
     */
    public enum Style {
        /** Classic explosive alternating vertical high-knee yank with opposite shoulder counter-heave. */
        KNEE_YANK,
        /** Synchronous two-handed surface push-off & back-arched chest heave. */
        BOTH_ARMS_HEAVE,
        /** Corkscrew hip & shoulder double-twist wrenching stuck legs free. */
        TORSO_WRENCH,
        /** Staccato 1-2 rapid double-pump pull (quick tug, micro-slip, harder second yank). */
        DOUBLE_JERK,
        /** Aggressive forward-pitched alternating surface clawing & digging crawl escape. */
        SURFACE_CLAW,
        /** Deep backward-leaning counterweight pull-out staring down at stuck feet. */
        HEEL_DRAG_PULL,
        /** Dramatic sideways leverage pry with wide opposite counterbalance arm and hip hike. */
        LATERAL_PRY,
        /** High-frequency multi-beat panic splashing & thrashing when suffocating or sprinting deep. */
        FRANTIC_THRASH,
        /** Heavy drooping slumped heave with visible shoulder sag when exhausted/low-stamina. */
        EXHAUSTED_SLUMP_PULL,
        /** Explosive outward chest-expansion rip & shudder against tight cobwebs or heavy tethers. */
        SILK_RIP_SHRED,
        /** Classic swimming breaststroke: forward reach together followed by a wide outward-back power sweep. */
        BREASTSTROKE_SWEEP,
        /** Diagonal forward-twisting one-armed lunge reaching for solid ground with wide opposite counterbalance. */
        CROSS_REACH_LUNGE,
        /** Skyward two-armed high flailing reach & chin-up gaze trying to grab air, rim, or rescue rope. */
        HIGH_FLAIL_REACH,
        /** Two-phase coiled dip followed by an explosive upward spring-launch pull. */
        CROUCH_SPRING_SURGE,
        /** Dramatic head-back, chest-out reverse arch using back core leverage to yank trapped legs upward. */
        BACK_ARCH_THRUST,
        /** Urgent three-beat rapid staccato stutter-tug against stubborn adhesive or heavy mud suction. */
        TRIPLE_STUTTER_TUG,
        /** Heavy low-shoulder forward ram & opposite high-arm roll shoving against dense restraint. */
        SHOULDER_SHOVE_ROLL,
        /** Rapid 4-beat hand-over-hand climbing scramble pairing high alternating reaches with driven knee lifts. */
        DESPERATE_CLIMB_SCRAMBLE
    }

    /**
     * Ten living-character trapped-idle vignettes that smoothly cycle while trapped between struggles,
     * keeping stationary trapped characters expressive and alive across Vanilla, YSM 14-joint, and first-person.
     */
    public enum IdleAct {
        /** Sweeping left/right anxious look-around searching for rescue with subtle raised search posture. */
        SCAN_FOR_HELP,
        /** Glancing down at stuck feet and tentatively testing a vertical single-leg tug before settling back. */
        TEST_FOOT_TUG,
        /** Momentary balance slip & counter-recovery with wide windmilling stabilizer arms. */
        BALANCE_WINDMILL,
        /** Forward-leaning alternating palms-down pat/press testing the surrounding surface resistance. */
        SURFACE_PAT_CHECK,
        /** Deep chest-lifting inhale followed by a defeated bowed-head, slumped-shoulder exhale sigh. */
        EXHAUSTED_SLUMP_SIGH,
        /** Slow left-right hip & shoulder corkscrew twist probing how tightly the restraint holds. */
        SHOULDER_TWIST_TEST,
        /** Raising one arm outward to flick/shake sticky residue off the hand (or reaching skyward when submerged). */
        WIPE_OR_SHIELD_FACE,
        /** Raising one arm high above the shoulder to wave side-to-side for help while gazing upward. */
        DESPERATE_WAVE_UP,
        /** Alternating taut outward chest-bound strain & shudder against tight cobweb silk strands. */
        WEB_SHIVER_PICK,
        /** Deliberate side-to-side weight-shifting rock trying to loosen stuck boots with body weight. */
        ANKLE_SHIFT_ROCK
    }

    /**
     * Multi-directional movement and action context layered cleanly onto trapped/struggle poses.
     * All scalar values sanitize non-finite inputs safely; {@link #NEUTRAL} reproduces baseline behavior.
     *
     * @param moveForward [-1, +1] W=+1 forward lunge, S=-1 backward heel-dig pull-back
     * @param moveStrafe  [-1, +1] A=-1 sideways left wrench, D=+1 sideways right wrench
     * @param sprint      [0, 1]   sprint-straining intensity (faster, stronger desperate heave)
     * @param jumpStrain  [0, 1]   holding Jump while trapped (coiled upward vertical pull)
     * @param crouch      [0, 1]   holding Sneak/Crouch while trapped (hunkered low defensive brace)
     * @param rescue      [0, 1]   being pulled upward by hand/rope/hook rescue (overhead reach & dangling legs)
     * @param hurtFlinch  [0, 1]   recent damage flinch recoil (suffocation/acid/tar/hit)
     * @param lookPitch   [-1, +1] normalized head pitch (-1 looking up, +1 looking down)
     * @param swingRight  [0, 1]   active right-hand swing/dig/scrape weight
     * @param swingLeft   [0, 1]   active left-hand swing/dig/scrape weight
     * @param gaitPhase   smoothly integrated sticky-trudge phase (NaN falls back to deterministic ageTicks cadence)
     */
    public record ActionContext(
            double moveForward,
            double moveStrafe,
            double sprint,
            double jumpStrain,
            double crouch,
            double rescue,
            double hurtFlinch,
            double lookPitch,
            double swingRight,
            double swingLeft,
            double gaitPhase
    ) {
        public static final ActionContext NEUTRAL = new ActionContext(
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN
        );

        public static ActionContext fromMoveLean(double moveLean) {
            double safe = Double.isFinite(moveLean) ? CompatMath.clamp(moveLean, 0.0, 1.0) : 0.0;
            return safe <= 0.0
                    ? NEUTRAL
                    : new ActionContext(safe, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN);
        }

        public double moveMagnitude() {
            double f = Double.isFinite(moveForward) ? CompatMath.clamp(moveForward, -1.0, 1.0) : 0.0;
            double st = Double.isFinite(moveStrafe) ? CompatMath.clamp(moveStrafe, -1.0, 1.0) : 0.0;
            return Math.min(1.0, Math.hypot(f, st));
        }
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
            double rightLegLift,
            double leftLegLift,
            double cameraPitch,
            double cameraRoll
    ) {
        public BodyPose(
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
            this(
                    stage, weight, pulse,
                    headPitch, headYaw, headRoll,
                    bodyPitch, bodyYaw, bodyRoll, bodyBobY,
                    rightArmPitch, rightArmYaw, rightArmRoll,
                    leftArmPitch, leftArmYaw, leftArmRoll,
                    rightLegPitch, rightLegRoll,
                    leftLegPitch, leftLegRoll,
                    0.0, 0.0,
                    cameraPitch, cameraRoll
            );
        }

        public static final BodyPose ZERO = new BodyPose(
                Stage.NONE, 0, 0,
                0, 0, 0,
                0, 0, 0, 0,
                0, 0, 0,
                0, 0, 0,
                0, 0, 0, 0,
                0, 0,
                0, 0
        );
    }

    private static final Set<String> VISCOUS_MATERIALS = Set.of(
            "tar", "honey", "wax", "sinking_slime", "mucus"
    );
    private static final Set<String> MUD_MATERIALS = Set.of(
            "mud", "deep_mud", "bog", "morass", "mire", "moor",
            "wet_peat", "peat", "brown_clay", "mineral_clay", "sinking_clay", "hardened_clay", "clay",
            "slurry", "moss", "tangleroot_moss", "chocolate", "hot_chocolate", "liquid_chocolate"
    );
    private static final Set<String> LIQUID_MATERIALS = Set.of(
            "liquid_mire", "stable_liquid_mire", "sinky_liquid", "acid", "larvae",
            "swallowing_flesh", "meat", "vore_hole", "meat_hole"
    );
    private static final Set<String> THICK_STRAND_MATERIALS = Set.of(
            "mud", "bog", "morass", "mire", "moor", "wet_peat", "brown_clay", "sinking_clay", "slurry"
    );

    /** Classifies a sinking/adhesive material ID into its tactile animation feel. */
    public static MaterialFeel feelOf(String material) {
        if (material == null || material.isEmpty()) return MaterialFeel.GRANULAR;
        if (material.equals("sticky_board")) return MaterialFeel.BOARD;
        if (material.equals("dense_web")) return MaterialFeel.WEB;
        if (material.equals("glue") || material.endsWith("_glue") || VISCOUS_MATERIALS.contains(material)) {
            return MaterialFeel.VISCOUS;
        }
        if (MUD_MATERIALS.contains(material)) return MaterialFeel.MUD;
        if (LIQUID_MATERIALS.contains(material)) return MaterialFeel.LIQUID;
        return MaterialFeel.GRANULAR;
    }

    public static Stage classify(String material, double depth, boolean tethered) {
        return classifyForEntity(material, depth, tethered, 1.8, false);
    }

    /**
     * Classifies trapping stage accounting for entity standing height and whether eyes are covered.
     * Short entities promote earlier; immersed entities with covered eyes immediately enter {@link Stage#SUBMERGED}.
     */
    public static Stage classifyForEntity(String material, double depth, boolean tethered,
                                          double entityHeight, boolean eyesCovered) {
        String mat = material == null ? "" : material;
        boolean immersed = !mat.isEmpty() && Double.isFinite(depth) && depth > 0.0;
        if (!immersed && !tethered) return Stage.NONE;
        if (mat.equals("sticky_board")) return Stage.STICKY_BOARD;
        if (mat.equals("dense_web")) return Stage.WEB;
        if (!immersed) return Stage.SHALLOW;
        if (eyesCovered) return Stage.SUBMERGED;
        double h = Double.isFinite(entityHeight) ? CompatMath.clamp(entityHeight, 0.5, 3.0) : 1.8;
        double normalizedDepth = depth * (1.8 / h);
        if (normalizedDepth >= 1.35) return Stage.SUBMERGED;
        if (normalizedDepth >= 0.85) return Stage.CHEST;
        if (normalizedDepth >= 0.35) return Stage.WAIST;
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

    /** Smoothly interpolates any signed or unsigned scalar channel toward {@code target} at {@code ratePerTick}. */
    public static double nextSmooth(double current, double target, double ratePerTick, double deltaTicks) {
        double safeTarget = Double.isFinite(target) ? CompatMath.clamp(target, -1.0, 1.0) : 0.0;
        double safeCurrent = Double.isFinite(current) ? CompatMath.clamp(current, -1.0, 1.0) : 0.0;
        if (!Double.isFinite(deltaTicks) || deltaTicks <= 0.0 || !Double.isFinite(ratePerTick) || ratePerTick <= 0.0) {
            return safeCurrent;
        }
        double step = Math.min(1.0, deltaTicks * ratePerTick);
        double next = safeCurrent + (safeTarget - safeCurrent) * step;
        return Math.abs(next - safeTarget) <= 1.0e-5 ? safeTarget : CompatMath.clamp(next, -1.0, 1.0);
    }

    /** Per-tick sticky-trudge phase increment scaled by fatigue, sprint urgency, and crouch steadiness. */
    public static double gaitStepRate(double stamina, double sprint, double crouch) {
        double s = Double.isFinite(stamina) ? CompatMath.clamp(stamina, 0.45, 1.0) : 1.0;
        double sp = Double.isFinite(sprint) ? CompatMath.clamp(sprint, 0.0, 1.0) : 0.0;
        double cr = Double.isFinite(crouch) ? CompatMath.clamp(crouch, 0.0, 1.0) : 0.0;
        return 0.28 * (0.80 + 0.20 * s) * (1.0 + 0.38 * sp) * (1.0 - 0.22 * cr);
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

    /** Duration (ticks) of one living-character trapped-idle vignette (4.2 seconds). */
    public static final double IDLE_ACT_PERIOD_TICKS = 84.0;
    /** Exact multiple of {@code IDLE_ACT_PERIOD_TICKS * 2520} so huge {@code ageTicks} wraps without vignette seam pops. */
    private static final double AGE_TICKS_WRAP_PERIOD = IDLE_ACT_PERIOD_TICKS * 2520.0 * 10.0;

    private static final IdleAct[] BOARD_IDLE_CYCLE = {
            IdleAct.SCAN_FOR_HELP, IdleAct.TEST_FOOT_TUG, IdleAct.BALANCE_WINDMILL,
            IdleAct.ANKLE_SHIFT_ROCK, IdleAct.SURFACE_PAT_CHECK, IdleAct.SHOULDER_TWIST_TEST,
            IdleAct.DESPERATE_WAVE_UP, IdleAct.WIPE_OR_SHIELD_FACE, IdleAct.EXHAUSTED_SLUMP_SIGH
    };
    private static final IdleAct[] IMMERSION_IDLE_CYCLE = {
            IdleAct.SCAN_FOR_HELP, IdleAct.BALANCE_WINDMILL, IdleAct.SURFACE_PAT_CHECK,
            IdleAct.DESPERATE_WAVE_UP, IdleAct.TEST_FOOT_TUG, IdleAct.SHOULDER_TWIST_TEST,
            IdleAct.WIPE_OR_SHIELD_FACE, IdleAct.ANKLE_SHIFT_ROCK, IdleAct.EXHAUSTED_SLUMP_SIGH
    };
    private static final IdleAct[] WEB_IDLE_CYCLE = {
            IdleAct.WEB_SHIVER_PICK, IdleAct.SCAN_FOR_HELP, IdleAct.SHOULDER_TWIST_TEST,
            IdleAct.TEST_FOOT_TUG, IdleAct.EXHAUSTED_SLUMP_SIGH, IdleAct.BALANCE_WINDMILL,
            IdleAct.ANKLE_SHIFT_ROCK
    };

    /**
     * Smooth C1 window envelope in {@code [0, 1]} for the current trapped-idle vignette.
     * Strictly {@code 0.0} at act boundaries ({@code u <= 0.06} or {@code u >= 0.94}, including {@code ageTicks == 0})
     * so transitions between vignettes never pop.
     */
    public static double idleActEnvelope(double ageTicks) {
        double safeT = Double.isFinite(ageTicks)
                ? (Math.abs(ageTicks) > 1.0e7 ? Math.IEEEremainder(ageTicks, AGE_TICKS_WRAP_PERIOD) : ageTicks)
                : 0.0;
        double slotFloor = Math.floor(safeT / IDLE_ACT_PERIOD_TICKS);
        double u = (safeT - slotFloor * IDLE_ACT_PERIOD_TICKS) / IDLE_ACT_PERIOD_TICKS;
        if (u <= 0.06 || u >= 0.94) {
            return 0.0;
        }
        double w = (u - 0.06) / 0.88;
        return Math.pow(Math.sin(Math.PI * w), 1.5);
    }

    /** Normalized phase {@code [0, 1]} within the active interior of the current trapped-idle vignette. */
    public static double idleActPhase(double ageTicks) {
        double safeT = Double.isFinite(ageTicks)
                ? (Math.abs(ageTicks) > 1.0e7 ? Math.IEEEremainder(ageTicks, AGE_TICKS_WRAP_PERIOD) : ageTicks)
                : 0.0;
        double slotFloor = Math.floor(safeT / IDLE_ACT_PERIOD_TICKS);
        double u = (safeT - slotFloor * IDLE_ACT_PERIOD_TICKS) / IDLE_ACT_PERIOD_TICKS;
        return CompatMath.clamp((u - 0.06) / 0.88, 0.0, 1.0);
    }

    /**
     * Deterministic, side-independent living trapped-idle vignette selector.
     * Shares one unified immersion schedule across {@code SHALLOW..SUBMERGED} so depth seams stay C-infinity continuous.
     */
    public static IdleAct selectIdleAct(
            Stage stage,
            MaterialFeel feel,
            double ageTicks,
            double stamina,
            double airRatio
    ) {
        if (stage == null || stage == Stage.NONE) {
            return IdleAct.SCAN_FOR_HELP;
        }
        double safeT = Double.isFinite(ageTicks)
                ? (Math.abs(ageTicks) > 1.0e7 ? Math.IEEEremainder(ageTicks, AGE_TICKS_WRAP_PERIOD) : ageTicks)
                : 0.0;
        double safeStamina = Double.isFinite(stamina) ? CompatMath.clamp(stamina, 0.45, 1.0) : 1.0;
        double safeAir = Double.isFinite(airRatio) ? CompatMath.clamp(airRatio, 0.0, 1.0) : 1.0;
        int slot = Math.floorMod((int) Math.floor(safeT / IDLE_ACT_PERIOD_TICKS), 2520);

        if (safeAir < 0.45 && (slot & 1) == 1) {
            return stage == Stage.WEB ? IdleAct.WEB_SHIVER_PICK : IdleAct.DESPERATE_WAVE_UP;
        }
        if (safeStamina < 0.62 && slot % 3 == 2) {
            return IdleAct.EXHAUSTED_SLUMP_SIGH;
        }
        if (stage == Stage.WEB) {
            return WEB_IDLE_CYCLE[slot % WEB_IDLE_CYCLE.length];
        }
        if (feel == MaterialFeel.WEB && slot % 4 == 3) {
            return IdleAct.WEB_SHIVER_PICK;
        }
        if (stage == Stage.STICKY_BOARD) {
            return BOARD_IDLE_CYCLE[slot % BOARD_IDLE_CYCLE.length];
        }
        return IMMERSION_IDLE_CYCLE[slot % IMMERSION_IDLE_CYCLE.length];
    }

    private static final Style[] WEB_CYCLE = {
            Style.SILK_RIP_SHRED, Style.TORSO_WRENCH, Style.SHOULDER_SHOVE_ROLL,
            Style.DOUBLE_JERK, Style.TRIPLE_STUTTER_TUG, Style.BOTH_ARMS_HEAVE,
            Style.DESPERATE_CLIMB_SCRAMBLE, Style.FRANTIC_THRASH
    };
    private static final Style[] BOARD_CYCLE = {
            Style.KNEE_YANK, Style.DOUBLE_JERK, Style.HEEL_DRAG_PULL,
            Style.BOTH_ARMS_HEAVE, Style.LATERAL_PRY, Style.TORSO_WRENCH,
            Style.CROUCH_SPRING_SURGE, Style.BACK_ARCH_THRUST, Style.TRIPLE_STUTTER_TUG,
            Style.SHOULDER_SHOVE_ROLL
    };
    private static final Style[] SHALLOW_CYCLE = {
            Style.KNEE_YANK, Style.BOTH_ARMS_HEAVE, Style.CROSS_REACH_LUNGE,
            Style.LATERAL_PRY, Style.CROUCH_SPRING_SURGE, Style.DOUBLE_JERK,
            Style.BACK_ARCH_THRUST, Style.TORSO_WRENCH, Style.HEEL_DRAG_PULL
    };
    private static final Style[] DEEP_CYCLE = {
            Style.SURFACE_CLAW, Style.BREASTSTROKE_SWEEP, Style.BOTH_ARMS_HEAVE,
            Style.DESPERATE_CLIMB_SCRAMBLE, Style.TORSO_WRENCH, Style.HIGH_FLAIL_REACH,
            Style.DOUBLE_JERK, Style.SHOULDER_SHOVE_ROLL, Style.LATERAL_PRY, Style.FRANTIC_THRASH
    };
    private static final Style[] DEEP_FLUID_CYCLE = {
            Style.BREASTSTROKE_SWEEP, Style.SURFACE_CLAW, Style.DESPERATE_CLIMB_SCRAMBLE,
            Style.BOTH_ARMS_HEAVE, Style.HIGH_FLAIL_REACH, Style.TORSO_WRENCH,
            Style.TRIPLE_STUTTER_TUG, Style.LATERAL_PRY, Style.FRANTIC_THRASH
    };
    private static final Style[] SUBMERGED_CYCLE = {
            Style.FRANTIC_THRASH, Style.HIGH_FLAIL_REACH, Style.BREASTSTROKE_SWEEP,
            Style.DESPERATE_CLIMB_SCRAMBLE, Style.BOTH_ARMS_HEAVE, Style.SURFACE_CLAW,
            Style.TRIPLE_STUTTER_TUG, Style.TORSO_WRENCH
    };

    /**
     * Context-aware, non-repetitive struggle choreography selector synchronized across multiplayer via
     * {@code struggleSequence}. Should be latched once at struggle impulse onset to prevent mid-pull pops.
     */
    public static Style selectStyle(
            Stage stage,
            MaterialFeel feel,
            ActionContext action,
            double stamina,
            double airRatio,
            int struggleSequence
    ) {
        if (stage == null || stage == Stage.NONE) {
            return Style.KNEE_YANK;
        }
        ActionContext ctx = action == null ? ActionContext.NEUTRAL : action;
        double safeAir = Double.isFinite(airRatio) ? CompatMath.clamp(airRatio, 0.0, 1.0) : 1.0;
        double safeStamina = Double.isFinite(stamina) ? CompatMath.clamp(stamina, 0.45, 1.0) : 1.0;
        int seq = Math.max(0, struggleSequence);

        // 1. Physiological urgency overrides: suffocation panic & visible exhaustion slump.
        if (safeAir < 0.45) {
            return switch (seq % 4) {
                case 0 -> Style.FRANTIC_THRASH;
                case 1 -> stage == Stage.WEB ? Style.SILK_RIP_SHRED : Style.HIGH_FLAIL_REACH;
                case 2 -> stage == Stage.WEB ? Style.TRIPLE_STUTTER_TUG : Style.DESPERATE_CLIMB_SCRAMBLE;
                default -> Style.BOTH_ARMS_HEAVE;
            };
        }
        if (safeStamina < 0.62 && (seq & 1) == 1) {
            return Style.EXHAUSTED_SLUMP_PULL;
        }

        // 2. Dense cobweb favors signature taut silk-ripping, shoulder-shoving, and wrenching moves.
        if (stage == Stage.WEB) {
            return WEB_CYCLE[seq % WEB_CYCLE.length];
        }

        // 3. Player directional, gaze, and action combos immediately trigger matching iconic choreographies.
        double fwd = Double.isFinite(ctx.moveForward()) ? CompatMath.clamp(ctx.moveForward(), -1.0, 1.0) : 0.0;
        double strafe = Double.isFinite(ctx.moveStrafe()) ? CompatMath.clamp(ctx.moveStrafe(), -1.0, 1.0) : 0.0;
        double sprint = Double.isFinite(ctx.sprint()) ? CompatMath.clamp(ctx.sprint(), 0.0, 1.0) : 0.0;
        double jumpStrain = Double.isFinite(ctx.jumpStrain()) ? CompatMath.clamp(ctx.jumpStrain(), 0.0, 1.0) : 0.0;
        double crouch = Double.isFinite(ctx.crouch()) ? CompatMath.clamp(ctx.crouch(), 0.0, 1.0) : 0.0;
        double lookPitch = Double.isFinite(ctx.lookPitch()) ? CompatMath.clamp(ctx.lookPitch(), -1.0, 1.0) : 0.0;

        if (crouch > 0.45 && jumpStrain > 0.45) {
            return (seq & 1) == 0 ? Style.CROUCH_SPRING_SURGE : Style.BOTH_ARMS_HEAVE;
        }
        if (crouch > 0.45) {
            return switch (seq % 4) {
                case 0 -> Style.TORSO_WRENCH;
                case 1 -> Style.CROUCH_SPRING_SURGE;
                case 2 -> Style.SHOULDER_SHOVE_ROLL;
                default -> Style.LATERAL_PRY;
            };
        }
        if (sprint > 0.45 && (stage == Stage.WAIST || stage == Stage.CHEST || stage == Stage.SUBMERGED
                || (Math.abs(fwd) <= 0.35 && Math.abs(strafe) <= 0.35))) {
            return switch (seq % 3) {
                case 0 -> Style.FRANTIC_THRASH;
                case 1 -> Style.DOUBLE_JERK;
                default -> Style.DESPERATE_CLIMB_SCRAMBLE;
            };
        }
        // Diagonal movement combos (W+A/D forward-diagonal lunge, S+A/D rear-diagonal arch).
        if (fwd > 0.35 && Math.abs(strafe) > 0.35) {
            return switch (seq % 3) {
                case 0 -> Style.CROSS_REACH_LUNGE;
                case 1 -> Style.DESPERATE_CLIMB_SCRAMBLE;
                default -> Style.SHOULDER_SHOVE_ROLL;
            };
        }
        if (fwd < -0.35 && Math.abs(strafe) > 0.35) {
            return switch (seq % 3) {
                case 0 -> Style.BACK_ARCH_THRUST;
                case 1 -> Style.HEEL_DRAG_PULL;
                default -> Style.LATERAL_PRY;
            };
        }
        if (fwd < -0.35) {
            return switch (seq % 3) {
                case 0 -> Style.HEEL_DRAG_PULL;
                case 1 -> Style.BACK_ARCH_THRUST;
                default -> Style.BOTH_ARMS_HEAVE;
            };
        }
        if (Math.abs(strafe) > 0.35 && Math.abs(strafe) >= Math.abs(fwd)) {
            return switch (seq % 3) {
                case 0 -> Style.LATERAL_PRY;
                case 1 -> Style.SHOULDER_SHOVE_ROLL;
                default -> Style.TORSO_WRENCH;
            };
        }
        if (fwd > 0.35) {
            if (stage == Stage.STICKY_BOARD || stage == Stage.SHALLOW) {
                return switch (seq % 4) {
                    case 0 -> Style.KNEE_YANK;
                    case 1 -> Style.SURFACE_CLAW;
                    case 2 -> Style.CROSS_REACH_LUNGE;
                    default -> Style.TRIPLE_STUTTER_TUG;
                };
            }
            return switch (seq % 4) {
                case 0 -> Style.SURFACE_CLAW;
                case 1 -> Style.BREASTSTROKE_SWEEP;
                case 2 -> Style.DESPERATE_CLIMB_SCRAMBLE;
                default -> Style.BOTH_ARMS_HEAVE;
            };
        }
        if (jumpStrain > 0.45) {
            return switch (seq % 3) {
                case 0 -> Style.BOTH_ARMS_HEAVE;
                case 1 -> Style.CROUCH_SPRING_SURGE;
                default -> Style.HIGH_FLAIL_REACH;
            };
        }
        // Expressive gaze-driven choreographies when pressing neutral F while looking up or down.
        if (lookPitch < -0.45) {
            return (seq & 1) == 0 ? Style.HIGH_FLAIL_REACH : Style.BACK_ARCH_THRUST;
        }
        if (lookPitch > 0.55 && (stage == Stage.STICKY_BOARD || stage == Stage.SHALLOW)) {
            return (seq & 1) == 0 ? Style.HEEL_DRAG_PULL : Style.TRIPLE_STUTTER_TUG;
        }

        // 4. Neutral F presses cycle cleanly through rich, non-repeating stage- and material-curated choreographies.
        return switch (stage) {
            case STICKY_BOARD -> BOARD_CYCLE[seq % BOARD_CYCLE.length];
            case SHALLOW -> SHALLOW_CYCLE[seq % SHALLOW_CYCLE.length];
            case WAIST, CHEST -> (feel == MaterialFeel.LIQUID || feel == MaterialFeel.MUD)
                    ? DEEP_FLUID_CYCLE[seq % DEEP_FLUID_CYCLE.length]
                    : DEEP_CYCLE[seq % DEEP_CYCLE.length];
            case SUBMERGED -> SUBMERGED_CYCLE[seq % SUBMERGED_CYCLE.length];
            default -> Style.KNEE_YANK;
        };
    }

    /**
     * Evaluates combined trapped-idle + active-struggle full-body pose using default granular feel and full air.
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
        return evaluate(stage, MaterialFeel.GRANULAR, ageTicks, elapsedStruggle, side, depth, stamina, moveLean, 1.0, blend);
    }

    /**
     * Evaluates combined trapped-idle + active-struggle full-body pose with material feel and air-desperation layers.
     *
     * @param stage           classified trapping stage
     * @param feel            material tactile category (null defaults to {@link MaterialFeel#GRANULAR})
     * @param ageTicks        continuous entity age in ticks (for idle breathing/sway/tremor)
     * @param elapsedStruggle ticks since last accepted struggle press (< 0 when idle)
     * @param side            alternating struggle side (0 = right, 1 = left)
     * @param depth           sinking depth in blocks
     * @param stamina         vigor multiplier in [0.45, 1.0]
     * @param moveLean        0..1 forward effort while trying to walk against restraint
     * @param airRatio        remaining air supply ratio in [0, 1] (low air drives panic reach and tremor)
     * @param blend           0..1 smooth entry/exit weight
     */
    public static BodyPose evaluate(
            Stage stage,
            MaterialFeel feel,
            double ageTicks,
            double elapsedStruggle,
            int side,
            double depth,
            double stamina,
            double moveLean,
            double airRatio,
            double blend
    ) {
        return evaluate(stage, feel, ageTicks, elapsedStruggle, side, depth, stamina,
                ActionContext.fromMoveLean(moveLean), airRatio, blend);
    }

    /**
     * Full directional and multi-action trapped/struggle pose evaluation using {@link Style#KNEE_YANK}.
     */
    public static BodyPose evaluate(
            Stage stage,
            MaterialFeel feel,
            double ageTicks,
            double elapsedStruggle,
            int side,
            double depth,
            double stamina,
            ActionContext action,
            double airRatio,
            double blend
    ) {
        return evaluate(stage, feel, ageTicks, elapsedStruggle, side, depth, stamina, action, airRatio, blend, Style.KNEE_YANK);
    }

    /**
     * Full directional, multi-action, and multi-choreography trapped/struggle pose evaluation.
     * Supports all 18 distinctive {@link Style} choreographies, all 10 living trapped-idle {@link IdleAct}
     * vignettes, living idle micro-behaviors (look-around glances, foot checks, deep sighs, silk shudders),
     * all 8 horizontal movement directions (W/S/A/D and diagonals),
     * sprint-trudge, jump-strain, crouch brace, rescue extraction, damage flinch, look-pitch follow-through,
     * and one-handed swing counter-bracing while remaining strictly non-clipping and single-foot grounded.
     */
    public static BodyPose evaluate(
            Stage stage,
            MaterialFeel feel,
            double ageTicks,
            double elapsedStruggle,
            int side,
            double depth,
            double stamina,
            ActionContext action,
            double airRatio,
            double blend,
            Style style
    ) {
        if (stage == null || stage == Stage.NONE || !Double.isFinite(blend) || blend <= 1.0e-4) {
            return BodyPose.ZERO;
        }

        MaterialFeel safeFeel = feel == null ? MaterialFeel.GRANULAR : feel;
        ActionContext ctx = action == null ? ActionContext.NEUTRAL : action;
        Style safeStyle = style == null ? Style.KNEE_YANK : style;
        double w = CompatMath.clamp(blend, 0.0, 1.0);
        double t = Double.isFinite(ageTicks)
                ? (Math.abs(ageTicks) > 1.0e7 ? Math.IEEEremainder(ageTicks, AGE_TICKS_WRAP_PERIOD) : ageTicks)
                : 0.0;
        double s = Double.isFinite(stamina) ? CompatMath.clamp(stamina, 0.45, 1.0) : 1.0;
        double d = Double.isFinite(depth) ? CompatMath.clamp(depth, 0.0, 10.0) : 0.0;
        double safeAir = Double.isFinite(airRatio) ? CompatMath.clamp(airRatio, 0.0, 1.0) : 1.0;
        double sign = (side & 1) == 0 ? 1.0 : -1.0;

        // Sanitize directional movement vector (unit-capped so diagonals never over-saturate).
        double rawFwd = Double.isFinite(ctx.moveForward()) ? CompatMath.clamp(ctx.moveForward(), -1.0, 1.0) : 0.0;
        double rawStrafe = Double.isFinite(ctx.moveStrafe()) ? CompatMath.clamp(ctx.moveStrafe(), -1.0, 1.0) : 0.0;
        double rawMag = Math.hypot(rawFwd, rawStrafe);
        double moveMag = Math.min(1.0, rawMag);
        double normFwd = rawMag > 1.0 ? rawFwd / rawMag : rawFwd;
        double normStrafe = rawMag > 1.0 ? rawStrafe / rawMag : rawStrafe;
        double fwd = Math.max(0.0, normFwd);
        double back = Math.max(0.0, -normFwd);
        double strafeRight = Math.max(0.0, normStrafe); // D (+1)
        double strafeLeft = Math.max(0.0, -normStrafe); // A (-1)

        double sprint = Double.isFinite(ctx.sprint()) ? CompatMath.clamp(ctx.sprint(), 0.0, 1.0) : 0.0;
        double jumpStrain = Double.isFinite(ctx.jumpStrain()) ? CompatMath.clamp(ctx.jumpStrain(), 0.0, 1.0) : 0.0;
        double crouch = Double.isFinite(ctx.crouch()) ? CompatMath.clamp(ctx.crouch(), 0.0, 1.0) : 0.0;
        double rescue = Double.isFinite(ctx.rescue()) ? CompatMath.clamp(ctx.rescue(), 0.0, 1.0) : 0.0;
        double flinch = Double.isFinite(ctx.hurtFlinch()) ? CompatMath.clamp(ctx.hurtFlinch(), 0.0, 1.0) : 0.0;
        double lookPitch = Double.isFinite(ctx.lookPitch()) ? CompatMath.clamp(ctx.lookPitch(), -1.0, 1.0) : 0.0;
        double swingRight = Double.isFinite(ctx.swingRight()) ? CompatMath.clamp(ctx.swingRight(), 0.0, 1.0) : 0.0;
        double swingLeft = Double.isFinite(ctx.swingLeft()) ? CompatMath.clamp(ctx.swingLeft(), 0.0, 1.0) : 0.0;
        double swingDiff = swingRight - swingLeft;
        double swingMax = Math.max(swingRight, swingLeft);

        double duration = struggleDuration(s);
        double phase = 0.0;
        double pulse = 0.0;
        double followThrough = 0.0;
        if (Double.isFinite(elapsedStruggle) && elapsedStruggle > 0.0 && elapsedStruggle < duration) {
            phase = elapsedStruggle / duration;
            pulse = exertionEnvelope(phase, safeFeel) * s;
            if (phase > 0.08) {
                double lagPhase = (phase - 0.08) / 0.92;
                followThrough = exertionEnvelope(lagPhase, safeFeel) * s;
            }
        }
        // Secondary inertia: negative during explosive pull onset, positive during recovery settle.
        double recoil = followThrough - pulse;
        double struggleVigor = 1.0 + 0.12 * sprint - 0.12 * crouch;

        double fatigue = CompatMath.clamp((1.0 - s) / 0.55, 0.0, 1.0);
        double distress = CompatMath.clamp((0.5 - safeAir) / 0.5, 0.0, 1.0);
        double breathRate = 1.0 + 0.85 * distress + 0.20 * sprint;
        double breathAmp = (1.0 + 0.30 * fatigue + 0.40 * distress + 0.15 * sprint) * (1.0 - 0.25 * crouch);
        double breathe = (Math.sin(t * 0.14 * breathRate) + 0.35 * Math.sin(t * 0.28 * breathRate + 0.6)) * breathAmp;
        double swayScale = (1.0 - 0.35 * crouch) * (1.0 - 0.55 * rescue);
        double sway = (Math.sin(t * 0.095) + 0.28 * Math.sin(t * 0.21 + 1.1)) * swayScale;
        double tremor = Math.sin(t * 0.65) + 0.30 * Math.sin(t * 1.15 + 0.4);
        double panicTremor = (Math.sin(t * 0.92) + 0.45 * Math.sin(t * 1.47 + 0.7)) * distress;
        double jumpTremor = Math.sin(t * 1.15) * jumpStrain;
        double flinchShiver = Math.sin(t * 1.85) * flinch;

        // Living-character trapped idle micro-behaviors (strictly side-independent at pulse == 0,
        // C^infinity smooth in ageTicks, and yielding cleanly to active struggles, rescue, and movement).
        double idleAlive = (1.0 - Math.min(1.0, pulse * 2.5))
                * (1.0 - Math.min(1.0, rescue * 2.0))
                * (1.0 - 0.65 * moveMag);
        double glanceGate = Math.pow(Math.max(0.0, Math.sin(t * 0.052)), 4.0) * idleAlive;
        double idleGlanceYaw = 0.30 * Math.sin(t * 0.026 + 0.4) * glanceGate;
        double idleFootCheckPitch = 0.14 * Math.pow(Math.max(0.0, -Math.sin(t * 0.042)), 3.0)
                * idleAlive * (1.0 - 0.5 * crouch);
        double idleSigh = Math.pow(Math.max(0.0, Math.sin(t * 0.052 + 0.7)), 6.0)
                * idleAlive * (1.0 - crouch) * (0.055 + 0.065 * fatigue + 0.055 * distress);
        double webIdleShudder = safeFeel == MaterialFeel.WEB
                ? Math.pow(Math.max(0.0, Math.sin(t * 0.085)), 8.0) * Math.sin(t * 1.45) * 0.08 * idleAlive
                : 0.0;

        // Multi-act living-character trapped-idle vignettes (10 curated performances cycling every 4.2s).
        // Strictly side-independent at pulse == 0, C1-windowed to exact 0.0 at act seams (including t == 0),
        // and cleanly suppressed during active struggles, walking, rescue, and crouching.
        double idleActWeight = idleActEnvelope(t) * idleAlive * (1.0 - crouch);
        double iaHeadPitch = 0.0;
        double iaHeadYaw = 0.0;
        double iaHeadRoll = 0.0;
        double iaBodyPitch = 0.0;
        double iaBodyYaw = 0.0;
        double iaBodyRoll = 0.0;
        double iaBodyBobY = 0.0;
        double iaRArmX = 0.0;
        double iaLArmX = 0.0;
        double iaRArmRoll = 0.0;
        double iaLArmRoll = 0.0;
        double iaRArmYaw = 0.0;
        double iaLArmYaw = 0.0;
        double iaRightLegTug = 0.0;
        double iaLeftLegTug = 0.0;
        double iaLegSplayAdd = 0.0;
        if (idleActWeight > 1.0e-5) {
            IdleAct idleAct = selectIdleAct(stage, safeFeel, t, s, safeAir);
            double iaPhase = idleActPhase(t);
            int actSlot = (int) Math.floor(t / IDLE_ACT_PERIOD_TICKS);
            double actDir = (actSlot & 1) == 0 ? 1.0 : -1.0;
            double iaSin1 = Math.sin(Math.PI * iaPhase);
            double iaSin2 = Math.sin(Math.PI * 2.0 * iaPhase);
            double iaSin3 = Math.sin(Math.PI * 3.0 * iaPhase);
            double iaSin4 = Math.sin(Math.PI * 4.0 * iaPhase);
            switch (idleAct) {
                case SCAN_FOR_HELP -> {
                    iaHeadPitch = (-0.16 - 0.10 * distress) * idleActWeight;
                    iaHeadYaw = actDir * 0.56 * iaSin2 * idleActWeight;
                    iaHeadRoll = -actDir * 0.14 * iaSin2 * idleActWeight;
                    iaBodyYaw = actDir * 0.28 * iaSin2 * idleActWeight;
                    iaBodyRoll = -actDir * 0.08 * iaSin2 * idleActWeight;
                    iaRArmX = (actDir > 0 ? -0.42 : -0.14) * idleActWeight;
                    iaLArmX = (actDir < 0 ? -0.42 : -0.14) * idleActWeight;
                    iaRArmRoll = 0.12 * idleActWeight;
                    iaLArmRoll = 0.12 * idleActWeight;
                }
                case TEST_FOOT_TUG -> {
                    double tugPulse = Math.pow(iaSin1, 2.0) * idleActWeight;
                    iaHeadPitch = 0.36 * idleActWeight;
                    iaHeadYaw = actDir * 0.16 * tugPulse;
                    iaHeadRoll = -actDir * 0.14 * tugPulse;
                    iaBodyPitch = (0.14 - 0.24 * Math.pow(iaSin1, 3.0)) * idleActWeight;
                    iaBodyYaw = actDir * 0.24 * tugPulse;
                    iaBodyRoll = -actDir * 0.20 * tugPulse;
                    iaBodyBobY = 0.026 * tugPulse;
                    iaRArmX = (actDir > 0 ? 0.24 : -0.48) * tugPulse;
                    iaLArmX = (actDir < 0 ? 0.24 : -0.48) * tugPulse;
                    iaRArmRoll = 0.16 * tugPulse;
                    iaLArmRoll = 0.16 * tugPulse;
                    if (actDir > 0) {
                        iaRightLegTug = 0.58 * tugPulse;
                    } else {
                        iaLeftLegTug = 0.58 * tugPulse;
                    }
                    iaLegSplayAdd = 0.05 * tugPulse;
                }
                case BALANCE_WINDMILL -> {
                    iaHeadRoll = -actDir * 0.22 * iaSin2 * idleActWeight;
                    iaHeadYaw = -actDir * 0.18 * iaSin2 * idleActWeight;
                    iaBodyPitch = -0.12 * Math.abs(iaSin2) * idleActWeight;
                    iaBodyYaw = actDir * 0.30 * iaSin2 * idleActWeight;
                    iaBodyRoll = actDir * 0.26 * iaSin2 * idleActWeight;
                    iaBodyBobY = -0.018 * Math.abs(iaSin2) * idleActWeight;
                    iaRArmX = (-0.34 + 0.42 * actDir * iaSin2) * idleActWeight;
                    iaLArmX = (-0.34 - 0.42 * actDir * iaSin2) * idleActWeight;
                    iaRArmRoll = 0.28 * idleActWeight;
                    iaLArmRoll = 0.28 * idleActWeight;
                    iaRArmYaw = 0.16 * idleActWeight;
                    iaLArmYaw = 0.16 * idleActWeight;
                    iaLegSplayAdd = 0.08 * idleActWeight;
                }
                case SURFACE_PAT_CHECK -> {
                    iaHeadPitch = 0.28 * idleActWeight;
                    iaBodyPitch = 0.28 * idleActWeight;
                    iaBodyYaw = actDir * 0.14 * iaSin3 * idleActWeight;
                    iaBodyBobY = -0.016 * idleActWeight;
                    iaRArmX = (-0.52 + 0.24 * actDir * iaSin3) * idleActWeight;
                    iaLArmX = (-0.52 - 0.24 * actDir * iaSin3) * idleActWeight;
                    iaRArmRoll = 0.14 * idleActWeight;
                    iaLArmRoll = 0.14 * idleActWeight;
                    iaRArmYaw = 0.10 * idleActWeight;
                    iaLArmYaw = 0.10 * idleActWeight;
                }
                case EXHAUSTED_SLUMP_SIGH -> {
                    double inhaleExhale = Math.sin(Math.PI * (2.0 * iaPhase - 0.25));
                    double slump = Math.max(0.0, -inhaleExhale) * idleActWeight;
                    double lift = Math.max(0.0, inhaleExhale) * idleActWeight;
                    iaHeadPitch = (0.38 * slump - 0.14 * lift);
                    iaHeadRoll = actDir * 0.12 * slump;
                    iaBodyPitch = (0.28 * slump - 0.12 * lift);
                    iaBodyBobY = (-0.028 * slump + 0.020 * lift);
                    iaRArmX = (0.28 * slump - 0.14 * lift);
                    iaLArmX = (0.28 * slump - 0.14 * lift);
                    iaRArmRoll = -0.06 * slump + 0.08 * lift;
                    iaLArmRoll = -0.06 * slump + 0.08 * lift;
                }
                case SHOULDER_TWIST_TEST -> {
                    iaHeadYaw = -actDir * 0.18 * iaSin2 * idleActWeight;
                    iaBodyYaw = actDir * 0.44 * iaSin2 * idleActWeight;
                    iaBodyRoll = -actDir * 0.16 * iaSin2 * idleActWeight;
                    iaRArmX = -0.26 * actDir * iaSin2 * idleActWeight;
                    iaLArmX = 0.26 * actDir * iaSin2 * idleActWeight;
                    iaRArmRoll = 0.14 * idleActWeight;
                    iaLArmRoll = 0.14 * idleActWeight;
                    iaLegSplayAdd = 0.06 * idleActWeight;
                }
                case WIPE_OR_SHIELD_FACE -> {
                    double flick = iaSin4 * idleActWeight;
                    iaHeadPitch = -0.10 * idleActWeight;
                    iaHeadYaw = actDir * 0.26 * idleActWeight;
                    iaHeadRoll = -actDir * 0.16 * idleActWeight;
                    iaBodyYaw = -actDir * 0.16 * idleActWeight;
                    iaBodyRoll = -actDir * 0.12 * idleActWeight;
                    if (actDir > 0) {
                        iaRArmX = (-0.74 + 0.22 * iaSin4) * idleActWeight;
                        iaLArmX = 0.14 * idleActWeight;
                        iaRArmRoll = 0.24 * idleActWeight + 0.08 * Math.abs(flick);
                        iaLArmRoll = 0.08 * idleActWeight;
                        iaRArmYaw = 0.20 * idleActWeight;
                    } else {
                        iaLArmX = (-0.74 + 0.22 * iaSin4) * idleActWeight;
                        iaRArmX = 0.14 * idleActWeight;
                        iaLArmRoll = 0.24 * idleActWeight + 0.08 * Math.abs(flick);
                        iaRArmRoll = 0.08 * idleActWeight;
                        iaLArmYaw = 0.20 * idleActWeight;
                    }
                }
                case DESPERATE_WAVE_UP -> {
                    double wave = iaSin4 * idleActWeight;
                    iaHeadPitch = -0.34 * idleActWeight;
                    iaHeadYaw = actDir * 0.22 * idleActWeight + 0.10 * wave;
                    iaHeadRoll = -actDir * 0.12 * idleActWeight;
                    iaBodyPitch = -0.16 * idleActWeight;
                    iaBodyYaw = -actDir * 0.18 * idleActWeight;
                    iaBodyRoll = -actDir * 0.14 * idleActWeight;
                    iaBodyBobY = 0.022 * idleActWeight;
                    if (actDir > 0) {
                        iaRArmX = (-0.82 + 0.14 * iaSin4) * idleActWeight;
                        iaLArmX = 0.12 * idleActWeight;
                        iaRArmRoll = (0.28 + 0.10 * iaSin4) * idleActWeight;
                        iaLArmRoll = 0.10 * idleActWeight;
                        iaRArmYaw = 0.18 * idleActWeight;
                    } else {
                        iaLArmX = (-0.82 + 0.14 * iaSin4) * idleActWeight;
                        iaRArmX = 0.12 * idleActWeight;
                        iaLArmRoll = (0.28 + 0.10 * iaSin4) * idleActWeight;
                        iaRArmRoll = 0.10 * idleActWeight;
                        iaLArmYaw = 0.18 * idleActWeight;
                    }
                }
                case WEB_SHIVER_PICK -> {
                    double twitch = Math.sin(Math.PI * 6.0 * iaPhase) * idleActWeight;
                    iaHeadYaw = actDir * 0.20 * iaSin2 * idleActWeight + 0.07 * twitch;
                    iaHeadRoll = -actDir * 0.14 * iaSin2 * idleActWeight;
                    iaBodyPitch = -0.10 * idleActWeight;
                    iaBodyYaw = actDir * 0.24 * iaSin2 * idleActWeight;
                    iaBodyRoll = -actDir * 0.14 * iaSin2 * idleActWeight + 0.05 * twitch;
                    iaRArmX = (-0.28 + 0.24 * actDir * iaSin3) * idleActWeight;
                    iaLArmX = (-0.28 - 0.24 * actDir * iaSin3) * idleActWeight;
                    iaRArmRoll = 0.22 * idleActWeight;
                    iaLArmRoll = 0.22 * idleActWeight;
                    iaRArmYaw = 0.14 * idleActWeight;
                    iaLArmYaw = 0.14 * idleActWeight;
                }
                case ANKLE_SHIFT_ROCK -> {
                    double rock = actDir * iaSin2 * idleActWeight;
                    iaHeadRoll = -0.16 * rock;
                    iaBodyRoll = 0.24 * rock;
                    iaBodyYaw = -0.18 * rock;
                    iaBodyPitch = 0.08 * Math.abs(rock);
                    iaBodyBobY = 0.016 * Math.abs(rock);
                    iaRArmX = -0.30 * Math.max(0.0, rock) + 0.20 * Math.max(0.0, -rock);
                    iaLArmX = -0.30 * Math.max(0.0, -rock) + 0.20 * Math.max(0.0, rock);
                    iaRArmRoll = 0.16 * Math.abs(rock);
                    iaLArmRoll = 0.16 * Math.abs(rock);
                    if (rock > 0.0) {
                        iaLeftLegTug = 0.36 * rock;
                    } else {
                        iaRightLegTug = 0.36 * (-rock);
                    }
                    iaLegSplayAdd = 0.07 * Math.abs(rock);
                }
            }
        }

        // Style-specific rhythmic sub-envelopes — ALL strictly zero when pulse == 0 (zero snap & side-independent!).
        double stylePulse = pulse * struggleVigor;
        double doublePump = pulse > 0.0
                ? (0.58 * s * Math.pow(Math.sin(Math.PI * 2.0 * phase), 2.0) + 0.48 * pulse) * struggleVigor
                : 0.0;
        double triplePump = pulse > 0.0
                ? (0.62 * s * Math.pow(Math.sin(Math.PI * 3.0 * phase), 2.0) + 0.42 * pulse) * struggleVigor
                : 0.0;
        double wrenchWave = pulse > 0.0 ? Math.sin(Math.PI * 2.0 * phase) * stylePulse : 0.0;
        double thrashWave = pulse > 0.0 ? Math.sin(Math.PI * 3.0 * phase) * stylePulse : 0.0;
        double climbWave = pulse > 0.0 ? Math.sin(Math.PI * 4.0 * phase) * stylePulse : 0.0;
        double ripTremor = pulse > 0.0 ? Math.sin(Math.PI * 5.0 * phase) * stylePulse : 0.0;

        // Per-style additive choreography deltas (all strictly 0.0 for KNEE_YANK or when pulse == 0).
        double stHeadPitch = 0.0;
        double stHeadYaw = 0.0;
        double stHeadRoll = 0.0;
        double stBodyPitch = 0.0;
        double stBodyYaw = 0.0;
        double stBodyRoll = 0.0;
        double stBodyBobY = 0.0;
        double stRArmX = 0.0;
        double stLArmX = 0.0;
        double stRArmRoll = 0.0;
        double stLArmRoll = 0.0;
        double stRArmYaw = 0.0;
        double stLArmYaw = 0.0;
        double stLegLiftScale = 1.0;
        double stLegSplayAdd = 0.0;
        double stCamPitch = 0.0;
        double stCamRoll = 0.0;

        switch (safeStyle) {
            case KNEE_YANK -> {
                // Classic baseline alternating vertical knee-yank: zero extra delta preserves exact reference behavior.
            }
            case BOTH_ARMS_HEAVE -> {
                // Synchronous two-handed surface push-off / back-arched chest heave (distinct symmetrical silhouette).
                stHeadPitch = -0.22 * stylePulse + 0.06 * recoil;
                stHeadYaw = -sign * 0.14 * stylePulse;
                stBodyPitch = -0.28 * stylePulse + 0.07 * recoil;
                stBodyYaw = -sign * 0.24 * stylePulse;
                stBodyRoll = sign * 0.14 * stylePulse;
                stBodyBobY = 0.052 * stylePulse;
                // Synchronize both arms in a wide downward-outward power heave; asymmetric lead/trail
                // cancellation is applied regime-aware in each stage branch so deep/web stages stay symmetric too.
                stRArmX = -0.44 * stylePulse;
                stLArmX = -0.44 * stylePulse;
                stRArmRoll = 0.20 * stylePulse;
                stLArmRoll = 0.20 * stylePulse;
                stRArmYaw = 0.12 * stylePulse;
                stLArmYaw = 0.12 * stylePulse;
                stLegLiftScale = 1.08;
                stLegSplayAdd = 0.07 * stylePulse;
                stCamPitch = -0.28 * stylePulse;
                stCamRoll = sign * 0.42 * stylePulse;
            }
            case TORSO_WRENCH -> {
                // Corkscrew double-twist hip & shoulder wrench trying to unscrew stuck legs/boots.
                stHeadYaw = sign * (0.28 * wrenchWave - 0.12 * stylePulse);
                stHeadRoll = -sign * 0.16 * wrenchWave;
                stBodyPitch = 0.06 * stylePulse;
                stBodyYaw = sign * (0.48 * wrenchWave + 0.14 * stylePulse);
                stBodyRoll = -sign * (0.22 * wrenchWave + 0.08 * stylePulse);
                stBodyBobY = 0.018 * Math.abs(wrenchWave);
                stRArmX = -0.34 * sign * wrenchWave;
                stLArmX = 0.34 * sign * wrenchWave;
                stRArmRoll = 0.18 * stylePulse;
                stLArmRoll = 0.18 * stylePulse;
                stRArmYaw = 0.16 * stylePulse;
                stLArmYaw = 0.16 * stylePulse;
                stLegLiftScale = 0.96;
                stLegSplayAdd = 0.09 * stylePulse;
                stCamRoll = -sign * 0.65 * wrenchWave;
            }
            case DOUBLE_JERK -> {
                // Frantic staccato 1-2 double-pump yank: sharp tug -> micro-slip -> harder second yank!
                double jerkDelta = doublePump - stylePulse;
                stHeadPitch = -0.20 * jerkDelta - 0.10 * stylePulse;
                stHeadRoll = -sign * 0.10 * jerkDelta;
                stBodyPitch = -0.24 * jerkDelta - 0.08 * stylePulse;
                stBodyYaw = sign * 0.22 * jerkDelta;
                stBodyRoll = -sign * 0.16 * jerkDelta;
                stBodyBobY = 0.048 * jerkDelta + 0.025 * stylePulse;
                stRArmX = (sign > 0 ? 0.34 : -0.46) * jerkDelta - 0.18 * stylePulse;
                stLArmX = (sign < 0 ? 0.34 : -0.46) * jerkDelta - 0.18 * stylePulse;
                stRArmRoll = 0.14 * doublePump;
                stLArmRoll = 0.14 * doublePump;
                stLegLiftScale = 1.0 + 0.24 * (doublePump / Math.max(stylePulse, 1.0e-4) - 0.6);
                stCamPitch = 0.24 * Math.sin(Math.PI * 4.0 * phase) * stylePulse;
                stCamRoll = -sign * 0.35 * jerkDelta;
            }
            case SURFACE_CLAW -> {
                // Aggressive forward-pitched alternating surface clawing & digging escape crawl!
                stHeadPitch = 0.14 * stylePulse;
                stHeadYaw = sign * 0.16 * stylePulse;
                stBodyPitch = 0.36 * stylePulse;
                stBodyYaw = sign * 0.26 * stylePulse;
                stBodyRoll = -sign * 0.12 * stylePulse;
                stBodyBobY = -0.015 * stylePulse;
                // Lead arm lunges forward to claw the surface; trailing arm rakes back forcefully!
                stRArmX = (sign > 0 ? -0.78 : 0.46) * stylePulse;
                stLArmX = (sign < 0 ? -0.78 : 0.46) * stylePulse;
                stRArmRoll = 0.10 * stylePulse;
                stLArmRoll = 0.10 * stylePulse;
                stRArmYaw = 0.10 * stylePulse;
                stLArmYaw = 0.10 * stylePulse;
                stLegLiftScale = 0.92;
                stCamPitch = 0.22 * stylePulse;
                stCamRoll = -sign * 0.24 * stylePulse;
            }
            case HEEL_DRAG_PULL -> {
                // Deep backward-leaning counterweight pull-out staring down at the stuck foot!
                stHeadPitch = 0.32 * stylePulse;
                stHeadRoll = -sign * 0.08 * stylePulse;
                stBodyPitch = -0.42 * stylePulse;
                stBodyYaw = -sign * 0.14 * stylePulse;
                stBodyRoll = -sign * 0.10 * stylePulse;
                stBodyBobY = 0.032 * stylePulse;
                // Both arms fling forward & upward as counterweight while leaning back!
                stRArmX = -0.64 * stylePulse + (sign > 0 ? -0.18 : 0.12) * stylePulse;
                stLArmX = -0.64 * stylePulse + (sign < 0 ? -0.18 : 0.12) * stylePulse;
                stRArmRoll = 0.16 * stylePulse;
                stLArmRoll = 0.16 * stylePulse;
                stLegLiftScale = 1.16;
                stLegSplayAdd = 0.05 * stylePulse;
                stCamPitch = -0.30 * stylePulse;
            }
            case LATERAL_PRY -> {
                // Dramatic sideways leverage pry: deep roll tilt, low prying outer arm, high balance arm!
                stHeadYaw = -sign * 0.20 * stylePulse;
                stHeadRoll = -sign * 0.24 * stylePulse;
                stBodyPitch = 0.08 * stylePulse;
                stBodyYaw = -sign * 0.22 * stylePulse;
                stBodyRoll = -sign * 0.34 * stylePulse;
                stBodyBobY = 0.022 * stylePulse;
                // Lifting side arm flies high/out to counterbalance; planted side arm presses down/out to pry!
                stRArmX = (sign > 0 ? -0.78 : 0.28) * stylePulse;
                stLArmX = (sign < 0 ? -0.78 : 0.28) * stylePulse;
                stRArmRoll = (sign > 0 ? 0.26 : 0.12) * stylePulse;
                stLArmRoll = (sign < 0 ? 0.26 : 0.12) * stylePulse;
                stLegLiftScale = 1.12;
                stLegSplayAdd = 0.14 * stylePulse;
                stCamRoll = -sign * 0.58 * stylePulse;
            }
            case FRANTIC_THRASH -> {
                // Panic high-frequency multi-beat splash & thrash!
                stHeadPitch = -0.26 * stylePulse + 0.08 * thrashWave;
                stHeadYaw = sign * 0.28 * thrashWave;
                stHeadRoll = -sign * 0.18 * thrashWave;
                stBodyPitch = -0.14 * stylePulse + 0.08 * thrashWave;
                stBodyYaw = sign * 0.34 * thrashWave;
                stBodyRoll = -sign * 0.24 * thrashWave;
                stBodyBobY = 0.036 * stylePulse + 0.024 * Math.abs(thrashWave);
                stRArmX = -0.42 * stylePulse + 0.58 * sign * thrashWave;
                stLArmX = -0.42 * stylePulse - 0.58 * sign * thrashWave;
                stRArmRoll = 0.20 * stylePulse;
                stLArmRoll = 0.20 * stylePulse;
                stLegLiftScale = 1.05;
                stCamPitch = -0.20 * stylePulse + 0.18 * thrashWave;
                stCamRoll = -sign * 0.48 * thrashWave;
            }
            case EXHAUSTED_SLUMP_PULL -> {
                // Heavy drooping fatigued pull: bowed head, slumped shoulders, sluggish half-lift & heavy recovery sag.
                stHeadPitch = 0.28 * stylePulse + 0.18 * Math.max(0.0, recoil);
                stHeadRoll = -sign * 0.12 * stylePulse;
                stBodyPitch = 0.26 * stylePulse + 0.14 * Math.max(0.0, recoil);
                stBodyYaw = -sign * 0.12 * stylePulse;
                stBodyRoll = -sign * 0.08 * stylePulse;
                stBodyBobY = -0.028 * stylePulse - 0.022 * Math.max(0.0, recoil);
                stRArmX = 0.32 * stylePulse;
                stLArmX = 0.32 * stylePulse;
                stRArmRoll = -0.06 * stylePulse;
                stLArmRoll = -0.06 * stylePulse;
                stLegLiftScale = 0.72;
                stCamPitch = 0.22 * stylePulse + 0.14 * Math.max(0.0, recoil);
            }
            case SILK_RIP_SHRED -> {
                // Explosive outward chest-expansion rip & high-frequency shudder against tight restraints!
                stHeadPitch = -0.18 * stylePulse + 0.06 * ripTremor;
                stHeadYaw = sign * 0.14 * ripTremor;
                stHeadRoll = -sign * 0.10 * ripTremor;
                stBodyPitch = -0.24 * stylePulse + 0.06 * ripTremor;
                stBodyYaw = sign * 0.22 * ripTremor;
                stBodyRoll = -sign * 0.14 * ripTremor;
                stBodyBobY = 0.032 * stylePulse + 0.015 * Math.abs(ripTremor);
                stRArmX = -0.28 * stylePulse + 0.22 * sign * ripTremor;
                stLArmX = -0.28 * stylePulse - 0.22 * sign * ripTremor;
                stRArmRoll = 0.28 * stylePulse;
                stLArmRoll = 0.28 * stylePulse;
                stRArmYaw = 0.18 * stylePulse;
                stLArmYaw = 0.18 * stylePulse;
                stLegLiftScale = 0.94;
                stCamPitch = 0.16 * ripTremor;
                stCamRoll = -sign * 0.36 * ripTremor;
            }
            case BREASTSTROKE_SWEEP -> {
                // Synchronous breaststroke: forward reach on beat 1 (wrenchWave > 0), wide outward sweep on beat 2 (< 0).
                stHeadPitch = 0.14 * wrenchWave - 0.18 * stylePulse;
                stHeadYaw = -sign * 0.12 * stylePulse;
                stBodyPitch = 0.28 * wrenchWave - 0.14 * stylePulse;
                stBodyYaw = -sign * 0.20 * stylePulse;
                stBodyRoll = sign * 0.10 * stylePulse;
                stBodyBobY = 0.044 * stylePulse - 0.022 * wrenchWave;
                stRArmX = -0.66 * stylePulse - 0.44 * wrenchWave;
                stLArmX = -0.66 * stylePulse - 0.44 * wrenchWave;
                double sweepSpread = (0.34 - 0.14 * Math.sin(Math.PI * 2.0 * phase)) * stylePulse;
                stRArmRoll = sweepSpread;
                stLArmRoll = sweepSpread;
                stRArmYaw = 0.24 * stylePulse;
                stLArmYaw = 0.24 * stylePulse;
                stLegLiftScale = 1.04;
                stLegSplayAdd = 0.10 * stylePulse;
                stCamPitch = 0.20 * wrenchWave - 0.18 * stylePulse;
                stCamRoll = sign * 0.28 * stylePulse;
            }
            case CROSS_REACH_LUNGE -> {
                // Aggressive diagonal forward-twisting reach for solid ground with opposite back-counterbalance arm.
                stHeadPitch = -0.14 * stylePulse;
                stHeadYaw = sign * 0.34 * stylePulse;
                stHeadRoll = -sign * 0.18 * stylePulse;
                stBodyPitch = 0.34 * stylePulse;
                stBodyYaw = sign * 0.44 * stylePulse;
                stBodyRoll = -sign * 0.22 * stylePulse;
                stBodyBobY = -0.012 * stylePulse;
                stRArmX = (sign > 0 ? -0.94 : 0.54) * stylePulse;
                stLArmX = (sign < 0 ? -0.94 : 0.54) * stylePulse;
                stRArmRoll = (sign > 0 ? 0.16 : 0.28) * stylePulse;
                stLArmRoll = (sign < 0 ? 0.16 : 0.28) * stylePulse;
                stRArmYaw = (sign > 0 ? 0.22 : 0.10) * stylePulse;
                stLArmYaw = (sign < 0 ? 0.22 : 0.10) * stylePulse;
                stLegLiftScale = 0.96;
                stLegSplayAdd = 0.08 * stylePulse;
                stCamPitch = 0.18 * stylePulse;
                stCamRoll = -sign * 0.42 * stylePulse;
            }
            case HIGH_FLAIL_REACH -> {
                // Skyward two-armed flailing reach & upward gaze grabbing for rim, air, or rescue rope.
                stHeadPitch = -0.44 * stylePulse;
                stHeadYaw = sign * 0.20 * thrashWave;
                stHeadRoll = -sign * 0.14 * thrashWave;
                stBodyPitch = -0.20 * stylePulse;
                stBodyYaw = sign * 0.22 * thrashWave;
                stBodyRoll = -sign * 0.14 * thrashWave;
                stBodyBobY = 0.048 * stylePulse + 0.014 * Math.abs(thrashWave);
                stRArmX = -0.88 * stylePulse + 0.34 * sign * thrashWave;
                stLArmX = -0.88 * stylePulse - 0.34 * sign * thrashWave;
                stRArmRoll = 0.22 * stylePulse;
                stLArmRoll = 0.22 * stylePulse;
                stRArmYaw = 0.14 * stylePulse;
                stLArmYaw = 0.14 * stylePulse;
                stLegLiftScale = 1.02;
                stCamPitch = -0.34 * stylePulse + 0.12 * thrashWave;
                stCamRoll = -sign * 0.32 * thrashWave;
            }
            case CROUCH_SPRING_SURGE -> {
                // Two-phase spring: coiled downward crouch dip (wrenchWave > 0) -> explosive upward launch (wrenchWave < 0).
                double dip = wrenchWave;
                stHeadPitch = 0.26 * dip - 0.14 * stylePulse;
                stHeadRoll = -sign * 0.10 * dip;
                stBodyPitch = 0.38 * dip - 0.12 * stylePulse;
                stBodyYaw = -sign * 0.18 * dip;
                stBodyRoll = sign * 0.12 * dip;
                stBodyBobY = -0.058 * dip + 0.030 * stylePulse;
                stRArmX = 0.46 * dip - 0.32 * stylePulse;
                stLArmX = 0.46 * dip - 0.32 * stylePulse;
                stRArmRoll = (0.18 - 0.08 * Math.sin(Math.PI * 2.0 * phase)) * stylePulse;
                stLArmRoll = (0.18 - 0.08 * Math.sin(Math.PI * 2.0 * phase)) * stylePulse;
                stLegLiftScale = 1.0 - 0.32 * Math.sin(Math.PI * 2.0 * phase);
                stLegSplayAdd = 0.10 * stylePulse;
                stCamPitch = 0.30 * dip - 0.14 * stylePulse;
                stCamRoll = sign * 0.26 * dip;
            }
            case BACK_ARCH_THRUST -> {
                // Dramatic head-back, chest-out reverse arch flinging both arms outward-back as core leverage.
                stHeadPitch = -0.46 * stylePulse;
                stHeadYaw = -sign * 0.14 * stylePulse;
                stHeadRoll = sign * 0.14 * stylePulse;
                stBodyPitch = -0.44 * stylePulse;
                stBodyYaw = -sign * 0.20 * stylePulse;
                stBodyRoll = sign * 0.12 * stylePulse;
                stBodyBobY = 0.044 * stylePulse;
                stRArmX = 0.30 * stylePulse;
                stLArmX = 0.30 * stylePulse;
                stRArmRoll = 0.30 * stylePulse;
                stLArmRoll = 0.30 * stylePulse;
                stRArmYaw = 0.24 * stylePulse;
                stLArmYaw = 0.24 * stylePulse;
                stLegLiftScale = 1.18;
                stLegSplayAdd = 0.08 * stylePulse;
                stCamPitch = -0.36 * stylePulse;
                stCamRoll = sign * 0.34 * stylePulse;
            }
            case TRIPLE_STUTTER_TUG -> {
                // Urgent 3-beat rapid staccato stutter-yank against stubborn suction.
                double tripleDelta = triplePump - stylePulse;
                stHeadPitch = -0.18 * tripleDelta - 0.08 * stylePulse;
                stHeadYaw = sign * 0.22 * tripleDelta;
                stHeadRoll = -sign * 0.14 * tripleDelta;
                stBodyPitch = -0.22 * tripleDelta - 0.06 * stylePulse;
                stBodyYaw = sign * (0.28 * tripleDelta + 0.14 * stylePulse);
                stBodyRoll = -sign * (0.18 * tripleDelta + 0.06 * stylePulse);
                stBodyBobY = 0.052 * tripleDelta + 0.020 * stylePulse;
                stRArmX = (sign > 0 ? 0.36 : -0.44) * tripleDelta - 0.12 * stylePulse;
                stLArmX = (sign < 0 ? 0.36 : -0.44) * tripleDelta - 0.12 * stylePulse;
                stRArmRoll = 0.16 * triplePump;
                stLArmRoll = 0.16 * triplePump;
                stLegLiftScale = 1.0 + 0.28 * (triplePump / Math.max(stylePulse, 1.0e-4) - 0.55);
                stCamPitch = 0.26 * Math.sin(Math.PI * 6.0 * phase) * stylePulse;
                stCamRoll = -sign * 0.40 * tripleDelta;
            }
            case SHOULDER_SHOVE_ROLL -> {
                // Heavy low-shoulder ramming heave leaning INTO the pulling side while opposite arm swings high-wide.
                stHeadPitch = 0.18 * stylePulse;
                stHeadYaw = -sign * 0.28 * stylePulse;
                stHeadRoll = sign * 0.24 * stylePulse;
                stBodyPitch = 0.24 * stylePulse;
                stBodyYaw = -sign * 0.40 * stylePulse;
                stBodyRoll = sign * 0.36 * stylePulse;
                stBodyBobY = -0.018 * stylePulse;
                stRArmX = (sign > 0 ? 0.28 : -0.66) * stylePulse;
                stLArmX = (sign < 0 ? 0.28 : -0.66) * stylePulse;
                stRArmRoll = (sign > 0 ? 0.06 : 0.28) * stylePulse;
                stLArmRoll = (sign < 0 ? 0.06 : 0.28) * stylePulse;
                stRArmYaw = (sign > 0 ? 0.08 : 0.20) * stylePulse;
                stLArmYaw = (sign < 0 ? 0.08 : 0.20) * stylePulse;
                stLegLiftScale = 1.08;
                stLegSplayAdd = 0.12 * stylePulse;
                stCamPitch = 0.16 * stylePulse;
                stCamRoll = sign * 0.56 * stylePulse;
            }
            case DESPERATE_CLIMB_SCRAMBLE -> {
                // Rapid 4-beat hand-over-hand climbing scramble pairing alternating high reaches with high knee drive.
                stHeadPitch = -0.24 * stylePulse + 0.10 * climbWave;
                stHeadYaw = sign * 0.26 * climbWave;
                stHeadRoll = -sign * 0.16 * climbWave;
                stBodyPitch = 0.20 * stylePulse + 0.06 * climbWave;
                stBodyYaw = sign * 0.32 * climbWave;
                stBodyRoll = -sign * 0.18 * climbWave;
                stBodyBobY = 0.032 * stylePulse + 0.022 * Math.abs(climbWave);
                stRArmX = -0.60 * stylePulse + 0.52 * sign * climbWave;
                stLArmX = -0.60 * stylePulse - 0.52 * sign * climbWave;
                stRArmRoll = 0.18 * stylePulse;
                stLArmRoll = 0.18 * stylePulse;
                stRArmYaw = 0.14 * stylePulse;
                stLArmYaw = 0.14 * stylePulse;
                stLegLiftScale = 1.24;
                stCamPitch = -0.14 * stylePulse + 0.20 * climbWave;
                stCamRoll = -sign * 0.44 * climbWave;
            }
        }
        stLegLiftScale = CompatMath.clamp(stLegLiftScale, 0.55, 1.35);
        double armSyncWeight = switch (safeStyle) {
            case BOTH_ARMS_HEAVE, BREASTSTROKE_SWEEP -> 0.88 * pulse;
            case HIGH_FLAIL_REACH, CROUCH_SPRING_SURGE, BACK_ARCH_THRUST -> 0.72 * pulse;
            default -> 0.0;
        };

        // Organic alternating tentative upward leg-tug while trapped idle; yields smoothly to active struggle,
        // active leg-driven idle vignettes, directional sticky-trudge walking, and rescue dangling so one foot always stays planted.
        double idleLegWave = Math.sin(t * 0.105);
        double idleLegActMask = (iaRightLegTug > 0.0 || iaLeftLegTug > 0.0) ? (1.0 - idleActWeight) : 1.0;
        double idleLegSuppress = (1.0 - Math.min(1.0, pulse * 2.5))
                * (1.0 - Math.min(1.0, moveMag * 2.0))
                * (1.0 - Math.min(1.0, rescue * 2.0))
                * idleLegActMask;
        double idleRightTug = Math.pow(Math.max(0.0, idleLegWave), 1.6) * idleLegSuppress;
        double idleLeftTug = Math.pow(Math.max(0.0, -idleLegWave), 1.6) * idleLegSuppress;

        // Signature "sticky trudge" gait for all 8 movement directions (W/S/A/D + diagonals):
        // slower, heavy asymmetric suction-strain steps that yield smoothly to F/Space struggle and rescue,
        // and stay strictly independent of stale struggleSide at pulse == 0.
        double trudgeSuppress = (1.0 - Math.min(1.0, pulse * 2.2)) * (1.0 - Math.min(1.0, rescue * 2.0));
        double trudgeEffort = moveMag * trudgeSuppress;
        double trudgeScale = 1.0 + 0.24 * sprint - 0.18 * crouch;
        double gaitPhase = Double.isFinite(ctx.gaitPhase())
                ? (Math.abs(ctx.gaitPhase()) > 1.0e7 ? Math.IEEEremainder(ctx.gaitPhase(), 1.0e5) : ctx.gaitPhase())
                : (t * 0.28 * (0.80 + 0.20 * s));
        double trudgeWave = Math.sin(gaitPhase);
        // Strafe biases step lift toward the leading outer leg while remaining strictly single-foot alternating.
        double rightStepBias = 1.0 + 0.20 * strafeRight - 0.14 * strafeLeft;
        double leftStepBias = 1.0 + 0.20 * strafeLeft - 0.14 * strafeRight;
        double trudgeRightStep = Math.pow(Math.max(0.0, trudgeWave), 1.35) * trudgeEffort * rightStepBias;
        double trudgeLeftStep = Math.pow(Math.max(0.0, -trudgeWave), 1.35) * trudgeEffort * leftStepBias;
        double trudgeDir = trudgeRightStep - trudgeLeftStep;
        double trudgeHeave = trudgeRightStep + trudgeLeftStep;
        double diagCross = normFwd * normStrafe;
        double peelSnap = (safeFeel == MaterialFeel.BOARD || safeFeel == MaterialFeel.VISCOUS)
                ? Math.pow(Math.abs(trudgeWave), 3.0) * trudgeEffort * trudgeScale
                : 0.0;
        double wadingSweep = (safeFeel == MaterialFeel.MUD || safeFeel == MaterialFeel.LIQUID)
                ? 0.18 * trudgeDir * trudgeScale
                : 0.0;
        double rescueSwing = Math.sin(t * 0.22) * 0.14 * rescue;
        double rescueGripWave = Math.sin(t * 0.26) * 0.10 * rescue;
        double jumpBounce = Math.sin(t * 0.85) * 0.012 * jumpStrain;
        // Damp vertical breathing/buoyancy oscillation during braced crouch and upward rescue so YSM allBodyPosY stays calibrated across all ageTicks.
        double bobOscDamp = (1.0 - 0.88 * crouch) * (1.0 - 0.50 * rescue);

        double shoulderPullScale;
        double torsoHeaveScale;
        double armSweepScale;
        double buoyantBob = 0.0;
        double buoyantTread = 0.0;
        double silkTwitch = 0.0;
        switch (safeFeel) {
            case BOARD -> {
                shoulderPullScale = 1.24;
                torsoHeaveScale = 1.12;
                armSweepScale = 1.08;
            }
            case VISCOUS -> {
                shoulderPullScale = 1.30;
                torsoHeaveScale = 1.18;
                armSweepScale = 1.14;
            }
            case MUD -> {
                shoulderPullScale = 1.14;
                torsoHeaveScale = 1.15;
                armSweepScale = 1.05;
            }
            case WEB -> {
                shoulderPullScale = 0.92;
                torsoHeaveScale = 0.96;
                armSweepScale = 0.92;
                silkTwitch = Math.sin(Math.PI * 4.0 * phase) * pulse;
            }
            case LIQUID -> {
                shoulderPullScale = 0.88;
                torsoHeaveScale = 0.94;
                armSweepScale = 1.10;
                buoyantBob = 0.022 * Math.sin(t * 0.16) + 0.009 * Math.sin(t * 0.31 + 0.8);
                buoyantTread = Math.sin(t * 0.24) + 0.25 * Math.sin(t * 0.48 + 0.5);
            }
            default -> {
                shoulderPullScale = 1.0;
                torsoHeaveScale = 1.0;
                armSweepScale = 1.0;
            }
        }

        double headPitch, headYaw, headRoll;
        double bodyPitch, bodyYaw, bodyRoll, bodyBobY;
        double rArmX, rArmY, rArmZ;
        double lArmX, lArmY, lArmZ;
        double rLegX, rLegZ, lLegX, lLegZ;
        double rLegLift, lLegLift;
        double camPitch, camRoll;

        switch (stage) {
            case STICKY_BOARD -> {
                // Braced stance on rigid adhesive: 8-directional sticky-trudge (forward lunge, backward pull-back,
                // sideways wrench, diagonal twist), living idle vignettes, sprint-heave, coiled jump-strain,
                // low crouch brace, rescue dangle, hurt flinch, and 18 explosive choreographed pulls on struggle.
                headPitch = 0.18 + 0.085 * breathe + 0.08 * fatigue + idleFootCheckPitch + 0.45 * idleSigh + iaHeadPitch
                        + 0.08 * fwd + 0.18 * back - 0.11 * trudgeHeave * trudgeScale
                        - 0.16 * jumpStrain + 0.10 * crouch - 0.34 * rescue - 0.24 * flinch
                        - 0.28 * struggleVigor * pulse + 0.07 * recoil + stHeadPitch;
                headYaw = 0.11 * sway + idleGlanceYaw + iaHeadYaw + 0.12 * trudgeDir * trudgeScale
                        + 0.18 * normStrafe + 0.10 * diagCross - 0.10 * swingDiff
                        + sign * 0.19 * struggleVigor * pulse + 0.05 * silkTwitch + stHeadYaw;
                headRoll = 0.075 * sway + iaHeadRoll - 0.085 * shoulderPullScale * trudgeDir * trudgeScale
                        - 0.16 * normStrafe + 0.18 * flinch + 0.07 * flinchShiver
                        - sign * 0.15 * shoulderPullScale * struggleVigor * pulse + sign * 0.045 * recoil + stHeadRoll;

                bodyPitch = -0.05 + 0.085 * breathe + 0.55 * idleSigh + iaBodyPitch + 0.34 * fwd + 0.12 * sprint * fwd
                        - 0.32 * back - 0.10 * trudgeHeave * trudgeScale - 0.05 * peelSnap
                        - 0.18 * jumpStrain * (1.0 - 0.45 * crouch) + 0.26 * crouch
                        + 0.08 * lookPitch + 0.06 * fatigue - 0.18 * flinch
                        - 0.32 * torsoHeaveScale * struggleVigor * pulse + 0.07 * recoil + stBodyPitch;
                bodyPitch = lerp(bodyPitch, -0.16, 0.72 * rescue);
                bodyYaw = 0.15 * sway + 0.30 * idleGlanceYaw + iaBodyYaw + 0.24 * torsoHeaveScale * trudgeDir * trudgeScale
                        + 0.26 * normStrafe + 0.16 * diagCross - 0.22 * swingDiff
                        + sign * 0.36 * torsoHeaveScale * struggleVigor * pulse + 0.07 * silkTwitch + stBodyYaw;
                bodyRoll = 0.13 * sway + iaBodyRoll - 0.19 * shoulderPullScale * trudgeDir * trudgeScale
                        - 0.28 * normStrafe - 0.06 * peelSnap * (trudgeDir >= 0 ? 1.0 : -1.0) + 0.14 * flinch + 0.06 * flinchShiver
                        - sign * 0.26 * shoulderPullScale * struggleVigor * pulse + sign * 0.06 * recoil + stBodyRoll;
                bodyBobY = (0.026 * breathe + buoyantBob) * bobOscDamp + 0.18 * idleSigh + iaBodyBobY
                        + 0.036 * trudgeHeave * trudgeScale + 0.014 * peelSnap
                        + 0.044 * jumpStrain + jumpBounce - 0.037 * crouch * (1.0 - rescue) + 0.055 * rescue
                        + 0.068 * struggleVigor * pulse + 0.016 * followThrough + stBodyBobY;

                double armCounterLead = 0.62 * armSweepScale * struggleVigor * pulse;
                double armCounterOpp = -0.88 * armSweepScale * struggleVigor * pulse;
                if (armSyncWeight > 0.0) {
                    double avgCounter = 0.5 * (armCounterLead + armCounterOpp);
                    armCounterLead = lerp(armCounterLead, avgCounter, armSyncWeight);
                    armCounterOpp = lerp(armCounterOpp, avgCounter, armSyncWeight);
                }
                double rArmTrudge = (0.34 * trudgeRightStep - 0.46 * trudgeLeftStep) * armSweepScale * trudgeScale;
                double lArmTrudge = (0.34 * trudgeLeftStep - 0.46 * trudgeRightStep) * armSweepScale * trudgeScale;
                double rArmAction = -0.24 * fwd - 0.38 * back - 0.26 * strafeRight + 0.14 * strafeLeft - 0.12 * diagCross
                        - 0.44 * jumpStrain + 0.16 * crouch + 0.08 * lookPitch - 0.28 * flinch
                        - 0.16 * swingLeft + 0.04 * jumpTremor;
                double lArmAction = -0.24 * fwd - 0.38 * back - 0.26 * strafeLeft + 0.14 * strafeRight + 0.12 * diagCross
                        - 0.44 * jumpStrain + 0.16 * crouch + 0.08 * lookPitch - 0.24 * flinch
                        - 0.16 * swingRight - 0.04 * jumpTremor;

                double rawRArmX = -0.26 + rArmAction + 0.14 * breathe + 0.18 * sway + 0.06 * fatigue + 0.35 * idleSigh + iaRArmX
                        + rArmTrudge + (sign > 0 ? armCounterLead : armCounterOpp) + 0.07 * silkTwitch + stRArmX;
                double rawLArmX = -0.26 + lArmAction + 0.14 * breathe - 0.18 * sway + 0.06 * fatigue + 0.35 * idleSigh + iaLArmX
                        + lArmTrudge + (sign < 0 ? armCounterLead : armCounterOpp) - 0.07 * silkTwitch + stLArmX;
                rArmX = CompatMath.clamp(lerp(rawRArmX, -2.58 + rescueGripWave, 0.82 * rescue), -2.95, 0.85);
                lArmX = CompatMath.clamp(lerp(rawLArmX, -2.58 - rescueGripWave, 0.82 * rescue), -2.95, 0.85);

                double rRollMag = CompatMath.clamp(0.34 + 0.08 * Math.abs(breathe) + 0.14 * trudgeHeave * trudgeScale + iaRArmRoll
                        + 0.18 * strafeRight + 0.12 * back + 0.12 * jumpStrain + 0.10 * crouch + 0.14 * flinch + 0.12 * swingLeft
                        + (sign > 0 ? 0.25 : 0.19) * shoulderPullScale * pulse + stRArmRoll, 0.24, 0.78);
                double lRollMag = CompatMath.clamp(0.34 + 0.08 * Math.abs(breathe) + 0.14 * trudgeHeave * trudgeScale + iaLArmRoll
                        + 0.18 * strafeLeft + 0.12 * back + 0.12 * jumpStrain + 0.10 * crouch + 0.14 * flinch + 0.12 * swingRight
                        + (sign < 0 ? 0.25 : 0.19) * shoulderPullScale * pulse + stLArmRoll, 0.24, 0.78);
                double rYawMag = CompatMath.clamp(0.22 + 0.08 * trudgeHeave + iaRArmYaw + 0.10 * strafeRight + 0.06 * jumpStrain + 0.13 * pulse + stRArmYaw, 0.18, 0.58);
                double lYawMag = CompatMath.clamp(0.22 + 0.08 * trudgeHeave + iaLArmYaw + 0.10 * strafeLeft + 0.06 * jumpStrain + 0.13 * pulse + stLArmYaw, 0.18, 0.58);
                rArmZ = outwardArmRoll(rArmX, rRollMag, true);
                lArmZ = outwardArmRoll(lArmX, lRollMag, false);
                rArmY = outwardArmYaw(rArmX, rYawMag, true);
                lArmY = outwardArmYaw(lArmX, lYawMag, false);

                double jumpLegBoost = 1.0 + 0.18 * jumpStrain;
                double rIdleOrTrudge = Math.max(Math.max(0.36 * idleRightTug, iaRightLegTug), 0.62 * trudgeRightStep * trudgeScale) * jumpLegBoost;
                double lIdleOrTrudge = Math.max(Math.max(0.36 * idleLeftTug, iaLeftLegTug), 0.62 * trudgeLeftStep * trudgeScale) * jumpLegBoost;
                double rescueLegKeep = 1.0 - 0.85 * rescue;
                double rDrive = (sign > 0 ? 1.00 * pulse * stLegLiftScale : 0.0) + rIdleOrTrudge;
                double lDrive = (sign < 0 ? 1.00 * pulse * stLegLiftScale : 0.0) + lIdleOrTrudge;
                double netLift = rDrive - lDrive;
                rLegLift = CompatMath.clamp(Math.max(0.0, netLift) * rescueLegKeep, 0.0, 1.0);
                lLegLift = CompatMath.clamp(Math.max(0.0, -netLift) * rescueLegKeep, 0.0, 1.0);
                double leanBrace = 0.08 * fwd - 0.08 * back;
                rLegX = CompatMath.clamp(-0.38 * rLegLift + 0.16 * rescue + rescueSwing
                        + (sign > 0 ? (0.03 * recoil + leanBrace * (1.0 - pulse)) : (0.12 * pulse + leanBrace)),
                        -0.52, 0.35);
                lLegX = CompatMath.clamp(-0.38 * lLegLift + 0.16 * rescue - rescueSwing
                        + (sign < 0 ? (0.03 * recoil + leanBrace * (1.0 - pulse)) : (0.12 * pulse + leanBrace)),
                        -0.52, 0.35);
                rLegZ = 0.075 + 0.025 * moveMag + 0.12 * strafeRight + 0.06 * crouch + 0.15 * rLegLift + 0.02 * pulse + iaLegSplayAdd + stLegSplayAdd;
                lLegZ = -(0.075 + 0.025 * moveMag + 0.12 * strafeLeft + 0.06 * crouch + 0.15 * lLegLift + 0.02 * pulse + iaLegSplayAdd + stLegSplayAdd);

                camPitch = 0.34 * Math.sin(Math.PI * 2.0 * phase) * pulse + 0.07 * recoil + 0.03 * breathe
                        + 0.18 * trudgeHeave * trudgeScale - 0.16 * jumpStrain - 0.22 * rescue - 0.32 * flinch + stCamPitch;
                camRoll = -sign * 0.92 * shoulderPullScale * pulse + sign * 0.17 * recoil + 0.10 * sway
                        - 0.30 * shoulderPullScale * trudgeDir * trudgeScale - 0.26 * normStrafe + 0.36 * flinch + stCamRoll;
            }
            case WEB -> {
                // Dense silk: forearms bound inward across the chest with 8-directional taut resistance, crouch hunkering,
                // jump-strain, upward rescue pull, hurt flinch, and sharp silk-tug struggles.
                double depthLift = CompatMath.clamp(d * 0.36, 0.0, 0.42);
                double webTwitch = Math.sin(Math.PI * 4.0 * phase) * pulse;
                double webWalkStrain = Math.sin(t * 0.90) * 0.06 * trudgeEffort * trudgeScale;
                double airDeep = smoothstep(0.50, 1.35, d);

                headPitch = 0.05 - 0.12 * depthLift + 0.075 * breathe + 0.40 * idleSigh + 0.80 * iaHeadPitch
                        + 0.06 * fwd + 0.14 * back - 0.08 * trudgeHeave
                        - 0.14 * jumpStrain + 0.08 * crouch - 0.30 * rescue - 0.22 * flinch
                        + 0.07 * fatigue * (1.0 - 0.65 * distress)
                        - 0.16 * distress * airDeep
                        + 0.10 * webTwitch + 0.06 * recoil + 0.75 * stHeadPitch;
                headYaw = 0.08 * tremor + 0.08 * sway + 0.80 * idleGlanceYaw + 0.85 * iaHeadYaw + webIdleShudder
                        + 0.13 * trudgeDir * trudgeScale + 0.16 * normStrafe + 0.08 * diagCross
                        - 0.09 * swingDiff + webWalkStrain + sign * 0.22 * struggleVigor * pulse + 0.09 * webTwitch + 0.12 * panicTremor * airDeep
                        + 0.78 * stHeadYaw;
                headRoll = 0.055 * tremor + 0.055 * sway + 0.80 * iaHeadRoll + 0.70 * webIdleShudder
                        - 0.08 * shoulderPullScale * trudgeDir * trudgeScale - 0.14 * normStrafe
                        + 0.16 * flinch + 0.06 * flinchShiver
                        - sign * 0.15 * shoulderPullScale * struggleVigor * pulse + sign * 0.045 * recoil + 0.75 * stHeadRoll;

                bodyPitch = 0.06 + 0.075 * breathe + 0.45 * idleSigh + 0.75 * iaBodyPitch
                        + 0.22 * fwd + 0.08 * sprint * fwd - 0.20 * back - 0.07 * trudgeHeave
                        - 0.14 * jumpStrain + 0.22 * crouch + 0.06 * lookPitch + 0.05 * fatigue - 0.15 * flinch
                        - 0.20 * torsoHeaveScale * struggleVigor * pulse + 0.055 * recoil + 0.70 * stBodyPitch;
                bodyPitch = lerp(bodyPitch, -0.14, 0.65 * rescue);
                bodyYaw = 0.09 * tremor + 0.14 * sway + 0.25 * idleGlanceYaw + 0.80 * iaBodyYaw + webIdleShudder
                        + 0.22 * torsoHeaveScale * trudgeDir * trudgeScale + 0.22 * normStrafe + 0.12 * diagCross
                        - 0.18 * swingDiff + webWalkStrain
                        + sign * 0.42 * torsoHeaveScale * struggleVigor * pulse + 0.14 * webTwitch + 0.78 * stBodyYaw;
                bodyRoll = 0.07 * tremor + 0.11 * sway + 0.75 * iaBodyRoll + 0.65 * webIdleShudder
                        - 0.16 * shoulderPullScale * trudgeDir * trudgeScale
                        - 0.22 * normStrafe + 0.12 * flinch + 0.05 * flinchShiver
                        - sign * 0.22 * shoulderPullScale * struggleVigor * pulse + 0.11 * panicTremor * airDeep + 0.75 * stBodyRoll;
                bodyBobY = (0.022 * breathe + buoyantBob * 0.5) * bobOscDamp + 0.14 * idleSigh + 0.75 * iaBodyBobY
                        + 0.020 * trudgeHeave * trudgeScale + 0.030 * jumpStrain + 0.75 * jumpBounce
                        - 0.035 * crouch * (1.0 - rescue) + 0.045 * rescue + 0.030 * Math.abs(webTwitch)
                        + 0.036 * struggleVigor * pulse + 0.75 * stBodyBobY;

                // Keep pitch strictly in [-1.38, -0.46] so forearms stay well in front of the chest (z < -2.2) without crossing.
                double webLead = -0.34 * pulse;
                double webTrail = 0.24 * pulse;
                if (armSyncWeight > 0.0) {
                    double avgWeb = 0.5 * (webLead + webTrail);
                    webLead = lerp(webLead, avgWeb, armSyncWeight * 0.96);
                    webTrail = lerp(webTrail, avgWeb, armSyncWeight * 0.96);
                }
                double rawWebRArm = -0.76 - depthLift + 0.11 * breathe + 0.10 * sway + 0.48 * iaRArmX - 0.18 * trudgeDir * trudgeScale
                        - 0.14 * back - 0.16 * strafeRight + 0.08 * strafeLeft - 0.18 * jumpStrain + 0.10 * crouch
                        - 0.24 * rescue + 0.5 * rescueGripWave - 0.16 * flinch + webWalkStrain + webIdleShudder - 0.12 * distress * airDeep
                        + (sign > 0 ? webLead : webTrail) + 0.18 * webTwitch + 0.06 * panicTremor * airDeep
                        + 0.48 * stRArmX;
                double rawWebLArm = -0.76 - depthLift + 0.11 * breathe - 0.10 * sway + 0.48 * iaLArmX + 0.18 * trudgeDir * trudgeScale
                        - 0.14 * back - 0.16 * strafeLeft + 0.08 * strafeRight - 0.18 * jumpStrain + 0.10 * crouch
                        - 0.24 * rescue - 0.5 * rescueGripWave - 0.14 * flinch - webWalkStrain - webIdleShudder - 0.12 * distress * airDeep
                        + (sign < 0 ? webLead : webTrail) - 0.18 * webTwitch - 0.06 * panicTremor * airDeep
                        + 0.48 * stLArmX;
                rArmX = CompatMath.clamp(rawWebRArm, -1.38, -0.46);
                lArmX = CompatMath.clamp(rawWebLArm, -1.38, -0.46);
                // Inward yaw in Minecraft ModelPart coordinates: rightArm.yRot < 0, leftArm.yRot > 0.
                rArmY = CompatMath.clamp(-0.31 + 0.03 * trudgeHeave + 0.065 * pulse - 0.03 * webTwitch - 0.015 * fatigue + 0.18 * iaRArmYaw + 0.22 * stRArmYaw, -0.35, -0.23);
                lArmY = CompatMath.clamp(0.31 - 0.03 * trudgeHeave - 0.065 * pulse + 0.03 * webTwitch + 0.015 * fatigue - 0.18 * iaLArmYaw - 0.22 * stLArmYaw, 0.23, 0.35);
                // Slight outward elbow roll keeps upper arms clear of the ribcage while hands bind forward.
                rArmZ = CompatMath.clamp(0.095 + 0.035 * trudgeHeave + 0.04 * crouch + 0.055 * pulse + 0.22 * iaRArmRoll + 0.28 * stRArmRoll, 0.08, 0.26);
                lArmZ = -CompatMath.clamp(0.095 + 0.035 * trudgeHeave + 0.04 * crouch + 0.055 * pulse + 0.22 * iaLArmRoll + 0.28 * stLArmRoll, 0.08, 0.26);

                double jumpLegBoost = 1.0 + 0.15 * jumpStrain;
                double rescueLegKeep = 1.0 - 0.85 * rescue;
                double rWebMove = Math.max(Math.max(0.30 * idleRightTug, 0.78 * iaRightLegTug), 0.52 * trudgeRightStep * trudgeScale) * jumpLegBoost;
                double lWebMove = Math.max(Math.max(0.30 * idleLeftTug, 0.78 * iaLeftLegTug), 0.52 * trudgeLeftStep * trudgeScale) * jumpLegBoost;
                double rDrive = (sign > 0 ? (0.80 * pulse + 0.08 * Math.abs(webTwitch)) * stLegLiftScale : 0.0) + rWebMove;
                double lDrive = (sign < 0 ? (0.80 * pulse + 0.08 * Math.abs(webTwitch)) * stLegLiftScale : 0.0) + lWebMove;
                double netLift = rDrive - lDrive;
                rLegLift = CompatMath.clamp(Math.max(0.0, netLift) * rescueLegKeep, 0.0, 1.0);
                lLegLift = CompatMath.clamp(Math.max(0.0, -netLift) * rescueLegKeep, 0.0, 1.0);
                rLegX = CompatMath.clamp(-0.34 * rLegLift + 0.14 * rescue + 0.8 * rescueSwing + (sign > 0 ? 0.0 : 0.08 * pulse) + 0.04 * webTwitch, -0.48, 0.30);
                lLegX = CompatMath.clamp(-0.34 * lLegLift + 0.14 * rescue - 0.8 * rescueSwing + (sign < 0 ? 0.0 : 0.08 * pulse) - 0.04 * webTwitch, -0.48, 0.30);
                rLegZ = 0.055 + 0.09 * strafeRight + 0.04 * crouch + 0.11 * rLegLift + 0.015 * pulse + 0.65 * (iaLegSplayAdd + stLegSplayAdd);
                lLegZ = -(0.055 + 0.09 * strafeLeft + 0.04 * crouch + 0.11 * lLegLift + 0.015 * pulse + 0.65 * (iaLegSplayAdd + stLegSplayAdd));

                camPitch = 0.28 * webTwitch + 0.06 * recoil + 0.03 * breathe + 0.14 * trudgeHeave - 0.14 * jumpStrain - 0.20 * rescue - 0.28 * flinch + 0.75 * stCamPitch;
                camRoll = -sign * 0.76 * shoulderPullScale * pulse + 0.26 * webTwitch - 0.24 * shoulderPullScale * trudgeDir
                        - 0.20 * normStrafe + 0.32 * flinch + 0.16 * panicTremor * airDeep + 0.75 * stCamRoll;
            }
            case SHALLOW, WAIST, CHEST, SUBMERGED -> {
                // Unified continuous immersion kinematics parameterized smoothly by canonical stage depth,
                // enriched with all 8 movement directions, sprint, jump-strain, crouch, rescue, flinch, and swing brace.
                double effD = switch (stage) {
                    case SHALLOW -> CompatMath.clamp(d, 0.0, 0.35);
                    case WAIST -> CompatMath.clamp(d, 0.35, 0.85);
                    case CHEST -> CompatMath.clamp(d, 0.85, 1.35);
                    case SUBMERGED -> CompatMath.clamp(d, 1.35, 1.85);
                    default -> d;
                };

                double shallowFactor = 1.0 - smoothstep(0.22, 0.92, effD);
                double deepFactor = smoothstep(0.20, 1.20, effD);
                double deepAirFactor = smoothstep(0.70, 1.35, effD);
                double legMobility = 1.0 - 0.56 * smoothstep(0.15, 1.40, effD);

                // Smooth regime blend: shallow counterbalance -> waist/chest clawing -> submerged overhead reach.
                double wShallow = 1.0 - smoothstep(0.10, 0.60, effD);
                double wSub = smoothstep(1.00, 1.38, effD);
                double wStroke = Math.max(0.0, 1.0 - wShallow - wSub);

                double dArm = effD <= 1.55 ? effD : 1.55 + 0.14 * Math.tanh((effD - 1.55) / 0.14);
                double armBasePitch = -0.18 - 1.06 * dArm - 0.30 * dArm * dArm;

                double dHead = effD <= 1.55 ? effD : 1.55 + 0.18 * Math.tanh((effD - 1.55) / 0.18);
                double headBasePitch = 0.16 - 0.35 * dHead;
                double bodyBasePitch = 0.05 - 0.15 * smoothstep(0.25, 1.25, effD);

                double styleDepthAtten = 1.0 - 0.28 * wSub;
                double stageIdleSigh = idleSigh * (1.0 - 0.65 * wSub);
                double iaDepthHeadPitch = iaHeadPitch > 0.0 ? iaHeadPitch * (1.0 - 0.72 * wSub) : iaHeadPitch * (1.0 - 0.20 * wSub);
                double iaDepthBodyPitch = iaBodyPitch * (0.55 + 0.45 * shallowFactor) * (1.0 - 0.45 * wSub);
                double iaDepthArmScale = 1.0 - 0.48 * wSub;

                headPitch = headBasePitch
                        + (0.075 + 0.025 * deepFactor) * breathe
                        + idleFootCheckPitch * shallowFactor + 0.45 * stageIdleSigh + iaDepthHeadPitch
                        + 0.06 * shallowFactor * fwd + (0.08 + 0.08 * shallowFactor) * back
                        - (0.09 - 0.03 * wSub) * trudgeHeave * trudgeScale
                        - 0.14 * jumpStrain + 0.09 * shallowFactor * crouch
                        - 0.32 * rescue - 0.24 * flinch
                        + 0.08 * fatigue * (1.0 - 0.70 * distress)
                        - 0.22 * distress * deepAirFactor
                        - (0.22 - 0.05 * wSub) * struggleVigor * pulse
                        + 0.065 * recoil
                        + 0.055 * wSub * tremor
                        + styleDepthAtten * stHeadPitch;
                headYaw = (0.10 + 0.06 * wSub) * sway
                        + idleGlanceYaw * (1.0 - 0.35 * wSub) + iaHeadYaw * (1.0 - 0.30 * wSub)
                        + (0.11 + 0.07 * deepFactor) * trudgeDir * trudgeScale
                        + (0.15 + 0.05 * deepFactor) * normStrafe + 0.09 * diagCross - 0.10 * swingDiff
                        + sign * (0.20 + 0.14 * deepFactor) * struggleVigor * pulse
                        + 0.16 * panicTremor * deepAirFactor
                        + 0.05 * silkTwitch
                        + stHeadYaw;
                headRoll = (0.065 + 0.035 * deepFactor) * sway + iaHeadRoll * (1.0 - 0.25 * wSub)
                        - (0.065 + 0.045 * deepFactor) * shoulderPullScale * trudgeDir * trudgeScale
                        - (0.14 + 0.04 * deepFactor) * normStrafe + 0.18 * flinch + 0.07 * flinchShiver
                        - sign * (0.09 + 0.085 * deepFactor) * shoulderPullScale * struggleVigor * pulse
                        + sign * 0.045 * recoil
                        + stHeadRoll;

                bodyPitch = bodyBasePitch
                        + (0.080 + 0.025 * deepFactor) * breathe
                        + (0.35 + 0.20 * shallowFactor) * stageIdleSigh + iaDepthBodyPitch
                        + (0.09 + 0.27 * shallowFactor) * fwd + 0.10 * sprint * fwd
                        - (0.12 + 0.20 * shallowFactor) * back
                        - (0.05 + 0.06 * shallowFactor) * trudgeHeave * trudgeScale - 0.04 * shallowFactor * peelSnap
                        - (0.10 + 0.08 * shallowFactor) * jumpStrain * (1.0 - 0.45 * crouch)
                        + (0.10 + 0.16 * shallowFactor) * crouch
                        + 0.07 * lookPitch - 0.18 * flinch
                        + 0.055 * fatigue * (1.0 - 0.55 * deepFactor)
                        - (0.12 + 0.18 * shallowFactor) * torsoHeaveScale * struggleVigor * pulse
                        + 0.06 * recoil
                        + (0.65 + 0.35 * shallowFactor) * stBodyPitch;
                bodyPitch = lerp(bodyPitch, -0.16, 0.72 * rescue);
                bodyYaw = (0.14 + 0.08 * deepFactor) * sway
                        + 0.28 * idleGlanceYaw * (1.0 - 0.35 * wSub) + iaBodyYaw * (1.0 - 0.25 * wSub)
                        + (0.22 + 0.12 * deepFactor) * torsoHeaveScale * trudgeDir * trudgeScale
                        + (0.22 + 0.06 * deepFactor) * normStrafe + 0.14 * diagCross - 0.22 * swingDiff
                        + sign * (0.36 + 0.26 * deepFactor) * torsoHeaveScale * struggleVigor * pulse
                        + 0.07 * silkTwitch
                        + stBodyYaw;
                bodyRoll = (0.12 + 0.06 * deepFactor) * sway + iaBodyRoll * (1.0 - 0.25 * wSub)
                        - (0.15 + 0.05 * deepFactor) * shoulderPullScale * trudgeDir * trudgeScale
                        - (0.24 + 0.04 * deepFactor) * normStrafe + 0.14 * flinch + 0.06 * flinchShiver
                        + 0.05 * wSub * tremor
                        + 0.18 * panicTremor * deepAirFactor
                        - sign * (0.19 + 0.08 * deepFactor) * shoulderPullScale * struggleVigor * pulse
                        + sign * 0.055 * recoil
                        + stBodyRoll;
                bodyBobY = ((0.025 + 0.012 * deepFactor) * breathe + 0.012 * wSub * tremor + buoyantBob * (0.6 + 0.7 * deepFactor)) * bobOscDamp
                        + 0.16 * stageIdleSigh + (1.0 - 0.40 * deepFactor) * iaBodyBobY
                        + (0.034 - 0.012 * deepFactor) * trudgeHeave * trudgeScale + 0.012 * shallowFactor * peelSnap
                        + (0.040 - 0.014 * deepFactor) * jumpStrain + (1.0 - 0.35 * deepFactor) * jumpBounce
                        - (0.037 - 0.009 * deepFactor) * crouch * (1.0 - rescue)
                        + 0.055 * rescue
                        + (0.058 - 0.020 * deepFactor) * struggleVigor * pulse
                        + 0.014 * followThrough
                        + (1.0 - 0.35 * deepFactor) * stBodyBobY;

                double frantic = Math.sin(Math.PI * 3.0 * phase) * 0.18 * wSub * pulse;
                double leanArmLift = -0.20 * shallowFactor * fwd - (0.18 + 0.18 * shallowFactor) * back;
                double fatigueArmDroop = 0.065 * fatigue * (1.0 - smoothstep(0.45, 1.15, effD));
                double distressArmReach = -0.26 * distress * deepAirFactor;
                double liquidArmPaddle = 0.11 * buoyantTread * (0.35 + 0.45 * wStroke);

                double leadStroke = (wShallow * 0.52 + wStroke * (-1.16) + wSub * (-0.54)) * armSweepScale * struggleVigor * pulse;
                double trailStroke = (wShallow * (-0.88) + wStroke * 0.58 + wSub * 0.28) * armSweepScale * struggleVigor * pulse;
                if (armSyncWeight > 0.0) {
                    double avgStroke = 0.5 * (leadStroke + trailStroke);
                    leadStroke = lerp(leadStroke, avgStroke, armSyncWeight);
                    trailStroke = lerp(trailStroke, avgStroke, armSyncWeight);
                }

                double trudgeLeadArm = (wShallow * 0.30 + wStroke * (-0.50) + wSub * (-0.28)) * armSweepScale * trudgeScale;
                double trudgeTrailArm = (wShallow * (-0.46) + wStroke * 0.34 + wSub * 0.18) * armSweepScale * trudgeScale;
                double rArmTrudge = trudgeLeadArm * trudgeRightStep + trudgeTrailArm * trudgeLeftStep - wadingSweep * wStroke;
                double lArmTrudge = trudgeLeadArm * trudgeLeftStep + trudgeTrailArm * trudgeRightStep + wadingSweep * wStroke;

                double jumpArmLift = -(0.40 * wShallow + 0.30 * wStroke + 0.18 * wSub) * jumpStrain;
                double crouchArmBrace = (0.16 * wShallow + 0.10 * wStroke) * crouch;
                double lookArmFollow = 0.08 * shallowFactor * lookPitch;
                double rArmAction = -0.24 * strafeRight + 0.12 * strafeLeft - 0.10 * shallowFactor * diagCross
                        + jumpArmLift + crouchArmBrace + lookArmFollow - 0.26 * flinch - 0.16 * swingLeft + 0.035 * jumpTremor;
                double lArmAction = -0.24 * strafeLeft + 0.12 * strafeRight + 0.10 * shallowFactor * diagCross
                        + jumpArmLift + crouchArmBrace + lookArmFollow - 0.22 * flinch - 0.16 * swingRight - 0.035 * jumpTremor;

                double armBreathe = (0.130 + 0.030 * deepFactor) * breathe + 0.32 * idleSigh * (1.0 - wSub);
                double armSway = (0.165 + 0.035 * deepFactor) * sway;
                double armTremor = 0.065 * wSub * tremor + 0.095 * panicTremor * deepAirFactor;
                double maxArmPitch = 0.85 - 2.51 * smoothstep(1.15, 1.35, effD);
                double styleArmScale = 1.0 - 0.35 * wSub;

                double rawRArmX = armBasePitch + leanArmLift + rArmAction + fatigueArmDroop + distressArmReach
                        + armBreathe + armSway + armTremor + liquidArmPaddle + rArmTrudge + iaDepthArmScale * iaRArmX
                        + (sign > 0 ? leadStroke + frantic : trailStroke - frantic)
                        + 0.06 * silkTwitch + styleArmScale * stRArmX;
                double rawLArmX = armBasePitch + leanArmLift + lArmAction + fatigueArmDroop + distressArmReach
                        + armBreathe - armSway - armTremor - liquidArmPaddle + lArmTrudge + iaDepthArmScale * iaLArmX
                        + (sign < 0 ? leadStroke + frantic : trailStroke - frantic)
                        - 0.06 * silkTwitch + styleArmScale * stLArmX;
                rArmX = CompatMath.clamp(lerp(rawRArmX, -2.58 + rescueGripWave, 0.82 * rescue), -3.02, maxArmPitch);
                lArmX = CompatMath.clamp(lerp(rawLArmX, -2.58 - rescueGripWave, 0.82 * rescue), -3.02, maxArmPitch);

                double baseRollMag = 0.32 + 0.10 * wStroke - 0.02 * wSub;
                double rRollMag = CompatMath.clamp(baseRollMag + 0.07 * Math.abs(breathe) + 0.13 * trudgeHeave * trudgeScale + iaRArmRoll
                        + 0.16 * strafeRight + 0.10 * back + 0.10 * jumpStrain + 0.09 * crouch + 0.14 * flinch + 0.12 * swingLeft
                        + (sign > 0 ? 0.25 : 0.19) * shoulderPullScale * pulse + stRArmRoll, 0.24, 0.78);
                double lRollMag = CompatMath.clamp(baseRollMag + 0.07 * Math.abs(breathe) + 0.13 * trudgeHeave * trudgeScale + iaLArmRoll
                        + 0.16 * strafeLeft + 0.10 * back + 0.10 * jumpStrain + 0.09 * crouch + 0.14 * flinch + 0.12 * swingRight
                        + (sign < 0 ? 0.25 : 0.19) * shoulderPullScale * pulse + stLArmRoll, 0.24, 0.78);

                double baseYawMag = 0.22 + 0.12 * wStroke + 0.05 * wSub;
                double rYawMag = CompatMath.clamp(baseYawMag + 0.07 * trudgeHeave + iaRArmYaw + 0.09 * strafeRight + 0.05 * jumpStrain
                        + (sign > 0 ? -0.02 * wStroke : 0.16 * wStroke) * pulse + 0.08 * pulse + stRArmYaw, 0.16, 0.58);
                double lYawMag = CompatMath.clamp(baseYawMag + 0.07 * trudgeHeave + iaLArmYaw + 0.09 * strafeLeft + 0.05 * jumpStrain
                        + (sign < 0 ? -0.02 * wStroke : 0.16 * wStroke) * pulse + 0.08 * pulse + stLArmYaw, 0.16, 0.58);

                rArmZ = outwardArmRoll(rArmX, rRollMag, true);
                lArmZ = outwardArmRoll(lArmX, lRollMag, false);
                rArmY = outwardArmYaw(rArmX, rYawMag, true);
                lArmY = outwardArmYaw(lArmX, lYawMag, false);

                double legLiftBase = 0.44 + 0.56 * legMobility;
                double idleLegAmp = 0.18 + 0.18 * legMobility;
                double iaLegScale = 0.45 + 0.55 * legMobility;
                double trudgeLegAmp = 0.28 + 0.34 * legMobility;
                double jumpLegBoost = 1.0 + 0.16 * jumpStrain;
                double rescueLegKeep = 1.0 - 0.85 * rescue;
                double rIdleOrTrudge = Math.max(Math.max(idleLegAmp * idleRightTug, iaLegScale * iaRightLegTug),
                        trudgeLegAmp * trudgeRightStep * trudgeScale) * jumpLegBoost;
                double lIdleOrTrudge = Math.max(Math.max(idleLegAmp * idleLeftTug, iaLegScale * iaLeftLegTug),
                        trudgeLegAmp * trudgeLeftStep * trudgeScale) * jumpLegBoost;
                double rDrive = (sign > 0 ? legLiftBase * pulse * stLegLiftScale : 0.0) + rIdleOrTrudge;
                double lDrive = (sign < 0 ? legLiftBase * pulse * stLegLiftScale : 0.0) + lIdleOrTrudge;
                double netLift = rDrive - lDrive;
                rLegLift = CompatMath.clamp(Math.max(0.0, netLift) * rescueLegKeep, 0.0, 1.0);
                lLegLift = CompatMath.clamp(Math.max(0.0, -netLift) * rescueLegKeep, 0.0, 1.0);

                double bracePulse = (0.10 + 0.06 * (1.0 - legMobility)) * pulse;
                double leanBrace = 0.06 * shallowFactor * (fwd - back);
                double liquidLegKick = 0.20 * buoyantTread * (0.35 + 0.65 * legMobility) * (1.0 - 0.70 * rescue);

                rLegX = CompatMath.clamp(-0.38 * rLegLift + 0.16 * rescue + rescueSwing
                        + (sign > 0 ? (0.025 * legMobility * recoil + leanBrace * (1.0 - pulse)) : (bracePulse + leanBrace))
                        + liquidLegKick, -0.52, 0.38);
                lLegX = CompatMath.clamp(-0.38 * lLegLift + 0.16 * rescue - rescueSwing
                        + (sign < 0 ? (0.025 * legMobility * recoil + leanBrace * (1.0 - pulse)) : (bracePulse + leanBrace))
                        - liquidLegKick, -0.52, 0.38);

                double baseLegSplay = 0.065 + 0.03 * shallowFactor + 0.02 * moveMag + 0.05 * crouch;
                rLegZ = baseLegSplay + 0.10 * strafeRight + 0.14 * rLegLift + 0.02 * pulse + iaLegSplayAdd + stLegSplayAdd;
                lLegZ = -(baseLegSplay + 0.10 * strafeLeft + 0.14 * lLegLift + 0.02 * pulse + iaLegSplayAdd + stLegSplayAdd);

                camPitch = (0.32 + 0.16 * deepFactor) * Math.sin(Math.PI * 2.0 * phase) * pulse
                        + 0.07 * recoil + 0.03 * breathe + 0.16 * trudgeHeave * trudgeScale
                        - 0.16 * jumpStrain - 0.22 * rescue - 0.34 * flinch + 2.2 * buoyantBob + stCamPitch;
                camRoll = -sign * (0.72 + 0.48 * deepFactor) * shoulderPullScale * pulse
                        + sign * 0.17 * recoil + 0.11 * sway - (0.28 + 0.12 * deepFactor) * shoulderPullScale * trudgeDir * trudgeScale
                        - 0.24 * normStrafe + 0.36 * flinch + 0.22 * panicTremor * deepAirFactor + stCamRoll;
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
                rLegLift * w, lLegLift * w,
                camPitch * w, camRoll * w
        );
    }

    /**
     * Three-phase asymmetric exertion curve on {@code phase in [0, 1)}:
     * explosive cubic ease-out attack, strained isometric hold with subtle micro-tremor,
     * and viscous drag recovery shaped by {@link MaterialFeel}.
     */
    private static double exertionEnvelope(double phase, MaterialFeel feel) {
        if (!Double.isFinite(phase) || phase <= 0.0 || phase >= 1.0) return 0.0;
        double attackEnd;
        double holdEnd;
        double dragExp;
        switch (feel) {
            case BOARD -> {
                attackEnd = 0.30;
                holdEnd = 0.50;
                dragExp = 1.35;
            }
            case VISCOUS -> {
                attackEnd = 0.36;
                holdEnd = 0.56;
                dragExp = 1.35;
            }
            case MUD -> {
                attackEnd = 0.35;
                holdEnd = 0.54;
                dragExp = 1.22;
            }
            case WEB -> {
                attackEnd = 0.28;
                holdEnd = 0.50;
                dragExp = 1.05;
            }
            case LIQUID -> {
                attackEnd = 0.34;
                holdEnd = 0.48;
                dragExp = 0.95;
            }
            default -> {
                attackEnd = 0.34;
                holdEnd = 0.52;
                dragExp = 1.12;
            }
        }

        final double holdTail = 0.94;
        if (phase <= attackEnd) {
            double u = phase / attackEnd;
            double inv = 1.0 - u;
            return CompatMath.clamp(1.0 - inv * inv * inv, 0.0, 1.0);
        }
        if (phase <= holdEnd) {
            double u = (phase - attackEnd) / (holdEnd - attackEnd);
            double ease = u * u * (3.0 - 2.0 * u);
            double base = 1.0 - (1.0 - holdTail) * ease;
            double window = Math.sin(Math.PI * u);
            double strain = feel == MaterialFeel.WEB
                    ? 0.045 * window * Math.cos(u * Math.PI * 3.0)
                    : 0.032 * window * Math.sin(phase * 28.0);
            return CompatMath.clamp(base + strain, 0.0, 1.0);
        }
        double u = (phase - holdEnd) / (1.0 - holdEnd);
        double biased = Math.pow(u, dragExp);
        double ease = biased * biased * (3.0 - 2.0 * biased);
        return CompatMath.clamp(holdTail * (1.0 - ease), 0.0, 1.0);
    }

    /**
     * Smooth outward arm Z-roll in Minecraft's {@code R_z * R_y * R_x} ModelPart convention.
     * Flips sign smoothly through zero at horizontal ({@code xRot = -PI/2}) so arms splay outward
     * both below horizontal ({@code cos(xRot) > 0}) and overhead ({@code cos(xRot) < 0}).
     */
    private static double outwardArmRoll(double xRot, double outwardMagnitude, boolean rightArm) {
        double signed = outwardMagnitude * Math.tanh(2.4 * Math.cos(xRot));
        return rightArm ? signed : -signed;
    }

    /**
     * Smooth outward arm Y-yaw complementing {@link #outwardArmRoll} near horizontal pitch so
     * {@code sin(xRot) * sin(yRot)} stays strictly outward at every pitch angle without torso clipping.
     */
    private static double outwardArmYaw(double xRot, double outwardMagnitude, boolean rightArm) {
        double signed = outwardMagnitude * (-Math.sin(xRot));
        return rightArm ? signed : -signed;
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        double t = CompatMath.clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    public static Frame sample(double elapsed, double depth, int side) {
        if (!Double.isFinite(elapsed) || elapsed < 0 || elapsed >= 12) return new Frame(0, 0, 0, 0, 0, 0);
        double amplitude = Math.sin(Math.PI * elapsed / 12);
        double deep = Double.isFinite(depth) ? CompatMath.clamp((depth - .35) / .85, 0, 1) : 0;
        double leg = -amplitude * (.95 - .65 * deep);
        boolean rightSide = (side & 1) == 0;
        return new Frame(amplitude, rightSide ? leg : 0, rightSide ? 0 : leg,
                (rightSide ? 1 : -1) * .32 * deep * amplitude, -amplitude * (.25 + .9 * deep),
                .4 * Math.sin(Math.PI * elapsed / 6) * amplitude);
    }

    public static Frame walking(double position, double speed) {
        if (!Double.isFinite(position) || !Double.isFinite(speed)) return sample(-1, 0, 0);
        double amplitude = 1.4 * CompatMath.clamp(speed, 0, 1);
        return new Frame(0, Math.cos(position * .6662) * amplitude, Math.cos(position * .6662 + Math.PI) * amplitude, 0, 0, 0);
    }

    public static Point foot(Frame frame, int side, double yaw, double width) {
        boolean rightSide = (side & 1) == 0;
        double angle = rightSide ? frame.rightLeg : frame.leftLeg;
        double lateral = (rightSide ? -1 : 1) * CompatMath.clamp(Double.isFinite(width) ? width : .6, .1, 2) * .21;
        double lift = .75 * (1 - Math.cos(angle));
        double forward = -.75 * Math.sin(angle);
        double radians = Math.toRadians(Double.isFinite(yaw) ? yaw : 0);
        return new Point(lateral * Math.cos(radians) - forward * Math.sin(radians), .05 + lift,
                lateral * Math.sin(radians) + forward * Math.cos(radians));
    }

    public static double width(String material, double distance) {
        boolean thick = THICK_STRAND_MATERIALS.contains(material == null ? "" : material);
        double stretch = Double.isFinite(distance) ? Math.max(0, distance) : 0;
        return (thick ? .065 : .038) / (1 + .65 * stretch);
    }

    private StrugglePose() {}
}
