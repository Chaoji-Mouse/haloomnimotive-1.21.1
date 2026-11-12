package com.cmhh.haloomnimotive.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

// The studio's floor mat: a CARPET-shaped block (1/16 high, the vanilla carpet model) that is built like
// STONE - stone hardness and blast resistance, not flammable - and can hold water, so it can tile a floor
// that is also a pool.
//
// Rendering/model comes straight from vanilla's carpet block: blockstates/studio_base.json points at
// models/block/studio_base.json, which parents minecraft:block/carpet and only swaps the `wool` texture for
// assets/haloomnimotive/textures/block/studio_base.png.
public class StudioBaseBlock extends CarpetBlock implements SimpleWaterloggedBlock {

    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    public StudioBaseBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WATERLOGGED);
    }

    // Waterlogging: the block's own fluid state is a water source when it holds water, which is what makes
    // the vanilla bucket/fluid logic fill and drain it (SimpleWaterloggedBlock supplies the rest).
    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbourState,
            LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        if (state.getValue(WATERLOGGED)) {
            // Keep the water flowing/ticking like any waterlogged block.
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return super.updateShape(state, direction, neighbourState, level, pos, neighbourPos);
    }

    // A 1/16 mat never blocks light or suffocates, water or not.
    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }
}
