package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.GeoBone;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// A tiny, data-driven "animation player" for weapon turret PARTS (see VehiclePartLayer). The layered
// part models bypass GeckoLib's controller pipeline (which only drives the chassis model), so instead
// of playing the part's animation file through geckolib we read its geckolib keyframes ourselves and
// apply them to the part's GeoBones each frame. This keeps the pack authoring meaningful: change the
// idle/fire clip in the part's .animation.json and it takes effect without touching code, and a new
// turret that ships a geo + animation file following the conventions below animates automatically.
//
// Supported animation-JSON subset (other channels like position/effects are ignored):
//   - clips named "idle" (not firing) and "fire" (firing, looped while the trigger is held)
//   - per-bone channels "rotation" (degrees, linear interpolated) and "scale"
//   - channel values: a constant number / [x,y,z], or {time: value} keyframes (times in seconds)
//   - "animation_length" (defaults to the last keyframe time)
//
// Bone conventions for auto-adapting turrets:
//   - the part's TOP-LEVEL bone is the horizontal axis (yaw)
//   - its DIRECT child whose name starts with "barrel" is the vertical axis (pitch)
// Aim is applied AFTER the clip so authored idle/fire poses can never fight the gunner's aim.
public final class TurretPartAnimation {
    // Sign flip constants for the aim axes (the renderer draws the model with 180-yaw while seats use
    // -yaw - flip these if the turret tracks mirrored in-game, like the wheel steer signs).
    private static final float YAW_SIGN = -1.0f;
    private static final float PITCH_SIGN = -1.0f;

    private static final Map<ResourceLocation, TurretPartAnimation> CACHE = new HashMap<>();
    private static final Map<ResourceLocation, Boolean> FAILURE_LOGGED = new HashMap<>();

    private final Map<String, Clip> clips = new HashMap<>();
    private final java.util.Set<String> animatedBones = new java.util.HashSet<>(); // union of all clip bone names

