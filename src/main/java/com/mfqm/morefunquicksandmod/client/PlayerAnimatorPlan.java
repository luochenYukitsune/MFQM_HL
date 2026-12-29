package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;
import java.util.List;
import java.util.Objects;

/**
 * Pure zero-Minecraft/zero-Forge planning and playback state machine for PlayerAnimator 1.0.2 integration.
 * Maps {@link StrugglePose.Stage} and struggle pulse state to the 12 bundled keyframe clips, computes
 * alternating mirror and fatigue-matched playback speed, and manages clean layer lifecycle transitions.
 */
public final class PlayerAnimatorPlan {
    public enum ActivityMode {
        IDLE,
        WALKING,
        SPRINTING,
        CROUCHING,
        RESCUE
    }

    public static final int STRUGGLE_FADE_TICKS = 3;
    public static final int SPRINTING_FADE_TICKS = 3;
    public static final int RESCUE_FADE_TICKS = 3;
    public static final int MOVING_FADE_TICKS = 4;
    public static final int CROUCHING_FADE_TICKS = 5;
    public static final int IDLE_FADE_TICKS = 6;
    public static final int EXIT_FADE_TICKS = 6;
    public static final int MISSING_CLIP_STOP_FADE_TICKS = 4;

    public static final List<String> ALL_CLIPS = List.of(
            "trapped_board_idle",
            "trapped_shallow_idle",
            "trapped_waist_idle",
            "trapped_chest_idle",
            "trapped_submerged_idle",
            "trapped_web_idle",
            "struggle_board",
            "struggle_shallow",
            "struggle_waist",
            "struggle_chest",
            "struggle_submerged",
            "struggle_web"
    );

    private PlayerAnimatorPlan() {}

    /** Exact 12-clip mapping from trapping stage and active struggle pulse state to bundled clip name. */
    public static String clipFor(StrugglePose.Stage stage, boolean pulsing) {
        if (stage == null || stage == StrugglePose.Stage.NONE) {
            return "";
        }
        if (pulsing) {
            return switch (stage) {
                case STICKY_BOARD -> "struggle_board";
                case SHALLOW -> "struggle_shallow";
                case WAIST -> "struggle_waist";
                case CHEST -> "struggle_chest";
                case SUBMERGED -> "struggle_submerged";
                case WEB -> "struggle_web";
                default -> "";
            };
        }
        return switch (stage) {
            case STICKY_BOARD -> "trapped_board_idle";
            case SHALLOW -> "trapped_shallow_idle";
            case WAIST -> "trapped_waist_idle";
            case CHEST -> "trapped_chest_idle";
            case SUBMERGED -> "trapped_submerged_idle";
            case WEB -> "trapped_web_idle";
            default -> "";
        };
    }

    /** Authored clip length in ticks (20 ticks/sec) for each bundled {@code player_animation/*.json} clip. */
    public static double clipTicks(String clipId) {
        if (clipId == null || clipId.isEmpty()) {
            return 0.0;
        }
        return switch (clipId) {
            case "struggle_board" -> 13.0;          // 0.65s
            case "struggle_shallow" -> 13.0;        // 0.65s
            case "struggle_waist" -> 14.0;          // 0.70s
            case "struggle_chest" -> 14.0;          // 0.70s
            case "struggle_submerged" -> 13.0;      // 0.65s
            case "struggle_web" -> 12.0;            // 0.60s
            case "trapped_board_idle" -> 44.0;      // 2.20s
            case "trapped_shallow_idle" -> 44.0;    // 2.20s
            case "trapped_waist_idle" -> 48.0;      // 2.40s
            case "trapped_chest_idle" -> 36.0;      // 1.80s
            case "trapped_submerged_idle" -> 28.0;  // 1.40s
            case "trapped_web_idle" -> 32.0;        // 1.60s
            default -> 0.0;
        };
    }

