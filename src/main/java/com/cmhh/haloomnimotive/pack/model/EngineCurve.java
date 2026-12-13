package com.cmhh.haloomnimotive.pack.model;

import java.util.List;

import javax.annotation.Nullable;

// An engine's intrinsic output: how much crank torque it makes at each engine speed. Parsed from the
// `engine` block of an engine part (<pack>/data/attachments/engine/<id>.json, see docs/powertrain.md):
//   idle    - engine speed at idle. Used as the rpm FLOOR for the torque lookup, so a standing vehicle
//             can still launch (without it v=0 would mean rpm=0 and therefore torque=0).
//   redline - engine speed at which the engine runs out of revs. The top gear's `redline` speed IS the
//             vehicle's top speed (see Gearbox.topSpeedMs), and reverse is capped the same way.
//   torque  - the curve itself (N*m vs rpm), linear between nodes and clamped at both ends.
// NOTE: the FIRST torque node should sit at or below `idle`, or a standing start looks up the first
// node instead of the value the author intended.
public record EngineCurve(double idleRpm, double redline, List<TorqueNode> torque) {

    // Torque (N*m) at an engine speed: piecewise-linear, clamped to the first/last node.
    public double torqueAt(double rpm) {
        if (this.torque.isEmpty()) {
            return 0.0;
        }
        TorqueNode first = this.torque.get(0);
        if (rpm <= first.rpm()) {
            return first.torque();
        }
        for (int i = 1; i < this.torque.size(); i++) {
            TorqueNode a = this.torque.get(i - 1);
            TorqueNode b = this.torque.get(i);
            if (rpm <= b.rpm()) {
                double span = b.rpm() - a.rpm();
                double t = span <= 1.0e-6 ? 1.0 : (rpm - a.rpm()) / span;
                return a.torque() + (b.torque() - a.torque()) * t;
            }
        }
        return this.torque.get(this.torque.size() - 1).torque();
    }

    // Engine speed of PEAK POWER: the rpm maximising torque(rpm) x rpm. Power is what actually pushes the
    // vehicle through the gears, so this - not an authored constant - is where the automatic box upshifts
    // (see Powertrain). Sampled on a fine grid: the product is piecewise quadratic, and 25 rpm is far
    // below what the shift-speed table can resolve. Clamped to the rev range, so a curve whose power
    // keeps climbing simply shifts at the redline.
    public double powerPeakRpm() {
        double bestRpm = this.idleRpm;
        double bestPower = Double.NEGATIVE_INFINITY;
        for (double rpm = this.idleRpm; rpm <= this.redline; rpm += 25.0) {
            double power = this.torqueAt(rpm) * rpm;
            if (power > bestPower) {
                bestPower = power;
                bestRpm = rpm;
            }
        }
        return Math.min(bestRpm, this.redline);
    }

    // Engine speed of PEAK TORQUE: the highest point of the curve itself, which is where a clutch-slip launch
    // holds the crank (see Powertrain.launchRpm). Unlike powerPeakRpm this maximises the torque alone - during
    // a launch the engine is not climbing the rev range, it is being held at one speed while the wheels catch
    // up, so the rpm that produces the most force at the contact patch is the one that matters. Sampled on the
    // same 25 rpm grid, and clamped to the rev range.
    public double torquePeakRpm() {
        if (this.torque.isEmpty()) {
            return this.idleRpm;
        }
        double bestRpm = this.torque.get(0).rpm();
        double bestTorque = Double.NEGATIVE_INFINITY;
        for (double rpm = this.idleRpm; rpm <= this.redline; rpm += 25.0) {
            double torque = this.torqueAt(rpm);
            if (torque > bestTorque) {
                bestTorque = torque;
                bestRpm = rpm;
            }
        }
        return Math.max(this.idleRpm, Math.min(bestRpm, this.redline));
    }

    // Null when the curve is usable, otherwise why it is not. Bad data is rejected at parse time so a
    // typo falls back to the legacy acceleration-phase path instead of producing nonsense physics.
    @Nullable
    public String validate() {
        if (this.torque.size() < 2) {
            return "torque curve needs at least 2 nodes";
        }
        if (!(this.idleRpm > 0.0) || !(this.redline > this.idleRpm)) {
            return "need 0 < idle rpm < redline (got idle=" + this.idleRpm + ", redline=" + this.redline + ")";
        }
        double lastRpm = Double.NEGATIVE_INFINITY;
        for (TorqueNode n : this.torque) {
            if (!Double.isFinite(n.rpm()) || !Double.isFinite(n.torque())) {
                return "torque node is not finite";
            }
            if (n.rpm() <= lastRpm) {
                return "torque nodes must be sorted by strictly increasing rpm";
            }
            lastRpm = n.rpm();
        }
        return null;
    }
}
