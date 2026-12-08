package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.block.StickyBoardBlock;
import com.mfqm.morefunquicksandmod.gameplay.GlueColors;
import com.mfqm.morefunquicksandmod.item.StickyBoardItem;
import com.mfqm.morefunquicksandmod.registry.ModFluids;
import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.Map;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = MFQM.MOD_ID, value = Dist.CLIENT)
public final class LegacyFluidRendering {
    private static final Map<String, String> TEXTURES = Map.ofEntries(
            Map.entry("bog", "bog"), Map.entry("dry_quicksand", "sand"), Map.entry("jungle_quicksand", "junglequicksand"),
            Map.entry("liquid_mire", "mire"), Map.entry("stable_liquid_mire", "mire"), Map.entry("sinky_liquid", "sinkyliquid"),
            Map.entry("sinking_slime", "slime"), Map.entry("mucus", "mucus"), Map.entry("tar", "tar"), Map.entry("acid", "acid"),
            Map.entry("slurry", "slurry"), Map.entry("honey", "honey"), Map.entry("liquid_chocolate", "choco"));
    @SubscribeEvent public static void register(RegisterClientExtensionsEvent event) {
        ModFluids.entries().forEach((id, entry) -> {
            boolean glue = GlueColors.isGlueId(id);
            String texture = glue ? "glue" : TEXTURES.get(id);
            int tint = glue ? GlueColors.fluidArgb(GlueColors.colorOfBlockId(id)) : -1;
            event.registerFluidType(new IClientFluidTypeExtensions() {
                @Override public Identifier getStillTexture() { return Identifier.fromNamespaceAndPath(MFQM.MOD_ID, "blocks/" + texture + "_still"); }
                @Override public Identifier getFlowingTexture() { return Identifier.fromNamespaceAndPath(MFQM.MOD_ID, "blocks/" + texture + (texture.equals("glue") ? "_flow" : "_flowing")); }
                @Override public int getTintColor() { return tint; }
            }, entry.type().get());
        });
    }
    @SubscribeEvent public static void setup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            var translucent = new ArrayList<>(GlueColors.allFluidIds());
            translucent.addAll(java.util.List.of("honey", "tar", "sinking_slime", "mucus", "sinky_liquid"));
            for (String id : translucent) {
                var entry = ModFluids.entry(id);
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(entry.source().get(), net.minecraft.client.renderer.chunk.ChunkSectionLayer.TRANSLUCENT);
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(entry.flowing().get(), net.minecraft.client.renderer.chunk.ChunkSectionLayer.TRANSLUCENT);
            }
        });
    }
    public static int stickyBoardBlockColor(BlockState state, BlockAndTintGetter level, BlockPos pos, int tintIndex) {
        if (tintIndex == 0 && state.hasProperty(StickyBoardBlock.COLOR)) {
            return GlueColors.fluidArgb(state.getValue(StickyBoardBlock.COLOR));
        }
        return -1;
    }
    public record GlueBucketTintSource() implements ItemTintSource {
        public static final MapCodec<GlueBucketTintSource> MAP_CODEC = MapCodec.unit(new GlueBucketTintSource());
        @Override public int calculate(ItemStack stack, ClientLevel level, LivingEntity entity) {
            return GlueColors.fluidArgb(GlueColors.bucketColor(stack));
        }
        @Override public MapCodec<GlueBucketTintSource> type() { return MAP_CODEC; }
    }
    public record StickyBoardTintSource() implements ItemTintSource {
        public static final MapCodec<StickyBoardTintSource> MAP_CODEC = MapCodec.unit(new StickyBoardTintSource());
        @Override public int calculate(ItemStack stack, ClientLevel level, LivingEntity entity) {
            return GlueColors.fluidArgb(StickyBoardItem.color(stack));
        }
        @Override public MapCodec<StickyBoardTintSource> type() { return MAP_CODEC; }
    }
    private LegacyFluidRendering() {}
}
