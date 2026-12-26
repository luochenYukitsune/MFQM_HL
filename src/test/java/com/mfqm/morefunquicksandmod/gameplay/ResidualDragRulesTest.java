package com.mfqm.morefunquicksandmod.gameplay;

import java.util.List;

/** Standalone behavioral tests for {@link ResidualDragRules}; no Minecraft bootstrap required. */
public final class ResidualDragRulesTest {
    private static int checks;

    public static void main(String[] args) {
        constantsAndStickyDetection();
        dragFactorScalingAndBounds();
        jumpReductionScalingAndBounds();
        soleResidueDepletion();
        System.out.println("ResidualDragRules: " + checks + " behavioral checks passed");
    }

    private static void constantsAndStickyDetection() {
        check(ResidualDragRules.MAX_SOLE_RESIDUE_TICKS == 1200, "max sole residue ticks");
        close(ResidualDragRules.STEP_DISTANCE, 0.7, "step distance");
        check(ResidualDragRules.STEP_DEPLETION_TICKS == 85, "step depletion ticks (~14 steps)");

        close(ResidualDragRules.baseDrag("sticky_board"), 0.42, "sticky_board base drag");
        close(ResidualDragRules.baseDrag("glue"), 0.38, "glue base drag");
        close(ResidualDragRules.baseDrag("dense_web"), 0.34, "dense_web base drag");
        close(ResidualDragRules.baseDrag("tar"), 0.24, "tar base drag");
        close(ResidualDragRules.baseDrag("honey"), 0.16, "honey base drag");
        close(ResidualDragRules.baseDrag("sinking_slime"), 0.14, "sinking_slime base drag");
        close(ResidualDragRules.baseDrag("mucus"), 0.14, "mucus base drag");

        check(ResidualDragRules.baseDrag("sticky_board") > ResidualDragRules.baseDrag("glue")
                && ResidualDragRules.baseDrag("glue") > ResidualDragRules.baseDrag("dense_web")
                && ResidualDragRules.baseDrag("dense_web") > ResidualDragRules.baseDrag("tar")
                && ResidualDragRules.baseDrag("tar") > ResidualDragRules.baseDrag("honey")
                && ResidualDragRules.baseDrag("honey") > ResidualDragRules.baseDrag("sinking_slime"),
                "base drag ordering penalizes boards, glue, and dense_web most strongly");

        for (String sticky : List.of("glue", "sticky_board", "dense_web", "tar", "honey", "sinking_slime", "mucus")) {
            check(ResidualDragRules.isStickyCoating(sticky), "sticky coating recognized: " + sticky);
            check(ResidualDragRules.baseJumpReduction(sticky) > 0.0, "sticky coating reduces jumps: " + sticky);
            check(!ResidualDragRules.clearsStickySole(sticky), "sticky coating does not clear sticky sole: " + sticky);
        }
        for (String nonSticky : List.of("mud", "quicksand", "mire", "bog", "acid", "", "unknown")) {
            close(ResidualDragRules.baseDrag(nonSticky), 0.0, "non-sticky base drag is zero: " + nonSticky);
            close(ResidualDragRules.baseJumpReduction(nonSticky), 0.0, "non-sticky jump reduction is zero: " + nonSticky);
            check(!ResidualDragRules.isStickyCoating(nonSticky), "non-sticky coating rejected: " + nonSticky);
        }
        check(ResidualDragRules.clearsStickySole("mud") && ResidualDragRules.clearsStickySole("quicksand"),
                "non-sticky sinking media clear prior sticky sole residue");
        check(!ResidualDragRules.clearsStickySole("sinking_rug") && !ResidualDragRules.clearsStickySole("") && !ResidualDragRules.clearsStickySole(null),
                "sinking_rug and empty/null do not clear sticky sole residue");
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
        close(ResidualDragRules.dragFactor("glue", 1200, 1.0, 0.0), 0.0, "zero material multiplier produces zero drag");
        close(ResidualDragRules.dragFactor("glue", 1200, 1.0, Double.NaN), 0.0, "NaN material multiplier produces zero drag");

        close(ResidualDragRules.dragFactor("sticky_board", 1200, 1.0), 0.42, "full board drag at default multiplier");
        close(ResidualDragRules.dragFactor("glue", 1200, 1.0), 0.38, "full glue drag at default multiplier");
        close(ResidualDragRules.dragFactor("tar", 1200, 1.0), 0.24, "full tar drag at default multiplier");
        close(ResidualDragRules.dragFactor("honey", 1200, 1.0), 0.16, "full honey drag at default multiplier");
        close(ResidualDragRules.dragFactor("sinking_slime", 1200, 1.0), 0.14, "full slime drag at default multiplier");

        // Per-material scaling multiplies independently with global multiplier
        close(ResidualDragRules.dragFactor("honey", 1200, 1.0, 2.0), 0.32, "material multiplier doubles honey drag");
        close(ResidualDragRules.dragFactor("glue", 600, 1.0), 0.19, "half residue ticks halve drag");
        close(ResidualDragRules.dragFactor("glue", 1, 1.0), 0.38 * 0.35, "minimal positive ticks clamp ratio to 0.35");
        close(ResidualDragRules.dragFactor("glue", 420, 1.0), 0.38 * 0.35, "420/1200 equals 0.35 floor");
        close(ResidualDragRules.dragFactor("glue", 5000, 1.0), 0.38, "excess ticks clamp ratio to 1.0");

        // Multiplier clamping and hard cap
        close(ResidualDragRules.dragFactor("glue", 1200, 2.0, 1.0), 0.76, "double multiplier gives 0.76 for glue");
        close(ResidualDragRules.dragFactor("glue", 1200, 5.0, 1.0), 0.76, "global multiplier above 2.0 clamps to 2.0");
        close(ResidualDragRules.dragFactor("sticky_board", 1200, 2.0, 3.0), ResidualDragRules.MAX_DRAG_FACTOR,
                "combined extreme multipliers clamp cleanly to MAX_DRAG_FACTOR");
    }

