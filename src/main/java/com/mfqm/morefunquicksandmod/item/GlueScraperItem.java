package com.mfqm.morefunquicksandmod.item;

import com.mfqm.morefunquicksandmod.block.StickyBoardBlock;
import com.mfqm.morefunquicksandmod.block.StickyBoardBreakRules;
import com.mfqm.morefunquicksandmod.gameplay.AdhesionController;
import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import com.mfqm.morefunquicksandmod.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Dedicated scraper/pry tool for removing coated sticky boards, scraping board coating,
 * and cleaning adhesive residue from footwear.
 */
public final class GlueScraperItem extends Item {
    public GlueScraperItem(Item.Properties properties) {
        super(properties.stacksTo(1).durability(128));
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        if (state.getBlock() instanceof StickyBoardBlock) {
            return 10.0F;
        }
        return super.getDestroySpeed(stack, state);
    }

    @Override
    public boolean isCorrectToolForDrops(BlockState state) {
        return state.getBlock() instanceof StickyBoardBlock || super.isCorrectToolForDrops(state);
    }

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity miner) {
        if (!level.isClientSide() && state.getBlock() instanceof StickyBoardBlock) {
            stack.hurtAndBreak(1, miner, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
        }
        return super.mineBlock(stack, level, state, pos, miner);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        if (!(state.getBlock() instanceof StickyBoardBlock) || !StickyBoardBlock.isCoated(state)) {
            return InteractionResult.PASS;
        }
        if (!player.mayBuild() || !level.mayInteract(player, pos)
                || !player.mayUseItemAt(pos, context.getClickedFace(), context.getItemInHand())) {
            return InteractionResult.FAIL;
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResult.PASS;
        }
        boolean trappedOnThis = AdhesionController.isTrappedOnBoard(player, level, pos);
        int current = state.getValue(StickyBoardBlock.CHARGE);
        int target = StickyBoardBreakRules.chargeAfterScrape(current, trappedOnThis);
        if (target == current) return InteractionResult.PASS;

        if (level instanceof ServerLevel server) {
            StickyBoardBlock.consumeCoating(server, pos, current - target);
            server.playSound(null, pos, ModSounds.GLUE_SCRAPE.get(), SoundSource.PLAYERS, 0.9F, 0.95F);
            server.sendParticles(ParticleTypes.ITEM_SNOWBALL,
                    pos.getX() + 0.5, pos.getY() + 0.12, pos.getZ() + 0.5,
                    6, 0.25, 0.05, 0.25, 0.02);
            if (!player.getAbilities().instabuild) {
                InteractionHand usedHand = context.getHand();
                context.getItemInHand().hurtAndBreak(1, player, p -> p.broadcastBreakEvent(usedHand));
            }
            if (trappedOnThis) {
                player.getCooldowns().addCooldown(this, StickyBoardBreakRules.TRAPPED_SCRAPE_COOLDOWN_TICKS);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.pass(stack);
        }
        if (AdhesionController.trappingBoard(player, level) != null || QuicksandPhysics.findContact(player, level) != null) {
            return InteractionResultHolder.pass(stack);
        }
        var state = QuicksandPhysics.state(player);
        if (state.soleResidueTicks <= 0) {
            return InteractionResultHolder.pass(stack);
        }
        if (level instanceof ServerLevel server && player instanceof ServerPlayer serverPlayer) {
            if (!QuicksandPhysics.scrapeSoleResidue(serverPlayer)) {
                return InteractionResultHolder.pass(stack);
            }
            server.playSound(null, player.blockPosition(), ModSounds.GLUE_SCRAPE.get(), SoundSource.PLAYERS, 0.7F, 1.12F);
            server.sendParticles(ParticleTypes.ITEM_SNOWBALL,
                    player.getX(), player.getY() + 0.1, player.getZ(),
                    5, 0.2, 0.04, 0.2, 0.02);
            if (!player.getAbilities().instabuild) {
                stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(hand));
            }
            player.getCooldowns().addCooldown(this, StickyBoardBreakRules.SOLE_SCRAPE_COOLDOWN_TICKS);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
