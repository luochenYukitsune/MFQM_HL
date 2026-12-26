package com.mfqm.morefunquicksandmod.worldgen;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.block.LegacyStateBlock;
import com.mfqm.morefunquicksandmod.registry.ModBlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraftforge.common.ForgeConfigSpec;

/** One terrain choice per placement preserves the old generator's exclusion between pits. */
public final class LegacyTerrainFeature extends Feature<NoneFeatureConfiguration> {
    private record Site(String block, int radius, int depth, int variant) {}
    public LegacyTerrainFeature() { super(NoneFeatureConfiguration.CODEC); }
    private static boolean flag(ForgeConfigSpec.BooleanValue flag) { return !ModConfig.SERVER_SPEC.isLoaded() || flag.get(); }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos pos = context.origin();
        Holder<Biome> biomeHolder = level.getBiome(pos);
        var biomeKey = biomeHolder.unwrapKey();
        if (biomeKey.isEmpty()) return false;
        ResourceLocation biome = biomeKey.get().location();
        if (!compatEnabled(biome.getNamespace())) return false;
        String path = biome.getPath();
        boolean nether = level.getLevel().dimension().equals(net.minecraft.world.level.Level.NETHER);
        if (!nether && isAquaticBiome(biomeHolder, path)) return false;
        double quicksandMul = ModConfig.SERVER_SPEC.isLoaded()
                ? ModConfig.SERVER.quicksandGenMultiplier.get()
                : LegacyTerrainRules.DEFAULT_QUICKSAND_GEN_MULTIPLIER;
        double webMul = ModConfig.SERVER_SPEC.isLoaded()
                ? ModConfig.SERVER.webNestGenMultiplier.get()
                : LegacyTerrainRules.DEFAULT_WEB_NEST_GEN_MULTIPLIER;
        if (nether) {
            for (int n = 0; n < 32 && level.getBlockState(pos.below()).isAir(); n++) pos = pos.below();
            if (level.getBlockState(pos.below()).isAir()) return false;
        }
        LegacyTerrainRules.BiomeProfile profile = LegacyTerrainRules.classifyOverworldBiome(path);
        List<Site> sites = new ArrayList<>();
        if (nether) {
            add(sites, ModConfig.SERVER.genCorruptedSand, "corrupted_sand", 3, 4, 0);
            add(sites, ModConfig.SERVER.genMeat, "meat_wall", 3, 5, 0);
            add(sites, ModConfig.SERVER.genMeatSwallow, "swallowing_flesh", 3, 4, 0);
            add(sites, ModConfig.SERVER.genNetherWastePit, "meat_wall", 3, 5, 10);
            add(sites, ModConfig.SERVER.genNetherHoney, "honey", 3, 3, 0);
            add(sites, ModConfig.SERVER.genTar, "tar", 3, 3, 0);
        } else {
            if (profile.swamp()) {
                add(sites, ModConfig.SERVER.genMud, "mud", 4, 3, 0);
                add(sites, ModConfig.SERVER.genDeepMud, "mud", 3, 7, 2);
                add(sites, ModConfig.SERVER.genMire, "mire", 4, 4, 0);
                add(sites, ModConfig.SERVER.genLiquidMire, "liquid_mire", 3, 5, 0);
                add(sites, ModConfig.SERVER.genBog, "bog", 3, 4, 0);
                add(sites, ModConfig.SERVER.genMorass, "morass", 4, 3, 0);
                add(sites, ModConfig.SERVER.genMoor, "moor", 4, 3, 0);
                add(sites, ModConfig.SERVER.genMoss, "tangleroot_moss", 3, 3, 0);
            }
            if (profile.dryDesert() || profile.badlands()) {
                add(sites, ModConfig.SERVER.genQuicksand, "quicksand", 3, 5, 0);
                add(sites, ModConfig.SERVER.genSinkingSand, "dry_quicksand", 4, 5, 0);
            }
            if (LegacyTerrainRules.allowBrownClayBiome(profile)) {
                add(sites, ModConfig.SERVER.genBrownClay, "brown_clay", 3, 4, 0);
                add(sites, ModConfig.SERVER.genMineralClay, "brown_clay", 3, 4, 4);
            }
            if (profile.jungle()) {
                double jungleChance = LegacyTerrainRules.jungleFeatureChance(quicksandMul);
                if (flag(ModConfig.SERVER.genMucusBlossom) && LegacyTerrainRules.rollChance(jungleChance, random.nextDouble())) return LegacyStructures.growBlossom(level, pos.below(2));
                if (flag(ModConfig.SERVER.genBeeHive) && LegacyTerrainRules.rollChance(jungleChance, random.nextDouble())) return hive(level, pos, random);
                if (flag(ModConfig.SERVER.genWax) && LegacyTerrainRules.rollChance(jungleChance, random.nextDouble())) return waxTree(level, pos, random);
                add(sites, ModConfig.SERVER.genJungleQuicksand, "jungle_quicksand", 3, 5, 0);
                add(sites, ModConfig.SERVER.genSoftQuicksand, "soft_quicksand", 4, 4, 0);
                add(sites, ModConfig.SERVER.genHardenedClayPath, "hardened_clay", 4, 1, 0);
                add(sites, ModConfig.SERVER.genLarvae, "larvae", 3, 4, 0);
            }
            if (profile.forest()) {
                add(sites, ModConfig.SERVER.genSoftQuicksandForest, "soft_quicksand", 3, 4, 0);
                if (flag(ModConfig.SERVER.genWeb)
                        && LegacyTerrainRules.rollChance(LegacyTerrainRules.webNestChance(webMul), random.nextDouble())) {
                    return webNest(level, pos, random);
                }
            }
            if (profile.cold()) add(sites, ModConfig.SERVER.genSoftSnow, "soft_snow", 4, 4, 0);
            if (profile.wasteland()) add(sites, ModConfig.SERVER.genWastePit, "slurry", 4, 4, 0);
            if (LegacyTerrainRules.allowGenericOverworldPits(profile)) {
                add(sites, ModConfig.SERVER.genSinkingClay, "sinking_clay", 2, 3, 0);
                add(sites, ModConfig.SERVER.genHardenedClay, "hardened_clay", 2, 1, 0);
                add(sites, ModConfig.SERVER.genGravelPit, "soft_gravel", 3, 4, 0);
                if (random.nextInt(4) == 0) add(sites, ModConfig.SERVER.genTar, "tar", 2, 3, 0);
            }
            if (flag(ModConfig.SERVER.genSlime)
                    && LegacyTerrainRules.rollChance(LegacyTerrainRules.caveSlimeChance(quicksandMul), random.nextDouble())) {
                int base = ModConfig.SERVER_SPEC.isLoaded() ? ModConfig.SERVER.altitudeShift.get() : 62;
                int minimum = level.getMinBuildHeight() + 8;
                int maximum = Math.max(minimum, pos.getY() - 4);
                BlockPos cave = new BlockPos(pos.getX(), CompatMath.clamp(base - 24, minimum, maximum), pos.getZ());
                if (level.getBlockState(cave).isAir() && !level.getBlockState(cave.below()).isAir()) return pond(level, cave, new Site("sinking_slime", 3, 3, 0), random, false) != null;
            }
        }
        if (sites.isEmpty() || !LegacyTerrainRules.rollChance(LegacyTerrainRules.pitChance(quicksandMul), random.nextDouble())) return false;
        Site site = sites.get(random.nextInt(sites.size()));
        BlockPos placedSurface = pond(level, pos, site, random, !nether);
        boolean placed = placedSurface != null;
        if (placed && (site.block.equals("morass") || site.block.equals("moor")) && flag(ModConfig.SERVER.genMarshReforming)) {
            for (int n = 0; n < 3; n++) {
                BlockPos nearby = placedSurface.offset(random.nextInt(11) - 5, 0, random.nextInt(11) - 5);
                int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, nearby.getX(), nearby.getZ());
                pond(level, new BlockPos(nearby.getX(), y, nearby.getZ()), new Site(n == 0 ? "bog" : "morass", 2, 2, 0), random, true);
            }
        }
        if (placed && site.block.equals("soft_quicksand")) {
            BlockPos rock = placedSurface.offset(site.radius + 1, 0, 0);
            for (int y = 0; y < 3; y++) put(level, rock.above(y), Blocks.MOSSY_COBBLESTONE.defaultBlockState());
        }
        return placed;
    }

    private static void add(List<Site> sites, ForgeConfigSpec.BooleanValue flag, String block, int radius, int depth, int variant) {
        if (flag(flag)) sites.add(new Site(block, radius, depth, variant));
    }
    public static boolean isAquaticBiome(Holder<Biome> biomeHolder, String path) {
        if (biomeHolder != null && (biomeHolder.is(BiomeTags.IS_RIVER)
                || biomeHolder.is(BiomeTags.IS_OCEAN)
                || biomeHolder.is(BiomeTags.IS_DEEP_OCEAN))) {
            return true;
        }
        return path != null && (path.contains("river") || path.contains("ocean"));
    }

    public static boolean compatEnabled(String namespace) {
        if (!ModConfig.COMMON_SPEC.isLoaded()) return true;
        if (ModConfig.COMMON.forceCustomWorldGen.get()) return true;
        return switch (namespace) {
            case "minecraft" -> ModConfig.COMMON.defaultWorld.get();
            case "biomesoplenty" -> ModConfig.COMMON.biomesOPlenty.get();
            case "twilightforest" -> ModConfig.COMMON.twilightForest.get();
            case "thebetweenlands", "betweenlands" -> ModConfig.COMMON.betweenlands.get();
            case "abyssalcraft" -> ModConfig.COMMON.abyssalcraft.get();
            case "wildycraft" -> ModConfig.COMMON.wildycraft.get();
            case "aoa3", "adventofascension", "nevermine" -> ModConfig.COMMON.adventOfAscension.get();
            case "extrautils", "extrautils2", "extrautilities" -> ModConfig.COMMON.extraUtilities.get();
            default -> false;
        };
    }
    private static boolean put(WorldGenLevel level, BlockPos pos, BlockState state) {
        if (!level.ensureCanWrite(pos) || level.isOutsideBuildHeight(pos) || level.getBlockState(pos).hasBlockEntity() || level.getBlockState(pos).is(Blocks.BEDROCK)) return false;
        return level.setBlock(pos, state, 2);
    }
    private static Integer resolveGroundSurfaceY(WorldGenLevel level, int x, int z, int refY) {
        if (!level.hasChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) return null;
        int topY = Math.min(level.getMaxBuildHeight() - 2, refY + 3);
        int bottomY = Math.max(level.getMinBuildHeight() + 1, refY - 3);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = topY; y >= bottomY; y--) {
            cursor.set(x, y, z);
            BlockState state = level.getBlockState(cursor);
            if (!state.getFluidState().isEmpty() || state.hasBlockEntity() || state.is(BlockTags.LOGS)) {
                return null;
            }
            if (state.isAir() || state.is(BlockTags.LEAVES) || state.canBeReplaced()) {
                continue;
            }
            if (y == topY) {
                return null;
            }
            BlockState above = level.getBlockState(cursor.above());
            if (!above.getFluidState().isEmpty()
                    || (!above.isAir() && !above.is(BlockTags.LEAVES) && !above.canBeReplaced())) {
                return null;
            }
            return y + 1;
        }
        return null;
    }

    private static BlockPos pond(WorldGenLevel level, BlockPos surface, Site site, RandomSource random, boolean requireFlatSurface) {
        boolean nether = level.getLevel().dimension().equals(net.minecraft.world.level.Level.NETHER);
        if (!nether) {
            Holder<Biome> biomeHolder = level.getBiome(surface);
            String biomePath = biomeHolder.unwrapKey().map(k -> k.location().getPath()).orElse("");
            if (isAquaticBiome(biomeHolder, biomePath)) return null;
        }
        List<int[]> interiorOffsets = LegacyTerrainRules.interiorOffsets(site.radius);
        List<int[]> rimOffsets = LegacyTerrainRules.rimOffsets(site.radius);
        if (!nether && requireFlatSurface) {
            List<Integer> interiorYs = new ArrayList<>(interiorOffsets.size());
            for (int[] off : interiorOffsets) {
                Integer y = resolveGroundSurfaceY(level, surface.getX() + off[0], surface.getZ() + off[1], surface.getY());
                if (y == null) return null;
                interiorYs.add(y);
            }
            List<Integer> rimYs = new ArrayList<>(rimOffsets.size());
            for (int[] off : rimOffsets) {
                Integer y = resolveGroundSurfaceY(level, surface.getX() + off[0], surface.getZ() + off[1], surface.getY());
                if (y == null) return null;
                rimYs.add(y);
            }
            LegacyTerrainRules.RimAssessment relief = LegacyTerrainRules.assessSurfaceRelief(surface.getY(), interiorYs, rimYs);
            if (!relief.valid()) return null;
            surface = new BlockPos(surface.getX(), relief.pitSurfaceY(), surface.getZ());
        }
        if (surface.getY() - site.depth - 1 <= level.getMinBuildHeight()) return null;
        BlockState centerBelow = level.getBlockState(surface.below());
        if (centerBelow.isAir() || centerBelow.is(Blocks.BEDROCK)
                || !centerBelow.getFluidState().isEmpty()
                || !level.getBlockState(surface).getFluidState().isEmpty()) {
            return null;
        }
        for (int[] off : interiorOffsets) {
            int x = off[0], z = off[1];
            for (int y = -site.depth; y <= 1; y++) {
                BlockPos pos = surface.offset(x, y, z);
                if (!level.ensureCanWrite(pos)) return null;
                BlockState existing = level.getBlockState(pos);
                if (existing.hasBlockEntity() || existing.is(Blocks.BEDROCK) || !existing.getFluidState().isEmpty()) return null;
            }
            if (!nether) {
                BlockPos floorPos = surface.offset(x, -site.depth - 1, z);
                BlockState floor = level.getBlockState(floorPos);
                if (floor.isAir() || floor.canBeReplaced() || !floor.getFluidState().isEmpty()) return null;
            }
        }
        for (int[] off : rimOffsets) {
            int x = off[0], z = off[1];
            int worldX = surface.getX() + x;
            int worldZ = surface.getZ() + z;
            if (!level.hasChunk(SectionPos.blockToSectionCoord(worldX), SectionPos.blockToSectionCoord(worldZ))) {
                if (!nether) return null;
                continue;
            }
            for (int y = -site.depth; y <= 0; y++) {
                BlockState rimState = level.getBlockState(surface.offset(x, y, z));
                if (!rimState.getFluidState().isEmpty()) return null;
                if (!nether && y < 0 && (rimState.isAir() || rimState.canBeReplaced())) return null;
            }
        }
        for (int[] off : interiorOffsets) {
            int x = off[0], z = off[1];
            for (int y = -site.depth; y < 0; y++) {
                BlockState fill = LegacyStructures.state(site.block, site.variant);
                if (site.block.equals("meat_wall")) {
                    boolean edge = x * x + z * z >= (site.radius - 1) * (site.radius - 1);
                    fill = edge ? LegacyStructures.state("meat_wall", site.variant == 10 ? 10 : x > 0 ? 9 : x < 0 ? 7 : z > 0 ? 6 : 8)
                            : y == -site.depth ? ModBlocks.byId("acid").defaultBlockState() : Blocks.AIR.defaultBlockState();
                }
                put(level, surface.offset(x, y, z), fill);
            }
            put(level, surface.offset(x, 0, z), Blocks.AIR.defaultBlockState());
            BlockPos aboveSurface = surface.offset(x, 1, z);
            BlockState aboveState = level.getBlockState(aboveSurface);
            if (nether || aboveState.isAir() || aboveState.canBeReplaced()) {
                put(level, aboveSurface, Blocks.AIR.defaultBlockState());
            }
            if ((site.block.equals("moor") || site.block.equals("morass")) && random.nextInt(4) == 0) {
                put(level, surface.offset(x, 0, z), LegacyStructures.state("moor_grass", random.nextInt(6)));
            } else if (site.block.equals("swallowing_flesh") && random.nextInt(3) == 0) {
                put(level, surface.offset(x, 0, z), LegacyStructures.state("tendrils", random.nextInt(4)));
            }
        }
        if (site.block.equals("meat_wall") && site.variant == 10) placeWasteOutlet(level, surface.below(4));
        return surface;
    }
    /** Six supported cells above a clear outlet make the original waste mechanism reachable. */
    public static void placeWasteOutlet(WorldGenLevel level, BlockPos base) {
        put(level, base.below(), Blocks.AIR.defaultBlockState());
        put(level, base, LegacyStructures.state("meat_wall", 10));
        for (int up = 1; up <= 5; up++) {
            put(level, base.above(up), LegacyStructures.state("meat_wall", 0));
            if (up < 5) for (Direction direction : Direction.Plane.HORIZONTAL)
                put(level, base.above(up).relative(direction), LegacyStructures.state("meat_wall", 0));
        }
    }
    private static boolean waxTree(WorldGenLevel level, BlockPos pos, RandomSource random) {
        if (!level.getBlockState(pos.below()).isSolidRender(level, pos.below())) return false;
        int height = 5 + random.nextInt(4);
        for (int y = 0; y <= height; y++) if (!level.getBlockState(pos.above(y)).canBeReplaced()) return false;
        BlockPos base = pond(level, pos, new Site("wax", 2, 2, 0), random, true);
        if (base == null) return false;
        for (int y = 0; y < height; y++) put(level, base.above(y), LegacyStructures.state("wax_wood", 0));
        for (int y = height - 2; y <= height; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            BlockPos leaf = base.offset(x, y, z);
            if (level.getBlockState(leaf).canBeReplaced() && x * x + z * z < 7) put(level, leaf, Blocks.JUNGLE_LEAVES.defaultBlockState());
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos pilePos = base.relative(direction, 3);
            if (level.getBlockState(pilePos).canBeReplaced()) put(level, pilePos, LegacyStructures.state("leaves_pile", 0));
        }
        return true;
    }
    private static boolean hive(WorldGenLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockState(pos.below()).isAir() || !level.getBlockState(pos.below()).getFluidState().isEmpty()) return false;
        for (int x = -3; x <= 3; x++) for (int y = 0; y <= 5; y++) for (int z = -3; z <= 3; z++) {
            if (x * x + z * z > 10) continue;
            BlockPos at = pos.offset(x, y, z);
            if (!level.ensureCanWrite(at) || level.isOutsideBuildHeight(at)) return false;
            BlockState existing = level.getBlockState(at);
            if (existing.hasBlockEntity() || existing.is(Blocks.BEDROCK) || !existing.getFluidState().isEmpty()) return false;
        }
        for (int x = -3; x <= 3; x++) for (int y = 0; y <= 5; y++) for (int z = -3; z <= 3; z++) {
            if (x * x + z * z > 10) continue;
            boolean shell = x * x + z * z >= 5 || y == 0 || y == 5;
            put(level, pos.offset(x, y, z), shell ? LegacyStructures.state("honeycomb", 2) : y < 2 ? ModBlocks.byId("honey").defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        put(level, pos.above(2), Blocks.SPAWNER.defaultBlockState());
        if (level.getBlockEntity(pos.above(2)) instanceof SpawnerBlockEntity spawner) {
            var data = new net.minecraft.nbt.CompoundTag();
            var entity = new net.minecraft.nbt.CompoundTag();
            entity.putString("id", "mfqm:bee");
            var spawn = new net.minecraft.nbt.CompoundTag();
            spawn.put("entity", entity);
            data.put("SpawnData", spawn);
            data.putShort("MinSpawnDelay", (short) 400);
            data.putShort("MaxSpawnDelay", (short) 1600);
            data.putShort("MaxNearbyEntities", (short) 16);
            data.putShort("RequiredPlayerRange", (short) 48);
            data.putShort("SpawnRange", (short) 24);
            // Worldgen spawners sit in ProtoChunks with a null level; passing level.getLevel()
            // triggers ServerLevel.getBlockState() on the generating chunk and deadlocks.
            spawner.getSpawner().load(spawner.getLevel(), pos.above(2), data);
        }
        BlockPos chestPos = pos.offset(1, 2, 0);
        put(level, chestPos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(chestPos) instanceof RandomizableContainerBlockEntity chest) {
            chest.setLootTable(MFQM.id("chests/honey"), random.nextLong());
            chest.setCustomName(Component.translatable("container.mfqm.honey_chest"));
        }
        return true;
    }
    private static boolean webNest(WorldGenLevel level, BlockPos pos, RandomSource random) {
        BlockPos base = pond(level, pos, new Site("dense_web", 3, 3, 0), random, true);
        if (base == null) return false;
        var denseWeb = ModBlocks.byId("dense_web");
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                for (int dy = -4; dy <= 2; dy++) {
                    BlockPos cursor = base.offset(dx, dy, dz);
                    BlockState state = level.getBlockState(cursor);
                    if (state.is(denseWeb)) {
                        int desired = level.getBlockState(cursor.above()).is(denseWeb) ? 1 : 0;
                        if (state.getValue(LegacyStateBlock.VARIANT) != desired) {
                            put(level, cursor, state.setValue(LegacyStateBlock.VARIANT, desired));
                        }
                    }
                }
            }
        }
        if (flag(ModConfig.SERVER.genWebSpawner)) {
            put(level, base.below(2), Blocks.SPAWNER.defaultBlockState());
            if (level.getBlockEntity(base.below(2)) instanceof SpawnerBlockEntity spawner) spawner.setEntityId(random.nextBoolean() ? EntityType.SPIDER : EntityType.CAVE_SPIDER, random);
        }
        return true;
    }
}
