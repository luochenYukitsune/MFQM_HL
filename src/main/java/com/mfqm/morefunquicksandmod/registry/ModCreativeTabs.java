package com.mfqm.morefunquicksandmod.registry;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.block.StickyBoardBlock;
import com.mfqm.morefunquicksandmod.gameplay.GlueColors;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MFQM.MOD_ID);

    public static final RegistryObject<CreativeModeTab> MFQM_TAB = CREATIVE_TABS.register("mfqm_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.mfqm"))
                    .icon(() -> new ItemStack(ModItems.byId("grappling_hook")))
                    .displayItems((params, output) -> {
                        ModItems.entries().forEach((id, holder) -> {
                            if (id.equals("sticky_board")) {
                                for (DyeColor color : DyeColor.values()) {
                                    if (color != DyeColor.WHITE) output.accept(StickyBoardBlock.coatedStack(7, color));
                                }
                                output.accept(StickyBoardBlock.coatedStack(7));
                                output.accept(StickyBoardBlock.concealedStack(7));
                            }
                            if (id.equals("glue_bucket")) {
                                if (ModItems.isCreativeVisible(id) && holder.get().isEnabled(params.enabledFeatures())) {
                                    for (DyeColor color : DyeColor.values()) {
                                        output.accept(GlueColors.coloredBucket(color));
                                    }
                                }
                                return;
                            }
                            if (ModItems.isCreativeVisible(id) && holder.get().isEnabled(params.enabledFeatures())) output.accept(holder.get());
                        });
                    })
                    .build());

    public static void register(IEventBus bus) { CREATIVE_TABS.register(bus); }
    private ModCreativeTabs() {}
}
