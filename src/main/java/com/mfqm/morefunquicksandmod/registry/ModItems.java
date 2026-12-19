package com.mfqm.morefunquicksandmod.registry;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.gameplay.GlueColors;
import com.mfqm.morefunquicksandmod.item.*;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MFQM.MOD_ID);
    private static final Map<String, RegistryObject<Item>> ENTRIES = new LinkedHashMap<>();
    static {
        ModBlocks.entries().forEach((id, block) -> {
            // Glue is obtained and placed with its bucket; a liquid block item cannot be used.
            if (GlueColors.isGlueId(id)) return;
            if (id.equals("sticky_board")) {
                register(id, properties -> new StickyBoardItem(block.get(), properties));
                return;
            }
            register(id, properties -> new LegacyBlockItem(block, 0, id.equals("peat") ? 9603 : 0, properties));
            int variants = switch (id) {
                case "mud", "tendrils" -> 4;
                case "soft_snow", "soft_gravel" -> 2;
                case "morass" -> 9;
                case "brown_clay", "wax_wood" -> 8;
                case "honeycomb" -> 3;
                case "sinking_rug" -> 16;
                case "blossom" -> 12;
                case "blossom_slab", "moor_grass" -> 6;
                case "meat_wall" -> 11;
                default -> 1;
            };
            for (int n = 1; n < variants; n++) {
                int variant = n;
                register(id + "_variant_" + n, properties -> new LegacyBlockItem(block, variant, 0, properties));
            }
        });
        bucket("bog_bucket", "bog", 0, 0);
        bucket("brown_clay_bucket", "brown_clay", 0, 0);
        bucket("mineral_clay_bucket", "brown_clay", 4, 0);
        bucket("quicksand_bucket", "jungle_quicksand", 0, 0);
        bucket("sand_bucket", "minecraft:sand", 0, 0);
        bucket("mire_bucket", "stable_liquid_mire", 0, 0);
        bucket("slime_bucket", "sinking_slime", 0, 0);
        bucket("mucus_bucket", "mucus", 0, 0);
        bucket("tar_bucket", "tar", 0, 4800);
        bucket("acid_bucket", "acid", 0, 0);
        bucket("chocolate_bucket", "liquid_chocolate", 0, 0);
        register("chocolate_powder_bucket", p -> new Item(p.stacksTo(1).craftRemainder(Items.BUCKET)));
        bucket("honey_bucket", "honey", 0, 0);
        bucket("slurry_bucket", "slurry", 0, 0);
        bucket("glue_bucket", "glue", 0, 0);
        register("glue_scraper", GlueScraperItem::new);
        register("fertilizer", FertilizerItem::new);
        register("long_stick", p -> new ConnectorItem("long_stick", p.stacksTo(1)));
        register("rescuing", p -> new ConnectorItem("rescue", p.stacksTo(1)));
        register("rope", p -> new ConnectorItem("rope", p.durability(64)));
        register("cable", p -> new Item(p.stacksTo(1)));
        register("coil", Item::new);
        register("hook", Item::new);
        register("filter", Item::new);
        equipment("gas_mask", ArmorItem.Type.HELMET);
        register("grappling_hook", p -> new ConnectorItem("hook", p.durability(64)));
        register("broken_grappling_hook", p -> new Item(p.stacksTo(1)));
        register("liquid_gun", LiquidGunItem::new);
        register("wax_piece", Item::new);
        equipment("life_jacket", ArmorItem.Type.CHESTPLATE);
        register("peat_item", p -> new LegacyFuelItem(1067, p));
        food("raw_larva", 2, .1f, () -> new MobEffectInstance(MobEffects.HUNGER, 600), .5f, 32);
        food("cooked_larva", 3, .15f, () -> new MobEffectInstance(MobEffects.HUNGER, 600), .25f, 32);
        food("cranberry", 1, .1f, null, 0f, 8);
        food("donut", 3, .4f, null, 0f, 32);
        food("glazed_donut", 4, .5f, null, 0f, 32);
        food("sprinkled_donut", 5, .5f, null, 0f, 32);
        food("pink_sprinkled_donut", 8, .5f, null, 0f, 32);
        food("chocolate_donut", 8, .6f, null, 0f, 32);
        register("bottle_of_mire", p -> new LegacyDrinkItem(p.stacksTo(16), List.of(
                () -> new MobEffectInstance(MobEffects.POISON, 200, 2),
                () -> new MobEffectInstance(MobEffects.HUNGER, 1200, 2),
                () -> new MobEffectInstance(MobEffects.CONFUSION, 1200, 2))));
        register("sinking_potion", p -> new SinkingDrinkItem(p.stacksTo(16), List.of(
                () -> new MobEffectInstance(MobEffects.WITHER, 200, 2),
                () -> new MobEffectInstance(MobEffects.HUNGER, 2400, 2),
                () -> new MobEffectInstance(MobEffects.CONFUSION, 2400, 2))));
        register("hot_chocolate", p -> new LegacyDrinkItem(p.stacksTo(16).food(
                new FoodProperties.Builder().nutrition(8).saturationMod(1f).alwaysEat()
                        .effect(() -> new MobEffectInstance(MobEffects.REGENERATION, 200), 1f).build()), List.of()));
        register("splash_sinking_potion", SplashSinkingPotionItem::new);
        register("empty_honeycomb", Item::new);
        food("filled_honeycomb", 3, .4f, null, 0f, 32);
        equipment("wading_boots", ArmorItem.Type.BOOTS);
        equipment("tall_leather_boots", ArmorItem.Type.BOOTS);
        equipment("slimy_tall_leather_boots", ArmorItem.Type.BOOTS);
        spawnEgg("vore_slime", 0x51a03e, 0x7ebf6e);
        spawnEgg("muddy_blob", 0x4b382a, 0x705642);
        spawnEgg("sand_blob", 0xdac78a, 0xa89259);
        spawnEgg("tar_slime", 0x1c1a1c, 0x3b353b);
        spawnEgg("bee", 0xedc343, 0x43241b);
    }

    private static void register(String id, Function<Item.Properties, Item> factory) {
        ENTRIES.put(id, ITEMS.register(id, () -> factory.apply(new Item.Properties())));
    }

    private static void bucket(String id, String block, int variant, int fuel) {
        register(id, p -> new LegacyBucketItem(block, variant, fuel, p));
    }

    private static void equipment(String id, ArmorItem.Type type) {
        ArmorMaterial material = new LegacyArmorMaterial(id);
        register(id, p -> new LegacyArmorItem(id, material, type, p.stacksTo(1)));
    }

    private static void food(String id, int nutrition, float saturation, Supplier<MobEffectInstance> effect, float probability, int useTicks) {
        register(id, p -> {
            var builder = new FoodProperties.Builder().nutrition(nutrition).saturationMod(saturation);
            if (effect != null) builder.effect(effect, probability);
            Item.Properties props = p.food(builder.build());
            if (useTicks != 32) {
                return new Item(props) {
                    @Override public int getUseDuration(ItemStack stack) { return useTicks; }
                };
            }
            return new Item(props);
        });
    }

    private static void spawnEgg(String id, int backgroundColor, int highlightColor) {
        register(id + "_spawn_egg", p -> new ForgeSpawnEggItem(ModEntities.mobEntry(id), backgroundColor, highlightColor, p));
    }

    public static final class LegacyArmorItem extends ArmorItem {
        private final String armorId;

        public LegacyArmorItem(String armorId, ArmorMaterial material, Type type, Properties properties) {
            super(material, type, properties);
            this.armorId = armorId;
        }

        @Override
        public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
            return "mfqm:textures/models/armor/" + armorId + "_layer_1.png";
        }

        @Override
        public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
            return ImmutableMultimap.of();
        }

        @Override
        public boolean isDamageable(ItemStack stack) {
            return false;
        }
    }

    private record LegacyArmorMaterial(String id) implements ArmorMaterial {
        @Override public int getDurabilityForType(ArmorItem.Type type) { return 0; }
        @Override public int getDefenseForType(ArmorItem.Type type) { return 0; }
        @Override public int getEnchantmentValue() { return 0; }
        @Override public SoundEvent getEquipSound() { return SoundEvents.ARMOR_EQUIP_LEATHER; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.EMPTY; }
        @Override public String getName() { return MFQM.MOD_ID + ":" + id; }
        @Override public float getToughness() { return 0f; }
        @Override public float getKnockbackResistance() { return 0f; }
    }

    public static void register(IEventBus bus) { ITEMS.register(bus); }
    public static Item byId(String id) {
        RegistryObject<Item> value = ENTRIES.get(id);
        if (value == null) throw new IllegalArgumentException("Unknown MFQM item: " + id);
        return value.get();
    }
    public static Map<String, RegistryObject<Item>> entries() { return Collections.unmodifiableMap(ENTRIES); }
    public static boolean isCreativeVisible(String id) {
        if (id.equals("rescuing") || id.equals("sandstone_trap") || id.equals("vore_hole") || id.equals("meat_hole")) return false;
        // Clay textures and log axes are placement states, not separately obtainable grades.
        if (id.startsWith("brown_clay_variant_") || id.startsWith("wax_wood_variant_")) return id.endsWith("_4");
        return true;
    }
    private ModItems() {}
}
