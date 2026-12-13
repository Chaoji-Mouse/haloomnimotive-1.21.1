package com.cmhh.haloomnimotive.pack.model;

import javax.annotation.Nullable;

// A turbocharger (the `turbo` block of a turbocharger part, see docs/powertrain.md §3). A turbo makes no power
// of its own - it is a multiplier on the engine's torque, and it is a STATEFUL one.
//
// TWO states, because the real thing has two very different time scales and one number cannot describe both:
//   shaft  - the compressor SHAFT speed (0..1). Driven by exhaust energy, so it is the slow one: it spools up
//            on `lagSeconds` and, with no load, coasts down on `coastSeconds` (shaft inertia: seconds).
//   boost  - the MANIFOLD pressure (0..1) - what the gauge shows and what multiplies the torque. It follows
//            `shaft x throttle gate` FAST: the intake fills in tens of milliseconds, and it empties even faster
//            through the blow-off valve when the throttle shuts.
// That split is what makes a shift behave like a shift: the gate dips for the torque cut, the pressure drops
// only part way (the shaft is still spinning), and the moment the cut ends the pressure snaps back - a crisp
// flutter instead of either "nothing happens" (a single slow lag) or "the boost dies for a second" (a single
// fast one).
//
// Fields:
//   boostGain     - torque added at full boost (0.45 = +45%).
//   spinUpRatio   - below this fraction of the REDLINE the exhaust has too little energy and boost is
//                   zero ("boost threshold" / turbo lag's low-rpm end).
//   fullBoostRatio- by this fraction of the redline the SHAFT reaches full speed; above it the wastegate
//                   holds the pressure there.
//   lagSeconds    - shaft spool-up time constant (0 = belt-driven, i.e. a supercharger: the shaft IS the
//                   engine and follows `target` exactly).
//   dumpLagSeconds- manifold EMPTYING time constant (the blow-off valve). Filling is always fast.
//   coastSeconds  - shaft coast-down time constant with no load (a lift or a torque cut). The shaft keeps
//                   spinning, which is why re-applying the throttle brings the boost straight back.
//   shiftDrop     - throttle gate during a gearbox torque cut (1 = no drop, 0 = shut like a lift). A modern
//                   box closes the throttle part way for the shift, so the manifold loses only part of its
//                   pressure.
//
// The spool points are RATIOS OF THE ENGINE'S REDLINE, not absolute rpm, so ONE turbo part suits any engine
// instead of having to be re-tuned per engine (the whole point of making the turbo a separate part).
public record TurboSpec(double boostGain, double spinUpRatio, double fullBoostRatio, double lagSeconds,
                        double dumpLagSeconds, double coastSeconds, double shiftDrop) {

    // Filling the intake is not a turbo property - it is the volume between the compressor and the valves,
    // which is the same story for every forced-induction part. Only EMPTYING is authored (the blow-off).
    public static final double MANIFOLD_FILL_SECONDS = 0.05;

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

    // One tick of the SHAFT. Loaded it chases the exhaust demand on `lagSeconds`; unloaded it coasts towards
    // zero on `coastSeconds` (it does not stop when the throttle shuts). A belt-driven compressor (lag = 0)
    // has no independent shaft at all, so it simply follows the demand either way.
    public double stepShaft(double shaft, double rpm, double redline, boolean loaded, double dt) {
        double demand = this.target(rpm, redline);
        if (this.lagSeconds <= 1.0e-6) {
            return demand; // supercharger: the shaft IS the engine
        }
        double goal = loaded ? demand : 0.0;
        double tau = loaded ? this.lagSeconds : this.coastSeconds;
        if (tau <= 1.0e-6) {
            return goal;
        }
        return shaft + (goal - shaft) * (1.0 - Math.exp(-dt / tau));
    }

    // One tick of the MANIFOLD pressure, from the shaft speed and the throttle gate. Filling is fast (the
    // intake volume), emptying uses the authored blow-off time.
    public double stepManifold(double boost, double shaft, boolean loaded, boolean cutting, double dt) {
        double target = shaft * this.throttleGate(loaded, cutting);
        double tau = target >= boost ? MANIFOLD_FILL_SECONDS : this.dumpLagSeconds;
        if (tau <= 1.0e-6) {
            return target;
        }
        return boost + (target - boost) * (1.0 - Math.exp(-dt / tau));
    }

    // How far the throttle is open for the compressor: shut on a lift (the blow-off dumps the whole manifold),
    // part way during a gearbox torque cut, wide open under load.
    public double throttleGate(boolean loaded, boolean cutting) {
        if (!loaded) {
            return 0.0;
        }
        return cutting ? Math.max(0.0, Math.min(1.0, this.shiftDrop)) : 1.0;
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
        if (!(this.dumpLagSeconds >= 0.0) || !Double.isFinite(this.dumpLagSeconds)) {
            return "dump lag cannot be negative";
        }
        if (!(this.coastSeconds >= 0.0) || !Double.isFinite(this.coastSeconds)) {
            return "coast cannot be negative";
        }
        if (!(this.shiftDrop >= 0.0) || this.shiftDrop > 1.0 || !Double.isFinite(this.shiftDrop)) {
            return "need 0 <= shift drop <= 1, got " + this.shiftDrop;
        }
        if (!(this.spinUpRatio >= 0.0) || !(this.fullBoostRatio <= 1.0)
                || !(this.spinUpRatio < this.fullBoostRatio)) {
            return "need 0 <= spin up ratio < full boost ratio <= 1 (of the redline), got "
                    + this.spinUpRatio + " / " + this.fullBoostRatio;
        }
        return null;
    }
}
