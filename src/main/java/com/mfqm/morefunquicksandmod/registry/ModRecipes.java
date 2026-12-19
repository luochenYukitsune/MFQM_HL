package com.mfqm.morefunquicksandmod.registry;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.item.ConcealedStickyBoardRecipe;
import com.mfqm.morefunquicksandmod.item.DyedGlueBucketRecipe;
import com.mfqm.morefunquicksandmod.item.GlueBucketRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, MFQM.MOD_ID);
    public static final RegistryObject<RecipeSerializer<GlueBucketRecipe>> GLUE_BUCKET =
            SERIALIZERS.register("glue_bucket", GlueBucketRecipe.Serializer::new);
    public static final RegistryObject<RecipeSerializer<DyedGlueBucketRecipe>> DYED_GLUE_BUCKET =
            SERIALIZERS.register("dyed_glue_bucket", () -> new SimpleCraftingRecipeSerializer<>(DyedGlueBucketRecipe::new));
    public static final RegistryObject<RecipeSerializer<ConcealedStickyBoardRecipe>> CONCEALED_STICKY_BOARD =
            SERIALIZERS.register("concealed_sticky_board", () -> new SimpleCraftingRecipeSerializer<>(ConcealedStickyBoardRecipe::new));
    public static void register(IEventBus bus) { SERIALIZERS.register(bus); }
    private ModRecipes() {}
}
