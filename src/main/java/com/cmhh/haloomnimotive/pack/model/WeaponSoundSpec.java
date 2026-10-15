package com.cmhh.haloomnimotive.pack.model;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

// A WEAPON's `sound` block: the audio for firing one round, and for what that round hits.
//
//   "weapon": [
//     {
//       "ammo": "large_caliber_bullet",
//       "rpm": 600,
//       "sound": {
//         "fire":      "default_vehicle:sounds/appearance/weapon/hmg_fire",   // folder or file
//         "hit":       "default_vehicle:sounds/appearance/weapon/hit",         // hit an entity
//         "super_hit": "default_vehicle:sounds/appearance/weapon/super_hit",   // hit for >= 1/2 max HP
//         "kill":      "default_vehicle:sounds/appearance/weapon/kill",        // hit killed the entity
//         "volume": 1
//       }
//     }
//   ]
//
// It lives INSIDE a `weapon` entry rather than on the part, because a part can carry more than one weapon
// (m79roc has a rocket and a missile) and they need not sound alike. The turret part's OWN `sound` block is a
// different shape entirely - a bare `{ "file", "volume" }` pair, parsed into PartSoundSpec - so the two uses
// of the same key are told apart by their keys and never collide.
//
// Like every other pack sound, each key is a FOLDER and one `.ogg` is picked at random, so a pack adds
// variety by dropping more files in. A folder that does not exist, or holds no `.ogg`, simply means that one
// event is silent (see docs/engine-sound.md). `fire` may additionally name a single FILE.
//
// `hit` / `super_hit` / `kill` are the IMPACT events, and they are mutually exclusive: one round that kills
// plays `kill` alone, not all three (see LargeCaliberBulletEntity.onHitEntity for the classification). They
// are heard by the CREW of the firing vehicle - the shooter and everyone riding with them - so the feedback
// for "that connected" arrives without the gunner having to read the enemy's health bar. That direction is
// why they are authored per weapon but dispatched by the vehicle the shooter is riding.
public record WeaponSoundSpec(@Nullable ResourceLocation fire,
        @Nullable ResourceLocation hit,
        @Nullable ResourceLocation superHit,
        @Nullable ResourceLocation kill,
        float volume) {

    // Gain applied when the block omits `volume`.
    public static final float DEFAULT_VOLUME = 1.0F;

    // A weapon with no `sound` block at all. Never null, so callers never null-check.
    public static final WeaponSoundSpec EMPTY = new WeaponSoundSpec(null, null, null, null, DEFAULT_VOLUME);

    // The folder this weapon's shots draw from, or null when it authored none.
    @Nullable
    public ResourceLocation folder() {
        return this.fire;
    }

    // True when this weapon authored no audio at all - neither a shot nor an impact.
    public boolean isEmpty() {
        return this.fire == null && this.hit == null && this.superHit == null && this.kill == null;
    }

    // The impact sound for the given outcome, or null when that outcome is unauthored. Precedence is decided
    // by the caller (kill beats super_hit beats hit), not here: this is just the lookup.
    @Nullable
    public ResourceLocation impact(ImpactKind kind) {
        return switch (kind) {
            case KILL -> this.kill;
            case SUPER_HIT -> this.superHit;
            case HIT -> this.hit;
        };
    }

    // What one round did to the entity it hit. Ordered by precedence: a killing round is a KILL even though it
    // necessarily also cleared the super-hit damage bar.
    public enum ImpactKind {
        HIT,
        SUPER_HIT,
        KILL
    }
}
