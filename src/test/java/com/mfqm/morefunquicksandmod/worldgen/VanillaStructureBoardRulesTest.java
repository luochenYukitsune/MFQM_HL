package com.mfqm.morefunquicksandmod.worldgen;

import com.mfqm.morefunquicksandmod.worldgen.VanillaStructureBoardRules.BlockSample;
import com.mfqm.morefunquicksandmod.worldgen.VanillaStructureBoardRules.Box;
import com.mfqm.morefunquicksandmod.worldgen.VanillaStructureBoardRules.ChunkKey;
import com.mfqm.morefunquicksandmod.worldgen.VanillaStructureBoardRules.PieceSlice;
import com.mfqm.morefunquicksandmod.worldgen.VanillaStructureBoardRules.Pos;
import com.mfqm.morefunquicksandmod.worldgen.VanillaStructureBoardRules.StrongholdPieceRole;
import com.mfqm.morefunquicksandmod.worldgen.VanillaStructureBoardRules.StructureKind;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Standalone Java 21 behavioral tests; no Minecraft classes or game bootstrap are required. */
public final class VanillaStructureBoardRulesTest {
    private static int checks;

    private static final BlockSample AIR = new BlockSample(true, false, false, false, "minecraft:air");
    private static final BlockSample SOLID_STONE = new BlockSample(false, true, false, false, "minecraft:stone_bricks");

    public static void main(String[] args) {
        quotasAndProbabilities();
        supportAndClearanceRules();
        hazardRadiusExclusions();
        desertPyramidPitExclusions();
        strongholdAndMineshaftPieceFilters();
        minimumSpacingAndCrossChunkQuota();
        primaryFloorAndClusterSelection();
        System.out.println("VanillaStructureBoardRules: " + checks + " behavioral checks passed");
    }

    private static void quotasAndProbabilities() {
        Set<Integer> jungleSeen = new HashSet<>();
        Set<Integer> desertSeen = new HashSet<>();
        Set<Integer> strongholdSeen = new HashSet<>();
        for (int i = 0; i < 500; i++) {
            long seed = VanillaStructureBoardRules.mixSeed(123456789L, i * 7919L);
            int j = VanillaStructureBoardRules.quota(StructureKind.JUNGLE_TEMPLE, seed);
            check(j >= 2 && j <= 4, "jungle temple quota must be 2..4: " + j);
            check(j == VanillaStructureBoardRules.quota(StructureKind.JUNGLE_TEMPLE, seed),
                    "jungle temple quota must be deterministic");
            jungleSeen.add(j);

            int d = VanillaStructureBoardRules.quota(StructureKind.DESERT_PYRAMID, seed);
            check(d >= 2 && d <= 4, "desert pyramid quota must be 2..4: " + d);
            desertSeen.add(d);

            int s = VanillaStructureBoardRules.quota(StructureKind.STRONGHOLD, seed);
            check(s >= 8 && s <= 16, "stronghold quota must be 8..16: " + s);
            strongholdSeen.add(s);
        }
        check(jungleSeen.equals(Set.of(2, 3, 4)), "jungle temple covers full 2..4 range: " + jungleSeen);
        check(desertSeen.equals(Set.of(2, 3, 4)), "desert pyramid covers full 2..4 range: " + desertSeen);
        check(strongholdSeen.equals(Set.of(8, 9, 10, 11, 12, 13, 14, 15, 16)), "stronghold covers full 8..16 range: " + strongholdSeen);

        int mineshaftPlaced = 0;
        int dungeonPlaced = 0;
        int samples = 2000;
        for (int i = 0; i < samples; i++) {
            long seed = VanillaStructureBoardRules.mixSeed(987654321L, i * 104729L);
            int m = VanillaStructureBoardRules.quota(StructureKind.MINESHAFT, seed);
            check(m == 0 || (m >= 3 && m <= 7), "mineshaft quota must be 0 or 3..7: " + m);
            if (m > 0) mineshaftPlaced++;

            int dg = VanillaStructureBoardRules.quota(StructureKind.DUNGEON, seed);
            check(dg >= 0 && dg <= 2, "dungeon quota must be 0..2: " + dg);
            if (dg > 0) dungeonPlaced++;
        }
        double mineshaftRate = (double) mineshaftPlaced / samples;
        double dungeonRate = (double) dungeonPlaced / samples;
        check(mineshaftRate > 0.75 && mineshaftRate < 0.85,
                "mineshaft placement probability should stay near 80%, got " + mineshaftRate);
        check(dungeonRate > 0.35 && dungeonRate < 0.45,
                "dungeon placement probability should stay near 40%, got " + dungeonRate);

        // Configurable overrides
        long cfgSeed = VanillaStructureBoardRules.mixSeed(555L, 999L);
        check(VanillaStructureBoardRules.quota(StructureKind.MINESHAFT, cfgSeed, 0, 3, 7) == 0,
                "0% chance must always return 0");
        int forced = VanillaStructureBoardRules.quota(StructureKind.MINESHAFT, cfgSeed, 100, 5, 5);
        check(forced == 5, "100% chance with min=max=5 must return 5, got " + forced);
        int swapped = VanillaStructureBoardRules.quota(StructureKind.STRONGHOLD, cfgSeed, 100, 10, 4);
        check(swapped == 10, "inverted max < min safely clamps max to min: " + swapped);

        // Concealed sticky board deterministic probability distribution
        int concealedCount = 0;
        for (int i = 0; i < 1000; i++) {
            Pos pos = new Pos(i * 3, 64, -i * 5);
            check(!VanillaStructureBoardRules.shouldConcealBoard(cfgSeed, pos, 0), "0% concealed chance never conceals");
            check(VanillaStructureBoardRules.shouldConcealBoard(cfgSeed, pos, 100), "100% concealed chance always conceals");
            boolean c = VanillaStructureBoardRules.shouldConcealBoard(cfgSeed, pos, 30);
            check(c == VanillaStructureBoardRules.shouldConcealBoard(cfgSeed, pos, 30), "concealed roll must be deterministic");
            if (c) concealedCount++;
        }
        check(concealedCount > 240 && concealedCount < 360,
                "30% concealed chance should land near 300/1000, got " + concealedCount);
    }

