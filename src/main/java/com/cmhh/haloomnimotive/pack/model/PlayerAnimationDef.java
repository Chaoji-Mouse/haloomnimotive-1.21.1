package com.cmhh.haloomnimotive.pack.model;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

// One seat's `animation` block: which PLAYER animations (played through PlayerAnimator) this seat uses, and
// which way the rider's body has to face while the get-in / get-out clip plays. All fields are optional, so a
// pack can start with just `"get in"` and add the rest later.
//
//   "animation": {
//     "file": "default_vehicle:animations/player.animation.json",   // animation JSON (our pack asset)
//     "get in": "get_in",           // clip played AFTER the rider has been seated
//     "get out": "get_out",         // clip played BEFORE the rider actually leaves the seat
//     "get in face": "right",       // which way the rider faces during "get in"
//     "get out face": "left",       // ... and during "get out"
//     "idle": "drive_sit_lide",     // looping clip while seated, nothing else playing
//     "left": "drive_sit_left",     // held while steering left, reversed when released
//     "right": "drive_sit_right"    // held while steering right, reversed when released
//   }
//
// The clip names are looked up inside `file` (they are the animation NAMES in that JSON, not file names).
public record PlayerAnimationDef(
        @Nullable ResourceLocation file,
        @Nullable String getIn,
        @Nullable String getOut,
        @Nullable String idle,
        @Nullable String left,
        @Nullable String right,
        @Nullable String getInFace,
        @Nullable String getOutFace,
        // `lock body`: the rider's TORSO may only twist BODY_LOCK_DEG each way from the vehicle's heading (the
        // head still looks around freely). Independent of the clips, so it works even on a seat that declares
        // no animation at all.
        boolean lockBody) {

    // How far a `lock body` seat lets the rider's body turn either way, in degrees.
    public static final double BODY_LOCK_DEG = 30.0;

    // A seat with no `animation` block: nothing plays, the rider keeps the vanilla pose.
    public static final PlayerAnimationDef NONE =
            new PlayerAnimationDef(null, null, null, null, null, null, null, null, false);

    // Whether there is anything to play at all (a file is required for any clip name to mean something).
    public boolean hasAny() {
        return this.file != null && (this.getIn != null || this.getOut != null || this.idle != null
                || this.left != null || this.right != null);
    }

    public boolean hasGetIn() {
        return this.file != null && this.getIn != null;
    }

    public boolean hasGetOut() {
        return this.file != null && this.getOut != null;
    }

    public boolean hasIdle() {
        return this.file != null && this.idle != null;
    }

    public boolean hasSteering() {
        return this.file != null && (this.left != null || this.right != null);
    }

    // The rider's body yaw offset (degrees, added to the vehicle's yaw) for a `face` value.
    //
    // The frame is the VISIBLE model frame as seen from behind the vehicle: "front" looks out of the
    // windscreen, "right" is the driver's right hand side. In world terms the vehicle's visible right side is
    // its local -x (the seat frame mirrors X - see the note in docs/m12datasample.md), and MC yaw grows
    // towards -x at +90, so "right" is +90.
    public static double faceYawOffset(@Nullable String face) {
        if (face == null) {
            return 0.0;
        }
        return switch (face) {
            case "right" -> 90.0;
            case "back" -> 180.0;
            case "left" -> -90.0;
            default -> 0.0; // "front"
        };
    }

    public double getInYaw() {
        return faceYawOffset(this.getInFace);
    }

    public double getOutYaw() {
        return faceYawOffset(this.getOutFace);
    }
}
