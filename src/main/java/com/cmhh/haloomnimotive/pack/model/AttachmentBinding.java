package com.cmhh.haloomnimotive.pack.model;

import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

// The resolved render binding for one EQUIPPED attachment on a specific chassis: which base-model
// bones the part model renders on, which of those mirror, the wheel 6-bone steering map (for wheel
// parts), and the visibility/cover/hide flags. Built in PackManager.resolve from the chassis's
// AttachmentDef (falling back to the part's own bones when the chassis catalog has no bone for the
// part's tag).
public record AttachmentBinding(
        List<String> bones,
        List<String> mirrorBones,
        @Nullable Map<String, String> wheelBones,
        boolean visibility,
        // Base-model bones this slot shows as part of the base model (the cover/stub the part bolts onto).
        // Never null; empty = covers nothing. A covered bone is shown WITH ITS WHOLE SUBTREE - see the
        // render pass - so a cover may name an empty carrier bone whose geometry lives several levels down.
        List<String> appearanceCover,
        // Base-model bones this slot HIDES while the part is mounted (and their descendants). Never null;
        // empty = hides nothing. Outranks appearanceCover and the chassis `default appearance`.
        List<String> appearanceHide) {
}
