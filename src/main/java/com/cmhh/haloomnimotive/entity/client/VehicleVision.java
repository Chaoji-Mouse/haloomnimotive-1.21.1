package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.pack.model.SeatDef;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

// Client-side `vision` support (a seat field, see docs/m12datasample.md): `vision.default` is the view the
// seat puts its rider into when they sit down ("TP" = third person BACK, "FP" = first person), and
// `vision.smooth time` is how many seconds the camera takes to travel from the view the rider was already
// in to that one. Dismounting puts the rider back into the view they had before they boarded.
//
// The camera TYPE is switched immediately (that is the only way MC shows/hides the rider model); the SMOOTH
// part is a POSE glide that CameraMixin applies every frame: the camera position travels from the pose it
// had on the last frame of the old view to the pose of the new one (the mixin knows that pose, because it
// owns the chase camera and can ask for the first-person eye). That works for a mount from the ground, a
// mount from first person, a seat change and a dismount alike.
//
// A manual F5 wins: the mod only acts on mount, dismount and seat change, and a manual switch during a
// glide simply cancels it.
public final class VehicleVision {
    // Returned by blendProgress when no glide is running.
    public static final float NO_BLEND = Float.NaN;

    // Longest `smooth time` accepted (seconds), so a typo cannot leave the camera drifting for minutes.
    private static final double MAX_SMOOTH_SECONDS = 5.0;

    private static CameraType savedType;      // the rider's view before they boarded (null = not riding)
    private static Entity riddenVehicle;      // last tick's vehicle (null = on foot)
    private static int lastSeat = -1;         // seat index whose vision was last applied
    private static int lastSmoothTicks;       // that seat's smooth time, reused when restoring on dismount

    private static Vec3 blendFrom;            // world pose the running glide starts from
    private static int blendAge;              // ticks elapsed in the glide
    private static int blendLength;           // ticks the glide lasts (0 = none)
    private static CameraType blendTarget;    // the view the glide is heading for

    private static Vec3 lastCameraPose;       // the camera pose CameraMixin ended the previous frame with

    private VehicleVision() {
    }

    // Per client tick: notice mount / dismount / seat change and (re)apply the seat's view.
    public static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null) {
            forget();
            return;
        }
        // A manual F5 during a glide wins over the glide: drop it instead of fighting the new view.
        if (blending() && blendTarget != null && mc.options.getCameraType() != blendTarget) {
            blendLength = 0;
        }
        if (!(player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            if (savedType != null) {
                // Dismounted (or ejected): put the rider back into the view they had before boarding, and
                // glide the camera there from the pose it had while seated.
                CameraType restore = savedType;
                mc.options.setCameraType(restore);
                startBlend(lastSmoothTicks, restore);
                savedType = null;
            }
            forget();
            advance();
            return;
        }
        int seat = vehicle.seatIndexOf(player);
        if (vehicle != riddenVehicle) {
            // Boarding a vehicle: remember what the rider was looking through before, and drop any glide
            // left over from the dismount.
            blendLength = 0;
            savedType = mc.options.getCameraType();
            forget();
        }
        if (vehicle != riddenVehicle || seat != lastSeat) {
            riddenVehicle = vehicle;
            lastSeat = seat;
            applySeat(mc, vehicle);
        }
        advance();
    }

    // Eased 0..1 progress of the running glide, or NO_BLEND. The caller blends from `blendFromPoint()` to
    // the pose of the view it is drawing.
    public static float blendProgress(float partialTick) {
        if (blendLength <= 0 || blendAge >= blendLength || blendFrom == null) {
            return NO_BLEND;
        }
        float t = Mth.clamp((blendAge + partialTick) / blendLength, 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t); // smoothstep, matching the rest of the mod's easings
    }

    public static Vec3 blendFromPoint() {
        return blendFrom;
    }

    // World-space first-person eye point for a rider: the turret view rig when the manned turret provides
    // one, else the seat's "advanced first-person offset", else the rider's own eye. Interpolated by the
    // render partial tick, because the glide is evaluated once per FRAME.
    public static Vec3 firstPersonPoint(VehicleWheelEntity vehicle, Entity rider, float partialTick) {
        Vec3 eye = SeatCameraAnchor.firstPersonWorld(vehicle, rider, partialTick);
        if (eye == null) {
            eye = vehicle.firstPersonCameraAnchor(rider, partialTick);
        }
        if (eye == null) {
            eye = rider.getEyePosition(partialTick);
        }
        return eye;
    }

    // CameraMixin reports the position the camera ended every frame with. A glide starts from the pose the
    // camera had while the player was STILL in the old view, which is exactly this value.
    public static void noteCameraPose(Vec3 pose) {
        if (pose != null) {
            lastCameraPose = pose;
        }
    }

    // Apply a seat's `vision` to the rider's camera. No-op for a seat that declares none, and for a target
    // that is already active (then there is nothing to travel from).
    private static void applySeat(Minecraft mc, VehicleWheelEntity vehicle) {
        SeatDef seat = vehicle.seatDefOf(mc.player);
        if (seat == null || !seat.hasVision()) {
            lastSmoothTicks = 0;
            return;
        }
        lastSmoothTicks = smoothTicks(seat.visionSmoothTime());
        CameraType target = seat.visionThirdPerson() ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON;
        // Start the glide on EVERY mount and seat change, not only when the camera TYPE flips. Every m12 seat is
        // "TP", so boarding from a third-person view leaves the type unchanged - yet the seat's camera sits
        // somewhere else entirely, and without a glide the view snapped straight from the on-foot camera (or
        // from the previous seat) to the new one. The glide is a POSE lerp, so it is a no-op when the two poses
        // already coincide.
        startBlend(lastSmoothTicks, target);
        if (mc.options.getCameraType() != target) {
            mc.options.setCameraType(target);
        }
    }

    private static void startBlend(int ticks, CameraType target) {
        blendFrom = lastCameraPose;
        blendAge = 0;
        blendLength = Math.max(0, ticks);
        blendTarget = target;
    }

    private static boolean blending() {
        return blendLength > 0 && blendAge < blendLength;
    }

    private static void advance() {
        if (blendAge < blendLength) {
            blendAge++;
        }
    }

    private static void forget() {
        riddenVehicle = null;
        lastSeat = -1;
    }

    private static int smoothTicks(double seconds) {
        double clamped = Mth.clamp(seconds, 0.0, MAX_SMOOTH_SECONDS);
        return (int) Math.round(clamped * 20.0);
    }
}
