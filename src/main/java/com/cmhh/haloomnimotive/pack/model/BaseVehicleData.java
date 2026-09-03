package com.cmhh.haloomnimotive.pack.model;

import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

// The chassis spec from <pack>/data/base/<id>.json (see docs/m12datasample.md): appearance resources
// plus the chassis's base attributes, its attachment catalog and its mountable `passenger` seats.
// mass/health/reliability are the BASE values - the final values are base + the sum of the equipped
// attachments. seats is the chassis `passenger` list (empty = no seats defined, the entity falls back
// to a single legacy driver seat).
public record BaseVehicleData(
        String id,
        ResourceLocation model,
        ResourceLocation texture,
        @Nullable ResourceLocation animation,
        @Nullable ResourceLocation icon,
        double mass,
        double health,
        double reliability,
        String physics,
        double turningRadius,
        double tankSize,
        double engineEfficiency,
        double lockTriggerRatio,
        double lockMaxRatio,
        Map<String, AttachmentDef> attachments,
        @Nullable List<String> defaultAppearance,
        List<String> recipe,
        List<SeatDef> seats) {
}
