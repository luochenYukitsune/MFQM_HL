package com.mfqm.morefunquicksandmod.item;

import com.mfqm.morefunquicksandmod.block.StickyBoardBlock;
import com.mfqm.morefunquicksandmod.registry.ModItems;
import com.mfqm.morefunquicksandmod.registry.ModRecipes;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** Shapeless crafting: coated sticky board + glass pane -> concealed sticky board preserving charge and color. */
public final class ConcealedStickyBoardRecipe extends CustomRecipe {
    public ConcealedStickyBoardRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean matches(CraftingContainer input, Level level) {
        ItemStack board = ItemStack.EMPTY;
        boolean pane = false;
        for (int i = 0; i < input.getContainerSize(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.is(ModItems.byId("sticky_board"))) {
                if (!board.isEmpty() || StickyBoardItem.charge(stack) <= 0 || StickyBoardItem.concealed(stack)) {
                    return false;
                }
                board = stack;
            } else if (stack.is(Items.GLASS_PANE)) {
                if (pane) return false;
                pane = true;
            } else {
                return false;
            }
        }
        return !board.isEmpty() && pane;
    }

    @Override
    public ItemStack assemble(CraftingContainer input, RegistryAccess registries) {
        for (int i = 0; i < input.getContainerSize(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.is(ModItems.byId("sticky_board"))) {
                int charge = StickyBoardItem.charge(stack);
                if (charge <= 0) return ItemStack.EMPTY;
                return StickyBoardBlock.concealedStack(charge, StickyBoardItem.color(stack));
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.CONCEALED_STICKY_BOARD.get();
    }
}