    /** Immutable desired playback specification for one client tick. */
    public record ClipSpec(
            String clipId,
            boolean pulsing,
            long struggleTick,
            boolean mirrored,
            float speed,
            int fadeTicks,
            boolean moving,
            ActivityMode mode
    ) {
        public static final ClipSpec NONE = new ClipSpec(
                "", false, Long.MIN_VALUE, false, 1.0F, IDLE_FADE_TICKS, false, ActivityMode.IDLE
        );

        /** Backward-compatible 6-arg constructor defaulting {@code moving} to {@code false} and {@code mode} to {@link ActivityMode#IDLE}. */
        public ClipSpec(
                String clipId,
                boolean pulsing,
                long struggleTick,
                boolean mirrored,
                float speed,
                int fadeTicks
        ) {
            this(clipId, pulsing, struggleTick, mirrored, speed, fadeTicks, false, ActivityMode.IDLE);
        }

        /** Backward-compatible 7-arg constructor mapping {@code moving} to {@link ActivityMode#WALKING} or {@link ActivityMode#IDLE}. */
        public ClipSpec(
                String clipId,
                boolean pulsing,
                long struggleTick,
                boolean mirrored,
                float speed,
                int fadeTicks,
                boolean moving
        ) {
            this(clipId, pulsing, struggleTick, mirrored, speed, fadeTicks, moving,
                    moving ? ActivityMode.WALKING : ActivityMode.IDLE);
        }

        public ClipSpec {
            clipId = clipId == null ? "" : clipId;
            speed = Float.isFinite(speed) && speed > 0.0F ? speed : 1.0F;
            fadeTicks = Math.max(0, fadeTicks);
            if (mode == null) {
                mode = moving ? ActivityMode.WALKING : ActivityMode.IDLE;
            }
            moving = moving || mode == ActivityMode.WALKING || mode == ActivityMode.SPRINTING;
        }

        public boolean isEmpty() {
            return clipId.isEmpty();
        }

        /**
         * Returns {@code true} when {@code other} represents the same logical clip playback without
         * requiring a restart or crossfade.
         * For active struggle pulses, compares {@code clipId}, {@code pulsing}, {@code struggleTick},
         * and {@code mirrored} while ignoring tiny speed noise and idle {@code mode}/{@code moving} toggles.
         * For looping idles, compares {@code mode} and {@code moving} so idle/walking/sprinting/crouching/rescue
         * tempos crossfade cleanly while ignoring {@code struggleTick} and {@code mirrored}.
         */
        public boolean samePlayback(ClipSpec other) {
            if (other == null) {
                return false;
            }
            if (this.isEmpty() && other.isEmpty()) {
                return true;
            }
            if (this.isEmpty() || other.isEmpty()) {
                return false;
            }
            if (this.pulsing != other.pulsing) {
                return false;
            }
            if (!Objects.equals(this.clipId, other.clipId)) {
                return false;
            }
            if (!this.pulsing) {
                return this.mode == other.mode && this.moving == other.moving;
            }
            return this.struggleTick == other.struggleTick
                    && this.mirrored == other.mirrored;
        }
    }

    /** Expressive struggle pulse speed multiplier for each of the 18 {@link StrugglePose.Style} choreographies. */
    public static float styleSpeedMultiplier(StrugglePose.Style style) {
        StrugglePose.Style safeStyle = style == null ? StrugglePose.Style.KNEE_YANK : style;
        return switch (safeStyle) {
            case FRANTIC_THRASH -> 1.32F;
            case TRIPLE_STUTTER_TUG -> 1.32F;
            case DESPERATE_CLIMB_SCRAMBLE -> 1.28F;
            case DOUBLE_JERK -> 1.24F;
            case SILK_RIP_SHRED -> 1.20F;
            case HIGH_FLAIL_REACH -> 1.18F;
            case SURFACE_CLAW -> 1.14F;
            case TORSO_WRENCH -> 1.10F;
            case KNEE_YANK -> 1.00F;
            case LATERAL_PRY -> 0.96F;
            case CROSS_REACH_LUNGE -> 0.96F;
            case BOTH_ARMS_HEAVE -> 0.94F;
            case CROUCH_SPRING_SURGE -> 0.94F;
            case HEEL_DRAG_PULL -> 0.92F;
            case SHOULDER_SHOVE_ROLL -> 0.92F;
            case BREASTSTROKE_SWEEP -> 0.90F;
            case BACK_ARCH_THRUST -> 0.88F;
            case EXHAUSTED_SLUMP_PULL -> 0.78F;
        };
    }

    /** Expressive struggle pulse crossfade duration (ticks) for each of the 18 {@link StrugglePose.Style} choreographies. */
    public static int styleFadeTicks(StrugglePose.Style style) {
        StrugglePose.Style safeStyle = style == null ? StrugglePose.Style.KNEE_YANK : style;
        return switch (safeStyle) {
            case FRANTIC_THRASH,
                    TRIPLE_STUTTER_TUG,
                    DESPERATE_CLIMB_SCRAMBLE,
                    DOUBLE_JERK,
                    SILK_RIP_SHRED,
                    HIGH_FLAIL_REACH -> 2;
            case EXHAUSTED_SLUMP_PULL,
                    BACK_ARCH_THRUST,
                    BREASTSTROKE_SWEEP -> 4;
            case KNEE_YANK,
                    SURFACE_CLAW,
                    TORSO_WRENCH,
                    LATERAL_PRY,
                    CROSS_REACH_LUNGE,
                    BOTH_ARMS_HEAVE,
                    CROUCH_SPRING_SURGE,
                    HEEL_DRAG_PULL,
                    SHOULDER_SHOVE_ROLL -> STRUGGLE_FADE_TICKS;
        };
    }

