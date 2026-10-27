package com.cmhh.haloomnimotive.pack.model;

import java.util.List;

import javax.annotation.Nullable;

// A transmission's gearing (the `gearbox` block of a transmission part, see docs/powertrain.md):
//   gears          - forward ratios, 1st to Nth. BIGGER ratio = more wheel torque and a lower top speed
//                    in that gear (1st ~3.5, overdrive top ~0.8).
//   finalDrive     - the differential's fixed reduction, scaling the whole ratio spread. This is the
//                    lever for top speed (together with the engine's redline and the TYRE radius).
//   reverseRatios  - reverse ratios, LOW gear first (biggest magnitude) to HIGH gear last. Only their
//                    MAGNITUDES matter (the sign just marks "this gear turns backwards"); a bigger
//                    magnitude is a slower reverse. One entry is the old single-reverse gearbox; several
//                    give a heavy box a reverse RANGE (creeper + manoeuvring + road reverse).
//   reverseRatio   - compatibility scalar: the FIRST (lowest) reverse ratio. Authored files should use
//                    `reverse ratios`; the old `reverse ratio` field still parses as a one-gear list.
//   shiftTimeTicks - how long a shift cuts torque for.
//
// Deliberately NOT here:
//   - `wheel radius` is a TYRE property and lives on the wheel part (see WheelRadius / Powertrain).
//   - the upshift rpm is DERIVED from the engine's power peak (EngineCurve.powerPeakRpm), so an engine
//     and a gearbox can be combined freely without re-tuning a shift point for every pairing.
// There is also no `shift down` field: the gear is derived from speed by Powertrain.gearFor, which is
// stable without hysteresis (docs/powertrain.md §2.3 explains why the gear is a pure function of speed).
public record Gearbox(
        List<Double> gears,
        double finalDrive,
        double reverseRatio,
        int shiftTimeTicks,
        List<Double> reverseRatios) {

    // Old 4-arg call sites / probes: one reverse gear, exactly as before.
    public Gearbox(List<Double> gears, double finalDrive, double reverseRatio, int shiftTimeTicks) {
        this(gears, finalDrive, reverseRatio, shiftTimeTicks, List.of());
    }

    public Gearbox {
        gears = List.copyOf(gears);
        if (reverseRatios == null || reverseRatios.isEmpty()) {
            reverseRatios = List.of(reverseRatio);
        } else {
            reverseRatios = List.copyOf(reverseRatios);
            reverseRatio = reverseRatios.get(0);
        }
    }

    public int gearCount() {
        return this.gears.size();
    }

    // Gear ratio of a 1-based gear number (1 = first).
    public double ratio(int gear) {
        int i = Math.max(0, Math.min(this.gears.size() - 1, gear - 1));
        return this.gears.get(i);
    }

    // Total reduction in the given gear: gearbox x final drive.
    public double totalRatio(int gear) {
        return this.ratio(gear) * this.finalDrive;
    }

    // --- Reverse ---

    public int reverseGearCount() {
        return this.reverseRatios.size();
    }

    // Reverse ratio of a 1-based reverse gear (1 = lowest/creeper, last = tallest/fastest).
    public double reverseRatio(int reverseGear) {
        int i = Math.max(0, Math.min(this.reverseRatios.size() - 1, reverseGear - 1));
        return Math.abs(this.reverseRatios.get(i));
    }

    // Total reduction in a reverse gear (magnitude only - the sign is applied by the caller).
    public double reverseTotalRatio(int reverseGear) {
        return this.reverseRatio(reverseGear) * this.finalDrive;
    }

    // Compatibility: the lowest reverse. New code should pass the engaged reverse gear.
    public double reverseTotalRatio() {
        return this.reverseTotalRatio(1);
    }

    // Null when the gearing is usable, otherwise why it is not.
    @Nullable
    public String validate() {
        if (this.gears.isEmpty()) {
            // ONE ratio is legal: that is a single-speed (an EV's reduction box), where Powertrain.gearFor
            // always lands on gear 1 and the automatic box therefore never shifts - the HUD's R/N/D
            // display comes out of the same single gear. Two or more is just the ordinary multi-speed case.
            return "gears needs at least 1 forward ratio";
        }
        for (Double g : this.gears) {
            if (g == null || !(g > 0.0) || !Double.isFinite(g)) {
                return "every gear ratio must be a positive number";
            }
        }
        if (!(this.finalDrive > 0.0) || !Double.isFinite(this.finalDrive)) {
            return "final drive must be positive";
        }
        if (this.reverseRatios.isEmpty()) {
            return "at least one reverse ratio is required";
        }
        for (int i = 0; i < this.reverseRatios.size(); i++) {
            Double r = this.reverseRatios.get(i);
            if (r == null || r == 0.0 || !Double.isFinite(r)) {
                return "every reverse ratio must be a non-zero number";
            }
            if (i > 0 && Math.abs(r) >= Math.abs(this.reverseRatios.get(i - 1))) {
                // Low gear first: each successive reverse must be TALLER, otherwise the shift-speed
                // table would not be monotonic and the box would hunt between reverse gears.
                return "reverse ratios must go from the biggest magnitude to the smallest (low gear first)";
            }
        }
        if (this.shiftTimeTicks < 0) {
            return "shift time cannot be negative";
        }
        return null;
    }
}
