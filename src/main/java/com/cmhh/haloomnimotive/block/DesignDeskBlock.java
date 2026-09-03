package com.cmhh.haloomnimotive.block;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.entity.DesignDeskBlockEntity;
import com.cmhh.haloomnimotive.network.DesignDeskHintPayload;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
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

import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.Nullable;

import java.util.List;

// Design desk machine block with a block entity, animated via GeckoLib.
// Multi-block footprint: 2 cells (master + left), 2 blocks high, long axis perpendicular to the facing.
// Faces the player's placement direction.
public class DesignDeskBlock extends MultiBlockHorizontalBlock {
    public DesignDeskBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends DesignDeskBlock> codec() {
        return simpleCodec(DesignDeskBlock::new);
    }

    @Override
    protected List<BlockPos> footprintOffsets(Direction facing) {
        Direction left = facing.getCounterClockWise();
        int lx = left.getStepX();
        int lz = left.getStepZ();

        // Bottom layer (master + left cell) and second layer (master above + left above),
        // each filled with 1x1 filler blocks.
        return List.of(
            BlockPos.ZERO,
            new BlockPos(lx, 0, lz),
            new BlockPos(0, 1, 0),
            new BlockPos(lx, 1, lz)
        );
    }

    @Override
    protected Block fillerBlock() {
        return HaloOmniMotive.COLLISION_FILLER_BLOCK.get();
    }

    @Override
    protected VoxelShape cellShape() {
        return Block.box(0, 0, 0, 16, 16, 16); // single cell; the second layer is a separate filler
    }

    @Override
    protected Direction getPlacementFacing(BlockPlaceContext context) {
        return context.getHorizontalDirection();
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DesignDeskBlockEntity(pos, state);
    }

    // Right-click opens the design desk GUI only when the player holds a blueprint (the block entity
    // is the MenuProvider). Without one, the client gets a "需要蓝图" hint instead.
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (!level.isClientSide) {
            boolean holdingBlueprint = player.getMainHandItem().is(HaloOmniMotive.BLUE_PRINT.get())
                    || player.getOffhandItem().is(HaloOmniMotive.BLUE_PRINT.get());
            if (holdingBlueprint) {
                BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof MenuProvider menuProvider) {
                    player.openMenu(menuProvider);
                }
            } else if (player instanceof ServerPlayer sp) {
                PacketDistributor.sendToPlayer(sp, new DesignDeskHintPayload());
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // The block is rendered by the GeckoLib block entity renderer instead of a block model
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }
}
