package com.mfqm.morefunquicksandmod.data;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.tags.MfqmTags;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.BiomeTagsProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.data.ExistingFileHelper;

public final class ModBiomeTagProvider extends BiomeTagsProvider {
    public ModBiomeTagProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider, @Nullable ExistingFileHelper existingFileHelper) {
        super(output, lookupProvider, MFQM.MOD_ID, existingFileHelper);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        add(MfqmTags.SPAWNS_MUD, "swamp mangrove_swamp jungle sparse_jungle bamboo_jungle");
        add(MfqmTags.SPAWNS_TAR, "desert badlands swamp forest wooded_badlands");
        add(MfqmTags.SPAWNS_QS_DESERT, "desert badlands eroded_badlands wooded_badlands");
        add(MfqmTags.SPAWNS_QS_JUNGLE, "jungle sparse_jungle bamboo_jungle mangrove_swamp");
        add(MfqmTags.MUDDY_BLOB_SPAWNABLE, "swamp mangrove_swamp");
        add(MfqmTags.SAND_BLOB_SPAWNABLE, "desert badlands");
        add(MfqmTags.TAR_SLIME_SPAWNABLE, "badlands swamp");
    }
    private void add(net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome> tag, String biomes) {
        for (String biome : biomes.split(" ")) getOrCreateRawBuilder(tag).addElement(new ResourceLocation(biome));
    }
}
