package com.mfqm.morefunquicksandmod.worldgen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

/**
 * Pure placement quotas, support checks, hazard radii, and structure-specific exclusions
 * for sticky boards in vanilla structures; contains no Minecraft or config dependencies.
 */
public final class VanillaStructureBoardRules {
    public static final int HAZARD_RADIUS = 2;
    public static final int HAZARD_RADIUS_SQR = HAZARD_RADIUS * HAZARD_RADIUS;

    public enum StructureKind {
        JUNGLE_TEMPLE(0x4A554E474C45544DL, 2, 4, 100, 9),
        DESERT_PYRAMID(0x4445534552545059L, 2, 4, 100, 9),
        STRONGHOLD(0x5354524F4E47484CL, 8, 16, 100, 16),
        MINESHAFT(0x4D494E4553484146L, 6, 12, 100, 16),
        DUNGEON(0x44554E47454F4E53L, 1, 2, 40, 9);

        final long salt;
        final int minQuota;
        final int maxQuota;
        final int chancePercent;
        final int minDistSqr;

        StructureKind(long salt, int minQuota, int maxQuota, int chancePercent, int minDistSqr) {
            this.salt = salt;
            this.minQuota = minQuota;
            this.maxQuota = maxQuota;
            this.chancePercent = chancePercent;
            this.minDistSqr = minDistSqr;
        }
    }

    public enum StrongholdPieceRole {
        PORTAL_ROOM,
        STAIRS,
        FILLER,
        ROOM_OR_CORRIDOR
    }

    public record Pos(int x, int y, int z) {
        public int distSqr(Pos other) {
            int dx = x - other.x;
            int dy = y - other.y;
            int dz = z - other.z;
            return dx * dx + dy * dy + dz * dz;
        }

        public int horizontalDistSqr(Pos other) {
            int dx = x - other.x;
            int dz = z - other.z;
            return dx * dx + dz * dz;
        }
    }

    public record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public boolean contains(int x, int y, int z) {
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }

        public int centerX() {
            return Math.floorDiv(minX + maxX, 2);
        }

        public int centerY() {
            return Math.floorDiv(minY + maxY, 2);
        }

        public int centerZ() {
            return Math.floorDiv(minZ + maxZ, 2);
        }

