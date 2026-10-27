package com.cmhh.haloomnimotive.menu;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.item.BlueprintItem;
import com.cmhh.haloomnimotive.item.CarKeyItem;

import net.minecraft.core.BlockPos;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

// Lathe menu: a blueprint slot + a car key slot (owned by the block entity), plus the player's
// inventory. The "create vehicle" button (client) sends CreateVehiclePayload; the server reads these
// slots, consumes the crafting materials and binds the car key to the blueprint's design.
public class LatheMenu extends AbstractContainerMenu {
    public static final int BLUEPRINT_X = 143, BLUEPRINT_Y = 17;
    public static final int CARKEY_X = 143, CARKEY_Y = 47;

    private final SimpleContainer machineContainer;
    private final BlockPos pos;

    public LatheMenu(int containerId, Inventory playerInventory, SimpleContainer machineContainer) {
        this(containerId, playerInventory, machineContainer, BlockPos.ZERO);
    }

    public LatheMenu(int containerId, Inventory playerInventory, SimpleContainer machineContainer, BlockPos pos) {
        super(HaloOmniMotive.LATHE_MENU.get(), containerId);
        this.machineContainer = machineContainer;
        this.pos = pos;

        // Blueprint slot: only written blueprints. Car key slot: only blank (unbound) keys.
        this.addSlot(new Slot(machineContainer, 0, BLUEPRINT_X, BLUEPRINT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(HaloOmniMotive.BLUE_PRINT.get()) && BlueprintItem.isWritten(stack);
            }
        });
        this.addSlot(new Slot(machineContainer, 1, CARKEY_X, CARKEY_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(HaloOmniMotive.CAR_KEY.get()) && !CarKeyItem.isBound(stack);
            }
        });

        // Player inventory (3 rows + hotbar), vanilla positions for a 176x166 container.
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, 142));
        }
    }

    public ItemStack getBlueprintStack() {
        return this.machineContainer.getItem(0);
    }

    public ItemStack getCarkeyStack() {
        return this.machineContainer.getItem(1);
    }

    public SimpleContainer getMachineContainer() {
        return this.machineContainer;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index < 2) {
                // Machine slot -> player inventory.
                if (!this.moveItemStackTo(stack, 2, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                // Player inventory -> blueprint slot, then car key slot. Both attempts must run: a car
                // key cannot go into the blueprint slot, and the old early return made shift-clicking a
                // key silently fail.
                this.moveItemStackTo(stack, 0, 1, false);
                if (!stack.isEmpty()) {
                    this.moveItemStackTo(stack, 1, 2, false);
                }
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            if (stack.getCount() == result.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.onTake(player, stack);
        }
        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        if (!this.machineContainer.stillValid(player)) {
            return false;
        }
        // Client-side menu instances are created from the id/inventory only and have no position; the
        // server-side instance (LatheBlockEntity.createMenu) carries the real block position.
        if (this.pos.equals(BlockPos.ZERO)) {
            return true;
        }
        return player.level().getBlockState(this.pos).is(HaloOmniMotive.LATHE_BLOCK.get())
                && player.distanceToSqr(Vec3.atCenterOf(this.pos)) <= 64.0;
    }
}
