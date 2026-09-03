package com.cmhh.haloomnimotive.block;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.entity.LatheBlockEntity;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.Nullable;

import java.util.List;

// Lathe machine block with a block entity, animated via GeckoLib.
// Multi-block footprint: 2 x 2 cells (master + right + back + diagonal), 1 block high.
// Faces away from the player on placement.
public class LatheBlock extends MultiBlockHorizontalBlock {
    public LatheBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends LatheBlock> codec() {
        return simpleCodec(LatheBlock::new);
    }

    @Override
    protected List<BlockPos> footprintOffsets(Direction facing) {
        Direction right = facing.getOpposite().getClockWise();
        Direction back = facing;

        return List.of(
            BlockPos.ZERO,
            new BlockPos(right.getStepX(), 0, right.getStepZ()),
            new BlockPos(back.getStepX(), 0, back.getStepZ()),
            new BlockPos(right.getStepX() + back.getStepX(), 0, right.getStepZ() + back.getStepZ())
        );
    }

    @Override
    protected Block fillerBlock() {
        return HaloOmniMotive.COLLISION_FILLER_BLOCK.get();
    }

    @Override
    protected VoxelShape cellShape() {
        return Block.box(0, 0, 0, 16, 16, 16); // 1 block high
    }

    @Override
    protected Direction getPlacementFacing(BlockPlaceContext context) {
        return context.getHorizontalDirection().getOpposite();
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LatheBlockEntity(pos, state);
    }

    // The block is rendered by the GeckoLib block entity renderer instead of a block model
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    // Right-click the master block to open the lathe GUI (the filler cells delegate here via
    // CollisionFillerBlock).
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (!level.isClientSide) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof MenuProvider menuProvider) {
                player.openMenu(menuProvider);
            }
        }
        return InteractionResult.SUCCESS;
    }
}
