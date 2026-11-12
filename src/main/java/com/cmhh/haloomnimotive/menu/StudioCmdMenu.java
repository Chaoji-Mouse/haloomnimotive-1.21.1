package com.cmhh.haloomnimotive.menu;

import com.cmhh.haloomnimotive.HaloOmniMotive;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

// The studio console's menu. It has NO slots: the console only reads the studio and the vehicle parked on
// it, and the screen renders what the block entity reports (see StudioCmdBlockEntity.vehicleRows). The
// position is only known on the server; the client-side instance is built from the id/inventory pair and
// stillValid() short-circuits for it, exactly like LatheMenu.
public class StudioCmdMenu extends AbstractContainerMenu {
    private final BlockPos pos;

    public StudioCmdMenu(int containerId, Inventory playerInventory) {
        this(containerId, playerInventory, BlockPos.ZERO);
    }

    public StudioCmdMenu(int containerId, Inventory playerInventory, BlockPos pos) {
        super(HaloOmniMotive.STUDIO_CMD_MENU.get(), containerId);
        this.pos = pos;
    }

    public BlockPos pos() {
        return this.pos;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (this.pos.equals(BlockPos.ZERO)) {
            return true;
        }
        return player.level().getBlockState(this.pos).is(HaloOmniMotive.STUDIO_CMD_BLOCK.get())
                && player.distanceToSqr(Vec3.atCenterOf(this.pos)) <= 64.0;
    }
}