    /**
     * Resolves the desired PlayerAnimator {@link ClipSpec} for the current client tick assuming
     * stationary trapped input ({@link ActivityMode#IDLE}) and baseline {@link StrugglePose.Style#KNEE_YANK}.
     * Guards against {@link Long#MIN_VALUE}, negative, future, and overflowed tick differences.
     */
    public static ClipSpec decide(
            StrugglePose.Stage stage,
            long nowTick,
            long struggleAnimationTick,
            int struggleSide,
            int foodLevel
    ) {
        return decide(stage, nowTick, struggleAnimationTick, struggleSide, foodLevel,
                ActivityMode.IDLE, StrugglePose.Style.KNEE_YANK);
    }

    /**
     * Resolves the desired PlayerAnimator {@link ClipSpec} for the current client tick.
     * When not in an active struggle pulse and {@code moving} is {@code true}, delegates to
     * {@link ActivityMode#WALKING}; otherwise {@link ActivityMode#IDLE}. Uses baseline
     * {@link StrugglePose.Style#KNEE_YANK}.
     * Guards against {@link Long#MIN_VALUE}, negative, future, and overflowed tick differences.
     */
    public static ClipSpec decide(
            StrugglePose.Stage stage,
            long nowTick,
            long struggleAnimationTick,
            int struggleSide,
            int foodLevel,
            boolean moving
    ) {
        return decide(stage, nowTick, struggleAnimationTick, struggleSide, foodLevel,
                moving ? ActivityMode.WALKING : ActivityMode.IDLE, StrugglePose.Style.KNEE_YANK);
    }

    /**
     * Resolves the desired PlayerAnimator {@link ClipSpec} for the current client tick with full
     * {@link ActivityMode} tempo and crossfade control using baseline {@link StrugglePose.Style#KNEE_YANK}.
     * Guards against {@link Long#MIN_VALUE}, negative, future, and overflowed tick differences.
     */
    public static ClipSpec decide(
            StrugglePose.Stage stage,
            long nowTick,
            long struggleAnimationTick,
            int struggleSide,
            int foodLevel,
            ActivityMode mode
    ) {
        return decide(stage, nowTick, struggleAnimationTick, struggleSide, foodLevel,
                mode, StrugglePose.Style.KNEE_YANK);
    }

