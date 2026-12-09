package com.mfqm.morefunquicksandmod.item;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig;
import java.io.IOException;
import java.util.ArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.common.crafting.conditions.IConditionSerializer;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/** Legacy Turn* switches govern acquisition recipes, never registry availability. */
public record ItemRecipeCondition(String item) implements ICondition {
    public static final ResourceLocation ID = MFQM.id("item_enabled");

    @Override public ResourceLocation getID() { return ID; }
    @Override public boolean test(IContext context) { return enabled(item); }

    public enum Serializer implements IConditionSerializer<ItemRecipeCondition> {
        INSTANCE;

        @Override public void write(JsonObject json, ItemRecipeCondition value) {
            json.addProperty("item", value.item());
        }
        @Override public ItemRecipeCondition read(JsonObject json) {
            return new ItemRecipeCondition(GsonHelper.getAsString(json, "item"));
        }
        @Override public ResourceLocation getID() {
            return ID;
        }
    }

    public static void register(IEventBus modBus, IEventBus forgeBus) {
        CraftingHelper.register(Serializer.INSTANCE);
        forgeBus.addListener(ItemRecipeCondition::serverConfigLoaded);
        forgeBus.addListener(ItemRecipeCondition::datapackSynced);
    }

    private static void serverConfigLoaded(ServerAboutToStartEvent event) {
        filterRecipes(event.getServer());
    }

    private static void datapackSynced(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) filterRecipes(event.getPlayerList().getServer());
    }

    private static void filterRecipes(MinecraftServer server) {
        RecipeManager manager = server.getRecipeManager();
        ResourceManager resources = server.getResourceManager();
        var retained = new ArrayList<Recipe<?>>();
        for (Recipe<?> recipe : manager.getRecipes()) {
            boolean allowed = true;
            ResourceLocation id = recipe.getId();
            var resource = resources.getResource(new ResourceLocation(id.getNamespace(), "recipes/" + id.getPath() + ".json"));
            if (resource.isPresent()) try (var reader = resource.get().openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                allowed &= checkConditions(json, "conditions");
                allowed &= checkConditions(json, "forge:conditions");
            } catch (IOException failure) {
                throw new IllegalStateException("Cannot apply MFQM acquisition config to " + id, failure);
            }
            if (allowed) retained.add(recipe);
        }
        int removed = manager.getRecipes().size() - retained.size();
        if (removed > 0) {
            manager.replaceRecipes(retained);
            MFQM.LOGGER.info("MFQM acquisition config removed {} recipes before server startup", removed);
        }
    }

    private static boolean checkConditions(JsonObject json, String key) {
        if (!json.has(key)) return true;
        boolean allowed = true;
        for (JsonElement value : json.getAsJsonArray(key)) {
            JsonObject condition = value.getAsJsonObject();
            if (condition.has("type") && condition.get("type").getAsString().equals("mfqm:item_enabled")) {
                allowed &= enabled(condition.get("item").getAsString());
            }
        }
        return allowed;
    }

    public static boolean enabled(String item) {
        ForgeConfigSpec.BooleanValue value = switch (item) {
            case "long_stick" -> ModConfig.SERVER.enableLongStick;
            case "rope" -> ModConfig.SERVER.enableRope;
            case "grappling_hook", "hook", "cable", "coil" -> ModConfig.SERVER.enableGrapplingHook;
            case "gas_mask", "filter" -> ModConfig.SERVER.enableGasMask;
            case "life_jacket" -> ModConfig.SERVER.enableLifeJacket;
            case "wading_boots", "tall_leather_boots", "slimy_tall_leather_boots" -> ModConfig.SERVER.enableWadingBoots;
            case "sinking_potion", "splash_sinking_potion" -> ModConfig.SERVER.enableSinkingPotion;
            case "liquid_gun" -> ModConfig.SERVER.enableLiqGun;
            default -> null;
        };
        return value == null || (ModConfig.SERVER_SPEC.isLoaded() ? value.get() : value.getDefault());
    }
}
