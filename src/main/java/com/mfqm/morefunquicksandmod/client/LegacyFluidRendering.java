package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.block.StickyBoardBlock;
import com.mfqm.morefunquicksandmod.gameplay.GlueColors;
import com.mfqm.morefunquicksandmod.item.StickyBoardItem;
import com.mfqm.morefunquicksandmod.registry.ModFluids;
import com.mfqm.morefunquicksandmod.registry.ModItems;
import java.util.ArrayList;
import java.util.Map;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = MFQM.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LegacyFluidRendering {
    private static final Map<String, String> TEXTURES = Map.ofEntries(
            Map.entry("bog", "bog"), Map.entry("dry_quicksand", "sand"), Map.entry("jungle_quicksand", "junglequicksand"),
            Map.entry("liquid_mire", "mire"), Map.entry("stable_liquid_mire", "mire"), Map.entry("sinky_liquid", "sinkyliquid"),
            Map.entry("sinking_slime", "slime"), Map.entry("mucus", "mucus"), Map.entry("tar", "tar"), Map.entry("acid", "acid"),
            Map.entry("slurry", "slurry"), Map.entry("honey", "honey"), Map.entry("liquid_chocolate", "choco"));

    public static IClientFluidTypeExtensions fluidExtensions(String id) {
        boolean glue = GlueColors.isGlueId(id);
        String texture = glue ? "glue" : TEXTURES.get(id);
        int tint = glue ? GlueColors.fluidArgb(GlueColors.colorOfBlockId(id)) : -1;
        ResourceLocation still = MFQM.id("blocks/" + texture + "_still");
        ResourceLocation flowing = MFQM.id("blocks/" + texture + (texture.equals("glue") ? "_flow" : "_flowing"));
        return new IClientFluidTypeExtensions() {
            @Override public ResourceLocation getStillTexture() { return still; }
            @Override public ResourceLocation getFlowingTexture() { return flowing; }
            @Override public int getTintColor() { return tint; }
        };
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            var translucent = new ArrayList<>(GlueColors.allFluidIds());
            translucent.addAll(java.util.List.of("honey", "tar", "sinking_slime", "mucus", "sinky_liquid"));
            for (String id : translucent) {
                var entry = ModFluids.entry(id);
                ItemBlockRenderTypes.setRenderLayer(entry.source().get(), RenderType.translucent());
                ItemBlockRenderTypes.setRenderLayer(entry.flowing().get(), RenderType.translucent());
            }
            ItemProperties.register(ModItems.byId("glue_bucket"), MFQM.id("dyed"),
                    (stack, level, entity, seed) -> GlueColors.bucketColor(stack) != DyeColor.WHITE ? 1.0F : 0.0F);
            ItemProperties.register(ModItems.byId("sticky_board"), MFQM.id("coated"),
                    (stack, level, entity, seed) -> StickyBoardItem.charge(stack) > 0 ? 1.0F : 0.0F);
        });
    }

    public static int stickyBoardBlockColor(BlockState state, BlockAndTintGetter level, BlockPos pos, int tintIndex) {
        if (tintIndex == 0 && state.hasProperty(StickyBoardBlock.COLOR)) {
            return GlueColors.fluidArgb(state.getValue(StickyBoardBlock.COLOR));
        }
        return -1;
    }

    public static int glueBucketItemColor(ItemStack stack, int tintIndex) {
        return tintIndex == 1 ? GlueColors.fluidArgb(GlueColors.bucketColor(stack)) : -1;
    }

    public static int stickyBoardItemColor(ItemStack stack, int tintIndex) {
        return tintIndex == 0 ? GlueColors.fluidArgb(StickyBoardItem.color(stack)) : -1;
    }

    private LegacyFluidRendering() {}
}
