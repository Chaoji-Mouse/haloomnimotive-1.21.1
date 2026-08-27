package com.cmhh.haloomnimotive.pack.model;

import java.util.Map;

// The fully-resolved vehicle for a vehicle_wheel instance: the chassis (base) + the equipped
// attachments (with their per-chassis render bindings) + the aggregated final attributes.
public record ResolvedVehicle(
        BaseVehicleData base,
        Map<String, PartAppearance> equippedParts,  // partType -> appearance
        Map<String, AttachmentBinding> bindings,    // partType -> render binding
        double mass,
        double health,
        double reliability,
        boolean hasPhysics) {
}
