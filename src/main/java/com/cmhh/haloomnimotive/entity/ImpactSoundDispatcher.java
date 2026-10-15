package com.cmhh.haloomnimotive.entity;

import com.cmhh.haloomnimotive.network.WeaponImpactSoundPayload;
import com.cmhh.haloomnimotive.pack.model.WeaponSoundSpec;
import com.cmhh.haloomnimotive.pack.model.WeaponSoundSpec.ImpactKind;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.network.PacketDistributor;

// Turns "this round hit that entity" into the crew's impact one-shot: classifies the outcome, picks the sound
// the firing weapon authored for it, and sends it to every player riding the firing vehicle.
//
// WHY THE SERVER OWNS THIS EVENT: the two inputs are server-only. The damage is server-authoritative (and
// `hurt()` returning false is how an invulnerable or already-dying target is recognised), and a `kill` can
// only be seen from the HP the client never gets. The client-side half of this sound system recomputes its
// events from synced state precisely so it needs no packets (docs/engine-sound.md §8); this event cannot be
// recomputed, so it is the one that travels (see WeaponImpactSoundPayload).
//
// WHY THE CREW, NOT THE SHOOTER: `hit` / `super_hit` / `kill` are authored per WEAPON, but they are heard by
// everyone aboard - the same audience the vehicle's own sounds already have. That is what the field means: it
// tells the crew what their gun is doing, a job the gunner cannot do alone while looking down a sight.
public final class ImpactSoundDispatcher {

    private ImpactSoundDispatcher() {
    }

    // Score one connected round and dispatch the matching sound. `damage` is the damage the round DEALT (the
    // weapon's damage after distance falloff), `target` is read AFTER it took the hit so a kill is already
    // visible on it, and `shooter` is the round's owner (the gunner), which is how the firing vehicle is
    // found - the round's own `getOwner()`.
    //
    // Never called for a hit the target shrugged off: the caller gates on `hurt()`'s answer, so a shield
    // deflection or an invulnerable target stays silent rather than reporting damage that never landed.
    public static void dispatch(Entity target, float damage, WeaponSoundSpec sound, Vec3 at, Entity shooter) {
        if (sound == null || sound.isEmpty()) {
            return; // this weapon authored no impact audio: nothing to score, and no packet to send
        }
        if (shooter == null || !(shooter.getRootVehicle() instanceof VehicleWheelEntity vehicle)) {
            return; // nobody is riding anything: the crew this sound is FOR does not exist
        }
        ResourceLocation id = sound.impact(classify(target, damage));
        if (id == null) {
            return; // the outcome that happened is unauthored; the other keys stay independent of it
        }
        for (Entity passenger : vehicle.getPassengers()) {
            if (passenger instanceof ServerPlayer player) {
                PacketDistributor.sendToPlayer(player, new WeaponImpactSoundPayload(id, at, sound.volume()));
            }
        }
    }

    // What the round did, by precedence: a KILL is a kill even though it necessarily also cleared the
    // super-hit bar, so the three sounds never overlap on one impact. `>=` (not `>`) on the half-HP bar is
    // what the field asks for, and the bar is read from the target's CURRENT max HP - a mob with a modifier
    // or an equipment bonus is scored against the HP it actually has.
    private static ImpactKind classify(Entity target, float damage) {
        if (target instanceof LivingEntity living) {
            if (living.isDeadOrDying()) {
                return ImpactKind.KILL;
            }
            if (damage >= living.getMaxHealth() * 0.5F) {
                return ImpactKind.SUPER_HIT;
            }
        }
        return ImpactKind.HIT;
    }
}
