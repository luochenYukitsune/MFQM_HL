package com.mfqm.morefunquicksandmod.tags;

import com.mfqm.morefunquicksandmod.MFQM;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

public final class MfqmTags {
    // Block tags
    public static final TagKey<Block> SINKING_BLOCKS = BlockTags.create(MFQM.id("sinking_blocks"));
    public static final TagKey<Block> STICKY_BLOCKS = BlockTags.create(MFQM.id("sticky_blocks"));
    public static final TagKey<Block> GAS_BLOCKS = BlockTags.create(MFQM.id("gas_blocks"));
    public static final TagKey<Block> FERTILIZABLE = BlockTags.create(MFQM.id("fertilizable"));

    // Fluid tags
    public static final TagKey<Fluid> QUICKSAND_FLUIDS = FluidTags.create(MFQM.id("quicksand_fluids"));

    // Biome tags
    public static final TagKey<Biome> SPAWNS_MUD = TagKey.create(Registries.BIOME, MFQM.id("spawns_mud"));
    public static final TagKey<Biome> SPAWNS_TAR = TagKey.create(Registries.BIOME, MFQM.id("spawns_tar"));
    public static final TagKey<Biome> SPAWNS_QS_DESERT = TagKey.create(Registries.BIOME, MFQM.id("spawns_quicksand_desert"));
    public static final TagKey<Biome> SPAWNS_QS_JUNGLE = TagKey.create(Registries.BIOME, MFQM.id("spawns_quicksand_jungle"));
    public static final TagKey<Biome> MUDDY_BLOB_SPAWNABLE = TagKey.create(Registries.BIOME, MFQM.id("muddy_blob_spawnable"));
    public static final TagKey<Biome> SAND_BLOB_SPAWNABLE = TagKey.create(Registries.BIOME, MFQM.id("sand_blob_spawnable"));
    public static final TagKey<Biome> TAR_SLIME_SPAWNABLE = TagKey.create(Registries.BIOME, MFQM.id("tar_slime_spawnable"));

    private MfqmTags() {}
}
