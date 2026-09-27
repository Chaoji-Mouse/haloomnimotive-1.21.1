package com.cmhh.haloomnimotive.pack.model;

import javax.annotation.Nullable;

import net.minecraft.world.phys.Vec3;

// A weapon turret part's camera/view rig, from the part file's top-level `view` object (e.g.
// <pack>/data/attachments/turret/m41hmg.json). All coordinates are relative to the TURRET's own
// origin (its model top-level pivot, which the renderer aligns onto the chassis mount bone):
//   first-person offset: { position, canzoom, zoom distance, axial rotation, axial yaw, axial pitch }
//     - position   = camera eye relative to the turret origin
//     - axial rotation/axial yaw/axial pitch = the two-axis camera rig (camera -> pitch -> yaw),
//       pivots in turret-local units (see client SeatCameraAnchor)
//   third-person offset: { anchor, distance }  - orbit centre (turret-local) + retreat distance
public record TurretView(
        @Nullable Vec3 cameraOffset,
        boolean canZoom,
        double zoomDistance,
        boolean axialRotation,
        @Nullable Vec3 axialYaw,
        @Nullable Vec3 axialPitch,
        @Nullable Vec3 thirdPersonAnchor,
        double thirdPersonDistance) {
}
