package com.cmhh.haloomnimotive.pack.model;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

// The chassis's one-shot audio: the `sound` OBJECT of <pack>/data/base/<id>.json (docs/engine-sound.md).
//
//   "sound": {
//     "fall":  "default_vehicle:sounds/appearance/fall",     // folder, one file picked at random
//     "crash": "default_vehicle:sounds/appearance/crash",    // folder, one file picked at random
//     "hurt":  "default_vehicle:sounds/appearance/hit"       // folder, one file picked at random
//   }
//
// One key per EVENT, and the three do not overlap: `fall` is a landing, `crash` is hitting something, and
// `hurt` is something hitting YOU. None of them has a speed, height or damage threshold - the event itself
// is the gate, so a hop off a kerb and a scrape along a wall both speak.
//
// This block covers the events that belong to the HULL. Tire noise (skid and brake squeal) is NOT here - it
// lives on the WHEEL part, because the tire is what skids and locks (see PartSoundSpec). Splitting them this
// way lets a pack vary the tire sound per wheel while keeping one crash sound for the hull.
//
// Every entry is a FOLDER, not a file: the client enumerates the .ogg files in it and picks one at random,
// so a pack adds variety by dropping more files in - no data change, no code change. That is what "random
// from a list" means here; the list is the folder's contents. A folder that does not exist (or holds no
// .ogg) simply means that event is silent.
//
// `hurt` may ALSO be written as the older WEIGHTED list of { "persent": <weight>, "file": <folder> }:
//
//     "hurt": [
//       { "persent": 0.05, "file": "default_vehicle:sounds/appearance/hit"   },
//       { "persent": 1,    "file": "default_vehicle:sounds/appearance/crash" }
//     ]
//
// where `persent` is a RELATIVE WEIGHT (the spelling is the pack's, kept for compatibility) and the chosen
// folder then picks one of its own files at random. That shape predates the three-events-are-separate model
// - it existed to vary impact material by severity - and is kept only so packs written against it keep
// working; a plain folder is the recommended form now.
//
// All folders are optional; a chassis with no `sound` object at all is simply silent for these events.
public record ChassisSoundSpec(
        @Nullable ResourceLocation fall,
        @Nullable ResourceLocation crash,
        List<WeightedSound> hurt) {

    // One entry of the weighted `hurt` list: a folder plus its relative likelihood. A plain string `hurt` is
    // parsed into a single entry with weight 1.0, so the mixer has one code path.
    public record WeightedSound(double weight, ResourceLocation folder) {
    }

    public static final ChassisSoundSpec EMPTY = new ChassisSoundSpec(null, null, List.of());

    // Picks one hurt folder by weight, or null when the list is empty. Weights are relative, so the total
    // does not have to be 1 (0.05 + 1 behaves as 4.8% / 95.2%). Non-positive and non-finite weights are
    // treated as "never", so a stray 0 cannot be selected. A plain-string `hurt` arrives here as a single
    // entry of weight 1.0, which makes this an even pick over that one folder's files.
    @Nullable
    public ResourceLocation pickHurt(RandomSource random) {
        double total = 0.0;
        for (WeightedSound w : this.hurt) {
            if (w.weight() > 0.0 && Double.isFinite(w.weight())) {
                total += w.weight();
            }
        }
        if (total <= 0.0) {
            return null;
        }
        double roll = random.nextDouble() * total;
        for (WeightedSound w : this.hurt) {
            if (!(w.weight() > 0.0) || !Double.isFinite(w.weight())) {
                continue;
            }
            roll -= w.weight();
            if (roll <= 0.0) {
                return w.folder();
            }
        }
        // Floating-point tail: fall back to the last usable entry rather than returning null.
        for (int i = this.hurt.size() - 1; i >= 0; i--) {
            WeightedSound w = this.hurt.get(i);
            if (w.weight() > 0.0 && Double.isFinite(w.weight())) {
                return w.folder();
            }
        }
        return null;
    }

    public boolean isEmpty() {
        return this.fall == null && this.crash == null && this.hurt.isEmpty();
    }
}
