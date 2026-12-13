package com.cmhh.haloomnimotive.mixin;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.entity.client.SeatCameraAnchor;
import com.cmhh.haloomnimotive.entity.client.VehicleVision;

import net.minecraft.client.Camera;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Advanced camera for vehicle riders (SeatDef's "advanced third-person", see docs/m12datasample.md), plus
// the `vision` view glide (VehicleVision: a seat's "default" view + "smooth time").
//
// Third person: MC's own detached-BACK camera already orbits the local entity's eye as the rotation center
// at a retreat distance - we just re-point that center at the seat's configured "anchor" (a vehicle-local
// point) at its configured "distance", and additionally bank/pitch the view WITH the vehicle (bolted to the
// chassis, like the first-person tilt) so corners/hills are felt. The rider's avatar stays seated.
//
// View glide: when a mount / dismount / seat change switches the camera TYPE the two views would pop. While
// a glide runs, the camera POSITION travels from the pose it had on the last frame of the old view to the
// pose of the new one (the rotation is the same look direction in both views, so the dolly is the whole
// effect). CameraMixin therefore owns both the first-person eye point and the chase point.
@Mixin(Camera.class)
public abstract class CameraMixin {

    // Tilt signs - keep in sync with HaloOmniMotiveClient.FP_TILT_PITCH / FP_TILT_ROLL (nose up / lean
    // bank directions). Camera.setRotation applies the roll as Quaternionf.rotationYXZ(..., -roll), so the
    // roll sign is NEGATIVE for the view to bank WITH the model's Z(+visualRoll). Flip only after checking
    // against the rendered body, not the other way round.
    private static final float TP_TILT_PITCH = -0.25f;
    private static final float TP_TILT_ROLL = -0.25f;

    @Shadow
    private float yRot;

    @Shadow
    private float xRot;

    @Shadow
    private float roll;

    @Shadow
    private Vec3 position;

    @Shadow
    protected abstract void setRotation(float yRot, float xRot, float roll);

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    // Remember where the camera ENDED the previous frame (at setup HEAD `pos` still holds last frame's
    // final value, before this frame's setup overwrites it). A `vision` glide starts from exactly that.
    @Inject(method = "setup", at = @At("HEAD"))
    private void haloomnimotive$rememberPose(BlockGetter level, Entity entity, boolean detached,
                                             boolean thirdPersonReverse, float partialTick, CallbackInfo ci) {
        VehicleVision.noteCameraPose(this.position);
    }

    @Inject(method = "setup", at = @At("TAIL"))
    private void haloomnimotive$vehicleCamera(BlockGetter level, Entity entity, boolean detached,
                                              boolean thirdPersonReverse, float partialTick, CallbackInfo ci) {
        float progress = VehicleVision.blendProgress(partialTick);
        boolean gliding = !Float.isNaN(progress);
        Vec3 from = gliding ? VehicleVision.blendFromPoint() : null;
        LocalPlayer player = entity instanceof LocalPlayer p ? p : null;
        VehicleWheelEntity vehicle = player != null && player.getVehicle() instanceof VehicleWheelEntity v ? v : null;

        if (vehicle == null) {
            // On foot (a dismount glide): the target is whatever view vanilla has just built.
            if (player != null && from != null) {
                this.haloomnimotive$moveTo(from.lerp(this.position, progress));
            }
            return;
        }
        if (!detached) {
            if (from == null) {
                return; // plain first person: the seat anchor + the angle event own the camera
            }
            Vec3 eye = VehicleVision.firstPersonPoint(vehicle, player, partialTick);
            if (eye != null) {
                this.haloomnimotive$moveTo(from.lerp(eye, progress));
            }
            return;
        }
        if (thirdPersonReverse) {
            return; // the reversed third person is vanilla's; we only own first person and BACK
        }
        Vec3 chase = this.haloomnimotive$chasePose(level, entity, vehicle, player, partialTick);
        if (chase == null) {
            // The seat declares no advanced third person (every m12 PASSENGER seat: only the driver seat carries
            // `advanced third-person offset`). Vanilla's own chase pose - which `this.position` holds right after
            // setup - is the target for this frame. It still has to be GLIDED to: bailing out here is what made
            // boarding any other seat pop the camera instead of travelling there.
            if (from != null) {
                this.haloomnimotive$moveTo(from.lerp(this.position, progress));
            }
            return;
        }
        // Tilt with the vehicle (keep the base yaw from MC's own view handling): banking/pitching the view
        // with the chassis makes corners and hills felt, like the first-person tilt. A stabilised turret
        // view opts out: the sight stays level in world space. CAMERA tilt, not the raw visual one: a
        // tip-over spins the hull a full 360 degrees and the view must not go with it.
        boolean stabilized = SeatCameraAnchor.isStabilized(vehicle, entity);
        float pitch = stabilized ? this.xRot : this.xRot + TP_TILT_PITCH * vehicle.getCameraPitch(partialTick);
        float tiltRoll = stabilized ? this.roll : this.roll + TP_TILT_ROLL * vehicle.getCameraRoll(partialTick);
        this.setRotation(this.yRot, pitch, tiltRoll);
        if (from != null) {
            chase = from.lerp(chase, progress); // a view glide that is still travelling
        }
        this.haloomnimotive$moveTo(chase);
    }

    private void haloomnimotive$moveTo(Vec3 point) {
        this.setPosition(point.x, point.y, point.z);
    }

    // The advanced third-person pose: the anchor at the seat's distance along the current view, pulled in
    // front of terrain/walls so the chase camera cannot sit inside blocks. Null when the seat declares no
    // advanced third person.
    private Vec3 haloomnimotive$chasePose(BlockGetter level, Entity entity, VehicleWheelEntity vehicle,
                                          LocalPlayer player, float partialTick) {
        Vec3 anchor = SeatCameraAnchor.thirdPersonWorld(vehicle, player, partialTick);
        double distance = SeatCameraAnchor.thirdPersonDistance(vehicle, player);
        if (anchor == null || distance <= 0.0) {
            anchor = vehicle.thirdPersonCameraAnchor(player, partialTick);
            distance = vehicle.thirdPersonCameraDistance(player);
            if (anchor == null || distance <= 0.0) {
                return null;
            }
        }
        double yawRad = Math.toRadians(this.yRot);
        double pitchRad = Math.toRadians(this.xRot);
        Vec3 look = new Vec3(-Math.sin(yawRad) * Math.cos(pitchRad), -Math.sin(pitchRad),
                Math.cos(yawRad) * Math.cos(pitchRad));
        Vec3 target = anchor.add(look.scale(-distance));
        BlockHitResult hit = level.clip(new ClipContext(anchor, target,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        if (hit.getType() != HitResult.Type.MISS) {
            // Leave a small skin of separation so the camera's near plane does not clip into the surface.
            target = hit.getLocation().add(look.scale(0.25));
        }
        return target;
    }
}
