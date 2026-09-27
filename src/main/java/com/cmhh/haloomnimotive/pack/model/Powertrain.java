package com.cmhh.haloomnimotive.pack.model;

import java.util.Objects;

import javax.annotation.Nullable;

// The whole drivetrain: engine torque curve x gearbox ratios x tyre radius x optional turbocharger,
// plus the chassis's transmission efficiency. See docs/powertrain.md.
//
// This class is PURE MATH on purpose - no Minecraft types, no per-entity state. The runtime physics
// (VehicleWheelEntity) and the design desk's estimates share it, so the numbers shown in the design
// desk and the numbers felt in game come from one implementation and cannot drift apart.
//
// It is a CLASS rather than a record because several values are DERIVED from the three authored pieces
// and cost real work to compute, so they are precomputed once here instead of per tick:
//   shiftUpRpm  - the engine's peak-power rpm (EngineCurve.powerPeakRpm), NOT an authored constant, so
//                 any engine can be paired with any gearbox without re-tuning a shift point.
//   shiftSpeeds - the speed at which each gear reaches shiftUpRpm; Powertrain.gearFor walks this table
//                 every tick, so it must not be recomputed.
//   topSpeedMs / reverseTopSpeedMs - top gear and reverse gear at redline.
// Raw components are: engine, gearbox, wheelRadius (from the TYRE part), turbo (nullable), efficiency.
//
// Stateful values (boost level, and the airborne rpm) are NOT held here: they live with the caller,
// which steps them through the helpers below. That keeps this class usable from both sides of the
// client/server split and from a headless simulation.
public final class Powertrain {
    // Torque retained while a shift is in progress. Not 0: a full cut costs ~0.9 s over a 0-100 run
    // with `shift time` 6, and 35% keeps the shift bump without gutting acceleration (docs §2.3).
    public static final double SHIFT_TORQUE_SCALE = 0.35;

    // Time constant of the free-revving engine while airborne (docs §1.4). Small enough that the
    // throttle feels direct, big enough that a jab of throttle is not an instant redline.
    public static final double AIRBORNE_SPINUP_SECONDS = 0.25;

    // Ground-vehicle sanity ceiling: designs above this get a warning log at parse time (docs §5.4).
    public static final double TOP_SPEED_WARN_KMH = 200.0;

    // Tyre radius used when no equipped wheel declares one (keeps old packs, and any chassis with no
    // wheel part, on the radius the bundled gearing was calibrated against).
    public static final double DEFAULT_WHEEL_RADIUS = 0.35;

    private final EngineCurve engine;
    private final Gearbox gearbox;
    private final double wheelRadius;
    @Nullable
    private final TurboSpec turbo;
    private final double efficiency;

    // --- Derived once at construction ---
    private final double shiftUpRpm;
    private final double[] shiftSpeedMps;   // indexed by 1-based gear; [0] unused
    private final double topSpeedMs;
    private final double reverseTopSpeedMs;

    public Powertrain(EngineCurve engine, Gearbox gearbox, double wheelRadius,
            @Nullable TurboSpec turbo, double efficiency) {
        this.engine = engine;
        this.gearbox = gearbox;
        this.wheelRadius = wheelRadius > 0.0 ? wheelRadius : DEFAULT_WHEEL_RADIUS;
        this.turbo = turbo;
        this.efficiency = efficiency;
        this.shiftUpRpm = engine.powerPeakRpm();
        int n = gearbox.gearCount();
        this.shiftSpeedMps = new double[n + 1];
        for (int g = 1; g <= n; g++) {
            this.shiftSpeedMps[g] = speedAtRpm(g, this.shiftUpRpm);
        }
        this.topSpeedMs = speedAtRpm(n, engine.redline());
        this.reverseTopSpeedMs = engine.redline() / (gearbox.reverseTotalRatio() * 60.0)
                * (2.0 * Math.PI * this.wheelRadius);
    }

    // --- Accessors for the authored pieces ---
    public EngineCurve engine() {
        return this.engine;
    }

    public Gearbox gearbox() {
        return this.gearbox;
    }

    public double wheelRadius() {
        return this.wheelRadius;
    }

    @Nullable
    public TurboSpec turbo() {
        return this.turbo;
    }

    public double efficiency() {
        return this.efficiency;
    }

    // --- Engine speed ---

