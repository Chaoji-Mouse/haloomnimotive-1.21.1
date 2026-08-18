package com.cmhh.haloomnimotive.block.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.entity.LatheBlockEntity;

import net.minecraft.resources.ResourceLocation;

import software.bernie.geckolib.model.GeoModel;

// GeckoLib model definition for the lathe. Model/texture/animation resources are placeholders.
public class LatheModel extends GeoModel<LatheBlockEntity> {
    @Override
    public ResourceLocation getModelResource(LatheBlockEntity animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "geo/lathe.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(LatheBlockEntity animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/block/lathe.png");
    }

    @Override
    public ResourceLocation getAnimationResource(LatheBlockEntity animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "animations/lathe.animation.json");
    }
}