    private static void supportAndClearanceRules() {
        Pos target = new Pos(10, 65, 10);
        Map<Pos, BlockSample> world = flatRoom(target);
        check(VanillaStructureBoardRules.isSafeSpot(target, sampleLookup(world)),
                "clean air above solid stone bricks is safe");

        // Target or headroom blocked / wet
        for (BlockSample invalidAt : List.of(
                new BlockSample(false, true, false, false, "minecraft:sandstone"),
                new BlockSample(true, false, true, false, "minecraft:water"),
                new BlockSample(false, false, false, false, "minecraft:oak_fence"))) {
            Map<Pos, BlockSample> blockedTarget = flatRoom(target);
            blockedTarget.put(target, invalidAt);
            check(!VanillaStructureBoardRules.isSafeSpot(target, sampleLookup(blockedTarget)),
                    "occupied or fluid target must be rejected: " + invalidAt.blockId());

            Map<Pos, BlockSample> blockedHead = flatRoom(target);
            blockedHead.put(new Pos(target.x(), target.y() + 1, target.z()), invalidAt);
            check(!VanillaStructureBoardRules.isSafeSpot(target, sampleLookup(blockedHead)),
                    "blocked or fluid headroom must be rejected: " + invalidAt.blockId());
        }

        // Non-sturdy, fluid, or block-entity support
        for (BlockSample badSupport : List.of(
                new BlockSample(false, false, false, false, "minecraft:cobblestone"),
                new BlockSample(false, true, true, false, "minecraft:waterlogged_stone"),
                new BlockSample(false, true, false, true, "minecraft:sandstone"))) {
            Map<Pos, BlockSample> room = flatRoom(target);
            room.put(new Pos(target.x(), target.y() - 1, target.z()), badSupport);
            check(!VanillaStructureBoardRules.isSafeSpot(target, sampleLookup(room)),
                    "non-sturdy, fluid, or block-entity support rejected");
        }

        // Explicit forbidden support blocks even when reported as sturdy top face (e.g. top slabs, upside-down stairs)
        for (String forbiddenSupport : List.of(
                "minecraft:oak_stairs", "minecraft:cobblestone_stairs", "minecraft:sandstone_stairs",
                "minecraft:stone_slab", "minecraft:smooth_stone_slab", "minecraft:oak_slab",
                "minecraft:ice", "minecraft:packed_ice", "minecraft:blue_ice", "minecraft:frosted_ice",
                "minecraft:farmland",
                "minecraft:oak_trapdoor", "minecraft:iron_trapdoor",
                "minecraft:stone_pressure_plate", "minecraft:oak_pressure_plate", "minecraft:heavy_weighted_pressure_plate",
                "minecraft:rail", "minecraft:powered_rail", "minecraft:detector_rail", "minecraft:activator_rail",
                "mfqm:sticky_board", "mfqm:sandstone_trap")) {
            Map<Pos, BlockSample> room = flatRoom(target);
            room.put(new Pos(target.x(), target.y() - 1, target.z()),
                    new BlockSample(false, true, false, false, forbiddenSupport));
            check(!VanillaStructureBoardRules.isSafeSpot(target, sampleLookup(room)),
                    "forbidden support block rejected: " + forbiddenSupport);
        }

        // Valid natural structure supports
        for (String validSupport : List.of(
                "minecraft:sandstone", "minecraft:cut_sandstone", "minecraft:cobblestone",
                "minecraft:mossy_cobblestone", "minecraft:stone_bricks", "minecraft:oak_planks", "minecraft:dirt")) {
            Map<Pos, BlockSample> room = flatRoom(target);
            room.put(new Pos(target.x(), target.y() - 1, target.z()),
                    new BlockSample(false, true, false, false, validSupport));
            check(VanillaStructureBoardRules.isSafeSpot(target, sampleLookup(room)),
                    "valid full support accepted: " + validSupport);
        }
    }

