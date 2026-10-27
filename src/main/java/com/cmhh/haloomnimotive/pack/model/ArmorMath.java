package com.cmhh.haloomnimotive.pack.model;

// The armour/penetration model (pack data: a part's `armor` in MILLIMETRES, the chassis's `armor` for
// the bare hull). Everything is expressed in the two unit scales the design uses:
//
//   50 mm of armour  = 1 AV   (so av = armor_mm / 50; the `armor` data field is authored in AV)
//   5 points of damage = 1 AP    (so ap = damage / 5)
//
// A hit's damage is scaled by two independent factors:
//
//   1. PENETRATION, from ap vs av. Two curves, because a bolted-on plate and the vehicle itself are not
//      the same thing:
//        PART box      CORE box (bare hull)
//        ap >  av   -> 130%          100%   (overmatches: punches through the plate / just does its damage)
//        ap == av   -> 100%           70%   (just enough)
//        ap <  av   -> clamp(5 - (av - ap) * 10, 0, ...) percent, identical for both
//                      i.e. the round barely marks the plate and, half an AV short, does nothing at all
//                      (`5 - 0.5 * 10 = 0`) - the "cannot penetrate" case.
//   2. IMPACT ANGLE, measured FROM THE SURFACE NORMAL (0 = dead-on, 90 = grazing), piecewise linear over
//      the bands below so the multiplier never jumps at a band edge:
//        0..25 deg   -> 1.00 down to 0.90
//        25..60 deg  -> 0.90 down to 0.60
//        60..80 deg  -> 0.60 down to 0.30
//        80..180 deg -> RICOCHET: no damage at all, the round glances off
//
// The scaled damage is then SPLIT between the armour box that was hit and the vehicle body: a box can
// absorb at most `av * 10` points from one hit (see VehicleWheelEntity.hitObb), the overflow hits the
// hull. An unarmoured box (av = 0) absorbs nothing, so its hits go straight to the hull.
public final class ArmorMath {

    // Millimetres of armour that make one AV.
    public static final double MM_PER_AV = 50.0;
    // Points of damage that make one AP.
    public static final double DAMAGE_PER_AP = 5.0;
    // Impact angle (degrees from the surface normal) at and above which the round ricochets.
    public static final double RICOCHET_ANGLE = 80.0;

    private ArmorMath() {
    }

    public static double av(double armorMm) {
        return Math.max(0.0, armorMm) / MM_PER_AV;
    }

    public static double ap(double damage) {
        return Math.max(0.0, damage) / DAMAGE_PER_AP;
    }

    // Damage multiplier from penetration alone (1.0 = no change). `ap` and `av` are in the units above.
    // This is the curve for a PART's armour box: an overmatching round punches through the plate.
    public static double penetrationMultiplier(double ap, double av) {
        if (ap > av) {
            return 1.3;
        }
        if (Math.abs(ap - av) < 1.0e-6) {
            return 1.0;
        }
        // Short by `gap` AV: 5% per hit at the boundary, gone at half an AV short.
        double percent = 5.0 - (av - ap) * 10.0;
        return Math.max(0.0, percent) / 100.0;
    }

    // The same idea for the vehicle CORE (the bare-hull box, i.e. the vehicle itself rather than a
    // bolted-on plate): overmatch 100% instead of 130%, parity 70% instead of 100%. A round that gets
    // through the hull simply does its damage - it does not "shred a plate". Below parity the falloff is
    // identical (5% at the boundary, nothing once it is half an AV short).
    public static double corePenetrationMultiplier(double ap, double av) {
        if (ap > av) {
            return 1.0;
        }
        if (Math.abs(ap - av) < 1.0e-6) {
            return 0.7;
        }
        double percent = 5.0 - (av - ap) * 10.0;
        return Math.max(0.0, percent) / 100.0;
    }

    // Damage multiplier from the impact angle (degrees from the surface normal). 1.0 dead-on, falling to
    // the band floors, and 0.0 at/over the ricochet angle (see ricochet()).
    public static double angleMultiplier(double angleDeg) {
        double a = Math.max(0.0, angleDeg);
        if (a >= RICOCHET_ANGLE) {
            return 0.0;
        }
        if (a <= 25.0) {
            return lerp(1.00, 0.90, a / 25.0);
        }
        if (a <= 60.0) {
            return lerp(0.90, 0.60, (a - 25.0) / 35.0);
        }
        return lerp(0.60, 0.30, (a - 60.0) / 20.0);
    }

    // Does the round glance off instead of connecting? `angleDeg` is measured from the surface normal.
    public static boolean ricochet(double angleDeg) {
        return angleDeg >= RICOCHET_ANGLE;
    }

    // Impact angle in degrees from an OUTWARD surface normal and the round's travel direction (both
    // need not be normalised). 0 = perpendicular entry, 90 = grazing along the surface.
    public static double impactAngle(net.minecraft.world.phys.Vec3 normal, net.minecraft.world.phys.Vec3 travel) {
        double nl = normal.length();
        double tl = travel.length();
        if (nl < 1.0e-9 || tl < 1.0e-9) {
            return 0.0;
        }
        // A round entering the surface travels AGAINST the outward normal, hence the negation.
        double cos = -(normal.dot(travel)) / (nl * tl);
        cos = Math.max(-1.0, Math.min(1.0, cos));
        return Math.toDegrees(Math.acos(cos));
    }

    private static double lerp(double from, double to, double t) {
        double clamped = Math.max(0.0, Math.min(1.0, t));
        return from + (to - from) * clamped;
    }
}
