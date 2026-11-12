package com.cmhh.haloomnimotive.mixin;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.network.VehicleActionPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;

import net.neoforged.neoforge.network.PacketDistributor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Cancels the local player's vanilla left/right-click actions while they sit as a vehicle DRIVER or
// GUNNER (see VehicleWheelEntity.blocksPassengerInteractions): no swing/block-break (startAttack +
// continueAttack), no item use / interact (startUseItem). The gunner's left click is then only used by
// the turret fire trigger (HaloOmniMotiveClient.updateFireState reads the raw mouse button). Server-side
// authority is additionally blocked in VehicleRiderInputEvents. Mounting is unaffected (not yet a rider).
@Mixin(Minecraft.class)
public abstract class MinecraftVehicleInputMixin {
    private boolean hmVehicleBlocked() {
        Minecraft mc = (Minecraft) (Object) this;
        LocalPlayer player = mc.player;
        return player != null && player.getVehicle() instanceof VehicleWheelEntity vehicle
                && vehicle.blocksPassengerInteractions(player);
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void hmCancelStartAttack(CallbackInfoReturnable<Boolean> cir) {
        if (this.hmVehicleBlocked()) {
            cir.setReturnValue(true); // consume the click without swinging
        }
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void hmCancelContinueAttack(CallbackInfo ci) {
        if (this.hmVehicleBlocked()) {
            ci.cancel(); // don't keep mining while holding the button
        }
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void hmCancelStartUseItem(CallbackInfo ci) {
        if (this.hmVehicleBlocked()) {
            ci.cancel();
        }
    }

    // E while riding opens the VEHICLE GUI instead of the player inventory (the user asked for exactly that).
    // A competing KeyMapping on E would open BOTH screens on one press, so the vanilla inventory screen is
    // simply replaced here and the server is asked for its own menu. Any other setScreen call is untouched.
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void hmVehicleGuiInsteadOfInventory(Screen screen, CallbackInfo ci) {
        Minecraft mc = (Minecraft) (Object) this;
        if (screen instanceof InventoryScreen && mc.player != null && mc.level != null
                && mc.player.getVehicle() instanceof VehicleWheelEntity vehicle) {
            ci.cancel();
            PacketDistributor.sendToServer(
                    new VehicleActionPayload(vehicle.getId(), VehicleActionPayload.OPEN, ""));
        }
    }
}
