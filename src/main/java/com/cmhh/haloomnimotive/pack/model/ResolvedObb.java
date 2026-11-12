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
//
// `stationIndex` is the chassis-slot `index` of the WEAPON STATION this box belongs to (-1 = no joint).
// Each station aims on its own (VehicleWheelEntity.turretAims, one per index), so a box must read ITS
// station's angles - using the vehicle's single synced yaw/pitch made a box on one mount swing with a
// different mount's turret.
//
// `partKey` names the equipped part this box belongs to (a key of ResolvedVehicle.equippedParts), or
// null for the bare HULL (the chassis-body box). Together with `armor` it drives the armour model
// (see ArmorSet / ArmorMath): the hit's ap-vs-av multiplier comes from the struck FACE of THIS value, and
// the box may soak at most `av * 10` points of one hit before the rest lands on the hull and the part.
public record ResolvedObb(Vec3 center, Vec3 size, @Nullable Vec3 turretPivot, @Nullable Vec3 barrelPivot,
        int stationIndex, @Nullable String partKey, ArmorSet armor, @Nullable ObbUnit unit) {

    // No joint: used by chassis-body boxes and by part boxes with no `bone` key. The caller has already
    // baked the bone anchor into `center`, and must attach the part identity with part(...) below.
    public static ResolvedObb plain(Vec3 center, Vec3 size) {
        return new ResolvedObb(center, size, null, null, -1, null, ArmorSet.NONE, null);
    }

    // Follows the turret ring (JSON `"bone":"turret"`); `anchor` is the part's binding-bone pivot,
    // which is also the turret's rotation centre (the render layer aligns the part root pivot onto it).
    public static ResolvedObb turretJoint(ObbDef def, Vec3 anchor, int stationIndex) {
        return new ResolvedObb(anchor.add(def.center()), def.size(), anchor, null, stationIndex, null, ArmorSet.NONE,
                null);
    }

    // Follows the barrel (JSON `"bone":"barrel"`): pitch about `barrelPivot`, then the turret's yaw
    // about `anchor`.
    public static ResolvedObb barrelJoint(ObbDef def, Vec3 anchor, Vec3 barrelPivot, int stationIndex) {
        return new ResolvedObb(anchor.add(def.center()), def.size(), anchor, barrelPivot, stationIndex,
                null, ArmorSet.NONE, null);
    }

    // Attach the owning part (null = the bare hull) and its armour. Chained by PackManager so the many
    // construction paths do not have to thread two more arguments through every factory.
    public ResolvedObb part(@Nullable String partKey, ArmorSet armor) {
        return new ResolvedObb(this.center, this.size, this.turretPivot, this.barrelPivot, this.stationIndex,
                partKey, armor == null ? ArmorSet.NONE : armor, this.unit);
    }

    // Attach the armour UNIT this box belongs to (a tire, a tread segment); null = an ordinary box that
    // shares its part's single HP pool. See ObbUnit.
    public ResolvedObb unit(@Nullable ObbUnit newUnit) {
        return new ResolvedObb(this.center, this.size, this.turretPivot, this.barrelPivot, this.stationIndex,
                this.partKey, this.armor, newUnit);
    }

    public Vec3 halfExtents() {
        return new Vec3(this.size.x / 2.0, this.size.y / 2.0, this.size.z / 2.0);
    }
}