    // Road speed (m/s) at which the given gear reaches an engine speed.
    public double speedAtRpm(int gear, double rpm) {
        return rpm / (this.gearbox.totalRatio(gear) * 60.0) * (2.0 * Math.PI * this.wheelRadius);
    }

    // Engine speed (rpm) at a road speed in a given gear: the wheels drive the crank through the
    // gearing, floored at idle so a standing vehicle still has usable torque (docs §1.3).
    public double rpmAt(double speedMs, int gear) {
        double ratio = this.gearbox.totalRatio(gear);
        double rpm = Math.abs(speedMs) / (2.0 * Math.PI * this.wheelRadius) * ratio * 60.0;
        return Math.max(this.engine.idleRpm(), rpm);
    }

    // Engine speed through the reverse ratio (magnitude only).
    public double rpmReverse(double speedMs) {
        double rpm = Math.abs(speedMs) / (2.0 * Math.PI * this.wheelRadius)
                * this.gearbox.reverseTotalRatio() * 60.0;
        return Math.max(this.engine.idleRpm(), rpm);
    }

    // Engine speed while airborne: the wheels are unloaded, so the crank is no longer tied to road speed
    // and follows the throttle instead (docs §1.4). This value feeds nothing but the tachometer and the
    // turbo's boost - it must never reach driveAccel*, because the gear/thrust model stays a pure
    // function of road speed.
    public double airborneRpm(double throttle, double rpm, double dt) {
        double target = this.engine.idleRpm()
                + Math.min(1.0, Math.abs(throttle)) * (this.engine.redline() - this.engine.idleRpm());
        double k = 1.0 - Math.exp(-dt / AIRBORNE_SPINUP_SECONDS);
        return rpm + (target - rpm) * k;
    }

    // --- Thrust ---

    // Forward acceleration (m/s^2) at a road speed in a given gear, with a boost level in [0,1].
    // a = torque(rpm) x boost multiplier x total ratio x efficiency / (wheel radius x mass)
    public double driveAccel(double speedMs, int gear, double mass, double boost) {
        if (mass <= 0.0) {
            return 0.0;
        }
        double torque = effectiveTorque(rpmAt(speedMs, gear), boost);
        double ratio = this.gearbox.totalRatio(gear);
        return torque * ratio * this.efficiency / (this.wheelRadius * mass);
    }

    // Reverse acceleration (m/s^2, magnitude): the same chain through the reverse ratio.
    public double driveAccelReverse(double speedMs, double mass, double boost) {
        if (mass <= 0.0) {
            return 0.0;
        }
        double torque = effectiveTorque(rpmReverse(speedMs), boost);
        return torque * this.gearbox.reverseTotalRatio() * this.efficiency / (this.wheelRadius * mass);
    }

    // Crank torque after the turbo's multiplier (no turbo = the raw curve).
    public double effectiveTorque(double rpm, double boost) {
        double base = this.engine.torqueAt(rpm);
        return this.turbo == null ? base : base * (1.0 + this.turbo.boostGain() * boost);
    }

    // --- Turbo ---

    public boolean hasTurbo() {
        return this.turbo != null;
    }

    // Target boost level (0..1) at an engine speed; 0 without a turbo. The turbo's spool points are
    // fractions of THIS engine's redline, so the same turbo part suits any engine (see TurboSpec).
    public double boostTarget(double rpm) {
        return this.turbo == null ? 0.0 : this.turbo.target(rpm, this.engine.redline());
    }

    // One tick of the boost lag towards `boostTarget`; stays 0 without a turbo.
    public double stepBoost(double boost, double rpm, double dt) {
        return this.turbo == null ? 0.0 : this.turbo.step(boost, rpm, this.engine.redline(), dt);
    }

    // --- Gearing ---

    // Gear (1-based) for a road speed: the highest gear whose upshift threshold the vehicle has passed.
    // A pure function of |v| - see docs/powertrain.md §2.3 for why this is not stored state. Walks the
    // precomputed shift-speed table, so it is O(gears) integer-free work with no pow/trig per tick.
    public int gearFor(double speedMs) {
        int n = this.gearbox.gearCount();
        int g = 1;
        double v = Math.abs(speedMs);
        while (g < n && v >= this.shiftSpeedMps[g]) {
            g++;
        }
        return g;
    }

    public int gearCount() {
        return this.gearbox.gearCount();
    }

    public int shiftTimeTicks() {
        return this.gearbox.shiftTimeTicks();
    }

