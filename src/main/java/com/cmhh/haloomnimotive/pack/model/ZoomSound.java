package com.cmhh.haloomnimotive.pack.model;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

/**
 * First-person gunner zoom one-shots, from `view.first-person offset.sound`:
 * <pre>
 * "sound": {
 *   "zoomin": "default_vehicle:sounds/hud/zoomin",
 *   "zoomout": "default_vehicle:sounds/hud/zoomout",
 *   "volume": 1
 * }
 * </pre>
 * The ids name a pack `.ogg` file (the `sounds/` prefix and `.ogg` suffix may be omitted, matching the
 * other pack sounds). Played once on the RMB zoom press/release edge, at the local player, so they need
 * no `sounds.json` registration (see PackSoundInstance).
 */
public record ZoomSound(
        @Nullable ResourceLocation zoomIn,
        @Nullable ResourceLocation zoomOut,
        float volume) {

    public boolean isEmpty() {
        return this.zoomIn == null && this.zoomOut == null;
    }
}
