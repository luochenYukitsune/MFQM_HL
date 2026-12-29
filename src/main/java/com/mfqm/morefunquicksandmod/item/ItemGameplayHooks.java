package com.mfqm.morefunquicksandmod.item;

import com.mfqm.morefunquicksandmod.block.StickyBoardBlock;
import com.mfqm.morefunquicksandmod.block.StickyBoardBreakRules;
import com.mfqm.morefunquicksandmod.gameplay.AdhesionController;
import com.mfqm.morefunquicksandmod.gameplay.GlueColors;
import com.mfqm.morefunquicksandmod.registry.ModItems;
import com.mfqm.morefunquicksandmod.registry.ModSounds;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.ForgeRegistries;

public final class ItemGameplayHooks {
    private static final Map<String, String> BUCKETS = Map.ofEntries(
            Map.entry("bog", "bog_bucket"), Map.entry("liquid_mire", "mire_bucket"), Map.entry("stable_liquid_mire", "mire_bucket"),
            Map.entry("jungle_quicksand", "quicksand_bucket"), Map.entry("sinking_slime", "slime_bucket"),
            Map.entry("dry_quicksand", "sand_bucket"), Map.entry("tar", "tar_bucket"), Map.entry("acid", "acid_bucket"),
            Map.entry("mucus", "mucus_bucket"), Map.entry("liquid_chocolate", "chocolate_bucket"),
            Map.entry("slurry", "slurry_bucket"), Map.entry("honey", "honey_bucket"), Map.entry("glue", "glue_bucket"));
    public static void register(IEventBus bus) {
        bus.addListener(ItemGameplayHooks::onBlock);
        bus.addListener(ItemGameplayHooks::onItem);
        bus.addListener(ItemGameplayHooks::onBreakSpeed);
        bus.addListener(ItemGameplayHooks::onBlockBreak);
    }

    private static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        if (player == null) return;
        BlockPos pos = event.getPosition().orElse(null);
        if (pos == null) return;
        if (!canBreakStickyBoardOrFloor(player, player.level(), pos, event.getState())) {
            event.setNewSpeed(0.0F);
        }
    }

    private static void onBlockBreak(BlockEvent.BreakEvent event) {
        Player player = event.getPlayer();
        if (player == null) return;
        if (event.getLevel() instanceof Level level
                && !canBreakStickyBoardOrFloor(player, level, event.getPos(), event.getState())) {
            event.setCanceled(true);
        }
    }

    public static boolean canBreakStickyBoardOrFloor(Player player, Level level, BlockPos pos, BlockState state) {
        boolean isBoard = state.getBlock() instanceof StickyBoardBlock;
        boolean coated = isBoard && StickyBoardBlock.isCoated(state);
        boolean trappedBoard = isBoard && AdhesionController.isTrappedOnBoard(player, level, pos);
        boolean trappedFloor = AdhesionController.isTrappedOnBoard(player, level, pos.above());
        boolean holdingScraper = player.getMainHandItem().getItem() instanceof GlueScraperItem;
        return StickyBoardBreakRules.canBreak(player.isCreative(), isBoard, coated, trappedBoard, trappedFloor, holdingScraper);
    }
    private static void onBlock(PlayerInteractEvent.RightClickBlock event) {
        if (collect(event.getLevel(), event.getEntity(), event.getHand(), event.getHitVec())) {
            event.setCancellationResult(InteractionResult.SUCCESS); event.setCanceled(true);
        }
    }
    private static void onItem(PlayerInteractEvent.RightClickItem event) {
        if (collect(event.getLevel(), event.getEntity(), event.getHand(), Pov.hit(event.getLevel(), event.getEntity(), ClipContext.Fluid.SOURCE_ONLY))) {
            event.setCancellationResult(InteractionResult.SUCCESS); event.setCanceled(true);
        }
    }
    private static boolean collect(Level level, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (!held.is(Items.BUCKET) || hit.getType() != HitResult.Type.BLOCK) return false;
        BlockPos pos = hit.getBlockPos();
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, hit.getDirection(), held)) return false;
        BlockState state = level.getBlockState(pos);
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (id == null || !id.getNamespace().equals("mfqm")) return false;
        boolean glue = GlueColors.isGlueId(id.getPath());
        ItemStack filled;
        if (id.getPath().equals("brown_clay")) {
            String item = state.getValue(LegacyBlockItem.VARIANT) < 4 ? "brown_clay_bucket" : "mineral_clay_bucket";
            filled = new ItemStack(ModItems.byId(item));
        } else if (glue) {
            if (!state.hasProperty(LiquidBlock.LEVEL) || state.getValue(LiquidBlock.LEVEL) != 0) return false;
            filled = GlueColors.coloredBucket(GlueColors.colorOfBlockId(id.getPath()));
        } else {
            String item = BUCKETS.get(id.getPath());
            if (item == null || !state.hasProperty(LiquidBlock.LEVEL) || state.getValue(LiquidBlock.LEVEL) != 0) return false;
            filled = new ItemStack(ModItems.byId(item));
        }
        if (!level.isClientSide()) {
            if (!level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3)) return false;
            player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, filled));
            level.playSound(null, pos, glue ? ModSounds.GLUE_SCOOP.get() : SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 1.0F, 1.0F);
            level.gameEvent(player, GameEvent.FLUID_PICKUP, pos);
        }
        return true;
    }
    private static final class Pov extends Item {
        private Pov() { super(new Properties()); }
        static BlockHitResult hit(Level level, Player player, ClipContext.Fluid fluid) {
            return getPlayerPOVHitResult(level, player, fluid);
        }
    }
    private ItemGameplayHooks() {}
}
