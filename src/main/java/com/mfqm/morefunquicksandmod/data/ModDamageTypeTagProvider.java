package com.mfqm.morefunquicksandmod.data;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.registry.ModDamageTypes;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.DamageTypeTagsProvider;
import net.minecraft.tags.DamageTypeTags;
import net.minecraftforge.common.data.ExistingFileHelper;

public final class ModDamageTypeTagProvider extends DamageTypeTagsProvider {
    public ModDamageTypeTagProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider, @Nullable ExistingFileHelper existingFileHelper) {
        super(output, lookupProvider, MFQM.MOD_ID, existingFileHelper);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        getOrCreateRawBuilder(DamageTypeTags.BYPASSES_ARMOR)
                .addElement(ModDamageTypes.QUICKSAND_SUFFOCATION.location())
                .addElement(ModDamageTypes.TAR_BURN.location())
                .addElement(ModDamageTypes.GAS_ASPHYXIATION.location())
                .addElement(ModDamageTypes.ACID_DISSOLVE.location())
                .addElement(ModDamageTypes.FLESH_CONSUMPTION.location());

        getOrCreateRawBuilder(DamageTypeTags.BYPASSES_ENCHANTMENTS)
                .addElement(ModDamageTypes.QUICKSAND_SUFFOCATION.location());
    }
}
