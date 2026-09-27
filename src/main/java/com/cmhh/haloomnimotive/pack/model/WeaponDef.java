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
//   fire mode     - "automatic" holds to fire; anything else ("single"/"semi") is one round per press
//   explosion     - optional impact blast of the round (ExplosionDef); NONE = plain kinetic impact
public record WeaponDef(
        String ammo,
        int rpm,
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
        int magazineSize,
        int reloadTimeTicks,
        int reloadAmount,
        String fireMode,
        ExplosionDef explosion) {

    // Rounds per tick -> ticks between shots. rpm 600 = 10 rps = one round every 2 ticks.
    public int intervalTicks() {
        return Math.max(1, (int) Math.round(1200.0 / Math.max(1, this.rpm)));
    }

    // Heat shed per tick, every tick (see VehicleWheelEntity.updateWeaponSlot). Firing adds `heatPerShot`
    // every intervalTicks, so the gun only climbs if heatPerShot > coolingPerTick * intervalTicks - set
    // cooldown at or above heatPerShot / intervalTicks and the gun never heats up while being fired.
    public int coolingPerTick() {
        return Math.max(0, this.cooldownTicks);
    }

    // Hold-to-fire vs one round per trigger press (see VehicleWheelEntity.updateWeaponSlot). An absent
    // or empty `fire mode` keeps the historical hold-to-fire behaviour, so packs written before the
    // field existed are unaffected.
    public boolean automatic() {
        return this.fireMode.isEmpty() || this.fireMode.equalsIgnoreCase("automatic");
    }

    // Rack-fed gun: a `magazine size` turns the gun into a magazine feeder, so it fires from its own
    // magazine and is topped up by the auto-reload instead of drawing straight from the gunner's
    // inventory every shot (see VehicleWheelEntity.updateReload). No `magazine size` = belt feed, which
    // is the historical behaviour and what `magazine type: "chain"` describes.
    public boolean magazineFed() {
        return this.magazineSize > 0;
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
}
