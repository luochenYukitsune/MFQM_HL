package com.mfqm.morefunquicksandmod.gameplay;

/**
 * Pure server-side rules for categorizing struggle feedback, computing surface-level particle heights,
 * modulating pitch curves, and rate-limiting continuous movement/stretch audio without Minecraft dependencies.
 */
public final class StruggleFeedback {
    public enum Category {
        STICKY_BOARD,
        GLUE,
        ADHESIVE_RESIN,
        DENSE_WEB,
        DRY_GRANULAR,
        MUD_CLAY,
        LIQUID
    }

    public enum MovePosture {
        NORMAL,
        SPRINTING,
        CROUCHING,
        JUMP_STRAIN
    }

    private StruggleFeedback() {}

    /**
     * Categorizes any MFQM sinking material ID (all 34 SinkingMaterial IDs, colored glue IDs, and sticky_board).
     * Null, empty, or unknown IDs safely fall back to {@link Category#MUD_CLAY}.
     */
    public static Category categorize(String material) {
        if (material == null || material.isEmpty()) {
            return Category.MUD_CLAY;
        }
        if ("sticky_board".equals(material)) {
            return Category.STICKY_BOARD;
        }
        if (isGlueId(material)) {
            return Category.GLUE;
        }
        return switch (material) {
            case "tar", "honey", "wax", "sinking_slime", "mucus" -> Category.ADHESIVE_RESIN;
            case "dense_web" -> Category.DENSE_WEB;
            case "dry_quicksand", "quicksand", "soft_quicksand", "jungle_quicksand",
                    "corrupted_sand", "soft_gravel", "soft_snow", "sinking_rug" -> Category.DRY_GRANULAR;
            case "mud", "bog", "morass", "wet_peat", "brown_clay", "mire", "moor",
                    "sinking_clay", "slurry", "tangleroot_moss", "liquid_chocolate" -> Category.MUD_CLAY;
            case "liquid_mire", "stable_liquid_mire", "sinky_liquid", "acid",
                    "larvae", "swallowing_flesh", "vore_hole", "meat_hole" -> Category.LIQUID;
            default -> Category.MUD_CLAY;
        };
    }

    /** True when the material ID represents glue or any colored glue variant. */
    public static boolean isGlue(String material) {
        return material != null && !material.isEmpty() && isGlueId(material);
    }

    /** True when the material ID is glue (including color variants) or sticky_board. */
    public static boolean isGlueOrBoard(String material) {
        return material != null && ("sticky_board".equals(material) || isGlueId(material));
    }

    /**
     * Computes particle spawn Y near the immersion surface instead of buried at the entity's feet.
     * Non-finite or non-positive inputs are guarded and always return a finite coordinate.
     */
    public static double surfaceParticleY(double entityY, double depth, double bbHeight) {
        double safeEntityY = Double.isFinite(entityY) ? entityY : 0.0;
        double safeHeight = Double.isFinite(bbHeight) && bbHeight > 0.0 ? bbHeight : 1.8;
        double safeDepth = Double.isFinite(depth) && depth > 0.0 ? depth : 0.0;
        double maxOffset = Math.max(0.08, safeHeight - 0.12);
        double offset = clamp(safeDepth - 0.06, 0.08, maxOffset);
        double sum = safeEntityY + offset;
        return Double.isFinite(sum) ? sum : safeEntityY;
    }

    /**
     * Computes struggle audio pitch per category.
     * On {@link Category#STICKY_BOARD}, pitch rises distinctly with effort ratio toward board release.
     */
    public static float strugglePitch(Category category, double effortRatio, double randomUnit) {
        Category safeCategory = category == null ? Category.MUD_CLAY : category;
        double effort = Double.isFinite(effortRatio) ? clamp(effortRatio, 0.0, 1.0) : 0.0;
        double unit = Double.isFinite(randomUnit) ? clamp(randomUnit, 0.0, 1.0) : 0.5;
        double centered = unit - 0.5;
        return switch (safeCategory) {
            case STICKY_BOARD -> (float) (0.86 + 0.28 * effort + centered * 0.08);
            case GLUE -> (float) (0.84 + 0.14 * effort + centered * 0.10);
            case ADHESIVE_RESIN -> (float) (0.78 + 0.10 * effort + centered * 0.10);
            case DENSE_WEB -> (float) (1.05 + 0.12 * effort + centered * 0.12);
            case DRY_GRANULAR -> (float) (0.94 + 0.08 * effort + centered * 0.12);
            case MUD_CLAY -> (float) (0.80 + 0.08 * effort + centered * 0.10);
            case LIQUID -> (float) (0.92 + 0.10 * effort + centered * 0.14);
        };
    }

