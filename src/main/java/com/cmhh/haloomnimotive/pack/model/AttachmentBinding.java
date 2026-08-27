package com.cmhh.haloomnimotive.pack.model;

import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

// The resolved render binding for one EQUIPPED attachment on a specific chassis: which base-model
// bones the part model renders on, which of those mirror, the wheel 6-bone steering map (for wheel
// parts), and the visibility/cover flags. Built in PackManager.resolve from the chassis's
// AttachmentDef (falling back to the part's own bones when the chassis catalog has no bone for the
// part's tag).
public record AttachmentBinding(
        List<String> bones,
        List<String> mirrorBones,
        @Nullable Map<String, String> wheelBones,
        boolean visibility,
        @Nullable String appearanceCover) {
}
