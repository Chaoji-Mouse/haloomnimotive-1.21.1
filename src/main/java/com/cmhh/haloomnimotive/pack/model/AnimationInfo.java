package com.cmhh.haloomnimotive.pack.model;

import javax.annotation.Nullable;

// A part's (or a chassis SLOT's) `animation info` block: which clips stand for the idle / fire / reload
// states, and which AIM AXES this model is allowed to rotate about. This is what makes the turret and
// barrel rotation data-driven instead of hardcoded, and it is authored per layer:
//
//   chassis slot (`attachments.<tag>.animation info`)
//     -> the MOUNT part's own block
//       -> the child WEAPON part's block / the slot `cover.animation info`
//
// Layers merge per FIELD with child-wins semantics (see merge), exactly like TurretTraverse: a weapon
// that only names its `fire` clip keeps the mount's idle clip and rotation grants.
//
//   "idle":       "<clip>"  - played while the station is not firing (looped).
//   "fire":       "<clip>"  - played for a shot. A clip authored with "loop": true loops while the trigger
//                             is held; a one-shot clip replays ONCE PER SHOT (see TurretPartAnimation).
//   "reload":     "<clip>"  - played while the gun is loading; clocked by the synced reload progress
//                             (see VehicleWheelEntity.isReloading / reloadProgress).
//   "roll yaw":   bool      - the model's TOP-LEVEL bone follows the station's turret yaw.
//                             false = that bone is locked while the rest of the station aims.
//   "roll pitch": bool      - the model's `barrel*` direct child bone follows the barrel pitch.
//
// The fire clip's LOOPING is read from the animation file itself (`"loop": true` on the clip), not from
// this block: a one-shot fire clip is replayed once per shot instead of being looped under the trigger.
//
// Every key is nullable: a layer that wrote nothing contributes nothing. The LAST layer of the chain
// falls back to the historical hardcoded behaviour, so a part authored before this field existed renders
// exactly as before: clips "idle" / "fire" / "reload", both aim axes granted.
public record AnimationInfo(
        @Nullable String idleClip,
        @Nullable String fireClip,
        @Nullable String reloadClip,
        @Nullable Boolean rollYaw,
        @Nullable Boolean rollPitch) {

    public static final String DEFAULT_IDLE = "idle";
    public static final String DEFAULT_FIRE = "fire";
    public static final String DEFAULT_RELOAD = "reload";

    // Names nothing and grants nothing EXPLICITLY: the historical behaviour falls out of followYaw() /
    // followPitch() reading an absent grant as allowed. Used when no layer authored a block, and as the
    // identity of merge().
    public static final AnimationInfo EMPTY = new AnimationInfo(null, null, null, null, null);

    public String effectiveIdle() {
        return this.idleClip == null || this.idleClip.isEmpty() ? DEFAULT_IDLE : this.idleClip;
    }

    public String effectiveFire() {
        return this.fireClip == null || this.fireClip.isEmpty() ? DEFAULT_FIRE : this.fireClip;
    }

    public String effectiveReload() {
        return this.reloadClip == null || this.reloadClip.isEmpty() ? DEFAULT_RELOAD : this.reloadClip;
    }

    // Does the model follow the turret yaw? Absent on the whole chain = granted (the old behaviour).
    public boolean followYaw() {
        return this.rollYaw == null || this.rollYaw;
    }

    public boolean followPitch() {
        return this.rollPitch == null || this.rollPitch;
    }

    // The RAW grant, null when no layer authored one. Needed where "nobody said anything" must NOT be
    // read as a grant (a chassis bone only aims when the pack explicitly opted in).
    @Nullable
    public Boolean yawGrant() {
        return this.rollYaw;
    }

    // Did this layer name at least one clip? Used for load-time validation (a layer that names none
    // contributes nothing to the chain and must not be reported as an authoring mistake).
    public boolean namesAnyClip() {
        return this.idleClip != null || this.fireClip != null || this.reloadClip != null;
    }

    // Child wins per FIELD. Either side may be null (that layer authored nothing).
    public static AnimationInfo merge(@Nullable AnimationInfo parent, @Nullable AnimationInfo child) {
        if (parent == null) {
            return child;
        }
        if (child == null) {
            return parent;
        }
        return new AnimationInfo(
                child.idleClip != null ? child.idleClip : parent.idleClip,
                child.fireClip != null ? child.fireClip : parent.fireClip,
                child.reloadClip != null ? child.reloadClip : parent.reloadClip,
                child.rollYaw != null ? child.rollYaw : parent.rollYaw,
                child.rollPitch != null ? child.rollPitch : parent.rollPitch);
    }
}
