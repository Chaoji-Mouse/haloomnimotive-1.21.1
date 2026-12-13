package com.cmhh.haloomnimotive.client.sound;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.pack.model.EngineSoundSpec;
import com.cmhh.haloomnimotive.pack.model.LayerPitch;
import com.cmhh.haloomnimotive.pack.model.Powertrain;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

// The engine sound system: every `vehicle_wheel` with a drivetrain and an engine part that authors a
// `sound` directory gets a small stack of looping voices (EngineSoundInstance), crossfaded by engine
// speed so one vehicle sounds like one engine across its whole rev range.
//
// Why a crossfade instead of pitch-shifting ONE loop: a single loop stretched from idle to redline is the
// classic "lawnmower" engine, because a pitch shift scales the whole spectrum proportionally - the timbre
// never changes. Packs ship several loops recorded at increasing engine speeds, so the TIMBRE changes
// across the range the way a real engine's does; the mixer only has to swap between neighbouring loops and
// bend their pitch slightly to fill the gaps.
//
// The audio contract is deliberately data-only (docs/engine-sound.md): a pack drops
// idle.ogg / low.ogg / medium.ogg / high.ogg / max.ogg / redline.ogg into the folder its engine JSON names
// and this class does the rest. A missing layer simply drops out and the survivors re-normalize, so a pack
// can ship a subset while its samples are still being authored, and NO code change is needed to re-tune or
// replace an engine's audio.
//
// Lifecycle: driven from the client tick. A vehicle's voice set is rebuilt whenever its engine sound
// directory changes (engine swapped or removed), the game's audio engine is rebuilt (options change,
// output device switch), or a resource reload re-registered the audio - so this never holds a stale Sound
// across a pack reload.
public final class EngineSoundManager {

    // --- Mix tuning ---------------------------------------------------------------------------------
    // WHERE the loops sit in the rev range lives on EngineSoundSpec (the pack's knots), because that is
    // part of the pack's audio contract. The constants below are the presentation layer only: how loud,
    // how bright, how far the engine carries, and how much of it is load rather than revs.

    // Overall gain of the mix. Below 1.0 because crossfaded layers overlap and the source loops are
    // already mastered loud.
    private static final float MASTER_GAIN = 0.85F;
    // Volume at idle, plus the extra available up to redline.
    //
    // THESE TRACK THE RECORDINGS' OWN LEVELS, which is the point. The takes are not equally loud - on the
    // shipped set the redline take is the LOUDEST, about 2.4 dB above the quiet middle ones. A rev curve that
    // RISES into the top of the range therefore doubles up on that (the take is already louder AND the mixer
    // pushes it further), so the top end shouts. The curve used to run 0.70 -> 1.00 while the takes ran the
    // other way; measured against the takes' own levels, a near-flat curve is what keeps the mix even.
    private static final float GAIN_IDLE = 0.88F;
    private static final float GAIN_REV = 0.12F;
    // Extra gain from engine LOAD (throttle), on top of the rev term - the "under load" bark.
    private static final float GAIN_LOAD = 0.12F;
    // Pitch is PER LAYER and comes from LayerPitch: a take is played at 1.0 when the engine is at the rpm that
    // take was recorded at (its own band) and is resampled by however far the engine has moved from there. That
    // is what makes the pitch continuous across a hand-over instead of stepping, which is why there is no
    // shared pitch curve any more.
    // NOTE: there is deliberately no pitch-from-load constant any more. That was a pitch shift on top of the
    // recordings (see voicePitch) and the loops are meant to be heard as recorded.
    // Idle "lumpy cam" wobble: amplitude modulation at the firing frequency, faded out as revs rise.
    private static final float RUMBLE_DEPTH = 0.06F;
    // A V8 fires 4 times per crank revolution, so the wobble frequency is rpm/60 * 4.
    private static final float V8_FIRING_ORDER = 4.0F;

    // --- Load estimation ----------------------------------------------------------------------------
    // Load (throttle) is not synced, so it is inferred from how fast the engine speed is CLIMBING: a
    // quickly rising crank is an engine pulling, a steady one is cruising. Normalising the rate by the rev
    // range makes this gear-independent, so it behaves identically for the driver (who predicts locally)
    // and for a remote viewer (who only sees synced RPM).
    private static final float LOAD_REFERENCE_RPM_PER_SEC = 6000.0F;
    private static final float LOAD_TIME_CONSTANT = 0.25F; // s, low-pass on the RPM rate

    // Volume ramp applied when a voice is first created, so a vehicle that appears nearby fades in rather
    // than popping. The first tick therefore stays at full gain - the value SoundEngine latches as the
    // voice's attenuation range (see EngineSoundInstance.AUDIBLE_RADIUS).
    private static final float START_GAIN = 1.0F;
    private static final float GAIN_RISE_PER_TICK = 0.05F;
    private static final float GAIN_FALL_PER_TICK = 0.10F;

    // --- Concurrent engine budget -------------------------------------------------------------------
    // Every engine voice is a separate looping OpenAL source. A V8 resolves ~20 voices and a V12 ~52, so
    // an unbounded set of nearby vehicles exhausts the sound engine's channels and silences other effects.
    // Keep only the nearest vehicles that fit in a total voice budget; farther/extra engines are stopped.
    // This is deliberately a coarse budget: packs are free to ship dense layer sets, but the client only
    // pays for a bounded number of them at once.
    private static final double MAX_ENGINE_DISTANCE = 40.0;
    private static final int MAX_ACTIVE_ENGINE_VOICES = 80;

    private record EngineCandidate(int id, VehicleWheelEntity vehicle, double distance) {
    }

    // Easing of the engine speed the MIX reads.
    //
    // The sound must NOT follow raw RPM: a gear change moves it in a single tick (an upshift at the shift
    // point snaps 7000 -> 5570), and hard-cutting the mix on that tick makes the engine crack instead of
    // sweeping. Easing it makes the audio travel through the same intermediate revs the needle does, which
    // is what "smooth like the needle" means in practice.
    //
    // The easing is NOT applied here: it happens once, in VehicleWheelEntity.updateEngineSpeed, so that the
    // synced value the mix reads is already the swept one and the HUD needle reads exactly the same number.
    // The rule (and its tie to the shift window) is Powertrain.displayEase - see there for why a fixed rate
    // was wrong.

