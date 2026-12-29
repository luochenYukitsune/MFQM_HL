package com.mfqm.morefunquicksandmod.gameplay;

import static com.mfqm.morefunquicksandmod.gameplay.StruggleFeedback.*;

import java.util.HashSet;
import java.util.List;

/** Behavioral tests run with Java 17+ and no Minecraft dependencies. */
public final class StruggleFeedbackTest {
    private static int checks;

    public static void main(String[] args) {
        testCategorization();
        testSurfaceParticleY();
        testStrugglePitch();
        testDepthAwareStruggleFeedback();
        testVolumeAndParticles();
        testTrappedMoveInterval();
        testTrappedMovePitch();
        testTrappedMoveVolume();
        testTrappedMoveParticleCount();
        testMovePostureFeedback();
        testRescuePullPitch();
        testSoleStepPitch();
        testCooldownReady();
        System.out.println("StruggleFeedback: " + checks + " assertions passed");
    }

    private static void testCategorization() {
        var seen = new HashSet<String>();
        assertCategory(seen, Category.STICKY_BOARD, List.of("sticky_board"));
        assertCategory(seen, Category.GLUE, List.of("glue"));
        assertCategory(seen, Category.ADHESIVE_RESIN, List.of(
                "tar", "honey", "wax", "sinking_slime", "mucus"
        ));
        assertCategory(seen, Category.DENSE_WEB, List.of("dense_web"));
        assertCategory(seen, Category.DRY_GRANULAR, List.of(
                "dry_quicksand", "quicksand", "soft_quicksand", "jungle_quicksand",
                "corrupted_sand", "soft_gravel", "soft_snow", "sinking_rug"
        ));
        assertCategory(seen, Category.MUD_CLAY, List.of(
                "mud", "bog", "morass", "wet_peat", "brown_clay", "mire",
                "moor", "sinking_clay", "slurry", "tangleroot_moss", "liquid_chocolate"
        ));
        assertCategory(seen, Category.LIQUID, List.of(
                "liquid_mire", "stable_liquid_mire", "sinky_liquid", "acid",
                "larvae", "swallowing_flesh", "vore_hole", "meat_hole"
        ));
        check(seen.size() == 35, "all 35 base materials (34 SinkingMaterial + sticky_board) categorized: " + seen.size());

        for (String color : List.of(
                "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
                "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black")) {
            String coloredGlue = color + "_glue";
            check(categorize(coloredGlue) == Category.GLUE, "colored glue categorizes as GLUE: " + coloredGlue);
            check(isGlue(coloredGlue), "isGlue matches colored glue: " + coloredGlue);
            check(isGlueOrBoard(coloredGlue), "isGlueOrBoard matches colored glue: " + coloredGlue);
        }

        check(isGlue("glue"), "isGlue matches base glue");
        check(!isGlue("sticky_board"), "isGlue rejects sticky_board");
        check(!isGlue("_glue"), "isGlue rejects empty-prefix _glue");
        check(!isGlue(null) && !isGlue(""), "isGlue rejects null and empty");

        check(isGlueOrBoard("glue"), "isGlueOrBoard matches glue");
        check(isGlueOrBoard("sticky_board"), "isGlueOrBoard matches sticky_board");
        check(!isGlueOrBoard("tar") && !isGlueOrBoard("mud") && !isGlueOrBoard(null), "isGlueOrBoard rejects non-glue/board");

        check(categorize(null) == Category.MUD_CLAY, "null falls back to MUD_CLAY");
        check(categorize("") == Category.MUD_CLAY, "empty falls back to MUD_CLAY");
        check(categorize("unknown_material") == Category.MUD_CLAY, "unknown falls back to MUD_CLAY");
        check(categorize("_glue") == Category.MUD_CLAY, "empty-prefix _glue falls back to MUD_CLAY");
    }

    private static void assertCategory(HashSet<String> seen, Category expected, List<String> ids) {
        for (String id : ids) {
            check(seen.add(id), "duplicate material in test table: " + id);
            check(categorize(id) == expected, "material " + id + " expected " + expected + " got " + categorize(id));
        }
    }

