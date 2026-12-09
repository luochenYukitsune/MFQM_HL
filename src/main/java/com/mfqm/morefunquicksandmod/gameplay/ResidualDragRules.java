package com.mfqm.morefunquicksandmod.gameplay;

import com.mfqm.morefunquicksandmod.CompatMath;

/** Pure rules for sticky residue remaining on footwear after leaving adhesive media. */
public final class ResidualDragRules {
    public static final int MAX_SOLE_RESIDUE_TICKS = 1200;
    public static final double STEP_DISTANCE = 0.7;
    public static final int STEP_DEPLETION_TICKS = 85;

    private ResidualDragRules() {}

    public static double baseDrag(String coatingType) {
        if (coatingType == null) return 0.0;
        return switch (coatingType) {
            case "glue", "sticky_board" -> 0.28;
            case "tar" -> 0.22;
            case "honey" -> 0.16;
            case "sinking_slime", "mucus" -> 0.14;
            default -> 0.0;
        };
    }

    public static boolean isStickyCoating(String coatingType) {
        return baseDrag(coatingType) > 0.0;
    }

    public static double dragFactor(String coatingType, int soleResidueTicks, double multiplier) {
        if (!isStickyCoating(coatingType) || soleResidueTicks <= 0 || Double.isNaN(multiplier) || multiplier <= 0.0) {
            return 0.0;
        }
        double base = baseDrag(coatingType);
        double scaledMultiplier = CompatMath.clamp(multiplier, 0.0, 2.0);
        double residueRatio = CompatMath.clamp(soleResidueTicks / (double) MAX_SOLE_RESIDUE_TICKS, 0.35, 1.0);
        return CompatMath.clamp(base * scaledMultiplier * residueRatio, 0.0, 0.65);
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
}
