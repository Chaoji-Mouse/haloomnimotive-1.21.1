package com.cmhh.haloomnimotive.block.entity.client;

import com.cmhh.haloomnimotive.block.entity.GasStationBlockEntity;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

import software.bernie.geckolib.renderer.GeoBlockRenderer;

// GeckoLib block entity renderer for the gas station.
public class GasStationRenderer extends GeoBlockRenderer<GasStationBlockEntity> {
    public GasStationRenderer(BlockEntityRendererProvider.Context context) {
        super(new GasStationModel());
    }
}
