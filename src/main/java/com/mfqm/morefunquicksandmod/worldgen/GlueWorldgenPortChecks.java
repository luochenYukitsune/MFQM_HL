package com.mfqm.morefunquicksandmod.worldgen;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.block.StickyBoardBlock;
import com.mfqm.morefunquicksandmod.registry.ModBlocks;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;

/** Actual feature and structure placement in the isolated port-check world. */
public final class GlueWorldgenPortChecks {
    private static final ResourceLocation POOL = MFQM.id("glue_pool");
    private static final TagKey<Biome> ELIGIBLE = TagKey.create(Registries.BIOME, MFQM.id("glue_pool_eligible"));

    public static List<String> verify(ServerLevel level) {
        require(BuiltInRegistries.FEATURE.containsKey(POOL), "Glue pool feature must be registered");
        var configured = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE)
                .getOrThrow(ResourceKey.create(Registries.CONFIGURED_FEATURE, POOL));
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var forest = biomes.getHolderOrThrow(Biomes.FOREST);
        require(forest.is(ELIGIBLE) && biomes.getHolderOrThrow(Biomes.SWAMP).is(ELIGIBLE), "Forests and swamps are glue-pool candidates");
        require(!biomes.getHolderOrThrow(Biomes.DESERT).is(ELIGIBLE) && !biomes.getHolderOrThrow(Biomes.NETHER_WASTES).is(ELIGIBLE), "Dry and Nether biomes are excluded");
        var placed = level.registryAccess().registryOrThrow(Registries.PLACED_FEATURE)
                .getOrThrow(ResourceKey.create(Registries.PLACED_FEATURE, POOL));
        require(forest.value().getGenerationSettings().hasFeature(placed)
                && biomes.getHolderOrThrow(Biomes.SWAMP).value().getGenerationSettings().hasFeature(placed), "Biome modifier injects glue pool into forests and swamps");
        require(!biomes.getHolderOrThrow(Biomes.DESERT).value().getGenerationSettings().hasFeature(placed), "Biome modifier excludes deserts");
        var results = new ArrayList<String>();
        results.add("glue pool configured feature and wet-Overworld biome tag resolve");
        BlockPos base = new BlockPos(216, 220, 120);
        var saved = new LinkedHashMap<BlockPos, BlockState>();
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) for (int y = -9; y <= 2; y++) {
            var at = base.offset(x, y, z); level.getChunkAt(at); saved.put(at, level.getBlockState(at));
        }
        boolean enabled = ModConfig.SERVER.genGluePools.get();
        int chance = ModConfig.SERVER.gluePoolChance.get();
        int shallowSetting = ModConfig.SERVER.gluePoolShallowDepth.get();
        int minSetting = ModConfig.SERVER.gluePoolMinDeepDepth.get();
        int maxSetting = ModConfig.SERVER.gluePoolMaxDeepDepth.get();
        try {
            ModConfig.SERVER.genGluePools.set(true); ModConfig.SERVER.gluePoolChance.set(1);
            ModConfig.SERVER.gluePoolShallowDepth.set(1); ModConfig.SERVER.gluePoolMinDeepDepth.set(3); ModConfig.SERVER.gluePoolMaxDeepDepth.set(4);
            WorldGenLevel wet = fixture(level, forest, null);
            boolean shallow = false, deep = false;
            for (int seed = 0; seed < 64 && !(shallow && deep); seed++) {
                terrain(level, base, false);
                require(configured.place(wet, level.getChunkSource().getGenerator(), RandomSource.create(seed), base), "Valid sealed wet terrain must produce a pool");
                int depth = 0;
                for (int y = -1; y >= -8; y--) if (level.getBlockState(base.above(y)).is(ModBlocks.byId("glue"))) depth++; else break;
                shallow |= depth == 1; deep |= depth >= 3 && depth <= 4;
                require(depth == 1 || depth >= 3 && depth <= 4, "Pool depth is shallow 1 or deep 3..4");
                require(!level.getBlockState(base.below(depth + 1)).isAir(), "Pool floor remains sealed");
                for (var at : saved.keySet()) if (level.getBlockState(at).is(ModBlocks.byId("glue")))
                    require(new ChunkPos(at).equals(new ChunkPos(base)), "Pool writes stay inside candidate chunk");
            }
            require(shallow && deep, "Deterministic seeds cover both shallow and deep glue pools");
            results.add("actual glue placement produces shallow/deep sealed pools inside its candidate chunk");
            terrain(level, base, false);
            for (int x = -4; x < 0; x++) for (int z = -4; z <= 4; z++)
                level.setBlock(base.offset(x, 0, z), Blocks.DIRT.defaultBlockState(), 2);
            require(configured.place(wet, level.getChunkSource().getGenerator(), RandomSource.create(1), base),
                    "A one-block natural bank must permit a sealed glue pool instead of requiring perfectly flat terrain");
            require(level.getBlockState(base.below()).is(ModBlocks.byId("glue"))
                    && !level.getBlockState(base.below(5)).isAir(), "Gentle bank pool remains underground and sealed");
            terrain(level, base, false);
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++)
                level.setBlock(base.offset(x, 2, z), Blocks.OAK_LEAVES.defaultBlockState(), 2);
            require(configured.place(wet, level.getChunkSource().getGenerator(), RandomSource.create(1), base.above(3)),
                    "Forest canopy height must resolve natural ground below leaves before pool excavation");
            require(level.getBlockState(base.below()).is(ModBlocks.byId("glue"))
                    && level.getBlockState(base.above(2)).is(Blocks.OAK_LEAVES), "Pool stays below its canopy without removing leaves above headroom");
            results.add("sealed pools accept gentle natural banks and resolve forest canopy to ground without flattening the area");
            terrain(level, base, false);
            for (int x = -4; x < 0; x++) for (int z = -4; z <= 4; z++) for (int y = 0; y < 3; y++)
                level.setBlock(base.offset(x, y, z), Blocks.DIRT.defaultBlockState(), 2);
            require(!configured.place(wet, level.getChunkSource().getGenerator(), RandomSource.create(1), base)
                    && level.getBlockState(base.below()).is(Blocks.DIRT), "A steep bank is rejected without partial excavation");
            for (var protectedBlock : List.of(Blocks.BEDROCK, Blocks.WATER, Blocks.CHEST, Blocks.OAK_LOG, Blocks.STONE_BRICKS)) {
                terrain(level, base, false);
                level.setBlock(base.below(), protectedBlock.defaultBlockState(), 2);
                require(!configured.place(wet, level.getChunkSource().getGenerator(), RandomSource.create(1), base)
                        && level.getBlockState(base.below()).is(protectedBlock) && level.getBlockState(base.below(2)).is(Blocks.DIRT),
                        "Ground resolver preserves protected block, liquid, tree or structure: " + protectedBlock);
            }
            results.add("slope adaptation still rejects steep banks, liquids, bedrock, block entities, trunks and artificial structure blocks before excavation");
            terrain(level, base, false);
            ModConfig.SERVER.gluePoolShallowDepth.set(7); ModConfig.SERVER.gluePoolMinDeepDepth.set(7); ModConfig.SERVER.gluePoolMaxDeepDepth.set(7);
            require(configured.place(wet, level.getChunkSource().getGenerator(), RandomSource.create(1), base)
                    && level.getBlockState(base.below(7)).is(ModBlocks.byId("glue"))
                    && level.getBlockState(base.below(8)).is(Blocks.DIRT), "Configured pool depth changes actual excavation");
            ModConfig.SERVER.gluePoolShallowDepth.set(1); ModConfig.SERVER.gluePoolMinDeepDepth.set(3); ModConfig.SERVER.gluePoolMaxDeepDepth.set(4);
            terrain(level, base, false); ModConfig.SERVER.genGluePools.set(false);
            require(!configured.place(wet, level.getChunkSource().getGenerator(), RandomSource.create(1), base), "Disabled glue worldgen performs no placement");
            require(level.getBlockState(base.below()).is(Blocks.DIRT), "Disabled generator leaves terrain untouched");
            ModConfig.SERVER.genGluePools.set(true);
            ModConfig.SERVER.gluePoolChance.set(10000); terrain(level, base, false);
            require(!configured.place(wet, level.getChunkSource().getGenerator(), RandomSource.create(1), base)
                    && level.getBlockState(base.below()).is(Blocks.DIRT), "Configured rarity skips candidates without excavation");
            ModConfig.SERVER.gluePoolChance.set(1);
            var nether = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
            require(nether != null && !configured.place(fixture(nether, forest, null), nether.getChunkSource().getGenerator(), RandomSource.create(1), base), "Glue pools reject other dimensions even with an eligible biome");
            terrain(level, base, true);
            require(!configured.place(wet, level.getChunkSource().getGenerator(), RandomSource.create(1), base), "Open cave under pool rejects the whole placement");
            terrain(level, base, false);
            require(!configured.place(fixture(level, biomes.getHolderOrThrow(Biomes.DESERT), null), level.getChunkSource().getGenerator(), RandomSource.create(1), base), "Feature itself rejects dry biome");
            terrain(level, base, false);
            require(!configured.place(fixture(level, forest, base.below()), level.getChunkSource().getGenerator(), RandomSource.create(1), base), "Forbidden write rejects pool before changing terrain");
            require(level.getBlockState(base.below()).is(Blocks.DIRT), "Rejected placement cannot leave a partial pool");
            terrain(level, base, false);
            // A live ServerLevel has discarded worldgen-only maps after chunk generation.
            // Rebuild the fixture's actual WG surface instead of triggering lazy-map ERROR logging.
            net.minecraft.world.level.levelgen.Heightmap.primeHeightmaps(level.getChunkAt(base),
                    java.util.EnumSet.of(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG));
            require(configured.place(wet, level.getChunkSource().getGenerator(), RandomSource.create(1), base.west(8)), "Boundary candidate moves its complete seal inside its chunk");
            for (var at : saved.keySet()) if (level.getBlockState(at).is(ModBlocks.byId("glue")))
                require(new ChunkPos(at).equals(new ChunkPos(base.west(8))), "Boundary candidate writes cannot cross chunks");
            results.add("disabled, dry, leaking and unwritable glue sites are rejected before modifying terrain");
        } finally {
            ModConfig.SERVER.genGluePools.set(enabled); ModConfig.SERVER.gluePoolChance.set(chance);
            ModConfig.SERVER.gluePoolShallowDepth.set(shallowSetting); ModConfig.SERVER.gluePoolMinDeepDepth.set(minSetting); ModConfig.SERVER.gluePoolMaxDeepDepth.set(maxSetting);
            for (var entry : saved.entrySet()) level.setBlock(entry.getKey(), entry.getValue(), 2);
        }
        verifyTomb(level, results);
        verifyVanillaStructures(level, results);
        verifyLegacyTerrainWaterExclusion(level, results);
        var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.atCenterOf(base))
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
        for (String name : List.of("desert_tomb", "desert_tomb_rare")) {
            var table = level.getServer().getLootData().getLootTable(MFQM.id("chests/" + name));
            boolean board = false, material = false;
            for (int seed = 0; seed < 2048 && !(board && material); seed++) for (var stack : table.getRandomItems(params, seed)) {
                board |= stack.is(com.mfqm.morefunquicksandmod.registry.ModItems.byId("sticky_board"));
                material |= stack.is(com.mfqm.morefunquicksandmod.registry.ModItems.byId("glue_bucket")) || stack.is(net.minecraft.world.item.Items.SLIME_BALL);
            }
            require(board && material, "Actual tomb chest loot must offer boards and glue materials: " + name);
        }
        results.add("both actual tomb chest tables generate sticky boards and glue materials");
        return results;
    }

    private static void terrain(ServerLevel level, BlockPos base, boolean cave) {
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) for (int y = -9; y <= 2; y++)
            level.setBlock(base.offset(x, y, z), y < 0 ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        if (cave) for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++)
            level.setBlock(base.offset(x, -2, z), Blocks.AIR.defaultBlockState(), 2);
    }

    private static WorldGenLevel fixture(ServerLevel level, Holder<Biome> biome, BlockPos rejected) {
        return (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(), new Class<?>[] {WorldGenLevel.class}, (proxy, method, args) -> {
            String name = method.getName();
            if (name.equals("getBiome") || name.equals("m_204166_")) return biome;
            if ((name.equals("ensureCanWrite") || name.equals("m_180807_")) && rejected != null && rejected.equals(args[0])) return false;
            try { return method.invoke(level, args); }
            catch (InvocationTargetException failure) { throw failure.getCause(); }
        });
    }

    private static void verifyTomb(ServerLevel level, List<String> results) {
        BlockPos origin = new BlockPos(320, 200, 320);
        var saved = new LinkedHashMap<BlockPos, BlockState>();
        for (int x = 0; x < 48; x++) for (int z = 0; z < 27; z++) for (int y = 0; y < 20; y++) {
            var at = origin.offset(x, y, z); level.getChunkAt(at); saved.put(at, level.getBlockState(at));
        }
        boolean enabled = ModConfig.SERVER.genStickyBoards.get();
        try {
            ModConfig.SERVER.genStickyBoards.set(true);
            var piece = new DesertTombPiece(level.getStructureManager(), origin);
            var bounds = BoundingBox.fromCorners(origin, origin.offset(47, 19, 26));
            piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(4), bounds, new ChunkPos(origin), origin);
            int count = 0;
            var boardPositions = new java.util.HashSet<BlockPos>();
            for (var at : saved.keySet()) if (level.getBlockState(at).getBlock() instanceof StickyBoardBlock) {
                count++; boardPositions.add(at); require(StickyBoardBlock.isCoated(level.getBlockState(at)) && level.getBlockState(at).canSurvive(level, at), "Generated trap is coated and supported");
                require(at.getX() > origin.getX() + 3 && at.getX() < origin.getX() + 44 && at.getZ() > origin.getZ() + 3 && at.getZ() < origin.getZ() + 23, "Boards avoid entrance boundary");
            }
            require(count >= 1 && count <= 3, "Actual mod tomb contains one to three sticky boards");
            for (var block : piece.template().filterBlocks(origin, piece.placeSettings(), Blocks.CHEST)) require(level.getBlockState(block.pos()).is(Blocks.CHEST), "Boards cannot replace tomb chests");
            for (var block : piece.template().filterBlocks(origin, piece.placeSettings(), Blocks.SPAWNER)) require(level.getBlockState(block.pos()).is(Blocks.SPAWNER), "Boards cannot replace tomb spawners");
            for (int cx = 20; cx <= 22; cx++) for (int cz = 20; cz <= 21; cz++) {
                var chunk = new ChunkPos(cx, cz);
                var clipped = new BoundingBox(chunk.getMinBlockX(), origin.getY(), chunk.getMinBlockZ(), chunk.getMaxBlockX(), origin.getY() + 19, chunk.getMaxBlockZ());
                piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(cx * 31L + cz), clipped, chunk, origin);
            }
            var splitPositions = new java.util.HashSet<BlockPos>();
            for (var at : saved.keySet()) if (level.getBlockState(at).getBlock() instanceof StickyBoardBlock) splitPositions.add(at);
            require(splitPositions.equals(boardPositions), "Chunk-by-chunk tomb placement uses the same global one-to-three traps");
            ModConfig.SERVER.genStickyBoards.set(false);
            piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(4), bounds, new ChunkPos(origin), origin);
            for (var at : saved.keySet()) require(!(level.getBlockState(at).getBlock() instanceof StickyBoardBlock), "Disabled tomb trap generation adds no board");
            results.add("actual tomb placement preserves chest/spawners, adds 1..3 supported interior boards and respects config");
        } finally {
            ModConfig.SERVER.genStickyBoards.set(enabled);
            for (var entry : saved.entrySet()) level.setBlock(entry.getKey(), entry.getValue(), 2);
        }
    }

    private static void verifyLegacyTerrainWaterExclusion(ServerLevel level, List<String> results) {
        var terrainFeature = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE)
                .getOrThrow(ResourceKey.create(Registries.CONFIGURED_FEATURE, MFQM.id("terrain")));
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var river = biomes.getHolderOrThrow(Biomes.RIVER);
        var ocean = biomes.getHolderOrThrow(Biomes.OCEAN);
        var plains = biomes.getHolderOrThrow(Biomes.PLAINS);
        var swamp = biomes.getHolderOrThrow(Biomes.SWAMP);

        BlockPos origin = new BlockPos(248, 220, 120);
        var saved = new LinkedHashMap<BlockPos, BlockState>();
        for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) {
                for (int y = -7; y <= 2; y++) {
                    BlockPos at = origin.offset(x, y, z);
                    level.getChunkAt(at);
                    saved.put(at, level.getBlockState(at));
                }
            }
        }
        try {
            // Solid dry terrain fixture: river and ocean biomes must reject all pit placement.
            terrain(level, origin, false);
            for (var biome : List.of(river, ocean)) {
                WorldGenLevel aquaticLevel = fixture(level, biome, null);
                for (int seed = 0; seed < 32; seed++) {
                    require(!terrainFeature.place(aquaticLevel, level.getChunkSource().getGenerator(), RandomSource.create(seed), origin),
                            "Aquatic biome must forbid legacy terrain pit placement: " + registeredName(biome));
                }
                require(level.getBlockState(origin.below()).is(Blocks.DIRT),
                        "Rejected aquatic pit must leave ground untouched: " + registeredName(biome));
            }

            // Open-water surface fixture: even plains/swamp biomes must never generate pits on water.
            for (int x = -6; x <= 6; x++) {
                for (int z = -6; z <= 6; z++) {
                    for (int y = -7; y <= 2; y++) {
                        BlockState state = y <= -5 ? Blocks.DIRT.defaultBlockState()
                                : y <= -1 ? Blocks.WATER.defaultBlockState()
                                : Blocks.AIR.defaultBlockState();
                        level.setBlock(origin.offset(x, y, z), state, 2);
                    }
                }
            }
            for (var biome : List.of(plains, swamp)) {
                WorldGenLevel waterSurface = fixture(level, biome, null);
                for (int seed = 0; seed < 32; seed++) {
                    require(!terrainFeature.place(waterSurface, level.getChunkSource().getGenerator(), RandomSource.create(seed), origin),
                            "Open-water surface must reject legacy terrain pit in " + registeredName(biome));
                }
                require(level.getBlockState(origin.below()).is(Blocks.WATER),
                        "Open-water surface must remain untouched in " + registeredName(biome));
            }

            // Subsurface rim water at pit depth must reject deep pits even when y=-1..0 is dry.
            terrain(level, origin, false);
            for (int x = -4; x <= 4; x++) {
                for (int z = -4; z <= 4; z++) {
                    int distSq = x * x + z * z;
                    if (distSq > 4 && distSq <= 16) {
                        level.setBlock(origin.offset(x, -2, z), Blocks.WATER.defaultBlockState(), 2);
                    }
                }
            }
            WorldGenLevel rimWater = fixture(level, plains, null);
            for (int seed = 0; seed < 64; seed++) {
                terrainFeature.place(rimWater, level.getChunkSource().getGenerator(), RandomSource.create(seed), origin);
            }
            require(level.getBlockState(origin.below(2)).is(Blocks.DIRT),
                    "Rim water at pit depth must prevent deep pits from touching adjacent water");

            // Solid dry land in Plains should still generate a pit cleanly.
            terrain(level, origin, false);
            WorldGenLevel dryPlains = fixture(level, plains, null);
            boolean placedOnLand = false;
            for (int seed = 0; seed < 128 && !placedOnLand; seed++) {
                placedOnLand = terrainFeature.place(dryPlains, level.getChunkSource().getGenerator(), RandomSource.create(seed), origin);
            }
            require(placedOnLand, "Solid dry land in plains must remain eligible for legacy terrain pits");

            // Steep dune slope fixture: must be rejected without carving cliffs or protruding blocks.
            terrain(level, origin, false);
            for (int x = -6; x <= 6; x++) {
                for (int z = -6; z <= 6; z++) {
                    if (x < 0) {
                        level.setBlock(origin.offset(x, 0, z), Blocks.SAND.defaultBlockState(), 2);
                        level.setBlock(origin.offset(x, 1, z), Blocks.SAND.defaultBlockState(), 2);
                    } else if (x > 1) {
                        level.setBlock(origin.offset(x, -1, z), Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
            var desert = biomes.getHolderOrThrow(Biomes.DESERT);
            WorldGenLevel steepDesert = fixture(level, desert, null);
            for (int seed = 0; seed < 64; seed++) {
                require(!terrainFeature.place(steepDesert, level.getChunkSource().getGenerator(), RandomSource.create(seed), origin),
                        "Steep desert slope must reject pit placement without carving cliffs or hanging cylinders");
            }
            require(level.getBlockState(origin.below()).is(Blocks.DIRT),
                    "Rejected steep slope must leave ground untouched");

            // Flat dry desert must only generate sand-appropriate quicksand, never brown/sinking clay or tar.
            terrain(level, origin, false);
            WorldGenLevel flatDesert = fixture(level, desert, null);
            boolean placedInDesert = false;
            for (int seed = 0; seed < 128; seed++) {
                terrain(level, origin, false);
                if (terrainFeature.place(flatDesert, level.getChunkSource().getGenerator(), RandomSource.create(seed), origin)) {
                    placedInDesert = true;
                    BlockState placedBlock = level.getBlockState(origin.below());
                    require(placedBlock.is(ModBlocks.byId("quicksand")) || placedBlock.is(ModBlocks.byId("dry_quicksand")),
                            "Flat dry desert pit must only be quicksand or dry_quicksand, got " + placedBlock);
                }
            }
            require(placedInDesert, "Flat dry desert must still allow desert quicksand generation");
            results.add("legacy terrain excludes river/ocean, steep slopes and desert clay while retaining flat dry-land pits");
        } finally {
            for (var entry : saved.entrySet()) {
                level.setBlock(entry.getKey(), entry.getValue(), 2);
            }
        }
    }

    private static void verifyVanillaStructures(ServerLevel level, List<String> results) {
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        boolean allEnabled = ModConfig.SERVER.genStickyBoards.get();
        boolean jungleEnabled = ModConfig.SERVER.genJungleTempleStickyBoards.get();
        boolean desertEnabled = ModConfig.SERVER.genDesertPyramidStickyBoards.get();
        boolean strongholdEnabled = ModConfig.SERVER.genStrongholdStickyBoards.get();
        try {
            ModConfig.SERVER.genStickyBoards.set(true);
            ModConfig.SERVER.genDesertPyramidStickyBoards.set(true);
            var desert = structures.getHolderOrThrow(BuiltinStructures.DESERT_PYRAMID);
            var desertPlaced = generateAndPlaceStructure(level, desert, new ChunkPos(32, 32), true);
            require(desertPlaced.boards().size() >= 2 && desertPlaced.boards().size() <= 4,
                    "Desert pyramid must place 2..4 coated sticky boards via StructureStart.placeInChunk, got " + desertPlaced.boards().size());
            int hallFloorY = desertPlaced.bounds().minY() + 1;
            int centerX = Math.floorDiv(desertPlaced.bounds().minX() + desertPlaced.bounds().maxX(), 2);
            int centerZ = Math.floorDiv(desertPlaced.bounds().minZ() + desertPlaced.bounds().maxZ(), 2);
            boolean hasPrimaryHallBoard = false;
            for (BlockPos boardPos : desertPlaced.boards()) {
                require(Math.abs(boardPos.getX() - centerX) > 1 || Math.abs(boardPos.getZ() - centerZ) > 1,
                        "Desert pyramid sticky board must not sit over 3x3 central pit: " + boardPos);
                if (boardPos.getY() == hallFloorY) hasPrimaryHallBoard = true;
            }
            require(hasPrimaryHallBoard, "Desert pyramid must place at least one board on its primary hall floor");
            ModConfig.SERVER.genDesertPyramidStickyBoards.set(false);
            var desertDisabled = generateAndPlaceStructure(level, desert, new ChunkPos(32, 36), true);
            require(desertDisabled.boards().isEmpty(), "Disabling desert pyramid toggle must place 0 boards");

            ModConfig.SERVER.genJungleTempleStickyBoards.set(true);
            var jungle = structures.getHolderOrThrow(BuiltinStructures.JUNGLE_TEMPLE);
            var junglePlaced = generateAndPlaceStructure(level, jungle, new ChunkPos(32, 40), true);
            require(junglePlaced.boards().size() >= 2 && junglePlaced.boards().size() <= 4,
                    "Jungle temple must place 2..4 coated sticky boards via StructureStart.placeInChunk, got " + junglePlaced.boards().size());
            ModConfig.SERVER.genJungleTempleStickyBoards.set(false);
            var jungleDisabled = generateAndPlaceStructure(level, jungle, new ChunkPos(32, 44), true);
            require(jungleDisabled.boards().isEmpty(), "Disabling jungle temple toggle must place 0 boards");

            ModConfig.SERVER.genStrongholdStickyBoards.set(true);
            var stronghold = structures.getHolderOrThrow(BuiltinStructures.STRONGHOLD);
            var strongholdPlaced = generateAndPlaceStructure(level, stronghold, new ChunkPos(56, 56), false);
            require(strongholdPlaced.boards().size() >= 2 && strongholdPlaced.boards().size() <= 16,
                    "Stronghold must place 2..16 coated sticky boards via StructureStart.placeInChunk, got " + strongholdPlaced.boards().size());
            ModConfig.SERVER.genStrongholdStickyBoards.set(false);
            var strongholdDisabled = generateAndPlaceStructure(level, stronghold, new ChunkPos(72, 56), false);
            require(strongholdDisabled.boards().isEmpty(), "Disabling stronghold toggle must place 0 boards");

            results.add("vanilla desert pyramid, jungle temple and stronghold place coated sticky boards immediately via StructureStart.placeInChunk and respect toggles");
        } finally {
            ModConfig.SERVER.genStickyBoards.set(allEnabled);
            ModConfig.SERVER.genJungleTempleStickyBoards.set(jungleEnabled);
            ModConfig.SERVER.genDesertPyramidStickyBoards.set(desertEnabled);
            ModConfig.SERVER.genStrongholdStickyBoards.set(strongholdEnabled);
        }
    }

    private record PlacedStructureAudit(BoundingBox bounds, List<BlockPos> boards) {}

    private static PlacedStructureAudit generateAndPlaceStructure(
            ServerLevel level,
            Holder<net.minecraft.world.level.levelgen.structure.Structure> structureHolder,
            ChunkPos originChunk,
            boolean prepareFlatGround) {
        var saved = new LinkedHashMap<BlockPos, BlockState>();
        try {
            var generator = level.getChunkSource().getGenerator();
            net.minecraft.world.level.levelgen.structure.StructureStart start = null;
            ChunkPos chosenChunk = originChunk;
            // SinglePieceStructure validates noise height >= sea level before placement, so probe candidate chunks on random seeds.
            for (int step = 0; step < 256; step++) {
                ChunkPos candidate = new ChunkPos(originChunk.x + (step % 16) * 8, originChunk.z + (step / 16) * 8);
                var generated = structureHolder.value().generate(
                        level.registryAccess(),
                        generator,
                        generator.getBiomeSource(),
                        level.getChunkSource().randomState(),
                        level.getStructureManager(),
                        level.getSeed(),
                        candidate,
                        0,
                        level,
                        biome -> true);
                if (generated.isValid()) {
                    start = generated;
                    chosenChunk = candidate;
                    break;
                }
            }
            require(start != null && start.isValid(), "Generated test vanilla structure must be valid: " + registeredName(structureHolder));

            BoundingBox wholeBox = start.getBoundingBox();
            int minCx = net.minecraft.core.SectionPos.blockToSectionCoord(wholeBox.minX());
            int maxCx = net.minecraft.core.SectionPos.blockToSectionCoord(wholeBox.maxX());
            int minCz = net.minecraft.core.SectionPos.blockToSectionCoord(wholeBox.minZ());
            int maxCz = net.minecraft.core.SectionPos.blockToSectionCoord(wholeBox.maxZ());
            for (int cx = minCx - 1; cx <= maxCx + 1; cx++) {
                for (int cz = minCz - 1; cz <= maxCz + 1; cz++) {
                    level.getChunk(cx, cz);
                }
            }
            if (prepareFlatGround) {
                int flatMinCx = Math.min(minCx, chosenChunk.x);
                int flatMaxCx = Math.max(maxCx, chosenChunk.x + 2);
                int flatMinCz = Math.min(minCz, chosenChunk.z);
                int flatMaxCz = Math.max(maxCz, chosenChunk.z + 2);
                int flatMaxY = Math.min(level.getMaxBuildHeight() - 1, Math.max(84, wholeBox.maxY() + 4));
                for (int cx = flatMinCx; cx <= flatMaxCx; cx++) {
                    for (int cz = flatMinCz; cz <= flatMaxCz; cz++) {
                        var chunk = level.getChunk(cx, cz);
                        int x0 = cx << 4, z0 = cz << 4;
                        for (int x = x0; x < x0 + 16; x++) {
                            for (int z = z0; z < z0 + 16; z++) {
                                for (int y = 48; y <= flatMaxY; y++) {
                                    BlockPos at = new BlockPos(x, y, z);
                                    saved.putIfAbsent(at, level.getBlockState(at));
                                    level.setBlock(at, y <= 63 ? Blocks.SANDSTONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                                }
                            }
                        }
                        net.minecraft.world.level.levelgen.Heightmap.primeHeightmaps(chunk,
                                java.util.EnumSet.of(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES));
                    }
                }
            } else {
                for (var piece : start.getPieces()) {
                    BoundingBox box = piece.getBoundingBox();
                    for (int x = box.minX(); x <= box.maxX(); x++) {
                        for (int z = box.minZ(); z <= box.maxZ(); z++) {
                            for (int y = Math.max(level.getMinBuildHeight(), box.minY()); y <= Math.min(level.getMaxBuildHeight() - 1, box.maxY()); y++) {
                                BlockPos at = new BlockPos(x, y, z);
                                saved.putIfAbsent(at, level.getBlockState(at));
                            }
                        }
                    }
                }
            }

            for (int cx = minCx; cx <= maxCx; cx++) {
                for (int cz = minCz; cz <= maxCz; cz++) {
                    ChunkPos chunkPos = new ChunkPos(cx, cz);
                    BoundingBox chunkSlice = new BoundingBox(
                            chunkPos.getMinBlockX(), level.getMinBuildHeight(), chunkPos.getMinBlockZ(),
                            chunkPos.getMaxBlockX(), level.getMaxBuildHeight() - 1, chunkPos.getMaxBlockZ());
                    start.placeInChunk(level, level.structureManager(), generator, level.getRandom(), chunkSlice, chunkPos);
                }
            }

            int actualMinX = Integer.MAX_VALUE, actualMinY = Integer.MAX_VALUE, actualMinZ = Integer.MAX_VALUE;
            int actualMaxX = Integer.MIN_VALUE, actualMaxY = Integer.MIN_VALUE, actualMaxZ = Integer.MIN_VALUE;
            var boards = new ArrayList<BlockPos>();
            var seen = new java.util.HashSet<BlockPos>();
            for (var piece : start.getPieces()) {
                BoundingBox box = piece.getBoundingBox();
                actualMinX = Math.min(actualMinX, box.minX());
                actualMinY = Math.min(actualMinY, box.minY());
                actualMinZ = Math.min(actualMinZ, box.minZ());
                actualMaxX = Math.max(actualMaxX, box.maxX());
                actualMaxY = Math.max(actualMaxY, box.maxY());
                actualMaxZ = Math.max(actualMaxZ, box.maxZ());
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    for (int z = box.minZ(); z <= box.maxZ(); z++) {
                        for (int y = Math.max(level.getMinBuildHeight(), box.minY()); y <= Math.min(level.getMaxBuildHeight() - 1, box.maxY()); y++) {
                            BlockPos at = new BlockPos(x, y, z);
                            BlockState state = level.getBlockState(at);
                            if (state.getBlock() instanceof StickyBoardBlock && seen.add(at.immutable())) {
                                require(StickyBoardBlock.isCoated(state) && state.canSurvive(level, at),
                                        "Placed structure sticky board must be coated and supported at " + at);
                                boards.add(at.immutable());
                            }
                        }
                    }
                }
            }
            return new PlacedStructureAudit(new BoundingBox(actualMinX, actualMinY, actualMinZ, actualMaxX, actualMaxY, actualMaxZ), List.copyOf(boards));
        } finally {
            for (var entry : saved.entrySet()) {
                level.setBlock(entry.getKey(), entry.getValue(), 2);
            }
        }
    }

    private static String registeredName(Holder<?> holder) {
        return holder.unwrapKey().map(k -> k.location().toString()).orElse("unregistered");
    }

    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
    private GlueWorldgenPortChecks() {}
}
