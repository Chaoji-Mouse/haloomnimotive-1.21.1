package com.cmhh.haloomnimotive.client.sound;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.entity.client.SeatCameraAnchor;
import com.cmhh.haloomnimotive.pack.model.ChassisSoundSpec;
import com.cmhh.haloomnimotive.pack.model.PartSoundSpec;
import com.cmhh.haloomnimotive.pack.model.WeaponDef;
import com.cmhh.haloomnimotive.pack.model.WeaponEntry;
import com.cmhh.haloomnimotive.pack.model.WeaponMount;
import com.cmhh.haloomnimotive.pack.model.WeaponSoundSpec;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

// The chassis's one-shot sounds: the fall / crash / hurt impacts, plus the tire skid squeal
// (docs/engine-sound.md). Separate from EngineSoundManager because these are EVENTS at a place, not a mix
// that follows engine speed - see ChassisSoundSpec for the data.
//
// WHY CLIENT-SIDE, when damage is server-authoritative: the sound fragments have to be addressed by a sound
// ID that is NOT registered in any `sounds.json`, which only works when this mod builds the `Sound` itself
// and overrides resolve() (see PackSoundInstance). A server broadcast goes through vanilla's client
// handler, which resolves against the registry and would silently drop every one of them. So the events are
// detected on the client instead - which is sound, because the physics that produces them (fall speed,
// collision, drift state) is simulated identically on both sides. The one thing the client cannot see is the
// resulting HP, so the sounds key off the DETECTED event, never off a damage number.
//
// A folder is enumerated once and cached: a pack adds variety by dropping more .ogg files into the folder,
// with no data or code change. A folder that is missing or empty means that event is simply silent.
public final class VehicleSoundManager {

    // Hull one-shots fire on EVERY occurrence of their event - a landing, a wall hit, being shot - with no
    // speed, height or damage threshold. The remaining constants are therefore only about LEVEL, not about
    // whether to play. They are commented per-event at the call site.

    // --- Tire squeal ---
    // The squeal fires ONCE per skid: on the rising edge of drifting / wall sliding. It is not held for the
    // whole slide - a single squeal marks the moment grip breaks, which is the instant the driver reacts to.
    private static final double SKID_MIN_SPEED = 5.0; // m/s

    private static final class State {
        // Whether the tires were sliding last tick, so the squeal fires on the RISE only. Without this it
        // would restart every tick the slide continued.
        boolean wasSliding;
        // Highest attack/explosion counter seen for this vehicle, so the `hurt` one-shot fires on the CHANGE
        // rather than on every tick the vehicle happens to have been hit at some point.
        long lastHurtEvents;
        // Same idea for weapon fire: the last shot counter seen per STATION, so each round's audio fires
        // exactly once, with that station's own weapon sound, at that station's own muzzle.
        final Map<Integer, Long> lastFired = new HashMap<>();
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    // Folder -> the .ogg sound IDs found in it, or null for "already looked, nothing there".
    private static final Map<ResourceLocation, List<ResourceLocation>> FOLDERS = new HashMap<>();
    private static final RandomSource RANDOM = RandomSource.create();

    // Volumes: the one-shots are mastered quiet (measured -16..-30 dBFS), so they are lifted a little to sit
    // alongside the engine mix. Tuned by ear, not by measurement.
    private static final float IMPACT_VOLUME = 1.6F;
    private static final float LANDING_VOLUME = 1.4F;
    private static final float HURT_VOLUME = 1.4F;
    private static final float SKID_VOLUME = 1.2F;

    // --- Weapon fire ---
    // A pack's weapon audio is a single decaying shot (measured on `hmg_fire.ogg`: 1.15 s, -16 dB at the
    // attack falling to -46 dB by the tail, so it dies away on its own). It is therefore played once per
    // round with no looping and no envelope of our own - at 600 rpm the two-tick spacing is shorter than the
    // sample, so consecutive rounds overlap into a burst exactly as they should.
    private static final float WEAPON_VOLUME = 1.4F;
    // Consecutive rounds from ONE file would otherwise be bit-identical and phase-locked, which reads as a
    // synthetic buzz rather than gunfire. A couple of percent of pitch scatter is enough to break that up.
    private static final float WEAPON_PITCH_JITTER = 0.03F;
    // The weapon IMPACT one-shots (hit / super_hit / kill). Set by the same reasoning as the hull one-shots:
    // they are mastered quiet and have to sit on top of the engine mix and the gun itself, and unlike the gun
    // they are NOT pitch-jittered - each is a distinct, recognisable cue (a hit, a telling hit, a kill), and
    // wobbling a cue's pitch only makes it harder to tell from its neighbours. Kept equal to WEAPON_VOLUME
    // because a hit should read as loud as the shot that caused it.
    private static final float IMPACT_EVENT_VOLUME = 1.4F;

