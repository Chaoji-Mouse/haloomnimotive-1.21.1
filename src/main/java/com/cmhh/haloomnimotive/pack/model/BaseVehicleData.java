package com.cmhh.haloomnimotive.pack.model;

import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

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
        // `storage`: how much cargo the CHASSIS itself carries, "" (none) / "mini" (9 slots) / "medium"
        // (27, a chest) / "large" (54, a large chest). The vehicle GUI's 存储 page lists the chassis and
        // every part that authors a `storage` field; see VehicleWheelEntity's per-part containers.
        String storage,
        String physics,
        double turningRadius,
        double tankSize,
        double engineEfficiency,
        // Chassis braking efficiency ("breaking efficiency", >= 0, default 1): multiplies the
        // coast-down and braking forces. Deliberately separate from `engineEfficiency` above, which
        // only scales the DRIVE force - a chassis can be strong on the throttle yet slow to stop.
        double breakingEfficiency,
        // Chassis "armor": the BARE HULL's protection PER FACE, in AV (1 AV = 50 mm, see ArmorSet).
        // Scales the damage of hits on the matching face of the hull OBB; equipped parts carry their own
        // `armor`. All-zero / absent = no protection, which is what a chassis that authors nothing gets.
        ArmorSet armor,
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
        // Physical wheel geometry. These used to be m12-only constants in VehicleWheelEntity, which made
        // every new chassis inherit m12's axle spacing for terrain tilt, wheel smoke and steering geometry.
        // `wheelbase` is front-to-rear axle distance (blocks); `track` is left-to-right; `wheelLocators`
        // are vehicle-local (x, y, z) points, ordered front-left, front-right, rear-left, rear-right.
        double wheelbase,
        double track,
        List<Vec3> wheelLocators,
        // The subset of wheel locators that can STEER (front wheels on a conventional car, all four on a
        // four-wheel-steer chassis). Their average x/z is the yaw pivot: the body rotates around that
        // point instead of the entity origin. Empty/absent falls back to `wheelLocators` (which keeps old
        // packs, and symmetric layouts, pivoting at the origin).
        List<Vec3> turningWheelLocators,
        // Effective rolling radius used by the wheel-spin ANIMATION (not the gearing; that uses the tire
        // part's `wheel radius`). Kept separate because the visual radius is a model/tyre-size property.
        double visualWheelRadius,
        // Chassis one-shot audio (fall / crash / hurt / skid / brake - see ChassisSoundSpec). Never null:
        // a chassis that authors no `sound` block gets ChassisSoundSpec.EMPTY, i.e. those events are silent.
        ChassisSoundSpec sound,
        // Screen-space lamp glows (headlights / brake lights / reverse lights), authored as `light_bloom`.
        // Never null; empty = no glows. See LightBloomDef and VehicleLightBloomRenderer.
        List<LightBloomDef> lightBlooms,
        // Tracked-chassis geometry (`track locators`): vehicle-local (x, y, z) points on the TRACK
        // contact patches, any count >= 1 (the m808 authors the four corners). Only read by the
        // `vehicle_track` physics: their x spread is the track gauge used by the differential, their
        // average x/z is the yaw pivot, and they are where track dust/smoke is emitted. Empty = fall
        // back to the wheel locators / default gauge, so a track chassis that authors nothing still drives.
        List<Vec3> trackLocators,
        // `dual-flow transmission` (a.k.a. controlled differential): the steering unit is a separate
        // hydraulic flow, so the two tracks can counter-rotate and the vehicle can pivot on the spot.
        // False = clutch-and-brake steering, which only turns while the vehicle is already moving and
        // costs speed. Ignored by the wheel physics.
        boolean dualFlowTransmission,
        // `motorcycle center of gravity`: a high-CG two-wheeler banks INTO a corner instead of rolling
        // OUT of it. True = invert the G-force visual roll (terrain roll is untouched; it still follows
        // the ground). The rider camera/seats and OBBs follow the same visualRoll, so the whole body
        // leans the opposite way.
        boolean motorcycleCenterOfGravity) {

    // The fallback scale, matching the m12-tuned VehicleWheelEntity.MODEL_SCALE (5 blocks / 68 units).
    public static final double DEFAULT_MODEL_SCALE = 5.0 / 68.0;

    // m12 defaults (18.32 model units half-track, -30.2/+32.8 axle pivots, 5/68 scale). Old packs that
    // author no geometry keep exactly the previous behaviour.
    public static final double DEFAULT_WHEELBASE = (32.8 - (-30.2)) * DEFAULT_MODEL_SCALE;
    public static final double DEFAULT_TRACK = 2.0 * 18.32 * DEFAULT_MODEL_SCALE;
    public static final double DEFAULT_VISUAL_WHEEL_RADIUS = 0.7;
    public static final List<Vec3> DEFAULT_WHEEL_LOCATORS = List.of(
            new Vec3(-DEFAULT_TRACK / 2.0, 0.0, DEFAULT_WHEELBASE / 2.0),
            new Vec3(DEFAULT_TRACK / 2.0, 0.0, DEFAULT_WHEELBASE / 2.0),
            new Vec3(-DEFAULT_TRACK / 2.0, 0.0, -DEFAULT_WHEELBASE / 2.0),
            new Vec3(DEFAULT_TRACK / 2.0, 0.0, -DEFAULT_WHEELBASE / 2.0));
}
