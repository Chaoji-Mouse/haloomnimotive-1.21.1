package com.cmhh.haloomnimotive.pack.model;

import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.world.phys.Vec3;

// The resolved render binding for one EQUIPPED attachment on a specific chassis: which bones the part
// model renders on, which of those mirror, the wheel 6-slot steering map (for wheel parts; each slot is
// a list because a TRACK binds many bones per side), and the visibility/cover/hide flags. Built in
// PackManager.resolve from the owning catalog's AttachmentDef.
//
// A hierarchy binding (parentKey != null) is a CHILD part: its `bones` name bones in the PARENT
// PART's model, not in the base model, and the render layer draws it nested under that parent part
// (a turret's weapon on the turret model's "barrel" bone). Top-level bindings keep parentKey == null.
public record AttachmentBinding(
        List<String> bones,
        List<String> mirrorBones,
        @Nullable Map<String, List<String>> wheelBones,
        boolean visibility,
        // Base-model bones this slot shows as part of the base model (the cover/stub the part bolts onto).
        // Never null; empty = covers nothing. A covered bone is shown WITH ITS WHOLE SUBTREE - see the
        // render pass - so a cover may name an empty carrier bone whose geometry lives several levels down.
        List<String> appearanceCover,
        // Base-model bones this slot HIDES while the part is mounted (and their descendants). Never null;
        // empty = hides nothing. Outranks appearanceCover and the chassis `default appearance`.
        List<String> appearanceHide,
        // Key of the parent part in ResolvedVehicle.equippedParts, or null for a chassis-level part.
        @Nullable String parentKey,
        // The merged `animation info` for this binding (slot -> mount -> weapon, child wins per field -
        // see AnimationInfo). Never null: a binding that authored nothing keeps AnimationInfo.EMPTY,
        // i.e. the historical hardcoded clip names and both aim axes granted.
        AnimationInfo animationInfo,
        // Wheel slots: blocks each wheel bone may travel up/down for terrain adaptation (0 = rigid).
        double terrainAdaptation,
        // CHILD parts only: vehicle-local offset from the parent part's mount point (its own binding
        // pivot, where the render layer already is when it draws children) to the bone this child binds.
        // Normally null, because the bone lives in the parent part's own model and the render layer reads
        // its pivot there. It is set when the parent model has NO such bone and the slot names a CHASSIS
        // bone instead (a `cover.attachments` slot like the m808's `turret2_weapon`), so a part with a
        // model still lands on the right bone.
        @Nullable Vec3 chassisBoneOffset) {
}
