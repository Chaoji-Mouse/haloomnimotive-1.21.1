package com.cmhh.haloomnimotive.block.entity.client;

import com.cmhh.haloomnimotive.block.entity.StudioCmdBlockEntity;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

import software.bernie.geckolib.renderer.GeoBlockRenderer;

// GeckoLib block entity renderer for the studio console.
public class StudioCmdRenderer extends GeoBlockRenderer<StudioCmdBlockEntity> {
    public StudioCmdRenderer(BlockEntityRendererProvider.Context context) {
        super(new StudioCmdModel());
    }
}
