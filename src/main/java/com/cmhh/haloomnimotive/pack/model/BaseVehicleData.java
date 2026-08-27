package com.cmhh.haloomnimotive.pack.model;

import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

// The chassis spec from <pack>/data/base/<id>.json (see docs/m12datasample.md): appearance resources
// plus the chassis's base attributes and its attachment catalog. mass/health/reliability are the
// BASE values - the final values are base + the sum of the equipped attachments.
public record BaseVehicleData(
        String id,
        ResourceLocation model,
        ResourceLocation texture,
        @Nullable ResourceLocation animation,
        double mass,
        double health,
        double reliability,
        String physics,
        double turningRadius,
        double lockTriggerRatio,
        double lockMaxRatio,
        Map<String, AttachmentDef> attachments,
        List<String> recipe) {
}
