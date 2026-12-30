package com.cmhh.haloomnimotive.entity.client;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.network.DismountVehiclePayload;
import com.cmhh.haloomnimotive.pack.PackManager;
import com.cmhh.haloomnimotive.pack.model.PlayerAnimationDef;
import com.cmhh.haloomnimotive.pack.model.SeatDef;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.data.gson.AnimationJson;
import dev.kosmx.playerAnim.core.data.gson.GeckoLibSerializer;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

// Player animations for vehicle riders, driven by a seat's `animation` block (PlayerAnimationDef):
//
//   get in   - one-shot clip played after the rider has been seated
//   get out  - one-shot clip played BEFORE the rider actually leaves the seat: the hold-J dismount is deferred
//              until it finishes (beginGetOut / the tick that sends DismountVehiclePayload)
//   idle     - looping clip while seated with nothing else to play
//   left/right - the driving clips: play forward while A / D is held (and stop on the last frame), reverse
//              back to the first frame when the key is released
//
// get-in / get-out also lock the rider's BODY yaw to the seat's `face` ("front"/"back"/"left"/"right" relative
// to the vehicle), so climbing in from the left reads as climbing in from the left.
//
// Implementation notes:
// - Everything is CLIENT side and purely visual; PlayerAnimator owns the player model, we only pick the clip.
// - The clips live in our own pack assets (the same `file` lookup every other pack asset uses), parsed once per
//   file into a name -> clip map. Both PlayerAnimator dialects are accepted: GeckoLib (`"animations": {...}`)
//   and Emotecraft (`"emote": {...}`).
// - The library drops a finished (non-looping) clip back to the vanilla pose, so the steering clips are
//   scrubbed by re-seating the player at the wanted tick every tick - that also gives the "hold on the last
//   frame" the steering clips need.
public final class RiderAnimations {

