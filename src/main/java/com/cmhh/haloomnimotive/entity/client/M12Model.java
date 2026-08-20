package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.M12Vehicle;

import net.minecraft.resources.ResourceLocation;

import software.bernie.geckolib.model.GeoModel;

// GeckoLib model definition for the M12 warthog vehicle.
public class M12Model extends GeoModel<M12Vehicle> {
    @Override
    public ResourceLocation getModelResource(M12Vehicle animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "geo/m12.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(M12Vehicle animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/entity/m12.png");
    }

    @Override
    public ResourceLocation getAnimationResource(M12Vehicle animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "animations/m12.animation.json");
    }
}
