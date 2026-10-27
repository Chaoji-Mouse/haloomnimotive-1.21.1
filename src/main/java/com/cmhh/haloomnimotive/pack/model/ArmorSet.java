package com.cmhh.haloomnimotive.pack.model;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

// A part's (or the chassis hull's) ARMOUR, per face: `"armor": {"front":16, "rear":10, ...}`. A plain
// NUMBER authors the same value on all six faces (`"armor": 10`).
//
// The unit is the armour VALUE itself: 1 AV = 50 mm of steel (see ArmorMath). A pack that thinks in
// millimetres divides by 50 first. An absent face (or a missing `armor` block) is 0 AV, which means
// "unarmoured": the plate stops nothing, so the hit takes the full ap-vs-av overmatch multiplier and the
// box soaks none of the damage (see VehicleWheelEntity.hitObb).
//
// Which face is used comes from the box the round hit: OrientedBox.localFace(point) maps the struck side
// into this naming using the vehicle-local frame (+z = front, +x = LEFT - the frame the whole mod uses,
// where local +x is the vehicle's left, so the right-hand plate is local -x).
public record ArmorSet(double front, double rear, double left, double right, double top, double bottom) {

    public static final ArmorSet NONE = new ArmorSet(0.0, 0.0, 0.0, 0.0, 0.0, 0.0);

    // One of the six plates. FRONT is vehicle-local +z, LEFT is local +x (the mod's local frame has +x on
    // the vehicle's LEFT), TOP is +y.
    public enum Face {
        FRONT, REAR, LEFT, RIGHT, TOP, BOTTOM
    }

    public static ArmorSet uniform(double av) {
        double v = Math.max(0.0, av);
        return new ArmorSet(v, v, v, v, v, v);
    }

    public double av(Face face) {
        return switch (face) {
            case FRONT -> Math.max(0.0, this.front);
            case REAR -> Math.max(0.0, this.rear);
            case LEFT -> Math.max(0.0, this.left);
            case RIGHT -> Math.max(0.0, this.right);
            case TOP -> Math.max(0.0, this.top);
            case BOTTOM -> Math.max(0.0, this.bottom);
        };
    }

    // True when no face has any armour, i.e. the `armor` block can be ignored entirely.
    public boolean unarmoured() {
        return this.front <= 0 && this.rear <= 0 && this.left <= 0 && this.right <= 0
                && this.top <= 0 && this.bottom <= 0;
    }

    // Parse the pack's `armor` value: a NUMBER (same on every face) or an OBJECT with any of the six
    // face keys (a missing face is 0). Anything else (or absent) = unarmoured. Malformed numbers are
    // ignored per face, so one typo cannot cost the whole armour block.
    public static ArmorSet parse(JsonElement el) {
        if (el == null || el.isJsonNull()) {
            return NONE;
        }
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) {
            return uniform(el.getAsDouble());
        }
        if (!el.isJsonObject()) {
            return NONE;
        }
        JsonObject o = el.getAsJsonObject();
        return new ArmorSet(number(o, "front"), number(o, "rear"), number(o, "left"),
                number(o, "right"), number(o, "top"), number(o, "bottom"));
    }

    private static double number(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonPrimitive() || !o.get(key).getAsJsonPrimitive().isNumber()) {
            return 0.0;
        }
        try {
            return Math.max(0.0, o.get(key).getAsDouble());
        } catch (RuntimeException e) {
            return 0.0;
        }
    }

    @Override
    public String toString() {
        return "armor[F " + this.front + ", R " + this.rear + ", L " + this.left + ", R " + this.right
                + ", T " + this.top + ", B " + this.bottom + "]";
    }
}
