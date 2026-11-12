package com.cmhh.haloomnimotive.block.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.entity.GasStationBlockEntity;

import net.minecraft.resources.ResourceLocation;

import software.bernie.geckolib.model.GeoModel;

// GeckoLib model for the gas station: a three-block-tall column anchored at its BOTTOM segment (only that
// segment owns the block entity, so the upper two render nothing).
public class GasStationModel extends GeoModel<GasStationBlockEntity> {
    @Override
    public ResourceLocation getModelResource(GasStationBlockEntity animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "geo/gas_station.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(GasStationBlockEntity animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/block/gas_station.png");
    }

    @Override
    public ResourceLocation getAnimationResource(GasStationBlockEntity animatable) {
        // No gas station animation yet; the lathe's is a valid placeholder and the geo has no animated bones.
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "animations/lathe.animation.json");
    }
}