    // --- Layer hand-over rate limit (the "dense pack" fix) ---
    //
    // The mix is a TENT BASIS over rev: the two recordings whose bands bracket the current revs share the
    // sound, and crossing a band hands over from one to the next. That basis is continuous, so it cannot
    // crack - but it scales with the PACK, not with the engine. A shift drops the crank by the gearbox's
    // ratio step (about 29% of the rev range on the shipped 6-speed) in `shift time` ticks, so the number of
    // recordings stitched together inside half a second is 0.29 x (layers - 1):
    //
    //     v8  pack:  idle + 1..8  + redline = 10 layers ->  2.65 hand-overs  (one per 3.8 ticks)
    //     v12 pack:  idle + 1..33 + redline = 35 layers -> 10.00 hand-overs  (one per 1.0 ticks)
    //
    // Same engine speed drop, same window - but the V12 stitched four times as many recordings into it, and
    // in the worst single tick it handed over 3.9 times. Each take is a different recording at a different
    // playback rate (LayerPitch), so that is heard as the mix coming apart exactly at the shift.
    //
    // The limiter caps how fast the MIX's revs may travel, in BANDS PER TICK, so it is expressed against the
    // pack's own layer count rather than a fixed rev rate - a dense pack is slowed and a sparse one is left
    // alone, which is the property that keeps this robust if a pack ships 5 layers or 50.
    //
    // Why a rate limit and not another low-pass: the revs sit still at a steady cruise, so ANY target-chasing
    // filter converges and tracks exactly - both are transparent in normal driving. They differ in the
    // transient, and only a rate limit bounds the worst case. An exponential settles fast at first and then
    // crawls, so it still moves (and still hands over) fastest at the very start of a shift, which is the one
    // moment that must not be hurried.
    //
    // 1.0 bands/tick = at most one recording handed over per tick, where the unthrottled V12 did 3.93 in a
    // single tick. Measured on the two shipped packs (tools/MixRateProbe.java):
    //
    //     rate (bands/tick)   v8 worst tick   v12 worst tick   v12 hand-over span
    //        unlimited            1.04            3.93            ~5 ticks
    //              0.50            0.50            0.50            20 ticks
    //              1.00            1.00            1.00            10 ticks   <- chosen
    //              1.50            1.04            1.50             7 ticks
    //
    // 1.0 is the LOWEST rate that leaves ordinary driving completely alone: a full-throttle pull sweeps the
    // range in about 3 s, which the V12 needs 0.57 bands/tick for (the V8 needs 0.15). Anything below that
    // would start slowing the mix during a plain acceleration, which would be audible as the sound trailing
    // the tacho - the limiter would stop being a shift-only fix. At 1.0 the V12's hand-over spreads across
    // exactly the 10-tick shift window it belongs to, and the V8 is barely touched (its natural 1.04).
    private static final float MIX_MAX_BANDS_PER_TICK = 1.0F;

    // Downshifts are pitched down a touch so an upshift and a downshift do not sound identical with only one
    // sample to work from (docs/engine-sound.md).
    private static final float SHIFT_PITCH_DOWN = 0.92F;

    // One-off diagnostics for the engine audio. Logs, once per vehicle per mount, what the pack actually
    // resolved to and which events fired - enough to tell "the file was not found" from "the mix is wrong"
    // without guessing. Turn off once the audio is behaving.
    private static final boolean DEBUG_ENGINE_SOUND = false;
    private static final Map<Integer, Boolean> DIAGNOSED = new HashMap<>();

    // Gain of the ignition one-shot played when a player takes the driver's seat. A start-up is a prominent,
    // discrete event, so it sits above the loop mix rather than inside it.
    private static final float START_VOLUME = 1.0F;

    // Length of the shipped `start.ogg` (3.85 s, measured), which is what PLACES the fade: the ramp runs over
    // the last 0.75 s of this window, so it lands on the sample's own end.
    //
    // This has to be the real length rather than a generous ceiling. A ceiling large enough to cover any
    // start-up would let the sample finish on its own and hit silence BEFORE the window was up - the voice
    // would never fade at all, and `start.ogg` (a flat take that is still at full level on its last sample)
    // would snap exactly as before. There is no duration to read at runtime - a `Sound` carries an id, not
    // decoded audio - so a pack shipping a longer start-up should raise this, or trim its sample so it decays.
    //
    // If the .ogg is SHORTER than this the voice simply goes silent early; if it is LONGER, the tail is faded
    // instead of cut. Either way the fade itself is never skipped.
    private static final float START_SAMPLE_SECONDS = 3.85F;

    // A queued voice only becomes "active" once the sound engine has actually started it, which needs the
    // ogg decoded off-thread. Until then SoundManager.isActive() reports false, so the liveness check below
    // waits this long before concluding a voice is really gone - otherwise every freshly created voice set
    // would be torn down and rebuilt each tick while its buffers load.
    private static final int LIVENESS_GRACE_TICKS = 60;

    // --- Throttle blend (loaded take vs coasting `_i` take) ---
    // A slot's rev-band weight is split between its two takes by this share: 1 = the loaded take alone,
    // 0 = the coasting take alone. Eased every tick, because swapping between the two sets is a change of
    // MATERIAL and a step there clicks just as a step in engine speed would.
    //
    // A GEAR CHANGE counts as OFF throttle: the shift cuts torque completely (Powertrain.SHIFT_TORQUE_SCALE
    // = 0), so the engine really is coasting for the whole `shift time` and the blend should follow it down
    // and back up. The easing is therefore tied to the shift window (Powertrain.displayEase), the same way
    // the rpm sweep is, so the "lift" completes as the shift does.
    private static final float THROTTLE_EASE_SECONDS = 0.20F;

    private static final class Active {
        final EngineSoundSpec authored;   // the pack's authored block (folder + volume + knots)
        final EngineSoundSpec spec;       // the same spec with its playable layers resolved
        final List<EngineSoundInstance> voices = new ArrayList<>(EngineSoundSpec.layerCount());
        // The layer each voice is playing, PARALLEL to `voices`. Kept because the two lists no longer share
        // an index with spec.layers(): a layer whose .ogg appears later is appended while the mix is already
        // running, and the shorter of the two would otherwise be mis-blended against the wrong band.
        final List<EngineSoundSpec.Layer> voiceLayers = new ArrayList<>(EngineSoundSpec.layerCount());
        // For each voice, the index of its coasting (`_i`) partner, or -1 when that slot has none. Built once
        // by buildVoices, so the mix never has to guess a pairing from list order (see the mix in
        // updateVehicle). -1 also means "this slot keeps its loaded take at every pedal position".
        int[] offPartner = new int[0];
        // Gear-change one-shots still sounding. Separate from `voices` because they are played directly
        // (not queued as ticking sounds) and are reaped when they finish rather than when the mix is rebuilt.
        final List<ShiftSoundInstance> shifts = new ArrayList<>(2);
        // Ignition one-shots still fading. Tickable (they ramp themselves out), so they are queued rather
        // than played, and are reaped once FadingOneShotSoundInstance reports it has reached silence.
        final List<FadingOneShotSoundInstance> startSounds = new ArrayList<>(2);
        float gain = START_GAIN;
        float prevRpm;
        boolean hasPrevRpm;
        // The revs the MIX and the PITCH are actually using, which is `prevRpm` travelling under the
        // MIX_MAX_BANDS_PER_TICK rate limit (see its note). Deliberately NOT the display revs: the needle may
        // sweep a shift as fast as it likes, but the mix must not stitch four recordings into one tick.
        //
        // The pitch has to come off this same value, not off the live revs, because the WEIGHTS come off it:
        // the band weight that decides which take is sounding must be computed from the same rpm the playback
        // rate is. Driving the two from different values (weights from the display-eased revs, pitch from the
        // live ones) is an inconsistency even when it is small, and during a step it is not small at all.
        double mixRpm;
        boolean hasMixRpm;
        // The pack's layer spacing on the rev scale, from the resolved layers: the rev step that hands over
        // from one recording to the next. Used to turn the rate limit's "bands per tick" into a rev rate.
        double bandSpacing;
        float load;   // smoothed [0,1] engine load
        int ageTicks; // ticks since the voice set was built (see LIVENESS_GRACE_TICKS)
        // Last observed shift state, for edge detection: a shiftTimer that RISES (or a gear that CHANGES)
        // means a shift just started. 0 with `hasShiftState` false until the first observation, so merely
        // joining an in-progress shift does not fire a clunk.
        int lastShiftTimer;
        int lastGear = -1;
        boolean hasShiftState;
        // Whether the ENGINE is driving the sound right now, i.e. whether the voices are playing. The engine
        // only runs while a player holds the driver's seat, so this is false while the vehicle sits empty and
        // the voices are stopped; it going true->false->true is a mount, which is when the start one-shot
        // fires. Without this flag an empty seat and a not-yet-resolved engine would look the same, and the
        // start sound would replay every tick.
        boolean voicesRunning;
        // Whether the ignition one-shot has already been fired for the driver who is aboard now. This is NOT
        // the same as `voicesRunning`: since the engine has a `startup time`, mounting no longer starts the
        // loops - the engine cranks first - so "loops are not running" would be true for the whole crank and
        // the start sound would re-fire every tick of it. Cleared when the driver leaves, so the next mount
        // gets its own ignition.
        boolean startFired;
        // The ON-throttle share of the mix, eased 0..1 (0 = fully coasting, 1 = fully loaded). Each slot's
        // rev-band weight is split between its on and its `_i` take by this, so lifting off blends the whole
        // engine from the loaded character to the coasting one instead of switching. Eased because a step
        // would click (see THROTTLE_EASE).
        float mixThrottle;
        boolean hasMixThrottle;

