package com.mfqm.morefunquicksandmod.block;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.item.StickyBoardItem;
import com.mfqm.morefunquicksandmod.registry.ModBlocks;
import com.mfqm.morefunquicksandmod.registry.ModItems;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.registries.ForgeRegistries;

/** Real server checks, invoked only in the explicitly enabled isolated validation world. */
public final class StickyBoardPortChecks {
    public static List<String> verify(ServerLevel level, BlockPos base) {
        var board = ForgeRegistries.BLOCKS.getValue(MFQM.id("sticky_board"));
        if (board == null || board == Blocks.AIR) throw new IllegalStateException("Sticky board must be registered");
        require(board instanceof StickyBoardBlock, "Sticky board uses its dedicated block");
        var passed = new ArrayList<String>();
        var saved = new LinkedHashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        for (var pos : BlockPos.betweenClosed(base.offset(-1, -1, -1), base.offset(3, 2, 2))) {
            require(level.getBlockEntity(pos) == null, "Board fixture must contain no block entity");
            saved.put(pos.immutable(), level.getBlockState(pos));
        }
        var player = new FakePlayer(level, new GameProfile(UUID.fromString("29dad746-c084-4696-b1e6-1a7af0c0a711"), "[MFQM Board]"));
        player.setPos(base.getX() + .5, base.getY() + 1, base.getZ() + .5);
        var hit = new BlockHitResult(Vec3.atCenterOf(base), Direction.UP, base, false);
        try {
            for (var pos : saved.keySet()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(base.below(), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(base, board.defaultBlockState(), 3);
            var state = level.getBlockState(base);
            require(state.getValue(StickyBoardBlock.CHARGE) == 0 && !StickyBoardBlock.isCoated(state), "Fresh empty board has no adhesion");
            require(state.getCollisionShape(level, base, CollisionContext.empty()).max(Direction.Axis.Y) == 1.0 / 16,
                    "Board collision is exactly 1/16 block tall");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.byId("glue_bucket")));
            require(state.use(level, player, InteractionHand.MAIN_HAND, hit).consumesAction(), "Glue bucket coats board through actual block use");
            require(level.getBlockState(base).getValue(StickyBoardBlock.CHARGE) == 7 && StickyBoardBlock.isCoated(level.getBlockState(base)), "Coating becomes full and adhesive");
            require(player.getMainHandItem().is(Items.BUCKET) && player.getMainHandItem().getCount() == 1, "Coating transfers exactly one bucket container");
            passed.add("board: exact thin collision, empty/nonempty adhesion, real right-click and single bucket return");

            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.byId("glue_bucket")));
            level.getBlockState(base).use(level, player, InteractionHand.MAIN_HAND, hit);
            require(player.getMainHandItem().is(ModItems.byId("glue_bucket")), "Already full board never wastes another bucket");
            require(StickyBoardBlock.consumeCoating(level, base, 3) == 4, "Server coating consumption subtracts charges");
            require(StickyBoardBlock.consumeCoating(level, base, -7) == 4 && StickyBoardBlock.consumeCoating(level, base, 0) == 4,
                    "Nonpositive consumption preserves existing coating");
            player.getAbilities().mayBuild = false;
            require(!level.getBlockState(base).use(level, player, InteractionHand.MAIN_HAND, hit).consumesAction(), "Restricted player cannot recoat board");
            require(level.getBlockState(base).getValue(StickyBoardBlock.CHARGE) == 4 && player.getMainHandItem().is(ModItems.byId("glue_bucket")), "Denied coating leaves board and bucket unchanged");
            player.getAbilities().mayBuild = true;
            player.getAbilities().instabuild = true;
            level.getBlockState(base).use(level, player, InteractionHand.MAIN_HAND, hit);
            require(level.getBlockState(base).getValue(StickyBoardBlock.CHARGE) == 7 && player.getMainHandItem().is(ModItems.byId("glue_bucket")), "Creative coating preserves held bucket");
            player.getAbilities().instabuild = false;
            require(StickyBoardBlock.consumeCoating(level, base, 3) == 4, "Consumption works after creative refill");
            var drops = Block.getDrops(level.getBlockState(base), level, base, null, player, ItemStack.EMPTY);
            require(drops.size() == 1 && drops.get(0).is(ModItems.byId("sticky_board")), "Actual board loot returns one reusable base");
            require(StickyBoardItem.charge(drops.get(0)) == 4, "Actual loot copies remaining coating state");
            level.setBlock(base, Blocks.AIR.defaultBlockState(), 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, drops.get(0));
            var supportHit = new BlockHitResult(Vec3.atCenterOf(base.below()).add(0, .5, 0), Direction.UP, base.below(), false);
            require(player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, supportHit)).consumesAction(), "Recovered board can actually be placed again");
            require(level.getBlockState(base).getValue(StickyBoardBlock.CHARGE) == 4 && player.getMainHandItem().isEmpty(), "Replaced board retains coating without duplicating its base");
            require(StickyBoardBlock.consumeCoating(level, base, Integer.MAX_VALUE) == 0 && !StickyBoardBlock.isCoated(level.getBlockState(base)), "Spent coating stops adhesion while retaining base");
            require(StickyBoardBlock.consumeCoating(level, base, -1) == 0, "Negative consumption cannot create free glue");
            passed.add("board: full/creative refill, charge consumption, real loot and re-placement preserve coating without duplication");

            level.setBlock(base.east().below(), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(base.east(), StickyBoardBlock.coatedState(7), 3);
            level.setBlock(base.south(), ModBlocks.byId("glue").defaultBlockState(), 3);
            require(level.getBlockState(base).is(board) && level.getBlockState(base.east()).is(board), "Adjacent glue and board do not invalidate supported boards");
            require(!board.defaultBlockState().canSurvive(level, base.east(2)), "Floating board placement is rejected");
            level.setBlock(base.below(), Blocks.AIR.defaultBlockState(), 3);
            require(level.getBlockState(base).isAir(), "Support removal breaks board through neighbor updates");
            require(level.getBlockState(base.east()).is(board), "Removing one support leaves neighboring board intact");
            passed.add("board: adjacent boards/glue retain support, floating placement rejected and removed support breaks only affected board");
            var input = new TransientCraftingContainer(new AbstractContainerMenu(null, 0) {
                @Override public ItemStack quickMoveStack(Player p, int index) { return ItemStack.EMPTY; }
                @Override public boolean stillValid(Player p) { return false; }
            }, 3, 2, NonNullList.of(ItemStack.EMPTY,
                    new ItemStack(Items.PAPER), new ItemStack(Items.PAPER), new ItemStack(Items.PAPER),
                    new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.BIRCH_PLANKS), new ItemStack(Items.SPRUCE_PLANKS)));
            var recipe = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, level)
                    .orElseThrow(() -> new IllegalStateException("Empty board recipe accepts mixed planks"));
            var result = recipe.assemble(input, level.registryAccess());
            require(result.is(ModItems.byId("sticky_board")) && result.getCount() == 3, "Three paper and tagged planks produce three empty boards");
            require(StickyBoardItem.charge(result) == 0, "Recipe boards start empty");
            passed.add("board: actual tagged mixed-wood recipe produces three empty bases");

            var scraperInput = new TransientCraftingContainer(new AbstractContainerMenu(null, 0) {
                @Override public ItemStack quickMoveStack(Player p, int index) { return ItemStack.EMPTY; }
                @Override public boolean stillValid(Player p) { return false; }
            }, 3, 3, NonNullList.of(ItemStack.EMPTY,
                    ItemStack.EMPTY, new ItemStack(Items.IRON_INGOT), ItemStack.EMPTY,
                    new ItemStack(Items.IRON_INGOT), new ItemStack(Items.STICK), new ItemStack(Items.IRON_INGOT),
                    ItemStack.EMPTY, new ItemStack(Items.STICK), ItemStack.EMPTY));
            var scraperRecipe = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, scraperInput, level)
                    .orElseThrow(() -> new IllegalStateException("Glue scraper recipe must resolve"));
            var scraperStack = scraperRecipe.assemble(scraperInput, level.registryAccess());
            require(scraperStack.is(ModItems.byId("glue_scraper")) && scraperStack.getCount() == 1, "Glue scraper recipe produces one scraper");

            level.setBlock(base.below(), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(base, StickyBoardBlock.coatedState(7), 3);
            player.getAbilities().instabuild = false;
            player.setPos(base.getX() + 2.5, base.getY(), base.getZ() + 0.5);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            require(!com.mfqm.morefunquicksandmod.item.ItemGameplayHooks.canBreakStickyBoardOrFloor(player, level, base, level.getBlockState(base)),
                    "Untrapped survival player cannot break coated board bare-handed");
            player.setItemInHand(InteractionHand.MAIN_HAND, scraperStack.copy());
            require(com.mfqm.morefunquicksandmod.item.ItemGameplayHooks.canBreakStickyBoardOrFloor(player, level, base, level.getBlockState(base)),
                    "Untrapped survival player can break coated board with glue scraper");

            player.setPos(base.getX() + 0.5, base.getY() + 0.0625, base.getZ() + 0.5);
            require(!com.mfqm.morefunquicksandmod.item.ItemGameplayHooks.canBreakStickyBoardOrFloor(player, level, base, level.getBlockState(base)),
                    "Trapped survival player cannot mine trapping board even with scraper");
            require(!com.mfqm.morefunquicksandmod.item.ItemGameplayHooks.canBreakStickyBoardOrFloor(player, level, base.below(), level.getBlockState(base.below())),
                    "Trapped survival player cannot mine supporting floor directly beneath trapping board");
            require(player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                    "Trapped scraper right-click chips coating");
            require(level.getBlockState(base).getValue(StickyBoardBlock.CHARGE) == 5,
                    "Trapped scraper right-click reduces charge by 2");
            player.getCooldowns().removeCooldown(ModItems.byId("glue_scraper"));
            player.setPos(base.getX() + 2.5, base.getY(), base.getZ() + 0.5);
            require(player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                    "Untrapped scraper right-click cleans remaining coating");
            require(level.getBlockState(base).getValue(StickyBoardBlock.CHARGE) == 0,
                    "Untrapped scraper right-click clears board coating to empty");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            require(com.mfqm.morefunquicksandmod.item.ItemGameplayHooks.canBreakStickyBoardOrFloor(player, level, base, level.getBlockState(base)),
                    "Depleted empty board can be broken without scraper");
            passed.add("board: glue scraper crafting, coated-board tool gate, trapped board/floor break protection and scraping");

            var dyedCoated = StickyBoardBlock.coatedStack(5, net.minecraft.world.item.DyeColor.RED);
            var concealInput = new TransientCraftingContainer(new AbstractContainerMenu(null, 0) {
                @Override public ItemStack quickMoveStack(Player p, int index) { return ItemStack.EMPTY; }
                @Override public boolean stillValid(Player p) { return false; }
            }, 2, 1, NonNullList.of(ItemStack.EMPTY, dyedCoated, new ItemStack(Items.GLASS_PANE)));
            var concealRecipe = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, concealInput, level)
                    .orElseThrow(() -> new IllegalStateException("Concealed sticky board recipe must match coated board + glass pane"));
            var concealedStack = concealRecipe.assemble(concealInput, level.registryAccess());
            require(concealedStack.is(ModItems.byId("sticky_board"))
                    && com.mfqm.morefunquicksandmod.item.StickyBoardItem.concealed(concealedStack)
                    && com.mfqm.morefunquicksandmod.item.StickyBoardItem.charge(concealedStack) == 5
                    && com.mfqm.morefunquicksandmod.item.StickyBoardItem.color(concealedStack) == net.minecraft.world.item.DyeColor.RED,
                    "Concealed sticky board recipe preserves charge and dye color");
            var emptyConcealInput = new TransientCraftingContainer(new AbstractContainerMenu(null, 0) {
                @Override public ItemStack quickMoveStack(Player p, int index) { return ItemStack.EMPTY; }
                @Override public boolean stillValid(Player p) { return false; }
            }, 2, 1, NonNullList.of(ItemStack.EMPTY, StickyBoardBlock.coatedStack(0), new ItemStack(Items.GLASS_PANE)));
            require(level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, emptyConcealInput, level).isEmpty(),
                    "Empty sticky board cannot be crafted into concealed board");

            level.setBlock(base.below(), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(base.east().below(), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(base.east(), StickyBoardBlock.coatedState(7), 3);
            level.setBlock(base, StickyBoardBlock.concealedState(5, net.minecraft.world.item.DyeColor.RED), 3);
            var hiddenState = level.getBlockState(base);
            require(StickyBoardBlock.isConcealed(hiddenState)
                    && hiddenState.getRenderShape() == net.minecraft.world.level.block.RenderShape.INVISIBLE,
                    "Concealed board renders invisibly");
            player.getAbilities().instabuild = false;
            require(hiddenState.getShape(level, base, CollisionContext.of(player)).isEmpty(),
                    "Survival player sees no outline box on concealed board");
            require(hiddenState.getCollisionShape(level, base, CollisionContext.of(player)).max(Direction.Axis.Y) == 1.0 / 16,
                    "Concealed board retains exact 1/16 collision shape");
            player.getAbilities().instabuild = true;
            require(!hiddenState.getShape(level, base, CollisionContext.of(player)).isEmpty(),
                    "Creative player retains selectable outline on concealed board");
            player.getAbilities().instabuild = false;
            require(!level.getBlockState(base.east()).getValue(StickyBoardBlock.WEST),
                    "Adjacent visible board does not merge borders with concealed board");
            player.setPos(base.getX() + 0.5, base.getY() + 0.35, base.getZ() + 0.5);
            hiddenState.entityInside(level, base, player);
            require(StickyBoardBlock.isConcealed(level.getBlockState(base)),
                    "Jumping over concealed board in midair does not prematurely reveal it");
            player.setPos(base.getX() + 0.5, base.getY() + 0.0625, base.getZ() + 0.5);
            hiddenState.entityInside(level, base, player);
            var revealedState = level.getBlockState(base);
            require(!StickyBoardBlock.isConcealed(revealedState)
                    && revealedState.getRenderShape() == net.minecraft.world.level.block.RenderShape.MODEL
                    && revealedState.getValue(StickyBoardBlock.EAST)
                    && level.getBlockState(base.east()).getValue(StickyBoardBlock.WEST),
                    "Revealed board renders visibly and seamlessly connects to adjacent visible board");
            passed.add("board: concealed sticky board crafting, invisible outline/render, creative visibility, border isolation and step reveal");
        } finally {
            for (var entity : level.getEntities(player, new net.minecraft.world.phys.AABB(Vec3.atLowerCornerOf(base.offset(-2, -2, -2)), Vec3.atLowerCornerOf(base.offset(5, 4, 4)))))
                if (entity instanceof net.minecraft.world.entity.item.ItemEntity item && item.getItem().is(ModItems.byId("sticky_board"))) entity.discard();
            saved.forEach((pos, state) -> level.setBlock(pos, state, 2));
            player.discard();
        }
        return List.copyOf(passed);
    }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
    private StickyBoardPortChecks() {}
}
