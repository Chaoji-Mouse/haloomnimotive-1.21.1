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
        // Chassis `air resistance` (>= 0, default 1): MULTIPLIES the coast-down rate the vehicle loses speed
        // at while it is AIRBORNE (see VehicleWheelEntity.runPhysicsAndMove). 1 = the same natural deceleration
        // the tyres would have given on the ground, 2 = twice as fast, 0.5 = half. Long-standing field in the
        // vehicle data that nothing read until 2026-11-26.
        double airResistance,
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
        //
        // They come from `roll.locators` now (docs/m12datasample.md): the four points where the vehicle
        // touches the ground are ALSO the base quad of the rollover box, so the two can never drift apart.
        // The old top-level `wheel locators` key is no longer read.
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
        boolean motorcycleCenterOfGravity,
        // `spring force rate`: DIVIDES the G-force body lean (2 = half the lean of 1). The G lean is a purely
        // visual spring, so this is the "how stiff is the body held" knob: a bike with a stiff suspension barely
        // leans, a soft one leans a lot. Clamped to >= 0.05 by the parser.
        double springForceRate,
        // `roll.angle per g`: degrees of BODY LEAN per g of acceleration, i.e. how much the hull rolls into
        // a corner (lateral g) and squats/dives under throttle/brake (longitudinal g). This is a VISUAL
        // parameter - it shapes `visualRoll`/`visualPitch`, which the camera, the seats and the OBBs follow,
        // but it feeds no grip or grade force. The reference is REF_MASS (3000 kg); a heavier chassis leans
        // proportionally less (`angle per g x REF_MASS / mass`, see VehicleWheelEntity.tiltDegPerG). Default
        // 6.0 = the value every chassis had hardcoded before this field existed.
        double rollAnglePerG,
        // `roll.height`: how far the ROLLOVER BOX stands above its base quad (blocks). The quad is the
        // four `wheelLocators`, so the box is "the contact patch raised by this much" and its eight
        // corners are the tumble probes (see VehicleWheelEntity's rollover block). The width and length
        // are read off the locators - there are no separate size numbers any more.
        double rollHeight,
        // `roll.mass center`: the centre of mass (`[x, y, z]` blocks, same frame as the locators). The
        // world-vertical line through it is what picks the box's DETECTION FACE: whichever face it leaves
        // through is the face lying on the ground. While that is the base quad the hull is upright; any
        // other face means the hull is on its side/roof, i.e. rolled over.
        Vec3 rollMassCenter,
        // `roll.center`: the point the hull TURNS ABOUT when it tips over (`[x, y, z]` blocks, same frame
        // as `mass center`). The drawing is moved by `center - R*center`, so this point stays put while
        // everything else swings around it; the eight vertices are then dropped onto the terrain and the
        // lowest one sets how far the hull is lifted. `[0, 1, 0]` = the box centre.
        Vec3 rollCenter,
        // `drive torque bias` (wheeled AWD, 0..1, default 0.5): longitudinal centre of the drive torque,
        // 0 = frontmost driven wheel, 1 = rearmost, 0.5 = balanced. Each driven wheel's share is the
        // normalized linear weight w_i = 1 - |t_i - bias| where t_i = (frontZ - pz)/(frontZ - rearZ).
        // Two axles: front gets 1-bias, rear gets bias. Read by VehicleWheelEntity.updateFrictionPhysics
        // (docs/new-physics.md §14). Ignored by tracks (they distribute left/right).
        double driveTorqueBias) {

    // The fallback scale, matching the m12-tuned VehicleWheelEntity.MODEL_SCALE (5 blocks / 68 units).
    public static final double DEFAULT_MODEL_SCALE = 5.0 / 68.0;

    // The historical hardcoded body lean: 6 degrees per g at REF_MASS. A chassis that authors no `roll`
    // block keeps exactly this, so old packs are unaffected.
    public static final double DEFAULT_ROLL_ANGLE_PER_G = 6.0;
    public static final double DEFAULT_SPRING_FORCE_RATE = 1.0;
    public static final double DEFAULT_DRIVE_TORQUE_BIAS = 0.5;

    // The rollover box a chassis gets when it writes no `roll` geometry: the m12's own hull - a 2-block
    // tall prism on the default locator quad. Its balance angles follow from the quad and the centre of
    // mass (atan(half quad extent / cg height)), which is why there is no "max angle" in the data.
    public static final double DEFAULT_ROLL_HEIGHT = 2.0;
    public static final Vec3 DEFAULT_ROLL_MASS_CENTER = new Vec3(0.0, 1.0, 0.0);
    // `roll.center` - kept for data compatibility. The rollover rotates about the CONTACT EDGE (the hull
    // is pinned to whatever corner it is standing on), so this point has no separate visible effect; see
    // the note in VehicleWheelEntity's rollover block.
    public static final Vec3 DEFAULT_ROLL_CENTER = new Vec3(0.0, 1.0, 0.0);

    // Sanity bound for the authored box. A zero-height box has no faces at all, so it is clamped to
    // something a hull can actually have.
    public static final double MIN_ROLL_EXTENT = 0.25;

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
