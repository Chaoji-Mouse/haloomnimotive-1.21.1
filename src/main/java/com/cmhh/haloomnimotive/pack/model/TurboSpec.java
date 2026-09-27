package com.cmhh.haloomnimotive.pack.model;

import javax.annotation.Nullable;

// A turbocharger (the `turbo` block of a turbocharger part, see docs/powertrain.md §3). A turbo makes
// no power of its own - it is a multiplier on the engine's torque, and it is a STATEFUL one:
//   boostGain     - torque added at full boost (0.45 = +45%).
//   spinUpRatio   - below this fraction of the REDLINE the exhaust has too little energy and boost is
//                   zero ("boost threshold" / turbo lag's low-rpm end).
//   fullBoostRatio- by this fraction of the redline full boost is reached; above it the wastegate holds
//                   it there.
//   lagSeconds    - first-order time constant for boost to follow its target, i.e. how long the turbo
//                   takes to spool.
//
// The two speeds are RATIOS OF THE ENGINE'S REDLINE, not absolute rpm, so ONE turbo part suits any
// engine instead of having to be re-tuned per engine (the whole point of making the turbo a separate
// part). A turbo bolted to a 6000 rpm L6 spools at 2520/4500; the same part on a 7000 rpm V8 spools at
// 2940/5250 - i.e. it keeps the same place in the powerband.
//
// The resulting boost level lives in [0,1] and is carried by the caller (it is a stateful value, so the
// runtime and the design-desk simulation must step it identically - see Powertrain).
public record TurboSpec(double boostGain, double spinUpRatio, double fullBoostRatio, double lagSeconds) {

    // Engine speed at which boost starts building (rpm).
    public double spinUpRpm(double redline) {
        return this.spinUpRatio * redline;
    }

    // Engine speed at which full boost is reached (rpm).
    public double fullBoostRpm(double redline) {
        return this.fullBoostRatio * redline;
    }

    // Target boost level (0..1) at an engine speed: 0 below spin-up, 1 at full boost, linear between.
    public double target(double rpm, double redline) {
        double from = this.spinUpRpm(redline);
        double to = this.fullBoostRpm(redline);
        double span = to - from;
        if (span <= 1.0e-6) {
            return rpm >= to ? 1.0 : 0.0;
        }
        return Math.max(0.0, Math.min(1.0, (rpm - from) / span));
    }

    // One tick of the first-order lag towards the target (dt in seconds). exp() is deterministic, so
    // both sides of the client/server split step identically from the same tick sequence.
    public double step(double boost, double rpm, double redline, double dt) {
        if (this.lagSeconds <= 1.0e-6) {
            return this.target(rpm, redline); // no lag configured: snap straight to the target
        }
        double k = 1.0 - Math.exp(-dt / this.lagSeconds);
        return boost + (this.target(rpm, redline) - boost) * k;
    }

    // Null when the spec is usable, otherwise why it is not.
    @Nullable
    public String validate() {
        if (!(this.boostGain >= 0.0) || !Double.isFinite(this.boostGain)) {
            return "boost gain cannot be negative";
        }
        if (!(this.lagSeconds >= 0.0) || !Double.isFinite(this.lagSeconds)) {
            return "lag cannot be negative";
        }
        if (!(this.spinUpRatio >= 0.0) || !(this.fullBoostRatio <= 1.0)
                || !(this.spinUpRatio < this.fullBoostRatio)) {
            return "need 0 <= spin up ratio < full boost ratio <= 1 (of the redline), got "
                    + this.spinUpRatio + " / " + this.fullBoostRatio;
        }
        return null;
    }
}
