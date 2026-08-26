package com.cmhh.haloomnimotive.pack.model;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

// A part appearance from <pack>/data/appearance/<partType>/<id>.json.
// - Base parts (the chassis) drive the entity's main GeoModel: model + texture + optional animation.
// - Layered parts (wheel, turret, ...) render their own model at the base model's named bones
//   (`bones`), with `mirrorBones` flipped 180° around the part's own root-bone pivot (left wheels).
public record PartAppearance(
        String partType,
        String id,
        ResourceLocation model,
        ResourceLocation texture,
        @Nullable ResourceLocation animation,
        List<String> bones,
        List<String> mirrorBones) {

    public boolean isBase() {
        return "base".equals(this.partType);
    }
}
