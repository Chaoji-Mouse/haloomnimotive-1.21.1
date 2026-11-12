package com.cmhh.haloomnimotive.storage;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;

// One cargo hold bolted to a vehicle PART (or to the chassis itself): a plain fixed-size container that
// lives on the vehicle ENTITY, so its contents are saved with the vehicle, travel with it, and are dropped
// where it dies (see VehicleWheelEntity.storage / dropStorages).
//
// The GUI reuses a VANILLA screen for each size (see VehicleWheelEntity.openStorage):
//   mini   ->  9 slots -> DispenserMenu / DispenserScreen   (发射器)
//   medium -> 27 slots -> ChestMenu / ChestScreen           (箱子)
//   large  -> 54 slots -> ChestMenu / ChestScreen           (大箱子)
// SimpleContainer already implements the whole Container contract (stacking rules, listeners, NBT via
// createTag/fromTag); the only thing that has to change is `stillValid`, so an open hold closes itself as
// soon as the vehicle is gone or the player walks away from it.
public class PartStorage extends SimpleContainer {
    private final VehicleWheelEntity owner;
    private final String key;

    public PartStorage(VehicleWheelEntity owner, String key, int size) {
        super(size);
        this.owner = owner;
        this.key = key;
    }

    // The part this hold belongs to (VehicleWheelEntity.CHASSIS_KEY for the chassis's own hold).
    public String key() {
        return this.key;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.owner.isAlive() && !this.owner.isRemoved()
                && player.distanceToSqr(this.owner) <= 64.0;
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.put("items", this.createTag(registries));
        return tag;
    }

    // Restore a saved hold. Anything the saved list holds beyond `size` slots is dropped by fromTag (it
    // simply cannot fit), which is the right outcome when a pack shrinks a part's storage.
    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.contains("items", Tag.TAG_LIST)) {
            this.fromTag(tag.getList("items", Tag.TAG_COMPOUND), registries);
        }
    }
}
