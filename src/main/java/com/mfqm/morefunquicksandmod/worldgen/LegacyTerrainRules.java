package com.mfqm.morefunquicksandmod.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure placement probabilities, biome classification, and terrain containment rules
 * for LegacyTerrainFeature; contains no Minecraft or config dependencies.
 */
public final class LegacyTerrainRules {
    public static final double DEFAULT_QUICKSAND_GEN_MULTIPLIER = 0.45;
    public static final double DEFAULT_WEB_NEST_GEN_MULTIPLIER = 0.25;
    public static final double MAX_GEN_MULTIPLIER = 4.0;

    /** Base pit roll inside LegacyTerrainFeature after the 1/3 placed_feature rarity filter. */
    public static final double BASE_PIT_CHANCE = 0.25;
    /** Base dense-web nest roll in forest/jungle biomes after the 1/3 placed_feature rarity filter. */
    public static final double BASE_WEB_NEST_CHANCE = 0.08;
    /** Base roll for jungle special structures (mucus blossom, bee hive, wax tree). */
    public static final double BASE_JUNGLE_FEATURE_CHANCE = 0.125;
    /** Base roll for subterranean sinking slime caves. */
    public static final double BASE_CAVE_SLIME_CHANCE = 1.0 / 6.0;

    /** Maximum permitted vertical surface relief across a pit and its 1-block rim. */
    public static final int MAX_SURFACE_RELIEF = 1;

    public record BiomeProfile(
            boolean swamp,
            boolean jungle,
            boolean dryDesert,
            boolean badlands,
            boolean cold,
            boolean forest,
            boolean wasteland) {}

    public record RimAssessment(boolean valid, int pitSurfaceY, int minSurfaceY, int maxSurfaceY) {
        public static final RimAssessment REJECTED = new RimAssessment(false, 0, 0, 0);
    }

    public static BiomeProfile classifyOverworldBiome(String biomePath) {
        String path = biomePath == null ? "" : biomePath.toLowerCase(Locale.ROOT);
        boolean swamp = path.contains("swamp") || path.contains("marsh") || path.contains("moor") || path.contains("bog");
        boolean jungle = path.contains("jungle") || path.contains("gardencia") || path.contains("rainforest");
        boolean badlands = path.contains("badlands") || path.contains("mesa");
        boolean dryDesert = !swamp && !badlands && (path.contains("desert") || path.contains("dune"));
        boolean cold = path.contains("snow") || path.contains("frozen") || path.contains("ice") || path.contains("taiga");
        boolean forest = path.contains("forest") || jungle;
        boolean wasteland = path.contains("wasteland");
        return new BiomeProfile(swamp, jungle, dryDesert, badlands, cold, forest, wasteland);
    }

    /**
     * Dry sandy deserts only host desert-appropriate quicksand/dry quicksand pits,
     * excluding muddy/clay/gravel/tar pits that clash with dunes.
     */
    public static boolean allowGenericOverworldPits(BiomeProfile profile) {
        return profile != null && !profile.dryDesert();
    }

    /** Brown and mineral clay belong in badlands or clay/swamp terrain, never dry sand dunes. */
    public static boolean allowBrownClayBiome(BiomeProfile profile) {
        return profile != null && !profile.dryDesert() && (profile.badlands() || profile.swamp());
    }

    public static double clampMultiplier(double multiplier) {
        if (Double.isNaN(multiplier) || multiplier <= 0.0) return 0.0;
        return Math.min(multiplier, MAX_GEN_MULTIPLIER);
    }

    public static double effectiveChance(double baseChance, double multiplier) {
        if (Double.isNaN(baseChance) || baseChance <= 0.0) return 0.0;
        double scaled = baseChance * clampMultiplier(multiplier);
        return Math.min(1.0, Math.max(0.0, scaled));
    }

    public static double pitChance(double quicksandMultiplier) {
        return effectiveChance(BASE_PIT_CHANCE, quicksandMultiplier);
    }

    public static double webNestChance(double webNestMultiplier) {
        return effectiveChance(BASE_WEB_NEST_CHANCE, webNestMultiplier);
    }

    public static double jungleFeatureChance(double quicksandMultiplier) {
        return effectiveChance(BASE_JUNGLE_FEATURE_CHANCE, quicksandMultiplier);
    }

    public static double caveSlimeChance(double quicksandMultiplier) {
        return effectiveChance(BASE_CAVE_SLIME_CHANCE, quicksandMultiplier);
    }

    public static boolean rollChance(double probability, double randomUnit) {
        if (Double.isNaN(probability) || probability <= 0.0) return false;
        if (probability >= 1.0) return true;
        return randomUnit >= 0.0 && randomUnit < probability;
    }

    /**
     * Evaluates whether a circular pit and its 1-block perimeter lie on sufficiently flat terrain
     * so the pit surface never protrudes above low rim ground or carves a cliff into a steep dune.
     */
    public static RimAssessment assessSurfaceRelief(
            int centerSurfaceY,
            List<Integer> interiorSurfaceYs,
            List<Integer> rimSurfaceYs) {
        if (interiorSurfaceYs == null || interiorSurfaceYs.isEmpty()
                || rimSurfaceYs == null || rimSurfaceYs.isEmpty()) {
            return RimAssessment.REJECTED;
        }
        int minY = centerSurfaceY;
        int maxY = centerSurfaceY;
        int minRimY = Integer.MAX_VALUE;
        for (Integer y : interiorSurfaceYs) {
            if (y == null) return RimAssessment.REJECTED;
            if (y < minY) minY = y;
            if (y > maxY) maxY = y;
        }
        for (Integer y : rimSurfaceYs) {
            if (y == null) return RimAssessment.REJECTED;
            if (y < minY) minY = y;
            if (y > maxY) maxY = y;
            if (y < minRimY) minRimY = y;
        }
        if (maxY - minY > MAX_SURFACE_RELIEF) {
            return RimAssessment.REJECTED;
        }
        int pitSurfaceY = Math.min(centerSurfaceY, minRimY);
        return new RimAssessment(true, pitSurfaceY, minY, maxY);
    }

    /** Helper listing the relative (dx, dz) interior cells of a circular pit. */
    public static List<int[]> interiorOffsets(int radius) {
        List<int[]> out = new ArrayList<>();
        int r2 = radius * radius;
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (x * x + z * z <= r2) {
                    out.add(new int[] {x, z});
                }
            }
        }
        return out;
    }

    /** Helper listing the relative (dx, dz) 1-block perimeter ring around a circular pit. */
    public static List<int[]> rimOffsets(int radius) {
        List<int[]> out = new ArrayList<>();
        int inner2 = radius * radius;
        int outer = radius + 1;
        int outer2 = outer * outer;
        for (int x = -outer; x <= outer; x++) {
            for (int z = -outer; z <= outer; z++) {
                int d2 = x * x + z * z;
                if (d2 > inner2 && d2 <= outer2) {
                    out.add(new int[] {x, z});
                }
            }
        }
        return out;
    }

    private LegacyTerrainRules() {}
}
