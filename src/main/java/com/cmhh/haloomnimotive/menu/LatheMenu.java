package com.cmhh.haloomnimotive.menu;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.item.BlueprintItem;
import com.cmhh.haloomnimotive.pack.PackManager;
import com.cmhh.haloomnimotive.pack.PackManager.Material;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Lathe menu: no inventory slots any more. The lathe reads the WRITTEN blueprint the player is
// holding (main hand first, then offhand) and checks/consumes materials from the player's inventory
// plus every Container block adjacent to the lathe's 2x2 footprint. The client screen draws the
// tabs/cards; the server counts and consumes. The "confirm vehicle" action (CreateVehiclePayload)
// creates a bound car key, so the player no longer has to provide a blank key or use the old slots.
public class LatheMenu extends AbstractContainerMenu {
    private final Player player;
    private final BlockPos pos;

    // The required-material list is keyed by the held blueprint. It is rebuilt only when that item
    // changes, because resolving a design (PackManager.latheMaterials -> resolve) is not free.
    private ItemStack cachedBlueprint = ItemStack.EMPTY;
    private List<Material> cachedRequired = List.of();

    public LatheMenu(int containerId, Inventory playerInventory) {
        this(containerId, playerInventory, BlockPos.ZERO);
    }

    public LatheMenu(int containerId, Inventory playerInventory, BlockPos pos) {
        super(HaloOmniMotive.LATHE_MENU.get(), containerId);
        this.player = playerInventory.player;
        this.pos = pos;
    }

    // The written blueprint currently in the player's hands (main hand first, then offhand), or EMPTY.
    public ItemStack heldWrittenBlueprint() {
        Player p = this.player;
        if (p == null) {
            return ItemStack.EMPTY;
        }
        ItemStack main = p.getMainHandItem();
        if (main.is(HaloOmniMotive.BLUE_PRINT.get()) && BlueprintItem.isWritten(main)) {
            return main;
        }
        ItemStack off = p.getOffhandItem();
        if (off.is(HaloOmniMotive.BLUE_PRINT.get()) && BlueprintItem.isWritten(off)) {
            return off;
        }
        return ItemStack.EMPTY;
    }

    // The full material list for the held design (chassis + parts + the car-key recipe), merged per item.
    public List<Material> requiredMaterials() {
        ItemStack blueprint = heldWrittenBlueprint();
        if (!ItemStack.matches(blueprint, this.cachedBlueprint)) {
            this.cachedBlueprint = blueprint.copy();
            this.cachedRequired = blueprint.isEmpty()
                    ? List.of()
                    : PackManager.latheMaterials(BlueprintItem.getVehicleId(blueprint), BlueprintItem.getParts(blueprint));
        }
        return this.cachedRequired;
    }

