package com.cmhh.haloomnimotive.pack.model;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

// One chassis `light_bloom` entry (docs/m12datasample.md): a group of base-model bones whose screen-space
// glow is drawn while one of its conditions holds. The data is authored in the chassis JSON so a pack can
// add headlights / brake lights / reverse lights without touching code.
//
// Units and conventions:
//   - `lineDirection` / `linePitch`: the direction the lamp faces, in VEHICLE-LOCAL degrees. 0 yaw is the
//     vehicle's forward (+Z), 180 the rear; positive pitch is up. The viewer must be on that side - this is
//     what keeps a headlight from glowing through the back of the car.
//   - `yawAngleRange` / `pitchAngleRange`: the HALF-angle, in degrees. At the lamp's line direction the
//     size is full; at (or beyond) that angular deviation it drops to zero, so the visible cone is twice
//     the authored value. The glow is a rectangle in angle: the two axes multiply, so it also fades toward
//     the corners.
//   - `distance`: maximum visible distance in blocks; the size fades linearly to 0 there.
//   - `size`: multiplier of the texture's native pixel size (see VehicleLightBloomRenderer's screen scale).
//   - `condition`: OR-ed states. Null (the key is absent) means "always"; an object whose fields are all
//     false means "never".
public record LightBloomDef(
        List<String> bones,
        double size,
        ResourceLocation texture,
        double yawAngleRange,
        double pitchAngleRange,
        double lineDirection,
        double linePitch,
        double distance,
        @Nullable Condition condition) {

    public record Condition(
            boolean driving,
            boolean braking,
            boolean reversing,
            boolean turningLeft,
            boolean turningRight) {
    }
}
