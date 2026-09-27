package com.cmhh.haloomnimotive.pack.model;

// Turret traverse spec of a weapon part, parsed from its `yawspeed` / `pitchspeed` / `yawlimits` /
// `pitchlimits` keys (all optional, but at least one must be present for the record to exist):
//   yawSpeed   - degrees per second the turret can swing its yaw
//   pitchSpeed - degrees per second the turret can swing its elevation
//   yawMin/Max - allowed yaw arc in degrees RELATIVE TO THE CHASSIS (the synced turret yaw), so
//                [-180, 180] is a full rotation and [-90, 90] is a forward-facing arc
//   elevMin/Max - allowed elevation in degrees, UP POSITIVE ([-30, 60] = 30 deg of depression and
//                60 deg of elevation). The runtime pitch is MC's xRot, i.e. this value negated.
// A speed of 0 means "no cap" (the turret snaps to the aim, the pre-traverse behaviour). A part without
// any of these keys has no TurretTraverse at all and keeps snapping.
public record TurretTraverse(
        double yawSpeed,
        double pitchSpeed,
        double yawMin,
        double yawMax,
        double elevMin,
        double elevMax) {
}
