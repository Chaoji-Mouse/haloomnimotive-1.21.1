package com.cmhh.haloomnimotive.pack.model;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.world.phys.Vec3;

// One mountable seat of a chassis's `passenger` list (see docs/m12datasample.md): a local offset in
// the vehicle's frame (x lateral / y height / z longitudinal, +z = forward), whether the seat is the
// driver seat, the attachment tags that remove the seat (`incompatible`) or are required for it
// (`prerequisites`), an optional yaw arc the seated rider's look is clamped to, and two optional
// "advanced" camera bindings (client-side, no mixin):
// - advanced first-person: the rider no longer looks from their own eye in first person - the camera
//   is anchored to the vehicle at `cameraOffset` (a vehicle-local point, given relative to the model's
//   base bone) and tilts with the vehicle.
// - advanced third-person (back view only): `thirdPersonAnchor` is the rotation center (the point the
//   back camera orbits = the local avatar's eye) and `thirdPersonDistance` is the distance from that
//   center to the camera. Under MC's own detached-back-camera mechanics this means moving the local
//   avatar to sit at the anchor and setting the retreat distance.
// - turretIndex: the chassis weapon-slot (attachment `index`) this seat's rider operates; -1 = this
//   seat operates no weapon (see AttachmentDef.index / VehicleWheelEntity.updateWeapons).
// - axialRotation + axialYaw + axialPitch: a two-axis camera rig for an advanced first-person seat
//   (declared inside its "advanced first-person offset"). The camera follows the mounted turret as a
//   "camera -> pitch pivot -> yaw pivot" chain: the camera offset swings around the pitch pivot, the
//   whole pitch rig orbits the yaw pivot, both with the synced turret aim (see SeatCameraAnchor).
//   axialYaw/axialPitch are vehicle-local points (default vehicle origin when absent).
public record SeatDef(
        double x,
        double y,
        double z,
        boolean driver,
        List<String> incompatible,
        List<String> prerequisites,
        @Nullable Double yawMin,
        @Nullable Double yawMax,
        boolean advancedFirstPerson,
        @Nullable Vec3 cameraOffset,
        boolean advancedThirdPerson,
        @Nullable Vec3 thirdPersonAnchor,
        double thirdPersonDistance,
        int turretIndex,
        boolean axialRotation,
        @Nullable Vec3 axialYaw,
        @Nullable Vec3 axialPitch,
        // `vision`: the view this seat puts its rider into when they sit down - the "default" view
        // (`"TP"` = third person back, `"FP"` = first person) and `smooth time`, the seconds the camera
        // takes to travel from the view the rider was already in to that one. Null `visionDefault` = the
        // seat does not touch the rider's view (old packs, and every seat but the one that asks for it).
        @Nullable String visionDefault,
        double visionSmoothTime,
        // `animation`: the PLAYER animations this seat plays (PlayerAnimator): get in / get out / idle and the
        // two steering clips, plus the way the rider's body faces during the get-in / get-out clip. NONE = the
        // seat plays nothing and the rider keeps the vanilla pose.
        PlayerAnimationDef animation) {

    // Legacy single-driver fallback for a chassis with no `passenger` data: the pre-seats hardcoded
    // driver seat at the m12 cabin (left side, near center; see VehicleWheelEntity).
    public static final SeatDef DRIVER_DEFAULT = new SeatDef(0.5, 0.9, 0.0, true, List.of(), List.of(),
            null, null, false, null, false, null, 4.0, -1, false, null, null, null, 0.0,
            PlayerAnimationDef.NONE);

    // Whether this seat plays any player animation at all.
    public boolean hasPlayerAnimation() {
        return this.animation.hasAny();
    }

    // Whether this seat imposes a default view on its rider at all.
    public boolean hasVision() {
        return this.visionDefault != null;
    }

    // The view this seat asks for: true = third person (back), false = first person. Only meaningful when
    // `hasVision()`; anything else than "TP" is parsed as first person.
    public boolean visionThirdPerson() {
        return "TP".equals(this.visionDefault);
    }

    // Whether this seat binds the first-person camera to its own vehicle-local point.
    public boolean hasAdvancedFirstPerson() {
        return this.advancedFirstPerson && this.cameraOffset != null;
    }

    // Whether this seat binds the third-person back camera to its own anchor + distance.
    public boolean hasAdvancedThirdPerson() {
        return this.advancedThirdPerson && this.thirdPersonAnchor != null;
    }

    // Whether a rider seated here may only look within a yaw arc (degrees, MC yaw convention).
    public boolean hasYawRange() {
        return this.yawMin != null && this.yawMax != null;
    }

    // True when a yaw RELATIVE TO THE VEHICLE'S FORWARD (0 = straight ahead, 180 = straight back),
    // already normalized to [-180, 180], is inside the allowed arc. When yawMax < yawMin the allowed arc
    // wraps through ±180 = the "back half" (from min increasing through 180/-180 to max); otherwise it is
    // the plain closed interval [min, max].
    public boolean allowsYaw(double relativeYaw) {
        Double minBoxed = this.yawMin;
        Double maxBoxed = this.yawMax;
        if (minBoxed == null || maxBoxed == null) {
            return true;
        }
        double min = minBoxed;
        double max = maxBoxed;
        if (min <= max) {
            return relativeYaw >= min && relativeYaw <= max;
        }
        return relativeYaw >= min || relativeYaw <= max;
    }

    // Clamp a yaw RELATIVE TO THE VEHICLE'S FORWARD into this seat's allowed arc, snapping to the nearer
    // boundary. Unchanged when the seat has no yaw range. The caller adds/removes the vehicle yaw.
    public double clampYaw(double relativeYaw) {
        Double minBoxed = this.yawMin;
        Double maxBoxed = this.yawMax;
        if (minBoxed == null || maxBoxed == null) {
            return relativeYaw;
        }
        double min = minBoxed;
        double max = maxBoxed;
        double a = wrap180(relativeYaw);
        if (this.allowsYaw(a)) {
            return a;
        }
        double toMin = angularDistance(a, min);
        double toMax = angularDistance(a, max);
        return toMin <= toMax ? min : max;
    }

    // Wrap an angle into [-180, 180].
    private static double wrap180(double deg) {
        double a = deg % 360.0;
        if (a < -180.0) {
            a += 360.0;
        } else if (a > 180.0) {
            a -= 360.0;
        }
        return a;
    }

    // Shortest angular distance between two yaw angles (degrees).
    private static double angularDistance(double a, double b) {
        return Math.abs(wrap180(b - a));
    }
}