    /**
     * Depth-aware struggle audio pitch per category.
     * On immersion media, deeper submergence gently darkens/muffles pitch for heavier acoustics,
     * while {@link Category#STICKY_BOARD} keeps its clean upward effort ramp toward release.
     */
    public static float strugglePitch(Category category, double effortRatio, double depth, double randomUnit) {
        return strugglePitch(category, effortRatio, depth, 1.0, randomUnit);
    }

    /**
     * Depth- and stamina-aware struggle audio pitch per category.
     * Lower stamina (exhaustion) subtly weighs down pitch (up to -0.05) while preserving
     * monotonic rising release tension on {@link Category#STICKY_BOARD} and [0.5, 2.0] bounds.
     */
    public static float strugglePitch(Category category, double effortRatio, double depth,
                                      double staminaRatio, double randomUnit) {
        Category safeCategory = category == null ? Category.MUD_CLAY : category;
        double base = strugglePitch(safeCategory, effortRatio, randomUnit);
        double safeStamina = Double.isFinite(staminaRatio) ? clamp(staminaRatio, 0.0, 1.0) : 1.0;
        double fatigueShift = -0.05 * (1.0 - safeStamina);
        if (safeCategory == Category.STICKY_BOARD) {
            return (float) clamp(base + fatigueShift, 0.5, 2.0);
        }
        double safeDepth = Double.isFinite(depth) && depth > 0.0 ? depth : 0.0;
        double deepRatio = clamp((safeDepth - 0.35) / 1.20, 0.0, 1.0);
        return (float) clamp(base - 0.09 * deepRatio + fatigueShift, 0.5, 2.0);
    }

    /** Balanced server sound volume for an accepted struggle press or jump attempt. */
    public static float struggleVolume(Category category, boolean acceptedPress) {
        Category safeCategory = category == null ? Category.MUD_CLAY : category;
        return switch (safeCategory) {
            case STICKY_BOARD, GLUE -> acceptedPress ? 0.46F : 0.30F;
            case ADHESIVE_RESIN, LIQUID -> acceptedPress ? 0.40F : 0.26F;
            case DENSE_WEB -> acceptedPress ? 0.38F : 0.24F;
            case DRY_GRANULAR -> acceptedPress ? 0.42F : 0.28F;
            case MUD_CLAY -> acceptedPress ? 0.42F : 0.28F;
        };
    }

    /** Depth-aware struggle volume: fuller tactile weight as immersion deepens, bounded to [0.15, 0.60]. */
    public static float struggleVolume(Category category, boolean acceptedPress, double depth) {
        float base = struggleVolume(category, acceptedPress);
        double safeDepth = Double.isFinite(depth) && depth > 0.0 ? depth : 0.0;
        float depthBoost = safeDepth >= 1.15 ? 0.08F : (safeDepth >= 0.55 ? 0.05F : 0.0F);
        return (float) clamp(base + depthBoost, 0.15, 0.60);
    }

    /** Surface particle burst count scaled by category, press type, and immersion depth. */
    public static int particleCount(Category category, boolean acceptedPress, double depth) {
        Category safeCategory = category == null ? Category.MUD_CLAY : category;
        double safeDepth = Double.isFinite(depth) && depth > 0.0 ? depth : 0.0;
        int base = switch (safeCategory) {
            case GLUE, DRY_GRANULAR, MUD_CLAY, LIQUID -> acceptedPress ? 4 : 2;
            case STICKY_BOARD, ADHESIVE_RESIN, DENSE_WEB -> acceptedPress ? 3 : 2;
        };
        return safeDepth >= 0.6 ? base + 1 : base;
    }

