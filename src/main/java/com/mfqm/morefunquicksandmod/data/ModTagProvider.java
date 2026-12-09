package com.mfqm.morefunquicksandmod.data;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.registry.ModBlocks;
import com.mfqm.morefunquicksandmod.tags.MfqmTags;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraftforge.common.data.BlockTagsProvider;
import net.minecraftforge.common.data.ExistingFileHelper;

public final class ModTagProvider extends BlockTagsProvider {
    public ModTagProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider, @Nullable ExistingFileHelper existingFileHelper) {
        super(output, lookupProvider, MFQM.MOD_ID, existingFileHelper);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        ModBlocks.entries().keySet().stream().filter(id -> !java.util.Set.of("peat", "wax_wood", "hardened_clay", "honeycomb", "sandstone_trap", "custom_lily_pad", "moor_grass", "lure", "blossom", "blossom_slab", "gas").contains(id))
                .forEach(id -> getOrCreateRawBuilder(MfqmTags.SINKING_BLOCKS).addElement(MFQM.id(id)));
        for (String id : "mud morass wax mucus sinking_slime dense_web tar swallowing_flesh honey larvae sinking_clay brown_clay".split(" ")) getOrCreateRawBuilder(MfqmTags.STICKY_BLOCKS).addElement(MFQM.id(id));
        getOrCreateRawBuilder(MfqmTags.GAS_BLOCKS).addElement(MFQM.id("gas"));
        for (String id : "moor_grass moor morass blossom".split(" ")) getOrCreateRawBuilder(MfqmTags.FERTILIZABLE).addElement(MFQM.id(id));
    }
}
