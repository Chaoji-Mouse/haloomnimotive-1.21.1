package com.cmhh.haloomnimotive.mixin;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// A rider of one of our vehicles never CROUCHES, even while the sneak key is down.
//
// Why it matters: SHIFT is the speed stabiliser's modifier (docs/new-physics.md §12), so the driver holds
// it for seconds at a time. Vanilla's Player.updatePlayerPose turns a held sneak into Pose.CROUCHING, which
// drops the eye height from 1.62 to 1.27 - enough to drag a first-person camera anchored at the rider's eye
// (VehicleVision.firstPersonPoint falls back to rider.getEyePosition for a seat with no
// `advanced first-person offset`) and to visibly hunch the rider model in third person.
//
// The sneak flag itself is left alone: it still reaches the server through ServerboundPlayerInputPacket, it
// still blocks the vanilla sneak-dismount (VehicleWheelEntity.removePassenger), and it is what the stabiliser
// reads. Only the POSE is put back, and only for our own vehicles - a boat or a minecart keeps vanilla.
@Mixin(Player.class)
public abstract class PlayerRiderPoseMixin {
    @Inject(method = "updatePlayerPose", at = @At("TAIL"))
    private void hmNoCrouchWhileRiding(CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (self.getPose() == Pose.CROUCHING && self.getVehicle() instanceof VehicleWheelEntity) {
            self.setPose(Pose.STANDING);
        }
    }
}