    // Item id -> available count, for the client screen. Counts the player's whole inventory plus
    // every adjacent storage block, so the UI's red/green state matches what the server will consume.
    public Map<String, Integer> materialCounts() {
        Map<Item, Integer> counts = countAll();
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Material m : requiredMaterials()) {
            out.put(itemKey(m.item()), counts.getOrDefault(m.item(), 0));
        }
        return out;
    }

    public boolean hasAllMaterials() {
        Player p = this.player;
        if (p == null) {
            return false;
        }
        if (p.getAbilities().instabuild) {
            return true; // creative: materials are neither required nor consumed
        }
        Map<Item, Integer> counts = countAll();
        for (Material m : requiredMaterials()) {
            if (counts.getOrDefault(m.item(), 0) < m.count()) {
                return false;
            }
        }
        return true;
    }

    // Consume the full material list. Player inventory first, then adjacent storage. Creative mode
    // consumes nothing. Returns false (without consuming anything) when the materials are short.
    public boolean consumeAllMaterials() {
        Player p = this.player;
        if (p == null) {
            return false;
        }
        if (p.getAbilities().instabuild) {
            return true;
        }
        List<Material> required = requiredMaterials();
        Map<Item, Integer> counts = countAll();
        for (Material m : required) {
            if (counts.getOrDefault(m.item(), 0) < m.count()) {
                return false;
            }
        }
        List<Container> containers = adjacentContainers();
        for (Material m : required) {
            int remaining = m.count();
            remaining = consumeFrom(p.getInventory().items, m.item(), remaining);
            remaining = consumeFrom(p.getInventory().armor, m.item(), remaining);
            remaining = consumeFrom(p.getInventory().offhand, m.item(), remaining);
            for (Container container : containers) {
                if (remaining <= 0) {
                    break;
                }
                if (!container.stillValid(p)) {
                    continue;
                }
                for (int i = 0; i < container.getContainerSize() && remaining > 0; i++) {
                    ItemStack stack = container.getItem(i);
                    if (!stack.is(m.item()) || !container.canTakeItem(container, i, stack)) {
                        continue;
                    }
                    int take = Math.min(remaining, stack.getCount());
                    stack.shrink(take);
                    if (stack.isEmpty()) {
                        container.setItem(i, ItemStack.EMPTY);
                    }
                    container.setChanged();
                    remaining -= take;
                }
            }
            if (remaining > 0) {
                return false; // should not happen after the pre-check above
            }
        }
        p.getInventory().setChanged();
        return true;
    }

    private Map<Item, Integer> countAll() {
        Map<Item, Integer> out = new HashMap<>();
        Player p = this.player;
        if (p == null) {
            return out;
        }
        countList(p.getInventory().items, out);
        countList(p.getInventory().armor, out);
        countList(p.getInventory().offhand, out);
        for (Container container : adjacentContainers()) {
            if (!container.stillValid(p)) {
                continue;
            }
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack stack = container.getItem(i);
                if (!stack.isEmpty() && container.canTakeItem(container, i, stack)) {
                    out.merge(stack.getItem(), stack.getCount(), Integer::sum);
                }
            }
        }
        return out;
    }

    private static void countList(List<ItemStack> stacks, Map<Item, Integer> out) {
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) {
                out.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
    }

    private static int consumeFrom(List<ItemStack> stacks, Item item, int remaining) {
        for (int i = 0; i < stacks.size() && remaining > 0; i++) {
            ItemStack stack = stacks.get(i);
            if (!stack.is(item)) {
                continue;
            }
            int take = Math.min(remaining, stack.getCount());
            stack.shrink(take);
            if (stack.isEmpty()) {
                stacks.set(i, ItemStack.EMPTY);
            }
            remaining -= take;
        }
        return remaining;
    }

    // Every Container block touching the lathe's 2x2 footprint (faces, edges and corners; also above
    // and below). Double chests expose two Containers, so both halves are counted/consumed. A
    // Container object reached through two block positions is only listed once.
    private List<Container> adjacentContainers() {
        Player p = this.player;
        if (p == null || this.pos.equals(BlockPos.ZERO)) {
            return List.of();
        }
        Level level = p.level();
        BlockState state = level.getBlockState(this.pos);
        if (!state.is(HaloOmniMotive.LATHE_BLOCK.get())) {
            return List.of();
        }
        Direction facing = state.getValue(HorizontalDirectionalBlock.FACING);
        Direction right = facing.getOpposite().getClockWise();
        Direction back = facing;
        List<BlockPos> footprint = new ArrayList<>();
        footprint.add(this.pos);
        footprint.add(this.pos.relative(right));
        footprint.add(this.pos.relative(back));
        footprint.add(this.pos.relative(right).relative(back));
        Set<BlockPos> footprintSet = new HashSet<>(footprint);
        Set<BlockPos> scanned = new HashSet<>();
        Set<Container> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        List<Container> out = new ArrayList<>();
        for (BlockPos cell : footprint) {
            for (BlockPos p2 : BlockPos.betweenClosed(cell.offset(-1, -1, -1), cell.offset(1, 1, 1))) {
                BlockPos adjacent = p2.immutable();
                if (footprintSet.contains(adjacent) || !scanned.add(adjacent)) {
                    continue;
                }
                BlockEntity be = level.getBlockEntity(adjacent);
                if (be instanceof Container container && seen.add(container)) {
                    out.add(container);
                }
            }
        }
        return out;
    }

    // Stable map key for a material item, shared by the menu (server counts) and the screen (client
    // lookups). Registry ids match on both sides.
    public static String itemKey(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        return id == null ? "" : id.toString();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY; // no slots to transfer between
    }

    @Override
    public boolean stillValid(Player player) {
        // Client-side menu instances are created from the id/inventory only and have no position; the
        // server-side instance (LatheBlockEntity.createMenu) carries the real block position.
        if (this.pos.equals(BlockPos.ZERO)) {
            return true;
        }
        return player.level().getBlockState(this.pos).is(HaloOmniMotive.LATHE_BLOCK.get())
                && player.distanceToSqr(Vec3.atCenterOf(this.pos)) <= 64.0;
    }
}
