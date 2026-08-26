package com.cmhh.haloomnimotive.pack.model;

import java.util.Map;

import javax.annotation.Nullable;

// The fully-resolved result of looking up a vehicle id: its definition, the resolved base appearance
// (drives the main model + physics gate) and the resolved layered (non-base) part appearances.
public record ResolvedVehicle(
        VehicleDefinition definition,
        @Nullable PartAppearance base,
        Map<String, PartAppearance> layeredParts,
        boolean hasPhysics) {
}
