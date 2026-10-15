package com.cmhh.haloomnimotive.pack.model;

// A chassis's vanilla collision box, from <pack>/data/base/<id>.json:
//
//   "hitbox": [
//     { "height": 2.5, "size": 2.5 }
//   ]
//
// This is the box the GAME collides the vehicle with - the thing that stops it at a wall, steps it up a
// kerb, and is drawn by F3+B in white. It is a plain axis-aligned box that does NOT follow the vehicle's
// yaw, i.e. exactly an ordinary mob's box: `size` is the footprint's side length (x AND z - a square, as
// vanilla boxes are) and `height` is how tall it stands, with the bottom sitting at the entity's own Y.
//
// NOT to be confused with `obb` (see ObbDef), which is the body's real, rotated outline. The two do
// different jobs and are deliberately allowed to disagree - docs/m12datasample.md §OBB records the
// accepted consequence: OBBs decide what the hull BREAKS and what a bullet HITS, while this box is what
// the vehicle is BLOCKED by.
//
// The array shape is the author's (both shipped chassis write a single entry), so a future version can
// stack several boxes; this version reads the FIRST entry and reports any extra ones, because two
// vanilla boxes cannot both be an entity's collision size. Malformed entries are skipped rather than
// failing the chassis, and an empty array falls back to DEFAULT (the m12-tuned box the entity shipped
// with before this field existed) so a pack that authors nothing keeps behaving exactly as before.
public record HitboxDef(float width, float height) {

    // The box used when a chassis authors no `hitbox` (or nothing valid in it): the size the generic
    // vehicle entity was hardcoded to before the field existed. Also the fallback for an unresolved
    // vehicle, so a placeholder (design-desk preview, not-yet-synced vehicle id) is still collidable.
    public static final HitboxDef DEFAULT = new HitboxDef(2.0F, 2.2F);

    // Bounds on what a pack may ask for. Not a gameplay choice: Entity.refreshDimensions() refuses to
    // nudge a vehicle into a free spot once it is wider or taller than 4 blocks, so a vehicle beyond
    // that would grow into terrain with nothing to resolve it (and could swallow the world on spawn).
    public static final float MIN_SIZE = 0.1F;
    public static final float MAX_SIZE = 4.0F;
}