    private static void jumpReductionScalingAndBounds() {
        close(ResidualDragRules.jumpVelocityScale("mud", 1200, 1.0, 1.0), 1.0, "non-sticky does not reduce jump");
        close(ResidualDragRules.jumpVelocityScale("glue", 0, 1.0, 1.0), 1.0, "zero residue does not reduce jump");
        close(ResidualDragRules.jumpVelocityScale("glue", 1200, 0.0, 1.0), 1.0, "zero jump multiplier disables jump damping");
        close(ResidualDragRules.jumpVelocityScale("glue", 1200, 1.0, 0.0), 1.0, "zero material multiplier disables jump damping");

        double boardScale = ResidualDragRules.jumpVelocityScale("sticky_board", 1200, 1.0, 1.0);
        double glueScale = ResidualDragRules.jumpVelocityScale("glue", 1200, 1.0, 1.0);
        double tarScale = ResidualDragRules.jumpVelocityScale("tar", 1200, 1.0, 1.0);
        double honeyScale = ResidualDragRules.jumpVelocityScale("honey", 1200, 1.0, 1.0);
        double slimeScale = ResidualDragRules.jumpVelocityScale("sinking_slime", 1200, 1.0, 1.0);
        close(boardScale, 0.70, "sticky_board jump scale keeps jump well below 1-block ledge");
        close(glueScale, 0.74, "glue jump scale keeps jump below 1-block ledge");
        close(tarScale, 0.82, "tar jump scale");
        close(honeyScale, 0.89, "honey jump scale");
        close(slimeScale, 0.91, "slime jump scale");
        check(boardScale < glueScale && glueScale < tarScale && tarScale < honeyScale && honeyScale < slimeScale,
                "jump scale ordering matches material stickiness");

        // Cap at 1 - MAX_JUMP_REDUCTION = 0.25
        close(ResidualDragRules.jumpVelocityScale("sticky_board", 1200, 2.0, 3.0), 0.25,
                "extreme multipliers retain minimum 0.25 jump scale");

        // Horizontal jump takeoff damping
        close(ResidualDragRules.jumpHorizontalScale(0.0), 1.0, "zero drag leaves horizontal jump untouched");
        double boardHoriz = ResidualDragRules.jumpHorizontalScale(0.42);
        check(boardHoriz > 0.70 && boardHoriz < 0.75, "board drag dampens horizontal sprint-jump takeoff: " + boardHoriz);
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
