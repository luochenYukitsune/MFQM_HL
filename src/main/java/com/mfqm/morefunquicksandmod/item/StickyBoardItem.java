package com.mfqm.morefunquicksandmod.item;

import com.mfqm.morefunquicksandmod.block.StickyBoardBlock;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** One stable item identity, with explicit empty/coated names and preserved coating NBT. */
public final class StickyBoardItem extends BlockItem {
    public StickyBoardItem(Block block, Properties properties) { super(block, properties); }
    public static int charge(ItemStack stack) {
        CompoundTag tag = stack.getTagElement(BLOCK_STATE_TAG);
        if (tag == null || !tag.contains(StickyBoardBlock.CHARGE.getName())) return 0;
        return StickyBoardBlock.CHARGE.getValue(tag.get(StickyBoardBlock.CHARGE.getName()).getAsString()).orElse(0);
    }
    public static DyeColor color(ItemStack stack) {
        CompoundTag tag = stack.getTagElement(BLOCK_STATE_TAG);
        if (tag == null || !tag.contains(StickyBoardBlock.COLOR.getName())) return DyeColor.WHITE;
        return StickyBoardBlock.COLOR.getValue(tag.get(StickyBoardBlock.COLOR.getName()).getAsString()).orElse(DyeColor.WHITE);
    }
    public static boolean concealed(ItemStack stack) {
        if (charge(stack) <= 0) return false;
        CompoundTag tag = stack.getTagElement(BLOCK_STATE_TAG);
        if (tag == null || !tag.contains(StickyBoardBlock.CONCEALED.getName())) return false;
        return StickyBoardBlock.CONCEALED.getValue(tag.get(StickyBoardBlock.CONCEALED.getName()).getAsString()).orElse(false);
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
    @Override public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        int amount = charge(stack);
        boolean hidden = concealed(stack);
        String key = amount <= 0 ? "tooltip.mfqm.sticky_board.empty"
                : hidden ? "tooltip.mfqm.sticky_board.concealed" : "tooltip.mfqm.sticky_board.coated";
        lines.add(Component.translatable(key, amount)
                .withStyle(amount <= 0 ? net.minecraft.ChatFormatting.GRAY
                        : hidden ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.GREEN));
    }
}
