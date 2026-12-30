package com.cmhh.haloomnimotive.block.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.entity.StudioMarkBlockEntity;

import net.minecraft.resources.ResourceLocation;

import software.bernie.geckolib.model.GeoModel;

// Uses the pack's existing mark model/texture for the four studio-area corner markers. mark.json lives
// under models/block (it is a GeckoLib/Bedrock geometry file), so it is referenced by its full resource path.
public class StudioMarkModel extends GeoModel<StudioMarkBlockEntity> {
    @Override
    public ResourceLocation getModelResource(StudioMarkBlockEntity animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "geo/mark.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(StudioMarkBlockEntity animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/block/mark.png");
    }

    @Override
    public ResourceLocation getAnimationResource(StudioMarkBlockEntity animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "animations/lathe.animation.json");
    }
}
