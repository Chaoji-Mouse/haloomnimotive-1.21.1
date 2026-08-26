package com.cmhh.haloomnimotive.pack.model;

import java.util.Map;

// A vehicle definition from <pack>/data/vehicle/<id>.json: which parts (partType -> appearanceId)
// a vehicle is made of and the physics that drives it (e.g. "wheel"). Detailed numeric properties
// (mass/speed/reliability/...) are planned for a later step.
public record VehicleDefinition(String id, String physics, Map<String, String> parts) {
}