    private static final ResourceLocation LAYER_ID =
            ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "rider_animation");

    private static final int MODE_NONE = 0;
    private static final int MODE_IN = 1;
    private static final int MODE_OUT = 2;
    private static final int MODE_IDLE = 3;
    private static final int MODE_STEER = 4;

    // Safety net for the deferred dismount: a broken clip must never trap the rider in the seat.
    private static final int OUT_TIMEOUT_TICKS = 200; // 10 s

    // file -> (clip name -> clip), parsed once.
    private static final Map<ResourceLocation, Map<String, KeyframeAnimation>> FILES = new HashMap<>();
    // Clips already reported as missing (a seat's state machine asks for them every tick).
    private static final java.util.Set<String> MISSING_CLIPS = new java.util.HashSet<>();
    // Per-player playback state, keyed by entity id.
    private static final Map<Integer, Track> TRACKS = new HashMap<>();

    private RiderAnimations() {
    }

    // One rider's playback state.
    private static final class Track {
        int mode = MODE_NONE;
        int clock;            // ticks the current one-shot has been running
        float steer;          // scrub position (in clip ticks) of the steering clips
        double yawOffset = Double.NaN; // body yaw offset to hold while a get-in / get-out clip runs
        int outWait;          // safety counter for the deferred dismount
        boolean outSent;      // the dismount packet has been sent (the clip is held until it lands)
        boolean mounted;      // was riding last tick
        int vehicleId = -1;   // vehicle ridden last tick
        String clip;          // name of the clip currently on the layer
        int steerDir;         // last steering direction held (+1 left, -1 right, 0 none)
        int steerTick = -1;   // clip tick last written while steering
        int steerPlayedDir;   // direction whose clip is on the layer (0 = neither)
    }

    // Register the per-player animation layer. Called once from client setup.
    public static void register() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, 1000,
                player -> new ModifierLayer<KeyframeAnimationPlayer>());
    }

    // The hold-J dismount asked to get out. When the rider's seat declares a `get out` clip, start it and
    // return true: the caller then does NOT dismount, the packet is sent by our tick when the clip ends.
    public static boolean beginGetOut(AbstractClientPlayer player) {
        if (!(player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            return false;
        }
        SeatDef seat = vehicle.seatOf(player);
        PlayerAnimationDef def = seat == null ? null : seat.animation();
        if (def == null || !def.hasGetOut()) {
            return false;
        }
        KeyframeAnimation clip = clip(def, def.getOut());
        if (clip == null) {
            return false;
        }
        Track track = TRACKS.computeIfAbsent(player.getId(), id -> new Track());
        track.mode = MODE_OUT;
        track.clock = 0;
        track.outWait = 0;
        track.outSent = false;
        track.yawOffset = def.getOutYaw();
        track.mounted = true;
        track.vehicleId = vehicle.getId();
        play(player, clip, 0, track);
        return true;
    }

    // Whether a get-out clip is running (the caller is waiting to dismount).
    public static boolean isGettingOut(AbstractClientPlayer player) {
        Track track = TRACKS.get(player.getId());
        return track != null && track.mode == MODE_OUT;
    }

    // Abort whatever is playing (e.g. the vehicle was destroyed / the rider was ejected).
    public static void cancel(AbstractClientPlayer player) {
        Track track = TRACKS.remove(player.getId());
        if (track != null) {
            stopLayer(player);
        }
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            FILES.clear();
            TRACKS.clear();
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            tickRider(mc, player);
        }
        // Drop the state of players that left the level.
        TRACKS.keySet().removeIf(id -> mc.level.getEntity(id) == null);
    }

    private static void tickRider(Minecraft mc, AbstractClientPlayer player) {
        VehicleWheelEntity vehicle = player.getVehicle() instanceof VehicleWheelEntity v ? v : null;
        SeatDef seat = vehicle == null ? null : vehicle.seatOf(player);
        PlayerAnimationDef def = seat == null ? null : seat.animation();
        Track track = TRACKS.get(player.getId());

        boolean facingClip = track != null && (track.mode == MODE_IN || track.mode == MODE_OUT);
        if (vehicle != null && def != null && !facingClip) {
            // `animation.lock body`: the torso may only twist +-30 degrees from the vehicle's heading. Applied for
            // EVERY rider, because each client derives a player's body yaw itself - the local-only version made
            // the lock invisible to everyone else. NOT while a get-in / get-out clip runs: those ask for a
            // specific FACING (`get in face` / `get out face`), and a 30 degree lock would fight it.
            clampBodyYaw(player, vehicle, def);
        }
        if (vehicle == null || def == null || !def.hasAny()) {
            if (track != null && track.mode != MODE_NONE) {
                track.mode = MODE_NONE;
                track.yawOffset = Double.NaN;
                stopLayer(player);
            }
            if (track != null) {
                track.mounted = vehicle != null;
                track.vehicleId = vehicle == null ? -1 : vehicle.getId();
                track.clip = null;
            }
            return;
        }
        if (track == null) {
            track = new Track();
            TRACKS.put(player.getId(), track);
        }

        boolean freshMount = !track.mounted || track.vehicleId != vehicle.getId();
        track.mounted = true;
        track.vehicleId = vehicle.getId();

        // FORCED SEAT SWAP: another player took this seat, so we are attached to it only as its transient entry.
        // The vehicle is doing this to us while we are STILL seated, precisely so the get-out clip plays with the
        // vehicle (both riders ride along when it is moving). Run the normal get-out path: the packet goes out on
        // the clip's last frame, exactly like a hold-J dismount - no clip means leave immediately.
        if (track.mode != MODE_OUT && vehicle.isBeingEjected(player)) {
            if (!beginGetOut(player)) {
                PacketDistributor.sendToServer(new DismountVehiclePayload());
            }
        }

        // The FACING a get-in / get-out clip asks for. This turns the BODY only, never the entity's look yaw:
        // the look yaw IS the camera's yaw, so forcing it made the view (and the dismount glide) snap round.
        if (!Double.isNaN(track.yawOffset)) {
            player.yBodyRot = (float) Mth.wrapDegrees(vehicle.getYRot() + track.yawOffset);
        }

        // 1. A pending get-out wins: run it to its last AUTHORED frame, then actually dismount.
        if (track.mode == MODE_OUT) {
            track.clock++;
            track.outWait++;
            KeyframeAnimation out = clip(def, def.getOut());
            if (out == null) {
                // No clip to wait for: dismount straight away.
                track.mode = MODE_NONE;
                track.yawOffset = Double.NaN;
                stopLayer(player);
                if (!track.outSent) {
                    track.outSent = true;
                    PacketDistributor.sendToServer(new DismountVehiclePayload());
                }
                return;
            }
            // The library pads a clip from `endTick` to `stopTick` by easing the pose back to the ORIGIN, and for
            // a rider that reads exactly as "pulled back into the seat" (probe: get_out's body position walks
            // 0.18/-0.49 at tick 8 to 0/0 at tick 11). So the hand-over happens on `endTick`, onto the derived
            // static hold clip of that pose, and the dismount is sent from there.
            boolean atLastFrame = track.clock >= out.endTick || track.outWait > OUT_TIMEOUT_TICKS;
            if (atLastFrame) {
                KeyframeAnimation hold = clip(def, def.getOut() + HOLD_SUFFIX);
                String wanted = hold != null ? hold.getName() : out.getName();
                if (!wanted.equals(track.clip)) {
                    if (hold != null) {
                        play(player, hold, 0, track);
                    } else {
                        play(player, out, out.endTick, track);
                    }
                }
                if (!track.outSent) {
                    track.outSent = true;
                    PacketDistributor.sendToServer(new DismountVehiclePayload());
                }
            }
            return;
        }

        // 2. Just mounted: clamp the tail of the previous animation onto the seat, then play `get in`.
        if (freshMount) {
            KeyframeAnimation in = clip(def, def.getIn());
            if (in != null) {
                track.mode = MODE_IN;
                track.clock = 0;
                track.yawOffset = def.getInFace() == null ? Double.NaN : def.getInYaw();
                play(player, in, 0, track);
                return;
            }
        }
        if (track.mode == MODE_IN) {
            track.clock++;
            KeyframeAnimation in = clip(def, def.getIn());
            if (in != null && track.clock < in.endTick) {
                return; // still playing
            }
            // Same reason as the get-out: stop on the last AUTHORED frame instead of letting the clip ease back
            // to the origin, then blend into whatever comes next (idle / steering) instead of popping.
            track.mode = MODE_NONE;
            track.yawOffset = Double.NaN;
        }

        // 3. Driving: the steering clips scrub with A / D (keyboard) or with the look direction (Halo-style
        // "steer with view" - the hull is turning toward the view), otherwise idle.
        boolean driver = vehicle.getControllingPassenger() == player;
        if (driver && def.hasSteering()) {
            float steerDir = vehicle.riderSteerDirection(player);
            boolean leftHeld = steerDir > 0.0f;
            boolean rightHeld = steerDir < 0.0f;
            if (leftHeld) {
                track.steerDir = 1;
            } else if (rightHeld) {
                track.steerDir = -1;
            }
            // The LAST direction held owns the clip, so releasing it rewinds that clip back to its first frame.
            String name = track.steerDir > 0 ? def.left() : track.steerDir < 0 ? def.right() : null;
            KeyframeAnimation steerClip = name == null ? null : clip(def, name);
            if (steerClip != null) {
                float length = Math.max(1.0f, steerClip.endTick);
                boolean held = leftHeld || rightHeld;
                if (held) {
                    // Compare the DIRECTION, not the clip name: once the swing reaches its last frame the layer
                    // holds the derived `__hold` clip, so a name comparison would keep seeing "a different clip"
                    // and re-fade into the swing from its first frame on EVERY tick - the animation then replays
                    // its last stretch over and over instead of standing still.
                    if (track.steerPlayedDir != track.steerDir) {
                        // A different direction (or the first press): the left and right clips are different
                        // poses, so a hard swap pops. Fade into the new clip from whatever pose the body is in
                        // right now - that IS the transition between a left turn and a right turn.
                        track.steer = 0.0f;
                        fadeTo(player, steerClip, track);
                        track.steerPlayedDir = track.steerDir;
                    }
                    track.steer = Mth.clamp(layerTick(player), 0.0f, length);
                    if (track.steer >= length) {
                        // Once the swing reaches its last frame, stand there on the derived static loop (see
                        // addHoldClips): no per-tick re-seating, so nothing sawtooths.
                        KeyframeAnimation hold = clip(def, name + HOLD_SUFFIX);
                        if (hold != null && !hold.getName().equals(track.clip)) {
                            play(player, hold, 0, track);
                        }
                    }
                    track.mode = MODE_STEER;
                    return;
                }
                if (track.steer > 0.0f) {
                    // Released: the library cannot play backwards, so the rewind is scrubbed one frame per tick.
                    track.steer = Math.max(0.0f, track.steer - 1.0f);
                    play(player, steerClip, Math.round(track.steer), track);
                    track.mode = MODE_STEER;
                    return;
                }
            }
            track.steerPlayedDir = 0;
            track.mode = MODE_NONE;
        }

        // 4. Idle loop.
        KeyframeAnimation idle = clip(def, def.idle());
        if (idle != null) {
            track.mode = MODE_IDLE;
            if (!idle.getName().equals(track.clip)) {
                fadeTo(player, idle, track);
            } else {
                playIfFinished(player, idle, track);
            }
            return;
        }
        if (track.mode != MODE_NONE) {
            track.mode = MODE_NONE;
            stopLayer(player);
        }
    }

    // ------------------------------------------------------------------ clip lookup

    // The clip `name` out of the seat's animation file, or null when the file or the clip is missing (both are
    // reported once to the log so a typo in a pack is diagnosable).
    @Nullable
    private static KeyframeAnimation clip(PlayerAnimationDef def, @Nullable String name) {
        if (def == null || def.file() == null || name == null) {
            return null;
        }
        KeyframeAnimation found = clips(def.file()).get(name);
        if (found == null && MISSING_CLIPS.add(def.file() + "|" + name)) {
            HaloOmniMotive.LOGGER.warn("Player animation clip '{}' not found in {} - that animation is skipped "
                    + "(known clips: {})", name, def.file(), clips(def.file()).keySet());
        }
        return found;
    }

    private static Map<String, KeyframeAnimation> clips(ResourceLocation file) {
        Map<String, KeyframeAnimation> cached = FILES.get(file);
        if (cached != null) {
            return cached;
        }
        Map<String, KeyframeAnimation> parsed = Map.of();
        byte[] bytes = PackManager.readAsset(file);
        if (bytes == null) {
            HaloOmniMotive.LOGGER.warn("Player animation file {} not found - no rider animation plays", file);
        } else {
            try {
                JsonElement root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
                List<KeyframeAnimation> list = new ArrayList<>();
                if (root.isJsonObject() && root.getAsJsonObject().has("animations")) {
                    normaliseBoneNames(root.getAsJsonObject());
                    padStaticClips(root.getAsJsonObject());
                    addHoldClips(root.getAsJsonObject());
                    list.addAll(GeckoLibSerializer.deserialize(root.getAsJsonObject()));
                } else {
                    List<KeyframeAnimation> emotes =
                            AnimationJson.GSON.fromJson(root, AnimationJson.getListedTypeToken());
                    if (emotes != null) {
                        list.addAll(emotes);
                    }
                }
                Map<String, KeyframeAnimation> byName = new HashMap<>();
                for (KeyframeAnimation animation : list) {
                    byName.put(animation.getName(), animation);
                }
                parsed = Map.copyOf(byName);
            } catch (Exception e) {
                HaloOmniMotive.LOGGER.warn("Failed to read player animation file {}", file, e);
            }
        }
        FILES.put(file, parsed);
        return parsed;
    }

    // Blockbench / GeckoLib exports name the PLAYER bones the way a human reads them ("Right Arm", "Left Leg",
    // "LeftLeg", "right_arm" ...), while PlayerAnimator looks them up by its own part names ("rightArm") after
    // converting snake_case. Without this the clips load fine and simply move nothing - the whole animation is a
    // no-op. Every known spelling is rewritten to the snake_case form the library expects.
    private static void normaliseBoneNames(JsonObject root) {
        JsonObject animations = root.getAsJsonObject("animations");
        for (Map.Entry<String, JsonElement> entry : animations.entrySet()) {
            if (!entry.getValue().isJsonObject()) {
                continue;
            }
            JsonObject bones = entry.getValue().getAsJsonObject().getAsJsonObject("bones");
            if (bones == null) {
                continue;
            }
            for (String raw : new ArrayList<>(bones.keySet())) {
                String canonical = canonicalBone(raw);
                if (canonical == null) {
                    continue;
                }
                JsonElement value = bones.remove(raw);
                if ("body".equals(canonical)) {
                    // GeckoLib's flat `body` bone = the TORSO ONLY, so it is written to PlayerAnimator's `torso`
                    // channel (the torso part) and never to `body` (which is the WHOLE character and gets
                    // multiplied into the pose stack). Values are passed through UNCHANGED - no sign flip.
                    bones.add("torso", value);
                } else {
                    bones.add(canonical, value);
                }
            }
        }
    }

    // The library's part name for a bone, whatever the export called it; null for a bone we do not know (it is
    // left alone, and the library ignores it).
    @Nullable
    private static String canonicalBone(String raw) {
        String key = raw.toLowerCase(java.util.Locale.ROOT).replace(" ", "").replace("_", "");
        return switch (key) {
            case "head" -> "head";
            case "body", "torso" -> "body";
            case "leftarm" -> "left_arm";
            case "rightarm" -> "right_arm";
            case "leftleg" -> "left_leg";
            case "rightleg" -> "right_leg";
            case "leftitem" -> "left_item";
            case "rightitem" -> "right_item";
            default -> null;
        };
    }

    // A GeckoLib clip written entirely with STATIC values ("rotation": [x, y, z]) and no "animation_length" comes
    // out of the parser as a ZERO-tick animation. The library then loops it at tick 0, so whatever it does on a
    // loop start (re-easing in from the rest pose) it does EVERY TICK - which is what made the seated model bob
    // up and down ~20 times a second (the body translate is most of the "sitting" pose, so it flipped between
    // sitting and standing). Only the DRIVER seat showed it because only that seat declares an `idle`; the other
    // seats play nothing while seated, so nothing looped.
    //
    // Fix: give every clip a real length and a keyframe at both ends, so a static pose becomes a normal hold.
    private static final float PAD_LENGTH_SECONDS = 1.0f;

    private static void padStaticClips(JsonObject root) {
        JsonObject animations = root.getAsJsonObject("animations");
        for (Map.Entry<String, JsonElement> entry : animations.entrySet()) {
            if (!entry.getValue().isJsonObject()) {
                continue;
            }
            JsonObject animation = entry.getValue().getAsJsonObject();
            JsonObject bones = animation.getAsJsonObject("bones");
            if (bones == null) {
                continue;
            }
            float length = PAD_LENGTH_SECONDS;
            if (animation.has("animation_length") && animation.get("animation_length").isJsonPrimitive()) {
                length = Math.max(0.1f, animation.get("animation_length").getAsFloat());
            }
            String endKey = String.format(java.util.Locale.ROOT, "%.4f", length);
            boolean padded = false;
            for (String boneName : new ArrayList<>(bones.keySet())) {
                if (!bones.get(boneName).isJsonObject()) {
                    continue;
                }
                JsonObject bone = bones.get(boneName).getAsJsonObject();
                for (String kind : new String[]{"rotation", "position", "scale"}) {
                    JsonElement value = bone.get(kind);
                    if (value == null || !value.isJsonArray()) {
                        continue; // already a keyframe object, or absent
                    }
                    JsonObject hold = new JsonObject();
                    hold.add("0.0", value);
                    hold.add(endKey, value.deepCopy());
                    bone.add(kind, hold);
                    padded = true;
                }
            }
            if (padded && !animation.has("animation_length")) {
                animation.addProperty("animation_length", length);
            }
        }
    }

    // Cross-fade into a clip. Used when the steer DIRECTION flips: the library's fade modifier blends the pose
    // that is already on the layer into the new clip, so a left turn does not pop into a right turn.
    private static final int FADE_TICKS = 3;

    private static void fadeTo(AbstractClientPlayer player, KeyframeAnimation clip, Track track) {
        ModifierLayer<KeyframeAnimationPlayer> layer = layer(player);
        if (layer == null) {
            return;
        }
        KeyframeAnimationPlayer next = new KeyframeAnimationPlayer(clip, 0);
        if (layer.getAnimation() != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_TICKS, Ease.INOUTSINE), next);
        } else {
            layer.setAnimation(next);
        }
        track.clip = clip.getName();
        track.steerTick = -1;
    }

    // The tick the clip on this player's layer has reached (0 when nothing is playing).
    private static int layerTick(AbstractClientPlayer player) {
        ModifierLayer<KeyframeAnimationPlayer> layer = layer(player);
        KeyframeAnimationPlayer current = layer == null ? null : layer.getAnimation();
        return current == null ? 0 : current.getTick();
    }

    // Clamp a `lock body` rider's BODY yaw to the vehicle's heading +-BODY_LOCK_DEG. Only the torso is limited:
    // the head keeps following the mouse (MC derives the head yaw as look - body).
    private static void clampBodyYaw(AbstractClientPlayer player, VehicleWheelEntity vehicle,
            PlayerAnimationDef def) {
        if (!def.lockBody()) {
            return;
        }
        double yaw = vehicle.getYRot();
        double relative = Mth.wrapDegrees(player.yBodyRot - yaw);
        double clamped = Mth.clamp(relative, -PlayerAnimationDef.BODY_LOCK_DEG, PlayerAnimationDef.BODY_LOCK_DEG);
        if (clamped != relative) {
            player.yBodyRot = (float) Mth.wrapDegrees(yaw + clamped);
        }
        // The renderer interpolates from last tick's body yaw: clamp that too, otherwise a fast look-around
        // whips the torso past the limit for one frame.
        double previousRelative = Mth.wrapDegrees(player.yBodyRotO - yaw);
        player.yBodyRotO = (float) Mth.wrapDegrees(yaw
                + Mth.clamp(previousRelative, -PlayerAnimationDef.BODY_LOCK_DEG, PlayerAnimationDef.BODY_LOCK_DEG));
    }

    // Suffix of the derived "hold on the last pose" clips (see addHoldClips).
    private static final String HOLD_SUFFIX = "__hold";

    // A STATIC, LOOPING copy of every clip's LAST pose, generated into the same JSON before it is parsed.
    //
    // The steering animation has to stand on its last frame while the key is held, and neither obvious trick
    // works with this library: re-seating the clip every tick sawtooths the pose (the reported jitter), and a
    // copy with a huge `stopTick` stops interpolating altogether (a probe showed the whole clip freezing). A
    // looping STATIC clip is exactly what a seat's `idle` already is, so it holds a pose indefinitely with no
    // per-tick writes at all.
    private static void addHoldClips(JsonObject root) {
        JsonObject animations = root.getAsJsonObject("animations");
        Map<String, JsonElement> holds = new java.util.LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : new ArrayList<>(animations.entrySet())) {
            if (!entry.getValue().isJsonObject() || entry.getKey().endsWith(HOLD_SUFFIX)) {
                continue;
            }
            JsonObject bones = entry.getValue().getAsJsonObject().getAsJsonObject("bones");
            if (bones == null) {
                continue;
            }
            JsonObject holdBones = new JsonObject();
            for (Map.Entry<String, JsonElement> boneEntry : bones.entrySet()) {
                if (!boneEntry.getValue().isJsonObject()) {
                    continue;
                }
                JsonObject bone = boneEntry.getValue().getAsJsonObject();
                JsonObject holdBone = new JsonObject();
                for (String kind : new String[]{"rotation", "position", "scale"}) {
                    JsonElement last = lastChannelValue(bone.get(kind));
                    if (last != null) {
                        holdBone.add(kind, last);
                    }
                }
                if (holdBone.size() > 0) {
                    holdBones.add(boneEntry.getKey(), holdBone);
                }
            }
            if (holdBones.size() == 0) {
                continue;
            }
            JsonObject hold = new JsonObject();
            hold.addProperty("loop", true);
            hold.addProperty("animation_length", 1.0);
            hold.add("bones", holdBones);
            holds.put(entry.getKey() + HOLD_SUFFIX, hold);
        }
        for (Map.Entry<String, JsonElement> e : holds.entrySet()) {
            animations.add(e.getKey(), e.getValue());
        }
    }

    // A bone channel's value at its LAST keyframe (a plain array is already "the value for all time").
    @Nullable
    private static JsonElement lastChannelValue(@Nullable JsonElement channel) {
        if (channel == null) {
            return null;
        }
        if (channel.isJsonArray()) {
            return channel.deepCopy();
        }
        if (!channel.isJsonObject()) {
            return null;
        }
        double lastTick = Double.NEGATIVE_INFINITY;
        JsonElement value = null;
        for (Map.Entry<String, JsonElement> key : channel.getAsJsonObject().entrySet()) {
            double at;
            try {
                at = Double.parseDouble(key.getKey());
            } catch (NumberFormatException ignored) {
                continue;
            }
            if (at >= lastTick) {
                lastTick = at;
                value = key.getValue();
            }
        }
        if (value == null) {
            return null;
        }
        if (value.isJsonObject() && value.getAsJsonObject().has("vector")) {
            return value.getAsJsonObject().get("vector").deepCopy();
        }
        return value.deepCopy();
    }

    // The tick a clip stops at (its last keyframe), used for the one-shot hand-over and for the steering clamp.
    private static int stopTick(KeyframeAnimation clip) {
        return Math.max(clip.endTick, clip.stopTick);
    }

    // ------------------------------------------------------------------ layer plumbing

    @Nullable
    @SuppressWarnings("unchecked")
    private static ModifierLayer<KeyframeAnimationPlayer> layer(AbstractClientPlayer player) {
        IAnimation animation = PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
        return animation instanceof ModifierLayer<?> modifierLayer
                ? (ModifierLayer<KeyframeAnimationPlayer>) modifierLayer : null;
    }

    // Seat the clip on the layer at the given tick. Re-seating every tick is what makes the steering scrub
    // work: a finished non-looping clip is dropped by the library, so we simply never let it finish.
    private static void play(AbstractClientPlayer player, KeyframeAnimation clip, int tick, Track track) {
        ModifierLayer<KeyframeAnimationPlayer> layer = layer(player);
        if (layer == null) {
            return;
        }
        layer.setAnimation(new KeyframeAnimationPlayer(clip, Math.max(0, tick)));
        track.clip = clip.getName();
    }

    // Play a LOOPING clip: (re)start it only when nothing is playing (or a different clip is wanted), so the
    // loop keeps going even when the clip data itself is not marked as looping.
    private static void playIfFinished(AbstractClientPlayer player, KeyframeAnimation clip, Track track) {
        ModifierLayer<KeyframeAnimationPlayer> layer = layer(player);
        if (layer == null) {
            return;
        }
        KeyframeAnimationPlayer current = layer.getAnimation();
        if (current == null || !current.isActive() || !clip.getName().equals(track.clip)) {
            layer.setAnimation(new KeyframeAnimationPlayer(clip));
            track.clip = clip.getName();
        }
    }

    private static void stopLayer(AbstractClientPlayer player) {
        ModifierLayer<KeyframeAnimationPlayer> layer = layer(player);
        if (layer != null) {
            layer.setAnimation(null);
        }
    }
}
