package com.cmhh.haloomnimotive.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

// Base class for horizontal multi-block machines: the block occupies several footprint cells.
// The non-master cells are filled with an invisible collision block (fillerBlock) so every
// covered cell blocks entities and cannot host other blocks. Breaking any part tears down the whole machine.
public abstract class MultiBlockHorizontalBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public MultiBlockHorizontalBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    // Relative offsets of all footprint cells, including ZERO (the block itself).
    protected abstract List<BlockPos> footprintOffsets(Direction facing);

    // The invisible collision filler block used for the non-master cells.
    protected abstract Block fillerBlock();

    // The collision/outline shape of ONE cell. Every footprint cell (this block and each filler) owns its own
    // cube: entity collision only looks at the cells the entity overlaps, so a shape reaching into a neighbour
    // is missed entirely - which is exactly why the merged-shape attempt left only one cell solid.
    protected abstract VoxelShape cellShape();

    // Placement facing (lathe faces away from the player, design desk follows the player).
    protected abstract Direction getPlacementFacing(BlockPlaceContext context);

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = this.getPlacementFacing(context);

        for (BlockPos offset : this.footprintOffsets(facing)) {
            BlockPos target = context.getClickedPos().offset(offset);
            if (!context.getLevel().getBlockState(target).canBeReplaced(context)) {
                return null;
            }
        }

        return this.defaultBlockState().setValue(FACING, facing);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        this.placeFillers(level, pos, state);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())) {
            Direction facing = state.getValue(FACING);

            for (BlockPos offset : this.footprintOffsets(facing)) {
                if (offset.equals(BlockPos.ZERO)) {
                    continue;
                }

                BlockPos p = pos.offset(offset);
                if (level.getBlockState(p).is(this.fillerBlock())) {
                    level.removeBlock(p, false);
                }
            }
        }

        super.onRemove(state, level, pos, newState, isMoving);
    }

    private void placeFillers(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide) {
            return;
        }

        Direction facing = state.getValue(FACING);
        BlockState fillerState = this.fillerBlock().defaultBlockState();

        for (BlockPos offset : this.footprintOffsets(facing)) {
            if (offset.equals(BlockPos.ZERO)) {
                continue;
            }

            BlockPos p = pos.offset(offset);
            if (level.getBlockState(p).isAir()) {
                level.setBlock(p, fillerState, 3);
            }
        }
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return this.cellShape();
    }

    // Routes a right-click through this machine's own use handler (protected useWithoutItem), so the
    // filler cells can delegate to it - the design desk's "hold a blueprint" rule then applies no
    // matter which cell is clicked.
    public InteractionResult useMachine(BlockState state, Level level, BlockPos pos,
                                        Player player, BlockHitResult hitResult) {
        return this.useWithoutItem(state, level, pos, player, hitResult);
    }
}
