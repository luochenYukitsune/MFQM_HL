package com.mfqm.morefunquicksandmod.block;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mfqm.morefunquicksandmod.gameplay.AdhesionController;
import com.mfqm.morefunquicksandmod.gameplay.GlueColors;
import com.mfqm.morefunquicksandmod.registry.ModBlocks;
import com.mfqm.morefunquicksandmod.registry.ModItems;
import com.mfqm.morefunquicksandmod.registry.ModSounds;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.util.ForgeSoundType;

/** Reusable supported floor board; only the coating is consumed. */
public final class StickyBoardBlock extends Block {
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, 7);
    public static final EnumProperty<DyeColor> COLOR = EnumProperty.create("color", DyeColor.class);
    public static final BooleanProperty CONCEALED = BooleanProperty.create("concealed");
    public static final BooleanProperty NORTH=BlockStateProperties.NORTH,EAST=BlockStateProperties.EAST,
            SOUTH=BlockStateProperties.SOUTH,WEST=BlockStateProperties.WEST;
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1, 16);
    private static final SoundType COATED_SOUND_TYPE = new ForgeSoundType(
            1.0F, 1.0F,
            ModSounds.STICKY_BOARD_BREAK,
            ModSounds.STICKY_BOARD_STEP,
            ModSounds.STICKY_BOARD_PLACE,
            ModSounds.STICKY_BOARD_STEP,
            ModSounds.STICKY_BOARD_STEP);
    private static final long REVEAL_RETENTION_TICKS = 40L;
    private static final int MAX_RECENT_REVEALS = 64;
    private record RevealKey(ResourceKey<Level> dimension, long pos) {}
    private static final ConcurrentHashMap<RevealKey, Long> RECENT_REVEALS = new ConcurrentHashMap<>();
    /** Client-only hook registered during client setup to display subtle creative/spectator hints. */
    public static volatile BiConsumer<Level, BlockPos> clientConcealedHint;

    public StickyBoardBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(CHARGE, 0).setValue(COLOR, DyeColor.WHITE)
                .setValue(CONCEALED, false)
                .setValue(NORTH,false).setValue(EAST,false).setValue(SOUTH,false).setValue(WEST,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(CHARGE,COLOR,CONCEALED,NORTH,EAST,SOUTH,WEST); }
    private static BooleanProperty connection(Direction direction) {
        return switch(direction) {
            case NORTH -> NORTH;case EAST -> EAST;case SOUTH -> SOUTH;case WEST -> WEST;
            default -> throw new IllegalArgumentException("Board connections must be horizontal");
        };
    }
    private boolean connectsTo(BlockState neighbor) {
        return neighbor.is(this) && !neighbor.getValue(CONCEALED);
    }
    private BlockState connected(BlockState state,BlockGetter level,BlockPos pos) {
        if (state.getValue(CONCEALED)) {
            return state.setValue(NORTH,false).setValue(EAST,false).setValue(SOUTH,false).setValue(WEST,false);
        }
        for(var direction:Direction.Plane.HORIZONTAL) {
            var neighbor=pos.relative(direction);
            if(level instanceof LevelReader reader && !reader.hasChunkAt(neighbor))continue;
            state=state.setValue(connection(direction),connectsTo(level.getBlockState(neighbor)));
        }
        return state;
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return connected(defaultBlockState(),context.getLevel(),context.getClickedPos());
    }
    @Override public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor,
            LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (!direction.getAxis().isHorizontal()) {
            return super.updateShape(state,direction,neighbor,level,pos,neighborPos);
        }
        if (state.getValue(CONCEALED)) {
            return state.setValue(connection(direction),false);
        }
        return state.setValue(connection(direction),connectsTo(neighbor));
    }
    public void refreshConnections(Level level,BlockPos pos) {
        if(!(level instanceof ServerLevel))return;
        var current=level.getBlockState(pos);if(!current.is(this))return;
        var updated=connected(current,level,pos);if(updated!=current)level.setBlock(pos,updated,Block.UPDATE_ALL);
    }
    @Override public void onPlace(BlockState state,Level level,BlockPos pos,BlockState previous,boolean moved) {
        refreshConnections(level,pos);
        if (level instanceof ServerLevel) {
            for (var dir : Direction.Plane.HORIZONTAL) refreshConnections(level, pos.relative(dir));
        }
    }
    @Override public BlockState rotate(BlockState state,Rotation rotation) {
        var result=state;
        for(var direction:Direction.Plane.HORIZONTAL)
            result=result.setValue(connection(rotation.rotate(direction)),state.getValue(connection(direction)));
        return result;
    }
    @Override public BlockState mirror(BlockState state,Mirror mirror) {
        return switch(mirror) {
            case LEFT_RIGHT -> state.setValue(NORTH,state.getValue(SOUTH)).setValue(SOUTH,state.getValue(NORTH));
            case FRONT_BACK -> state.setValue(EAST,state.getValue(WEST)).setValue(WEST,state.getValue(EAST));
            default -> state;
        };
    }
    @Override public RenderShape getRenderShape(BlockState state) {
        return state.getValue(CONCEALED) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }
    @Override
    @SuppressWarnings("deprecation")
    public SoundType getSoundType(BlockState state) {
        return state.getValue(CHARGE) > 0 && !state.getValue(CONCEALED) ? COATED_SOUND_TYPE : SoundType.WOOD;
    }
    @Override
    public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        return getSoundType(state);
    }
    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(CONCEALED) && level.isClientSide()) {
            var hint = clientConcealedHint;
            if (hint != null) hint.accept(level, pos);
        }
    }
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (state.getValue(CONCEALED)) {
            if (context instanceof EntityCollisionContext entityCtx
                    && entityCtx.getEntity() instanceof Player player
                    && (player.isCreative() || player.isSpectator() || player.getAbilities().instabuild)) {
                return SHAPE;
            }
            return Shapes.empty();
        }
        return SHAPE;
    }
    @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
    @Override public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        super.stepOn(level, pos, state, entity);
        if (level instanceof ServerLevel server && state.getValue(CONCEALED)
                && entity instanceof LivingEntity living && AdhesionController.boardTarget(living)) {
            reveal(server, pos);
        }
    }
    @Override public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level instanceof ServerLevel server && state.getValue(CONCEALED)
                && entity instanceof LivingEntity living && AdhesionController.boardTarget(living)
                && touchesSurface(pos, living)) {
            reveal(server, pos);
        }
    }
    /** True when the entity's bounding box physically touches this board's 1/16-block surface rather than jumping over it. */
    public static boolean touchesSurface(BlockPos pos, LivingEntity entity) {
        var box = entity.getBoundingBox();
        double surfaceTop = pos.getY() + (1.0 / 16.0);
        return box.minY <= surfaceTop + 0.02
                && box.maxY > pos.getY()
                && box.maxX > pos.getX() && box.minX < pos.getX() + 1.0
                && box.maxZ > pos.getZ() && box.minZ < pos.getZ() + 1.0;
    }
    @Override public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }
    @Override public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos fromPos, boolean moved) {
        if (level instanceof ServerLevel) {
            var current=level.getBlockState(pos);if(!current.is(this))return;
            if(!current.canSurvive(level,pos))level.destroyBlock(pos,true);
            else refreshConnections(level,pos);
        }
    }
    @Override public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        return state.getValue(CONCEALED)
                ? concealedStack(state.getValue(CHARGE), state.getValue(COLOR))
                : coatedStack(state.getValue(CHARGE), state.getValue(COLOR));
    }
    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.is(ModItems.byId("glue_bucket"))) {
            DyeColor bucketColor = GlueColors.bucketColor(stack);
            // Consume the interaction on a full matching board so the bucket cannot spill beside it.
            if (state.getValue(CHARGE) == 7 && state.getValue(COLOR) == bucketColor) return InteractionResult.SUCCESS;
            if (!player.mayBuild() || !level.mayInteract(player, pos)
                    || !player.mayUseItemAt(pos, hit.getDirection(), stack)) return InteractionResult.FAIL;
            if (level instanceof ServerLevel server && server.setBlock(pos, state.setValue(CHARGE, 7).setValue(COLOR, bucketColor), 3)) {
                server.playSound(null, pos, ModSounds.STICKY_BOARD_COAT.get(), SoundSource.BLOCKS,
                        0.85F, 0.96F + server.random.nextFloat() * 0.08F);
                if (!player.getAbilities().instabuild)
                    player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(Items.BUCKET), false));
            }
            return InteractionResult.SUCCESS;
        }
        if (stack.getItem() instanceof DyeItem dye) {
            if (state.getValue(CHARGE) <= 0) return InteractionResult.PASS;
            DyeColor targetColor = dye.getDyeColor();
            if (state.getValue(COLOR) == targetColor) return InteractionResult.SUCCESS;
            if (!player.mayBuild() || !level.mayInteract(player, pos)
                    || !player.mayUseItemAt(pos, hit.getDirection(), stack)) return InteractionResult.FAIL;
            if (level instanceof ServerLevel server && server.setBlock(pos, state.setValue(COLOR, targetColor), 3)) {
                server.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0f, 1.0f);
                if (!player.getAbilities().instabuild) stack.shrink(1);
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }
    public static boolean isCoated(BlockState state) {
        return state.getBlock() instanceof StickyBoardBlock && state.getValue(CHARGE) > 0;
    }
    public static boolean isConcealed(BlockState state) {
        return state.getBlock() instanceof StickyBoardBlock && state.getValue(CONCEALED);
    }
    /** Reveals a concealed sticky board when stepped on, updating neighbor connections and playing feedback. */
    public static boolean reveal(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return false;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof StickyBoardBlock board) || !state.getValue(CONCEALED)) return false;
        BlockState revealed = board.connected(state.setValue(CONCEALED, false), level, pos);
        if (!level.setBlock(pos, revealed, Block.UPDATE_ALL)) return false;
        recordReveal(level, pos);
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            board.refreshConnections(level, pos.relative(dir));
        }
        level.playSound(null, pos, ModSounds.STICKY_BOARD_REVEAL.get(), SoundSource.BLOCKS,
                0.75F, 0.96F + level.random.nextFloat() * 0.08F);
        level.sendParticles(ParticleTypes.ITEM_SNOWBALL,
                pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5,
                6, 0.25, 0.04, 0.25, 0.02);
        return true;
    }
    private static void recordReveal(ServerLevel level, BlockPos pos) {
        long gameTime = level.getGameTime();
        ResourceKey<Level> dimension = level.dimension();
        RevealKey key = new RevealKey(dimension, pos.asLong());
        RECENT_REVEALS.put(key, gameTime);
        if (RECENT_REVEALS.size() > MAX_RECENT_REVEALS) {
            RECENT_REVEALS.entrySet().removeIf(entry -> {
                if (!entry.getKey().dimension().equals(dimension)) return false;
                long age = gameTime - entry.getValue();
                return age < 0L || age > REVEAL_RETENTION_TICKS;
            });
            if (RECENT_REVEALS.size() > MAX_RECENT_REVEALS * 2) {
                RECENT_REVEALS.clear();
                RECENT_REVEALS.put(key, gameTime);
            }
        }
    }
    /** True when the board at {@code pos} was revealed within the last {@code maxAgeTicks} game ticks. */
    public static boolean wasRevealedRecently(ServerLevel level, BlockPos pos, long maxAgeTicks) {
        if (level == null || pos == null || maxAgeTicks < 0L) return false;
        RevealKey key = new RevealKey(level.dimension(), pos.asLong());
        Long tick = RECENT_REVEALS.get(key);
        if (tick == null) return false;
        long age = level.getGameTime() - tick;
        if (age < 0L || age > REVEAL_RETENTION_TICKS) {
            RECENT_REVEALS.remove(key, tick);
        }
        return age >= 0L && age <= maxAgeTicks;
    }
    public static BlockState coatedState(int charge) {
        return coatedState(charge, DyeColor.WHITE);
    }
    public static BlockState coatedState(int charge, DyeColor color) {
        int clamped = CompatMath.clamp(charge, 0, 7);
        DyeColor effective = clamped <= 0 || color == null ? DyeColor.WHITE : color;
        return ModBlocks.byId("sticky_board").defaultBlockState().setValue(CHARGE, clamped).setValue(COLOR, effective).setValue(CONCEALED, false);
    }
    public static BlockState concealedState(int charge) {
        return concealedState(charge, DyeColor.WHITE);
    }
    public static BlockState concealedState(int charge, DyeColor color) {
        int clamped = CompatMath.clamp(charge, 0, 7);
        if (clamped <= 0) return coatedState(0, DyeColor.WHITE);
        DyeColor effective = color == null ? DyeColor.WHITE : color;
        return ModBlocks.byId("sticky_board").defaultBlockState().setValue(CHARGE, clamped).setValue(COLOR, effective).setValue(CONCEALED, true);
    }
    public static ItemStack coatedStack(int charge) {
        return coatedStack(charge, DyeColor.WHITE);
    }
    public static ItemStack coatedStack(int charge, DyeColor color) {
        return stackWithState(charge, color, false);
    }
    public static ItemStack concealedStack(int charge) {
        return concealedStack(charge, DyeColor.WHITE);
    }
    public static ItemStack concealedStack(int charge, DyeColor color) {
        return stackWithState(charge, color, true);
    }
    private static ItemStack stackWithState(int charge, DyeColor color, boolean concealed) {
        int clamped = CompatMath.clamp(charge, 0, 7);
        DyeColor effective = clamped <= 0 || color == null ? DyeColor.WHITE : color;
        boolean effectiveConcealed = concealed && clamped > 0;
        ItemStack stack = new ItemStack(ModItems.byId("sticky_board"));
        if (clamped > 0 || effective != DyeColor.WHITE || effectiveConcealed) {
            CompoundTag stateTag = stack.getOrCreateTagElement(BlockItem.BLOCK_STATE_TAG);
            stateTag.putString(CHARGE.getName(), CHARGE.getName(clamped));
            if (effective != DyeColor.WHITE) stateTag.putString(COLOR.getName(), COLOR.getName(effective));
            if (effectiveConcealed) stateTag.putString(CONCEALED.getName(), CONCEALED.getName(true));
        }
        return stack;
    }
    /** Returns remaining charge; nonpositive requests cannot refill, and unloaded positions are untouched. */
    public static int consumeCoating(ServerLevel level, BlockPos pos, int amount) {
        if (!level.hasChunkAt(pos)) return 0;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof StickyBoardBlock board)) return 0;
        int current = state.getValue(CHARGE);
        int remaining = Math.max(0, current - Math.max(0, amount));
        if (remaining != current) {
            BlockState next = state.setValue(CHARGE, remaining);
            boolean unhidden = false;
            if (remaining == 0) {
                next = next.setValue(COLOR, DyeColor.WHITE);
                if (next.getValue(CONCEALED)) {
                    next = board.connected(next.setValue(CONCEALED, false), level, pos);
                    unhidden = true;
                }
            }
            if (!level.setBlock(pos, next, 3)) return current;
            if (unhidden) {
                for (Direction dir : Direction.Plane.HORIZONTAL) board.refreshConnections(level, pos.relative(dir));
            }
        }
        return remaining;
    }
}
