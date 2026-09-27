package com.cmhh.haloomnimotive.pack.model;

import java.util.List;

import javax.annotation.Nullable;

// A transmission's gearing (the `gearbox` block of a transmission part, see docs/powertrain.md):
//   gears         - forward ratios, 1st to Nth. BIGGER ratio = more wheel torque and a lower top speed
//                   in that gear (1st ~3.5, overdrive top ~0.8).
//   finalDrive    - the differential's fixed reduction, scaling the whole ratio spread. This is the
//                   lever for top speed (together with the engine's redline and the TYRE radius).
//   reverseRatio  - reverse gear ratio. Only its MAGNITUDE is used (the sign just marks "this gear
//                   turns backwards"); a bigger magnitude gives a slower reverse.
//   shiftTimeTicks- how long a shift cuts torque for.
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
        int shiftTimeTicks) {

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

    // Total reduction in reverse (magnitude only - the sign is applied by the caller).
    public double reverseTotalRatio() {
        return Math.abs(this.reverseRatio) * this.finalDrive;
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
        if (this.reverseRatio == 0.0 || !Double.isFinite(this.reverseRatio)) {
            return "reverse ratio must be non-zero";
        }
        if (this.shiftTimeTicks < 0) {
            return "shift time cannot be negative";
        }
        return null;
    }
}