    private static void hazardRadiusExclusions() {
        Pos target = new Pos(0, 64, 0);
        List<String> allHazards = List.of(
                "minecraft:redstone_wire",
                "minecraft:tripwire",
                "minecraft:tripwire_hook",
                "minecraft:dispenser",
                "minecraft:dropper",
                "minecraft:repeater",
                "minecraft:comparator",
                "minecraft:lever",
                "minecraft:stone_pressure_plate",
                "minecraft:oak_pressure_plate",
                "minecraft:oak_button",
                "minecraft:stone_button",
                "minecraft:tnt",
                "minecraft:chest",
                "minecraft:trapped_chest",
                "minecraft:copper_chest",
                "minecraft:spawner",
                "minecraft:end_portal_frame",
                "minecraft:end_portal",
                "minecraft:rail",
                "minecraft:powered_rail",
                "minecraft:ladder");

        List<Pos> withinRadius2 = List.of(
                new Pos(2, 64, 0),   // distSqr = 4
                new Pos(1, 65, 1),   // distSqr = 3
                new Pos(0, 62, 0),   // distSqr = 4 (2 blocks below)
                new Pos(-1, 64, -1)  // distSqr = 2
        );
        for (String hazard : allHazards) {
            for (Pos offset : withinRadius2) {
                Map<Pos, BlockSample> room = flatRoom(target);
                room.put(offset, new BlockSample(false, true, false, false, hazard));
                check(!VanillaStructureBoardRules.isSafeSpot(target, sampleLookup(room)),
                        "hazard " + hazard + " within radius 2 at " + offset + " must forbid placement");
            }
        }

        // Hazards strictly outside radius 2 (distSqr > 4) must not block
        for (Pos outside : List.of(new Pos(2, 65, 0), new Pos(2, 64, 2), new Pos(3, 64, 0))) {
            Map<Pos, BlockSample> room = flatRoom(target);
            room.put(outside, new BlockSample(false, true, false, false, "minecraft:tnt"));
            check(VanillaStructureBoardRules.isSafeSpot(target, sampleLookup(room)),
                    "hazard outside radius 2 (distSqr=" + target.distSqr(outside) + ") must not block");
        }

        // Mineshaft mode allows adjacent rails beside a clear walkable floor tile, while still forbidding
        // rail support underneath and keeping full hazard radius for chests/spawners/TNT.
        Map<Pos, BlockSample> corridor = flatRoom(target);
        corridor.put(new Pos(1, 64, 0), new BlockSample(false, false, false, false, "minecraft:rail"));
        check(!VanillaStructureBoardRules.isSafeSpot(target, false, sampleLookup(corridor)),
                "default mode still keeps radius-2 exclusion around rails");
        check(VanillaStructureBoardRules.isSafeSpot(target, true, sampleLookup(corridor)),
                "mineshaft mode permits boards adjacent to corridor rails");
        corridor.put(new Pos(0, 63, 0), new BlockSample(false, true, false, false, "minecraft:rail"));
        check(!VanillaStructureBoardRules.isSafeSpot(target, true, sampleLookup(corridor)),
                "mineshaft mode still forbids placing a board on top of a rail");
        Map<Pos, BlockSample> mineshaftSpawner = flatRoom(target);
        mineshaftSpawner.put(new Pos(1, 64, 0), new BlockSample(false, true, false, true, "minecraft:spawner"));
        check(!VanillaStructureBoardRules.isSafeSpot(target, true, sampleLookup(mineshaftSpawner)),
                "mineshaft mode still excludes spawners within radius 2");
    }

