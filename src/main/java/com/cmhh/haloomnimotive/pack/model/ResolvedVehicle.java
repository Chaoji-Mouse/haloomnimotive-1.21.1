package com.cmhh.haloomnimotive.pack.model;

import java.util.List;
import java.util.Map;

// The fully-resolved vehicle for a vehicle_wheel instance: the chassis (base) + the equipped
// attachments (with their per-chassis render bindings) + the aggregated final attributes. The
// physics attributes (maxLateralG/overcomingHeights from the wheel, accelerationPhases/fuel/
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
        double maxLateralG,
        double overcomingHeights,
        List<AccelPhase> accelerationPhases,
        String fuel,
        double maxFuelConsumption,
        double turnRadiusMultiplier,
        double lockTriggerRatio,
        double lockMaxRatio,
        List<StabilityNode> electronicStability,
        double maxSpeed,
        boolean hasPhysics) {
}
