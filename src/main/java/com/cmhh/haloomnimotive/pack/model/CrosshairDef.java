package com.cmhh.haloomnimotive.pack.model;

import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

/**
 * The gunner HUD reticle of a weapon part (`crosshair`), authored as an OBJECT:
 *
 * <pre>
 * "crosshair": {
 *   "center dot": "default_vehicle:textures/hud/center_dot1.png",
 *   "outer": {
 *     "way": "x-cross",                     // or "horizontal" (the data spells it "horziontal")
 *     "left-top": "...", "right-top": "...", "left-bottom": "...", "right-bottom": "..."
 *     // "horizontal": "left" / "right"
 *   }
 * }
 * </pre>
 *
 * <p>The reticle is NOT projected at the predicted impact point any more. It is centred on the SCREEN
 * CENTRE and SPREADS: every `outer` piece is pushed outward from the centre by the predicted impact's
 * offset (its own axis signs come from its key), so the spread's outer edge sits exactly where the
 * projected marker used to be and the gap in the middle grows with the shot's deviation.
 *
 * <p>The legacy plain-string form of `crosshair` (one texture drawn AT the impact point) is still
 * supported through {@link PartAppearance#crosshair()}.
 */
public record CrosshairDef(@Nullable ResourceLocation centerDot, String way,
        Map<String, ResourceLocation> outer) {

    public static final CrosshairDef NONE = new CrosshairDef(null, "", Map.of());

    /** Whether the center dot of this definition overrides the part's generic one. */
    public boolean hasCenterDot() {
        return this.centerDot != null;
    }

    public boolean hasOuter() {
        return !this.outer.isEmpty();
    }

    /** x-cross pieces sit on the diagonals ("left-top", ...), horizontal ones only left/right. */
    public boolean isXCross() {
        return "x-cross".equalsIgnoreCase(this.way);
    }
}