    /** Rate-limit interval in ticks between continuous trapped-walking audio and particle cues. */
    public static long trappedMoveInterval(Category category) {
        return trappedMoveInterval(category, MovePosture.NORMAL);
    }

    /** Posture-aware rate-limit interval in ticks for trapped movement and jump-strain feedback. */
    public static long trappedMoveInterval(Category category, MovePosture posture) {
        Category safeCategory = category == null ? Category.MUD_CLAY : category;
        MovePosture safePosture = posture == null ? MovePosture.NORMAL : posture;
        long base = switch (safeCategory) {
            case STICKY_BOARD -> 14L;
            case GLUE -> 15L;
            case ADHESIVE_RESIN -> 16L;
            case DENSE_WEB -> 13L;
            case DRY_GRANULAR -> 15L;
            case MUD_CLAY -> 16L;
            case LIQUID -> 14L;
        };
        return switch (safePosture) {
            case NORMAL -> base;
            case SPRINTING -> Math.max(8L, Math.round(base * 0.72));
            case CROUCHING -> Math.round(base * 1.28);
            case JUMP_STRAIN -> Math.max(10L, base - 2L);
        };
    }

    /**
     * Computes strained sticky-step pitch while actively trying to walk in an adhesive or sinking medium.
     * Heavier/lower than explosive struggle bursts on mud/glue/board, taut crisp silk on web,
     * and rises noticeably with effort ratio on {@link Category#STICKY_BOARD}.
     */
    public static float trappedMovePitch(Category category, double effortRatio, double randomUnit) {
        return trappedMovePitch(category, effortRatio, randomUnit, MovePosture.NORMAL);
    }

    /** Posture-aware strained movement/jump-strain pitch, always finite and clamped to [0.5, 2.0]. */
    public static float trappedMovePitch(Category category, double effortRatio, double randomUnit, MovePosture posture) {
        Category safeCategory = category == null ? Category.MUD_CLAY : category;
        MovePosture safePosture = posture == null ? MovePosture.NORMAL : posture;
        double effort = Double.isFinite(effortRatio) ? clamp(effortRatio, 0.0, 1.0) : 0.0;
        double unit = Double.isFinite(randomUnit) ? clamp(randomUnit, 0.0, 1.0) : 0.5;
        double centered = unit - 0.5;
        double base = switch (safeCategory) {
            case STICKY_BOARD -> 0.80 + 0.24 * effort + centered * 0.08;
            case GLUE -> 0.78 + 0.12 * effort + centered * 0.08;
            case ADHESIVE_RESIN -> 0.74 + 0.08 * effort + centered * 0.08;
            case DENSE_WEB -> 1.08 + 0.10 * effort + centered * 0.10;
            case DRY_GRANULAR -> 0.88 + 0.06 * effort + centered * 0.10;
            case MUD_CLAY -> 0.74 + 0.06 * effort + centered * 0.08;
            case LIQUID -> 0.86 + 0.08 * effort + centered * 0.12;
        };
        double delta = switch (safePosture) {
            case NORMAL -> 0.0;
            case SPRINTING -> 0.08;
            case CROUCHING -> -0.08;
            case JUMP_STRAIN -> 0.10;
        };
        return (float) clamp(base + delta, 0.5, 2.0);
    }

    /** Subtle tactile volume for continuous trapped walking; fuller when deeper, always softer than struggle presses. */
    public static float trappedMoveVolume(Category category, double depth) {
        return trappedMoveVolume(category, depth, MovePosture.NORMAL);
    }

    /** Posture-aware trapped movement/jump-strain volume, bounded to [0.12, 0.36]. */
    public static float trappedMoveVolume(Category category, double depth, MovePosture posture) {
        Category safeCategory = category == null ? Category.MUD_CLAY : category;
        MovePosture safePosture = posture == null ? MovePosture.NORMAL : posture;
        double safeDepth = Double.isFinite(depth) && depth > 0.0 ? depth : 0.0;
        float base = switch (safeCategory) {
            case STICKY_BOARD -> 0.24F;
            case GLUE -> 0.25F;
            case DRY_GRANULAR -> 0.22F;
            case MUD_CLAY -> 0.21F;
            case DENSE_WEB -> 0.20F;
            case ADHESIVE_RESIN -> 0.19F;
            case LIQUID -> 0.18F;
        };
        float depthAdjusted = safeDepth >= 0.5 ? base + 0.04F : base;
        float postureAdjusted = switch (safePosture) {
            case NORMAL -> depthAdjusted;
            case SPRINTING -> depthAdjusted + 0.05F;
            case CROUCHING -> depthAdjusted - 0.05F;
            case JUMP_STRAIN -> depthAdjusted + 0.03F;
        };
        return (float) clamp(postureAdjusted, 0.12, 0.36);
    }

