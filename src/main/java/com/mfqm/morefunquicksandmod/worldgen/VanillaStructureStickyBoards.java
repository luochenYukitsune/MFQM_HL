package com.mfqm.morefunquicksandmod.worldgen;

import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.block.StickyBoardBlock;
import com.mfqm.morefunquicksandmod.worldgen.VanillaStructureBoardRules.Box;
import com.mfqm.morefunquicksandmod.worldgen.VanillaStructureBoardRules.ChunkKey;
import com.mfqm.morefunquicksandmod.worldgen.VanillaStructureBoardRules.PieceSlice;
import com.mfqm.morefunquicksandmod.worldgen.VanillaStructureBoardRules.Pos;
import com.mfqm.morefunquicksandmod.worldgen.VanillaStructureBoardRules.StructureKind;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AbstractChestBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SpawnerBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

/** Post-generation safe placement of sticky boards inside vanilla Overworld structures and dungeons. */
public final class VanillaStructureStickyBoards {
    private static final int CEILING_MIN_OFFSET = 2;
    private static final int CEILING_MAX_OFFSET = 10;

    /** Invoked at the tail of {@link StructureStart#placeInChunk} for both worldgen and {@code /place structure}. */
    public static void onStructurePlaced(
            StructureStart start, WorldGenLevel level, BoundingBox chunkBox, ChunkPos chunkPos) {
        if (start == null || !start.isValid() || level == null || chunkBox == null || chunkPos == null) return;
        ServerLevel serverLevel = level.getLevel();
        if (!serverLevel.dimension().equals(Level.OVERWORLD)) return;

        boolean configured = ModConfig.SERVER_SPEC.isLoaded();
        if (configured && !ModConfig.SERVER.genStickyBoards.get()) return;

        boolean genJungle = !configured || ModConfig.SERVER.genJungleTempleStickyBoards.get();
        boolean genDesert = !configured || ModConfig.SERVER.genDesertPyramidStickyBoards.get();
        boolean genStronghold = !configured || ModConfig.SERVER.genStrongholdStickyBoards.get();
        boolean genMineshaft = !configured || ModConfig.SERVER.genMineshaftDungeonStickyBoards.get();
        if (!genJungle && !genDesert && !genStronghold && !genMineshaft) return;

        Map<Structure, StructureKind> targets = resolveTargetStructures(serverLevel, genJungle, genDesert, genStronghold, genMineshaft);
        StructureKind kind = targets.get(start.getStructure());
        if (kind == null) return;

        BlockPos startPos = start.getChunkPos().getWorldPosition();
        long seed = VanillaStructureBoardRules.mixSeed(serverLevel.getSeed(), startPos.asLong());
        int quota = configuredQuota(kind, seed, configured);
        if (quota <= 0) return;

        int minDistSqr = VanillaStructureBoardRules.minBoardDistanceSqr(kind);
        if (kind == StructureKind.JUNGLE_TEMPLE || kind == StructureKind.DESERT_PYRAMID) {
            placeSinglePieceTemple(level, chunkBox, chunkPos, start, kind, seed, quota, minDistSqr);
        } else {
            placeMultiPieceStructure(level, chunkBox, chunkPos, start, kind, seed, quota, minDistSqr);
        }
    }

