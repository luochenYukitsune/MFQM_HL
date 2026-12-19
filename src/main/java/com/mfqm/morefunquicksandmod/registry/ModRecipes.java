package com.mfqm.morefunquicksandmod.registry;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.item.ConcealedStickyBoardRecipe;
import com.mfqm.morefunquicksandmod.item.DyedGlueBucketRecipe;
import com.mfqm.morefunquicksandmod.item.GlueBucketRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, MFQM.MOD_ID);
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<GlueBucketRecipe>> GLUE_BUCKET =
            SERIALIZERS.register("glue_bucket", GlueBucketRecipe.Serializer::new);
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<DyedGlueBucketRecipe>> DYED_GLUE_BUCKET =
            SERIALIZERS.register("dyed_glue_bucket", () -> new CustomRecipe.Serializer<>(DyedGlueBucketRecipe::new));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ConcealedStickyBoardRecipe>> CONCEALED_STICKY_BOARD =
            SERIALIZERS.register("concealed_sticky_board", () -> new CustomRecipe.Serializer<>(ConcealedStickyBoardRecipe::new));
    private ModRecipes() {}
}
