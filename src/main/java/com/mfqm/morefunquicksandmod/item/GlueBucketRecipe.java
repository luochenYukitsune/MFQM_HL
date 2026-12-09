package com.mfqm.morefunquicksandmod.item;

import com.google.gson.JsonObject;
import com.mfqm.morefunquicksandmod.registry.ModRecipes;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;

/** Shapeless glue crafting transfers the water bucket into the result instead of cloning it. */
public record GlueBucketRecipe(ShapelessRecipe delegate) implements CraftingRecipe {
    @Override public ResourceLocation getId() { return delegate.getId(); }
    @Override public boolean matches(CraftingContainer input, Level level) { return delegate.matches(input, level); }
    @Override public ItemStack assemble(CraftingContainer input, RegistryAccess registries) { return delegate.assemble(input, registries); }
    @Override public boolean canCraftInDimensions(int width, int height) { return delegate.canCraftInDimensions(width, height); }
    @Override public ItemStack getResultItem(RegistryAccess registries) { return delegate.getResultItem(registries); }
    @Override public NonNullList<Ingredient> getIngredients() { return delegate.getIngredients(); }
    @Override public CraftingBookCategory category() { return delegate.category(); }
    @Override public String getGroup() { return delegate.getGroup(); }
    @Override public boolean isSpecial() { return delegate.isSpecial(); }
    @Override public RecipeSerializer<?> getSerializer() { return ModRecipes.GLUE_BUCKET.get(); }

    @Override public NonNullList<ItemStack> getRemainingItems(CraftingContainer input) {
        var remains = CraftingRecipe.super.getRemainingItems(input);
        // The output already contains this input's bucket. Keep unrelated ingredient remainders.
        for (int slot = 0; slot < input.getContainerSize(); slot++) {
            if (input.getItem(slot).is(Items.WATER_BUCKET)) remains.set(slot, ItemStack.EMPTY);
        }
        return remains;
    }

    public static final class Serializer implements RecipeSerializer<GlueBucketRecipe> {
        private static final ShapelessRecipe.Serializer SHAPELESS = new ShapelessRecipe.Serializer();
        @Override public GlueBucketRecipe fromJson(ResourceLocation id, JsonObject json) {
            return new GlueBucketRecipe(SHAPELESS.fromJson(id, json));
        }
        @Override public GlueBucketRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            return new GlueBucketRecipe(SHAPELESS.fromNetwork(id, buf));
        }
        @Override public void toNetwork(FriendlyByteBuf buf, GlueBucketRecipe recipe) {
            SHAPELESS.toNetwork(buf, recipe.delegate());
        }
    }
}
