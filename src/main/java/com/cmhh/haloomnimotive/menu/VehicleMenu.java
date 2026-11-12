package com.cmhh.haloomnimotive.menu;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

// The vehicle GUI's menu. It has NO slots: the panel is entirely server-driven (VehicleInfoPayload) and its
// buttons are network actions (VehicleActionPayload), so the only thing this menu carries is WHICH vehicle
// is open - the entity id, which the client resolves in its own level.
//
// Opened from two places: sneak + right-click the vehicle (VehicleWheelEntity.interact) and the E key while
// riding (see MinecraftVehicleInputMixin). The client-side instance is built from the id/inventory pair plus
// the id the server writes into the open-screen buffer.
public class VehicleMenu extends AbstractContainerMenu {
    private final int entityId;

    public VehicleMenu(int containerId, Inventory playerInventory) {
        this(containerId, playerInventory, -1);
    }

    public VehicleMenu(int containerId, Inventory playerInventory, int entityId) {
        super(HaloOmniMotive.VEHICLE_MENU.get(), containerId);
        this.entityId = entityId;
    }

    public int entityId() {
        return this.entityId;
    }

    // The vehicle this menu belongs to, or null once it is gone (the menu then closes itself).
    @Nullable
    public VehicleWheelEntity vehicle(Player player) {
        return player.level().getEntity(this.entityId) instanceof VehicleWheelEntity vehicle ? vehicle : null;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY; // no slots to transfer between
    }

    @Override
    public boolean stillValid(Player player) {
        VehicleWheelEntity vehicle = this.vehicle(player);
        return vehicle != null && !vehicle.isRemoved() && player.distanceToSqr(vehicle) <= 64.0;
    }

    // Closing the GUI (or it being replaced by a cargo hold, or the player walking away) abandons a running
    // repair direction code: the code must never survive into the next time the panel is opened.
    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide) {
            VehicleWheelEntity vehicle = this.vehicle(player);
            if (vehicle != null) {
                vehicle.cancelRepairCode();
            }
        }
    }
}
