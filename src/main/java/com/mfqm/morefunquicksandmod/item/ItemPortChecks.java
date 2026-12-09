package com.mfqm.morefunquicksandmod.item;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.registry.ModBlocks;
import com.mfqm.morefunquicksandmod.registry.ModEntities;
import com.mfqm.morefunquicksandmod.registry.ModItems;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.registries.ForgeRegistries;

/** Server integration assertions. Invoked only by the explicitly enabled development validation runner. */
public final class ItemPortChecks {
    private static final UUID PROFILE = UUID.fromString("9038041a-76c6-4fdd-b605-5a7b403db8ed");

    public static List<String> verify(ServerLevel level, BlockPos base) {
        List<String> passed = new ArrayList<>();
        Map<BlockPos, BlockState> saved = new LinkedHashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-1, 0, -1), base.offset(1, 4, 5))) {
            BlockPos copy = pos.immutable();
            require(level.getBlockEntity(copy) == null, "Item test volume must not contain block entities");
            saved.put(copy, level.getBlockState(copy));
        }
        FakePlayer player = new FakePlayer(level, new GameProfile(PROFILE, "[MFQM Checks]"));
        player.setPos(base.getX() + .5, base.getY() + 1, base.getZ() + .5);
        player.setYRot(0); player.setXRot(20);
        try {
            for (BlockPos pos : saved.keySet()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(base, Blocks.STONE.defaultBlockState(), 2);
            verifyDrinks(level, player, passed);
            verifyGear(passed);
            verifyGlueRegistration(passed);
            verifyGlueRecipe(level, passed);
            verifyGlueBucket(level, player, base.offset(0, 1, 3), passed);
            verifyGun(level, player, base.offset(0, 1, 3), passed);
            verifyBuckets(level, player, base.offset(0, 1, 3), passed);
            verifyFertilizer(level, player, base.offset(1, 1, 2), passed);
        } finally {
            for (var entity : level.getEntities(player, player.getBoundingBox().inflate(16))) {
                if (entity instanceof Projectile projectile && projectile.getOwner() == player) entity.discard();
            }
            saved.forEach((pos, state) -> level.setBlock(pos, state, 2));
            player.discard();
        }
        return List.copyOf(passed);
    }

    private static void verifyDrinks(ServerLevel level, FakePlayer player, List<String> passed) {
        ItemStack mire = new ItemStack(ModItems.byId("bottle_of_mire"));
        ItemStack result = mire.finishUsingItem(level, player);
        require(result.is(Items.GLASS_BOTTLE), "Mire drink must return its bottle");
        require(player.getEffect(MobEffects.POISON) != null && player.getEffect(MobEffects.POISON).getAmplifier() == 2, "Mire drink must apply Poison III");
        require(player.getEffect(MobEffects.HUNGER) != null && player.getEffect(MobEffects.HUNGER).getDuration() == 1200, "Mire hunger must last 1200 ticks");
        player.removeAllEffects();
        result = new ItemStack(ModItems.byId("sinking_potion")).finishUsingItem(level, player);
        require(result.is(Items.GLASS_BOTTLE), "Sinking drink must return its bottle");
        require(player.getEffect(MobEffects.WITHER) != null && player.getEffect(MobEffects.WITHER).getAmplifier() == 2, "Sinking drink must apply Wither III");
        require(player.getEffect(MobEffects.HUNGER) != null && player.getEffect(MobEffects.HUNGER).getDuration() == 2400, "Sinking hunger must last 2400 ticks");
        player.removeAllEffects();
        player.getFoodData().setFoodLevel(10);
        result = new ItemStack(ModItems.byId("hot_chocolate")).finishUsingItem(level, player);
        require(result.is(Items.GLASS_BOTTLE) && player.getFoodData().getFoodLevel() == 18, "Hot chocolate restores 8 food and returns a bottle");
        require(player.hasEffect(MobEffects.REGENERATION), "Hot chocolate restores regeneration");
        require(new ItemStack(ModItems.byId("chocolate_donut")).getFoodProperties(player).getNutrition() == 8, "Original chocolate donut nutrition is 8");
        require(new ItemStack(ModItems.byId("cranberry")).getUseDuration() == 8, "Cranberries take 8 ticks to eat");
        passed.add("items: three drinks, original effect durations, bottle returns, food values");
    }

    private static void verifyGlueRegistration(List<String> passed) {
        var source = ForgeRegistries.FLUIDS.getValue(MFQM.id("glue"));
        var flowing = ForgeRegistries.FLUIDS.getValue(MFQM.id("flowing_glue"));
        require(source != null && source != net.minecraft.world.level.material.Fluids.EMPTY, "Glue source fluid must be registered");
        require(flowing != null && flowing != net.minecraft.world.level.material.Fluids.EMPTY && source != flowing,
                "Glue flowing fluid must have a distinct registered identity");
        var block = ForgeRegistries.BLOCKS.getValue(MFQM.id("glue"));
        require(block instanceof LiquidBlock && block.defaultBlockState().getFluidState().getType() == source,
                "Glue liquid block must contain its source fluid");
        var bucket = ForgeRegistries.ITEMS.getValue(MFQM.id("glue_bucket"));
        require(bucket instanceof LegacyBucketItem && source.getBucket() == bucket, "Glue source must expose its usable bucket");
        passed.add("glue: distinct source/flowing registrations, source liquid block and usable bucket");
    }

    private static void verifyGlueRecipe(ServerLevel level, List<String> passed) {
        var input = new TransientCraftingContainer(new AbstractContainerMenu(null, 0) {
            @Override public ItemStack quickMoveStack(Player p, int index) { return ItemStack.EMPTY; }
            @Override public boolean stillValid(Player p) { return false; }
        }, 2, 2, NonNullList.of(ItemStack.EMPTY,
                new ItemStack(Items.SLIME_BALL), new ItemStack(Items.WATER_BUCKET),
                ItemStack.EMPTY, new ItemStack(Items.BONE_MEAL)));
        var recipe = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, level)
                .orElseThrow(() -> new IllegalStateException("Glue recipe must match slime, bone meal and water bucket"));
        ItemStack result = recipe.assemble(input, level.registryAccess());
        require(result.is(ModItems.byId("glue_bucket")) && result.getCount() == 1, "Glue recipe produces exactly one glue bucket");
        require(recipe.getRemainingItems(input).stream().allMatch(ItemStack::isEmpty),
                "Water bucket container transfers into glue output; cannot duplicate an empty bucket");
        require(result.getCraftingRemainingItem().is(Items.BUCKET), "Using glue as a crafting ingredient returns its empty bucket");
        var wrong = new TransientCraftingContainer(new AbstractContainerMenu(null, 0) {
            @Override public ItemStack quickMoveStack(Player p, int index) { return ItemStack.EMPTY; }
            @Override public boolean stillValid(Player p) { return false; }
        }, 2, 2, NonNullList.of(ItemStack.EMPTY,
                new ItemStack(Items.SLIME_BALL), new ItemStack(Items.BUCKET),
                ItemStack.EMPTY, new ItemStack(Items.BONE_MEAL)));
        require(!recipe.matches(wrong, level), "Glue recipe rejects empty buckets");
        passed.add("glue: actual shapeless crafting, exact ingredients, transferred container and later bucket remainder");
    }

    private static void verifyGlueBucket(ServerLevel level, FakePlayer player, BlockPos target, List<String> passed) {
        level.setBlock(target, Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(target.north(), Blocks.AIR.defaultBlockState(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.byId("glue_bucket")));
        require(player.getMainHandItem().getItem().use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "Glue bucket places a source");
        var placed = level.getBlockState(target.north());
        require(placed.is(ModBlocks.byId("glue")) && placed.getFluidState().isSource()
                && player.getMainHandItem().is(Items.BUCKET), "Glue placement consumes content and returns one empty bucket");
        var pickup = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, target.north(),
                new BlockHitResult(Vec3.atCenterOf(target.north()), Direction.UP, target.north(), false));
        MinecraftForge.EVENT_BUS.post(pickup);
        require(pickup.isCanceled() && level.getBlockState(target.north()).isAir()
                && player.getMainHandItem().is(ModItems.byId("glue_bucket")), "Glue source pickup restores a full bucket");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
        level.setBlock(target.north(), ModBlocks.byId("glue").defaultBlockState().setValue(LiquidBlock.LEVEL, 1), 2);
        var flowing = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, target.north(),
                new BlockHitResult(Vec3.atCenterOf(target.north()), Direction.UP, target.north(), false));
        MinecraftForge.EVENT_BUS.post(flowing);
        require(!flowing.isCanceled() && player.getMainHandItem().is(Items.BUCKET)
                && level.getBlockState(target.north()).getValue(LiquidBlock.LEVEL) == 1, "Flowing glue cannot refill a bucket");
        FakePlayer denied = new FakePlayer(level, new GameProfile(PROFILE, "[MFQM Denied]")) {
            @Override public boolean mayUseItemAt(BlockPos pos, Direction direction, ItemStack stack) { return false; }
        };
        try {
            denied.setPos(player.getX(), player.getY(), player.getZ());
            denied.setYRot(player.getYRot()); denied.setXRot(player.getXRot());
            level.setBlock(target.north(), Blocks.AIR.defaultBlockState(), 2);
            denied.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.byId("glue_bucket")));
            require(!denied.getMainHandItem().getItem().use(level, denied, InteractionHand.MAIN_HAND).getResult().consumesAction()
                    && level.getBlockState(target.north()).isAir() && denied.getMainHandItem().is(ModItems.byId("glue_bucket")),
                    "Denied placement preserves world and glue bucket");
            level.setBlock(target.north(), ModBlocks.byId("glue").defaultBlockState(), 2);
            denied.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            var blocked = new PlayerInteractEvent.RightClickBlock(denied, InteractionHand.MAIN_HAND, target.north(),
                    new BlockHitResult(Vec3.atCenterOf(target.north()), Direction.UP, target.north(), false));
            MinecraftForge.EVENT_BUS.post(blocked);
            require(!blocked.isCanceled() && denied.getMainHandItem().is(Items.BUCKET)
                    && level.getBlockState(target.north()).is(ModBlocks.byId("glue")), "Denied collection preserves source and bucket");
        } finally { denied.discard(); }
        level.setBlock(target.north(), Blocks.AIR.defaultBlockState(), 2);
        passed.add("glue: source placement/pickup, flowing refusal and permission rejection preserve items and world");
    }

    private static void verifyGear(List<String> passed) {
        require(ModBlocks.byId("brown_clay").asItem() == ModItems.byId("brown_clay"), "Metadata items cannot overwrite the canonical block item");
        for (String id : new String[]{"vore_slime", "muddy_blob", "sand_blob", "tar_slime", "bee"}) {
            var item = ModItems.byId(id + "_spawn_egg");
            require(item instanceof ForgeSpawnEggItem egg && egg.getType(null) == ModEntities.byId(id), "Spawn egg must point at the intended entity: " + id);
        }
        Map<String, EquipmentSlot> slots = Map.of("gas_mask", EquipmentSlot.HEAD, "life_jacket", EquipmentSlot.CHEST,
                "wading_boots", EquipmentSlot.FEET, "tall_leather_boots", EquipmentSlot.FEET, "slimy_tall_leather_boots", EquipmentSlot.FEET);
        slots.forEach((id, slot) -> {
            var item = ModItems.byId(id);
            ItemStack stack = new ItemStack(item);
            require(item instanceof ArmorItem armor && armor.getEquipmentSlot() == slot && !armor.isDamageable(stack)
                    && armor.getArmorTexture(stack, null, slot, null) != null, "Equipment slot and original unprotective durability: " + id);
        });
        passed.add("items: five equippable armor assets and slots");
    }

    private static void verifyGun(ServerLevel level, FakePlayer player, BlockPos target, List<String> passed) {
        ItemStack gun = new ItemStack(ModItems.byId("liquid_gun"));
        player.setItemInHand(InteractionHand.MAIN_HAND, gun);
        require(LiquidGunItem.shots(gun) == 32, "New liquid guns carry 32 water shots");
        gun.getItem().releaseUsing(gun, level, player, 71980);
        require(LiquidGunItem.shots(gun) == 31, "One gun shot consumes one charge");
        gun.getOrCreateTag().putInt("mfqm_shots", 1);
        player.setShiftKeyDown(true);
        level.setBlock(target, Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1), 2);
        require(!gun.getItem().use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction(), "Flowing water cannot refill the gun");
        require(LiquidGunItem.shots(gun) == 1 && !level.getBlockState(target).isAir(), "Rejected collection preserves ammo and world");
        level.setBlock(target, Blocks.WATER.defaultBlockState(), 2);
        require(gun.getItem().use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction(), "Source water must refill the gun");
        require(LiquidGunItem.shots(gun) == 32 && level.getBlockState(target).isAir(), "Source collection resets 32 shots and consumes the source");
        player.setShiftKeyDown(false);
        passed.add("items: liquid gun fires, decrements ammo, rejects flowing fluid, samples and removes source");
    }

    private static void verifyBuckets(ServerLevel level, FakePlayer player, BlockPos target, List<String> passed) {
        for (String block : new String[]{"acid", "stable_liquid_mire", "brown_clay"}) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            BlockState state = ModBlocks.byId(block).defaultBlockState();
            if (block.equals("brown_clay")) state = state.setValue(LegacyBlockItem.VARIANT, 4);
            level.setBlock(target, state, 2);
            var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, target,
                    new BlockHitResult(Vec3.atCenterOf(target), Direction.NORTH, target, false));
            MinecraftForge.EVENT_BUS.post(event);
            String bucket = block.equals("acid") ? "acid_bucket" : block.equals("brown_clay") ? "mineral_clay_bucket" : "mire_bucket";
            require(event.isCanceled() && player.getMainHandItem().is(ModItems.byId(bucket)) && level.getBlockState(target).isAir(), "Special bucket pickup: " + block);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
        level.setBlock(target, ModBlocks.byId("acid").defaultBlockState().setValue(LiquidBlock.LEVEL, 1), 2);
        var flowing = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, target,
                new BlockHitResult(Vec3.atCenterOf(target), Direction.NORTH, target, false));
        MinecraftForge.EVENT_BUS.post(flowing);
        require(!flowing.isCanceled() && player.getMainHandItem().is(Items.BUCKET), "Bucket pickup rejects flowing acid");
        level.setBlock(target, Blocks.STONE.defaultBlockState(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.byId("mineral_clay_bucket")));
        require(player.getMainHandItem().getItem().use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction(), "Mineral clay bucket places its content");
        BlockState placed = level.getBlockState(target.north());
        require(placed.is(ModBlocks.byId("brown_clay")) && placed.getValue(LegacyBlockItem.VARIANT) == 4 && player.getMainHandItem().is(Items.BUCKET), "Mineral clay placement keeps variant and returns the empty bucket");
        passed.add("items: acid, stable mire, mineral clay collection; flowing source refusal; variant-preserving bucket placement");
    }

    private static void verifyFertilizer(ServerLevel level, FakePlayer player, BlockPos target, List<String> passed) {
        level.setBlock(target.below(), Blocks.FARMLAND.defaultBlockState(), 2);
        level.setBlock(target, Blocks.WHEAT.defaultBlockState(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.byId("fertilizer"), 2));
        UseOnContext use = new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false));
        require(player.getMainHandItem().getItem().useOn(use).consumesAction(), "Fertilizer accepts growing wheat");
        require(level.getBlockState(target).getValue(CropBlock.AGE) >= 4 && player.getMainHandItem().getCount() == 1, "One fertilizer runs two growth attempts and consumes one item");
        passed.add("items: fertilizer double growth with one-item consumption");
    }
    private static void require(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
    private ItemPortChecks() {}
}