    /** Places sticky boards in standalone vanilla cobblestone dungeons detected in newly loaded chunks. */
    public static void placeDungeons(ServerLevel level, ChunkPos chunk) {
        if (!level.dimension().equals(Level.OVERWORLD)) return;
        boolean configured = ModConfig.SERVER_SPEC.isLoaded();
        if (configured && !ModConfig.SERVER.genStickyBoards.get()) return;
        if (configured && !ModConfig.SERVER.genMineshaftDungeonStickyBoards.get()) return;

        LevelChunk loadedChunk = level.getChunkSource().getChunkNow(chunk.x, chunk.z);
        if (loadedChunk == null) return;

        List<BlockPos> spawners = new ArrayList<>();
        for (Map.Entry<BlockPos, BlockEntity> entry : loadedChunk.getBlockEntities().entrySet()) {
            if (entry.getValue() instanceof SpawnerBlockEntity) {
                spawners.add(entry.getKey().immutable());
            }
        }
        if (spawners.isEmpty()) return;
        spawners.sort(Comparator.comparingLong(BlockPos::asLong));

        List<Pos> placedInChunk = new ArrayList<>();
        int minDistSqr = VanillaStructureBoardRules.minBoardDistanceSqr(StructureKind.DUNGEON);
        for (BlockPos spawnerPos : spawners) {
            if (!loadedChunk.getBlockState(spawnerPos).is(Blocks.SPAWNER)) continue;
            if (!isVanillaDungeon(level, spawnerPos)) continue;

            long seed = VanillaStructureBoardRules.mixSeed(level.getSeed(), spawnerPos.asLong());
            int quota = configuredQuota(StructureKind.DUNGEON, seed, configured);
            if (quota <= 0) continue;

            List<Pos> candidates = new ArrayList<>();
            int y = spawnerPos.getY();
            if (y <= level.getMinBuildHeight() || y >= level.getMaxBuildHeight() - 1) continue;

            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    int x = spawnerPos.getX() + dx;
                    int z = spawnerPos.getZ() + dz;
                    if (SectionPos.blockToSectionCoord(x) != chunk.x
                            || SectionPos.blockToSectionCoord(z) != chunk.z) {
                        continue;
                    }
                    cursor.set(x, y, z);
                    if (isSafeSpot(level, cursor)) {
                        candidates.add(new Pos(x, y, z));
                    }
                }
            }
            if (candidates.isEmpty()) continue;

