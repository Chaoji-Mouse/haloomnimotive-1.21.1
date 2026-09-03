package com.cmhh.haloomnimotive.menu;

import com.cmhh.haloomnimotive.HaloOmniMotive;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

// Container menu for the design desk. Currently holds no slots - the design UI is drawn by the screen
// (buttons, model preview, generate button); the blueprint input slot / player inventory will be added
// when the blueprint flow is implemented.
public class DesignDeskMenu extends AbstractContainerMenu {
    public DesignDeskMenu(int containerId, Inventory playerInventory) {
        super(HaloOmniMotive.DESIGN_DESK_MENU.get(), containerId);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY; // no slots to transfer between yet
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }
}
