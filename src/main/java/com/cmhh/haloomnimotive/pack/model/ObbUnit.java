package com.cmhh.haloomnimotive.pack.model;

import javax.annotation.Nullable;

// One ARMOUR UNIT of a part: a single wheel/tire or a single track segment that carries its own HP and
// takes damage on its own, instead of the whole part sharing one HP pool.
//
// Built by PackManager.resolve for parts that are made of several independent units:
//   - WHEELS: one unit per binding bone (one tire each), so `number: 4` really is four tires. Whether
//     the unit is a STEERING tire comes from the slot's `bone` map key ("left front steering wheel"), and
//     losing a steering unit costs steering authority as well as grip;
//   - TRACKS: one unit per authored `obb` entry (see ObbDef.health), and the unit's SIDE comes from the
//     box centre (vehicle-local +x is the vehicle's LEFT), so a side that loses all of its treads stops
//     driving.
//
// `bone` is the chassis bone this unit sits on (a wheel bone), so the renderer can darken exactly the
// wheel that died; null for a track segment (its boxes are not tied to one bone).
//
// A knocked-out unit NEVER breaks off (a tank does not lose its road wheels) - it goes dark and stops
// contributing, and the vehicle's grip / steering / per-side drive degrade with the fraction lost (see
// VehicleWheelEntity.updateDriveIntegrity).
public record ObbUnit(String key, double health, double av, Kind kind, boolean left, @Nullable String bone) {

    public enum Kind {
        // A driving tire: counts toward grip.
        WHEEL,
        // A tire that also steers: counts toward grip AND steering.
        STEERING_WHEEL,
        // A track segment: counts toward its SIDE's drive.
        TRACK
    }

    public boolean countsForGrip() {
        return this.kind == Kind.WHEEL || this.kind == Kind.STEERING_WHEEL;
    }

    public boolean countsForSteering() {
        return this.kind == Kind.STEERING_WHEEL;
    }

    public boolean countsForTrackDrive() {
        return this.kind == Kind.TRACK;
    }

    public ObbUnit withKey(String newKey) {
        return new ObbUnit(newKey, this.health, this.av, this.kind, this.left, this.bone);
    }

    // NaN when the box did not author `av` and must use the part's own `armor` block.
    public boolean hasOwnArmor() {
        return !Double.isNaN(this.av);
    }

    @Nullable
    public static Kind kindByName(String name) {
        if (name == null) {
            return null;
        }
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("track")) {
            return Kind.TRACK;
        }
        if (lower.contains("wheel") || lower.contains("tire") || lower.contains("tyre")) {
            return lower.contains("steer") ? Kind.STEERING_WHEEL : Kind.WHEEL;
        }
        return null;
    }
}
