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
//   stabilizer - true = a gyro-stabilised gunner sight: the view must not inherit the chassis's
//                speed-follow / pitch / roll / damage shake, and the turret holds its WORLD aim while the
//                hull yaws (the server compensates the hull yaw immediately instead of letting the turret
//                drift at yawspeed). The player's own mouse look still works; only chassis motion is
//                filtered out. Authored at the top level of `view` and whole-object with the rest of the
//                view rig (a weapon view without `stabilizer` turns it off, it does not inherit the mount).
//   screenCover - optional first-person HUD overlay (the sight housing/scope screen); its default/zoom
//                textures and stretch flags are described by ScreenCover. Null = no overlay.
//   hideHand   - true = do not render the first-person hand / held item while manning this view.
//   hideInventory - true = hide the player inventory HUD (hotbar, XP bar/level, selected item name) in
//                first person while manning this view.
//   zoomSound  - optional zoom-in/zoom-out one-shots, played on the RMB zoom edge.
public record TurretView(
        @Nullable Vec3 cameraOffset,
        boolean canZoom,
        double zoomDistance,
        boolean axialRotation,
        @Nullable Vec3 axialYaw,
        @Nullable Vec3 axialPitch,
        @Nullable Vec3 thirdPersonAnchor,
        double thirdPersonDistance,
        boolean stabilizer,
        boolean hideHand,
        boolean hideInventory,
        @Nullable ScreenCover screenCover,
        @Nullable ZoomSound zoomSound) {
}
