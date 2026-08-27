package com.cmhh.haloomnimotive.block;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

// Invisible structural block that fills the non-master cells of a multi-block machine.
// Always 1x1 (full cell) collision; taller machines stack one filler per layer.
// Solid collision, but no rendering/occlusion/light. Breaking it breaks the master machine.
public class CollisionFillerBlock extends Block {
    public CollisionFillerBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return simpleCodec(CollisionFillerBlock::new);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.block();
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    public VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    public PushReaction getPistonPushReaction(BlockState state) {
        return PushReaction.BLOCK;
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    public int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return 0;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())) {
            // Find the master machine whose footprint contains this filler cell, and break it.
            // The ownership check prevents cross-machine chain destruction when machines are adjacent.
            for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof MultiBlockHorizontalBlock machine) {
                    BlockPos offset = pos.subtract(p);
                    if (machine.footprintOffsets(s.getValue(HorizontalDirectionalBlock.FACING)).contains(offset)) {
                        level.destroyBlock(p, false);
                        break;
                    }
                }
            }
        }

        super.onRemove(state, level, pos, newState, isMoving);
    }

    // Right-clicking any cell of a multi-block machine opens the MASTER's menu (e.g. the design desk
    // GUI), so clicking the rendered machine body anywhere works. Machines without a MenuProvider
    // (e.g. lathe) just consume the click.
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (!level.isClientSide) {
            for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof MultiBlockHorizontalBlock machine) {
                    BlockPos offset = pos.subtract(p);
                    if (machine.footprintOffsets(s.getValue(HorizontalDirectionalBlock.FACING)).contains(offset)) {
                        BlockEntity be = level.getBlockEntity(p);
                        if (be instanceof MenuProvider menuProvider) {
                            player.openMenu(menuProvider);
                        }
                        break;
                    }
                }
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
