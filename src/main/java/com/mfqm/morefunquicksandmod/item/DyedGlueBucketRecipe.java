package com.mfqm.morefunquicksandmod.item;

import com.mfqm.morefunquicksandmod.gameplay.GlueColors;
import com.mfqm.morefunquicksandmod.registry.ModItems;
import com.mfqm.morefunquicksandmod.registry.ModRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** Shapeless dyeing of a glue bucket; consumes the bucket container instead of cloning an empty bucket. */
public final class DyedGlueBucketRecipe extends CustomRecipe {
    public DyedGlueBucketRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        ItemStack bucket = ItemStack.EMPTY;
        DyeColor dyeColor = null;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.is(ModItems.byId("glue_bucket"))) {
                if (!bucket.isEmpty()) return false;
                bucket = stack;
            } else if (stack.getItem() instanceof DyeItem dye) {
                if (dyeColor != null) return false;
                dyeColor = dye.getDyeColor();
            } else {
                return false;
            }
        }
        return !bucket.isEmpty() && dyeColor != null && dyeColor != GlueColors.bucketColor(bucket);
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.getItem() instanceof DyeItem dye) {
                return GlueColors.coloredBucket(dye.getDyeColor());
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        var remains = CraftingRecipe.defaultCraftingReminder(input);
        for (int slot = 0; slot < input.size(); slot++) {
            if (input.getItem(slot).is(ModItems.byId("glue_bucket"))) {
                remains.set(slot, ItemStack.EMPTY);
            }
        }
        return remains;
    }

    @Override
    public RecipeSerializer<DyedGlueBucketRecipe> getSerializer() {
        return ModRecipes.DYED_GLUE_BUCKET.get();
    }
}
