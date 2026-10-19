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
        List<SeatDef> seats,
        // Chassis-body OBBs (entity collision + damage detection; see ObbDef). Each entry's `obb`
        // array is authored in vehicle-local blocks; empty = the vanilla box only.
        List<ObbDef> obbs,
        // The chassis's VANILLA collision box ("hitbox"): what the vehicle is actually blocked by,
        // stepped up onto, and collided with. Distinct from `obbs` above, which is the rotated outline
        // used for damage/hits/block breaking (see HitboxDef). Never null - a chassis that authors
        // nothing gets HitboxDef.DEFAULT, i.e. the box the entity shipped with before this field existed.
        HitboxDef hitbox,
        // Blocks per model unit of the base geo model ("model scale"). Drives the bone-pivot
        // conversion that anchors PART obbs to their binding bones (see PackManager.boneAnchors).
        // Defaults to the VehicleWheelEntity.MODEL_SCALE the wheel locators are tuned with.
        double modelScale,
        // Chassis one-shot audio (fall / crash / hurt / skid / brake - see ChassisSoundSpec). Never null:
        // a chassis that authors no `sound` block gets ChassisSoundSpec.EMPTY, i.e. those events are silent.
        ChassisSoundSpec sound,
        // Screen-space lamp glows (headlights / brake lights / reverse lights), authored as `light_bloom`.
        // Never null; empty = no glows. See LightBloomDef and VehicleLightBloomRenderer.
        List<LightBloomDef> lightBlooms) {

    // The fallback scale, matching the m12-tuned VehicleWheelEntity.MODEL_SCALE (5 blocks / 68 units).
    public static final double DEFAULT_MODEL_SCALE = 5.0 / 68.0;
}
