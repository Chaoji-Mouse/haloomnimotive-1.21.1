package com.cmhh.haloomnimotive.pack.model;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

// One weapon carried by a weapon attachment part (the `weapon` array of a part file, e.g.
// <pack>/data/attachments/turret/m41hmg.json). All values are parsed verbatim from the JSON except
// ammo (normalized to a full item id) and lifeTicks (life seconds -> ticks):
//   ammo          - item id of the consumed round ("large_caliber_bullet" -> haloomnimotive:...)
//   rpm           - nominal rounds per minute, drives the per-shot interval (1200/rpm ticks)
//   heat per shot - heat added per fired round; `heat` is the overheat threshold
//   cooldown      - heat bled off per tick, on every tick (firing does not hold it back); at the `heat`
//                    cap the gun locks out until heat is back to 0
//   damage        - HP at point blank (full until `decay start`)
//   initial speed - muzzle velocity in m/s
//   spread        - maximum scatter half-angle in degrees (each axis)
//   range         - metres the round travels before it vanishes (0 = unlimited); damage also reaches
//                   0 exactly here (linear falloff from `decay start`)
//   decay start   - metres from the muzzle at which damage falloff begins
//   life          - seconds the round survives after being fired (turned into lifeTicks)
//   magazine type - feed style, descriptive only (chain = belt, ammo rack = magazine; see magazineSize)
//   magazine size - rounds the gun's magazine holds; 0 (absent) = belt feed straight from the inventory
//   reload time   - ticks per loading cycle of the magazine. Note: TICKS, unlike `life` (seconds)
//   reload amount - rounds inserted into the magazine per loading cycle
//   fire mode     - "automatic" holds to fire; "rapid" fires a fixed BURST per press; anything else
//                    ("single"/"semi") is one round per press
//   rapid number  - rounds one press fires in "rapid" mode (the burst length); ignored by other modes
//   explosion     - optional impact blast of the round (ExplosionDef); NONE = plain kinetic impact
//   sound         - optional audio (WeaponSoundSpec); EMPTY = silent. Per WEAPON rather than per part,
//                   because a part can carry several weapons (m79roc has a rocket and a missile). Covers both
//                   the shot itself (`fire`) and what the round hits (`hit` / `super_hit` / `kill`, the
//                   latter two keyed off the damage dealt - see ImpactSoundDispatcher)
public record WeaponDef(
        String ammo,
        int rpm,
        // Optional spin-up (`rpm start` / `rpm per shot` / `rpm cooldown`): the first round of a burst
        // leaves at `rpm start`; every shot adds `rpm per shot` (capped at `rpm`), and while not firing
        // the current rate cools by `rpm cooldown` per tick back down to `rpm start`. -1 start = disabled.
        int rpmStart,
        int rpmPerShot,
        int rpmCooldown,
        int heatPerShot,
        int heat,
        int cooldownTicks,
        double damage,
        double initialSpeed,
        double spread,
        double range,
        double decayStart,
        int lifeTicks,
        String magazineType,
        // `magazine index`: weapons with the SAME non-negative index share one magazine well. Switching
        // between them empties the rack and starts a reload with the new ammo type (m808can AP/HE both use
        // 0). -1/absent = an independent magazine, so switching preserves that weapon's rack.
        int magazineIndex,
        int magazineSize,
        int reloadTimeTicks,
        int reloadAmount,
        String fireMode,
        // Rounds ONE trigger press fires when `fire mode` is "rapid" (a burst): the press squeezes off this
        // many rounds at the weapon's `rpm` and then stops, and the trigger must be released before the next
        // burst (see VehicleWheelEntity.updateWeaponSlot). Ignored by every other fire mode, and a value < 1
        // is read as 1 (which is "one round per press" = the historical non-automatic behaviour, so data
        // that omits the key is harmless either way).
        int rapidNumber,
        ExplosionDef explosion,
        WeaponSoundSpec sound,
        // Round texture/size and the muzzle-flash glow (the weapon's `texture` block). EMPTY = the built-in
        // round texture and no glow, which is what packs written before the field existed get.
        WeaponTextureSpec texture,
        // `smoke trail`: leave a short-lived smoke trail behind the round while it flies.
        boolean smokeTrail) {

    // Rounds per tick -> ticks between shots. rpm 600 = 10 rps = one round every 2 ticks.
    public int intervalTicks() {
        return intervalTicksAt(this.rpm);
    }

    // Ticks between shots for an arbitrary (spin-up) rate. Always at least 1.
    public int intervalTicksAt(float currentRpm) {
        return Math.max(1, (int) Math.round(1200.0 / Math.max(1.0f, currentRpm)));
    }

    // A pack opts into spin-up by authoring `rpm start` (and normally `rpm per shot`/`rpm cooldown`).
    public boolean spinUp() {
        return this.rpmStart >= 0 || this.rpmPerShot > 0;
    }

    // The rate a burst starts at, clamped into [0, rpm]. `rpm` itself when the pack provided no start.
    public int effectiveRpmStart() {
        return this.rpmStart < 0 ? this.rpm : Math.min(this.rpmStart, this.rpm);
    }

    // Heat shed per tick, every tick (see VehicleWheelEntity.updateWeaponSlot). Firing adds `heatPerShot`
    // every intervalTicks, so the gun only climbs if heatPerShot > coolingPerTick * intervalTicks - set
    // cooldown at or above heatPerShot / intervalTicks and the gun never heats up while being fired.
    public int coolingPerTick() {
        return Math.max(0, this.cooldownTicks);
    }

    // Hold-to-fire vs one round per trigger press (see VehicleWheelEntity.updateWeaponSlot). An absent
    // or empty `fire mode` keeps the historical hold-to-fire behaviour, so packs written before the
    // field existed are unaffected. "rapid" is NOT automatic: it fires a burst per press (see rapid()).
    public boolean automatic() {
        return this.fireMode.isEmpty() || this.fireMode.equalsIgnoreCase("automatic");
    }

    // Burst fire: one trigger press fires rapidCount() rounds at `rpm` and then stops, and a trigger held
    // down after that does nothing until it is released and pressed again - the mode a gun uses when its
    // rate of fire is a property of the BURST rather than of a held trigger (a two-rocket salvo, a
    // three-round tap). A `rapid number` of 1 behaves exactly like "single".
    public boolean rapid() {
        return this.fireMode.equalsIgnoreCase("rapid");
    }

    // Rounds one press fires in "rapid" mode. Never below 1, so a missing or nonsensical value degrades to
    // a single round instead of a burst that can never finish and would wedge the trigger.
    public int rapidCount() {
        return Math.max(1, this.rapidNumber);
    }

    // Rack-fed gun: a `magazine size` turns the gun into a magazine feeder, so it fires from its own
    // magazine and is topped up by the auto-reload instead of drawing straight from the gunner's
    // inventory every shot (see VehicleWheelEntity.updateReload). No `magazine size` = belt feed, which
    // is the historical behaviour and what `magazine type: "chain"` describes.
    public boolean magazineFed() {
        return this.magazineSize > 0;
    }

    // `magazine type: "ammo rack"` is a self-loading rack: it tops itself up even with no gunner and
    // while another weapon of the station is selected, and it does not draw from a player inventory.
    public boolean ammoRack() {
        return magazineFed() && "ammo rack".equalsIgnoreCase(this.magazineType.trim());
    }

    // The consumed round item (built-in registry; Items.AIR when the ammo id doesn't resolve).
    public Item ammoItem() {
        try {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(this.ammo));
            return item != null && item != Items.AIR ? item : Items.AIR;
        } catch (Exception e) {
            return Items.AIR;
        }
    }

    // The weapon's visual spec; never null (a weapon that authors no `texture` block carries EMPTY).
    public WeaponTextureSpec textureSpec() {
        return this.texture != null ? this.texture : WeaponTextureSpec.EMPTY;
    }
}

