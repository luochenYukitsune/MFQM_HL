package com.mfqm.morefunquicksandmod.compat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.item.ItemRecipeCondition;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.ForgeRegistries;

/** Resolves legacy cross-mod semantics through explicit, pack-owned item tags. */
public final class CompatRecipes {
    private static final FileToIdConverter TEMPLATES = FileToIdConverter.json("mfqm_compat_recipe");
    private static final FileToIdConverter NORMAL_RECIPES = FileToIdConverter.json("recipes");
    // Ownership must use object identity so datapack/mod overrides with the same ID are preserved.
    private static final Map<RecipeManager, Map<ResourceLocation, Recipe<?>>> INJECTED = new WeakHashMap<>();

    private CompatRecipes() {}

    public static void register(IEventBus bus) {
        bus.addListener(CompatRecipes::starting);
        bus.addListener(CompatRecipes::syncing);
        bus.addListener((ServerStoppedEvent event) -> INJECTED.clear());
    }

    private static void starting(ServerAboutToStartEvent event) { refresh(event.getServer()); }

    private static void syncing(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) {
            refresh(event.getPlayerList().getServer());
        }
    }

    /** Called after static tags are applied, before PlayerList broadcasts recipes on join/reload. */
    private static boolean refresh(MinecraftServer server) {
        RecipeManager manager = server.getRecipeManager();
        ResourceManager resources = server.getResourceManager();
        RegistryAccess registries = server.registryAccess();
        FeatureFlagSet features = server.getWorldData().enabledFeatures();
        ICondition.IContext context = context(registries, features);
        TagResolver tags = tag -> registries.registryOrThrow(Registries.ITEM).getTag(tag)
                .map(set -> set.stream().map(Holder::value).filter(item -> item != Items.AIR && item.isEnabled(features)).toList())
                .orElse(List.of());
        List<Recipe<?>> candidates = new ArrayList<>();
        for (Template template : readTemplates(resources)) {
            try {
                resolve(template, registries, tags, context, CompatRecipes::integrationEnabled, ItemRecipeCondition::enabled,
                        reason -> MFQM.LOGGER.warn("MFQM compatibility recipe {} skipped: {}", template.id(), reason))
                        .ifPresent(candidates::add);
            } catch (RuntimeException failure) {
                MFQM.LOGGER.warn("MFQM compatibility recipe {} is invalid; leaving it disabled", template.id(), failure);
            }
        }
        Merge merged = merge(manager.getRecipes(), INJECTED.getOrDefault(manager, Map.of()), candidates,
                id -> resources.getResource(NORMAL_RECIPES.idToFile(id)).isPresent());
        if (merged.changed()) {
            manager.replaceRecipes(merged.recipes());
            MFQM.LOGGER.info("MFQM compatibility recipes resolved {} explicit mappings", merged.owned().size());
        }
        INJECTED.put(manager, merged.owned());
        return merged.changed();
    }

    static List<Template> readTemplates(ResourceManager resources) {
        List<Template> result = new ArrayList<>();
        // listResources chooses the highest-priority resource, allowing ordinary datapack overrides.
        for (var entry : TEMPLATES.listMatchingResources(resources).entrySet().stream()
                .sorted(Map.Entry.comparingByKey()).toList()) {
            ResourceLocation id = TEMPLATES.fileToId(entry.getKey());
            try (var reader = entry.getValue().openAsReader()) {
                result.add(parse(id, JsonParser.parseReader(reader).getAsJsonObject()));
            } catch (IOException | RuntimeException failure) {
                MFQM.LOGGER.warn("Cannot load MFQM compatibility template {}; leaving it disabled", id, failure);
            }
        }
        return List.copyOf(result);
    }

    static Template parse(ResourceLocation id, JsonObject json) {
        JsonObject recipe = json.getAsJsonObject("recipe");
        if (recipe == null) throw new JsonParseException("Compatibility template requires recipe");
        String integration = json.has("integration") ? json.get("integration").getAsString() : "none";
        String resultTag = json.has("result_tag") ? json.get("result_tag").getAsString() : null;
        return new Template(id, json.has("source_line") ? json.get("source_line").getAsInt() : 0,
                integration, !json.has("enabled") || json.get("enabled").getAsBoolean(), resultTag, json.deepCopy(), recipe.deepCopy());
    }

    /** Pure resolution: empty/missing mappings never become recipes; output tags must be unambiguous. */
    static Optional<Recipe<?>> resolve(Template template, RegistryAccess registries, TagResolver tags,
            ICondition.IContext context, Predicate<String> integrationEnabled, Predicate<String> itemEnabled, Consumer<String> warning) {
        if (!template.enabled() || !integrationEnabled.test(template.integration())) return Optional.empty();
        if (!conditionsMatch(template.metadata(), context) || !conditionsMatch(template.recipe(), context))
            return Optional.empty();
        JsonObject recipe = template.recipe().deepCopy();
        try {
            if (template.metadata().has("required_tags")) for (JsonElement value : template.metadata().getAsJsonArray("required_tags"))
                mappedItems(value.getAsString(), tags);
            if (template.resultTag() != null) {
                List<Item> output = mappedItems(template.resultTag(), tags);
                if (output.size() != 1) {
                    warning.accept("output tag " + template.resultTag() + " contains " + output.size() + " items; exactly one is required");
                    return Optional.empty();
                }
                recipe.getAsJsonObject("result").addProperty("item", ForgeRegistries.ITEMS.getKey(output.get(0)).toString());
            }
            // Resolve each ingredient independently: alternatives must not become extra crafting slots.
            if (recipe.has("ingredient")) recipe.add("ingredient", expand(recipe.get("ingredient"), tags));
            if (recipe.has("ingredients")) {
                JsonArray ingredients = new JsonArray();
                for (JsonElement ingredient : recipe.getAsJsonArray("ingredients")) ingredients.add(expand(ingredient, tags));
                recipe.add("ingredients", ingredients);
            }
            if (recipe.has("key")) {
                JsonObject keys = recipe.getAsJsonObject("key");
                for (String key : List.copyOf(keys.keySet())) keys.add(key, expand(keys.get(key), tags));
            }
        } catch (MissingMapping ignored) {
            return Optional.empty();
        }
        ResourceLocation output = ResourceLocation.tryParse(recipe.getAsJsonObject("result").get("item").getAsString());
        if (output == null) throw new JsonParseException("Invalid result item in " + template.id());
        if (output.getNamespace().equals(MFQM.MOD_ID) && !itemEnabled.test(output.getPath())) return Optional.empty();
        return Optional.of(RecipeManager.fromJson(template.id(), recipe, context));
    }

    private static boolean conditionsMatch(JsonObject json, ICondition.IContext context) {
        return CraftingHelper.processConditions(json, "conditions", context)
                && CraftingHelper.processConditions(json, "forge:conditions", context);
    }

    private static JsonElement expand(JsonElement ingredient, TagResolver tags) {
        if (ingredient.isJsonPrimitive() && ingredient.getAsJsonPrimitive().isString() && ingredient.getAsString().startsWith("#")) {
            return expandedTagItems(mappedItems(ingredient.getAsString().substring(1), tags));
        }
        if (ingredient.isJsonArray()) {
            JsonArray alternatives = new JsonArray();
            for (JsonElement value : ingredient.getAsJsonArray()) {
                JsonElement expanded = expand(value, tags);
                if (expanded.isJsonArray()) expanded.getAsJsonArray().forEach(alternatives::add);
                else alternatives.add(expanded);
            }
            return alternatives;
        }
        if (ingredient.isJsonObject()) {
            JsonObject object = ingredient.getAsJsonObject().deepCopy();
            if (object.has("tag") && !object.has("type")) {
                return expandedTagItems(mappedItems(object.get("tag").getAsString(), tags));
            }
            // NBT/component payloads are not item references; leave their strings untouched.
            for (String key : List.copyOf(object.keySet())) {
                if ((key.equals("children") || key.equals("ingredients")) && object.get(key).isJsonArray()) {
                    // These are lists of predicates, unlike a holder-set list of item alternatives.
                    // Flattening a mapped tag here would change an intersection's meaning.
                    JsonArray children = new JsonArray();
                    for (JsonElement child : object.getAsJsonArray(key)) children.add(expand(child, tags));
                    object.add(key, children);
                } else if (!key.equals("nbt") && !key.equals("components") && !key.equals("predicate")
                        && !key.equals("custom_data") && !key.equals("display")) {
                    object.add(key, expand(object.get(key), tags));
                }
            }
            return object;
        }
        return ingredient.deepCopy();
    }

    private static JsonElement expandedTagItems(List<Item> values) {
        if (values.size() == 1) {
            JsonObject single = new JsonObject();
            single.addProperty("item", ForgeRegistries.ITEMS.getKey(values.get(0)).toString());
            return single;
        }
        JsonArray alternatives = new JsonArray();
        for (Item item : values) {
            JsonObject entry = new JsonObject();
            entry.addProperty("item", ForgeRegistries.ITEMS.getKey(item).toString());
            alternatives.add(entry);
        }
        return alternatives;
    }

    private static List<Item> mappedItems(String name, TagResolver tags) {
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id == null) throw new JsonParseException("Invalid item tag " + name);
        TagKey<Item> tag = TagKey.create(Registries.ITEM, id);
        List<Item> items = tags.get(tag).stream().filter(item -> item != Items.AIR).distinct()
                .sorted(Comparator.comparing(item -> ForgeRegistries.ITEMS.getKey(item))).toList();
        if (items.isEmpty()) throw new MissingMapping();
        return items;
    }

    static Merge merge(Collection<Recipe<?>> existing, Map<ResourceLocation, Recipe<?>> previous,
            List<Recipe<?>> candidates, Predicate<ResourceLocation> normalRecipePresent) {
        Map<ResourceLocation, Recipe<?>> recipes = new LinkedHashMap<>();
        boolean changed = false;
        for (Recipe<?> recipe : existing) {
            if (previous.get(recipe.getId()) == recipe) changed = true;
            else recipes.put(recipe.getId(), recipe);
        }
        Map<ResourceLocation, Recipe<?>> owned = new LinkedHashMap<>();
        for (Recipe<?> recipe : candidates) {
            // Even a normal recipe filtered out by its conditions explicitly owns this resource ID.
            if (normalRecipePresent.test(recipe.getId()) || recipes.containsKey(recipe.getId())) continue;
            recipes.put(recipe.getId(), recipe);
            owned.put(recipe.getId(), recipe);
            changed = true;
        }
        return new Merge(List.copyOf(recipes.values()), Map.copyOf(owned), changed);
    }

    static ICondition.IContext context(RegistryAccess registries, FeatureFlagSet features) {
        return new ICondition.IContext() {
            @Override
            public <T> Map<ResourceLocation, Collection<Holder<T>>> getAllTags(ResourceKey<? extends Registry<T>> registry) {
                return registries.registry(registry)
                        .map(reg -> reg.getTags().collect(Collectors.toMap(
                                pair -> pair.getFirst().location(),
                                pair -> (Collection<Holder<T>>) pair.getSecond().stream().toList())))
                        .orElse(Map.of());
            }

            @Override
            public <T> Collection<Holder<T>> getTag(TagKey<T> key) {
                return registries.registry(key.registry())
                        .flatMap(reg -> reg.getTag(key))
                        .map(set -> (Collection<Holder<T>>) set.stream().toList())
                        .orElse(List.of());
            }
        };
    }

    static boolean integrationEnabled(String integration) {
        ForgeConfigSpec.BooleanValue config = switch (integration) {
            case "bop" -> ModConfig.COMMON.biomesOPlenty;
            case "aoa" -> ModConfig.COMMON.adventOfAscension;
            case "ic2", "none" -> null;
            default -> throw new JsonParseException("Unknown compatibility integration " + integration);
        };
        return config == null || (ModConfig.COMMON_SPEC.isLoaded() ? config.get() : config.getDefault());
    }

    @FunctionalInterface interface TagResolver { List<Item> get(TagKey<Item> tag); }
    record Template(ResourceLocation id, int sourceLine, String integration, boolean enabled, String resultTag, JsonObject metadata, JsonObject recipe) {}
    record Merge(List<Recipe<?>> recipes, Map<ResourceLocation, Recipe<?>> owned, boolean changed) {}
    private static final class MissingMapping extends RuntimeException {}
}
