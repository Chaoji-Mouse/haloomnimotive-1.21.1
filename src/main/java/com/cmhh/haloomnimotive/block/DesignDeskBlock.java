package com.cmhh.haloomnimotive.block;

import com.cmhh.haloomnimotive.block.entity.DesignDeskBlockEntity;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

// Design desk block with a block entity, animated via GeckoLib (custom model/texture).
public class DesignDeskBlock extends BaseEntityBlock {
    public DesignDeskBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends DesignDeskBlock> codec() {
        return simpleCodec(DesignDeskBlock::new);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DesignDeskBlockEntity(pos, state);
    }

    // The block is rendered by the GeckoLib block entity renderer instead of a block model
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }
}