    private static void desertPyramidPitExclusions() {
        // 21x15x21 desert pyramid with hall floor block at y=64 (walkable air at y=65), center (10, *, 10)
        Box pyramid = new Box(0, 64, 0, 20, 78, 20);
        // Center 3x3 terracotta cover & shaft must be rejected at hall floor and above
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                check(!VanillaStructureBoardRules.isDesertPyramidSafe(new Pos(10 + dx, 65, 10 + dz), pyramid),
                        "center 3x3 pit cover rejected at (" + (10 + dx) + ", 65, " + (10 + dz) + ")");
                check(!VanillaStructureBoardRules.isDesertPyramidSafe(new Pos(10 + dx, 69, 10 + dz), pyramid),
                        "center 3x3 column rejected on upper floor");
            }
        }
        // Subterranean pit shaft / pressure plate / TNT / cellar levels (y < 65) rejected everywhere
        for (int y : List.of(51, 53, 60, 64)) {
            check(!VanillaStructureBoardRules.isDesertPyramidSafe(new Pos(4, y, 4), pyramid),
                    "below hall floor rejected at y=" + y);
        }
        // Outer hall floor outside 3x3 center is safe
        check(VanillaStructureBoardRules.isDesertPyramidSafe(new Pos(8, 65, 8), pyramid),
                "corner outside 3x3 trap shaft on hall floor is safe");
        check(VanillaStructureBoardRules.isDesertPyramidSafe(new Pos(15, 65, 15), pyramid),
                "hall side outside 3x3 trap shaft is safe");
    }

    private static void strongholdAndMineshaftPieceFilters() {
        check(!VanillaStructureBoardRules.isEligibleStrongholdRole(StrongholdPieceRole.PORTAL_ROOM),
                "stronghold portal room excluded");
        check(!VanillaStructureBoardRules.isEligibleStrongholdRole(StrongholdPieceRole.STAIRS),
                "stronghold stairs excluded");
        check(!VanillaStructureBoardRules.isEligibleStrongholdRole(StrongholdPieceRole.FILLER),
                "stronghold filler excluded");
        check(VanillaStructureBoardRules.isEligibleStrongholdRole(StrongholdPieceRole.ROOM_OR_CORRIDOR),
                "stronghold rooms/corridors eligible");

        for (String excluded : List.of(
                "minecraft:stronghold_portal_room", "minecraft:shpr",
                "minecraft:stronghold_stairs_down", "minecraft:shsd",
                "minecraft:stronghold_straight_stairs_down", "minecraft:shssd",
                "minecraft:stronghold_start", "minecraft:shstart",
                "minecraft:stronghold_filler_corridor", "minecraft:shfc")) {
            check(VanillaStructureBoardRules.isExcludedStrongholdPieceName(excluded),
                    "excluded stronghold piece id: " + excluded);
        }
        for (String allowed : List.of(
                "minecraft:stronghold_library", "minecraft:stronghold_prison_hall",
                "minecraft:stronghold_five_crossing", "minecraft:stronghold_room_crossing")) {
            check(!VanillaStructureBoardRules.isExcludedStrongholdPieceName(allowed),
                    "eligible stronghold piece id: " + allowed);
        }

        check(VanillaStructureBoardRules.isExcludedMineshaftPieceName("minecraft:mine_shaft_stairs"),
                "mineshaft stairs excluded");
        check(!VanillaStructureBoardRules.isExcludedMineshaftPieceName("minecraft:mine_shaft_room"),
                "mineshaft room eligible");
        check(!VanillaStructureBoardRules.isExcludedMineshaftPieceName("minecraft:mine_shaft_crossing"),
                "mineshaft crossing eligible");

        // Mineshaft piece selection prefers rooms/crossings over corridors
        List<PieceSlice> mineshaftSlices = List.of(
                new PieceSlice(0, new Box(0, 20, 0, 10, 24, 10), new ChunkKey(0, 0), true),
                new PieceSlice(1, new Box(20, 20, 0, 25, 22, 10), new ChunkKey(1, 0), false),
                new PieceSlice(2, new Box(40, 20, 0, 45, 22, 10), new ChunkKey(2, 0), false));
        List<PieceSlice> pickedShaft = VanillaStructureBoardRules.selectPieces(mineshaftSlices, 1, 16, 42L);
        check(pickedShaft.size() == 1 && pickedShaft.get(0).preferred(),
                "mineshaft selection prefers rail-free room/crossing over corridor");
    }

    private static void minimumSpacingAndCrossChunkQuota() {
        check(VanillaStructureBoardRules.minBoardDistanceSqr(StructureKind.JUNGLE_TEMPLE) >= 9,
                "jungle temple min spacing >= 9");
        check(VanillaStructureBoardRules.minBoardDistanceSqr(StructureKind.DUNGEON) >= 9,
                "dungeon min spacing >= 9");
        check(VanillaStructureBoardRules.minBoardDistanceSqr(StructureKind.DESERT_PYRAMID) >= 9,
                "desert pyramid min spacing >= 9");
        check(VanillaStructureBoardRules.minBoardDistanceSqr(StructureKind.STRONGHOLD) >= 16,
                "stronghold min spacing >= 16");
        check(VanillaStructureBoardRules.minBoardDistanceSqr(StructureKind.MINESHAFT) >= 16,
                "mineshaft min spacing >= 16");

        // Dense grid of candidates: enforce distSqr >= 16 and determinism regardless of input order
        List<Pos> grid = new ArrayList<>();
        for (int x = 0; x < 10; x++) {
            for (int z = 0; z < 10; z++) {
                grid.add(new Pos(x, 65, z));
            }
        }
        List<Pos> pickedA = VanillaStructureBoardRules.selectBoards(grid, 3, 16, 777L);
        List<Pos> shuffledInput = new ArrayList<>(grid);
        Collections.shuffle(shuffledInput, new Random(99L));
        List<Pos> pickedB = VanillaStructureBoardRules.selectBoards(shuffledInput, 3, 16, 777L);
        check(pickedA.equals(pickedB), "selection must be deterministic regardless of candidate order");
        check(pickedA.size() == 3, "dense 10x10 grid yields full quota 3 with distSqr >= 16");
        for (int i = 0; i < pickedA.size(); i++) {
            for (int j = i + 1; j < pickedA.size(); j++) {
                check(pickedA.get(i).distSqr(pickedA.get(j)) >= 16,
                        "selected boards violate distSqr >= 16: " + pickedA.get(i) + " vs " + pickedA.get(j));
            }
        }

        // Existing neighbor boards constrain new placement
        List<Pos> closeCandidates = List.of(new Pos(0, 65, 0), new Pos(2, 65, 0), new Pos(3, 65, 0), new Pos(4, 65, 0));
        List<Pos> withExisting9 = VanillaStructureBoardRules.selectBoards(
                closeCandidates, List.of(new Pos(0, 65, 0)), 2, 9, 1L);
        for (Pos pos : withExisting9) {
            check(pos.distSqr(new Pos(0, 65, 0)) >= 9, "respects existing board distSqr >= 9: " + pos);
        }
        List<Pos> withExisting16 = VanillaStructureBoardRules.selectBoards(
                closeCandidates, List.of(new Pos(0, 65, 0)), 2, 16, 1L);
        check(withExisting16.equals(List.of(new Pos(4, 65, 0))),
                "respects existing board distSqr >= 16: " + withExisting16);

        // Cross-chunk quota allocation sums strictly to total quota, never quota per chunk
        List<ChunkKey> fourChunks = List.of(
                new ChunkKey(0, 0), new ChunkKey(1, 0), new ChunkKey(0, 1), new ChunkKey(1, 1));
        for (int q = 1; q <= 3; q++) {
            Map<ChunkKey, Integer> alloc = VanillaStructureBoardRules.allocateQuotaAcrossChunks(fourChunks, q, 31415L + q);
            int sum = alloc.values().stream().mapToInt(Integer::intValue).sum();
            check(sum == q, "cross-chunk allocation must sum to structure quota " + q + ", got " + sum);
        }
    }

    private static void primaryFloorAndClusterSelection() {
        Box pyramid = new Box(0, 64, 0, 20, 78, 20);
        check(VanillaStructureBoardRules.isDesertPyramidPrimaryHall(new Pos(6, 65, 6), pyramid),
                "desert pyramid main hall interior accepted as primary");
        check(!VanillaStructureBoardRules.isDesertPyramidPrimaryHall(new Pos(10, 65, 10), pyramid),
                "desert pyramid 3x3 pit cover excluded from primary");
        check(!VanillaStructureBoardRules.isDesertPyramidPrimaryHall(new Pos(6, 69, 6), pyramid),
                "desert pyramid upper floor excluded from primary");
        check(!VanillaStructureBoardRules.isDesertPyramidPrimaryHall(new Pos(1, 65, 1), pyramid),
                "desert pyramid outer tower edge excluded from primary");

        Box temple = new Box(0, 64, 0, 11, 74, 14);
        check(VanillaStructureBoardRules.isJungleTemplePrimaryFloor(new Pos(5, 65, 7), temple),
                "jungle temple main entrance hall accepted as primary");
        check(!VanillaStructureBoardRules.isJungleTemplePrimaryFloor(new Pos(5, 68, 7), temple),
                "jungle temple upper floor excluded from primary");
        check(!VanillaStructureBoardRules.isJungleTemplePrimaryFloor(new Pos(0, 65, 7), temple),
                "jungle temple outer wall excluded from primary");

        List<Pos> primaryGrid = new ArrayList<>();
        for (int x = 0; x < 10; x++) {
            for (int z = 0; z < 10; z++) {
                primaryGrid.add(new Pos(x, 65, z));
            }
        }
        List<Pos> fallbackSpots = List.of(new Pos(20, 69, 20), new Pos(25, 69, 25));

        int totalPairsObserved = 0;
        int totalSinglesObserved = 0;
        for (int s = 0; s < 100; s++) {
            long seed = VanillaStructureBoardRules.mixSeed(424242L, s * 997L);
            List<Pos> chosen = VanillaStructureBoardRules.selectBoardsWithClusters(
                    primaryGrid, fallbackSpots, List.of(), 4, 9, 1, seed);
            check(chosen.equals(VanillaStructureBoardRules.selectBoardsWithClusters(
                    primaryGrid, fallbackSpots, List.of(), 4, 9, 1, seed)),
                    "cluster selection must be deterministic");
            check(chosen.size() == 4, "dense primary grid fills full quota 4: " + chosen.size());
            check(chosen.stream().allMatch(primaryGrid::contains),
                    "primary candidates must be exhausted before any fallback spot is used");

            int adjacentLinks = 0;
            for (int i = 0; i < chosen.size(); i++) {
                for (int j = i + 1; j < chosen.size(); j++) {
                    int distSqr = chosen.get(i).distSqr(chosen.get(j));
                    if (distSqr == 1) adjacentLinks++;
                    else check(distSqr >= 9, "distinct clusters respect minClusterDistSqr >= 9: " + distSqr);
                }
            }
            check(adjacentLinks <= 1, "maxPairs=1 bounds pairs to at most one cardinal pair: " + adjacentLinks);
            if (adjacentLinks == 1) totalPairsObserved++;
            else totalSinglesObserved++;
        }
        check(totalPairsObserved > 10 && totalSinglesObserved > 10,
                "selection mixes both connected pairs (" + totalPairsObserved + ") and pure singles (" + totalSinglesObserved + ")");

        List<PieceSlice> slices = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            slices.add(new PieceSlice(i, new Box(i * 20, 30, 0, i * 20 + 8, 35, 8), new ChunkKey(i * 2, 0), false));
        }
        Map<Integer, Integer> allocated = VanillaStructureBoardRules.allocatePieceQuotas(slices, 6, 16, 2, 12345L);
        check(allocated.equals(VanillaStructureBoardRules.allocatePieceQuotas(slices, 6, 16, 2, 12345L)),
                "piece quota allocation must be deterministic");
        int sum = allocated.values().stream().mapToInt(Integer::intValue).sum();
        check(sum == 6, "piece quota allocation sums to total quota 6, got " + sum);
        check(allocated.values().stream().allMatch(v -> v >= 1 && v <= 2),
                "each selected piece receives 1 or 2 boards");
    }

    private static Map<Pos, BlockSample> flatRoom(Pos center) {
        Map<Pos, BlockSample> map = new HashMap<>();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                map.put(new Pos(center.x() + dx, center.y() - 1, center.z() + dz), SOLID_STONE);
                for (int dy = 0; dy <= 3; dy++) {
                    map.put(new Pos(center.x() + dx, center.y() + dy, center.z() + dz), AIR);
                }
            }
        }
        return map;
    }

    private static java.util.function.Function<Pos, BlockSample> sampleLookup(Map<Pos, BlockSample> map) {
        return pos -> map.getOrDefault(pos, SOLID_STONE);
    }

    private static void check(boolean condition, String description) {
        checks++;
        if (!condition) throw new AssertionError(description);
    }
}
