package com.cmhh.haloomnimotive.pack.model;

// One node of an engine's torque curve (the `engine` block's `torque` array): the crank torque
// (N*m) available at an engine speed (rpm). Between nodes the torque is linear; outside the first /
// last node it is clamped, so a curve does not have to span the whole rev range. See EngineCurve.
public record TorqueNode(double rpm, double torque) {
}
