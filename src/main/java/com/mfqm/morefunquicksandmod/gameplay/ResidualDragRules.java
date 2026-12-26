package com.mfqm.morefunquicksandmod.gameplay;

/** Pure rules for sticky residue remaining on footwear after leaving adhesive media. */
public final class ResidualDragRules {
    public static final int MAX_SOLE_RESIDUE_TICKS = 1200;
    public static final double STEP_DISTANCE = 0.7;
    public static final int STEP_DEPLETION_TICKS = 85;
    public static final double MAX_DRAG_FACTOR = 0.78;
    public static final double MAX_JUMP_REDUCTION = 0.75;

    private ResidualDragRules() {}

    public static double baseDrag(String coatingType) {
        if (coatingType == null) return 0.0;
        return switch (coatingType) {
            case "sticky_board" -> 0.42;
            case "glue" -> 0.38;
            case "dense_web" -> 0.34;
            case "tar" -> 0.24;
            case "honey" -> 0.16;
            case "sinking_slime", "mucus" -> 0.14;
            default -> 0.0;
        };
    }

    /**
     * Base fraction removed from ground jump vertical velocity (v0 ~ 0.42).
     * Glue/sticky_board/dense_web (~0.24-0.30) keep normal jumps below a 1-block ledge,
     * while honey/slime apply lighter resistance.
     */
    public static double baseJumpReduction(String coatingType) {
        if (coatingType == null) return 0.0;
        return switch (coatingType) {
            case "sticky_board" -> 0.30;
            case "glue" -> 0.26;
            case "dense_web" -> 0.24;
            case "tar" -> 0.18;
            case "honey" -> 0.11;
            case "sinking_slime", "mucus" -> 0.09;
            default -> 0.0;
        };
    }

    public static boolean isStickyCoating(String coatingType) {
        return baseDrag(coatingType) > 0.0;
    }

    /** Non-sticky wet or loose media (mud, quicksand, bog, etc.) displace prior sticky sole residue. */
    public static boolean clearsStickySole(String contactMaterial) {
        return contactMaterial != null && !contactMaterial.isEmpty()
                && !isStickyCoating(contactMaterial)
                && !contactMaterial.equals("sinking_rug");
    }

    public static double dragFactor(String coatingType, int soleResidueTicks, double multiplier) {
        return dragFactor(coatingType, soleResidueTicks, multiplier, 1.0);
    }

    public static double dragFactor(
            String coatingType, int soleResidueTicks, double globalMultiplier, double materialMultiplier) {
        if (!isStickyCoating(coatingType) || soleResidueTicks <= 0
                || Double.isNaN(globalMultiplier) || globalMultiplier <= 0.0
                || Double.isNaN(materialMultiplier) || materialMultiplier <= 0.0) {
            return 0.0;
        }
        double base = baseDrag(coatingType);
        double scaledGlobal = clamp(globalMultiplier, 0.0, 2.0);
        double scaledMaterial = clamp(materialMultiplier, 0.0, 3.0);
        double residueRatio = clamp(soleResidueTicks / (double) MAX_SOLE_RESIDUE_TICKS, 0.35, 1.0);
        return clamp(base * scaledGlobal * scaledMaterial * residueRatio, 0.0, MAX_DRAG_FACTOR);
    }

    /** Multiplier in [0.25, 1.0] applied to upward velocity on ground jump while sole residue remains. */
    public static double jumpVelocityScale(
            String coatingType, int soleResidueTicks, double jumpMultiplier, double materialMultiplier) {
        if (!isStickyCoating(coatingType) || soleResidueTicks <= 0
                || Double.isNaN(jumpMultiplier) || jumpMultiplier <= 0.0
                || Double.isNaN(materialMultiplier) || materialMultiplier <= 0.0) {
            return 1.0;
        }
        double base = baseJumpReduction(coatingType);
        if (base <= 0.0) return 1.0;
        double scaledGlobal = clamp(jumpMultiplier, 0.0, 2.0);
        double scaledMaterial = clamp(materialMultiplier, 0.0, 3.0);
        double residueRatio = clamp(soleResidueTicks / (double) MAX_SOLE_RESIDUE_TICKS, 0.35, 1.0);
        double reduction = clamp(base * scaledGlobal * scaledMaterial * residueRatio, 0.0, MAX_JUMP_REDUCTION);
        return 1.0 - reduction;
    }

    /** Horizontal impulse scale applied on ground takeoff to stop sprint-jumping from bypassing ground drag. */
    public static double jumpHorizontalScale(double dragFactor) {
        if (Double.isNaN(dragFactor) || dragFactor <= 0.0) return 1.0;
        return 1.0 - clamp(dragFactor, 0.0, MAX_DRAG_FACTOR) * 0.65;
    }

    public static int nextSoleResidue(int currentTicks, int steps, boolean inWaterOrRain) {
        return nextSoleResidue(currentTicks, steps, inWaterOrRain, false);
    }

    public static int nextSoleResidue(int currentTicks, int steps, boolean inWaterOrRain, boolean persistent) {
        if (inWaterOrRain || currentTicks <= 0) return 0;
        if (persistent) return Math.min(currentTicks, MAX_SOLE_RESIDUE_TICKS);
        long depletion = (long) Math.max(0, steps) * STEP_DEPLETION_TICKS;
        return (int) Math.max(0L, (long) currentTicks - depletion);
    }

    public static boolean keepSoleCoating(String coatingType, int coatingLevel, int soleResidueTicks, boolean persistent) {
        return persistent && coatingLevel == 1 && soleResidueTicks > 0 && isStickyCoating(coatingType);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
