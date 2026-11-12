package com.cmhh.haloomnimotive.block;

import com.cmhh.haloomnimotive.block.entity.StudioCmdBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

import java.util.List;

// The studio console: a TWO-BLOCK-TALL, four-way-facing terminal that stands at the edge of a studio floor
// and reads the vehicle parked on it.
//
//   - FACING is the way the screen faces the player; the BACK (the opposite face) must be attached to a
//     `studio_base`, which is what ties the console to that studio (see canSurvive).
//   - The upper half is placed and removed with the lower one; only the lower half carries the block entity
//     and opens the GUI.
//   - The GUI itself is StudioCmdScreen: the lathe's layout with `cmd_text` instead of `lathe_text`.
public class StudioCmdBlock extends BaseEntityBlock {
    public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    private static final VoxelShape SHAPE = Block.box(0.0, 0.0, 0.0, 16.0, 16.0, 16.0);

    public StudioCmdBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(HALF, DoubleBlockHalf.LOWER));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF);
    }

    // BaseEntityBlock requires a codec. Nothing loads this block from JSON, so the simple one is enough.
    @Override
    protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(StudioCmdBlock::new);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        // Drawn by StudioCmdRenderer (GeckoLib geo model), so the baked cube model is never used.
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
        Direction facing = context.getHorizontalDirection().getOpposite();
        BlockPos pos = context.getClickedPos();
        Level level = context.getLevel();
        if (pos.getY() >= level.getMaxBuildHeight() - 1) {
            return null; // no room for the upper half
        }
        // Placement is never blocked: a console that does not touch a `studio_base` still places and simply
        // reports "not connected" in its GUI. (Requiring the floor here made the block impossible to put down
        // on any floor laid out differently from one exact orientation.)
        return this.defaultBlockState().setValue(FACING, facing);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
            ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && state.getValue(HALF) == DoubleBlockHalf.LOWER) {
            level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // Break the other half as well, whichever half was hit.
        if (!level.isClientSide) {
            DoubleBlockHalf half = state.getValue(HALF);
            BlockPos other = half == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
            BlockState otherState = level.getBlockState(other);
            if (otherState.is(this) && otherState.getValue(HALF) != half) {
                level.setBlock(other, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    // Either half disappearing (piston, break, explosion) takes the whole console with it.
    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbourState,
            net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        DoubleBlockHalf half = state.getValue(HALF);
        boolean otherHalf = direction.getAxis() == Axis.Y
                && (half == DoubleBlockHalf.LOWER ? direction == Direction.UP : direction == Direction.DOWN);
        if (otherHalf && !neighbourState.is(this)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighbourState, level, pos, neighbourPos);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (state.getValue(HALF) == DoubleBlockHalf.UPPER) {
            BlockPos below = pos.below();
            BlockState belowState = level.getBlockState(below);
            return belowState.is(this) && belowState.getValue(HALF) == DoubleBlockHalf.LOWER;
        }
        return true; // the floor is optional; see the placement comment above
    }

    // The floor this console belongs to is the block against its BACK face - the ONLY face that connects. Not
    // the block below, not the sides: the console has to be turned to face the studio it reads (see
    // StudioCmdBlockEntity.scanStudio, which reports "not connected" when the back face is empty).
    @Nullable
    public static BlockPos findFloorSeed(net.minecraft.world.level.BlockGetter level, BlockPos pos, Direction facing) {
        BlockPos back = pos.relative(facing.getOpposite());
        return isStudioBase(level.getBlockState(back)) ? back : null;
    }

    public static boolean isStudioBase(BlockState state) {
        return state.getBlock() instanceof StudioBaseBlock;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        // The GUI always anchors on the LOWER half (it owns the block entity).
        BlockPos menuPos = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(menuPos) instanceof StudioCmdBlockEntity cmd) {
            player.openMenu(cmd, buffer -> buffer.writeBlockPos(menuPos));
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    // Server ticker: the console has to watch its floor even while nobody has the GUI open, so it can tell
    // which vehicle arrived first (see StudioCmdBlockEntity.serverTick).
    @Nullable
    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return type == com.cmhh.haloomnimotive.HaloOmniMotive.STUDIO_CMD_BE.get()
                ? (lvl, pos, st, be) -> ((StudioCmdBlockEntity) be).serverTick()
                : null;
    }
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        // Only the lower half owns the block entity (the GUI anchor).
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new StudioCmdBlockEntity(pos, state) : null;
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return super.getFluidState(state);
    }
}
