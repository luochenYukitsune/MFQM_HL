package com.mfqm.morefunquicksandmod.gameplay;

import java.util.List;

/** Standalone Java 21 behavioral tests for {@link ResidualDragRules}; no Minecraft bootstrap required. */
public final class ResidualDragRulesTest {
    private static int checks;

    public static void main(String[] args) {
        constantsAndStickyDetection();
        dragFactorScalingAndBounds();
        soleResidueDepletion();
        System.out.println("ResidualDragRules: " + checks + " behavioral checks passed");
    }

    private static void constantsAndStickyDetection() {
        check(ResidualDragRules.MAX_SOLE_RESIDUE_TICKS == 1200, "max sole residue ticks");
        close(ResidualDragRules.STEP_DISTANCE, 0.7, "step distance");
        check(ResidualDragRules.STEP_DEPLETION_TICKS == 85, "step depletion ticks (~14 steps)");

        close(ResidualDragRules.baseDrag("glue"), 0.28, "glue base drag");
        close(ResidualDragRules.baseDrag("sticky_board"), 0.28, "sticky_board base drag");
        close(ResidualDragRules.baseDrag("tar"), 0.22, "tar base drag");
        close(ResidualDragRules.baseDrag("honey"), 0.16, "honey base drag");
        close(ResidualDragRules.baseDrag("sinking_slime"), 0.14, "sinking_slime base drag");
        close(ResidualDragRules.baseDrag("mucus"), 0.14, "mucus base drag");

        for (String sticky : List.of("glue", "sticky_board", "tar", "honey", "sinking_slime", "mucus")) {
            check(ResidualDragRules.isStickyCoating(sticky), "sticky coating recognized: " + sticky);
        }
        for (String nonSticky : List.of("mud", "quicksand", "mire", "bog", "acid", "", "unknown")) {
            close(ResidualDragRules.baseDrag(nonSticky), 0.0, "non-sticky base drag is zero: " + nonSticky);
            check(!ResidualDragRules.isStickyCoating(nonSticky), "non-sticky coating rejected: " + nonSticky);
        }
        close(ResidualDragRules.baseDrag(null), 0.0, "null base drag is zero");
        check(!ResidualDragRules.isStickyCoating(null), "null coating rejected");
    }

    private static void dragFactorScalingAndBounds() {
        close(ResidualDragRules.dragFactor("mud", 1200, 1.0), 0.0, "non-sticky material produces zero drag");
        close(ResidualDragRules.dragFactor(null, 1200, 1.0), 0.0, "null material produces zero drag");
        close(ResidualDragRules.dragFactor("glue", 0, 1.0), 0.0, "zero residue ticks produce zero drag");
        close(ResidualDragRules.dragFactor("glue", -50, 1.0), 0.0, "negative residue ticks produce zero drag");
        close(ResidualDragRules.dragFactor("glue", 1200, 0.0), 0.0, "zero multiplier produces zero drag");
        close(ResidualDragRules.dragFactor("glue", 1200, -1.5), 0.0, "negative multiplier produces zero drag");
        close(ResidualDragRules.dragFactor("glue", 1200, Double.NaN), 0.0, "NaN multiplier produces zero drag");
        close(ResidualDragRules.dragFactor("glue", 1200, Double.NEGATIVE_INFINITY), 0.0, "-Inf multiplier produces zero drag");

        close(ResidualDragRules.dragFactor("glue", 1200, 1.0), 0.28, "full glue drag at default multiplier");
        close(ResidualDragRules.dragFactor("tar", 1200, 1.0), 0.22, "full tar drag at default multiplier");
        close(ResidualDragRules.dragFactor("honey", 1200, 1.0), 0.16, "full honey drag at default multiplier");
        close(ResidualDragRules.dragFactor("sinking_slime", 1200, 1.0), 0.14, "full slime drag at default multiplier");

        // Mid-decay: 600 / 1200 = 0.5
        close(ResidualDragRules.dragFactor("glue", 600, 1.0), 0.14, "half residue ticks halve drag");
        // Floor ratio: 0.35 even when ticks are very small
        close(ResidualDragRules.dragFactor("glue", 1, 1.0), 0.28 * 0.35, "minimal positive ticks clamp ratio to 0.35");
        close(ResidualDragRules.dragFactor("glue", 420, 1.0), 0.28 * 0.35, "420/1200 equals 0.35 floor");
        // Over-max ticks clamp ratio to 1.0
        close(ResidualDragRules.dragFactor("glue", 5000, 1.0), 0.28, "excess ticks clamp ratio to 1.0");

        // Multiplier clamping [0, 2] and hard cap 0.65
        close(ResidualDragRules.dragFactor("glue", 1200, 2.0), 0.56, "double multiplier gives 0.56 for glue");
        close(ResidualDragRules.dragFactor("glue", 1200, 5.0), 0.56, "multiplier above 2.0 clamps to 2.0");
        close(ResidualDragRules.dragFactor("glue", 1200, Double.POSITIVE_INFINITY), 0.56, "+Inf multiplier clamps to 2.0");
        check(ResidualDragRules.dragFactor("glue", 1200, 10.0) <= 0.65, "drag factor never exceeds 0.65");
    }

