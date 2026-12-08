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
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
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
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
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

    public static void place(ServerLevel level, ChunkPos chunk) {
        if (!level.dimension().equals(Level.OVERWORLD)) return;
        boolean configured = ModConfig.SERVER_SPEC.isLoaded();
        if (configured && !ModConfig.SERVER.genStickyBoards.get()) return;

        boolean genJungle = !configured || ModConfig.SERVER.genJungleTempleStickyBoards.get();
        boolean genDesert = !configured || ModConfig.SERVER.genDesertPyramidStickyBoards.get();
        boolean genStronghold = !configured || ModConfig.SERVER.genStrongholdStickyBoards.get();
        boolean genMineshaftDungeon = !configured || ModConfig.SERVER.genMineshaftDungeonStickyBoards.get();
        if (!genJungle && !genDesert && !genStronghold && !genMineshaftDungeon) return;

        LevelChunk loadedChunk = level.getChunkSource().getChunkNow(chunk.x, chunk.z);
        if (loadedChunk == null) return;

        List<Pos> placedInChunk = new ArrayList<>();
        Map<Structure, StructureKind> targets = resolveTargetStructures(level, genJungle, genDesert, genStronghold, genMineshaftDungeon);
        if (!targets.isEmpty() && hasTargetReference(loadedChunk, targets)) {
            List<StructureStart> starts = level.structureManager().startsForStructure(chunk, targets::containsKey);
            for (StructureStart start : starts) {
                if (!start.isValid()) continue;
                StructureKind kind = targets.get(start.getStructure());
                if (kind == null) continue;
                placeForStructureStart(level, loadedChunk, start, kind, placedInChunk);
            }
        }

        if (genMineshaftDungeon) {
            placeForDungeons(level, loadedChunk, placedInChunk);
        }
    }

    private static Map<Structure, StructureKind> resolveTargetStructures(
            ServerLevel level, boolean genJungle, boolean genDesert, boolean genStronghold, boolean genMineshaft) {
        Registry<Structure> registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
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

    private static boolean hasTargetReference(LevelChunk chunk, Map<Structure, StructureKind> targets) {
        for (Structure structure : chunk.getAllReferences().keySet()) {
            if (targets.containsKey(structure)) return true;
        }
        return false;
    }

    private static void placeForStructureStart(
            ServerLevel level, LevelChunk chunk, StructureStart start, StructureKind kind, List<Pos> placedInChunk) {
        BlockPos startPos = start.getChunkPos().getWorldPosition();
        long seed = VanillaStructureBoardRules.mixSeed(level.getSeed(), startPos.asLong());
        int quota = VanillaStructureBoardRules.quota(kind, seed);
        if (quota <= 0) return;

        int minDistSqr = VanillaStructureBoardRules.minBoardDistanceSqr(kind);
        if (kind == StructureKind.JUNGLE_TEMPLE || kind == StructureKind.DESERT_PYRAMID) {
            placeSinglePieceTemple(level, chunk, start, kind, seed, quota, minDistSqr, placedInChunk);
        } else {
            placeMultiPieceStructure(level, chunk, start, kind, seed, quota, minDistSqr, placedInChunk);
        }
    }

    private static void placeSinglePieceTemple(
            ServerLevel level, LevelChunk chunk, StructureStart start, StructureKind kind,
            long seed, int quota, int minDistSqr, List<Pos> placedInChunk) {
        List<StructurePiece> pieces = start.getPieces();
        if (pieces.isEmpty()) return;

        BoundingBox wholeBox = start.getBoundingBox();
        List<ChunkKey> eligibleChunks = collectInteriorChunks(wholeBox);
        if (eligibleChunks.isEmpty()) return;

        Map<ChunkKey, Integer> allocation = VanillaStructureBoardRules.allocateQuotaAcrossChunks(eligibleChunks, quota, seed);
        ChunkPos currentPos = chunk.getPos();
        ChunkKey currentKey = new ChunkKey(currentPos.x, currentPos.z);
        int chunkQuota = allocation.getOrDefault(currentKey, 0);
        if (chunkQuota <= 0) return;

        int borderMargin = minDistSqr >= 16 ? 2 : 1;
        boolean avoidWest = isUnloadedAssignedNeighbor(level, allocation, currentPos.x - 1, currentPos.z);
        boolean avoidEast = isUnloadedAssignedNeighbor(level, allocation, currentPos.x + 1, currentPos.z);
        boolean avoidNorth = isUnloadedAssignedNeighbor(level, allocation, currentPos.x, currentPos.z - 1);
        boolean avoidSouth = isUnloadedAssignedNeighbor(level, allocation, currentPos.x, currentPos.z + 1);

        int chunkMinX = currentPos.getMinBlockX() + (avoidWest ? borderMargin : 0);
        int chunkMaxX = currentPos.getMaxBlockX() - (avoidEast ? borderMargin : 0);
        int chunkMinZ = currentPos.getMinBlockZ() + (avoidNorth ? borderMargin : 0);
        int chunkMaxZ = currentPos.getMaxBlockZ() - (avoidSouth ? borderMargin : 0);
        if (chunkMinX > chunkMaxX || chunkMinZ > chunkMaxZ) return;

        List<Pos> candidates = new ArrayList<>();
        for (StructurePiece piece : pieces) {
            BoundingBox pieceBox = piece.getBoundingBox();
            Box ruleBox = toRuleBox(pieceBox);
            int minX = Math.max(pieceBox.minX(), chunkMinX);
            int maxX = Math.min(pieceBox.maxX(), chunkMaxX);
            int minY = Math.max(pieceBox.minY(), level.getMinY() + 1);
            int maxY = Math.min(pieceBox.maxY(), level.getMaxY() - 2);
            int minZ = Math.max(pieceBox.minZ(), chunkMinZ);
            int maxZ = Math.min(pieceBox.maxZ(), chunkMaxZ);
            if (minX > maxX || minY > maxY || minZ > maxZ) continue;

            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    for (int y = minY; y <= maxY; y++) {
                        Pos rulePos = new Pos(x, y, z);
                        if (kind == StructureKind.DESERT_PYRAMID
                                && !VanillaStructureBoardRules.isDesertPyramidSafe(rulePos, ruleBox)) {
                            continue;
                        }
                        cursor.set(x, y, z);
                        if (!hasCeiling(level, chunk, cursor, CEILING_MIN_OFFSET, CEILING_MAX_OFFSET)) continue;
                        if (isSafeSpot(level, chunk, cursor)) {
                            candidates.add(rulePos);
                        }
                    }
                }
            }
        }

        if (candidates.isEmpty()) return;
        List<Pos> existing = collectExistingBoards(level, chunk, wholeBox, placedInChunk);
        List<Pos> selected = VanillaStructureBoardRules.selectBoards(
                candidates, existing, chunkQuota, minDistSqr, seed ^ ChunkPos.asLong(currentPos.x, currentPos.z));
        for (Pos pos : selected) {
            if (placeBoard(level, new BlockPos(pos.x(), pos.y(), pos.z()))) {
                placedInChunk.add(pos);
            }
        }
    }

    private static List<ChunkKey> collectInteriorChunks(BoundingBox box) {
        int insetX = box.getXSpan() >= 6 ? 2 : 0;
        int insetZ = box.getZSpan() >= 6 ? 2 : 0;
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
            ServerLevel level, Map<ChunkKey, Integer> allocation, int cx, int cz) {
        return allocation.getOrDefault(new ChunkKey(cx, cz), 0) > 0
                && level.getChunkSource().getChunkNow(cx, cz) == null;
    }

    private static void placeMultiPieceStructure(
            ServerLevel level, LevelChunk chunk, StructureStart start, StructureKind kind,
            long seed, int quota, int minDistSqr, List<Pos> placedInChunk) {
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

        List<PieceSlice> chosen = VanillaStructureBoardRules.selectPieces(eligible, quota, minDistSqr, seed);
        ChunkPos currentPos = chunk.getPos();
        for (PieceSlice slice : chosen) {
            if (slice.targetChunk().x() != currentPos.x || slice.targetChunk().z() != currentPos.z) continue;
            StructurePiece piece = byIndex.get(slice.index());
            if (piece == null) continue;

            BoundingBox box = piece.getBoundingBox();
            int minX = Math.max(box.minX(), currentPos.getMinBlockX());
            int maxX = Math.min(box.maxX(), currentPos.getMaxBlockX());
            int minY = Math.max(box.minY(), level.getMinY() + 1);
            int maxY = Math.min(box.maxY(), level.getMaxY() - 2);
            int minZ = Math.max(box.minZ(), currentPos.getMinBlockZ());
            int maxZ = Math.min(box.maxZ(), currentPos.getMaxBlockZ());
            if (minX > maxX || minY > maxY || minZ > maxZ) continue;

            if (kind == StructureKind.STRONGHOLD
                    && containsPortalInClip(chunk, minX, minY, minZ, maxX, maxY, maxZ)) {
                continue;
            }

            List<Pos> candidates = new ArrayList<>();
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    for (int y = minY; y <= maxY; y++) {
                        cursor.set(x, y, z);
                        if (isSafeSpot(level, chunk, cursor)) {
                            candidates.add(new Pos(x, y, z));
                        }
                    }
                }
            }
            if (candidates.isEmpty()) continue;

            List<Pos> existing = collectExistingBoards(level, chunk, box, placedInChunk);
            List<Pos> selected = VanillaStructureBoardRules.selectBoards(
                    candidates, existing, 1, minDistSqr, seed ^ slice.index());
            for (Pos pos : selected) {
                if (placeBoard(level, new BlockPos(pos.x(), pos.y(), pos.z()))) {
                    placedInChunk.add(pos);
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
        Identifier id = BuiltInRegistries.STRUCTURE_PIECE.getKey(type);
        return id != null && VanillaStructureBoardRules.isExcludedStrongholdPieceName(id.getPath());
    }

    private static boolean isExcludedMineshaftPiece(StructurePiece piece) {
        StructurePieceType type = piece.getType();
        if (type == StructurePieceType.MINE_SHAFT_STAIRS) return true;
        Identifier id = BuiltInRegistries.STRUCTURE_PIECE.getKey(type);
        return id != null && VanillaStructureBoardRules.isExcludedMineshaftPieceName(id.getPath());
    }

    private static boolean containsPortalInClip(
            LevelChunk chunk, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = minY; y <= maxY; y++) {
                    pos.set(x, y, z);
                    BlockState state = chunk.getBlockState(pos);
                    if (state.is(Blocks.END_PORTAL_FRAME) || state.is(Blocks.END_PORTAL)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static void placeForDungeons(ServerLevel level, LevelChunk chunk, List<Pos> placedInChunk) {
        List<BlockPos> spawners = new ArrayList<>();
        for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
            if (entry.getValue() instanceof SpawnerBlockEntity) {
                spawners.add(entry.getKey().immutable());
            }
        }
        if (spawners.isEmpty()) return;
        spawners.sort(Comparator.comparingLong(BlockPos::asLong));

        ChunkPos chunkPos = chunk.getPos();
        int minDistSqr = VanillaStructureBoardRules.minBoardDistanceSqr(StructureKind.DUNGEON);
        for (BlockPos spawnerPos : spawners) {
            if (!chunk.getBlockState(spawnerPos).is(Blocks.SPAWNER)) continue;
            if (!isVanillaDungeon(level, chunk, spawnerPos)) continue;

            long seed = VanillaStructureBoardRules.mixSeed(level.getSeed(), spawnerPos.asLong());
            int quota = VanillaStructureBoardRules.quota(StructureKind.DUNGEON, seed);
            if (quota <= 0) continue;

            List<Pos> candidates = new ArrayList<>();
            int y = spawnerPos.getY();
            if (y <= level.getMinY() || y >= level.getMaxY() - 1) continue;

            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    int x = spawnerPos.getX() + dx;
                    int z = spawnerPos.getZ() + dz;
                    if (SectionPos.blockToSectionCoord(x) != chunkPos.x
                            || SectionPos.blockToSectionCoord(z) != chunkPos.z) {
                        continue;
                    }
                    cursor.set(x, y, z);
                    if (isSafeSpot(level, chunk, cursor)) {
                        candidates.add(new Pos(x, y, z));
                    }
                }
            }
            if (candidates.isEmpty()) continue;

            BoundingBox roomBox = new BoundingBox(
                    spawnerPos.getX() - 4, y - 1, spawnerPos.getZ() - 4,
                    spawnerPos.getX() + 4, y + 3, spawnerPos.getZ() + 4);
            List<Pos> existing = collectExistingBoards(level, chunk, roomBox, placedInChunk);
            List<Pos> selected = VanillaStructureBoardRules.selectBoards(
                    candidates, existing, quota, minDistSqr, seed);
            for (Pos pos : selected) {
                if (placeBoard(level, new BlockPos(pos.x(), pos.y(), pos.z()))) {
                    placedInChunk.add(pos);
                }
            }
        }
    }

    private static boolean isVanillaDungeon(ServerLevel level, LevelChunk chunk, BlockPos spawnerPos) {
        int mossyFloor = 0;
        int cobbleWalls = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int floorY = spawnerPos.getY() - 1;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                cursor.set(spawnerPos.getX() + dx, floorY, spawnerPos.getZ() + dz);
                BlockState state = blockStateIfLoaded(level, chunk, cursor);
                if (state != null && state.is(Blocks.MOSSY_COBBLESTONE)) mossyFloor++;
            }
        }
        if (mossyFloor < 3) return false;

        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (Math.abs(dx) < 3 && Math.abs(dz) < 3) continue;
                for (int dy = 0; dy <= 2; dy++) {
                    cursor.set(spawnerPos.getX() + dx, spawnerPos.getY() + dy, spawnerPos.getZ() + dz);
                    BlockState state = blockStateIfLoaded(level, chunk, cursor);
                    if (state != null && (state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE))) {
                        cobbleWalls++;
                    }
                }
            }
        }
        return cobbleWalls >= 4;
    }

    private static boolean hasCeiling(
            ServerLevel level, LevelChunk chunk, BlockPos pos, int minOffset, int maxOffset) {
        int maxY = Math.min(level.getMaxY() - 1, pos.getY() + maxOffset);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = pos.getY() + minOffset; y <= maxY; y++) {
            cursor.set(pos.getX(), y, pos.getZ());
            BlockState state = chunk.getBlockState(cursor);
            if (!state.isAir() && state.getFluidState().isEmpty()
                    && !state.is(BlockTags.LEAVES) && state.isSolidRender()) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSafeSpot(ServerLevel level, LevelChunk currentChunk, BlockPos pos) {
        BlockState target = blockStateIfLoaded(level, currentChunk, pos);
        if (target == null || !target.isAir() || !target.getFluidState().isEmpty()) return false;

        BlockPos abovePos = pos.above();
        BlockState above = blockStateIfLoaded(level, currentChunk, abovePos);
        if (above == null || !above.isAir() || !above.getFluidState().isEmpty()) return false;

        BlockPos belowPos = pos.below();
        BlockState below = blockStateIfLoaded(level, currentChunk, belowPos);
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
                    BlockState neighbor = blockStateIfLoaded(level, currentChunk, cursor);
                    if (neighbor == null || isHazardState(neighbor)) return false;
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
        Identifier id = BuiltInRegistries.BLOCK.getKey(block);
        return VanillaStructureBoardRules.isForbiddenSupportId(id.getPath());
    }

    private static boolean isHazardState(BlockState state) {
        Block block = state.getBlock();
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
                || block instanceof SpawnerBlock || block instanceof TrialSpawnerBlock
                || state.is(Blocks.SPAWNER) || state.is(Blocks.TRIAL_SPAWNER)
                || state.is(Blocks.END_PORTAL_FRAME) || state.is(Blocks.END_PORTAL)
                || block instanceof BaseRailBlock || state.is(BlockTags.RAILS)
                || state.is(Blocks.LADDER)
                || block instanceof StickyBoardBlock) {
            return true;
        }
        Identifier id = BuiltInRegistries.BLOCK.getKey(block);
        return VanillaStructureBoardRules.isHazardBlockId(id.getPath());
    }

    private static List<Pos> collectExistingBoards(
            ServerLevel level, LevelChunk currentChunk, BoundingBox area, List<Pos> placedInChunk) {
        List<Pos> found = new ArrayList<>(placedInChunk);
        int minX = area.minX() - 4;
        int maxX = area.maxX() + 4;
        int minY = Math.max(level.getMinY(), area.minY() - 4);
        int maxY = Math.min(level.getMaxY() - 1, area.maxY() + 4);
        int minZ = area.minZ() - 4;
        int maxZ = area.maxZ() + 4;

        int minCx = SectionPos.blockToSectionCoord(minX);
        int maxCx = SectionPos.blockToSectionCoord(maxX);
        int minCz = SectionPos.blockToSectionCoord(minZ);
        int maxCz = SectionPos.blockToSectionCoord(maxZ);

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                LevelChunk chunk = (cx == currentChunk.getPos().x && cz == currentChunk.getPos().z)
                        ? currentChunk
                        : level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                int x0 = Math.max(minX, chunk.getPos().getMinBlockX());
                int x1 = Math.min(maxX, chunk.getPos().getMaxBlockX());
                int z0 = Math.max(minZ, chunk.getPos().getMinBlockZ());
                int z1 = Math.min(maxZ, chunk.getPos().getMaxBlockZ());
                for (int x = x0; x <= x1; x++) {
                    for (int z = z0; z <= z1; z++) {
                        for (int y = minY; y <= maxY; y++) {
                            cursor.set(x, y, z);
                            if (chunk.getBlockState(cursor).getBlock() instanceof StickyBoardBlock) {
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

    private static BlockState blockStateIfLoaded(ServerLevel level, LevelChunk currentChunk, BlockPos pos) {
        if (pos.getY() < level.getMinY() || pos.getY() >= level.getMaxY()) return null;
        int cx = SectionPos.blockToSectionCoord(pos.getX());
        int cz = SectionPos.blockToSectionCoord(pos.getZ());
        if (cx == currentChunk.getPos().x && cz == currentChunk.getPos().z) {
            return currentChunk.getBlockState(pos);
        }
        LevelChunk neighbor = level.getChunkSource().getChunkNow(cx, cz);
        return neighbor == null ? null : neighbor.getBlockState(pos);
    }

    private static boolean placeBoard(ServerLevel level, BlockPos pos) {
        BlockState board = StickyBoardBlock.coatedState(7);
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) return false;
        if (!board.canSurvive(level, pos)) return false;
        if (!level.setBlock(pos, board, Block.UPDATE_ALL)) return false;
        if (board.getBlock() instanceof StickyBoardBlock sticky) {
            sticky.refreshConnections(level, pos);
        }
        return true;
    }

    private static Box toRuleBox(BoundingBox box) {
        return new Box(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
    }

    private VanillaStructureStickyBoards() {}
}
