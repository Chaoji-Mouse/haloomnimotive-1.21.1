package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.pack.model.AttachmentDef;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;
import com.cmhh.haloomnimotive.pack.model.SeatDef;
import com.cmhh.haloomnimotive.pack.model.TurretView;
import com.cmhh.haloomnimotive.pack.model.WeaponMount;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;

import java.util.HashMap;
import java.util.Map;

// Client-only resolver for a GUNNER's camera when the mounted turret part declares a `view` rig
// (TurretView, coordinates relative to the TURRET's own origin). The turret origin is pinned to the
// chassis mount bone (the catalog AttachmentDef.bone pivot of the equipped weapon part), then:
//   first person: the view's "first-person offset" is composed as camera -> pitch -> yaw (axial rig,
//                 or just a yaw-following point when no axial rig), added to the mount and rotated to
//                 world with the vehicle;
//   third person: the view's anchor orbits with the turret yaw at the view's distance.
// Chassis-level seats (e.g. the driver cockpit) and seats without a turret part return null - callers
// then keep their existing vehicle-local anchors unchanged.
public final class SeatCameraAnchor {
    // Tunables: signs follow the turret aim (TurretPartAnimation / updateTurretState) - flip in-game if
    // a direction is reversed. UNIT_SCALE maps model units to vehicle-local blocks (part alignment uses
    // /16; tweak if the camera sits off the visible turret).
    private static final float YAW_SIGN = -1.0f;
    private static final float PITCH_SIGN = 1.0f;
    private static final float UNIT_SCALE = 1.0f / 16.0f;

    private SeatCameraAnchor() {
    }

    // World-space eye point for a gunner's advanced FIRST-person camera (turret `view`), or null to use
    // the caller's legacy anchor. Client/render-thread only.
    public static Vec3 firstPersonWorld(VehicleWheelEntity vehicle, Entity rider, float partialTick) {
        SeatDef seat = vehicle.seatDefOf(rider);
        if (seat == null || seat.turretIndex() < 0) {
            return null; // chassis-level seats (driver cockpit) keep the old anchor
        }
        TurretView view = turretView(vehicle, seat.turretIndex());
        if (view == null || view.cameraOffset() == null) {
            return null;
        }
        Vec3 mount = mountLocal(vehicle, seat.turretIndex());
        if (mount == null) {
            return null;
        }
        float yaw = vehicle.getTurretYaw(seat.turretIndex(), partialTick);
        float pitch = vehicle.getBarrelPitch(seat.turretIndex(), partialTick);
        return toWorld(vehicle, mount.add(turretLocalPoint(view, yaw, pitch)));
    }

    // A rig point (TurretView.cameraOffset, coordinates in the TURRET's own frame) transformed by the
    // turret's current aim into a vehicle-local displacement from the turret origin. Byte-identical to
    // the server's VehicleWheelEntity.turretLocalPoint (same axial chain camera -> pitch -> yaw and same
    // sign constants), so any consumer that also starts from the seat origin reproduces the server
    // muzzle/eye exactly. Shared by the first-person eye (view rig) and the gunner crosshair (muzzle rig).
    public static Vec3 turretLocalPoint(TurretView rig, float yawDeg, float pitchDeg) {
        Vec3 point = rig.cameraOffset();
        if (point == null) {
            return Vec3.ZERO; // callers guard; defensive so the pivot math below stays type-safe
        }
        Vec3 yawPivot = rig.axialYaw();
        Vec3 pitchPivot = rig.axialPitch();
        if (rig.axialRotation() && yawPivot != null && pitchPivot != null) {
            // camera -> pitch -> yaw, all turret-local.
            Vec3 cameraRel = point.subtract(pitchPivot);
            Vec3 atPitch = rotX(cameraRel, PITCH_SIGN * pitchDeg);
            Vec3 pitchRel = pitchPivot.subtract(yawPivot);
            return yawPivot.add(rotY(pitchRel.add(atPitch), YAW_SIGN * yawDeg));
        }
        // No axial rig: the point simply follows the turret's yaw.
        return rotY(point, YAW_SIGN * yawDeg);
    }

    // World-space orbit centre for a gunner's advanced THIRD-person camera (turret `view`), or null.
    public static Vec3 thirdPersonWorld(VehicleWheelEntity vehicle, Entity rider, float partialTick) {
        SeatDef seat = vehicle.seatDefOf(rider);
        if (seat == null || seat.turretIndex() < 0) {
            return null;
        }
        TurretView view = turretView(vehicle, seat.turretIndex());
        if (view == null || view.thirdPersonAnchor() == null) {
            return null;
        }
        Vec3 mount = mountLocal(vehicle, seat.turretIndex());
        if (mount == null) {
            return null;
        }
        Vec3 anchor = rotY(view.thirdPersonAnchor(), YAW_SIGN * vehicle.getTurretYaw(seat.turretIndex(), partialTick));
        // The third-person anchor is recomputed every RENDER frame, so interpolate the vehicle pose
        // with the frame partial tick - otherwise a moving vehicle steps the anchor once per tick and
        // the camera visibly shudders (the first-person anchor moves the avatar per-tick instead and
        // doesn't need this).
        Vec3 world = toWorldInterp(vehicle, mount.add(anchor), partialTick);
        // ROLLED OVER: the orbit centre falls back to the vehicle ORIGIN, blended (see
        // VehicleWheelEntity.cameraRolledBlend) so the view travels there instead of snapping.
        float blend = vehicle.cameraRolledBlend(partialTick);
        if (blend <= 0.0f) {
            return world;
        }
        return world.lerp(toWorldInterp(vehicle, Vec3.ZERO, partialTick), blend);
    }

