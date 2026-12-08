package com.mfqm.morefunquicksandmod.client;

public final class FootprintStrandStyleTest {
    private static int checks;

    public static void main(String[] args) {
        check(FootprintStrandStyle.supportsMaterial("glue"), "glue footprints pull sticky strands");
        check(FootprintStrandStyle.supportsMaterial("sticky_board"), "board footprints pull sticky strands");
        check(FootprintStrandStyle.supportsMaterial("tar"), "tar footprints pull sticky strands");
        check(FootprintStrandStyle.supportsMaterial("honey"), "honey footprints pull sticky strands");
        check(FootprintStrandStyle.supportsMaterial("sinking_slime"), "slime footprints pull sticky strands");
        check(!FootprintStrandStyle.supportsMaterial("mud"), "mud stays footprint-only without strands");
        check(!FootprintStrandStyle.supportsMaterial("quicksand"), "quicksand stays footprint-only without strands");

        check(FootprintStrandStyle.strandCount(1.0) == 4, "fresh residue pulls 4 short strands");
        check(FootprintStrandStyle.strandCount(0.5) == 3, "mid residue pulls 3 strands");
        check(FootprintStrandStyle.strandCount(0.1) == 2, "fading residue pulls 2 strands");
        check(FootprintStrandStyle.strandCount(0.0) == 0, "dry sole pulls no strands");

        check(FootprintStrandStyle.maxHorizontal(1.0) > FootprintStrandStyle.maxHorizontal(0.2),
                "fresher residue stretches farther horizontally");
        check(FootprintStrandStyle.maxVertical(1.0) > FootprintStrandStyle.maxVertical(0.2),
                "fresher residue stretches farther vertically");

        double footW = FootprintStrandStyle.footWidth(0.25, 1.0, 17, "glue");
        double rootW = FootprintStrandStyle.rootWidth(footW);
        check(footW > 0.0 && rootW >= footW * 1.8 && rootW <= footW * 2.01,
                "footprint strand root widens smoothly above foot width");

        double freshOpacity = FootprintStrandStyle.opacity(0.1, 0.1, 1.0, 0.0, "glue");
        double stretchedOpacity = FootprintStrandStyle.opacity(0.95, 0.1, 1.0, 0.0, "glue");
        check(freshOpacity > stretchedOpacity && stretchedOpacity > 0.0,
                "strands fade cleanly near max stretch");
        check(FootprintStrandStyle.opacity(1.2, 0.1, 1.0, 0.0, "glue") == 0.0,
                "strands disappear past max horizontal distance");
        check(FootprintStrandStyle.opacity(0.1, 0.1, 1.0, 1.0, "glue") == 0.0,
                "broken strands vanish at full recoil");

        check(!FootprintStrandStyle.shouldRetire(0.3, 0.2, 5, 1.0), "fresh nearby step remains active");
        check(FootprintStrandStyle.shouldRetire(0.3, 0.2, FootprintStrandStyle.MAX_ACTIVE_TICKS, 1.0),
                "old footprint anchor retires automatically");
        check(FootprintStrandStyle.shouldRetire(1.2, 0.2, 2, 1.0),
                "overstretched footprint anchor begins recoil");

        long stepSeedA = FootprintStrandStyle.stepSeed(68, true, 47846L);
        long stepSeedB = FootprintStrandStyle.stepSeed(68, false, 47846L);
        long stepSeedMin = FootprintStrandStyle.stepSeed(-1, true, Long.MIN_VALUE);
        long stepSeedMax = FootprintStrandStyle.stepSeed(Integer.MAX_VALUE, false, Long.MAX_VALUE);
        check(stepSeedA != stepSeedB && stepSeedMin != stepSeedMax,
                "stepSeed produces distinct finite seeds for arbitrary player IDs and game times");
        check(FootprintStrandStyle.rootOffset(stepSeedA, -1).length() > 0.0
                        && FootprintStrandStyle.rootOffset(stepSeedA, 999).length() > 0.0,
                "rootOffset safely wraps arbitrary strand indices");

        var mesh = WetAdhesiveStyle.tube(
                new CoatingVoxels.Vec(0, 0, 0),
                new CoatingVoxels.Vec(0.2, 0.35, 0.1),
                3,
                rootW,
                footW,
                42L,
                FootprintStrandStyle.rootVerticalLimit()
        );
        check(!mesh.isEmpty(), "footprint strand generates valid volumetric tube mesh");

        System.out.println("FootprintStrandStyle: " + checks + " behavioral checks passed");
    }

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
}