    /**
     * Resolves the desired PlayerAnimator {@link ClipSpec} for the current client tick with full
     * {@link ActivityMode} tempo/crossfade control and 18-{@link StrugglePose.Style} pulse modulation.
     * Non-pulsing idle/walking/sprinting/crouching/rescue clips are completely unaffected by {@code style}.
     * Guards against {@link Long#MIN_VALUE}, negative, future, and overflowed tick differences.
     */
    public static ClipSpec decide(
            StrugglePose.Stage stage,
            long nowTick,
            long struggleAnimationTick,
            int struggleSide,
            int foodLevel,
            ActivityMode mode,
            StrugglePose.Style style
    ) {
        if (stage == null || stage == StrugglePose.Stage.NONE) {
            return ClipSpec.NONE;
        }
        ActivityMode safeMode = mode == null ? ActivityMode.IDLE : mode;
        StrugglePose.Style safeStyle = style == null ? StrugglePose.Style.KNEE_YANK : style;
        double rawStamina = StrugglePose.staminaFactor(foodLevel);
        double stamina = Double.isFinite(rawStamina) ? CompatMath.clamp(rawStamina, 0.45, 1.0) : 1.0;
        double rawDuration = StrugglePose.struggleDuration(stamina);
        double duration = Double.isFinite(rawDuration) ? Math.max(1.0, rawDuration) : 12.0;
        boolean validWindow = nowTick >= 0L
                && struggleAnimationTick >= 0L
                && nowTick >= struggleAnimationTick;
        boolean pulsing = validWindow && (nowTick - struggleAnimationTick) < duration;
        String clipId = clipFor(stage, pulsing);
        if (clipId.isEmpty()) {
            return ClipSpec.NONE;
        }
        long specTick = pulsing ? struggleAnimationTick : Long.MIN_VALUE;
        boolean mirrored = pulsing && ((struggleSide & 1) != 0);
        ActivityMode effectiveMode = pulsing ? ActivityMode.IDLE : safeMode;
        boolean activeMoving = !pulsing && (effectiveMode == ActivityMode.WALKING || effectiveMode == ActivityMode.SPRINTING);
        float speed;
        int fadeTicks;
        if (pulsing) {
            double baseSpeed = CompatMath.clamp(clipTicks(clipId) / duration, 0.55, 1.45);
            speed = CompatMath.clamp((float) (baseSpeed * styleSpeedMultiplier(safeStyle)), 0.55F, 1.85F);
            fadeTicks = styleFadeTicks(safeStyle);
        } else {
            switch (effectiveMode) {
                case WALKING -> {
                    speed = (float) CompatMath.clamp(1.24 + 0.16 * stamina, 1.15, 1.42);
                    fadeTicks = MOVING_FADE_TICKS;
                }
                case SPRINTING -> {
                    speed = (float) CompatMath.clamp(1.42 + 0.18 * stamina, 1.35, 1.62);
                    fadeTicks = SPRINTING_FADE_TICKS;
                }
                case CROUCHING -> {
                    speed = (float) CompatMath.clamp(0.72 + 0.12 * stamina, 0.68, 0.86);
                    fadeTicks = CROUCHING_FADE_TICKS;
                }
                case RESCUE -> {
                    speed = 1.22F;
                    fadeTicks = RESCUE_FADE_TICKS;
                }
                default -> {
                    speed = (float) CompatMath.clamp(0.82 + 0.18 * stamina, 0.75, 1.05);
                    fadeTicks = IDLE_FADE_TICKS;
                }
            }
        }
        return new ClipSpec(clipId, pulsing, specTick, mirrored, speed, fadeTicks, activeMoving, effectiveMode);
    }

    /** Minimal playback surface bridged to PlayerAnimator's {@code ModifierLayer}. */
    public interface PlaybackSink {
        /** Starts or replaces playback with {@code spec}; returns {@code false} if the clip is unavailable. */
        boolean play(ClipSpec spec);

        /** Fades out or clears the active animation layer over {@code fadeTicks}. */
        void stop(int fadeTicks);

        /** True while the underlying PlayerAnimator layer is still actively outputting pose frames (including fades). */
        boolean isLayerActive();
    }

    /**
     * Per-player state machine coordinating clip transitions, missing-clip cleanup, config/reload force-stops,
     * and exit fade-out tracking (preventing procedural pose double-blending while fading out).
     */
    public static final class Session {
        private ClipSpec active;
        private boolean fadingOut;

        public ClipSpec active() {
            return active;
        }

        public boolean isFadingOut() {
            return fadingOut;
        }

        /** Advances playback state for one client tick. */
        public void update(boolean eligible, ClipSpec desired, PlaybackSink sink) {
            if (sink == null) {
                return;
            }
            if (!eligible || desired == null || desired.isEmpty()) {
                if (active != null) {
                    sink.stop(EXIT_FADE_TICKS);
                    active = null;
                    fadingOut = sink.isLayerActive();
                } else if (fadingOut && !sink.isLayerActive()) {
                    fadingOut = false;
                }
                return;
            }
            if (active != null && active.samePlayback(desired) && (desired.pulsing() || sink.isLayerActive())) {
                return;
            }
            if (sink.play(desired)) {
                active = desired;
                fadingOut = false;
            } else {
                if (active != null) {
                    sink.stop(MISSING_CLIP_STOP_FADE_TICKS);
                }
                active = null;
                fadingOut = false;
            }
        }

        /** Immediately stops or fades out any active clip on config disable or resource reload. */
        public void forceStop(PlaybackSink sink, int fadeTicks) {
            int safeFade = Math.max(0, fadeTicks);
            boolean hadState = active != null || fadingOut;
            active = null;
            if (sink != null && (hadState || sink.isLayerActive())) {
                sink.stop(safeFade);
                fadingOut = safeFade > 0 && sink.isLayerActive();
            } else {
                fadingOut = false;
            }
        }

        /**
         * True while PlayerAnimator is actively driving or smoothly fading out an MFQM clip.
         * Automatically clears {@code fadingOut} once the underlying layer reports inactive.
         */
        public boolean isAnimating(PlaybackSink sink) {
            if (sink == null) {
                return false;
            }
            if (!sink.isLayerActive()) {
                fadingOut = false;
                return false;
            }
            return active != null || fadingOut;
        }
    }
}
