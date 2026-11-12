package com.cmhh.haloomnimotive.block;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.entity.GasStationBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import net.neoforged.neoforge.fluids.FluidStack;

import javax.annotation.Nullable;

// The studio's fuel/charge point: a THREE-block-tall column that holds EITHER one liquid fuel (diesel or
// gasoline, 16 buckets) OR electricity (1600 FE) - never two of them, and never two different fuels.
//
//   - FACING is where the nozzle side looks; the BACK (the opposite face) is what attaches to a `studio_base`,
//     the same rule the studio console follows (see findFloorSeed).
//   - The three segments are tied together: placing one places all three, breaking any removes all three, and
//     only the bottom segment carries the block entity (the storage + capabilities).
//   - Contents are NOT kept when the block is broken.
//
// The storage itself lives in GasStationBlockEntity; the studio console lists every station linked to its floor
// as its own "加油站N" page.
public class GasStationBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    // 0 = bottom (holds the block entity), 1 = middle, 2 = top.
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 2);
    public static final int HEIGHT = 3;
    private static final VoxelShape SHAPE = Block.box(0.0, 0.0, 0.0, 16.0, 16.0, 16.0);

    public GasStationBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(PART, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }

    @Override
    protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(GasStationBlock::new);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        // Drawn by GasStationRenderer (GeckoLib geo model) from the bottom segment only.
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos,
            CollisionContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        Level level = context.getLevel();
        if (pos.getY() + HEIGHT - 1 >= level.getMaxBuildHeight()) {
            return null;
        }
        for (int i = 1; i < HEIGHT; i++) {
            if (!level.getBlockState(pos.above(i)).canBeReplaced()) {
                return null; // needs three free blocks
            }
        }
        return this.defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(PART, 0);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
            ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && state.getValue(PART) == 0) {
            for (int i = 1; i < HEIGHT; i++) {
                level.setBlock(pos.above(i), state.setValue(PART, i), Block.UPDATE_ALL);
            }
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide) {
            // Breaking any segment takes the whole column with it (and its contents are not kept).
            BlockPos bottom = pos.below(state.getValue(PART));
            for (int i = 0; i < HEIGHT; i++) {
                BlockPos cell = bottom.above(i);
                if (level.getBlockState(cell).is(this)) {
                    level.setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    // A neighbour disappearing under/above a segment breaks the whole column.
    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbourState,
            LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        int part = state.getValue(PART);
        if (direction.getAxis() == Direction.Axis.Y) {
            if (part > 0 && direction == Direction.DOWN && !neighbourState.is(this)) {
                return Blocks.AIR.defaultBlockState();
            }
            if (part < HEIGHT - 1 && direction == Direction.UP && !neighbourState.is(this)) {
                return Blocks.AIR.defaultBlockState();
            }
        }
        return super.updateShape(state, direction, neighbourState, level, pos, neighbourPos);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        int part = state.getValue(PART);
        if (part == 0) {
            return true;
        }
        BlockPos below = pos.below();
        BlockState belowState = level.getBlockState(below);
        return belowState.is(this) && belowState.getValue(PART) == part - 1;
    }

    // The floor this station belongs to: the block against its BACK face, the only face that connects (same
    // rule as the studio console).
    @Nullable
    public static BlockPos findFloorSeed(net.minecraft.world.level.BlockGetter level, BlockPos pos, Direction facing) {
        BlockPos back = pos.relative(facing.getOpposite());
        return level.getBlockState(back).getBlock() instanceof StudioBaseBlock ? back : null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        // No GUI of its own: the station is read from the studio console. Right-clicking with a bucket / a
        // fluid tank / a battery goes through the capabilities instead (see useItemOn / the capability
        // providers).
        return InteractionResult.PASS;
    }

    // Bucket in hand: PLAIN right-click pours the fuel in, SHIFT right-click fills a bucket from the station.
    // Anything else (a fluid tank, a cable, a battery item) is left to the capability system.
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
            BlockPos pos, Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        GasStationBlockEntity station = entityAt(level, pos);
        if (station == null) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        // Which liquid is in the held bucket (if any), or nothing.
        net.minecraft.world.level.material.Fluid held = stack.is(HaloOmniMotive.DIESEL_BUCKET.get())
                ? HaloOmniMotive.DIESEL.get()
                : stack.is(HaloOmniMotive.GASOLINE_BUCKET.get()) ? HaloOmniMotive.GASOLINE.get() : null;
        boolean emptyBucket = stack.is(net.minecraft.world.item.Items.BUCKET);

        if (level.isClientSide) {
            // Claim the interaction so the bucket item does not place a fluid block.
            return (held != null || emptyBucket)
                    ? net.minecraft.world.ItemInteractionResult.SUCCESS
                    : net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (held != null && !player.isShiftKeyDown()) {
            // Pour the bucket in. The station refuses a second kind of fuel here (fill returns 0).
            int filled = station.fill(new FluidStack(held, BUCKET_AMOUNT),
                    net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            if (filled <= 0) {
                return net.minecraft.world.ItemInteractionResult.CONSUME; // full, or the wrong fuel kind
            }
            replaceHeld(player, hand, stack, new ItemStack(net.minecraft.world.item.Items.BUCKET));
            return net.minecraft.world.ItemInteractionResult.CONSUME;
        }
        if (emptyBucket) {
            // Fill the empty bucket from the station (Shift-click is the documented gesture; a plain click on an
            // empty bucket does the same thing, since there is nothing else an empty bucket could do here).
            FluidStack drained = station.drain(BUCKET_AMOUNT,
                    net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            if (drained.isEmpty()) {
                return net.minecraft.world.ItemInteractionResult.CONSUME; // nothing to take
            }
            ItemStack filled = new ItemStack(drained.getFluid().isSame(HaloOmniMotive.DIESEL.get())
                    ? HaloOmniMotive.DIESEL_BUCKET.get()
                    : HaloOmniMotive.GASOLINE_BUCKET.get());
            replaceHeld(player, hand, stack, filled);
            return net.minecraft.world.ItemInteractionResult.CONSUME;
        }
        return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    private static final int BUCKET_AMOUNT = 1_000; // mB in one bucket

    // Swap one of the held item for `result` (survival consumes the held one; creative does not).
    private static void replaceHeld(Player player, net.minecraft.world.InteractionHand hand, ItemStack held,
            ItemStack result) {
        if (!player.getAbilities().instabuild) {
            held.shrink(1);
        }
        if (held.isEmpty()) {
            player.setItemInHand(hand, result);
        } else if (!player.getInventory().add(result)) {
            player.drop(result, false);
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == 0 ? new GasStationBlockEntity(pos, state) : null;
    }

    // Server ticker on the BOTTOM segment (the one that owns the block entity): the station refuels vehicles
    // parked on the studio floor it is bolted to even while nobody has any GUI open (see
    // GasStationBlockEntity.serverTick).
    @Nullable
    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        if (level.isClientSide || state.getValue(PART) != 0) {
            return null;
        }
        return type == HaloOmniMotive.GAS_STATION_BE.get()
                ? (lvl, pos, st, be) -> ((GasStationBlockEntity) be).serverTick()
                : null;
    }

    // Convenience for the console: the storage of the bottom segment, or null.
    @Nullable
    public static GasStationBlockEntity entityAt(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(HaloOmniMotive.GAS_STATION_BLOCK.get())) {
            return null;
        }
        BlockPos bottom = pos.below(state.getValue(PART));
        return level.getBlockEntity(bottom) instanceof GasStationBlockEntity station ? station : null;
    }
}
