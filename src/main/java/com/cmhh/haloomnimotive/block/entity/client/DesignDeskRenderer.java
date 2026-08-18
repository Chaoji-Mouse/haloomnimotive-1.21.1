package com.cmhh.haloomnimotive.block.entity.client;

import com.cmhh.haloomnimotive.block.entity.DesignDeskBlockEntity;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

import software.bernie.geckolib.renderer.GeoBlockRenderer;

// GeckoLib block entity renderer for the design desk.
public class DesignDeskRenderer extends GeoBlockRenderer<DesignDeskBlockEntity> {
    public DesignDeskRenderer(BlockEntityRendererProvider.Context context) {
        super(new DesignDeskModel());
    }
}
