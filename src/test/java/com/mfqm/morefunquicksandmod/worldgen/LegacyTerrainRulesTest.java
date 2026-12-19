package com.mfqm.morefunquicksandmod.worldgen;

import java.util.ArrayList;
import java.util.List;

/** Standalone behavioral tests for LegacyTerrainRules; requires no Minecraft bootstrap. */
public final class LegacyTerrainRulesTest {
    private static int checks;

    public static void main(String[] args) {
        biomeClassificationAndDesertExclusions();
        probabilityScalingAndBounds();
        surfaceReliefAndSlopeRejection();
        System.out.println("LegacyTerrainRules: " + checks + " behavioral checks passed");
    }

    private static void biomeClassificationAndDesertExclusions() {
        var desert = LegacyTerrainRules.classifyOverworldBiome("desert");
        check(desert.dryDesert(), "desert must classify as dryDesert");
        check(!desert.badlands(), "desert must not classify as badlands");
        check(!LegacyTerrainRules.allowGenericOverworldPits(desert),
                "dry desert must exclude generic muddy/clay/gravel/tar pits");
        check(!LegacyTerrainRules.allowBrownClayBiome(desert),
                "dry desert must exclude brown/mineral clay pits");

        var dune = LegacyTerrainRules.classifyOverworldBiome("sand_dunes");
        check(dune.dryDesert(), "dune biome must classify as dryDesert");
        check(!LegacyTerrainRules.allowBrownClayBiome(dune), "dune biome must exclude brown clay");

        var badlands = LegacyTerrainRules.classifyOverworldBiome("eroded_badlands");
        check(badlands.badlands() && !badlands.dryDesert(), "badlands is distinct from dry sandy desert");
        check(LegacyTerrainRules.allowBrownClayBiome(badlands), "badlands may host brown/mineral clay");
        check(LegacyTerrainRules.allowGenericOverworldPits(badlands), "badlands allows generic pits");

        var swamp = LegacyTerrainRules.classifyOverworldBiome("mangrove_swamp");
        check(swamp.swamp() && !swamp.dryDesert(), "swamp classifies as swamp");
        check(LegacyTerrainRules.allowBrownClayBiome(swamp), "swamp may host brown clay");

        var plains = LegacyTerrainRules.classifyOverworldBiome("plains");
        check(LegacyTerrainRules.allowGenericOverworldPits(plains), "plains keeps generic land pits");
        check(!LegacyTerrainRules.allowBrownClayBiome(plains), "plains does not spawn desert/badlands brown clay");

        var jungle = LegacyTerrainRules.classifyOverworldBiome("bamboo_jungle");
        check(jungle.jungle() && jungle.forest(), "jungle remains both jungle and forest");
    }

    private static void probabilityScalingAndBounds() {
        double defaultPit = LegacyTerrainRules.pitChance(LegacyTerrainRules.DEFAULT_QUICKSAND_GEN_MULTIPLIER);
        double defaultWeb = LegacyTerrainRules.webNestChance(LegacyTerrainRules.DEFAULT_WEB_NEST_GEN_MULTIPLIER);
        check(defaultPit > 0.05 && defaultPit < 0.15,
                "default pit chance should be noticeably lower than legacy 1/3, got " + defaultPit);
        check(defaultWeb > 0.005 && defaultWeb < 0.03,
                "default dense-web chance should be dramatically lower than legacy 1/6, got " + defaultWeb);
        check(LegacyTerrainRules.pitChance(0.0) == 0.0, "zero multiplier disables pits");
        check(LegacyTerrainRules.webNestChance(0.0) == 0.0, "zero multiplier disables web nests");
        check(LegacyTerrainRules.pitChance(-1.0) == 0.0, "negative multiplier clamps to zero");
        check(LegacyTerrainRules.pitChance(Double.NaN) == 0.0, "NaN multiplier clamps to zero");
        check(LegacyTerrainRules.pitChance(4.0) == 1.0, "4x multiplier caps pit chance cleanly at 1.0");
        check(LegacyTerrainRules.pitChance(100.0) == 1.0, "huge multiplier caps cleanly at 1.0");
        check(!LegacyTerrainRules.rollChance(0.0, 0.0), "0 probability never triggers");
        check(LegacyTerrainRules.rollChance(1.0, 0.9999), "1 probability always triggers");
        check(LegacyTerrainRules.rollChance(0.25, 0.24) && !LegacyTerrainRules.rollChance(0.25, 0.25),
                "probability boundary matches standard [0, p) roll");
    }

    private static void surfaceReliefAndSlopeRejection() {
        List<Integer> flat = new ArrayList<>();
        for (int i = 0; i < 16; i++) flat.add(64);
        var flatOk = LegacyTerrainRules.assessSurfaceRelief(64, flat, flat);
        check(flatOk.valid() && flatOk.pitSurfaceY() == 64, "flat terrain accepted at center height");

        // Gentle 1-block step down on one side: pit lowers to rim min (63) so it never protrudes above ground
        List<Integer> gentleRim = new ArrayList<>(flat);
        gentleRim.set(0, 63);
        var gentleOk = LegacyTerrainRules.assessSurfaceRelief(64, flat, gentleRim);
        check(gentleOk.valid() && gentleOk.pitSurfaceY() == 63,
                "1-block gentle bank lowers pit surface to min rim height 63, got " + gentleOk);

        // Gentle 1-block rise on one side: accepted at center height 64
        List<Integer> gentleRise = new ArrayList<>(flat);
        gentleRise.set(0, 65);
        var riseOk = LegacyTerrainRules.assessSurfaceRelief(64, flat, gentleRise);
        check(riseOk.valid() && riseOk.pitSurfaceY() == 64,
                "1-block gentle rise keeps pit surface at 64");

        // 2-block dune slope across pit (63..65): rejected to prevent cliff carving & overhanging cylinders
        List<Integer> duneSlope = new ArrayList<>(flat);
        duneSlope.set(0, 63);
        duneSlope.set(1, 65);
        check(!LegacyTerrainRules.assessSurfaceRelief(64, flat, duneSlope).valid(),
                "2-block total relief across dune slope must be rejected");

        // Steep cliff drop (64 -> 62): rejected
        List<Integer> cliffDrop = new ArrayList<>(flat);
        cliffDrop.set(0, 62);
        check(!LegacyTerrainRules.assessSurfaceRelief(64, flat, cliffDrop).valid(),
                "steep cliff drop must be rejected");

        // Missing/unreadable surface column: rejected
        List<Integer> incomplete = new ArrayList<>(flat);
        incomplete.set(2, null);
        check(!LegacyTerrainRules.assessSurfaceRelief(64, flat, incomplete).valid(),
                "missing surface column must be rejected");

        // Interior and rim offsets are disjoint and non-empty
        var interior = LegacyTerrainRules.interiorOffsets(3);
        var rim = LegacyTerrainRules.rimOffsets(3);
        check(!interior.isEmpty() && !rim.isEmpty(), "interior and rim rings must be non-empty");
        for (int[] i : interior) {
            for (int[] r : rim) {
                check(!(i[0] == r[0] && i[1] == r[1]), "interior and rim cells must be disjoint");
            }
        }
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