        Active(EngineSoundSpec authored, EngineSoundSpec spec) {
            this.authored = authored;
            this.spec = spec;
        }
    }

    private static final Map<Integer, Active> ACTIVE = new HashMap<>();
    private static final Map<EngineSoundSpec, EngineSoundSpec> SPECS = new HashMap<>();
    // Identity of the SoundManager seen last tick. A different instance means the game rebuilt its audio
    // (an options change, an output-device switch, a resource reload): every voice we hold is dead, so the
    // whole set has to be recreated.
    private static SoundManager lastSoundManager;
    // Phase (in revolutions) of the idle rumble wobble, advanced by rumbleWave.
    private static float rumblePhase;

    // NOTE: there is deliberately no kernel-width constant any more. The mix crossfades exactly two layers
    // (the ones bracketing the current revs) - see kernelWeights for why a wider blend was tried and rejected.

    // --- Mechanical jitter: REMOVED -------------------------------------------------------------------
    // There used to be a small random pitch wobble here (+/-1.5% at 6.3 Hz), meant to stop the ear locking
    // onto a looping sample. It was removed because it is a PITCH SHIFT on top of the recordings: the loops
    // are real engine recordings and the requirement is that they are heard as recorded. The idle rumble below
    // is amplitude-only, so it shapes the loudness without altering what the takes sound like - that is what
    // is kept for the "not a steady tone" character.

    private EngineSoundManager() {
    }

    // Called once per client tick. `localPlayer` is null on the main menu / when disconnected.
    public static void tick(LocalPlayer localPlayer) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        SoundManager sound = mc.getSoundManager();
        if (level == null || localPlayer == null || sound == null) {
            clear();
            return;
        }
        if (sound != lastSoundManager) {
            ACTIVE.clear();
            SPECS.clear();
            lastSoundManager = sound;
        }

