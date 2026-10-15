package com.cmhh.haloomnimotive.pack.model;

import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

// One entry of the chassis's attachment catalog (a part TAG, e.g. "medium wheel"): where a part of
// that tag binds on the base model and how it behaves. See docs/m12datasample.md.
// - bone: a single bone the part model binds to (null for wheel parts / unbound tags).
// - wheelBones: the 6-slot wheel binding (left/right front/rear steering wheel + left/right wheel).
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
public record AttachmentDef(
        String tag,
        @Nullable String bone,
        @Nullable Map<String, String> wheelBones,
        List<String> appearanceCover,
        List<String> appearanceHide,
        boolean visibility,
        List<String> incompatible,
        int number,
        boolean nonessential,
        int index,
        List<ObbDef> obbs) {
}
