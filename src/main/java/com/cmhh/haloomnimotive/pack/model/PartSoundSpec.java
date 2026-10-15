package com.cmhh.haloomnimotive.pack.model;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

// A NON-engine part's `sound` block: ONE folder of one-shots plus a gain.
//
//   "sound": {
//     "file":   "default_vehicle:sounds/appearance/break",   // the folder this part's events draw from
//     "volume": 1
//   }
//
// Which events that audio applies to is decided by the SYSTEM, not by this record. A WHEEL is the natural
// home for tire noise (it is the thing that skids and locks), so the tire events - skid and brake - read the
// equipped wheel's folder, and that one folder serves BOTH: a tire squeal is the same material whether it is
// provoked by a slide or by locking the brakes, so there is no per-event key to author.
//
// Impact and landing audio is NOT here: that is the chassis's own `sound` block (ChassisSoundSpec), because
// a crash is a property of the hull rather than of the tires.
//
// A part with no `sound` block yields null. (An ENGINE's `sound` block is a different shape entirely - it
// describes rev-range loop layers - and is parsed into EngineSoundSpec; see docs/engine-sound.md.)
public record PartSoundSpec(@Nullable ResourceLocation file, float volume) {

    // Gain applied when the block omits `volume`.
    public static final float DEFAULT_VOLUME = 1.0F;

    // The folder this part draws its one-shots from, or null when it authored none.
    @Nullable
    public ResourceLocation folder() {
        return this.file;
    }

    public boolean isEmpty() {
        return this.file == null;
    }
}
