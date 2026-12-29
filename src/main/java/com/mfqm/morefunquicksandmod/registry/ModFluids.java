package com.mfqm.morefunquicksandmod.registry;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.gameplay.GlueColors;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.common.SoundAction;
import net.minecraftforge.common.SoundActions;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModFluids {
    public static final DeferredRegister<Fluid> FLUIDS =
            DeferredRegister.create(ForgeRegistries.FLUIDS, MFQM.MOD_ID);
    public static final DeferredRegister<FluidType> FLUID_TYPES =
            DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, MFQM.MOD_ID);
    public record Entry(String id, String bucketId, RegistryObject<FluidType> type,
                        RegistryObject<ForgeFlowingFluid.Source> source,
                        RegistryObject<ForgeFlowingFluid.Flowing> flowing) {}
    private static final Map<String, String> TEXTURES = Map.ofEntries(
            Map.entry("bog", "bog"), Map.entry("dry_quicksand", "sand"), Map.entry("jungle_quicksand", "junglequicksand"),
            Map.entry("liquid_mire", "mire"), Map.entry("stable_liquid_mire", "mire"), Map.entry("sinky_liquid", "sinkyliquid"),
            Map.entry("sinking_slime", "slime"), Map.entry("mucus", "mucus"), Map.entry("tar", "tar"), Map.entry("acid", "acid"),
            Map.entry("slurry", "slurry"), Map.entry("honey", "honey"), Map.entry("liquid_chocolate", "choco"));
    private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();
    static {
        add("bog", "bog_bucket", 2500, 8500, 288, 30);
        add("dry_quicksand", "sand_bucket", 500, 1000, 318, 8);
        add("jungle_quicksand", "quicksand_bucket", 3000, 9000, 298, 35);
        add("liquid_mire", "mire_bucket", 1000, 7500, 288, 25);
        add("stable_liquid_mire", "mire_bucket", 1000, 7500, 288, 25);
        add("sinky_liquid", "", 750, 2500, 329, 12);
        add("sinking_slime", "slime_bucket", 6000, 15000, 288, 50);
        add("mucus", "mucus_bucket", 6000, 15000, 301, 50);
        add("tar", "tar_bucket", 5000, 10000, 345, 40);
        add("acid", "acid_bucket", 750, 2500, 329, 12);
        add("slurry", "slurry_bucket", 2000, 8500, 308, 30);
        add("honey", "honey_bucket", 3500, 9000, 303, 35);
        add("liquid_chocolate", "chocolate_bucket", 3500, 9000, 313, 35);
        for (String id : GlueColors.allFluidIds()) {
            add(id, "glue_bucket", 4000, 18000, 293, 45);
        }
    }

    private static void add(String id, String bucket, int density, int viscosity, int temperature, int tickRate) {
        boolean glue = GlueColors.isGlueId(id);
        String texture = glue ? "glue" : TEXTURES.get(id);
        int tint = glue ? GlueColors.fluidArgb(GlueColors.colorOfBlockId(id)) : -1;
        ResourceLocation stillTexture = MFQM.id("blocks/" + texture + "_still");
        ResourceLocation flowingTexture = MFQM.id("blocks/" + texture + (texture.equals("glue") ? "_flow" : "_flowing"));
        RegistryObject<FluidType> type = FLUID_TYPES.register(id, () -> new FluidType(FluidType.Properties.create()
                .descriptionId("fluid." + MFQM.MOD_ID + "." + id)
                .density(density).viscosity(viscosity).temperature(temperature)
                .motionScale(0).canPushEntity(false).canSwim(false).canDrown(isWaterMire(id))
                .canExtinguish(!id.equals("tar"))) {
            @Override
            public boolean canDrownIn(LivingEntity entity) {
                // Legacy liquid mire used vanilla water air; other media use the sinking capability.
                return super.canDrownIn(entity) && (entity == null || !entity.canBreatheUnderwater()
                        && !(entity instanceof com.mfqm.morefunquicksandmod.entity.BlobEntity blob
                        && blob.kind() == com.mfqm.morefunquicksandmod.entity.BlobEntity.Kind.MUD));
            }

            @Override
            @Nullable
            public SoundEvent getSound(SoundAction action) {
                if (glue) {
                    if (SoundActions.BUCKET_FILL.equals(action)) {
                        return ModSounds.GLUE_SCOOP.get();
                    }
                    if (SoundActions.BUCKET_EMPTY.equals(action)) {
                        return ModSounds.GLUE_POUR.get();
                    }
                }
                return super.getSound(action);
            }

            @Override
            public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
                consumer.accept(new IClientFluidTypeExtensions() {
                    @Override public ResourceLocation getStillTexture() { return stillTexture; }
                    @Override public ResourceLocation getFlowingTexture() { return flowingTexture; }
                    @Override public int getTintColor() { return tint; }
                });
            }
        });
        var source = FLUIDS.register(id, () -> new ForgeFlowingFluid.Source(properties(id, tickRate)));
        var flowing = FLUIDS.register("flowing_" + id, () -> new ForgeFlowingFluid.Flowing(properties(id, tickRate)));
        ENTRIES.put(id, new Entry(id, bucket, type, source, flowing));
    }

    private static ForgeFlowingFluid.Properties properties(String id, int ticks) {
        var entry = ENTRIES.get(id);
        return new ForgeFlowingFluid.Properties(entry.type, entry.source, entry.flowing)
                .block(() -> (LiquidBlock) ModBlocks.byId(id))
                .bucket(() -> entry.bucketId.isEmpty() ? Items.AIR : ForgeRegistries.ITEMS.getValue(MFQM.id(entry.bucketId)))
                .tickRate(ticks).slopeFindDistance(2).levelDecreasePerBlock(2).explosionResistance(100);
    }

    public static void register(IEventBus bus) { FLUIDS.register(bus); FLUID_TYPES.register(bus); }
    public static FlowingFluid source(String id) { return ENTRIES.get(id).source.get(); }
    public static boolean isWaterMire(String id) { return id.equals("liquid_mire") || id.equals("stable_liquid_mire"); }
    public static Entry entry(String id) { return ENTRIES.get(id); }
    public static Map<String, Entry> entries() { return Collections.unmodifiableMap(ENTRIES); }
    private ModFluids() {}
}
