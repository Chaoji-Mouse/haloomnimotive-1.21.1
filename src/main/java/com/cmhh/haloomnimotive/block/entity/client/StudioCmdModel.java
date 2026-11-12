package com.cmhh.haloomnimotive.block.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.entity.StudioCmdBlockEntity;

import net.minecraft.resources.ResourceLocation;

import software.bernie.geckolib.model.GeoModel;

// GeckoLib model definition for the studio console. The geometry is a two-block-tall console anchored at the
// LOWER half (the upper half renders nothing: it has no block entity, see StudioCmdBlock.newBlockEntity).
public class StudioCmdModel extends GeoModel<StudioCmdBlockEntity> {
    @Override
    public ResourceLocation getModelResource(StudioCmdBlockEntity animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "geo/studio_cmd.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(StudioCmdBlockEntity animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/block/studio_cmd.png");
    }

    @Override
    public ResourceLocation getAnimationResource(StudioCmdBlockEntity animatable) {
        // No studio animation file yet; the lathe's is a valid placeholder and the console geo has no
        // animated bones, so nothing plays. (Pointing at a MISSING file makes GeckoLib log an error every
        // frame.)
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "animations/lathe.animation.json");
    }
}
