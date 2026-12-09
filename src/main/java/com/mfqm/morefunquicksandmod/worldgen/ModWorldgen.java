package com.mfqm.morefunquicksandmod.worldgen;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mojang.serialization.Codec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModWorldgen {
    public static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, MFQM.MOD_ID);
    public static final RegistryObject<LegacyTerrainFeature> TERRAIN = FEATURES.register("legacy_terrain", LegacyTerrainFeature::new);
    public static final RegistryObject<GluePoolFeature> GLUE_POOL = FEATURES.register("glue_pool", GluePoolFeature::new);
    public static final DeferredRegister<StructureType<?>> STRUCTURES = DeferredRegister.create(Registries.STRUCTURE_TYPE, MFQM.MOD_ID);
    public static final RegistryObject<StructureType<DesertTombStructure>> TOMB = STRUCTURES.register("desert_tomb", () -> () -> DesertTombStructure.CODEC);
    public static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, MFQM.MOD_ID);
    public static final RegistryObject<StructurePieceType> TOMB_PIECE = PIECES.register("desert_tomb", () -> (context, tag) -> new DesertTombPiece(context.structureTemplateManager(), tag));
    public static final DeferredRegister<Codec<? extends BiomeModifier>> MODIFIERS = DeferredRegister.create(ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, MFQM.MOD_ID);
    public static final RegistryObject<Codec<SwampColorModifier>> SWAMP_COLOR = MODIFIERS.register("swamp_color", () -> SwampColorModifier.CODEC);
    public static final RegistryObject<Codec<TerrainBiomeModifier>> TERRAIN_MEMBERSHIP = MODIFIERS.register("terrain_membership", () -> TerrainBiomeModifier.CODEC);

    public static void register(IEventBus bus) {
        FEATURES.register(bus);
        STRUCTURES.register(bus);
        PIECES.register(bus);
        MODIFIERS.register(bus);
    }
    private ModWorldgen() {}
}