            BoundingBox roomBox = new BoundingBox(
                    spawnerPos.getX() - 4, y - 1, spawnerPos.getZ() - 4,
                    spawnerPos.getX() + 4, y + 3, spawnerPos.getZ() + 4);
            List<Pos> existing = collectExistingBoards(level, roomBox, placedInChunk);
            List<Pos> selected = VanillaStructureBoardRules.selectBoards(
                    candidates, existing, quota, minDistSqr, seed);
            for (Pos pos : selected) {
                if (placeBoard(level, new BlockPos(pos.x(), pos.y(), pos.z()), seed, configured)) {
                    placedInChunk.add(pos);
                }
            }
        }
    }

    private static Map<Structure, StructureKind> resolveTargetStructures(
            ServerLevel level, boolean genJungle, boolean genDesert, boolean genStronghold, boolean genMineshaft) {
        Registry<Structure> registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        Map<Structure, StructureKind> map = new HashMap<>();
        if (genJungle) registry.getOptional(BuiltinStructures.JUNGLE_TEMPLE).ifPresent(s -> map.put(s, StructureKind.JUNGLE_TEMPLE));
        if (genDesert) registry.getOptional(BuiltinStructures.DESERT_PYRAMID).ifPresent(s -> map.put(s, StructureKind.DESERT_PYRAMID));
        if (genStronghold) registry.getOptional(BuiltinStructures.STRONGHOLD).ifPresent(s -> map.put(s, StructureKind.STRONGHOLD));
        if (genMineshaft) {
            registry.getOptional(BuiltinStructures.MINESHAFT).ifPresent(s -> map.put(s, StructureKind.MINESHAFT));
            registry.getOptional(BuiltinStructures.MINESHAFT_MESA).ifPresent(s -> map.put(s, StructureKind.MINESHAFT));
        }
        return map;
    }

    private static void placeSinglePieceTemple(
            WorldGenLevel level, BoundingBox chunkBox, ChunkPos chunkPos, StructureStart start,
            StructureKind kind, long seed, int quota, int minDistSqr) {
        List<StructurePiece> pieces = start.getPieces();
        if (pieces.isEmpty()) return;

        BoundingBox wholeBox = unionPieceBounds(pieces);
        List<ChunkKey> eligibleChunks = collectInteriorChunks(wholeBox, kind);
        if (eligibleChunks.isEmpty()) return;

        Map<ChunkKey, Integer> allocation = VanillaStructureBoardRules.allocateQuotaAcrossChunks(eligibleChunks, quota, seed);
        ChunkKey currentKey = new ChunkKey(chunkPos.x, chunkPos.z);
        int chunkQuota = allocation.getOrDefault(currentKey, 0);
        if (chunkQuota <= 0) return;

        int borderMargin = minDistSqr >= 16 ? 2 : 1;
        boolean avoidWest = isUnloadedAssignedNeighbor(level, allocation, chunkPos.x - 1, chunkPos.z);
        boolean avoidEast = isUnloadedAssignedNeighbor(level, allocation, chunkPos.x + 1, chunkPos.z);
        boolean avoidNorth = isUnloadedAssignedNeighbor(level, allocation, chunkPos.x, chunkPos.z - 1);
        boolean avoidSouth = isUnloadedAssignedNeighbor(level, allocation, chunkPos.x, chunkPos.z + 1);

        int chunkMinX = Math.max(chunkBox.minX(), chunkPos.getMinBlockX()) + (avoidWest ? borderMargin : 0);
        int chunkMaxX = Math.min(chunkBox.maxX(), chunkPos.getMaxBlockX()) - (avoidEast ? borderMargin : 0);
        int chunkMinZ = Math.max(chunkBox.minZ(), chunkPos.getMinBlockZ()) + (avoidNorth ? borderMargin : 0);
        int chunkMaxZ = Math.min(chunkBox.maxZ(), chunkPos.getMaxBlockZ()) - (avoidSouth ? borderMargin : 0);
        if (chunkMinX > chunkMaxX || chunkMinZ > chunkMaxZ) return;

        List<Pos> primaryCandidates = new ArrayList<>();
        List<Pos> fallbackCandidates = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (StructurePiece piece : pieces) {
            BoundingBox pieceBox = piece.getBoundingBox();
            Box ruleBox = toRuleBox(pieceBox);
            int minX = Math.max(pieceBox.minX(), chunkMinX);
            int maxX = Math.min(pieceBox.maxX(), chunkMaxX);
            int minY = Math.max(pieceBox.minY(), Math.max(chunkBox.minY(), level.getMinBuildHeight() + 1));
            int maxY = Math.min(pieceBox.maxY(), Math.min(chunkBox.maxY(), level.getMaxBuildHeight() - 2));
            int minZ = Math.max(pieceBox.minZ(), chunkMinZ);
            int maxZ = Math.min(pieceBox.maxZ(), chunkMaxZ);
            if (minX > maxX || minY > maxY || minZ > maxZ) continue;

            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    for (int y = minY; y <= maxY; y++) {
                        Pos rulePos = new Pos(x, y, z);
                        if (kind == StructureKind.DESERT_PYRAMID
                                && !VanillaStructureBoardRules.isDesertPyramidSafe(rulePos, ruleBox)) {
                            continue;
                        }
                        cursor.set(x, y, z);
                        if (!hasCeiling(level, cursor, CEILING_MIN_OFFSET, CEILING_MAX_OFFSET)) continue;
                        if (isSafeSpot(level, cursor)) {
                            boolean primary = kind == StructureKind.DESERT_PYRAMID
                                    ? VanillaStructureBoardRules.isDesertPyramidPrimaryHall(rulePos, ruleBox)
                                    : VanillaStructureBoardRules.isJungleTemplePrimaryFloor(rulePos, ruleBox);
                            if (primary) {
                                primaryCandidates.add(rulePos);
                            } else {
                                fallbackCandidates.add(rulePos);
                            }
                        }
                    }
                }
            }
        }

        if (primaryCandidates.isEmpty() && fallbackCandidates.isEmpty()) return;
        List<Pos> existing = collectExistingBoards(level, wholeBox, List.of());
        List<Pos> selected = VanillaStructureBoardRules.selectBoardsWithClusters(
                primaryCandidates, fallbackCandidates, existing, chunkQuota, minDistSqr, 1,
                seed ^ ChunkPos.asLong(chunkPos.x, chunkPos.z));
        for (Pos pos : selected) {
            placeBoard(level, new BlockPos(pos.x(), pos.y(), pos.z()), seed, ModConfig.SERVER_SPEC.isLoaded());
        }
    }

    private static List<ChunkKey> collectInteriorChunks(BoundingBox box, StructureKind kind) {
        int defaultInsetX = box.getXSpan() >= 6 ? 2 : 0;
        int defaultInsetZ = box.getZSpan() >= 6 ? 2 : 0;
        int insetX = kind == StructureKind.DESERT_PYRAMID && box.getXSpan() >= 14 ? 4 : defaultInsetX;
        int insetZ = kind == StructureKind.DESERT_PYRAMID && box.getZSpan() >= 14 ? 4 : defaultInsetZ;
        int inMinX = box.minX() + insetX;
        int inMaxX = box.maxX() - insetX;
        int inMinZ = box.minZ() + insetZ;
        int inMaxZ = box.maxZ() - insetZ;

        int minCx = SectionPos.blockToSectionCoord(inMinX);
        int maxCx = SectionPos.blockToSectionCoord(inMaxX);
        int minCz = SectionPos.blockToSectionCoord(inMinZ);
        int maxCz = SectionPos.blockToSectionCoord(inMaxZ);

        List<ChunkKey> qualifying = new ArrayList<>();
        ChunkKey bestChunk = null;
        int bestArea = -1;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                int ox = Math.min(inMaxX, (cx << 4) + 15) - Math.max(inMinX, cx << 4) + 1;
                int oz = Math.min(inMaxZ, (cz << 4) + 15) - Math.max(inMinZ, cz << 4) + 1;
                if (ox <= 0 || oz <= 0) continue;
                ChunkKey key = new ChunkKey(cx, cz);
                if (ox >= 4 && oz >= 4) {
                    qualifying.add(key);
                }
                int area = ox * oz;
                if (area > bestArea) {
                    bestArea = area;
                    bestChunk = key;
                }
            }
        }
        if (!qualifying.isEmpty()) return qualifying;
        return bestChunk == null ? List.of() : List.of(bestChunk);
    }

    private static boolean isUnloadedAssignedNeighbor(
            WorldGenLevel level, Map<ChunkKey, Integer> allocation, int cx, int cz) {
        return allocation.getOrDefault(new ChunkKey(cx, cz), 0) > 0
                && !level.hasChunk(cx, cz);
    }

    private static void placeMultiPieceStructure(
            WorldGenLevel level, BoundingBox chunkBox, ChunkPos chunkPos, StructureStart start,
            StructureKind kind, long seed, int quota, int minDistSqr) {
        List<StructurePiece> pieces = start.getPieces();
        List<PieceSlice> eligible = new ArrayList<>();
        Map<Integer, StructurePiece> byIndex = new LinkedHashMap<>();

        for (int i = 0; i < pieces.size(); i++) {
            StructurePiece piece = pieces.get(i);
            if (kind == StructureKind.STRONGHOLD && isExcludedStrongholdPiece(piece)) continue;
            if (kind == StructureKind.MINESHAFT && isExcludedMineshaftPiece(piece)) continue;

            BoundingBox box = piece.getBoundingBox();
            BlockPos center = box.getCenter();
            ChunkKey targetChunk = new ChunkKey(
                    SectionPos.blockToSectionCoord(center.getX()),
                    SectionPos.blockToSectionCoord(center.getZ()));
            boolean preferred = kind == StructureKind.MINESHAFT
                    && (piece.getType() == StructurePieceType.MINE_SHAFT_ROOM
                    || piece.getType() == StructurePieceType.MINE_SHAFT_CROSSING);
            eligible.add(new PieceSlice(i, toRuleBox(box), targetChunk, preferred));
            byIndex.put(i, piece);
        }
        if (eligible.isEmpty()) return;

        int maxPairs = kind == StructureKind.STRONGHOLD
                ? Math.min(4, Math.max(1, quota / 3))
                : kind == StructureKind.MINESHAFT
                ? Math.min(2, quota / 3)
                : 0;
        Map<Integer, Integer> pieceQuotas = VanillaStructureBoardRules.allocatePieceQuotas(eligible, quota, minDistSqr, maxPairs, seed);
        boolean allowAdjacentRails = kind == StructureKind.MINESHAFT;
        List<Pos> placedHere = new ArrayList<>();
        for (PieceSlice slice : eligible) {
            int pieceQuota = pieceQuotas.getOrDefault(slice.index(), 0);
            if (pieceQuota <= 0) continue;
            StructurePiece piece = byIndex.get(slice.index());
            if (piece == null) continue;

            BoundingBox box = piece.getBoundingBox();
            if (kind != StructureKind.MINESHAFT
                    && (slice.targetChunk().x() != chunkPos.x || slice.targetChunk().z() != chunkPos.z)) {
                continue;
            }
            int minX = Math.max(box.minX(), Math.max(chunkBox.minX(), chunkPos.getMinBlockX()));
            int maxX = Math.min(box.maxX(), Math.min(chunkBox.maxX(), chunkPos.getMaxBlockX()));
            int minY = Math.max(box.minY(), Math.max(chunkBox.minY(), level.getMinBuildHeight() + 1));
            int maxY = Math.min(box.maxY(), Math.min(chunkBox.maxY(), level.getMaxBuildHeight() - 2));
            int minZ = Math.max(box.minZ(), Math.max(chunkBox.minZ(), chunkPos.getMinBlockZ()));
            int maxZ = Math.min(box.maxZ(), Math.min(chunkBox.maxZ(), chunkPos.getMaxBlockZ()));
            if (minX > maxX || minY > maxY || minZ > maxZ) continue;

            if (kind == StructureKind.STRONGHOLD
                    && containsPortalInClip(level, minX, minY, minZ, maxX, maxY, maxZ)) {
                continue;
            }

            List<Pos> existing = collectExistingBoards(level, box, placedHere);
            int alreadyInPiece = 0;
            for (Pos existingPos : existing) {
                if (box.isInside(existingPos.x(), existingPos.y(), existingPos.z())) {
                    alreadyInPiece++;
                }
            }
            int remainingQuota = pieceQuota - alreadyInPiece;
            if (remainingQuota <= 0) continue;

            List<Pos> candidates = new ArrayList<>();
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    for (int y = minY; y <= maxY; y++) {
                        cursor.set(x, y, z);
                        if (isSafeSpot(level, cursor, allowAdjacentRails)) {
                            candidates.add(new Pos(x, y, z));
                        }
                    }
                }
            }
            if (candidates.isEmpty()) continue;

            List<Pos> selected = VanillaStructureBoardRules.selectBoardsWithClusters(
                    candidates, List.of(), existing, remainingQuota, minDistSqr, remainingQuota >= 2 ? 1 : 0,
                    seed ^ slice.index() ^ ChunkPos.asLong(chunkPos.x, chunkPos.z));
            for (Pos pos : selected) {
                if (placeBoard(level, new BlockPos(pos.x(), pos.y(), pos.z()), seed, ModConfig.SERVER_SPEC.isLoaded())) {
                    placedHere.add(pos);
                }
            }
        }
    }

    private static boolean isExcludedStrongholdPiece(StructurePiece piece) {
        StructurePieceType type = piece.getType();
        if (type == StructurePieceType.STRONGHOLD_PORTAL_ROOM
                || type == StructurePieceType.STRONGHOLD_STAIRS_DOWN
                || type == StructurePieceType.STRONGHOLD_STRAIGHT_STAIRS_DOWN
                || type == StructurePieceType.STRONGHOLD_START
                || type == StructurePieceType.STRONGHOLD_FILLER_CORRIDOR) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.STRUCTURE_PIECE.getKey(type);
        return id != null && VanillaStructureBoardRules.isExcludedStrongholdPieceName(id.getPath());
    }

    private static boolean isExcludedMineshaftPiece(StructurePiece piece) {
        StructurePieceType type = piece.getType();
        if (type == StructurePieceType.MINE_SHAFT_STAIRS) return true;
        ResourceLocation id = BuiltInRegistries.STRUCTURE_PIECE.getKey(type);
        return id != null && VanillaStructureBoardRules.isExcludedMineshaftPieceName(id.getPath());
    }

    private static boolean containsPortalInClip(
            WorldGenLevel level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = minY; y <= maxY; y++) {
                    pos.set(x, y, z);
                    BlockState state = blockStateIfReadable(level, pos);
                    if (state != null && (state.is(Blocks.END_PORTAL_FRAME) || state.is(Blocks.END_PORTAL))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isVanillaDungeon(WorldGenLevel level, BlockPos spawnerPos) {
        int mossyFloor = 0;
        int cobbleWalls = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int floorY = spawnerPos.getY() - 1;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                cursor.set(spawnerPos.getX() + dx, floorY, spawnerPos.getZ() + dz);
                BlockState state = blockStateIfReadable(level, cursor);
                if (state != null && state.is(Blocks.MOSSY_COBBLESTONE)) mossyFloor++;
            }
        }
        if (mossyFloor < 3) return false;

        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (Math.abs(dx) < 3 && Math.abs(dz) < 3) continue;
                for (int dy = 0; dy <= 2; dy++) {
                    cursor.set(spawnerPos.getX() + dx, spawnerPos.getY() + dy, spawnerPos.getZ() + dz);
                    BlockState state = blockStateIfReadable(level, cursor);
                    if (state != null && (state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE))) {
                        cobbleWalls++;
                    }
                }
            }
        }
        return cobbleWalls >= 4;
    }

    private static boolean hasCeiling(WorldGenLevel level, BlockPos pos, int minOffset, int maxOffset) {
        int maxY = Math.min(level.getMaxBuildHeight() - 1, pos.getY() + maxOffset);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = pos.getY() + minOffset; y <= maxY; y++) {
            cursor.set(pos.getX(), y, pos.getZ());
            BlockState state = blockStateIfReadable(level, cursor);
            if (state != null && !state.isAir() && state.getFluidState().isEmpty()
                    && !state.is(BlockTags.LEAVES) && state.isSolidRender(level, cursor)) {
                return true;
            }
        }
        return false;
    }

    private static int configuredQuota(StructureKind kind, long seed, boolean configured) {
        if (!configured) {
            return VanillaStructureBoardRules.quota(kind, seed);
        }
        return switch (kind) {
            case JUNGLE_TEMPLE -> VanillaStructureBoardRules.quota(kind, seed,
                    ModConfig.SERVER.jungleTempleStickyBoardChance.get(),
                    ModConfig.SERVER.jungleTempleStickyBoardMin.get(),
                    ModConfig.SERVER.jungleTempleStickyBoardMax.get());
            case DESERT_PYRAMID -> VanillaStructureBoardRules.quota(kind, seed,
                    ModConfig.SERVER.desertPyramidStickyBoardChance.get(),
                    ModConfig.SERVER.desertPyramidStickyBoardMin.get(),
                    ModConfig.SERVER.desertPyramidStickyBoardMax.get());
            case STRONGHOLD -> VanillaStructureBoardRules.quota(kind, seed,
                    ModConfig.SERVER.strongholdStickyBoardChance.get(),
                    ModConfig.SERVER.strongholdStickyBoardMin.get(),
                    ModConfig.SERVER.strongholdStickyBoardMax.get());
            case MINESHAFT -> VanillaStructureBoardRules.quota(kind, seed,
                    ModConfig.SERVER.mineshaftStickyBoardChance.get(),
                    ModConfig.SERVER.mineshaftStickyBoardMin.get(),
                    ModConfig.SERVER.mineshaftStickyBoardMax.get());
            case DUNGEON -> VanillaStructureBoardRules.quota(kind, seed,
                    ModConfig.SERVER.dungeonStickyBoardChance.get(),
                    ModConfig.SERVER.dungeonStickyBoardMin.get(),
                    ModConfig.SERVER.dungeonStickyBoardMax.get());
        };
    }

    private static boolean isSafeSpot(WorldGenLevel level, BlockPos pos) {
        return isSafeSpot(level, pos, false);
    }

    private static boolean isSafeSpot(WorldGenLevel level, BlockPos pos, boolean allowAdjacentRails) {
        if (!level.ensureCanWrite(pos)) return false;
        BlockState target = blockStateIfReadable(level, pos);
        if (target == null || !target.isAir() || !target.getFluidState().isEmpty()) return false;

        BlockPos abovePos = pos.above();
        BlockState above = blockStateIfReadable(level, abovePos);
        if (above == null || !above.isAir() || !above.getFluidState().isEmpty()) return false;

        BlockPos belowPos = pos.below();
        BlockState below = blockStateIfReadable(level, belowPos);
        if (below == null || !below.getFluidState().isEmpty() || below.hasBlockEntity()) return false;
        if (!below.isFaceSturdy(level, belowPos, Direction.UP)
                || !below.isCollisionShapeFullBlock(level, belowPos)
                || isForbiddenSupportState(below)) {
            return false;
        }

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -VanillaStructureBoardRules.HAZARD_RADIUS; dx <= VanillaStructureBoardRules.HAZARD_RADIUS; dx++) {
            for (int dy = -VanillaStructureBoardRules.HAZARD_RADIUS; dy <= VanillaStructureBoardRules.HAZARD_RADIUS; dy++) {
                for (int dz = -VanillaStructureBoardRules.HAZARD_RADIUS; dz <= VanillaStructureBoardRules.HAZARD_RADIUS; dz++) {
                    if (dx * dx + dy * dy + dz * dz > VanillaStructureBoardRules.HAZARD_RADIUS_SQR) continue;
                    cursor.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                    BlockState neighbor = blockStateIfReadable(level, cursor);
                    if (neighbor == null || isHazardState(neighbor, allowAdjacentRails)) return false;
                }
            }
        }
        return true;
    }

    private static boolean isForbiddenSupportState(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof StairBlock || state.is(BlockTags.STAIRS)
                || block instanceof SlabBlock || state.is(BlockTags.SLABS)
                || block instanceof TrapDoorBlock || state.is(BlockTags.TRAPDOORS)
                || block instanceof BasePressurePlateBlock || state.is(BlockTags.PRESSURE_PLATES)
                || block instanceof BaseRailBlock || state.is(BlockTags.RAILS)
                || state.is(BlockTags.ICE)
                || state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE)
                || state.is(Blocks.BLUE_ICE) || state.is(Blocks.FROSTED_ICE)
                || state.is(Blocks.FARMLAND)
                || block instanceof StickyBoardBlock) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        return VanillaStructureBoardRules.isForbiddenSupportId(id.getPath());
    }

    private static boolean isHazardState(BlockState state, boolean allowAdjacentRails) {
        Block block = state.getBlock();
        if (allowAdjacentRails && (block instanceof BaseRailBlock || state.is(BlockTags.RAILS))) {
            return false;
        }
        if (state.is(Blocks.REDSTONE_WIRE)
                || state.is(Blocks.TRIPWIRE) || state.is(Blocks.TRIPWIRE_HOOK)
                || state.is(Blocks.DISPENSER) || state.is(Blocks.DROPPER)
                || state.is(Blocks.REPEATER) || state.is(Blocks.COMPARATOR)
                || state.is(Blocks.LEVER)
                || block instanceof BasePressurePlateBlock || state.is(BlockTags.PRESSURE_PLATES)
                || block instanceof ButtonBlock || state.is(BlockTags.BUTTONS)
                || state.is(Blocks.TNT)
                || block instanceof AbstractChestBlock<?>
                || state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST) || state.is(Blocks.ENDER_CHEST)
                || block instanceof SpawnerBlock
                || state.is(Blocks.SPAWNER)
                || state.is(Blocks.END_PORTAL_FRAME) || state.is(Blocks.END_PORTAL)
                || block instanceof BaseRailBlock || state.is(BlockTags.RAILS)
                || state.is(Blocks.LADDER)
                || block instanceof StickyBoardBlock) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        return VanillaStructureBoardRules.isHazardBlockId(id.getPath(), allowAdjacentRails);
    }

    private static List<Pos> collectExistingBoards(
            WorldGenLevel level, BoundingBox area, List<Pos> extraKnown) {
        List<Pos> found = new ArrayList<>(extraKnown);
        int minX = area.minX() - 4;
        int maxX = area.maxX() + 4;
        int minY = Math.max(level.getMinBuildHeight(), area.minY() - 4);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, area.maxY() + 4);
        int minZ = area.minZ() - 4;
        int maxZ = area.maxZ() + 4;

        int minCx = SectionPos.blockToSectionCoord(minX);
        int maxCx = SectionPos.blockToSectionCoord(maxX);
        int minCz = SectionPos.blockToSectionCoord(minZ);
        int maxCz = SectionPos.blockToSectionCoord(maxZ);

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                int x0 = Math.max(minX, cx << 4);
                int x1 = Math.min(maxX, (cx << 4) + 15);
                int z0 = Math.max(minZ, cz << 4);
                int z1 = Math.min(maxZ, (cz << 4) + 15);
                for (int x = x0; x <= x1; x++) {
                    for (int z = z0; z <= z1; z++) {
                        for (int y = minY; y <= maxY; y++) {
                            cursor.set(x, y, z);
                            if (level.getBlockState(cursor).getBlock() instanceof StickyBoardBlock) {
                                Pos boardPos = new Pos(x, y, z);
                                if (!found.contains(boardPos)) found.add(boardPos);
                            }
                        }
                    }
                }
            }
        }
        return found;
    }

    private static BlockState blockStateIfReadable(WorldGenLevel level, BlockPos pos) {
        if (pos.getY() < level.getMinBuildHeight() || pos.getY() >= level.getMaxBuildHeight()) return null;
        if (!level.hasChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()))) {
            return null;
        }
        return level.getBlockState(pos);
    }

    private static boolean placeBoard(WorldGenLevel level, BlockPos pos, long seed, boolean configured) {
        if (!level.ensureCanWrite(pos)) return false;
        BlockState atPos = blockStateIfReadable(level, pos);
        BlockState above = blockStateIfReadable(level, pos.above());
        if (atPos == null || !atPos.isAir() || above == null || !above.isAir()) return false;
        int concealedChance = configured ? ModConfig.SERVER.concealedStickyBoardChance.get() : 30;
        boolean concealed = VanillaStructureBoardRules.shouldConcealBoard(
                seed, new Pos(pos.getX(), pos.getY(), pos.getZ()), concealedChance);
        BlockState raw = concealed ? StickyBoardBlock.concealedState(7) : StickyBoardBlock.coatedState(7);
        BlockState board = connectedBoardState(level, pos, raw);
        if (!board.canSurvive(level, pos)) return false;
        if (!level.setBlock(pos, board, Block.UPDATE_CLIENTS)) return false;
        if (!concealed) {
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos neighborPos = pos.relative(dir);
                if (!level.ensureCanWrite(neighborPos)) continue;
                BlockState neighbor = blockStateIfReadable(level, neighborPos);
                if (neighbor != null && neighbor.getBlock() instanceof StickyBoardBlock && !StickyBoardBlock.isConcealed(neighbor)) {
                    BlockState updated = connectedBoardState(level, neighborPos, neighbor);
                    if (!updated.equals(neighbor)) {
                        level.setBlock(neighborPos, updated, Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
        return true;
    }

    private static BlockState connectedBoardState(WorldGenLevel level, BlockPos pos, BlockState base) {
        if (StickyBoardBlock.isConcealed(base)) {
            return base.setValue(StickyBoardBlock.NORTH, false)
                    .setValue(StickyBoardBlock.EAST, false)
                    .setValue(StickyBoardBlock.SOUTH, false)
                    .setValue(StickyBoardBlock.WEST, false);
        }
        BlockState state = base;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockState neighbor = blockStateIfReadable(level, pos.relative(dir));
            if (neighbor != null) {
                state = state.setValue(connectionProperty(dir),
                        neighbor.getBlock() instanceof StickyBoardBlock && !StickyBoardBlock.isConcealed(neighbor));
            }
        }
        return state;
    }

    private static BooleanProperty connectionProperty(Direction direction) {
        return switch (direction) {
            case NORTH -> StickyBoardBlock.NORTH;
            case EAST -> StickyBoardBlock.EAST;
            case SOUTH -> StickyBoardBlock.SOUTH;
            case WEST -> StickyBoardBlock.WEST;
            default -> throw new IllegalArgumentException("Board connections must be horizontal");
        };
    }

    private static BoundingBox unionPieceBounds(List<StructurePiece> pieces) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (StructurePiece piece : pieces) {
            BoundingBox b = piece.getBoundingBox();
            minX = Math.min(minX, b.minX());
            minY = Math.min(minY, b.minY());
            minZ = Math.min(minZ, b.minZ());
            maxX = Math.max(maxX, b.maxX());
            maxY = Math.max(maxY, b.maxY());
            maxZ = Math.max(maxZ, b.maxZ());
        }
        return new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static Box toRuleBox(BoundingBox box) {
        return new Box(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
    }

    private VanillaStructureStickyBoards() {}
}
