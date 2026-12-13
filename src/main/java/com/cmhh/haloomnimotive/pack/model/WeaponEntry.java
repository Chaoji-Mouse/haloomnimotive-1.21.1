package com.cmhh.haloomnimotive.pack.model;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

/**
 * One selectable weapon inside a {@link WeaponMount}, carrying the data of the layer that contributes it.
 *
 * <p>A mount is a hierarchy (chassis slot -> heavy turret -> m808 turret -> light turret). Each layer may
 * contribute weapons and may override camera/muzzle/crosshair/traverse data. A child layer that leaves a
 * field unset inherits the parent's value; that resolved per-layer state is snapshotted here so selecting
 * a weapon from a different layer also uses that layer's view/muzzle/crosshair/traverse.
 */
public record WeaponEntry(
        WeaponDef weapon,
        PartAppearance part,
        @Nullable TurretView view,
        @Nullable TurretView muzzle,
        @Nullable ResourceLocation crosshair,
        @Nullable ResourceLocation crosshairCenterDot,
        @Nullable CrosshairDef crosshairDef,
        @Nullable TurretTraverse traverse,
        // This ENTRY's effective `animation info` at the moment it was selected: the chain up to (and
        // including) the layer that contributed this weapon. Switching weapons on a station therefore
        // also switches clips/aim grants, exactly like it switches view and muzzle.
        AnimationInfo animationInfo) {
}
