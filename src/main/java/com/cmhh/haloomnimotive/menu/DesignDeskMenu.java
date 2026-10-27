package com.cmhh.haloomnimotive.menu;

import com.cmhh.haloomnimotive.HaloOmniMotive;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

// Container menu for the design desk. Currently holds no slots - the design UI is drawn by the screen
// (buttons, model preview, generate button); the blueprint input slot / player inventory will be added
// when the blueprint flow is implemented.
public class DesignDeskMenu extends AbstractContainerMenu {
    private final BlockPos pos;

    public DesignDeskMenu(int containerId, Inventory playerInventory) {
        this(containerId, playerInventory, BlockPos.ZERO);
    }

    public DesignDeskMenu(int containerId, Inventory playerInventory, BlockPos pos) {
        super(HaloOmniMotive.DESIGN_DESK_MENU.get(), containerId);
        this.pos = pos;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY; // no slots to transfer between yet
    }

    @Override
    public boolean stillValid(Player player) {
        if (this.pos.equals(BlockPos.ZERO)) {
            return true; // client-side menu instance: no block position is sent with the open packet
        }
        return player.level().getBlockState(this.pos).is(HaloOmniMotive.DESIGN_DESK_BLOCK.get())
                && player.distanceToSqr(Vec3.atCenterOf(this.pos)) <= 64.0;
    }
}
