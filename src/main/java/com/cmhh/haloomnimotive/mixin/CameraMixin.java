package com.cmhh.haloomnimotive.mixin;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.entity.client.SeatCameraAnchor;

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

// Advanced third-person chase camera for vehicle riders (SeatDef's "advanced third-person", see
// docs/m12datasample.md). MC's own detached-BACK camera already orbits the local entity's eye as the
// rotation center at a retreat distance - we just re-point that center at the seat's configured "anchor"
// (a vehicle-local point) at its configured "distance", and additionally bank/pitch the view WITH the
// vehicle (bolted to the chassis, like the first-person tilt) so corners/hills are felt.
//
// Runs after MC's normal Camera.setup has chosen the view (its ComputeCameraAngles event and dolly
// already ran), and only affects the third-person BACK view: the rider's avatar stays seated at its
// seat (no avatar relocation). First person is NOT touched here (the client handles it via the avatar
// eye relocation + onComputeCameraAngles tilt instead).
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
    protected abstract void setRotation(float yRot, float xRot, float roll);

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "setup", at = @At("TAIL"))
    private void haloomnimotive$advancedThirdPerson(BlockGetter level, Entity entity,
                                                    boolean detached, boolean thirdPersonReverse,
                                                    float partialTick, CallbackInfo ci) {
        if (!detached || thirdPersonReverse) {
            return; // only the third-person BACK view
        }
        if (!(entity instanceof LocalPlayer)) {
            return;
        }
        if (!(entity.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            return;
        }
        // Gunner/turret third-person view (turret-local anchor, follows the turret yaw) when the turret
        // part provides one; otherwise fall back to the chassis-level "advanced third-person offset".
        Vec3 anchor = SeatCameraAnchor.thirdPersonWorld(vehicle, entity, partialTick);
        double distance = SeatCameraAnchor.thirdPersonDistance(vehicle, entity);
        if (anchor == null || distance <= 0.0) {
            anchor = vehicle.thirdPersonCameraAnchor(entity, partialTick);
            distance = vehicle.thirdPersonCameraDistance(entity);
            if (anchor == null || distance <= 0.0) {
                return;
            }
        }
        // Tilt with the vehicle (keep the base yaw from MC's own view handling): banking/pitching the
        // view with the chassis makes corners and hills felt, like the first-person tilt. A stabilised
        // turret view opts out: the sight stays level in world space.
        boolean stabilized = SeatCameraAnchor.isStabilized(vehicle, entity);
        float pitch = stabilized ? this.xRot : this.xRot + TP_TILT_PITCH * vehicle.getPitch(partialTick);
        float tiltRoll = stabilized ? this.roll : this.roll + TP_TILT_ROLL * vehicle.getRoll(partialTick);
        this.setRotation(this.yRot, pitch, tiltRoll);
        // Put the anchor at the "eye start" (the rotation center) and retreat `distance` along the now
        // tilted view, so the camera orbits the anchor at the configured distance. Use a block raycast to
        // pull the camera in front of terrain/walls: the old move(-distance) ignored collision and let the
        // chase camera sit inside blocks.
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
        this.setPosition(target.x, target.y, target.z);
    }
}