    private VehicleSoundManager() {
    }

    // Called once per client tick from HaloOmniMotiveClient, alongside EngineSoundManager.
    public static void tick(LocalPlayer localPlayer) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || localPlayer == null) {
            STATES.clear();
            FOLDERS.clear();
            return;
        }
        for (var entity : level.entitiesForRendering()) {
            if (entity instanceof VehicleWheelEntity vehicle) {
                updateVehicle(vehicle);
            }
        }
        // Drop state for vehicles that are gone, so the map cannot grow across a long session.
        Iterator<Map.Entry<Integer, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, State> entry = it.next();
            if (level.getEntity(entry.getKey()) == null) {
                it.remove();
            }
        }
    }

    private static void updateVehicle(VehicleWheelEntity vehicle) {
        // Consume the physics events FIRST and unconditionally: they are take-and-clear, so leaving them
        // pending (because the vehicle happens to be far away this tick) would fire a stale clang the moment
        // the player drove back into range. An event that was out of earshot is simply dropped.
        VehicleWheelEntity.Impact impact = vehicle.consumeImpact();
        VehicleWheelEntity.Landing landing = vehicle.consumeLanding();
        // Same reasoning for the attack counter: read it before the earshot gate and remember it either way,
        // so a hit taken while out of range is consumed rather than replayed on the way back in.
        long hurtEvents = vehicle.getHurtEvents();
        // Per STATION shot counters: each turret's audio must come from its own weapon specs at its own
        // muzzle, so the client diffs a counter per station (`n<slot>` in the sync tag) instead of one
        // vehicle-wide count. Read before the earshot gate and remembered either way, so a burst fired
        // out of earshot is consumed rather than replayed on the way back in.
        List<WeaponMount> mounts = vehicle.getWeaponMounts();
        long[] shotsFired = new long[mounts.size()];

        State state = STATES.computeIfAbsent(vehicle.getId(), k -> new State());
        boolean wasHurt = hurtEvents != state.lastHurtEvents;
        state.lastHurtEvents = hurtEvents;
        // A counter rather than a flag keeps this exact even if the server fired more than one round
        // between two client ticks. First sight starts AT the current value, so a vehicle that already
        // fired before it came into view does not replay that burst.
        for (int i = 0; i < mounts.size(); i++) {
            int slot = mounts.get(i).slotIndex();
            long now = vehicle.getStationFiredEvents(slot);
            Long last = state.lastFired.put(slot, now);
            shotsFired[i] = last == null ? 0L : Math.max(0L, now - last);
        }

        // Everything else costs per-vehicle work, so gate the rest on being in earshot. The state is kept
        // (rather than removed) so the slide edge is remembered while the vehicle is briefly out of range.
        if (distanceToCamera(vehicle) > EngineSoundInstance.AUDIBLE_RADIUS) {
            return;
        }
        ChassisSoundSpec spec = vehicle.getChassisSound();

        // ONE EVENT, ONE SOUND - and the sound only speaks when the event actually COST the hull something.
        // Both flags are decided on the entity, on both sides, from the same maths the damage uses, so the
        // audio follows the damage without the client being able to read HP (collision damage and fall damage
        // both move the same HEALTH field, so HP alone cannot say which happened).
        //
        // `hurt` is the third event and is NOT gated on damage at all: the counter is only ever bumped by an
        // attack or an explosion (VehicleWheelEntity.hurt), so its mere presence already means "was hit".
        if (impact.hurt()) {
            playRandomFrom(vehicle, spec.crash(), IMPACT_VOLUME, impactPitch(impact.impactSpeed()));
        }
        if (landing.hurt()) {
            playRandomFrom(vehicle, spec.fall(), LANDING_VOLUME, impactPitch(landing.impactSpeed()));
        }
        if (wasHurt) {
            playRandomFrom(vehicle, spec.pickHurt(RANDOM), HURT_VOLUME, 1.0F);
        }
        for (int i = 0; i < mounts.size(); i++) {
            if (shotsFired[i] > 0L) {
                playWeaponFire(vehicle, mounts.get(i), shotsFired[i]);
            }
        }

        // --- Tire squeal (ONE shot per skid, on the rising edge) ---
        // The audio comes from the equipped WHEEL part (the tire is what skids); no wheel audio = no squeal.
        PartSoundSpec tire = vehicle.getTireSound();
        // `onGround()` is not usable here: a remote client does not run move(), and its onGround flag stays
        // false. The sliding state itself is only set while grounded on the authority that simulates physics.
        boolean sliding = tire != null && tire.folder() != null
                && vehicle.getDisplaySpeed() > SKID_MIN_SPEED
                && (vehicle.isDrifting() || vehicle.isWallSliding());
        if (sliding && !state.wasSliding) {
            // Only on the RISE: entering a slide (or switching from wall-scrape to drift) squeals once. Held
            // slides stay silent after that - the sound marks the loss of grip, it does not track it.
            playRandomFrom(vehicle, tire.folder(), SKID_VOLUME * tire.volume(), 1.0F);
        }
        state.wasSliding = sliding;
    }

    // One station's shots since the last client tick, each positioned at that station's TRUE barrel tip.
    //
    // The origin matters more here than for the other one-shots: a turret muzzle sits a couple of blocks out
    // from the vehicle's centre and swings with the aim, so anchoring the shot at the vehicle would smear the
    // gun's direction. SeatCameraAnchor.muzzleWorld resolves the barrel tip from the same PER-STATION synced
    // turret yaw/barrel pitch the round is actually fired along, and it is the SAME helper the projected
    // crosshair uses, so the sound sits exactly where the rounds leave.
    //
    // The weapon spec is the station's SELECTED weapon - the gun that actually fired - so two turrets with
    // different `sound` blocks sound different, and one turret firing never plays the other one's audio.
    //
    // Falls back to the vehicle's centre when the part has no `muzzle` rig (a weapon fired from the seat has
    // no barrel to find) - audible, just not directional.
    private static void playWeaponFire(VehicleWheelEntity vehicle, WeaponMount mount, long shots) {
        WeaponEntry entry = mount.entry(vehicle.selectedWeaponIndex(mount.slotIndex(), mount.weapons().size()));
        WeaponDef weapon = entry.weapon();
        WeaponSoundSpec sound = weapon == null ? null : weapon.sound();
        if (sound == null || sound.isEmpty()) {
            return; // this weapon authored no audio
        }
        Vec3 muzzle = null;
        if (entry.muzzle() != null) {
            // partialTick 0: the shot is an EVENT, not an interpolated animation, so it belongs to the
            // tick it happened on rather than to a fraction between two.
            muzzle = SeatCameraAnchor.muzzleWorld(vehicle, mount.slotIndex(), entry.muzzle(), 0.0F);
        }
        double x = muzzle != null ? muzzle.x : vehicle.getX();
        double y = muzzle != null ? muzzle.y : vehicle.getY() + 1.0;
        double z = muzzle != null ? muzzle.z : vehicle.getZ();
        for (long s = 0; s < shots; s++) {
            playOne(sound.folder(), x, y, z, WEAPON_VOLUME * sound.volume(), weaponPitch());
        }
    }

    // Slight per-shot pitch scatter, so a burst from a single-file folder is not ten identical phase-locked
    // copies of the same sample (see WEAPON_PITCH_JITTER).
    private static float weaponPitch() {
        return 1.0F + (RANDOM.nextFloat() * 2.0F - 1.0F) * WEAPON_PITCH_JITTER;
    }

    // One weapon IMPACT one-shot (hit / super_hit / kill), sent by the server to the crew of the firing
    // vehicle and played at the point the round actually struck - see WeaponImpactSoundPayload for why this
    // event, unlike every other sound in this manager, arrives as a packet instead of being recomputed from
    // synced state. `id` is a pack identifier (folder or single file), the same accepted forms as `fire`.
    //
    // No state is kept: the event already happened, exactly once, on the server. A weapon that authored no
    // impact audio never reaches here - the server does not send the payload.
    public static void playImpact(ResourceLocation id, Vec3 at, float volume) {
        playOne(id, at.x, at.y, at.z, IMPACT_EVENT_VOLUME * volume, 1.0F);
    }

    // ONE sound from a pack identifier, used by the weapon fire (a gun does not need a folder of variants to
    // sound right, and a pack often ships a single shot per gun).
    //
    // Accepts EITHER form, which is what keeps the identifier from being a trap:
    //   - a FOLDER (`.../weapon/hmg_fire`) holding one or more .ogg  -> pick one at random, as everywhere else
    //   - a single FILE  (`.../weapon/hmg_fire.ogg`)                 -> play it directly
    //
    // The second form exists because the folder convention is not obvious from the outside: `fire` sits in the
    // same "this is a folder" family as `fall`/`crash`/`hurt`, so naming a FILE in it is the natural mistake,
    // and silently playing nothing is a bad way to find that out. Detecting the file is cheap - the resource
    // manager already has an index of every .ogg - and it cannot collide with a folder, whose own name has no
    // extension.
    private static void playOne(ResourceLocation id, double x, double y, double z, float volume, float pitch) {
        if (id == null) {
            return;
        }
        List<ResourceLocation> files = filesIn(id);
        ResourceLocation file;
        if (!files.isEmpty()) {
            file = files.get(RANDOM.nextInt(files.size())); // folder form: random variant
        } else {
            ResourceLocation single = soundFile(id);
            if (single == null) {
                return;
            }
            file = single; // single-file form
        }
        Minecraft.getInstance().getSoundManager().play(
                new PackSoundInstance(file, id, x, y, z, volume, pitch));
    }

    // A pack identifier that names a FILE, e.g. `ns:sounds/weapon/hmg_fire` or `ns:sounds/weapon/x.ogg`, as
    // the vanilla sound ID `Sound` must be built from. Returns null when no such .ogg is in the loaded packs,
    // so a typo stays silent rather than throwing.
    private static ResourceLocation soundFile(ResourceLocation id) {
        String path = id.getPath();
        if (!path.startsWith("sounds/")) {
            path = "sounds/" + path;
        }
        if (!path.endsWith(".ogg")) {
            path = path + ".ogg";
        }
        ResourceLocation full = id.withPath(path);
        return Minecraft.getInstance().getResourceManager().getResource(full).isPresent()
                ? idFromFile(full)
                : null;
    }

    // Distance from the camera to the vehicle's centre (same measure the engine mix uses).
    private static float distanceToCamera(VehicleWheelEntity vehicle) {
        net.minecraft.world.phys.Vec3 eye =
                Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        return (float) Math.sqrt(vehicle.distanceToSqr(eye));
    }

    // Higher impact speed -> slightly higher pitch, which reads as "harder" without a second sample.
    private static float impactPitch(double impactSpeed) {
        return (float) Math.min(1.3, 0.9 + impactSpeed * 0.02);
    }

    // Plays one random .ogg from `folder`, positioned at the vehicle. Silently does nothing when the folder
    // is unauthored or has no .ogg in it, so a pack can ship the feature one folder at a time.
    private static void playRandomFrom(VehicleWheelEntity vehicle, ResourceLocation folder,
            float volume, float pitch) {
        if (folder == null) {
            return;
        }
        List<ResourceLocation> files = filesIn(folder);
        if (files.isEmpty()) {
            return;
        }
        ResourceLocation file = files.get(RANDOM.nextInt(files.size()));
        Minecraft.getInstance().getSoundManager().play(new PackSoundInstance(file, folder,
                vehicle.getX(), vehicle.getY(), vehicle.getZ(), volume, pitch));
    }

    // Enumerates (and caches) the .ogg files inside a pack folder. The resource manager already knows every
    // .ogg the loaded packs provide, so this is a filter over that index rather than a directory walk - it
    // therefore sees player packs and bundled packs identically.
    private static List<ResourceLocation> filesIn(ResourceLocation folder) {
        List<ResourceLocation> cached = FOLDERS.get(folder);
        if (cached != null) {
            return cached;
        }
        String prefix = folder.getPath() + "/";
        List<ResourceLocation> found = new ArrayList<>();
        var resources = Minecraft.getInstance().getResourceManager()
                .listResources(folder.getPath(), p -> p.getPath().endsWith(".ogg"));
        for (ResourceLocation rl : resources.keySet()) {
            if (rl.getNamespace().equals(folder.getNamespace()) && rl.getPath().startsWith(prefix)) {
                found.add(idFromFile(rl));
            }
        }
        FOLDERS.put(folder, found);
        return found;
    }

    // A file location (ns:sounds/appearance/hit/hit1.ogg) -> the vanilla sound ID (ns:appearance/hit/hit1),
    // which is what `Sound` must be built from - Sound.getPath() re-adds "sounds/" and ".ogg".
    private static ResourceLocation idFromFile(ResourceLocation file) {
        String path = file.getPath();
        if (path.startsWith("sounds/")) {
            path = path.substring("sounds/".length());
        }
        if (path.endsWith(".ogg")) {
            path = path.substring(0, path.length() - ".ogg".length());
        }
        return file.withPath(path);
    }
}
