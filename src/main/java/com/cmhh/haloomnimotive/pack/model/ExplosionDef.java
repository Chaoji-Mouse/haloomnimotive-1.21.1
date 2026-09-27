package com.cmhh.haloomnimotive.pack.model;

// The optional impact blast of a weapon round (the `explosion` object of a `weapon` entry, e.g.
// <pack>/data/attachments/turret/m68gau.json). Everything is parsed verbatim:
//   radius         - explosion power, in vanilla terms: the blast reaches entities out to radius*2
//                    metres and carves terrain out to roughly `radius` (see Level.explode)
//   damage         - flat HP dealt to every entity inside that sphere. Deliberately NOT the vanilla
//                    radius-scaled curve: a round either hits for `damage` or misses the sphere.
//   knockback      - multiplier on the vanilla explosion knockback (1 = vanilla strength)
//   destroy blocks - whether the blast destroys terrain; false gives a damage/knockback-only blast
// A weapon with no `explosion` object gets NONE and behaves as a plain kinetic impact.
public record ExplosionDef(float radius, float damage, float knockback, boolean destroyBlocks) {
    public static final ExplosionDef NONE = new ExplosionDef(0.0f, 0.0f, 0.0f, false);

    // Worth running an explosion at all. Damage/knockback with no radius can never reach anything, so
    // radius alone decides - a pack can keep the object around and disable it with "radius": 0.
    public boolean active() {
        return this.radius > 0.0f;
    }
}
