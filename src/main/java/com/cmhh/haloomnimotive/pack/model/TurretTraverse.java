package com.cmhh.haloomnimotive.pack.model;

import javax.annotation.Nullable;

// Turret traverse spec parsed from the `yawspeed` / `pitchspeed` / `yawlimits` / `pitchlimits` keys.
// The record now keeps a NULL for every key the author did not write: a turret hierarchy is
// chassis -> mount -> weapon, and each layer may contribute only part of the spec. PackManager.resolve
// merges the layers with child-wins semantics (see merge), so a weapon that writes only `yawspeed`
// still inherits the mount's limits instead of silently reverting them to the defaults.
//
//   yawSpeed   - degrees per second the turret can swing its yaw
//   pitchSpeed - degrees per second the turret can swing its elevation
//   yawMin/Max - allowed yaw arc in degrees RELATIVE TO THE CHASSIS (the synced turret yaw), so
//                [-180, 180] is a full rotation and [-90, 90] is a forward-facing arc
//   elevMin/Max - allowed elevation in degrees, UP POSITIVE ([-30, 60] = 30 deg of depression and
//                60 deg of elevation). The runtime pitch is MC's xRot, i.e. this value negated.
// A speed of 0 means "no cap" (the turret snaps to the aim). A layer with no keys at all is null and
// contributes nothing; when the whole chain is null the turret snaps.
public record TurretTraverse(
        @Nullable Double yawSpeed,
        @Nullable Double pitchSpeed,
        @Nullable Double yawMin,
        @Nullable Double yawMax,
        @Nullable Double elevMin,
        @Nullable Double elevMax) {

    // Child wins per FIELD, not per record: a weapon that writes `yawspeed` but leaves `yawlimits`
    // out keeps the mount's arc. Either side may be null (that layer authored nothing).
    @Nullable
    public static TurretTraverse merge(@Nullable TurretTraverse parent, @Nullable TurretTraverse child) {
        if (parent == null) {
            return child;
        }
        if (child == null) {
            return parent;
        }
        return new TurretTraverse(
                child.yawSpeed != null ? child.yawSpeed : parent.yawSpeed,
                child.pitchSpeed != null ? child.pitchSpeed : parent.pitchSpeed,
                child.yawMin != null ? child.yawMin : parent.yawMin,
                child.yawMax != null ? child.yawMax : parent.yawMax,
                child.elevMin != null ? child.elevMin : parent.elevMin,
                child.elevMax != null ? child.elevMax : parent.elevMax);
    }

    // Runtime accessors with the historical defaults applied: 0 speed = snap, ±180 yaw, ±90 elevation.
    public double effectiveYawSpeed() {
        return this.yawSpeed == null ? 0.0 : this.yawSpeed;
    }

    public double effectivePitchSpeed() {
        return this.pitchSpeed == null ? 0.0 : this.pitchSpeed;
    }

    public double effectiveYawMin() {
        return this.yawMin == null ? -180.0 : this.yawMin;
    }

    public double effectiveYawMax() {
        return this.yawMax == null ? 180.0 : this.yawMax;
    }

    public double effectiveElevMin() {
        return this.elevMin == null ? -90.0 : this.elevMin;
    }

    public double effectiveElevMax() {
        return this.elevMax == null ? 90.0 : this.elevMax;
    }
}