    private static void soleResidueDepletion() {
        check(ResidualDragRules.nextSoleResidue(1200, 0, true) == 0, "water or rain clears full residue immediately");
        check(ResidualDragRules.nextSoleResidue(500, 5, true) == 0, "water or rain clears partial residue with steps");
        check(ResidualDragRules.nextSoleResidue(0, 0, true) == 0, "water or rain on zero stays zero");

        check(ResidualDragRules.nextSoleResidue(1200, 0, false) == 1200, "zero steps preserve residue");
        check(ResidualDragRules.nextSoleResidue(1200, -3, false) == 1200, "negative steps do not restore residue");
        check(ResidualDragRules.nextSoleResidue(1200, 1, false) == 1115, "one step depletes 85 ticks");
        check(ResidualDragRules.nextSoleResidue(1200, 14, false) == 10, "fourteen steps leave 10 ticks");
        check(ResidualDragRules.nextSoleResidue(1200, 15, false) == 0, "fifteen steps deplete completely to zero");
        check(ResidualDragRules.nextSoleResidue(100, Integer.MAX_VALUE, false) == 0, "extreme step count does not overflow");
        check(ResidualDragRules.nextSoleResidue(-10, 1, false) == 0, "negative current ticks clamp to zero");

        check(ResidualDragRules.nextSoleResidue(1200, 15, false, true) == 1200,
                "persistent sole residue does not wear off while walking");
        check(ResidualDragRules.nextSoleResidue(1200, 0, true, true) == 0
                && ResidualDragRules.nextSoleResidue(600, 3, true, true) == 0,
                "water or rain still clears persistent sole residue immediately");
        check(ResidualDragRules.nextSoleResidue(1200, 1, false, false) == 1115
                && ResidualDragRules.nextSoleResidue(1200, 15, false, false) == 0,
                "non-persistent mode preserves step depletion");

        check(ResidualDragRules.keepSoleCoating("glue", 1, 1200, true),
                "persistent mode retains sole-level glue coating");
        check(ResidualDragRules.keepSoleCoating("tar", 1, 1, true),
                "persistent mode retains sole-level tar coating while residue remains");
        check(!ResidualDragRules.keepSoleCoating("glue", 2, 1200, true),
                "higher coating levels still decay down to sole level");
        check(!ResidualDragRules.keepSoleCoating("glue", 0, 1200, true),
                "zero coating level is not retained");
        check(!ResidualDragRules.keepSoleCoating("glue", 1, 0, true),
                "sole coating stops retaining once sole residue is cleared");
        check(!ResidualDragRules.keepSoleCoating("mud", 1, 1200, true),
                "non-sticky mud coating decays naturally");
        check(!ResidualDragRules.keepSoleCoating("glue", 1, 1200, false),
                "non-persistent mode lets sole coating expire");
    }

    private static void close(double actual, double expected, String description) {
        check(Double.isFinite(actual) && Math.abs(actual - expected) < 1e-12,
                description + ": " + actual + " != " + expected);
    }

    private static void check(boolean condition, String description) {
        checks++;
        if (!condition) throw new AssertionError(description);
    }
}