    // The rpm the box upshifts at: the engine's peak-power rpm (docs §2.3).
    public double shiftUpRpm() {
        return this.shiftUpRpm;
    }

    public double redline() {
        return this.engine.redline();
    }

    public double idleRpm() {
        return this.engine.idleRpm();
    }

    // --- Top speeds ---

    // Forward top speed (m/s): the top gear at redline. This replaces the old "last acceleration-phase
    // node" derivation and is what the entity clamps to.
    public double topSpeedMs() {
        return this.topSpeedMs;
    }

    // Reverse top speed (m/s): the reverse ratio at redline. Replaces the old `maxSpeed / 6` constant.
    public double reverseTopSpeedMs() {
        return this.reverseTopSpeedMs;
    }

    public double topSpeedKmh() {
        return this.topSpeedMs * 3.6;
    }

    // --- Estimates ---

    // Seconds to accelerate from a standstill to `targetMs`, or -1 when the vehicle cannot reach it.
    // A headless replay of the runtime model - same gear map, same shift cut, same boost lag - stepped
    // at 20 Hz, so the design desk's 0-100 matches what the vehicle actually does.
    public double timeToSpeed(double targetMs, double mass) {
        if (targetMs <= 0.0) {
            return 0.0;
        }
        double top = this.topSpeedMs;
        if (targetMs > top) {
            return -1.0; // beyond the gearing's reach, whatever the torque curve says
        }
        double dt = 1.0 / 20.0;
        double maxSeconds = 120.0;
        double v = 0.0;
        double boost = 0.0;
        int gear = 1;
        int shiftTimer = 0;
        for (double t = 0.0; t < maxSeconds; t += dt) {
            int next = gearFor(v);
            if (next != gear) {
                gear = next;
                shiftTimer = this.gearbox.shiftTimeTicks();
            }
            double cut = shiftTimer > 0 ? SHIFT_TORQUE_SCALE : 1.0;
            if (shiftTimer > 0) {
                shiftTimer--;
            }
            v = Math.min(top, v + driveAccel(v, gear, mass, boost) * cut * dt);
            boost = stepBoost(boost, rpmAt(v, gear), dt);
            if (v >= targetMs) {
                return t + dt;
            }
        }
        return -1.0;
    }

    // --- Validation ---

    // Null when the whole drivetrain is usable, otherwise why it is not. The caller falls back to the
    // legacy acceleration-phase path on any failure (docs §5.5).
    @Nullable
    public String validate() {
        String e = this.engine.validate();
        if (e != null) {
            return e;
        }
        String g = this.gearbox.validate();
        if (g != null) {
            return g;
        }
        if (this.turbo != null) {
            String t = this.turbo.validate();
            if (t != null) {
                return t;
            }
        }
        if (!(this.wheelRadius > 0.0) || !Double.isFinite(this.wheelRadius)) {
            return "wheel radius must be positive";
        }
        if (!(this.efficiency > 0.0) || !Double.isFinite(this.efficiency)) {
            return "engine efficiency must be positive";
        }
        return null;
    }

    // A one-line summary for the startup log.
    public String describe() {
        return String.format("idle=%.0f redline=%.0f shiftUp=%.0f gears=%d final=%.2f rev=%.2f R=%.2f%s"
                        + " -> top=%.1fkm/h reverse=%.1fkm/h",
                this.engine.idleRpm(), this.engine.redline(), this.shiftUpRpm, this.gearbox.gearCount(),
                this.gearbox.finalDrive(), this.gearbox.reverseRatio(), this.wheelRadius,
                this.turbo == null ? "" : String.format(" boost=%.2f", this.turbo.boostGain()),
                this.topSpeedKmh(), this.reverseTopSpeedMs * 3.6);
    }

    // --- Identity ---
    // Value equality: VehicleWheelEntity compares the resolved drivetrain to decide whether to reset the
    // derived per-vehicle state (gear/boost), and resolve() builds a fresh instance per call - so this
    // must compare structurally or an unrelated part swap would reset the gearbox.

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Powertrain p)) {
            return false;
        }
        return Double.compare(this.wheelRadius, p.wheelRadius) == 0
                && Double.compare(this.efficiency, p.efficiency) == 0
                && this.engine.equals(p.engine)
                && this.gearbox.equals(p.gearbox)
                && Objects.equals(this.turbo, p.turbo);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.engine, this.gearbox, this.wheelRadius, this.turbo, this.efficiency);
    }
}
