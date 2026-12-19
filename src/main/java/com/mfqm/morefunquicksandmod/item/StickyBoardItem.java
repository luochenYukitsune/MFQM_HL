package com.mfqm.morefunquicksandmod.item;

import com.mfqm.morefunquicksandmod.block.StickyBoardBlock;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;
import java.util.function.Consumer;

/** One stable item identity, with explicit empty/coated names and preserved coating components. */
public final class StickyBoardItem extends BlockItem {
    public StickyBoardItem(Block block,Properties properties){super(block,properties);}
    public static int charge(ItemStack stack) {
        var property=stack.getOrDefault(DataComponents.BLOCK_STATE,BlockItemStateProperties.EMPTY).get(StickyBoardBlock.CHARGE);
        return property==null?0:property;
    }
    public static DyeColor color(ItemStack stack) {
        var property=stack.getOrDefault(DataComponents.BLOCK_STATE,BlockItemStateProperties.EMPTY).get(StickyBoardBlock.COLOR);
        return property==null?DyeColor.WHITE:property;
    }
    public static boolean concealed(ItemStack stack) {
        if (charge(stack) <= 0) return false;
        var property=stack.getOrDefault(DataComponents.BLOCK_STATE,BlockItemStateProperties.EMPTY).get(StickyBoardBlock.CONCEALED);
        return Boolean.TRUE.equals(property);
    }
    @Override public Component getName(ItemStack stack) {
        if (charge(stack) <= 0) return Component.translatable("item.mfqm.sticky_board.empty");
        DyeColor color = color(stack);
        boolean hidden = concealed(stack);
        if (color != DyeColor.WHITE) {
            return Component.translatable(hidden ? "item.mfqm.sticky_board.concealed.dyed" : "item.mfqm.sticky_board.coated.dyed",
                    Component.translatable("color.minecraft." + color.getName()));
        }
        return Component.translatable(hidden ? "item.mfqm.sticky_board.concealed" : "item.mfqm.sticky_board.coated");
    }
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,TooltipDisplay display,Consumer<Component> lines,TooltipFlag flag) {
        int amount=charge(stack);
        boolean hidden = concealed(stack);
        String key = amount <= 0 ? "tooltip.mfqm.sticky_board.empty"
                : hidden ? "tooltip.mfqm.sticky_board.concealed" : "tooltip.mfqm.sticky_board.coated";
        lines.accept(Component.translatable(key, amount)
                .withStyle(amount <= 0 ? net.minecraft.ChatFormatting.GRAY
                        : hidden ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.GREEN));
    }
}
