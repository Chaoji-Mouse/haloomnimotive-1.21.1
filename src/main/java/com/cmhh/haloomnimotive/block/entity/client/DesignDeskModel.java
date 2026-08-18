package com.cmhh.haloomnimotive.block.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.entity.DesignDeskBlockEntity;

import net.minecraft.resources.ResourceLocation;

import software.bernie.geckolib.model.GeoModel;

// GeckoLib model definition for the design desk. Model/texture/animation resources are placeholders.
public class DesignDeskModel extends GeoModel<DesignDeskBlockEntity> {
    @Override
    public ResourceLocation getModelResource(DesignDeskBlockEntity animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "geo/design_desk.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(DesignDeskBlockEntity animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/block/design_desk.png");
    }

    @Override
    public ResourceLocation getAnimationResource(DesignDeskBlockEntity animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "animations/design_desk.animation.json");
    }
}
