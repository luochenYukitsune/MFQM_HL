package com.mfqm.morefunquicksandmod;

import com.mfqm.morefunquicksandmod.compat.CompatRecipes;
import com.mfqm.morefunquicksandmod.gameplay.SinkingStateCapability;
import com.mfqm.morefunquicksandmod.item.ItemGameplayHooks;
import com.mfqm.morefunquicksandmod.item.ItemRecipeCondition;
import com.mfqm.morefunquicksandmod.network.ModNetworking;
import com.mfqm.morefunquicksandmod.registry.ModBlockEntities;
import com.mfqm.morefunquicksandmod.registry.ModBlocks;
import com.mfqm.morefunquicksandmod.registry.ModCreativeTabs;
import com.mfqm.morefunquicksandmod.registry.ModEntities;
import com.mfqm.morefunquicksandmod.registry.ModFluids;
import com.mfqm.morefunquicksandmod.registry.ModItems;
import com.mfqm.morefunquicksandmod.registry.ModMobEffects;
import com.mfqm.morefunquicksandmod.registry.ModParticles;
import com.mfqm.morefunquicksandmod.registry.ModRecipes;
import com.mfqm.morefunquicksandmod.registry.ModSounds;
import com.mfqm.morefunquicksandmod.validation.ModPortChecks;
import com.mfqm.morefunquicksandmod.worldgen.LegacyChunkConversions;
import com.mfqm.morefunquicksandmod.worldgen.ModWorldgen;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig.Type;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(MFQM.MOD_ID)
public final class MFQM {
    public static final String MOD_ID = "mfqm";
    public static final Logger LOGGER = LoggerFactory.getLogger("MFQM");

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }

    public static IEventBus modEventBus() {
        return FMLJavaModLoadingContext.get().getModEventBus();
    }

    public static IEventBus forgeEventBus() {
        return MinecraftForge.EVENT_BUS;
    }

    public MFQM() {
        LOGGER.info("MFQM initializing...");
        IEventBus modEventBus = modEventBus();
        IEventBus forgeEventBus = forgeEventBus();

        // Register all DeferredRegister holders to the mod event bus
        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModFluids.FLUIDS.register(modEventBus);
        ModFluids.FLUID_TYPES.register(modEventBus);
        ModRecipes.SERIALIZERS.register(modEventBus);
        ModEntities.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModWorldgen.register(modEventBus);
        com.mfqm.morefunquicksandmod.worldgen.RegistryBonusLootEntry.TYPES.register(modEventBus);
        ItemRecipeCondition.register(modEventBus, forgeEventBus);
        CompatRecipes.register(forgeEventBus);
        ModNetworking.register(modEventBus, forgeEventBus);
        SinkingStateCapability.register(modEventBus, forgeEventBus);
        ItemGameplayHooks.register(forgeEventBus);
        LegacyChunkConversions.register(forgeEventBus);
        if (Boolean.getBoolean("mfqm.portChecks")) ModPortChecks.register(forgeEventBus);
        ModCreativeTabs.CREATIVE_TABS.register(modEventBus);
        ModMobEffects.MOB_EFFECTS.register(modEventBus);
        ModParticles.PARTICLES.register(modEventBus);
        ModSounds.SOUNDS.register(modEventBus);

        // Register configs
        ModConfig.register(modEventBus);
        ModLoadingContext.get().registerConfig(Type.SERVER, ModConfig.SERVER_SPEC);
        ModLoadingContext.get().registerConfig(Type.CLIENT, ModConfig.CLIENT_SPEC);
        ModLoadingContext.get().registerConfig(Type.COMMON, ModConfig.COMMON_SPEC);

        LOGGER.info("MFQM initialized.");
    }
}