    /** Subtle surface particle count for trapped walking (1-2 shallow, +1 when depth >= 0.6). */
    public static int trappedMoveParticleCount(Category category, double depth) {
        return trappedMoveParticleCount(category, depth, MovePosture.NORMAL);
    }

    /** Posture-aware trapped movement/jump-strain surface particle count (1..4). */
    public static int trappedMoveParticleCount(Category category, double depth, MovePosture posture) {
        Category safeCategory = category == null ? Category.MUD_CLAY : category;
        MovePosture safePosture = posture == null ? MovePosture.NORMAL : posture;
        double safeDepth = Double.isFinite(depth) && depth > 0.0 ? depth : 0.0;
        int shallowBase = switch (safeCategory) {
            case GLUE, DRY_GRANULAR, MUD_CLAY, LIQUID -> 2;
            case STICKY_BOARD, ADHESIVE_RESIN, DENSE_WEB -> 1;
        };
        int base = safeDepth >= 0.6 ? shallowBase + 1 : shallowBase;
        return switch (safePosture) {
            case NORMAL, JUMP_STRAIN -> base;
            case SPRINTING -> Math.min(4, base + 1);
            case CROUCHING -> Math.max(1, base - 1);
        };
    }

    /** Wet upward extraction pop pitch while being pulled out by a rescue tether, bounded to [0.85, 1.35]. */
    public static float rescuePullPitch(Category category, double randomUnit) {
        Category safeCategory = category == null ? Category.MUD_CLAY : category;
        double unit = Double.isFinite(randomUnit) ? clamp(randomUnit, 0.0, 1.0) : 0.5;
        double centered = unit - 0.5;
        double pitch = switch (safeCategory) {
            case STICKY_BOARD -> 1.04 + centered * 0.12;
            case GLUE -> 0.98 + centered * 0.12;
            case ADHESIVE_RESIN -> 0.94 + centered * 0.12;
            case DENSE_WEB -> 1.18 + centered * 0.12;
            case DRY_GRANULAR -> 1.06 + centered * 0.12;
            case MUD_CLAY -> 0.96 + centered * 0.12;
            case LIQUID -> 1.10 + centered * 0.14;
        };
        return (float) clamp(pitch, 0.85, 1.35);
    }

    /**
     * Computes sticky sole footstep pitch; becomes lighter/higher as remaining residue decays toward 0.
     * Both {@code remainingSteps} and {@code maxSteps} may be passed in step counts or residue ticks on the same scale.
     */
    public static float soleStepPitch(int remainingSteps, int maxSteps, double randomUnit) {
        double ratio = maxSteps > 0 ? clamp(remainingSteps / (double) maxSteps, 0.0, 1.0) : 0.0;
        double decay = 1.0 - ratio;
        double unit = Double.isFinite(randomUnit) ? clamp(randomUnit, 0.0, 1.0) : 0.5;
        return (float) (0.92 + 0.30 * decay + (unit - 0.5) * 0.10);
    }

    /**
     * Rate-limit predicate resilient to initial sentinel values ({@link Long#MIN_VALUE}),
     * non-positive intervals, and world-clock rollbacks or dimension jumps ({@code nowTick < lastTick}).
     */
    public static boolean cooldownReady(long lastTick, long nowTick, long minInterval) {
        if (lastTick == Long.MIN_VALUE || minInterval <= 0L || nowTick < lastTick) {
            return true;
        }
        return Long.compareUnsigned(nowTick - lastTick, minInterval) >= 0;
    }

    private static boolean isGlueId(String material) {
        return "glue".equals(material)
                || (material.endsWith("_glue") && material.length() > "_glue".length());
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
