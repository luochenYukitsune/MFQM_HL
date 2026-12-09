package com.mfqm.morefunquicksandmod.item;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mfqm.morefunquicksandmod.registry.ModEntities;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.registries.ForgeRegistries;

/** A 32-shot world-source sampler. Ammo is a registry identifier, never a numeric block ID. */
public final class LiquidGunItem extends Item {
    public LiquidGunItem(Properties properties) { super(properties.stacksTo(1)); }
    public static int shots(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains("mfqm_shots") ? tag.getInt("mfqm_shots") : 32;
    }
    public static BlockState loadedState(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        String id = tag != null && tag.contains("mfqm_liquid") ? tag.getString("mfqm_liquid") : "minecraft:water";
        ResourceLocation key = ResourceLocation.tryParse(id);
        Block block = key == null ? null : ForgeRegistries.BLOCKS.getValue(key);
        return (block == null || block == Blocks.AIR ? Blocks.WATER : block).defaultBlockState();
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown() && shots(stack) > 0) {
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        var hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != HitResult.Type.BLOCK || !level.mayInteract(player, hit.getBlockPos())
                || !player.mayUseItemAt(hit.getBlockPos(), hit.getDirection(), stack)) return InteractionResultHolder.pass(stack);
        BlockState state = level.getBlockState(hit.getBlockPos());
        if (!state.getFluidState().isSource() || !(state.getBlock() instanceof LiquidBlock)) return InteractionResultHolder.pass(stack);
        if (!level.isClientSide()) {
            if (!level.setBlock(hit.getBlockPos(), Blocks.AIR.defaultBlockState(), 3)) return InteractionResultHolder.fail(stack);
            CompoundTag tag = stack.getOrCreateTag();
            tag.putString("mfqm_liquid", ForgeRegistries.BLOCKS.getKey(state.getBlock()).toString());
            tag.putInt("mfqm_shots", 32);
            level.playSound(null, hit.getBlockPos(), SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 1, 1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
    @Override public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (!(entity instanceof ServerPlayer player) || shots(stack) <= 0) return;
        ModEntities.fireLiquid(player, loadedState(stack));
        if (!player.getAbilities().instabuild) {
            stack.getOrCreateTag().putInt("mfqm_shots", Math.max(0, shots(stack) - 1));
        }
        level.playSound(null, player.blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1, 1);
    }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.BOW; }
    @Override public int getUseDuration(ItemStack stack) { return 72000; }
    @Override public boolean isBarVisible(ItemStack stack) { return shots(stack) < 32; }
    @Override public int getBarWidth(ItemStack stack) { return Math.round(CompatMath.clamp(shots(stack), 0, 32) * 13f / 32); }
    @Override public int getBarColor(ItemStack stack) { return 0x38b7eb; }
    @Override public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(shots(stack) == 0 ? Component.translatable("itemLiqGun.empty") : loadedState(stack).getBlock().getName());
        lines.add(Component.literal(shots(stack) + "/32"));
        lines.add(Component.translatable("itemLiqGun.instruction1"));
        lines.add(Component.translatable("itemLiqGun.instruction2"));
    }
}
