package com.cmhh.haloomnimotive.pack.model;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

// One resolved weapon station on a vehicle, produced by PackManager.resolve. It is the single source
// of truth for "what does the gunner in slot N operate", now that a station is a TREE:
//
//   chassis attachment slot (index, optional traverse)
//     -> mount part (e.g. vertical_turret: model, yaw/pitch limits, view)
//       -> weapon part (e.g. m41hmg: weapon list, view/muzzle/crosshair, optional overrides)
//
// Every field below is inherited per FIELD: a child layer that does not author a key keeps the parent's
// value (view position, muzzle, crosshair, traverse, ...). This is what makes the hierarchy data-driven
// instead of hard-coded per slot.
//
// A layer may contribute SEVERAL weapons: `weapons` is the ordered concatenation of every layer's weapon
// specs (e.g. m808 turret AP/HE + light turret's one = 3 in the same station). `entries` carries the
// resolved layer data for each weapon, so selecting a weapon can switch to that layer's view/muzzle.
public record WeaponMount(
        int slotIndex,
        // Key of the mount part in ResolvedVehicle.equippedParts (a stable identity for the render layer).
        String mountKey,
        PartAppearance mount,
        @Nullable PartAppearance weapon,
        @Nullable TurretTraverse traverse,
        // The station's effective `animation info` (chassis slot -> mount -> weapon / cover, child wins per
        // field; see AnimationInfo). The render layer reads it per MOUNT to decide whether that part's own
        // top-level bone follows the yaw and whether its `barrel*` bone follows the pitch - the data-driven
        // replacement for the hardcoded "always aim the mount, never the child weapon" rule. Never null:
        // a station that authored nothing keeps AnimationInfo.EMPTY (old behaviour).
        AnimationInfo animationInfo,
        @Nullable TurretView view,
        @Nullable TurretView muzzle,
        @Nullable ResourceLocation crosshair,
        @Nullable ResourceLocation crosshairCenterDot,
        @Nullable CrosshairDef crosshairDef,
        List<WeaponDef> weapons,
        // One entry per weapon above, carrying that contribution layer's resolved data.
        List<WeaponEntry> entries,
        // Every part key that is a MOUNT for this station, first one first. Normally just [mountKey],
        // but stations that share a slot `index` are MERGED into one station (one gunner, one aim
        // state): an m808 whose "extra seats" slot hands its part a `light weapon` under index 0 joins
        // the main gun's station, so the seat cycles AP / HE / the light weapon in one list. The render
        // layer matches each of these parts to this station to aim it and nest its children.
        List<String> mountKeys) {

    // True when `key` is one of the parts this station aims (see mountKeys).
    public boolean isMountKey(String key) {
        return this.mountKeys.contains(key);
    }

    // The part that owns the gun-facing data. Falls back to the mount for legacy parts that still put
    // `weapon` / `view` directly on the turret.
    public PartAppearance aimPart() {
        return this.weapon != null ? this.weapon : this.mount;
    }

    public boolean armed() {
        return !this.weapons.isEmpty();
    }

    // Selected entry by index, clamped. Falls back to a mount-only entry if a malformed mount somehow has
    // weapons but no entries.
    public WeaponEntry entry(int index) {
        if (this.entries.isEmpty()) {
            return new WeaponEntry(this.weapons.isEmpty() ? null : this.weapons.get(0), aimPart(),
                    this.view, this.muzzle, this.crosshair, this.crosshairCenterDot, this.crosshairDef,
                    this.traverse, this.animationInfo);
        }
        int i = Math.max(0, Math.min(this.entries.size() - 1, index));
        return this.entries.get(i);
    }
}