        public Pos center() {
            return new Pos(centerX(), centerY(), centerZ());
        }
    }

    public record ChunkKey(int x, int z) {}

    public record PieceSlice(int index, Box box, ChunkKey targetChunk, boolean preferred) {}

    public record BlockSample(boolean air, boolean fullSturdySupport, boolean fluid, boolean blockEntity, String blockId) {}

    public static long mixSeed(long levelSeed, long originKey) {
        long z = levelSeed ^ originKey ^ 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public static int quota(StructureKind kind, long seed) {
        if (kind == null) return 0;
        return quota(kind, seed, kind.chancePercent, kind.minQuota, kind.maxQuota);
    }

    public static int quota(StructureKind kind, long seed, int chancePercent, int minQuota, int maxQuota) {
        if (kind == null) return 0;
        int clampedChance = Math.max(0, Math.min(100, chancePercent));
        int min = Math.max(0, minQuota);
        int max = Math.max(min, maxQuota);
        if (clampedChance <= 0 || max <= 0) return 0;
        long mixed = mixSeed(seed, kind.salt);
        if (clampedChance < 100 && Math.floorMod(mixed, 100) >= clampedChance) {
            return 0;
        }
        if (min == max) return min;
        int span = max - min + 1;
        return min + Math.floorMod(mixSeed(mixed, 0x51554F54414B4559L), span);
    }

    public static int minBoardDistanceSqr(StructureKind kind) {
        return kind == null ? 9 : kind.minDistSqr;
    }

    /** Deterministically decides whether a naturally generated board at pos starts concealed. */
    public static boolean shouldConcealBoard(long seed, Pos pos, int chancePercent) {
        int clamped = Math.max(0, Math.min(100, chancePercent));
        if (clamped <= 0) return false;
        if (clamped >= 100) return true;
        long posKey = pos == null ? 0L : ((((long) pos.x()) * 341873128712L)
                ^ (((long) pos.y()) * 132897987541L)
                ^ (((long) pos.z()) * 42317861L));
        long mixed = mixSeed(seed ^ 0x434F4E4345414C42L, posKey);
        return Math.floorMod(mixed, 100) < clamped;
    }

    public static String normalizeBlockPath(String id) {
        if (id == null) return "";
        int colon = id.indexOf(':');
        String raw = colon >= 0 ? id.substring(colon + 1) : id;
        return raw.toLowerCase(Locale.ROOT);
    }

    public static boolean isForbiddenSupportId(String id) {
        if (id == null || id.isBlank()) return true;
        String path = normalizeBlockPath(id);
        if (path.isEmpty() || isHazardBlockId(path)) return true;
        return switch (path) {
            case "ice", "packed_ice", "blue_ice", "frosted_ice",
                    "farmland", "rail", "sticky_board", "sandstone_trap",
                    "air", "cave_air", "void_air", "water", "lava" -> true;
            default -> path.endsWith("_stairs")
                    || path.endsWith("_slab")
                    || path.endsWith("_trapdoor")
                    || path.endsWith("_pressure_plate")
                    || path.endsWith("_rail");
        };
    }

    public static boolean isHazardBlockId(String id) {
        return isHazardBlockId(id, false);
    }

    public static boolean isHazardBlockId(String id, boolean allowAdjacentRails) {
        if (id == null || id.isBlank()) return false;
        String path = normalizeBlockPath(id);
        if (allowAdjacentRails && (path.equals("rail") || path.endsWith("_rail"))) {
            return false;
        }
        return switch (path) {
            case "redstone_wire", "tripwire", "tripwire_hook",
                    "dispenser", "dropper", "repeater", "comparator", "lever",
                    "tnt", "chest", "trapped_chest", "ender_chest",
                    "spawner", "trial_spawner",
                    "end_portal_frame", "end_portal",
                    "rail", "ladder", "sticky_board", "sandstone_trap" -> true;
            default -> path.endsWith("_pressure_plate")
                    || path.endsWith("_button")
                    || path.endsWith("_chest")
                    || path.endsWith("_rail");
        };
    }

    public static boolean isValidCell(boolean targetAir, boolean aboveAir, boolean supportFullSturdy,
                                      boolean supportFluid, boolean supportBlockEntity, String supportBlockId) {
        return targetAir && aboveAir
                && supportFullSturdy && !supportFluid && !supportBlockEntity
                && !isForbiddenSupportId(supportBlockId);
    }

    public static boolean hasNoNearbyHazards(Pos candidate, List<Pos> hazards) {
        if (candidate == null) return false;
        if (hazards == null || hazards.isEmpty()) return true;
        for (Pos hazard : hazards) {
            if (hazard != null && candidate.distSqr(hazard) <= HAZARD_RADIUS_SQR) return false;
        }
        return true;
    }

    public static boolean isSafeSpot(Pos pos, Function<Pos, BlockSample> world) {
        return isSafeSpot(pos, false, world);
    }

    public static boolean isSafeSpot(Pos pos, boolean allowAdjacentRails, Function<Pos, BlockSample> world) {
        if (pos == null || world == null) return false;
        BlockSample at = world.apply(pos);
        if (at == null || !at.air() || at.fluid()) return false;
        BlockSample above = world.apply(new Pos(pos.x(), pos.y() + 1, pos.z()));
        if (above == null || !above.air() || above.fluid()) return false;
        BlockSample below = world.apply(new Pos(pos.x(), pos.y() - 1, pos.z()));
        if (below == null || !isValidCell(true, true, below.fullSturdySupport(),
                below.fluid(), below.blockEntity(), below.blockId())) {
            return false;
        }
        for (int dx = -HAZARD_RADIUS; dx <= HAZARD_RADIUS; dx++) {
            for (int dy = -HAZARD_RADIUS; dy <= HAZARD_RADIUS; dy++) {
                for (int dz = -HAZARD_RADIUS; dz <= HAZARD_RADIUS; dz++) {
                    if (dx * dx + dy * dy + dz * dz > HAZARD_RADIUS_SQR) continue;
                    BlockSample neighbor = world.apply(new Pos(pos.x() + dx, pos.y() + dy, pos.z() + dz));
                    if (neighbor == null || isHazardBlockId(neighbor.blockId(), allowAdjacentRails)) return false;
                }
            }
        }
        return true;
    }

    /**
     * Avoids the 3x3 central terracotta shaft and any subterranean trap/treasure/cellar floor
     * below the main hall walking surface (piece bounding-box minY + 1).
     */
    public static boolean isDesertPyramidSafe(Pos candidate, Box pyramidBox) {
        if (candidate == null || pyramidBox == null) return false;
        int hallFloorAirY = pyramidBox.minY() + 1;
        if (candidate.y() < hallFloorAirY) return false;
        int centerX = pyramidBox.centerX();
        int centerZ = pyramidBox.centerZ();
        return Math.abs(candidate.x() - centerX) > 1 || Math.abs(candidate.z() - centerZ) > 1;
    }

    public static boolean isDesertPyramidPrimaryHall(Pos candidate, Box pyramidBox) {
        if (!isDesertPyramidSafe(candidate, pyramidBox)) return false;
        if (candidate.y() != pyramidBox.minY() + 1) return false;
        return candidate.x() >= pyramidBox.minX() + 3 && candidate.x() <= pyramidBox.maxX() - 3
                && candidate.z() >= pyramidBox.minZ() + 3 && candidate.z() <= pyramidBox.maxZ() - 3;
    }

    public static boolean isJungleTemplePrimaryFloor(Pos candidate, Box templeBox) {
        if (candidate == null || templeBox == null) return false;
        if (candidate.y() != templeBox.minY() + 1) return false;
        return candidate.x() >= templeBox.minX() + 2 && candidate.x() <= templeBox.maxX() - 2
                && candidate.z() >= templeBox.minZ() + 2 && candidate.z() <= templeBox.maxZ() - 2;
    }

    public static boolean isEligibleStrongholdRole(StrongholdPieceRole role) {
        return role == StrongholdPieceRole.ROOM_OR_CORRIDOR;
    }

    public static boolean isExcludedStrongholdPieceName(String pieceId) {
        if (pieceId == null || pieceId.isBlank()) return true;
        String path = normalizeBlockPath(pieceId);
        return switch (path) {
            case "stronghold_portal_room", "shpr",
                    "stronghold_stairs_down", "shsd",
                    "stronghold_straight_stairs_down", "shssd",
                    "stronghold_start", "shstart",
                    "stronghold_filler_corridor", "shfc" -> true;
            default -> path.contains("portal_room") || path.contains("stairs") || path.contains("filler");
        };
    }

    public static boolean isExcludedMineshaftPieceName(String pieceId) {
        if (pieceId == null || pieceId.isBlank()) return true;
        String path = normalizeBlockPath(pieceId);
        return path.equals("mine_shaft_stairs") || path.equals("msstairs") || path.contains("stairs");
    }

    public static Map<ChunkKey, Integer> allocateQuotaAcrossChunks(List<ChunkKey> chunks, int quota, long seed) {
        if (chunks == null || chunks.isEmpty() || quota <= 0) return Map.of();
        List<ChunkKey> ordered = new ArrayList<>(new LinkedHashSet<>(chunks));
        ordered.sort(Comparator.comparingInt(ChunkKey::x).thenComparingInt(ChunkKey::z));
        Collections.shuffle(ordered, new Random(mixSeed(seed, 0x4348554E4B414C4CL)));
        Map<ChunkKey, Integer> allocation = new LinkedHashMap<>();
        for (int i = 0; i < quota; i++) {
            ChunkKey chosen = ordered.get(i % ordered.size());
            allocation.merge(chosen, 1, Integer::sum);
        }
        return Map.copyOf(allocation);
    }

    public static List<PieceSlice> selectPieces(List<PieceSlice> eligible, int quota, int minDistSqr, long seed) {
        if (eligible == null || eligible.isEmpty() || quota <= 0) return List.of();
        List<PieceSlice> preferred = new ArrayList<>();
        List<PieceSlice> fallback = new ArrayList<>();
        for (PieceSlice slice : eligible) {
            if (slice == null) continue;
            if (slice.preferred()) preferred.add(slice);
            else fallback.add(slice);
        }
        Comparator<PieceSlice> byIndex = Comparator.comparingInt(PieceSlice::index);
        preferred.sort(byIndex);
        fallback.sort(byIndex);
        Random random = new Random(mixSeed(seed, 0x504945434553454CL));
        Collections.shuffle(preferred, random);
        Collections.shuffle(fallback, random);
        List<PieceSlice> ordered = new ArrayList<>(preferred.size() + fallback.size());
        ordered.addAll(preferred);
        ordered.addAll(fallback);

        List<PieceSlice> selected = new ArrayList<>();
        for (PieceSlice candidate : ordered) {
            Pos center = candidate.box().center();
            boolean tooClose = false;
            for (PieceSlice prior : selected) {
                if (center.distSqr(prior.box().center()) < minDistSqr) {
                    tooClose = true;
                    break;
                }
            }
            if (!tooClose) {
                selected.add(candidate);
                if (selected.size() >= quota) return List.copyOf(selected);
            }
        }
        // If pieces are densely packed, allow distinct pieces as long as we stay within quota.
        for (PieceSlice candidate : ordered) {
            if (!selected.contains(candidate)) {
                selected.add(candidate);
                if (selected.size() >= quota) break;
            }
        }
        return List.copyOf(selected);
    }

    /**
     * Distributes totalQuota across distinct pieces (1 or 2 boards per selected piece), targeting up to maxPairs doubles.
     */
    public static Map<Integer, Integer> allocatePieceQuotas(
            List<PieceSlice> eligible, int totalQuota, int minDistSqr, int maxPairs, long seed) {
        if (eligible == null || eligible.isEmpty() || totalQuota <= 0) return Map.of();
        int pairLimit = Math.max(0, Math.min(maxPairs, totalQuota / 2));
        int targetPairs = pairLimit == 0 ? 0 : Math.floorMod(mixSeed(seed, 0x50414952434F554EL), pairLimit + 1);
        int targetPieces = Math.max(1, totalQuota - targetPairs);
        List<PieceSlice> chosen = selectPieces(eligible, Math.min(targetPieces, eligible.size()), minDistSqr, seed);
        if (chosen.isEmpty()) return Map.of();

        Map<Integer, Integer> quotas = new LinkedHashMap<>();
        int assigned = 0;
        for (PieceSlice slice : chosen) {
            if (assigned >= totalQuota) break;
            quotas.put(slice.index(), 1);
            assigned++;
        }
        int remaining = totalQuota - assigned;
        while (remaining > 0) {
            boolean progressed = false;
            for (PieceSlice slice : chosen) {
                if (remaining <= 0) break;
                int current = quotas.getOrDefault(slice.index(), 0);
                if (current < 2) {
                    quotas.put(slice.index(), current + 1);
                    remaining--;
                    progressed = true;
                }
            }
            if (!progressed) {
                for (PieceSlice slice : chosen) {
                    if (remaining <= 0) break;
                    quotas.merge(slice.index(), 1, Integer::sum);
                    remaining--;
                }
            }
        }
        return Map.copyOf(quotas);
    }

    public static List<Pos> selectBoards(List<Pos> candidates, int quota, int minDistSqr, long seed) {
        return selectBoards(candidates, List.of(), quota, minDistSqr, seed);
    }

    public static List<Pos> selectBoards(List<Pos> candidates, List<Pos> existingBoards,
                                         int quota, int minDistSqr, long seed) {
        if (candidates == null || candidates.isEmpty() || quota <= 0) return List.of();
        List<Pos> ordered = new ArrayList<>(new LinkedHashSet<>(candidates));
        ordered.sort(Comparator.comparingInt(Pos::x).thenComparingInt(Pos::y).thenComparingInt(Pos::z));
        Collections.shuffle(ordered, new Random(mixSeed(seed, 0x4D46514D53424C53L)));

        List<Pos> selected = new ArrayList<>();
        for (Pos candidate : ordered) {
            if (candidate == null) continue;
            if (isSpacedFromAll(candidate, existingBoards, minDistSqr)
                    && isSpacedFromAll(candidate, selected, minDistSqr)) {
                selected.add(candidate);
                if (selected.size() >= quota) break;
            }
        }
        return List.copyOf(selected);
    }

    /**
     * Selects up to totalQuota boards prioritizing primaryCandidates before fallbackCandidates,
     * mixing single boards with occasional cardinal-adjacent 2-board pairs up to maxPairs.
     */
    public static List<Pos> selectBoardsWithClusters(
            List<Pos> primaryCandidates,
            List<Pos> fallbackCandidates,
            List<Pos> existingBoards,
            int totalQuota,
            int minClusterDistSqr,
            int maxPairs,
            long seed) {
        if (totalQuota <= 0) return List.of();
        List<Pos> primary = shuffleDistinct(primaryCandidates, mixSeed(seed, 0x5052494D4152594CL));
        List<Pos> fallback = shuffleDistinct(fallbackCandidates, mixSeed(seed, 0x46414C4C4241434BL));
        if (primary.isEmpty() && fallback.isEmpty()) return List.of();

        LinkedHashSet<Pos> primarySet = new LinkedHashSet<>(primary);
        LinkedHashSet<Pos> allValid = new LinkedHashSet<>(primarySet);
        allValid.addAll(fallback);

        List<Pos> ordered = new ArrayList<>(allValid.size());
        ordered.addAll(primary);
        for (Pos pos : fallback) {
            if (!primarySet.contains(pos)) ordered.add(pos);
        }

        List<Pos> selected = new ArrayList<>();
        LinkedHashSet<Pos> selectedSet = new LinkedHashSet<>();
        int pairsPlaced = 0;

        for (Pos candidate : ordered) {
            if (selected.size() >= totalQuota) break;
            if (selectedSet.contains(candidate)) continue;
            if (!isSpacedFromAll(candidate, existingBoards, minClusterDistSqr)
                    || !isSpacedFromAll(candidate, selected, minClusterDistSqr)) {
                continue;
            }
            selected.add(candidate);
            selectedSet.add(candidate);

            if (selected.size() < totalQuota && pairsPlaced < maxPairs) {
                long pairHash = mixSeed(seed, (((long) candidate.x()) * 341873128712L)
                        ^ (((long) candidate.y()) * 132897987541L)
                        ^ ((long) candidate.z()));
                if (Math.floorMod(pairHash, 100) < 45) {
                    Pos partner = pickPartner(candidate, primarySet, allValid, existingBoards, selected, selectedSet, minClusterDistSqr, pairHash);
                    if (partner != null) {
                        selected.add(partner);
                        selectedSet.add(partner);
                        pairsPlaced++;
                    }
                }
            }
        }
        return List.copyOf(selected);
    }

    private static List<Pos> shuffleDistinct(List<Pos> input, long seed) {
        if (input == null || input.isEmpty()) return List.of();
        List<Pos> ordered = new ArrayList<>();
        for (Pos pos : new LinkedHashSet<>(input)) {
            if (pos != null) ordered.add(pos);
        }
        ordered.sort(Comparator.comparingInt(Pos::x).thenComparingInt(Pos::y).thenComparingInt(Pos::z));
        Collections.shuffle(ordered, new Random(seed));
        return ordered;
    }

    private static Pos pickPartner(
            Pos anchor,
            LinkedHashSet<Pos> primarySet,
            LinkedHashSet<Pos> allValid,
            List<Pos> existingBoards,
            List<Pos> selected,
            LinkedHashSet<Pos> selectedSet,
            int minClusterDistSqr,
            long seed) {
        List<Pos> neighbors = new ArrayList<>(4);
        neighbors.add(new Pos(anchor.x() + 1, anchor.y(), anchor.z()));
        neighbors.add(new Pos(anchor.x() - 1, anchor.y(), anchor.z()));
        neighbors.add(new Pos(anchor.x(), anchor.y(), anchor.z() + 1));
        neighbors.add(new Pos(anchor.x(), anchor.y(), anchor.z() - 1));
        Collections.shuffle(neighbors, new Random(seed));

        for (int pass = 0; pass < 2; pass++) {
            boolean requirePrimary = pass == 0;
            for (Pos neighbor : neighbors) {
                if (!allValid.contains(neighbor) || selectedSet.contains(neighbor)) continue;
                if (requirePrimary && !primarySet.contains(neighbor)) continue;
                if (!isSpacedFromAll(neighbor, existingBoards, minClusterDistSqr)) continue;
                if (isSpacedExcluding(neighbor, selected, anchor, minClusterDistSqr)) {
                    return neighbor;
                }
            }
        }
        return null;
    }

    private static boolean isSpacedExcluding(Pos candidate, List<Pos> others, Pos excluded, int minDistSqr) {
        for (Pos other : others) {
            if (other == null || other.equals(excluded)) continue;
            if (candidate.distSqr(other) < minDistSqr) return false;
        }
        return true;
    }

    private static boolean isSpacedFromAll(Pos candidate, List<Pos> others, int minDistSqr) {
        if (others == null || others.isEmpty()) return true;
        for (Pos other : others) {
            if (other != null && candidate.distSqr(other) < minDistSqr) return false;
        }
        return true;
    }

    private VanillaStructureBoardRules() {}
}
