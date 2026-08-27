package com.cmhh.haloomnimotive.pack.model;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

// An attachment part from <pack>/data/attachments/<partType>/<id>.json. The part model renders on
// the chassis's base bones (see AttachmentDef / AttachmentBinding); `tag` links it to the chassis
// attachment catalog. mass/health/reliability contribute to the vehicle's final values (base + sum
// of equipped attachments).
public record PartAppearance(
        String partType,
        String id,
        ResourceLocation model,
        ResourceLocation texture,
        @Nullable ResourceLocation animation,
        List<String> bones,
        List<String> mirrorBones,
        @Nullable String tag,
        double mass,
        double health,
        double reliability) {
}
