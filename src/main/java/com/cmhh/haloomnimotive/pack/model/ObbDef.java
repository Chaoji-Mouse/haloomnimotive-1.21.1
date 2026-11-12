package com.cmhh.haloomnimotive.pack.model;

import javax.annotation.Nullable;

import net.minecraft.world.phys.Vec3;

// One authored OBB (oriented bounding box) from an `obb` array in a base / slot / part JSON:
// {"position":[x,y,z], "size":[x,y,z], "bone":"turret"}. `position` is the box CENTRE and `size` the
// FULL length on each axis, in blocks. The frame depends on WHERE the entry lives (see
// PackManager.resolve):
//   - chassis-body + chassis-slot entries: vehicle-local (same frame as the chassis `passenger`
//     offsets: x = right, y = up from the entity origin, z = front);
//   - PART entries: relative to the part's BINDING BONE pivot (x/y/z still vehicle-aligned), so one
//     wheel entry lands on every wheel bone and a turret entry orbits the turret pivot.
// The box rotates with the vehicle body (yaw + terrain/G tilt) - see OrientedBox for the world math.
//
// The optional `bone` key names the JOINT this box follows, parsed into `joint`. NB: the name clashes
// with the chassis catalog's `bone` (AttachmentDef.bone = the BINDING bone) - they sit at different
// nesting levels (`attachments.<tag>.bone` vs `obb[i].bone`) and mean different things. Accepted
// values:
//   - "turret": the box takes the turret's horizontal (yaw) rotation;
//   - "barrel": the box takes the barrel's vertical (pitch) rotation and then the turret's yaw
//     (chassis -> turret -> barrel);
//   - anything else: no joint rotation, the box only follows the body.
// ABSENT `bone` is auto-inferred from the part mounted in that slot:
//   - a weapon part (non-empty `weapon`) -> "barrel";
//   - a mount/part offering child slots (non-empty `attachments`) -> "turret";
//   - a static accessory/wheel -> no joint (body only).
// Slot-level OBBs infer the same way from the part mounted in the slot; chassis-body OBBs stay fixed.
// Optional PER-BOX armour overrides, used by the armour model to give each unit its own durability
// (`{"position":..., "av":1, "health":20}` on each track segment / tire):
//   - `av`: this box's armour value (AV) for every face, overriding the part's `armor` block. NaN = inherit;
//   - `health`: this box's own HP, i.e. the box is an independent ARMOUR UNIT. 0 = inherit the part's
//     `health` and stay a plain part box.
public record ObbDef(Vec3 center, Vec3 size, @Nullable String joint, double av, double health) {

    public Vec3 halfExtents() {
        return new Vec3(this.size.x / 2.0, this.size.y / 2.0, this.size.z / 2.0);
    }
}
