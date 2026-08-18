package com.cmhh.haloomnimotive.block.entity.client;

import com.cmhh.haloomnimotive.block.entity.LatheBlockEntity;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

import software.bernie.geckolib.renderer.GeoBlockRenderer;

// GeckoLib block entity renderer for the lathe.
public class LatheRenderer extends GeoBlockRenderer<LatheBlockEntity> {
    public LatheRenderer(BlockEntityRendererProvider.Context context) {
        super(new LatheModel());
    }
}
