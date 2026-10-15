package com.cmhh.haloomnimotive.pack.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

// The audio half of an engine part: the `sound` OBJECT of <pack>/data/attachments/engine/<id>.json.
//
//   "sound": {
//     "file":    "default_vehicle:sounds/appearance/v8",   // the folder holding the loops + one-shots
//     "volume":  0.7,                                      // master gain for this engine (1.0 = unchanged)
//     "1":       0.09,                                     // OPTIONAL: where each loop sits on the rev scale
//     "2":       0.18,                                     //   (measured from the idle stop to the redline).
//     ...                                                  //   Omit them all and the loops are split EVENLY,
//     "10":      0.91                                      //   which is what a pack normally wants.
//   }
//
// The folder holds:
//
//   idle.ogg  redline.ogg    the two ENDPOINTS (the engine at rest, and the engine at the redline)
//   1.ogg  2.ogg  ...  N.ogg the running range split evenly between them
//   start.ogg  shift.ogg     two OPTIONAL one-shots (ignition, gear change)
//
// HOW THE RANGE IS SPLIT is the whole design, and it needs no authoring: `idle` owns the bottom, `redline`
// the top, and the N numbered loops take the N evenly spaced steps in between. So with 1..10 the rev scale
// becomes idle, 1/11, 2/11 ... 10/11, redline - "idle, then 1..N, then redline", uniformly. Adding or
// removing a numbered file automatically re-spreads everything, and a pack that ships nothing but idle.ogg
// and redline.ogg gets a plain two-point blend. Nothing goes silent when a file is missing.
//
// THE KNOTS are the rev scale positions, and they are what lets one sample set suit many engines: a 5200 rpm
// diesel and a 7000 rpm petrol V8 can share the same .ogg files and still sound right. The scale runs from
// the IDLE STOP (0) to the REDLINE (1), NOT from 0 rpm - the idle floor is a real engine speed with its own
// sound, so measuring from it is what lines idle.ogg up with actually idling. A pack can override any
// position with a numeric JSON key (or "idle"/"redline") if the even split is not what it wants; knots
// outside [0,1] are allowed (above 1 = "only fades in near/past the redline").
//
// BACKWARD COMPATIBILITY: the old fixed layer names `low`, `medium`, `high` and `max` are still accepted, as
// aliases for numbered slots 1..4, so an engine authored against the older naming keeps working.
//
// A NOTE ON THE TWO PATHS, because vanilla makes this subtle and getting it wrong is SILENT:
// a client `Sound` is addressed by a vanilla sound ID (namespace + path WITHOUT the "sounds/" segment and
// WITHOUT the ".ogg" suffix) - `Sound.getPath()` re-adds both when it looks the file up. So each resolved
// layer carries its game `id` (what `Sound` must be constructed with) AND the `file` that id resolves to
// (what the resource manager is asked about when checking the layer exists). Passing the file path where
// the id belongs produces "sounds/sounds/...ogg.ogg" and the layer never plays - see docs/engine-sound.md.
//
// This record is the AUTHORED form. The client resolves it into the layers that actually exist via
// resolved(...) (see EngineSoundManager), because only a resource manager can answer "does this .ogg
// exist" - and that question must never make pack parsing fail.
//
// `shift` and `start` are the two OPTIONAL one-shots. Unlike the loops they are not part of the rev-range
// mix at all: each fires once, on its own trigger (a gear change; a player taking the driver's seat). A pack
// that ships neither simply changes gear and starts up silently.
public record EngineSoundSpec(ResourceLocation directory, float volume, List<Float> knots,
        List<Layer> layers, @Nullable ResourceLocation shift, @Nullable ResourceLocation start,
        // Whether `layers` contains OFF-throttle (`_i`) takes, i.e. whether there is a coasting character to
        // blend to. False means every layer is an on-throttle take, so the mixer skips the throttle crossfade
        // entirely instead of fading against a set that does not exist.
        boolean hasOffThrottle) {

    // --- Authored defaults, used when the JSON omits a field ---

    // Master gain when `volume` is absent (1.0 = the mixer's own tuning, unchanged).
    public static final float DEFAULT_VOLUME = 1.0F;

    // Highest number of loops a spec can carry: the two endpoints plus this many numbered steps. Generous
    // because the count is discovered from the folder, not declared - a pack shipping 1..20 loops works.
    public static final int MAX_STEPS = 24;
    public static final int MAX_LAYERS = MAX_STEPS + 2;

    // The two endpoint loops, at the bottom and the top of the rev scale.
    private static final String IDLE_NAME = "idle";
    private static final String REDLINE_NAME = "redline";
    // The old fixed names, still accepted as aliases for numbered slots 1..4 (see the class note).
    private static final String[] LEGACY_STEP_NAMES = { "low", "medium", "high", "max" };
    private static final String SOUNDS_PREFIX = "sounds/";
    private static final String OGG_SUFFIX = ".ogg";
    // The two optional one-shots: the gear-change clunk, and the ignition on taking the driver's seat.
    private static final String SHIFT_NAME = "shift";
    private static final String START_NAME = "start";

    // One loop layer, in its RESOLVED form (the authored form carries only knots, see below).
    //   band     - where on the rev scale this loop is centred (0 = the idle stop, 1 = the redline). The
    //              mixer crossfades between the layers whose bands bracket the current engine speed, and
    //              LayerPitch reads it as the rpm this take was RECORDED at, so both the crossfade and the
    //              per-layer pitch come from this one number.
    //   id       - the vanilla sound ID for the loop (e.g. default_vehicle:appearance/v8/3). This is what
    //              the voice's `Sound` is built from; Sound.getPath() turns it back into `file`.
    //   file     - the .ogg as the resource manager sees it (e.g.
    //              default_vehicle:sounds/appearance/v8/3.ogg), used for existence checks.
    public record Layer(float band, ResourceLocation id, ResourceLocation file) {
    }

    // --- Layer naming / geometry ---

    // Number of loop SLOTS this spec can carry; the layers actually present are discovered from the folder.
    public static int layerCount() {
        return MAX_LAYERS;
    }

    // Slot 0 is the rest sound and the last slot the redline sound; everything between is a numbered step.
    public static boolean isIdleSlot(int index) {
        return index == 0;
    }

    public static boolean isRedlineSlot(int index) {
        return index == MAX_LAYERS - 1;
    }

    // The .ogg basename a slot uses, preferred name first. A slot accepts several names so both the current
    // numbering and the older fixed naming resolve to the same slot:
    //   slot 0        -> "idle"
    //   slot 1..N     -> "1".."N", and "low"/"medium"/"high"/"max" for slots 1..4
    //   last slot     -> "redline"
    public static String[] layerFileNames(int index) {
        if (isIdleSlot(index)) {
            return new String[] { IDLE_NAME };
        }
        if (isRedlineSlot(index)) {
            return new String[] { REDLINE_NAME };
        }
        int step = index; // 1-based step number: slot 1 is step 1
        if (step <= LEGACY_STEP_NAMES.length) {
            return new String[] { Integer.toString(step), LEGACY_STEP_NAMES[step - 1] };
        }
        return new String[] { Integer.toString(step) };
    }

    // The two THROTTLE variants of a slot:
    //   index 0 = ON throttle  (the plain name, e.g. "3.ogg")   - the engine pulling under load
    //   index 1 = OFF throttle (the name + "_i", e.g. "3_i.ogg") - the engine coasting / drive by wire off
    //
    // They are the SAME rev-range slot recorded twice: same band, different character. The mixer crossfades
    // between the two sets by throttle, so lifting off blends from the loaded take to the coasting one
    // instead of switching (see EngineSoundManager). The `_i` set is OPTIONAL per slot - a pack may ship only
    // some of it, or none, in which case that slot simply has no distinct coasting sound.
    public static final int VARIANT_ON = 0;
    public static final int VARIANT_OFF = 1;
    public static final int VARIANT_COUNT = 2;
    private static final String OFF_THROTTLE_SUFFIX = "_i";

    // The candidate file names for one throttle variant of a slot, in preference order.
    public static String[] variantFileNames(int index, int variant) {
        String[] base = layerFileNames(index);
        if (variant == VARIANT_ON) {
            return base;
        }
        String[] out = new String[base.length];
        for (int i = 0; i < base.length; i++) {
            out[i] = base[i] + OFF_THROTTLE_SUFFIX;
        }
        return out;
    }

    // Whether a slot has a distinct OFF-throttle take, given what the resolver found. Index 0 is ON and 1 OFF,
    // parallel to variantFileNames.
    public static boolean isOffThrottleVariant(int variant) {
        return variant == VARIANT_OFF;
    }

    // The suffix that marks a coasting take. Exposed because the mixer identifies the two takes of a slot by
    // it when pairing them (the layer record deliberately carries no "am I coasting" flag: the file name IS
    // the contract, and a second field could disagree with it).
    public static String offThrottleSuffix() {
        return OFF_THROTTLE_SUFFIX;
    }

    // The preferred .ogg basename for a slot (the first of layerFileNames).
    public static String primaryLayerName(int index) {
        return layerFileNames(index)[0];
    }

    // The JSON key that carries a slot's knot. Same names as the files, so a pack overrides a position by
    // writing the key matching the loop it is placing.
    public static String knotKey(int index) {
        return primaryLayerName(index);
    }

    // The knot a slot sits on when the JSON gives none: the range from the idle stop to the redline split
    // EVENLY across the slots, endpoints included. For `steps` numbered loops between the two endpoints the
    // slots are 1/(steps+1) apart, so 1..10 lands on 1/11, 2/11 ... 10/11 and 1..5 on 1/6 ... 5/6. This is
    // the "idle, then 1..N evenly, then redline" layout, and it re-spreads by itself when files are added or
    // removed - no authoring, nothing to keep in sync.
    public static float defaultKnot(int index, int steps) {
        int spans = Math.max(1, steps + 1);
        return (float) index / spans;
    }

    // The default knot for the full-width slot range, used where no step count is known yet.
    public static float defaultKnot(int index) {
        return defaultKnot(index, MAX_STEPS);
    }

    // The vanilla sound ID of one layer under `directory`. `directory` uses the pack's real folder layout
    // (it carries "sounds/"); a sound ID must NOT, so that segment is dropped. `name` is the .ogg basename,
    // which is also the sound ID's last path segment.
    public static ResourceLocation layerId(ResourceLocation directory, String name) {
        return directory.withPath(subPath(directory) + "/" + name);
    }

    // The .ogg file a layer ID resolves to (what the client asks the resource manager about).
    public static ResourceLocation fileFor(ResourceLocation id) {
        return id.withPath(SOUNDS_PREFIX + id.getPath() + OGG_SUFFIX);
    }

    // The shift one-shot's sound ID and file under `directory` (see the class note on `shift`).
    public static ResourceLocation shiftId(ResourceLocation directory) {
        return directory.withPath(subPath(directory) + "/" + SHIFT_NAME);
    }

    public static ResourceLocation shiftFile(ResourceLocation directory) {
        return fileFor(shiftId(directory));
    }

    // The start one-shot's sound ID and file under `directory`: played once when a player takes the driver's
    // seat (see EngineSoundManager). A pack that ships no start.ogg simply starts up silently.
    public static ResourceLocation startId(ResourceLocation directory) {
        return directory.withPath(subPath(directory) + "/" + START_NAME);
    }

    public static ResourceLocation startFile(ResourceLocation directory) {
        return fileFor(startId(directory));
    }

    // The directory path with the leading "sounds/" removed - the form a sound ID lives under.
    private static String subPath(ResourceLocation directory) {
        String path = directory.getPath();
        return path.startsWith(SOUNDS_PREFIX) ? path.substring(SOUNDS_PREFIX.length()) : path;
    }

    // --- Resolution (client side) ---

    // Every layer of this spec, dropping the ones whose .ogg is missing. `names` is parallel to the slot
    // order and holds, for each slot, the .ogg basenames that would satisfy it in PREFERENCE ORDER;
    // `matched` says which one was found (-1 = none). A null `names` entry means the caller stopped looking
    // at that slot - the numbered loops are contiguous, so the first gap ends the run - and is treated as
    // absent. An absent slot is skipped and the survivors keep their authored knots, so the mix re-normalizes
    // over what is actually there. The two one-shots are resolved the same way: each is kept when its file
    // exists, dropped otherwise.
    public EngineSoundSpec resolved(String[][] namesOn, int[] matchedOn, String[][] namesOff, int[] matchedOff,
            boolean shiftPresent, boolean startPresent) {
        List<Layer> out = new ArrayList<>(MAX_LAYERS * VARIANT_COUNT);
        int steps = numberedSteps(matchedOn);
        int nth = 0; // which numbered loop this is, for the even split
        for (int i = 0; i < namesOn.length; i++) {
            if (namesOn[i] == null || i >= matchedOn.length || matchedOn[i] < 0
                    || matchedOn[i] >= namesOn[i].length) {
                continue;
            }
            // The slot's OWN position decides an authored knot; the even split uses its order among the steps.
            // Both throttle variants share it, so a hand-over between the two sets happens at the same revs
            // the hand-over between neighbouring slots does - they are the same recording position.
            float band = this.knotAt(i, nth, steps);
            if (!isIdleSlot(i) && !isRedlineSlot(i)) {
                nth++;
            }
            out.add(layer(this.directory, namesOn[i][matchedOn[i]], band));
            // The coasting take is optional: emitted only when that slot actually has a `_i` file.
            if (namesOff != null && i < matchedOff.length && matchedOff[i] >= 0
                    && i < namesOff.length && matchedOff[i] < namesOff[i].length) {
                out.add(layer(this.directory, namesOff[i][matchedOff[i]], band));
            }
        }
        return new EngineSoundSpec(this.directory, this.volume, this.knots, List.copyOf(out),
                shiftPresent ? shiftId(this.directory) : null,
                startPresent ? startId(this.directory) : null,
                out.stream().anyMatch(l -> l.id().getPath().endsWith(OFF_THROTTLE_SUFFIX)));
    }

    // This spec with the throttle crossfade disabled. Used when the folder ships no `_i` takes at all: the
    // layers are then all loaded takes, so the mixer must not fade towards a coasting set that does not exist.
    public EngineSoundSpec withoutOffThrottle() {
        return new EngineSoundSpec(this.directory, this.volume, this.knots, this.layers, this.shift, this.start,
                false);
    }

    // Build one playable layer: id + the .ogg it resolves to. The band travels with it, and LayerPitch turns
    // that band into the take's recorded rpm, which is what the mixer needs for both the crossfade and the
    // playback speed.
    private static Layer layer(ResourceLocation directory, String name, float band) {
        ResourceLocation id = layerId(directory, name);
        return new Layer(band, id, fileFor(id));
    }

    // How many numbered loops the caller actually found. The bands are spread over the slots that exist, so
    // this is what makes the even split follow the folder: 1..10 gives 1/11, 2/11 ... 10/11.
    private static int numberedSteps(int[] matched) {
        int steps = 0;
        for (int i = 1; i < matched.length - 1 && matched[i] >= 0; i++) {
            steps++;
        }
        return steps;
    }

    // The even-split position of the `nth` of `steps` numbered loops: the range from the idle stop to the
    // redline split into steps+1 equal spans, so the loops land on the interior boundaries and the two
    // endpoints sit on the ends. With 1..10 that is 1/11 ... 10/11.
    private static float evenStepBand(int nth, int steps) {
        return (float) (nth + 1) / (steps + 1);
    }

    // The rev-scale position of a slot: what the pack authored for it, else the even split. `slot` is the
    // slot's own index (so an authored "3" or "low" key pins slot 3 exactly where it was written) and
    // `nth`/`steps` place a numbered loop in the even split. The two endpoints are pinned to the ends of the
    // range outright, whatever else is present - idle.ogg IS the sound at the idle stop and redline.ogg IS
    // the sound at the redline, so neither should drift off the end because a middle file is missing.
    // `knots` may be shorter than the slot range, or hold nulls ("use the even split").
    private float knotAt(int slot, int nth, int steps) {
        if (slot < this.knots.size() && this.knots.get(slot) != null) {
            return this.knots.get(slot);
        }
        if (isIdleSlot(slot)) {
            return 0.0F;
        }
        if (isRedlineSlot(slot)) {
            return 1.0F;
        }
        return evenStepBand(nth, steps);
    }

    // Build an AUTHORED spec from a parsed JSON `sound` object. `knots` is parallel to the slot order and may
    // contain nulls (a slot whose JSON key was absent), which fall back to the even split.
    //
    // NOTE the two forms this record takes: an AUTHORED spec carries only the KNOTS (there are no ids or
    // files yet, because only a resource manager can say which .ogg exist), while a RESOLVED spec - what
    // `resolved(...)` and hence the client always works with - carries the playable layers. Never play an
    // authored spec directly; always go through resolved().
    public static EngineSoundSpec authored(ResourceLocation directory, float volume, List<Float> knots) {
        List<Float> out = new ArrayList<>(MAX_LAYERS);
        for (int i = 0; i < MAX_LAYERS; i++) {
            out.add(i < knots.size() ? knots.get(i) : null);
        }
        float gain = volume > 0.0F && Float.isFinite(volume) ? volume : DEFAULT_VOLUME;
        // Both one-shots are authored implicitly by their file names, so they are provisionally present and
        // resolved() drops each one if its .ogg turns out not to be there. `layers` stays empty until
        // resolved(): an authored spec has no playable layers yet.
        //
        // unmodifiableList rather than List.copyOf: a null knot is MEANINGFUL ("this slot uses the even
        // split"), and List.copyOf rejects nulls outright.
        return new EngineSoundSpec(directory, gain, Collections.unmodifiableList(out), List.<Layer>of(),
                shiftId(directory), startId(directory), false);
    }

    // Whether this engine has any audible loop at all. The one-shots are deliberately NOT counted: a pack
    // that ships only shift.ogg (or only start.ogg) should not spin up an engine mix (see EngineSoundManager).
    public boolean isEmpty() {
        return this.layers.isEmpty();
    }
}
