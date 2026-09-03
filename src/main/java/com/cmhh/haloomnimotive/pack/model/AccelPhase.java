package com.cmhh.haloomnimotive.pack.model;

// One node of an engine's "Acceleration phase" curve: the forward acceleration (m/s^2, reference
// mass) at a vehicle speed (km/h). Between nodes the acceleration is linear; the node where
// acceleration is 0 caps the vehicle's top speed.
public record AccelPhase(double speedKmh, double acceleration) {
}
