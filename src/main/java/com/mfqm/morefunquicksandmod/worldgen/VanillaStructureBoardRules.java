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
        JUNGLE_TEMPLE(0x4A554E474C45544DL, 1, 3, 100, 9),
        DESERT_PYRAMID(0x4445534552545059L, 1, 3, 100, 16),
        STRONGHOLD(0x5354524F4E47484CL, 1, 2, 100, 16),
        MINESHAFT(0x4D494E4553484146L, 1, 1, 25, 16),
        DUNGEON(0x44554E47454F4E53L, 1, 1, 35, 9);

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
        long mixed = mixSeed(seed, kind.salt);
        if (kind.chancePercent < 100 && Math.floorMod(mixed, 100) >= kind.chancePercent) {
            return 0;
        }
        if (kind.minQuota == kind.maxQuota) return kind.minQuota;
        int span = kind.maxQuota - kind.minQuota + 1;
        return kind.minQuota + Math.floorMod(mixSeed(mixed, 0x51554F54414B4559L), span);
    }

    public static int minBoardDistanceSqr(StructureKind kind) {
        return kind == null ? 9 : kind.minDistSqr;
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
        if (id == null || id.isBlank()) return false;
        String path = normalizeBlockPath(id);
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
                    if (neighbor == null || isHazardBlockId(neighbor.blockId())) return false;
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

    private static boolean isSpacedFromAll(Pos candidate, List<Pos> others, int minDistSqr) {
        if (others == null || others.isEmpty()) return true;
        for (Pos other : others) {
            if (other != null && candidate.distSqr(other) < minDistSqr) return false;
        }
        return true;
    }

    private VanillaStructureBoardRules() {}
}
