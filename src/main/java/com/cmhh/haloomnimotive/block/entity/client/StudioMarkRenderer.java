package com.cmhh.haloomnimotive.block.entity.client;

import com.cmhh.haloomnimotive.block.entity.StudioMarkBlockEntity;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

import software.bernie.geckolib.renderer.GeoBlockRenderer;

// GeckoLib renderer for the studio area corner marks.
public class StudioMarkRenderer extends GeoBlockRenderer<StudioMarkBlockEntity> {
    public StudioMarkRenderer(BlockEntityRendererProvider.Context context) {
        super(new StudioMarkModel());
    }
}
