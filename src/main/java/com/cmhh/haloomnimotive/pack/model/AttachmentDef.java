package com.cmhh.haloomnimotive.pack.model;

import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import com.google.gson.JsonObject;

// One entry of a chassis's (or a parent part's) attachment catalog (a part TAG, e.g. "medium wheel"):
// where a part of that tag binds and how it behaves. See docs/m12datasample.md.
//
// A catalog is a TREE now: the chassis catalog is the first level, and a mounted part may carry its
// own `attachments` catalog for the next level (a turret mount's "medium weapon" slot). PackManager
// resolves that hierarchy (chassis -> mount -> weapon) and merges the layers' data child-first.
//
// - bone: a single bone the part model binds to (null for wheel parts / unbound tags). In a CHILD
//   catalog this names a bone in the PARENT PART's model (e.g. a turret's "barrel").
// - wheelBones: the 6-slot wheel binding (left/right front/rear steering wheel + left/right wheel).
//   Each slot holds a LIST of bone names: a wheel part binds one bone per slot, while a TRACK binds
//   every road wheel on that side (the m808's "left wheel" names 11 bones). Empty slots are dropped.
// - appearanceCover: base-model bone(s) this slot SHOWS as part of the base model - the cover/stub the
//   part bolts onto (a turret ring, a wheel well, a bumper mount). Combined with visibility=false it
//   hides the part model while the base bones show. Empty = the slot covers nothing.
// - appearanceHide: base-model bone(s) this slot HIDES while a part is mounted - the inverse of
//   appearanceCover, and the stronger of the two: it also beats the chassis `default appearance`. The
//   m274 uses it to drop its windshield `glass` once the mini turret occupies that spot. Hiding a bone
//   hides its children too (the same cascade the default-appearance pass uses). Empty = hides nothing.
// - visibility: whether the part model renders (defaults to false when there is no bone).
// - incompatible: part TAGS that cannot coexist with a part of this tag.
// - nonessential: whether this tag is optional (not required to complete a design). Required tags
//   (nonessential=false) must have a part selected; their default "none" is shown in red.
// - index: the chassis slot number of this attachment tag (e.g. the m12 "vertical turret" slot is
//   index 0). A rider sits in a seat whose `turret index` equals a slot's index to operate its weapon.
// - obbs: the SLOT-LEVEL OBBs for whatever part is mounted here (entity collision + damage detection).
//   A part's OWN `obb` array (PartAppearance.obbs) overrides these when it declares one - see
//   PackManager.resolve for the composition rule.
// - traverse: an OPTIONAL traverse spec on the SLOT itself (yawspeed/pitchspeed/yawlimits/pitchlimits).
//   It is the outermost layer of the chassis -> mount -> weapon merge, so a chassis can set the base
//   behaviour and a weapon can override just the fields it cares about (see TurretTraverse.merge).
public record AttachmentDef(
        // The SLOT's own name: its key in the catalog, the row the design desk shows, and the key that
        // ends up in a blueprint's parts map.
        String tag,
        // `use tag`: the PART tag this slot accepts. Equals `tag` unless the slot authors `use tag`, which
        // is how one part tag can fill more than one slot: the m808's chassis slot `light weapon` and the
        // `light weapon1` child slot handed out by "extra seats" both accept parts tagged `light weapon`
        // while staying two distinct slots (so a blueprint can fill both, and each keeps its own bone,
        // index, traverse and view). Matching is always `slot.useTag == part.tag`.
        String useTag,
        @Nullable String bone,
        @Nullable Map<String, List<String>> wheelBones,
        List<String> appearanceCover,
        List<String> appearanceHide,
        boolean visibility,
        List<String> incompatible,
        int number,
        boolean nonessential,
        int index,
        List<ObbDef> obbs,
        @Nullable TurretTraverse traverse,
        // The SLOT's optional `animation info` block (see AnimationInfo): the outermost layer of the
        // chassis slot -> mount -> weapon clip/axis merge. It is also the block that lets a slot bind its
        // CHASSIS bones to the station's yaw (the m808's `turret2` / `turret2_base` mini-turret ring),
        // which is the only way a part-less chassis geometry can aim with the gun mounted on it.
        @Nullable AnimationInfo animationInfo,
        // Wheel slots only: how far (blocks) each wheel bone may move up/down to follow the terrain
        // independently of the body. 0 = rigid wheels.
        double terrainAdaptation,
        // `cover`: parameters forced by THIS SLOT over whatever part is mounted here. The strongest
        // layer: view fields are deep-merged over the part's effective view, traverse fields override
        // the part's traverse. Used for a coaxial slot (cover hides HUD/uses the main gun's screen) and
        // for a miniature turret whose traverse arc is imposed by its mount.
        @Nullable JsonObject coverView,
        @Nullable TurretTraverse coverTraverse,
        // `keep view`: when true, a part mounted in this slot does NOT override the parent camera rig
        // with its own `view` (position/zoom/stabilizer/cover). Used by a secondary weapon slot that
        // must keep the main gun's sight. Muzzle/crosshair still come from the part.
        boolean keepView,
        // `cover.attachments`: EXTRA child slots this slot hands to the part mounted in it. Keys and
        // shape are the same as a part's own `attachments` catalog, and the entry WINS over the part's
        // own entry of the same tag (`cover` = force). Used to make a slot open an attachment point the
        // mounted part does not own, e.g. the m808's "extra seats" exposing a `light weapon` on the
        // chassis's mini-turret weapon stub (`turret2_weapon`) while a seat rack fills that spot.
        // A bone named here is resolved in the PARENT PART's model first and, when that model has no
        // such bone, in the CHASSIS model (so a chassis stub like `turret2_weapon` works). Never null.
        Map<String, AttachmentDef> coverAttachments) {

    // Does this slot take parts tagged `partTag`? Always compared against `useTag`, never against the
    // slot's own name - see the `useTag` component above.
    public boolean accepts(@Nullable String partTag) {
        return partTag != null && partTag.equals(this.useTag);
    }
}