    // Retreat distance for the gunner's third-person camera (-1 when the turret has no third view).
    public static double thirdPersonDistance(VehicleWheelEntity vehicle, Entity rider) {
        SeatDef seat = vehicle.seatDefOf(rider);
        if (seat == null || seat.turretIndex() < 0) {
            return -1.0;
        }
        TurretView view = turretView(vehicle, seat.turretIndex());
        return view == null ? -1.0 : view.thirdPersonDistance() + 2.0 * vehicle.cameraRolledBlend(1.0f);
    }

    // True when the turret the rider mans declares a stabilised sight (`view.stabilizer`). The camera
    // code uses this to skip the chassis tilt / driver speed-follow effects, and the server uses the same
    // field to cancel hull yaw before slewing the turret.
    public static boolean isStabilized(VehicleWheelEntity vehicle, Entity rider) {
        SeatDef seat = vehicle.seatDefOf(rider);
        if (seat == null || seat.turretIndex() < 0) {
            return false;
        }
        TurretView view = turretView(vehicle, seat.turretIndex());
        return view != null && view.stabilizer();
    }

    // --- helpers ---

    // The resolved weapon station for a turret slot (chassis slot + mount + weapon), or null.
    // This is the single lookup the runtime should use for EFFECTIVE view/muzzle/crosshair data:
    // each field is already merged child-first by PackManager.resolve.
    public static WeaponMount weaponMountFor(VehicleWheelEntity vehicle, int slotIndex) {
        ResolvedVehicle resolved = vehicle.getResolvedVehicle();
        return resolved == null ? null : resolved.weaponMountForSlot(slotIndex);
    }

    // The part whose gun-facing data a turret slot should use (the child weapon when present, else the
    // mount itself for legacy parts). Public for consumers that only need the part (e.g. its model).
    public static PartAppearance weaponPartFor(VehicleWheelEntity vehicle, int slotIndex) {
        WeaponMount mount = weaponMountFor(vehicle, slotIndex);
        if (mount == null || mount.weapons().isEmpty()) {
            return null;
        }
        int selected = vehicle.selectedWeaponIndex(slotIndex, mount.weapons().size());
        return mount.entry(selected).part();
    }

    private static TurretView turretView(VehicleWheelEntity vehicle, int slotIndex) {
        WeaponMount mount = weaponMountFor(vehicle, slotIndex);
        if (mount == null || mount.weapons().isEmpty()) {
            return mount == null ? null : mount.view();
        }
        int selected = vehicle.selectedWeaponIndex(slotIndex, mount.weapons().size());
        return mount.entry(selected).view();
    }

    // World muzzle (barrel-tip) point for a weapon slot, computed in the TURRET's own frame: the chassis
    // mount bone pivot is the turret origin (muzzle/view coordinates are authored relative to it, NOT to
    // the gunner seat), plus the part's `muzzle` rig at the interpolated turret aim, rotated to the world.
    // Client-only (needs the baked base model for the mount pivot). Used by the projected crosshair and by
    // the aim the client sends the server (VehicleWheelEntity fires from this point).
    public static Vec3 muzzleWorld(VehicleWheelEntity vehicle, int slotIndex, TurretView muzzleRig, float partialTick) {
        if (muzzleRig == null || muzzleRig.cameraOffset() == null) {
            return null;
        }
        Vec3 mount = mountLocal(vehicle, slotIndex);
        if (mount == null) {
            return null;
        }
        float yaw = vehicle.getTurretYaw(slotIndex, partialTick);
        float pitch = vehicle.getBarrelPitch(slotIndex, partialTick);
        Vec3 local = mount.add(turretLocalPoint(muzzleRig, yaw, pitch));
        return toWorldInterp(vehicle, local, partialTick);
    }

    // The turret's ACTUAL world aim direction - where the barrel points right now - built from the synced
    // turret yaw (degrees relative to the chassis) and barrel pitch, then transformed through the chassis's
    // rendered pitch/roll. The hull tilt must be included: the turret is mounted on the hull, so the same
    // chassis-local pitch points up/down a slope in world space. This is what rounds follow and what the
    // projected crosshair predicts.
    public static Vec3 turretAimDirection(VehicleWheelEntity vehicle, int slotIndex, float partialTick) {
        float turretYaw = vehicle.getTurretYaw(slotIndex, partialTick);
        float pitch = vehicle.getBarrelPitch(slotIndex, partialTick);
        double y = Math.toRadians(turretYaw);
        double p = Math.toRadians(pitch);
        Vec3 local = new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
        Vec3 tilted = vehicle.tiltRigLocal(local, partialTick);
        float worldYaw = Mth.rotLerp(partialTick, vehicle.yRotO, vehicle.getYRot());
        return tilted.yRot(-worldYaw * (float) (Math.PI / 180.0));
    }

