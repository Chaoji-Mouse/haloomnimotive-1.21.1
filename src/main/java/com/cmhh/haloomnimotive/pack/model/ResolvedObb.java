package com.cmhh.haloomnimotive.pack.model;

import javax.annotation.Nullable;

import net.minecraft.world.phys.Vec3;

// A RESOLVED OBB: an authored ObbDef with its bone anchoring already baked into `center`, plus the
// joint pivots the box has to rotate about. Produced only by PackManager.resolve; consumed by
// OrientedBox (the world math) and the two box builders (VehicleWheelEntity.updateObbState and the
// F3+B wireframe in HaloOmniMotiveClient).
//
// `center` (box centre) and `size` (FULL length per axis) keep the authored meaning, in blocks, and
// are VEHICLE-LOCAL - the same frame as the chassis `passenger` offsets (+x right, +y up, +z front).
// The pivots are vehicle-local too.
//
// The pivots encode which joint rotation the box takes (see OrientedBox.of):
//   - turretPivot == null                     -> no joint: the box follows the body only;
//   - turretPivot != null, barrelPivot == null -> yaw about turretPivot;
//   - both != null                            -> pitch about barrelPivot, THEN yaw about turretPivot
//                                                (chassis -> turret -> barrel).
public record ResolvedObb(Vec3 center, Vec3 size, @Nullable Vec3 turretPivot, @Nullable Vec3 barrelPivot) {

    // No joint: used by chassis-body / chassis-slot boxes and by part boxes with no `bone` key. The
    // caller has already baked the bone anchor into `center`.
    public static ResolvedObb plain(Vec3 center, Vec3 size) {
        return new ResolvedObb(center, size, null, null);
    }

    // Follows the turret ring (JSON `"bone":"turret"`); `anchor` is the part's binding-bone pivot,
    // which is also the turret's rotation centre (the render layer aligns the part root pivot onto it).
    public static ResolvedObb turretJoint(ObbDef def, Vec3 anchor) {
        return new ResolvedObb(anchor.add(def.center()), def.size(), anchor, null);
    }

    // Follows the barrel (JSON `"bone":"barrel"`): pitch about `barrelPivot`, then the turret's yaw
    // about `anchor`.
    public static ResolvedObb barrelJoint(ObbDef def, Vec3 anchor, Vec3 barrelPivot) {
        return new ResolvedObb(anchor.add(def.center()), def.size(), anchor, barrelPivot);
    }

    public Vec3 halfExtents() {
        return new Vec3(this.size.x / 2.0, this.size.y / 2.0, this.size.z / 2.0);
    }
}