        // Every candidate vehicle: alive, drivetrain resolvable, engine authors a sound directory. Then
        // select the nearest few that fit the voice budget; an unbounded set of engine mixes would exhaust
        // OpenAL channels (and CPU) long before the fade distance matters.
        List<EngineCandidate> candidates = new ArrayList<>();
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof VehicleWheelEntity vehicle
                    && vehicle.hasDrivetrain()
                    && vehicle.getEngineSound() != null) {
                double distance = distanceToCamera(vehicle);
                if (distance <= MAX_ENGINE_DISTANCE) {
                    candidates.add(new EngineCandidate(vehicle.getId(), vehicle, distance));
                }
            }
        }
        candidates.sort(Comparator.comparingDouble(EngineCandidate::distance));

        Set<Integer> selected = new HashSet<>();
        int usedVoices = 0;
        for (EngineCandidate candidate : candidates) {
            Active existing = ACTIVE.get(candidate.id());
            EngineSoundSpec resolved = existing != null ? existing.spec
                    : resolve(candidate.vehicle().getEngineSound());
            int voices = resolved.layers().size();
            if (voices <= 0) {
                continue;
            }
            // Always keep the nearest engine; for the rest, stop once the budget would be exceeded.
            if (!selected.isEmpty() && usedVoices + voices > MAX_ACTIVE_ENGINE_VOICES) {
                continue;
            }
            selected.add(candidate.id());
            usedVoices += voices;
            if (usedVoices >= MAX_ACTIVE_ENGINE_VOICES) {
                break;
            }
        }

        // Retire vehicles that vanished, lost their engine, or fell outside the budget/radius. A budget
        // eviction is immediate: the alternative (leaving a full mix running to fade it out) is exactly the
        // channel exhaustion this budget exists to prevent.
        Iterator<Map.Entry<Integer, Active>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Active> entry = it.next();
            if (!selected.contains(entry.getKey())) {
                stop(entry.getValue());
                it.remove();
            }
        }

        for (EngineCandidate candidate : candidates) {
            if (selected.contains(candidate.id())) {
                updateVehicle(sound, candidate.id(), candidate.vehicle());
            }
        }
    }

    // Stops every voice immediately. Used when leaving the world; without it the voices would outlive the
    // level and linger as silence.
    public static void clear() {
        for (Active active : ACTIVE.values()) {
            stop(active);
        }
        ACTIVE.clear();
        SPECS.clear();
        lastSoundManager = null;
    }

    // -------------------------------------------------------------------------------------------------
    // Per-vehicle mix
    // -------------------------------------------------------------------------------------------------

    private static void updateVehicle(SoundManager sound, int id, VehicleWheelEntity vehicle) {
        EngineSoundSpec authored = vehicle.getEngineSound();
        Active active = ACTIVE.get(id);

        // No audio authored at all: drop any voices and stop tracking. (tick() already filters these out,
        // but an engine can be swapped mid-play, so this is the cleanup path.)
        if (authored == null) {
            if (active != null) {
                stop(active);
                ACTIVE.remove(id);
            }
            return;
        }

        // A different engine (or a re-registered resource pack) means a different voice set.
        if (active != null) {
            active.ageTicks++;
            boolean changed = !active.authored.equals(authored);
            boolean dead = active.ageTicks > LIVENESS_GRACE_TICKS && !isStillAlive(sound, active);
            if (changed || dead) {
                stop(active);
                ACTIVE.remove(id);
                active = null;
            }
        }
        if (active == null) {
            EngineSoundSpec spec = resolve(authored);
            if (spec.isEmpty()) {
                return; // no audio present for this engine yet - cheaply retried next tick
            }
            active = new Active(authored, spec);
            ACTIVE.put(id, active);
        }

        // --- The engine exists only while the IGNITION is on ---
        // Off = nobody aboard (the key is off, see VehicleWheelEntity.updateEngineStart), so the loops are
        // stopped rather than left running. The state object stays (with no voices) so that the key-on that
        // follows can be recognised as a RISING edge and fire the start one-shot exactly once. Keyed on the
        // ignition rather than on the driver seat so a crew that changes seats keeps hearing its engine.
        boolean ignition = vehicle.isIgnitionOn();
        if (!ignition) {
            if (active.voicesRunning || active.startFired) {
                // Killing the ignition should also release the ignition SOUND rather than cut it, so the
                // start-up fades out along with the engine it belongs to.
                for (FadingOneShotSoundInstance start : active.startSounds) {
                    start.beginFadeOut();
                }
                active.startSounds.clear();
                if (active.voicesRunning) {
                    stop(active);
                    active.voicesRunning = false;
                }
                // The engine is off, so the next mount is a fresh ignition and gets its own start one-shot.
                active.startFired = false;
            }
            return;
        }
        // The ignition one-shot fires on the MOUNT, not when the engine catches: it IS the cranking sound, so
        // it has to play during the `startup time` and must not be gated on the engine running. It is held to
        // once per mount by its own flag rather than by `voicesRunning`, because with a `startup time` the
        // loops legitimately stay stopped for the whole crank - keying off that would re-fire `start` every
        // tick of it.
        if (!active.startFired) {
            active.startFired = true;
            if (DEBUG_ENGINE_SOUND && DIAGNOSED.put(id, Boolean.TRUE) == null) {
                HaloOmniMotive.LOGGER.info("[engine-sound] mount id={} dir={} loops={} coasting={} start={} shift={}",
                        id, active.spec.directory(), active.spec.layers().size(),
                        active.spec.hasOffThrottle(), active.spec.start(), active.spec.shift());
            }
            if (active.spec.start() != null) {
                // Fading rather than plain: `start.ogg` is a flat take that is still at full level on its last
                // sample, so a non-fading voice is CUT and snaps. See FadingOneShotSoundInstance.
                FadingOneShotSoundInstance start = new FadingOneShotSoundInstance(
                        active.spec.start(), active.spec.directory(),
                        vehicle.getX(), vehicle.getY(), vehicle.getZ(), START_VOLUME, 1.0F,
                        FadingOneShotSoundInstance.lifetimeTicksFor(START_SAMPLE_SECONDS));
                active.startSounds.add(start);
                sound.queueTickingSound(start);
                if (DEBUG_ENGINE_SOUND) {
                    HaloOmniMotive.LOGGER.info("[engine-sound] playing ignition {} ({} ticks)",
                            active.spec.start(),
                            FadingOneShotSoundInstance.lifetimeTicksFor(START_SAMPLE_SECONDS));
                }
            } else if (DEBUG_ENGINE_SOUND) {
                HaloOmniMotive.LOGGER.warn("[engine-sound] mount but NO ignition resolved - "
                        + "start.ogg was not found in {}", active.spec.directory());
            }
        }

        // --- Cranking: the ignition sound plays, the engine's own loops stay SILENT ---
        // Until the crank finishes the engine is not running, so it must not be heard: no idle, no revs.
        // The start one-shot above is the exception because it is the starter motor, which is exactly the
        // sound of this phase. The voices are stopped (not just silenced) so that a loop cannot be heard
        // bleeding through, and so the hand-over when the engine catches is a clean fade-in.
        if (!vehicle.isEngineRunning()) {
            // Reap finished ignition one-shots (they are tickable and stop themselves), then hold the loops off.
            active.startSounds.removeIf(FadingOneShotSoundInstance::isFinished);
            if (active.voicesRunning) {
                stop(active);
                active.voicesRunning = false;
            }
            // Keep the gain topped up so the engine catches at full level rather than fading in from zero
            // when the crank ends (the crank's audible part is the one-shot, which has its own envelope).
            active.gain = 1.0F;
            return;
        }

        if (!active.voicesRunning) {
            // The engine has caught: build the loops if this is the first time (or the voices could not be
            // built before) and let them fade up.
            if (active.voices.isEmpty()) {
                buildVoices(sound, vehicle, active.spec, active.voices, active.voiceLayers);
                active.offPartner = pairOffThrottle(active.voiceLayers);
                active.bandSpacing = bandSpacing(active.voiceLayers);
            }
            active.voicesRunning = !active.voices.isEmpty();
            if (!active.voicesRunning) {
                return; // no loops present yet - the engine is running but silent, retry next tick
            }
        }
        // Reap start-ups that have finished fading, so the list cannot grow.
        active.startSounds.removeIf(FadingOneShotSoundInstance::isFinished);

        // Whatever caught the vehicle out of earshot is already gone from the voice set; a fresh mount just
        // wants the gain to come up from wherever it is.
        updateShiftSounds(sound, active, vehicle);

        // --- Fade in / out ---
        // Out of earshot the voices fade to nothing and are then released, rather than being stopped the
        // tick the vehicle crosses the radius (which would pop). In earshot they fade back up.
        boolean inEarshot = active.voices.size() > 0
                && distanceToCamera(vehicle) <= EngineSoundInstance.AUDIBLE_RADIUS;
        if (inEarshot) {
            active.gain = Math.min(1.0F, active.gain + GAIN_RISE_PER_TICK);
        } else {
            active.gain -= GAIN_FALL_PER_TICK;
            if (active.gain <= 0.0F) {
                stop(active);
                ACTIVE.remove(id);
                return;
            }
        }

        // --- Throttle blend: loaded take vs coasting `_i` take ---
        // The pedal is read as a 0..1 LEVEL (see VehicleWheelEntity.getThrottleLevel) and a shift counts as
        // fully released, because a shift cuts torque completely - the engine genuinely is coasting for the
        // whole `shift time`, so the sound should lift and come back with the pedal.
        float throttleTarget = vehicle.getShiftTimer() > 0 ? 0.0F : (float) vehicle.getThrottleLevel();
        if (active.spec.hasOffThrottle()) {
            if (!active.hasMixThrottle) {
                active.mixThrottle = throttleTarget; // first observation: start where the pedal is
                active.hasMixThrottle = true;
            } else {
                active.mixThrottle += (throttleTarget - active.mixThrottle) * throttleEase(vehicle);
            }
        } else {
            // No coasting takes in this pack: the loaded takes are all there is, so the blend stays open and
            // the crossfade below becomes a no-op.
            active.mixThrottle = 1.0F;
            active.hasMixThrottle = true;
        }
        float onShare = Mth.clamp(active.mixThrottle, 0.0F, 1.0F);

        // --- Engine speed -> rev fraction + load ---
        // The MIX reads the EASED engine speed, not the live one: raw RPM steps in a single tick on a gear
        // change (and on a landing), which would crack the audio instead of sweeping it. The easing itself is
        // applied ONCE, in VehicleWheelEntity.updateEngineSpeed, because the tacho needle must sweep through
        // the same intermediate revs - see Powertrain.displayEase. Easing again here would stack two
        // exponentials and close the gap in ~2.5 ticks instead of the shift's own window.
        float seconds = Math.max(1.0e-4F, Minecraft.getInstance().getTimer().getGameTimeDeltaTicks() / 20.0F);
        double liveRpm = vehicle.getDisplayRpm();
        double rpm = liveRpm;

        // Load is derived from the LIVE reading on purpose: it is the rate of change of the actual engine
        // speed - a value that is itself already eased for display, but the mixer must not smooth it a second
        // time or it would smear the very thing that tells the mix the engine is working.
        float rpmRate = active.hasPrevRpm ? (float) ((liveRpm - active.prevRpm) / seconds) : 0.0F;
        active.prevRpm = (float) liveRpm;
        active.hasPrevRpm = true;

        float targetLoad = Mth.clamp(Math.max(0.0F, rpmRate) / LOAD_REFERENCE_RPM_PER_SEC, 0.0F, 1.0F);
        float loadStep = 1.0F - (float) Math.exp(-seconds / LOAD_TIME_CONSTANT);
        active.load += (targetLoad - active.load) * loadStep;

        float rev = revFraction(vehicle, rpm);

        double pitchIdleRpm = vehicle.getIdleRpm();
        double pitchRedlineRpm = vehicle.getRedlineRpm();

        // --- The mix's own revs: the display value, rate-limited across the layer grid ---
        //
        // `rpm` above is the display value (eased by Powertrain.displayEase over the shift window). That
        // easing exists for the NEEDLE, and it is not enough here: it still sweeps a shift in ~5 effective
        // ticks, which on a 35-layer pack crosses 3.9 recordings in a single tick. This second stage bounds
        // the mix by the pack's own layer spacing, so the number of hand-overs per tick is a constant (see
        // MIX_MAX_BANDS_PER_TICK) and a dense pack is slowed instead of stitched.
        //
        // It is transparent whenever the revs move slowly - a steady cruise, or a full-throttle pull, where
        // the whole range takes seconds - because then the target is already inside the limit on every tick
        // and `mixRpm` lands exactly on it. Only a step (a shift, or a landing) makes the limit bite.
        if (!active.hasMixRpm || active.bandSpacing <= 1.0e-6) {
            active.mixRpm = liveRpm;      // first tick: start where the engine is, never ramp up from 0
            active.hasMixRpm = true;
        } else {
            double maxStep = MIX_MAX_BANDS_PER_TICK * active.bandSpacing * (pitchRedlineRpm - pitchIdleRpm);
            double delta = liveRpm - active.mixRpm;
            active.mixRpm += Math.max(-maxStep, Math.min(maxStep, delta));
        }
        double mixRpm = active.mixRpm;
        rev = revFraction(vehicle, mixRpm);

        // --- Master gain + pitch ---
        // The engine's own rumble wobble stays: it is an amplitude modulation (a real engine's idle is not a
        // steady tone), not a pitch shift, so it does not alter what the recordings sound like.
        float rumble = 1.0F - RUMBLE_DEPTH * (1.0F - rev) * (0.5F + 0.5F * rumbleWave(rpm, seconds));
        // PITCH: per layer, from the layer's own band. It is NOT a shared curve: see LayerPitch for why a shared
        // ratio is the one thing that cannot be made continuous across a hand-over. The receding takes play below
        // their recorded speed and the approaching ones above it, so the two meet at the same sounding pitch.
        // Driven from `mixRpm`, NOT the live revs: the weights above are computed from `mixRpm` too, and the
        // take that decides the sound must be the take the weights picked.
        // spec.volume() is the pack-author's master gain for THIS engine (the `volume` key), so a pack can
        // balance a quiet diesel against a loud V8 without touching the mixer tuning above.
        float master = MASTER_GAIN * active.spec.volume()
                * (GAIN_IDLE + GAIN_REV * rev + GAIN_LOAD * active.load)
                * active.gain * distanceFade(vehicle) * rumble;

        // --- Mix every layer: the band weights from the revs, split over the two throttle takes ---
        float[] weights = kernelWeights(active.voiceLayers, rev);
        // A slot has an ON take and (optionally) a coasting `_i` take on the SAME band. Those two are
        // ALTERNATIVES, not a blend: see THROTTLE_BLEND_WIDTH for why playing both was badly wrong.
        float onWeight = onTakeWeight(onShare);
        float offWeight = 1.0F - onWeight;
        // Equal-power correction for that switch, so the hand-over between the pedal's two characters holds its
        // loudness instead of sagging in the middle.
        float blendGain = (float) (1.0 / Math.sqrt(Math.max(1.0e-6, onWeight * onWeight + offWeight * offWeight)));

        float[] volume = new float[weights.length];
        float sumSq = 0.0F;
        for (int i = 0; i < weights.length; i++) {
            float band = weights[i];
            if (active.offPartner[i] >= 0) {
                volume[i] = band * onWeight * blendGain;
                // The partner takes the complementary share of ITS OWN slot's weight.
                volume[active.offPartner[i]] = band * offWeight * blendGain;
            } else {
                // No coasting take for this slot: the whole band weight stays on the loaded take, so a pack
                // shipping only part of the `_i` set still sounds right where it did ship.
                volume[i] = band;
            }
            sumSq += volume[i] * volume[i];
        }
        // Normalise the band weights over the whole voice set (they already sum to 1 in power, so this is a
        // no-op in practice - it is here so a pack with odd bands cannot blow the level up).
        float norm = sumSq > 1.0e-12F ? (float) (1.0 / Math.sqrt(sumSq)) : 1.0F;

        for (int i = 0; i < active.voices.size(); i++) {
            float level = master * volume[i] * norm;
            // One playback speed PER LAYER, from that layer's band - the take's recorded rpm - and the engine's
            // actual rpm. Both takes of a slot share a band, so the loaded and coasting takes of one slot are
            // always pitched together and switching between them cannot shift the pitch either.
            float pitch = LayerPitch.speed(active.voiceLayers.get(i).band(), mixRpm, pitchIdleRpm, pitchRedlineRpm);
            active.voices.get(i).setMix(Math.max(level, SILENT_VOLUME), pitch);
        }

        // Once a second, report what the mix is actually doing. This is the fastest way to tell "the wrong
        // take is playing" from "the right take is playing but the level or the layers are wrong".
        if (DEBUG_ENGINE_SOUND && vehicle.tickCount % 20 == 0) {
            StringBuilder live = new StringBuilder();
            int sounding = 0;
            for (int i = 0; i < volume.length; i++) {
                if (volume[i] > 1.0e-3F) {
                    sounding++;
                    if (sounding <= 3) {
                        live.append(' ').append(active.voiceLayers.get(i).id().getPath())
                                .append('=').append(String.format("%.2f", volume[i]));
                    }
                }
            }
            HaloOmniMotive.LOGGER.info("[engine-sound] id={} rpm={} rev={} pedal={} onTake={} master={} "
                            + "sounding={} [{} ]",
                    id, (int) rpm, String.format("%.3f", rev), String.format("%.2f", onShare),
                    String.format("%.2f", onWeight), String.format("%.3f", master), sounding, live);
        }
    }

    // How much of a slot's weight the ON (loaded) take gets, for the pedal position `onShare` in [0,1].
    //
    // OUTSIDE a narrow band around the halfway point this is a hard 1 or 0: only ONE of the slot's two takes
    // sounds. That is the point. The two takes are alternate recordings of the same slot and are frequently
    // ANTI-CORRELATED - measured on the shipped set, `redline.ogg` and `redline_i.ogg` correlate at -0.85 and
    // `5.ogg`/`5_i.ogg` at -0.59. Summing them at equal weight (which is what an honest crossfade does) then
    // CANCELS: measured at the redline that cost 8.0 dB and at slot 5 it cost 3.7 dB, hollowing out exactly the
    // bands the two takes share. The engine then sounds nothing like either recording - which is what "it does
    // not sound like my samples" was.
    //
    // Inside the band the two do overlap, but only for a brief moment of pedal travel, and the equal-power
    // correction keeps that moment from dipping. A pedal sweep crosses it in a few ticks, so the cancellation
    // has no time to be heard, whereas holding BOTH at 0.707 for the whole of full throttle made it permanent.
    private static float onTakeWeight(float onShare) {
        if (onShare >= 0.5F + THROTTLE_BLEND_WIDTH) {
            return 1.0F;
        }
        if (onShare <= 0.5F - THROTTLE_BLEND_WIDTH) {
            return 0.0F;
        }
        // Linear across the band, from 1 at its top edge down to 0 at its bottom edge.
        return (onShare - (0.5F - THROTTLE_BLEND_WIDTH)) / (2.0F * THROTTLE_BLEND_WIDTH);
    }

    // Half-width of the ON/OFF hand-over band on the pedal axis. 0.05 means the two takes overlap only while
    // the pedal sits within 0.45..0.55, i.e. ~1 tick of pedal travel.
    //
    // The requirement is that the loaded and coasting takes are NOT mixed: pressing the pedal plays the loaded
    // recordings, releasing it plays the `_i` ones. The narrow band exists only so the switch itself does not
    // click - a true hard cut at one tick is audible as a tick, and both takes being different material means
    // there is no phase relationship to hide it with. Outside this band the weight is a hard 1 or 0.
    private static final float THROTTLE_BLEND_WIDTH = 0.05F;

    // Lowest volume a voice is ever driven to, instead of exactly 0: -80 dB, i.e. inaudible.
    //
    // The mix only really plays one or two takes, so most voices are silent at any moment and it is tempting
    // to set them to 0. Doing that gets them REAPED: the sound engine is free to drop a voice whose volume is
    // zero, and then the next time that layer is wanted it has no channel and never comes back until the set
    // is rebuilt - heard as the engine cutting in and out. Keeping every voice nominally running (at a level
    // far below anything audible, under the engine's own noise floor) means a layer can always be brought in
    // instantly, which is also what makes the crossfade seamless.
    private static final float SILENT_VOLUME = 1.0e-4F;

    // Pitch is NOT computed here any more - see LayerPitch, which needs the layer's own band and the engine's
    // actual rpm. The old shared-curve helper (and the load term and jitter before it) is gone: a single ratio
    // for every layer is exactly what makes a hand-over step audibly, because the two takes being crossfaded
    // were recorded at different rpms.

    // How much of the remaining pedal gap to close this tick. Outside a shift it is a plain time constant; IN a
    // shift it is tied to what is left of the window, so the "lift" the shift represents completes as the
    // gearbox re-engages - the same reasoning as Powertrain.displayEase, which sweeps the revs over the window.
    // Without that tie a long `shift time` would have the engine already back on the loaded take while it was
    // still cutting torque.
    private static float throttleEase(VehicleWheelEntity vehicle) {
        int shiftTimer = vehicle.getShiftTimer();
        if (shiftTimer >= Powertrain.MIN_SHIFT_EASE_TICKS) {
            float tauSeconds = Math.max(1.0e-4F, shiftTimer / 20.0F / 5.0F);
            return 1.0F - (float) Math.exp(-0.05 / tauSeconds);
        }
        return 1.0F - (float) Math.exp(-0.05 / THROTTLE_EASE_SECONDS);
    }

    // Weights for the mix: at most THREE takes sound at once, and the two layers bracketing the current revs
    // always carry most of it.
    //
    // Why not a wider blend. An earlier version spread the weight over every nearby layer with a Gaussian
    // kernel, on the theory that a broader blend makes the timbre drift instead of switching. With the shipped
    // 1..10 sets (bands only 1/11 = 0.091 apart) that put SIX takes in the mix at once, each playing at its own
    // pitch, and the result was audibly harsher and muddier than any of the samples it was made of.
    //
    // THE WEIGHTS ARE A PURE FUNCTION OF THE REVS - deliberately, with no "which pair did we pick last tick"
    // state. An earlier version tracked the chosen pair and kept it until the revs had moved a margin past the
    // hand-over point, to stop a dithering reading from flickering between two adjacent pairs. That hysteresis
    // was the BUG: the keep-window's upper edge was a fixed offset, so once the revs drifted past it the pair
    // silently reverted, and a dithering reading oscillated in and out of the window - flipping the pair AND
    // restarting the crossfade ramp, which is heard as choppiness exactly when crossing a layer.
    //
    // A continuous basis has no such seam. Each layer gets a TENT over its own band, spanning from the band
    // below to the band above, and the ramps of adjacent layers are the SAME ramp (layer k's falling edge is
    // layer k+1's rising edge), so the weight field could not jump even if it wanted to:
    //
    //     layer k:  rises 1 -> 1 across [band(k-1), band(k)], falls 1 -> 0 across [band(k), band(k+1)]
    //
    // At any rev with t the position between bands k and k+1 you get exactly (1-t) at layer k and t at layer
    // k+1, with its neighbours clamped to 0 - i.e. a two-layer crossfade, which is all a hand-over needs. Only
    // inside one band-width of a boundary do three layers carry non-zero weight, and the third is always the
    // smaller one; it is what keeps the hand-over from having an edge.
    //
    // The power correction then makes the sum of squares exactly 1 everywhere: for the two live layers it is
    // (1-t)^2 + t^2, so dividing by its square root holds the mix's loudness constant (1.0 at each band centre,
    // sqrt(2) at the hand-over midpoint). Without it the ramp would sag ~3 dB mid hand-over.
    private static float[] kernelWeights(List<EngineSoundSpec.Layer> layers, float rev) {
        int n = layers.size();
        float[] raw = new float[n];
        if (n == 0) {
            return raw;
        }

        // THE TENT LIVES ON BAND POSITIONS, NOT ON VOICES, and this must be the first thing that happens.
        //
        // A slot contributes TWO voices (its loaded take and its coasting `_i` take) that share ONE band, so
        // the voice list has each band in it twice. Building the tent straight off that list makes "the
        // neighbouring band" the OTHER TAKE OF THE SAME SLOT - a span of zero - which spreads the basis over
        // the whole list: every slot ends up lit at once. Measured in game that was 12 voices sounding at
        // weight 0.28 each instead of one at 1.0, which is heard as a wash of all the takes mixed together -
        // exactly the "there is noise / it is not my idle" symptom. The bands are therefore collected FIRST and
        // each band's weight is then handed to every take on it.
        float[] band = new float[n];
        int distinct = 0;
        for (int i = 0; i < n; i++) {
            float b = layers.get(i).band();
            boolean seen = false;
            for (int j = 0; j < distinct; j++) {
                if (Math.abs(band[j] - b) < 1.0e-4F) {
                    seen = true;
                    break;
                }
            }
            if (!seen) {
                band[distinct++] = b;
            }
        }
        // Ascending, so a band's neighbours are the bands either side of it.
        java.util.Arrays.sort(band, 0, distinct);

        float[] bandWeight = new float[distinct];
        float sumSq = 0.0F;
        for (int k = 0; k < distinct; k++) {
            float w = tentWeight(band, distinct, k, rev);
            bandWeight[k] = w;
            sumSq += w * w;
        }
        if (sumSq <= 1.0e-12F) {
            return raw; // degenerate (all bands equal): nothing sensible to normalise
        }
        // Normalise the band weights to a power of 1, then split each band's power between the voices carrying
        // it - dividing by the square root of each voice's weight, because two takes on one band would
        // otherwise contribute twice the power. A slot with no coasting take has only one voice on its band, so
        // it keeps the whole share (a pack shipping part of the `_i` set still sounds right where it did ship).
        float gain = (float) (1.0 / Math.sqrt(sumSq));
        for (int i = 0; i < n; i++) {
            float b = layers.get(i).band();
            for (int k = 0; k < distinct; k++) {
                if (Math.abs(band[k] - b) < 1.0e-4F) {
                    raw[i] = bandWeight[k] * gain;
                    break;
                }
            }
        }
        return raw;
    }

    // The triangular basis of BAND `k` (one of `count` distinct bands, ascending) at the current revs: 0 at the
    // bands either side of it, 1 at its own, linear in between. Outside the outermost bands the end band simply
    // holds 1.
    private static float tentWeight(float[] band, int count, int k, float rev) {
        float here = band[k];
        if (rev >= here) {
            if (k == count - 1) {
                return 1.0F; // top band: nothing above it to fade towards
            }
            float span = band[k + 1] - here;
            return span <= 1.0e-6F ? 1.0F : Mth.clamp(1.0F - (rev - here) / span, 0.0F, 1.0F);
        }
        if (k == 0) {
            return 1.0F; // bottom band: nothing below it to fade towards
        }
        float span = here - band[k - 1];
        return span <= 1.0e-6F ? 1.0F : Mth.clamp(1.0F - (here - rev) / span, 0.0F, 1.0F);
    }

    // Where the revs sit on the scale the pack's knots are authored on. The scale runs from the IDLE STOP
    // (0) to the REDLINE (1) - NOT from 0 rpm - so `idle.ogg` lines up with the engine actually idling, and
    // the other five layers split the running range evenly between the two ends (EngineSoundSpec's defaults
    // are exactly 0, 1/5, 2/5, 3/5, 4/5, 1). Measuring from the idle floor is what makes the bottom of the
    // range usable: a raw rpm/redline would put idle at ~0.11 for an 800 rpm idle on a 7000 rpm engine, so
    // the idle layer's band would never be reached and the bottom 11% of the scale would be dead.
    private static float revFraction(VehicleWheelEntity vehicle, double rpm) {
        double redline = vehicle.getRedlineRpm();
        double idle = vehicle.getIdleRpm();
        if (redline <= idle) {
            return 0.0F;
        }
        return (float) Mth.clamp((rpm - idle) / (redline - idle), 0.0, 1.0);
    }

    // sin(2*pi*f*t) with the phase integrated per tick: f = rpm/60 * firing order. Integrating the phase
    // (rather than evaluating sin at an absolute time) keeps the wobble continuous as revs change.
    private static float rumbleWave(double rpm, float seconds) {
        rumblePhase += (float) (rpm / 60.0) * V8_FIRING_ORDER * seconds;
        rumblePhase -= (float) Math.floor(rumblePhase); // keep the phase in [0,1) so it never loses precision
        return Mth.sin(rumblePhase * Mth.TWO_PI);
    }

    // NOTE: there is deliberately no "find the two bracketing layers" helper any more. The mix goes through
    // kernelWeights, which needs no bracketing and no band-order assumptions - it weights every layer by its
    // distance from the current revs, so uneven, tight or widely spaced knots all blend the same way.

    // -------------------------------------------------------------------------------------------------
    // Distance
    // -------------------------------------------------------------------------------------------------

    // Distance from the camera to the vehicle's CENTRE (not its bounding box, which for a large vehicle
    // would report the player as "close" the moment they stand beside it).
    private static float distanceToCamera(VehicleWheelEntity vehicle) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        return (float) Math.sqrt(vehicle.distanceToSqr(eye));
    }

    // Extra falloff on top of OpenAL's linear attenuation, so a vehicle approaching the edge of the
    // audible radius fades out smoothly instead of being cut off when the fade in updateVehicle releases
    // the voices.
    private static float distanceFade(VehicleWheelEntity vehicle) {
        float d = distanceToCamera(vehicle);
        float r = EngineSoundInstance.AUDIBLE_RADIUS;
        return Mth.clamp(1.0F - (d * d) / (r * r), 0.0F, 1.0F);
    }

    // -------------------------------------------------------------------------------------------------
    // Voice set construction
    // -------------------------------------------------------------------------------------------------

    // Starts a voice for every resolved layer that does not have one yet, appending to the caller's parallel
    // lists. Written as a top-up rather than a rebuild so it can also be called on a running mix: an engine
    // whose loops are still being authored gains each new layer as its .ogg appears, and one that is already
    // playing keeps its existing voices (restarting them would be an audible click).
    private static void buildVoices(SoundManager sound, VehicleWheelEntity vehicle, EngineSoundSpec spec,
            List<EngineSoundInstance> voices, List<EngineSoundSpec.Layer> voiceLayers) {
        for (EngineSoundSpec.Layer layer : spec.layers()) {
            if (voiceLayers.contains(layer)) {
                continue;
            }
            EngineSoundInstance voice = new EngineSoundInstance(vehicle, layer, spec.directory());
            voices.add(voice);
            voiceLayers.add(layer);
            sound.queueTickingSound(voice);
        }
    }

    // The gap between neighbouring bands on the rev scale - the rev step that hands the mix over from one
    // recording to the next. Taken as the SMALLEST gap between distinct bands, because that is the tightest
    // hand-over the pack has and the rate limit has to respect the worst case; a pack whose bands are evenly
    // split (the default) gives exactly 1/(layers-1).
    //
    // This is what makes the limit scale-free: "0.1 bands per tick" is one rev rate for a 10-layer pack and a
    // third of it for a 35-layer one, so both engines hand over at the same rate per tick even though their
    // layer counts differ by 3.5x.
    private static double bandSpacing(List<EngineSoundSpec.Layer> voiceLayers) {
        double smallest = Double.MAX_VALUE;
        for (int i = 0; i < voiceLayers.size(); i++) {
            double a = voiceLayers.get(i).band();
            for (int j = i + 1; j < voiceLayers.size(); j++) {
                double d = Math.abs(voiceLayers.get(j).band() - a);
                if (d > 1.0e-4 && d < smallest) {
                    smallest = d;
                }
            }
        }
        return smallest == Double.MAX_VALUE ? 0.0 : smallest;
    }

    // Pairs each voice with its coasting (`_i`) partner, matched by BAND: the two takes of a slot share one
    // band by construction (see EngineSoundSpec.resolved), so the band is what identifies them. Rebuilt
    // whenever the voice list changes; a slot with no coasting take is left as -1, which the mix reads as
    // "this position keeps its loaded character at every pedal position".
    private static int[] pairOffThrottle(List<EngineSoundSpec.Layer> voiceLayers) {
        int[] partner = new int[voiceLayers.size()];
        java.util.Arrays.fill(partner, -1);
        for (int i = 0; i < voiceLayers.size(); i++) {
            if (isOffThrottleTake(voiceLayers.get(i))) {
                continue; // paired from the ON side
            }
            for (int j = 0; j < voiceLayers.size(); j++) {
                if (isOffThrottleTake(voiceLayers.get(j))
                        && Math.abs(voiceLayers.get(j).band() - voiceLayers.get(i).band()) < 1.0e-4F) {
                    partner[i] = j;
                    break;
                }
            }
        }
        return partner;
    }

    // Whether a resolved layer is a coasting (`_i`) take, by its file name.
    private static boolean isOffThrottleTake(EngineSoundSpec.Layer layer) {
        return layer.id().getPath().endsWith(EngineSoundSpec.offThrottleSuffix());
    }

    // True while the voice set is still usable by the sound engine. A false here means the audio was reloaded
    // out from under us and the voices (and their Sound objects) must be rebuilt.
    //
    // TOLERANT OF SILENT VOICES, deliberately. With the two-layer mix all but one or two voices sit at exactly
    // zero volume at any moment, and the sound engine is entitled to drop a voice that stays silent - that is
    // normal, not a reload. Requiring EVERY voice to be live meant one dropped silent layer tore down the
    // whole set, and the rebuild restarts every voice from the beginning: heard as the engine cutting in and
    // out. So the set is only considered dead when a MAJORITY of it is gone, which is what an actual reload
    // looks like, and a few silent layers dropping out is ignored (they are silent anyway).
    private static boolean isStillAlive(SoundManager sound, Active active) {
        if (active.voices.isEmpty()) {
            return true;
        }
        int alive = 0;
        for (EngineSoundInstance voice : active.voices) {
            if (sound.isActive(voice)) {
                alive++;
            }
        }
        return alive * 2 > active.voices.size();
    }

    private static boolean exists(ResourceLocation file) {
        return Minecraft.getInstance().getResourceManager().getResource(file).isPresent();
    }

    // Resolve an engine's authored audio block into the loops that actually exist in the loaded packs.
    // Cached per authored spec, because audio presence only changes on a resource reload (which clears this
    // cache via the manager). An empty result means "no .ogg present yet" and the caller retries next tick.
    private static EngineSoundSpec resolve(EngineSoundSpec authored) {
        EngineSoundSpec cached = SPECS.get(authored);
        if (cached != null) {
            return cached;
        }
        // Walk the slot range. The numbered loops are CONTIGUOUS (1, 2, 3 ...), so the run stops at the first
        // numbered slot with no file - that is what lets a pack add or remove a numbered loop and have the
        // range re-spread by itself. The two endpoints are separate slots and are always checked, so a gap in
        // the middle never costs the idle or redline sound.
        String[][] names = new String[EngineSoundSpec.layerCount()][];
        int[] matched = new int[EngineSoundSpec.layerCount()];
        for (int i = 0; i < names.length; i++) {
            names[i] = EngineSoundSpec.layerFileNames(i);
        }
        // CRITICAL: default every slot to "absent" before anything is looked at. A slot that is never checked
        // would otherwise keep the array's 0 default, and 0 is a valid match index - so unchecked slots would
        // count as PRESENT and corrupt the even split.
        java.util.Arrays.fill(matched, -1);

        // 1. The numbered loops, which are CONTIGUOUS: look until the first one that is missing, then stop.
        //    That is what lets a pack add or remove a numbered loop and have the range re-spread by itself.
        int steps = 0;
        boolean gapInSteps = false;
        for (int i = 1; i < names.length - 1; i++) {
            if (matchSlot(authored.directory(), names[i], i, matched) < 0) {
                // A missing step is only a GAP if a later one turns up; if the rest of the range is empty too,
                // the run simply ended here (which is the normal, complete case for a pack with N loops).
                gapInSteps = hasAnyNumberedLoop(authored.directory(), i + 1, names.length - 1);
                break;
            }
            steps++;
        }
        // 2. The two ENDPOINTS, always checked on their own. They are separate slots, so a gap in the middle
        //    of the numbered run must never cost the idle or the redline sound.
        boolean hasIdle = matchSlot(authored.directory(), names[0], 0, matched) >= 0;
        int redlineSlot = names.length - 1;
        boolean hasRedline = matchSlot(authored.directory(), names[redlineSlot], redlineSlot, matched) >= 0;

        // 3. The OFF-throttle (`_i`) takes, over exactly the same slots. Walked over the whole range rather
        //    than stopping at the first gap: this set is optional PER SLOT, so a pack may ship a coasting take
        //    for only some positions and must still get those. Slots with no `_i` file simply have no distinct
        //    coasting sound - the mixer keeps their loaded take at every throttle position.
        String[][] namesOff = new String[names.length][];
        int[] matchedOff = new int[names.length];
        java.util.Arrays.fill(matchedOff, -1);
        boolean anyOff = false;
        for (int i = 0; i < names.length; i++) {
            // Only slots that exist at all can have a coasting take.
            if (names[i] == null || matched[i] < 0) {
                continue;
            }
            namesOff[i] = EngineSoundSpec.variantFileNames(i, EngineSoundSpec.VARIANT_OFF);
            if (matchSlot(authored.directory(), namesOff[i], i, matchedOff) >= 0) {
                anyOff = true;
            }
        }

        // Worth caching once the engine's audio is plausibly COMPLETE: it has a rest sound, and its numbered
        // run either ended cleanly or is empty. A pack mid-authoring (holes, or no loops at all yet) is left
        // uncached so it is re-checked next tick and lights up as soon as the missing .ogg lands.
        boolean complete = hasIdle && !gapInSteps && (hasRedline || steps == 0);
        boolean shiftPresent = exists(EngineSoundSpec.shiftFile(authored.directory()));
        boolean startPresent = exists(EngineSoundSpec.startFile(authored.directory()));
        EngineSoundSpec spec = authored.resolved(names, matched, namesOff, matchedOff, shiftPresent,
                startPresent);
        if (!anyOff) {
            // No coasting takes at all: this engine only has the loaded character, so the mixer's throttle
            // crossfade would have nothing to blend to. Recorded on the spec so the mixer can skip the blend
            // entirely rather than running a fade against a set that does not exist.
            spec = spec.withoutOffThrottle();
        }
        // The cache is thrown away whenever the game rebuilds its SoundManager - a resource reload, an options
        // change, an output-device switch - which is exactly when the set of available .ogg can change (see
        // the lastSoundManager check in tick()).
        if (complete) {
            SPECS.put(authored, spec);
        }
        return spec;
    }

    // Whether any numbered slot in [from, to) has a file, used to tell "the run ended here" from "there is a
    // hole and more loops follow".
    private static boolean hasAnyNumberedLoop(ResourceLocation directory, int from, int to) {
        for (int i = from; i < to; i++) {
            for (String name : EngineSoundSpec.layerFileNames(i)) {
                if (exists(layerFile(directory, name))) {
                    return true;
                }
            }
        }
        return false;
    }

    // Records which of a slot's candidate file names exists, returning the match index or -1 for none.
    private static int matchSlot(ResourceLocation directory, String[] candidates, int index, int[] matched) {
        for (int c = 0; c < candidates.length; c++) {
            if (exists(layerFile(directory, candidates[c]))) {
                matched[index] = c;
                return c;
            }
        }
        return -1;
    }

    // The .ogg file one layer basename of an engine's folder would occupy, for the existence check.
    private static ResourceLocation layerFile(ResourceLocation directory, String name) {
        return EngineSoundSpec.fileFor(EngineSoundSpec.layerId(directory, name));
    }

    // -------------------------------------------------------------------------------------------------
    // Gear-change one-shot
    // -------------------------------------------------------------------------------------------------

    // Fires the shift clunk on the RISING edge of a shift, then reaps the voices as they finish.
    //
    // Edge detection uses the shift timer rather than the gear alone: the timer rising off 0 is exactly "a
    // shift just started", it is derived purely from road speed (so every client agrees without a packet),
    // and it needs no new synced data. The gear is read too, only to tell an upshift from a downshift.
    private static void updateShiftSounds(SoundManager sound, Active active, VehicleWheelEntity vehicle) {
        // Retire finished one-shots first, so the list does not grow across a long drive.
        active.shifts.removeIf(shift -> !sound.isActive(shift));

        int timer = vehicle.getShiftTimer();
        int gear = vehicle.getGear();
        // `lastShiftTimer > 0 && timer <= 0` would be the falling edge; a RISE means a fresh shift, and it
        // also catches two shifts in a row (the timer is re-armed to full, which is a rise from any value).
        boolean started = active.hasShiftState && timer > active.lastShiftTimer;
        boolean downshift = active.hasShiftState && active.lastGear >= 0 && gear < active.lastGear;

        if (started && active.spec.shift() != null) {
            ShiftSoundInstance shift = new ShiftSoundInstance(vehicle, active.spec.shift(),
                    active.spec.directory());
            if (downshift) {
                shift.mulPitch(SHIFT_PITCH_DOWN);
            }
            active.shifts.add(shift);
            sound.play(shift);
        }

        active.lastShiftTimer = timer;
        active.lastGear = gear;
        active.hasShiftState = true;
    }

    // Silences a vehicle's mix. The voice lists are CLEARED, not just stopped: the voices are gone for good
    // (the engine was switched off, the vehicle left, or the audio was reloaded), so keeping the references
    // would only mislead isStillAlive and the mix's accounting. A later mount rebuilds them.
    private static void stop(Active active) {
        SoundManager sound = Minecraft.getInstance().getSoundManager();
        if (sound != null) {
            for (EngineSoundInstance voice : active.voices) {
                sound.stop(voice);
            }
            for (ShiftSoundInstance shift : active.shifts) {
                sound.stop(shift);
            }
            // The ignition voice too. Dropping the reference without stopping it left the one-shot playing on
            // its own - it self-ticks to silence, but until then it is an orphan the manager can no longer
            // reach (and a remount would stack another one on top of it).
            for (FadingOneShotSoundInstance start : active.startSounds) {
                sound.stop(start);
            }
        }
        active.voices.clear();
        active.voiceLayers.clear();
        active.shifts.clear();
        active.startSounds.clear();
    }
}