    private static void testSurfaceParticleY() {
        double y = 64.0;
        double h = 1.8;
        double zeroDepth = surfaceParticleY(y, 0.0, h);
        double boardDepth = surfaceParticleY(y, 0.08, h);
        double ankle = surfaceParticleY(y, 0.30, h);
        double waist = surfaceParticleY(y, 0.90, h);
        double chest = surfaceParticleY(y, 1.35, h);
        double submerged = surfaceParticleY(y, 2.40, h);

        close(zeroDepth, 64.08, "zero depth stays slightly above feet");
        close(boardDepth, 64.08, "sticky board shallow depth clamps to 0.08 above feet");
        close(ankle, 64.24, "ankle depth places particles near surface");
        close(waist, 64.84, "waist depth places particles near waist surface");
        close(chest, 65.29, "chest depth places particles near chest surface");
        close(submerged, 65.68, "submerged depth clamps near top of head");
        check(boardDepth < ankle && ankle < waist && waist < chest && chest < submerged,
                "surface particle Y rises monotonically with depth");

        double tiny = surfaceParticleY(y, 0.5, 0.10);
        close(tiny, 64.08, "tiny bounding box clamps cleanly without inverting bounds");

        for (double bad : new double[]{-1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            double badDepthResult = surfaceParticleY(y, bad, h);
            check(Double.isFinite(badDepthResult), "non-positive/non-finite depth returns finite Y: " + bad);
            close(badDepthResult, 64.08, "bad depth falls back safely: " + bad);

            double badHeightResult = surfaceParticleY(y, 0.9, bad);
            check(Double.isFinite(badHeightResult), "non-positive/non-finite height returns finite Y: " + bad);
            close(badHeightResult, 64.84, "bad height falls back to 1.8: " + bad);
        }
        close(surfaceParticleY(y, 0.9, 0.0), 64.84, "zero height falls back to 1.8");
        for (double badY : new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            double result = surfaceParticleY(badY, 0.5, h);
            check(Double.isFinite(result), "non-finite entityY returns finite Y: " + badY);
            close(result, 0.44, "non-finite entityY treats base as 0.0");
        }

        double maxTriple = surfaceParticleY(Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE);
        check(Double.isFinite(maxTriple), "Double.MAX_VALUE triple never overflows to Infinity: " + maxTriple);
        check(maxTriple == Double.MAX_VALUE, "Double.MAX_VALUE overflow falls back to safeEntityY: " + maxTriple);

        double largeTriple = surfaceParticleY(1.0e308, 1.0e308, 1.0e308);
        check(Double.isFinite(largeTriple), "1.0e308 triple never overflows to Infinity: " + largeTriple);
        check(largeTriple == 1.0e308, "1.0e308 overflow falls back to safeEntityY: " + largeTriple);

        double minEntityY = surfaceParticleY(-Double.MAX_VALUE, 1.0, 1.8);
        check(Double.isFinite(minEntityY), "-Double.MAX_VALUE entityY stays finite: " + minEntityY);

        double nanWithMax = surfaceParticleY(Double.NaN, Double.MAX_VALUE, Double.MAX_VALUE);
        check(Double.isFinite(nanWithMax), "NaN entityY with MAX_VALUE depth/height stays finite: " + nanWithMax);
    }

    private static void testStrugglePitch() {
        float prev = Float.NEGATIVE_INFINITY;
        for (double effort : new double[]{0.0, 0.25, 0.5, 0.75, 1.0}) {
            float p = strugglePitch(Category.STICKY_BOARD, effort, 0.5);
            check(Float.isFinite(p) && p > prev, "STICKY_BOARD pitch strictly increases with effort: " + effort);
            prev = p;
        }
        float low = strugglePitch(Category.STICKY_BOARD, 0.0, 0.5);
        float high = strugglePitch(Category.STICKY_BOARD, 1.0, 0.5);
        check(high - low >= 0.25F, "STICKY_BOARD pitch rises noticeably toward release: " + (high - low));

        for (Category cat : Category.values()) {
            for (double effort : new double[]{-1.0, 0.0, 0.5, 1.0, 2.5, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
                for (double rnd : new double[]{-0.5, 0.0, 0.5, 1.0, 2.0, Double.NaN, Double.POSITIVE_INFINITY}) {
                    float p = strugglePitch(cat, effort, rnd);
                    check(Float.isFinite(p) && p >= 0.5F && p <= 2.0F,
                            "pitch bounded and finite for " + cat + " effort=" + effort + " rnd=" + rnd + ": " + p);
                }
            }
        }
        close(strugglePitch(Category.STICKY_BOARD, Double.NaN, 0.5),
                strugglePitch(Category.STICKY_BOARD, 0.0, 0.5), "NaN effort clamps to 0.0");
        close(strugglePitch(Category.STICKY_BOARD, 5.0, 0.5),
                strugglePitch(Category.STICKY_BOARD, 1.0, 0.5), "effort > 1 clamps to 1.0");
        close(strugglePitch(Category.STICKY_BOARD, -2.0, 0.5),
                strugglePitch(Category.STICKY_BOARD, 0.0, 0.5), "effort < 0 clamps to 0.0");
        close(strugglePitch(Category.GLUE, 0.5, Double.NaN),
                strugglePitch(Category.GLUE, 0.5, 0.5), "NaN randomUnit falls back to neutral 0.5");
        close(strugglePitch(null, 0.5, 0.5),
                strugglePitch(Category.MUD_CLAY, 0.5, 0.5), "null category falls back to MUD_CLAY");
    }

    private static void testDepthAwareStruggleFeedback() {
        Category[] catsWithNull = new Category[Category.values().length + 1];
        System.arraycopy(Category.values(), 0, catsWithNull, 0, Category.values().length);
        catsWithNull[Category.values().length] = null;

        double[] badDepths = {-5.0, 0.0, 0.35, 0.85, 1.55, 10.0, Double.MAX_VALUE,
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        for (Category cat : catsWithNull) {
            float pShallow = strugglePitch(cat, 0.5, 0.20, 0.5);
            float pWaist = strugglePitch(cat, 0.5, 0.85, 0.5);
            float pSub = strugglePitch(cat, 0.5, 1.55, 0.5);
            close(pShallow, strugglePitch(cat, 0.5, 0.5),
                    "shallow depth <= 0.35 matches 3-arg strugglePitch for " + cat);
            if (cat == Category.STICKY_BOARD) {
                close(pWaist, pShallow, "STICKY_BOARD preserves effort pitch across depth");
                close(pSub, pShallow, "STICKY_BOARD preserves effort pitch at deep values");
            } else {
                check(pSub < pWaist && pWaist < pShallow,
                        "immersion media deepen pitch with depth for " + cat + ": " + pSub + " < " + pWaist + " < " + pShallow);
            }

            float vShallow = struggleVolume(cat, true, 0.20);
            float vMid = struggleVolume(cat, true, 0.70);
            float vDeep = struggleVolume(cat, true, 1.35);
            close(vShallow, struggleVolume(cat, true), "shallow depth matches 2-arg struggleVolume for " + cat);
            check(vShallow < vMid && vMid < vDeep && vDeep <= 0.60F,
                    "struggleVolume deepens smoothly with immersion for " + cat + ": " + vShallow + " < " + vMid + " < " + vDeep);
            check(struggleVolume(cat, true, 1.35) > struggleVolume(cat, false, 1.35),
                    "accepted struggle volume stays louder than jump volume at depth for " + cat);

            for (double depth : badDepths) {
                float p = strugglePitch(cat, 0.5, depth, 0.5);
                float pTired = strugglePitch(cat, 0.5, depth, 0.0, 0.5);
                float v = struggleVolume(cat, true, depth);
                float vJump = struggleVolume(cat, false, depth);
                check(Float.isFinite(p) && p >= 0.5F && p <= 2.0F,
                        "depth-aware strugglePitch bounded for " + cat + " depth=" + depth + ": " + p);
                check(Float.isFinite(pTired) && pTired >= 0.5F && pTired <= 2.0F && pTired <= p,
                        "stamina-aware strugglePitch bounded and heavier when tired for " + cat + " depth=" + depth);
                check(Float.isFinite(v) && v >= 0.15F && v <= 0.60F,
                        "depth-aware struggleVolume(true) bounded for " + cat + " depth=" + depth + ": " + v);
                check(Float.isFinite(vJump) && vJump >= 0.15F && vJump <= 0.60F && vJump < v,
                        "depth-aware struggleVolume(false) bounded and softer than press for " + cat + " depth=" + depth);
            }
            for (double badStamina : new double[]{-2.0, 0.0, 0.5, 1.0, 5.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
                float ps = strugglePitch(cat, Double.NaN, 0.9, badStamina, Double.NaN);
                check(Float.isFinite(ps) && ps >= 0.5F && ps <= 2.0F,
                        "5-arg strugglePitch handles non-finite/extreme stamina safely: " + cat + " s=" + badStamina);
            }
            close(strugglePitch(cat, 0.5, 0.8, 1.0, 0.5), strugglePitch(cat, 0.5, 0.8, 0.5),
                    "full stamina matches 4-arg strugglePitch for " + cat);
            close(strugglePitch(cat, 0.5, 0.8, Double.NaN, 0.5), strugglePitch(cat, 0.5, 0.8, 0.5),
                    "NaN stamina falls back to 1.0 for " + cat);
            check(strugglePitch(cat, 0.5, 0.8, 0.0, 0.5) < strugglePitch(cat, 0.5, 0.8, 1.0, 0.5),
                    "zero stamina weighs down strugglePitch for " + cat);
        }
        close(strugglePitch(null, 0.5, 1.2, 0.5), strugglePitch(Category.MUD_CLAY, 0.5, 1.2, 0.5),
                "null category depth-aware pitch delegates to MUD_CLAY");
        close(strugglePitch(null, 0.5, 1.2, 0.2, 0.5), strugglePitch(Category.MUD_CLAY, 0.5, 1.2, 0.2, 0.5),
                "null category 5-arg pitch delegates to MUD_CLAY");
        close(struggleVolume(null, true, 1.2), struggleVolume(Category.MUD_CLAY, true, 1.2),
                "null category depth-aware volume delegates to MUD_CLAY");
    }

    private static void testVolumeAndParticles() {
        for (Category cat : Category.values()) {
            float pressVol = struggleVolume(cat, true);
            float jumpVol = struggleVolume(cat, false);
            check(pressVol > jumpVol && jumpVol > 0.0F && pressVol <= 1.0F, "valid volume ordering for " + cat);
            int shallowPress = particleCount(cat, true, 0.1);
            int shallowJump = particleCount(cat, false, 0.1);
            int deepPress = particleCount(cat, true, 0.9);
            check(shallowPress >= shallowJump && shallowJump >= 1, "valid shallow particle counts for " + cat);
            check(deepPress > shallowPress, "deeper immersion emits more surface particles for " + cat);
        }
        check(particleCount(null, true, Double.NaN) >= 1, "null category and NaN depth safe for particleCount");
        check(struggleVolume(null, false) > 0.0F, "null category safe for struggleVolume");
    }

    private static void testTrappedMoveInterval() {
        check(trappedMoveInterval(Category.STICKY_BOARD) == 14L, "STICKY_BOARD interval == 14");
        check(trappedMoveInterval(Category.GLUE) == 15L, "GLUE interval == 15");
        check(trappedMoveInterval(Category.ADHESIVE_RESIN) == 16L, "ADHESIVE_RESIN interval == 16");
        check(trappedMoveInterval(Category.DENSE_WEB) == 13L, "DENSE_WEB interval == 13");
        check(trappedMoveInterval(Category.DRY_GRANULAR) == 15L, "DRY_GRANULAR interval == 15");
        check(trappedMoveInterval(Category.MUD_CLAY) == 16L, "MUD_CLAY interval == 16");
        check(trappedMoveInterval(Category.LIQUID) == 14L, "LIQUID interval == 14");
        check(trappedMoveInterval(null) == trappedMoveInterval(Category.MUD_CLAY),
                "null category falls back to MUD_CLAY interval");
        for (Category cat : Category.values()) {
            long interval = trappedMoveInterval(cat);
            check(interval >= 10L && interval <= 20L, "reasonable positive trappedMoveInterval for " + cat + ": " + interval);
        }
    }

    private static void testTrappedMovePitch() {
        float prev = Float.NEGATIVE_INFINITY;
        for (double effort : new double[]{0.0, 0.25, 0.5, 0.75, 1.0}) {
            float p = trappedMovePitch(Category.STICKY_BOARD, effort, 0.5);
            check(Float.isFinite(p) && p > prev,
                    "STICKY_BOARD trappedMovePitch strictly increases with effort: " + effort);
            prev = p;
        }
        float boardLow = trappedMovePitch(Category.STICKY_BOARD, 0.0, 0.5);
        float boardHigh = trappedMovePitch(Category.STICKY_BOARD, 1.0, 0.5);
        check(boardHigh - boardLow >= 0.20F,
                "STICKY_BOARD trappedMovePitch rises noticeably toward release: " + (boardHigh - boardLow));

        for (Category heavy : List.of(Category.STICKY_BOARD, Category.GLUE, Category.MUD_CLAY,
                Category.ADHESIVE_RESIN, Category.DRY_GRANULAR, Category.LIQUID)) {
            for (double effort : new double[]{0.0, 0.5, 1.0}) {
                float moveP = trappedMovePitch(heavy, effort, 0.5);
                float burstP = strugglePitch(heavy, effort, 0.5);
                check(moveP < burstP,
                        "trappedMovePitch is heavier/lower than strugglePitch for " + heavy + " at effort=" + effort
                                + ": " + moveP + " vs " + burstP);
            }
        }
        float webMove = trappedMovePitch(Category.DENSE_WEB, 0.5, 0.5);
        for (Category other : Category.values()) {
            if (other != Category.DENSE_WEB) {
                check(webMove > trappedMovePitch(other, 0.5, 0.5),
                        "DENSE_WEB trappedMovePitch is tauter/higher than " + other);
            }
        }

        double[] badEfforts = {-10.0, -1.0, 0.0, 0.5, 1.0, 2.5, 1.0e9,
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        double[] badUnits = {-1.0, 0.0, 0.5, 1.0, 2.0,
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        Category[] catsWithNull = new Category[Category.values().length + 1];
        System.arraycopy(Category.values(), 0, catsWithNull, 0, Category.values().length);
        catsWithNull[Category.values().length] = null;
        for (Category cat : catsWithNull) {
            for (double effort : badEfforts) {
                for (double rnd : badUnits) {
                    float p = trappedMovePitch(cat, effort, rnd);
                    check(Float.isFinite(p) && p >= 0.5F && p <= 2.0F,
                            "trappedMovePitch bounded and finite for " + cat + " effort=" + effort + " rnd=" + rnd + ": " + p);
                }
            }
        }
        close(trappedMovePitch(Category.STICKY_BOARD, Double.NaN, 0.5),
                trappedMovePitch(Category.STICKY_BOARD, 0.0, 0.5), "NaN effort clamps to 0.0");
        close(trappedMovePitch(Category.STICKY_BOARD, Double.POSITIVE_INFINITY, 0.5),
                trappedMovePitch(Category.STICKY_BOARD, 0.0, 0.5), "+Inf effort falls back to 0.0");
        close(trappedMovePitch(Category.STICKY_BOARD, Double.NEGATIVE_INFINITY, 0.5),
                trappedMovePitch(Category.STICKY_BOARD, 0.0, 0.5), "-Inf effort falls back to 0.0");
        close(trappedMovePitch(Category.STICKY_BOARD, 5.0, 0.5),
                trappedMovePitch(Category.STICKY_BOARD, 1.0, 0.5), "effort > 1 clamps to 1.0");
        close(trappedMovePitch(Category.STICKY_BOARD, -2.0, 0.5),
                trappedMovePitch(Category.STICKY_BOARD, 0.0, 0.5), "effort < 0 clamps to 0.0");
        close(trappedMovePitch(Category.GLUE, 0.5, Double.NaN),
                trappedMovePitch(Category.GLUE, 0.5, 0.5), "NaN randomUnit falls back to neutral 0.5");
        close(trappedMovePitch(Category.GLUE, 0.5, Double.POSITIVE_INFINITY),
                trappedMovePitch(Category.GLUE, 0.5, 0.5), "+Inf randomUnit falls back to neutral 0.5");
        close(trappedMovePitch(null, 0.5, 0.5),
                trappedMovePitch(Category.MUD_CLAY, 0.5, 0.5), "null category falls back to MUD_CLAY");
    }

    private static void testTrappedMoveVolume() {
        for (Category cat : Category.values()) {
            float shallow = trappedMoveVolume(cat, 0.08);
            float nearBoundary = trappedMoveVolume(cat, 0.49);
            float atBoundary = trappedMoveVolume(cat, 0.50);
            float deep = trappedMoveVolume(cat, 1.20);
            float pressVol = struggleVolume(cat, true);
            close(shallow, nearBoundary, "volume constant below depth 0.5 for " + cat);
            close(atBoundary, deep, "volume fuller at and above depth 0.5 for " + cat);
            check(deep > shallow, "deeper immersion increases trappedMoveVolume for " + cat);
            check(Float.isFinite(shallow) && shallow >= 0.18F && shallow <= 0.32F,
                    "shallow trappedMoveVolume in [0.18, 0.32] for " + cat + ": " + shallow);
            check(Float.isFinite(deep) && deep >= 0.18F && deep <= 0.32F,
                    "deep trappedMoveVolume in [0.18, 0.32] for " + cat + ": " + deep);
            check(deep < pressVol && shallow < pressVol,
                    "trappedMoveVolume always softer than struggleVolume(cat, true) for " + cat);
        }
        close(trappedMoveVolume(null, 0.1), trappedMoveVolume(Category.MUD_CLAY, 0.1),
                "null category falls back to MUD_CLAY shallow volume");
        close(trappedMoveVolume(null, 0.8), trappedMoveVolume(Category.MUD_CLAY, 0.8),
                "null category falls back to MUD_CLAY deep volume");
        for (double badDepth : new double[]{-5.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            float vol = trappedMoveVolume(Category.GLUE, badDepth);
            check(Float.isFinite(vol) && vol >= 0.18F && vol <= 0.32F,
                    "trappedMoveVolume handles bad depth safely: " + badDepth + " -> " + vol);
            close(vol, trappedMoveVolume(Category.GLUE, 0.0), "bad depth falls back to shallow volume: " + badDepth);
        }
        float huge = trappedMoveVolume(Category.GLUE, Double.MAX_VALUE);
        close(huge, trappedMoveVolume(Category.GLUE, 1.0), "extreme finite depth uses deep volume");
    }

    private static void testTrappedMoveParticleCount() {
        for (Category cat : Category.values()) {
            int shallow = trappedMoveParticleCount(cat, 0.1);
            int belowThreshold = trappedMoveParticleCount(cat, 0.59);
            int atThreshold = trappedMoveParticleCount(cat, 0.60);
            int deep = trappedMoveParticleCount(cat, 1.5);
            check(shallow >= 1 && shallow <= 2,
                    "shallow trappedMoveParticleCount in 1..2 for " + cat + ": " + shallow);
            check(shallow == belowThreshold, "particle count stable below depth 0.6 for " + cat);
            check(atThreshold == shallow + 1 && deep == shallow + 1,
                    "particle count adds +1 at depth >= 0.6 for " + cat);
            check(shallow <= particleCount(cat, true, 0.1),
                    "shallow trappedMoveParticleCount <= particleCount(cat, true) for " + cat);
            check(deep <= particleCount(cat, true, 1.5),
                    "deep trappedMoveParticleCount <= particleCount(cat, true) for " + cat);
        }
        check(trappedMoveParticleCount(null, 0.2) == trappedMoveParticleCount(Category.MUD_CLAY, 0.2),
                "null category shallow particle count falls back to MUD_CLAY");
        check(trappedMoveParticleCount(null, 0.8) == trappedMoveParticleCount(Category.MUD_CLAY, 0.8),
                "null category deep particle count falls back to MUD_CLAY");
        for (double badDepth : new double[]{-2.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            int count = trappedMoveParticleCount(Category.MUD_CLAY, badDepth);
            check(count == trappedMoveParticleCount(Category.MUD_CLAY, 0.0) && count >= 1,
                    "bad depth falls back safely for trappedMoveParticleCount: " + badDepth);
        }
        check(trappedMoveParticleCount(Category.MUD_CLAY, Double.MAX_VALUE)
                == trappedMoveParticleCount(Category.MUD_CLAY, 1.0),
                "extreme finite depth uses deep particle count");
    }

    private static void testMovePostureFeedback() {
        Category[] catsWithNull = new Category[Category.values().length + 1];
        System.arraycopy(Category.values(), 0, catsWithNull, 0, Category.values().length);
        catsWithNull[Category.values().length] = null;

        MovePosture[] posturesWithNull = new MovePosture[MovePosture.values().length + 1];
        System.arraycopy(MovePosture.values(), 0, posturesWithNull, 0, MovePosture.values().length);
        posturesWithNull[MovePosture.values().length] = null;

        double[] sampleEfforts = {-2.0, 0.0, 0.5, 1.0, 3.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        double[] sampleUnits = {-1.0, 0.0, 0.5, 1.0, 2.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        double[] sampleDepths = {-3.0, 0.0, 0.08, 0.49, 0.50, 0.59, 0.60, 1.4, Double.MAX_VALUE,
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};

        for (Category cat : catsWithNull) {
            long normalInt = trappedMoveInterval(cat, MovePosture.NORMAL);
            long sprintInt = trappedMoveInterval(cat, MovePosture.SPRINTING);
            long crouchInt = trappedMoveInterval(cat, MovePosture.CROUCHING);
            long jumpInt = trappedMoveInterval(cat, MovePosture.JUMP_STRAIN);
            long nullPostureInt = trappedMoveInterval(cat, null);

            check(normalInt == trappedMoveInterval(cat),
                    "NORMAL trappedMoveInterval matches 1-arg overload for " + cat);
            check(nullPostureInt == normalInt,
                    "null posture trappedMoveInterval falls back to NORMAL for " + cat);
            check(sprintInt >= 8L && sprintInt < normalInt,
                    "SPRINTING interval faster and >= 8 for " + cat + ": " + sprintInt + " vs " + normalInt);
            check(jumpInt >= 10L && jumpInt < normalInt && jumpInt == Math.max(10L, normalInt - 2L),
                    "JUMP_STRAIN interval crisp upward cadence for " + cat + ": " + jumpInt);
            check(crouchInt > normalInt && crouchInt == Math.round(normalInt * 1.28),
                    "CROUCHING interval slower braced cadence for " + cat + ": " + crouchInt);
            check(sprintInt < jumpInt && jumpInt < normalInt && normalInt < crouchInt,
                    "interval ordering SPRINTING < JUMP_STRAIN < NORMAL < CROUCHING for " + cat);

            for (double effort : new double[]{0.0, 0.5, 1.0}) {
                for (double unit : new double[]{0.0, 0.5, 1.0}) {
                    float pNorm = trappedMovePitch(cat, effort, unit, MovePosture.NORMAL);
                    float pSprint = trappedMovePitch(cat, effort, unit, MovePosture.SPRINTING);
                    float pCrouch = trappedMovePitch(cat, effort, unit, MovePosture.CROUCHING);
                    float pJump = trappedMovePitch(cat, effort, unit, MovePosture.JUMP_STRAIN);
                    float pNull = trappedMovePitch(cat, effort, unit, null);

                    close(pNorm, trappedMovePitch(cat, effort, unit),
                            "NORMAL trappedMovePitch matches 3-arg overload for " + cat);
                    close(pNull, pNorm, "null posture trappedMovePitch falls back to NORMAL for " + cat);
                    close(pSprint - pNorm, 0.08, "SPRINTING pitch adds +0.08F for " + cat);
                    close(pNorm - pCrouch, 0.08, "CROUCHING pitch subtracts -0.08F for " + cat);
                    close(pJump - pNorm, 0.10, "JUMP_STRAIN pitch adds +0.10F for " + cat);
                    check(pCrouch < pNorm && pNorm < pSprint && pSprint < pJump,
                            "pitch ordering CROUCHING < NORMAL < SPRINTING < JUMP_STRAIN for " + cat);
                }
            }

            for (MovePosture posture : posturesWithNull) {
                for (double effort : sampleEfforts) {
                    for (double unit : sampleUnits) {
                        float p = trappedMovePitch(cat, effort, unit, posture);
                        check(Float.isFinite(p) && p >= 0.5F && p <= 2.0F,
                                "trappedMovePitch bounded [0.5, 2.0] for " + cat + "/" + posture
                                        + " effort=" + effort + " rnd=" + unit + ": " + p);
                    }
                }
                for (double depth : sampleDepths) {
                    float v = trappedMoveVolume(cat, depth, posture);
                    check(Float.isFinite(v) && v >= 0.12F && v <= 0.36F,
                            "trappedMoveVolume bounded [0.12, 0.36] for " + cat + "/" + posture
                                    + " depth=" + depth + ": " + v);
                    int c = trappedMoveParticleCount(cat, depth, posture);
                    check(c >= 1 && c <= 4,
                            "trappedMoveParticleCount bounded 1..4 for " + cat + "/" + posture
                                    + " depth=" + depth + ": " + c);
                }
            }

            for (double depth : new double[]{0.08, 0.49, 0.50, 0.59, 0.60, 1.20}) {
                float vNorm = trappedMoveVolume(cat, depth, MovePosture.NORMAL);
                float vSprint = trappedMoveVolume(cat, depth, MovePosture.SPRINTING);
                float vCrouch = trappedMoveVolume(cat, depth, MovePosture.CROUCHING);
                float vJump = trappedMoveVolume(cat, depth, MovePosture.JUMP_STRAIN);
                float vNull = trappedMoveVolume(cat, depth, null);

                close(vNorm, trappedMoveVolume(cat, depth),
                        "NORMAL trappedMoveVolume matches 2-arg overload for " + cat + " depth=" + depth);
                close(vNull, vNorm, "null posture trappedMoveVolume falls back to NORMAL for " + cat);
                check(vCrouch < vNorm && vNorm < vJump && vJump < vSprint,
                        "volume ordering CROUCHING < NORMAL < JUMP_STRAIN < SPRINTING for " + cat + " depth=" + depth);
                check(vSprint <= 0.36F && vCrouch >= 0.12F,
                        "volume bounds respected for " + cat + " depth=" + depth);

                int cNorm = trappedMoveParticleCount(cat, depth, MovePosture.NORMAL);
                int cSprint = trappedMoveParticleCount(cat, depth, MovePosture.SPRINTING);
                int cCrouch = trappedMoveParticleCount(cat, depth, MovePosture.CROUCHING);
                int cJump = trappedMoveParticleCount(cat, depth, MovePosture.JUMP_STRAIN);
                int cNull = trappedMoveParticleCount(cat, depth, null);

                check(cNorm == trappedMoveParticleCount(cat, depth),
                        "NORMAL trappedMoveParticleCount matches 2-arg overload for " + cat + " depth=" + depth);
                check(cNull == cNorm, "null posture particle count falls back to NORMAL for " + cat);
                check(cJump == cNorm, "JUMP_STRAIN particle count matches base for " + cat + " depth=" + depth);
                check(cSprint == Math.min(4, cNorm + 1) && cSprint <= 4,
                        "SPRINTING particle count adds +1 capped at 4 for " + cat + " depth=" + depth);
                check(cCrouch == Math.max(1, cNorm - 1) && cCrouch >= 1,
                        "CROUCHING particle count reduces by 1 floored at 1 for " + cat + " depth=" + depth);
            }
        }

        // Verify STICKY_BOARD pitch rises monotonically with effort for every MovePosture.
        for (MovePosture posture : MovePosture.values()) {
            float prev = Float.NEGATIVE_INFINITY;
            for (double effort : new double[]{0.0, 0.25, 0.5, 0.75, 1.0}) {
                float p = trappedMovePitch(Category.STICKY_BOARD, effort, 0.5, posture);
                check(Float.isFinite(p) && p > prev,
                        "STICKY_BOARD trappedMovePitch increases with effort for " + posture + " at " + effort);
                prev = p;
            }
        }

        // Verify null category delegates to MUD_CLAY for all postures.
        for (MovePosture posture : MovePosture.values()) {
            check(trappedMoveInterval(null, posture) == trappedMoveInterval(Category.MUD_CLAY, posture),
                    "null category interval falls back to MUD_CLAY for " + posture);
            close(trappedMovePitch(null, 0.5, 0.5, posture),
                    trappedMovePitch(Category.MUD_CLAY, 0.5, 0.5, posture),
                    "null category pitch falls back to MUD_CLAY for " + posture);
            close(trappedMoveVolume(null, 0.8, posture),
                    trappedMoveVolume(Category.MUD_CLAY, 0.8, posture),
                    "null category volume falls back to MUD_CLAY for " + posture);
            check(trappedMoveParticleCount(null, 0.8, posture) == trappedMoveParticleCount(Category.MUD_CLAY, 0.8, posture),
                    "null category particle count falls back to MUD_CLAY for " + posture);
        }
    }

    private static void testRescuePullPitch() {
        double[] units = {-5.0, -0.1, 0.0, 0.25, 0.5, 0.75, 1.0, 1.5, 100.0,
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        Category[] catsWithNull = new Category[Category.values().length + 1];
        System.arraycopy(Category.values(), 0, catsWithNull, 0, Category.values().length);
        catsWithNull[Category.values().length] = null;

        for (Category cat : catsWithNull) {
            for (double unit : units) {
                float p = rescuePullPitch(cat, unit);
                check(Float.isFinite(p) && p >= 0.85F && p <= 1.35F,
                        "rescuePullPitch finite and in [0.85, 1.35] for " + cat + " unit=" + unit + ": " + p);
            }
            float p0 = rescuePullPitch(cat, 0.0);
            float pMid = rescuePullPitch(cat, 0.5);
            float p1 = rescuePullPitch(cat, 1.0);
            check(p0 < pMid && pMid < p1,
                    "rescuePullPitch increases with randomUnit for " + cat + ": " + p0 + " < " + pMid + " < " + p1);
            close(rescuePullPitch(cat, -2.0), p0, "negative randomUnit clamps to 0.0 for " + cat);
            close(rescuePullPitch(cat, 5.0), p1, "randomUnit > 1 clamps to 1.0 for " + cat);
            close(rescuePullPitch(cat, Double.NaN), pMid, "NaN randomUnit falls back to 0.5 for " + cat);
            close(rescuePullPitch(cat, Double.POSITIVE_INFINITY), pMid, "+Inf randomUnit falls back to 0.5 for " + cat);
            close(rescuePullPitch(cat, Double.NEGATIVE_INFINITY), pMid, "-Inf randomUnit falls back to 0.5 for " + cat);
        }
        close(rescuePullPitch(null, 0.5), rescuePullPitch(Category.MUD_CLAY, 0.5),
                "null category rescuePullPitch falls back to MUD_CLAY");
        check(rescuePullPitch(Category.DENSE_WEB, 0.5) > rescuePullPitch(Category.ADHESIVE_RESIN, 0.5),
                "DENSE_WEB rescue pull pitch is crisper/higher than thick ADHESIVE_RESIN");
    }

    private static void testSoleStepPitch() {
        float full = soleStepPitch(1200, 1200, 0.5);
        float half = soleStepPitch(600, 1200, 0.5);
        float low = soleStepPitch(100, 1200, 0.5);
        float empty = soleStepPitch(0, 1200, 0.5);
        check(full < half && half < low && low < empty,
                "soleStepPitch rises monotonically as residue decays: " + full + " < " + half + " < " + low + " < " + empty);
        check(empty - full >= 0.25F, "soleStepPitch noticeably lighter when depleted: " + (empty - full));
        close(soleStepPitch(-50, 1200, 0.5), empty, "negative remainingSteps clamps to 0");
        close(soleStepPitch(5000, 1200, 0.5), full, "remainingSteps above max clamps to max");
        close(soleStepPitch(5, 0, 0.5), empty, "zero maxSteps treated as fully decayed");
        close(soleStepPitch(5, -10, 0.5), empty, "negative maxSteps treated as fully decayed");
        close(soleStepPitch(600, 1200, Double.NaN), half, "NaN randomUnit falls back to neutral 0.5");
    }

    private static void testCooldownReady() {
        check(cooldownReady(Long.MIN_VALUE, 0L, 18L), "Long.MIN_VALUE sentinel is always ready at tick 0");
        check(cooldownReady(Long.MIN_VALUE, Long.MAX_VALUE, 18L), "Long.MIN_VALUE sentinel is ready at max tick");
        check(!cooldownReady(100L, 100L, 18L), "same tick is not ready");
        check(!cooldownReady(100L, 117L, 18L), "minInterval - 1 is not ready");
        check(cooldownReady(100L, 118L, 18L), "exact minInterval boundary is ready");
        check(cooldownReady(100L, 150L, 18L), "beyond minInterval is ready");
        check(cooldownReady(100L, 99L, 18L), "negative time jump (now < last) resets readiness");
        check(cooldownReady(1000L, 0L, 18L), "world clock reset (now=0 < last=1000) never locks out");
        check(cooldownReady(100L, 100L, 0L), "zero minInterval is always ready");
        check(cooldownReady(100L, 100L, -5L), "negative minInterval is always ready");
        check(cooldownReady(Long.MAX_VALUE - 18L, Long.MAX_VALUE, 18L), "large clock exact boundary is ready");
        check(!cooldownReady(Long.MAX_VALUE - 17L, Long.MAX_VALUE, 18L), "large clock before boundary is not ready");
        check(cooldownReady(-10L, Long.MAX_VALUE, 18L), "signed subtraction overflow case handled safely");

        // Mutual audio cooldown boundaries (6L rescue mutual guard, 10L rescue/tether/sole-step guard, 12L glue move guard).
        check(!cooldownReady(200L, 200L, 6L), "same-tick 0ms entry/audio blocked by 6L rescue mutual guard");
        check(!cooldownReady(200L, 205L, 6L), "5 ticks elapsed blocked by 6L rescue mutual guard");
        check(cooldownReady(200L, 206L, 6L), "exact 6L boundary ready for rescue mutual guard");
        check(!cooldownReady(200L, 200L, 10L), "same-tick 0ms blocked by 10L mutual guard");
        check(!cooldownReady(200L, 209L, 10L), "9 ticks elapsed blocked by 10L mutual guard");
        check(cooldownReady(200L, 210L, 10L), "exact 10L boundary ready for rescue/tether/sole-step guard");
        check(!cooldownReady(200L, 211L, 12L), "11 ticks elapsed blocked by 12L glue move guard");
        check(cooldownReady(200L, 212L, 12L), "exact 12L boundary ready for glue move guard");
    }

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }

    private static void close(double actual, double expected, String message) {
        check(Math.abs(actual - expected) < 1e-6, message + ": " + actual + " != " + expected);
    }
}