    // The chassis mount bone pivot (the turret's origin in vehicle-local blocks) for a weapon slot.
    // Cached per (base model, mount bone): the pivot comes straight out of the baked model and never
    // changes, so the camera/muzzle resolve it once instead of re-walking the GeckoLib bone tree every
    // render frame (the gunner crosshair calls this several times per frame).
    private static final Map<String, Vec3> MOUNT_PIVOT_CACHE = new HashMap<>();

    private static Vec3 mountLocal(VehicleWheelEntity vehicle, int slotIndex) {
        ResolvedVehicle resolved = vehicle.getResolvedVehicle();
        WeaponMount mount = resolved == null ? null : resolved.weaponMountForSlot(slotIndex);
        PartAppearance part = mount == null ? null : mount.mount();
        if (resolved == null || part == null || part.tag() == null) {
            return null;
        }
        AttachmentDef def = resolved.base().attachments().get(part.tag());
        if (def == null || def.bone() == null) {
            return null;
        }
        double modelScale = resolved.base().modelScale() > 0.0
                ? resolved.base().modelScale() : UNIT_SCALE;
        String key = vehicle.getModelLocation() + "/" + def.bone() + "/" + modelScale;
        Vec3 cached = MOUNT_PIVOT_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        BakedGeoModel base = GeckoLibCache.getBakedModels().get(vehicle.getModelLocation());
        if (base == null) {
            return null;
        }
        GeoBone mountBone = findInBaked(base, def.bone());
        if (mountBone == null) {
            return null;
        }
        // The renderer draws the model rotated by (180 - yaw) while seat/vehicle-local coordinates use
        // -yaw, so model X/Z are sign-flipped in the vehicle frame (only the y axis matches). Without
        // the flip the mount (and the whole turret camera rig) would sit ~2x the pivot offset forward.
        Vec3 pivot = new Vec3(-mountBone.getPivotX(), mountBone.getPivotY(), -mountBone.getPivotZ()).scale(modelScale);
        MOUNT_PIVOT_CACHE.put(key, pivot);
        return pivot;
    }

    private static GeoBone findInBaked(BakedGeoModel baked, String name) {
        for (GeoBone root : baked.topLevelBones()) {
            GeoBone found = findBone(root, name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static GeoBone findBone(GeoBone root, String name) {
        if (root.getName().equals(name)) {
            return root;
        }
        for (GeoBone child : root.getChildBones()) {
            GeoBone found = findBone(child, name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    // Rotation about Y by `deg` (MC yaw convention, same handedness as Vec3.yRot).
    private static Vec3 rotY(Vec3 v, float deg) {
        return v.yRot((float) Math.toRadians(deg));
    }

    // Rotation about X by `deg` (right-hand: +deg tips the -Z/forward end upward).
    private static Vec3 rotX(Vec3 v, float deg) {
        double r = Math.toRadians(deg);
        double c = Math.cos(r);
        double s = Math.sin(r);
        return new Vec3(v.x, v.y * c - v.z * s, v.y * s + v.z * c);
    }

    // Vehicle-local -> world: apply the chassis's visual pitch/roll FIRST (the rig is rigidly attached
    // to the body), then the vehicle yaw + position (existing seat-offset convention).
    private static Vec3 toWorld(VehicleWheelEntity vehicle, Vec3 local) {
        Vec3 tilted = vehicle.tiltRigLocal(local, 1.0f);
        Vec3 rotated = tilted.yRot((float) Math.toRadians(-vehicle.getYRot()));
        return rotated.add(vehicle.getX(), vehicle.getY() + vehicle.suspensionOffsetYAt(1.0f), vehicle.getZ());
    }

    // Vehicle-local -> world with the frame's partial tick interpolated over the vehicle's pose (like
    // VehicleWheelEntity.thirdPersonCameraAnchor), so per-frame camera anchors don't step with the
    // entity tick. Public for the gunner crosshair's muzzle origin.
    public static Vec3 toWorldInterp(VehicleWheelEntity vehicle, Vec3 local, float partialTick) {
        double px = Mth.lerp(partialTick, vehicle.xo, vehicle.getX());
        double py = Mth.lerp(partialTick, vehicle.yo, vehicle.getY()) + vehicle.suspensionOffsetYAt(partialTick);
        double pz = Mth.lerp(partialTick, vehicle.zo, vehicle.getZ());
        float yaw = Mth.rotLerp(partialTick, vehicle.yRotO, vehicle.getYRot());
        Vec3 rotated = vehicle.tiltRigLocal(local, partialTick)
                .yRot((float) Math.toRadians(-yaw));
        return rotated.add(px, py, pz);
    }
}
