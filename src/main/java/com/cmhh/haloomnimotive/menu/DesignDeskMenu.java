package com.cmhh.haloomnimotive.menu;

import com.cmhh.haloomnimotive.HaloOmniMotive;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

// Container menu for the design desk. For now it holds no slots - it exists so right-clicking the
// block opens a screen. The actual design-desk layout (modification slots / buttons) is a later
// step; the player inventory slots will be added with it.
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