    private TurretPartAnimation(ResourceLocation source) throws Exception {
        try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(source)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject animations = root.has("animations") ? root.getAsJsonObject("animations") : new JsonObject();
            for (Map.Entry<String, JsonElement> e : animations.entrySet()) {
                Clip clip = parseClip(e.getValue().getAsJsonObject());
                this.clips.put(e.getKey(), clip);
                this.animatedBones.addAll(clip.bones.keySet());
            }
        }
    }

    // Parse + cache the animation file for a part; null (safe, logged once) when the file is missing
    // or unreadable so an authoring mistake never breaks rendering.
    public static TurretPartAnimation of(ResourceLocation source) {
        TurretPartAnimation cached = CACHE.get(source);
        if (cached != null || CACHE.containsKey(source)) {
            return cached;
        }
        try {
            cached = new TurretPartAnimation(source);
            CACHE.put(source, cached);
            return cached;
        } catch (Exception e) {
            if (!FAILURE_LOGGED.containsKey(source)) {
                FAILURE_LOGGED.put(source, Boolean.TRUE);
                HaloOmniMotive.LOGGER.warn("TurretPartAnimation: cannot load animation {} - {}", source, e.toString());
            }
            CACHE.put(source, null);
            return null;
        }
    }

    // Drive one turret part this frame: play idle/fire by `firing`, aim yaw/pitch by `yawDeg`/`pitchDeg`.
    public void apply(VehicleWheelEntity animatable, GeoBone root, float partialTick,
            boolean firing, float yawDeg, float pitchDeg) {
        String clipName = firing ? "fire" : "idle";
        Clip clip = this.clips.get(clipName);
        double t = (animatable.tickCount + partialTick) / 20.0; // seconds since spawn
        if (clip != null && clip.length > 0.0) {
            t = t % clip.length; // loop both clips (fire loops while the trigger is held)
        }
        // Apply every bone any clip can touch: bones absent from the active clip are reset to their
        // base pose, so a fire frame never leaks into idle (the part bones are a shared baked model).
        for (String boneName : this.animatedBones) {
            GeoBone bone = findBone(root, boneName);
            if (bone == null) {
                continue;
            }
            BoneAnim anim = clip == null ? null : clip.bones.get(boneName);
            if (anim != null) {
                anim.apply(bone, t);
            } else {
                resetBone(bone);
            }
        }
        // Aim after the clip: yaw on the top-level bone, pitch on its direct "barrel*" child.
        applyAim(root, yawDeg, pitchDeg);
    }

    // Aim only (used when the part has no animation file): yaw on the top-level bone, pitch on its
    // DIRECT child whose name starts with "barrel" (the vertical axis; barrel4/flare2 are descendants
    // of that bone and must not be picked up).
    public static void applyAim(GeoBone root, float yawDeg, float pitchDeg) {
        root.setRotY((float) Math.toRadians(YAW_SIGN * yawDeg));
        GeoBone pitchBone = findPitchBone(root);
        if (pitchBone != null) {
            pitchBone.setRotX((float) Math.toRadians(PITCH_SIGN * pitchDeg));
        }
    }

    // Base pose for a bone with no animation this frame.
    private static void resetBone(GeoBone bone) {
        bone.setRotX(0.0f);
        bone.setRotY(0.0f);
        bone.setRotZ(0.0f);
        bone.setScaleX(1.0f);
        bone.setScaleY(1.0f);
        bone.setScaleZ(1.0f);
    }

    // --- parse ---

    private static Clip parseClip(JsonObject c) {
        double length = c.has("animation_length") ? c.get("animation_length").getAsDouble() : 0.0;
        Map<String, BoneAnim> bones = new HashMap<>();
        if (c.has("bones") && c.get("bones").isJsonObject()) {
            JsonObject boneMap = c.getAsJsonObject("bones");
            double lastKey = 0.0;
            for (Map.Entry<String, JsonElement> be : boneMap.entrySet()) {
                JsonObject channels = be.getValue().getAsJsonObject();
                List<KeyFrame> rotation = parseChannel(channels.get("rotation"));
                List<KeyFrame> scale = parseChannel(channels.get("scale"));
                for (KeyFrame f : rotation) {
                    lastKey = Math.max(lastKey, f.time);
                }
                for (KeyFrame f : scale) {
                    lastKey = Math.max(lastKey, f.time);
                }
                if (!rotation.isEmpty() || !scale.isEmpty()) {
                    bones.put(be.getKey(), new BoneAnim(rotation, scale));
                }
            }
            if (length <= 0.0) {
                length = lastKey > 0.0 ? lastKey : 1.0; // no explicit length: last keyframe (or constant)
            }
        } else if (length <= 0.0) {
            length = 1.0;
        }
        return new Clip(length, bones);
    }

    // Parse one channel (rotation/scale) into sorted keyframes. Forms: number | [x,y,z] | {time: value}.
    private static List<KeyFrame> parseChannel(JsonElement channel) {
        List<KeyFrame> frames = new ArrayList<>();
        if (channel == null || channel.isJsonNull()) {
            return frames;
        }
        if (channel.isJsonObject()) {
            JsonObject kf = channel.getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : kf.entrySet()) {
                frames.add(new KeyFrame(Double.parseDouble(e.getKey()), readVec(e.getValue())));
            }
        } else {
            frames.add(new KeyFrame(0.0, readVec(channel))); // constant channel
        }
        frames.sort((a, b) -> Double.compare(a.time, b.time));
        return frames;
    }

    private static float[] readVec(JsonElement v) {
        if (v.isJsonArray()) {
            JsonArray a = v.getAsJsonArray();
            float[] out = new float[a.size()];
            for (int i = 0; i < a.size(); i++) {
                out[i] = a.get(i).getAsFloat();
            }
            return out.length == 1 ? new float[]{out[0], out[0], out[0]} : out;
        }
        float s = v.getAsFloat();
        return new float[]{s, s, s}; // uniform scale (or a bare number)
    }

    // --- helpers ---

    private static GeoBone findBone(GeoBone root, String name) {
        if (root.getName().equals(name)) {
            return root;
        }
        for (GeoBone child : root.getChildBones()) {
            GeoBone found = findBone(child, name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    // The vertical axis bone: the root's DIRECT child whose name starts with "barrel"
    // (turret_hmg: barrel, turret_gau: barrel, turret_roc: barrel5).
    private static GeoBone findPitchBone(GeoBone root) {
        for (GeoBone child : root.getChildBones()) {
            if (child.getName().startsWith("barrel")) {
                return child;
            }
        }
        return null;
    }

    // One animated clip: per-bone channels + its loop length in seconds.
    private record Clip(double length, Map<String, BoneAnim> bones) {
    }

    private record KeyFrame(double time, float[] value) {
    }

    // rotation (degrees) + scale channels of one bone, evaluated by linear interpolation.
    private record BoneAnim(List<KeyFrame> rotation, List<KeyFrame> scale) {
        void apply(GeoBone bone, double time) {
            if (!this.rotation.isEmpty()) {
                float[] v = eval(this.rotation, time);
                // Rotation keyframes are in degrees (geckolib converts to radians too).
                bone.setRotX((float) Math.toRadians(v[0]));
                bone.setRotY((float) Math.toRadians(v[1]));
                bone.setRotZ((float) Math.toRadians(v[2]));
            }
            if (!this.scale.isEmpty()) {
                float[] v = eval(this.scale, time);
                bone.setScaleX(v[0]);
                bone.setScaleY(v[1]);
                bone.setScaleZ(v[2]);
            }
        }

        private float[] eval(List<KeyFrame> frames, double time) {
            if (frames.size() == 1) {
                return frames.get(0).value;
            }
            KeyFrame before = frames.get(0);
            for (int i = 1; i < frames.size(); i++) {
                KeyFrame after = frames.get(i);
                if (time <= after.time) {
                    if (time <= before.time || after.time <= before.time) {
                        return before.value;
                    }
                    double t = (time - before.time) / (after.time - before.time);
                    float[] a = before.value;
                    float[] b = after.value;
                    float[] out = new float[3];
                    for (int k = 0; k < 3; k++) {
                        out[k] = (float) (a[k] + (b[k] - a[k]) * t);
                    }
                    return out;
                }
                before = after;
            }
            return frames.get(frames.size() - 1).value; // past the last keyframe
        }
    }
}
