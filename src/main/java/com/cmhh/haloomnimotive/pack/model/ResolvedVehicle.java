package com.cmhh.haloomnimotive.pack.model;

import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

// The fully-resolved vehicle for a vehicle_wheel instance: the chassis (base) + the equipped
// attachments (with their per-chassis render bindings) + the aggregated final attributes. The
// physics attributes (longitudinalFriction/lateralFriction/overcomingHeights from the wheel, accelerationPhases/fuel/
// maxFuelConsumption from the engine, turnRadiusMultiplier + high-speed lock from the suspension,
// electronicStability from electronic devices, tankSize/maxSpeed) are what the entity physics reads.
public record ResolvedVehicle(
        BaseVehicleData base,
        Map<String, PartAppearance> equippedParts,  // partType -> appearance
        Map<String, AttachmentBinding> bindings,    // partType -> render binding
        double mass,
        double health,
        double reliability,
        double tankSize,
        // Friction coefficients of the fitted tyre/track (from the attachment parts' `longitudinal friction`
        // / `lateral friction`). WHEELED tyres: friction ellipse semi-axes
        // (lateralFriction lateral, longitudinalFriction longitudinal, data lateral slightly larger).
        // TRACKS: both are independent caps. Read by VehicleWheelEntity.updateFrictionPhysics (docs/new-physics.md §14).
        double longitudinalFriction,
        double lateralFriction,
        double overcomingHeights,
        // Tyre rolling radius in metres, from the equipped wheel part (0 = none declared, the drivetrain
        // then falls back to Powertrain.DEFAULT_WHEEL_RADIUS). Feeds the gearing: a bigger tyre is a
        // taller final drive, so it raises the top speed and softens acceleration.
        double wheelRadius,
        List<AccelPhase> accelerationPhases,
        String fuel,
        double maxFuelConsumption,
        // Cranking time in TICKS before the engine will run, from the equipped engine part's `startup time`
        // (0 = starts instantly). While it counts down the engine produces no torque and no noise, which is
        // what makes a V8 take a moment to catch. The value is the SLOWEST equipped part, so bolting on a
        // second engine cannot make the vehicle start faster than either of them.
        int startupTicks,
        double turnRadiusMultiplier,
        double lockTriggerRatio,
        double lockMaxRatio,
        List<StabilityNode> electronicStability,
        // True when ANY equipped part sets "steer with view": the driver's steering follows the look direction
        // instead of A/D (Halo-style). See PartAppearance.steerWithView.
        boolean steerWithView,
        double maxSpeed,
        boolean hasPhysics,
        // The assembled drivetrain (engine curve x gearbox x turbo x chassis efficiency), or null when
        // the vehicle has no engine+gearbox pair - then the legacy accelerationPhases curve is used and
        // everything below behaves exactly as before (see docs/powertrain.md §5.1).
        @Nullable Powertrain powertrain,
        // The final OBB set (entity collision + damage detection), all centers VEHICLE-LOCAL: the
        // chassis-body obbs as authored, then one group per equipped part - the PART's own bone-
        // relative obbs replicated per binding bone and offset by the bone pivot (see
        // PackManager.boneAnchors), or the chassis slot's vehicle-local obbs as the fallback.
        // Each entry carries the joint pivots it must additionally rotate about (turret yaw / barrel
        // pitch, see ResolvedObb) - those are empty for chassis-body, slot and joint-less part boxes.
        List<ResolvedObb> obbs,
        // The chassis's VANILLA collision box (square footprint side + height, bottom at the entity's Y).
        // This is the box the game collides the vehicle with - distinct from `obbs`, which is the rotated
        // outline used for damage / bullet hits / block breaking (see HitboxDef). Never null.
        HitboxDef hitbox,
        // Base-model bones HIDDEN because the slot they belong to is occupied ("appearance hide", the
        // union over the equipped parts - see AttachmentDef). These beat both the chassis `default
        // appearance` and any `appearance cover`, and hide their descendants with them. Never null.
        List<String> hiddenBones,
        // The chassis's one-shot audio (fall / crash / hurt / skid / brake). Never null; EMPTY means those
        // events are silent (see ChassisSoundSpec). The client's vehicle sound system plays from this.
        ChassisSoundSpec sound,
        // Resolved weapon stations, chassis -> mount -> weapon (see WeaponMount). Never null: a vehicle
        // with no gun simply has an empty list. Every weapon-facing runtime consumer (firing, traverse,
        // gunner camera, projected crosshair, heat HUD) reads this instead of re-deriving the hierarchy
        // from equippedParts/tags itself.
        List<WeaponMount> weaponMounts,
        // CHASSIS bones that follow a weapon station's yaw, as (bone name -> station's slot `index`).
        // Authored by a slot's `animation info` with `roll yaw` (the m808's "extra seats" turns its
        // `turret2` ring with the mini turret even though the seat rack itself has no model). Never null;
        // empty = no base model bone aims. The analogous map for PART MODELS is the binding's animationInfo.
        Map<String, Integer> stationBones) {

    @Nullable
    public WeaponMount weaponMountForSlot(int slotIndex) {
        for (WeaponMount mount : this.weaponMounts) {
            if (mount.slotIndex() == slotIndex) {
                return mount;
            }
        }
        return null;
    }
}
