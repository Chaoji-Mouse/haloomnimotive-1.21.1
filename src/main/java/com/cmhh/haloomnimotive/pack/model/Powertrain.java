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
    // Torque retained while a shift is in progress: 0 = the throttle is fully cut for the shift, so the
    // engine drives nothing until the gear is in (a true "shift interruption", docs/powertrain.md §2.3).
    // This is deliberately the harsh option: a cut costs real time on a 0-100 because the vehicle coasts
    // for the whole `shift time`, so a long `shift time` now hurts acceleration far more than it did when
    // a partial cut was retained. Packs that want the old, gentler behaviour want a SHORT `shift time`.
    public static final double SHIFT_TORQUE_SCALE = 0.0;

    // Time constant of the free-revving engine while airborne (docs §1.4). Small enough that the
    // throttle feels direct, big enough that a jab of throttle is not an instant redline.
    // NOTE: there is deliberately no shift equivalent. A gear change is a torque interruption, not a
    // free-rev, so the engine speed stays tied to road speed on the ground even mid-shift.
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
    private final double launchRpm;         // crank speed held during a clutch-slip launch
    private final double[] shiftSpeedMps;   // indexed by 1-based gear; [0] unused
    private final double[] reverseShiftSpeedMps; // indexed by 1-based reverse gear; [0] unused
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
        // Clutch-slip launch speed: the rpm that makes the most crank torque (see rpmUnderLoad).
        this.launchRpm = Math.max(engine.idleRpm(),
                Math.min(engine.torquePeakRpm(), engine.redline()));
        int n = gearbox.gearCount();
        this.shiftSpeedMps = new double[n + 1];
        for (int g = 1; g <= n; g++) {
            this.shiftSpeedMps[g] = speedAtRpm(g, this.shiftUpRpm);
        }
        this.topSpeedMs = speedAtRpm(n, engine.redline());
        int r = gearbox.reverseGearCount();
        this.reverseShiftSpeedMps = new double[r + 1];
        for (int g = 1; g <= r; g++) {
            this.reverseShiftSpeedMps[g] = reverseSpeedAtRpm(g, this.shiftUpRpm);
        }
        this.reverseTopSpeedMs = reverseSpeedAtRpm(r, engine.redline());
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
        return rpmReverse(speedMs, 1);
    }

    // Engine speed through a specific reverse gear (1 = lowest/creeper, last = fastest).
    public double rpmReverse(double speedMs, int reverseGear) {
        double rpm = Math.abs(speedMs) / (2.0 * Math.PI * this.wheelRadius)
                * this.gearbox.reverseTotalRatio(reverseGear) * 60.0;
        return Math.max(this.engine.idleRpm(), rpm);
    }

    // Road speed (m/s) at which a reverse gear reaches an engine speed.
    public double reverseSpeedAtRpm(int reverseGear, double rpm) {
        return rpm / (this.gearbox.reverseTotalRatio(reverseGear) * 60.0)
                * (2.0 * Math.PI * this.wheelRadius);
    }

    // Engine speed while airborne: the wheels are unloaded, so the crank is no longer tied to road speed
    // and follows the ACCELERATOR PEDAL instead (docs §1.4). This is the ONLY free-rev in the model: a gear
    // change does NOT free-rev (it is a torque interruption, see SHIFT_TORQUE_SCALE), so the engine speed
    // stays a pure read of road speed on the ground - through a shift included.
    //
    // `pedal` is a normalised 0..1 ACCELERATOR demand, not the raw input axis: the brake pedal (S while
    // driving forward, W while reversing) is a negative axis value and must land on 0 here. Taking the
    // absolute value of the raw axis used to make stepping on the brake in mid-air rev the engine to the
    // redline - the vehicle "free-revved" exactly when the driver asked to slow down.
    //
    // Feeds nothing but the tachometer and the turbo's boost - it must never reach driveAccel*, because the
    // gear/thrust model stays a pure function of road speed.
    public double airborneRpm(double pedal, double rpm, double dt) {
        double target = this.engine.idleRpm()
                + Math.min(1.0, Math.max(0.0, pedal)) * (this.engine.redline() - this.engine.idleRpm());
        double k = 1.0 - Math.exp(-dt / AIRBORNE_SPINUP_SECONDS);
        return rpm + (target - rpm) * k;
    }

    // --- Displayed engine speed (the tacho + the engine mix) ---

    // Response time (seconds) of the displayed engine speed when NOT shifting: how fast the needle and the
    // engine mix follow ordinary rev changes (throttle, load, the idle clamp).
    public static final float DISPLAY_RESPONSE_SECONDS = 0.20F;

    // A shift shorter than this many ticks gets the base response instead of an even faster sweep: below ~2
    // ticks the exponential is at the edge of what a 20 Hz tick can express, and a gearbox that quick should
    // read as an instant snap rather than a stutter.
    public static final int MIN_SHIFT_EASE_TICKS = 2;

    // How much of the remaining gap to close this tick when easing the DISPLAYED engine speed towards the
    // value the gearing implies.
    //
    // OUTSIDE a shift this is a fixed time constant: ordinary rev changes are small and continuous, so a
    // steady response is what keeps the tacho needle and the engine mix feeling attached to the throttle.
    //
    // DURING a shift it is instead tied to the SHIFT WINDOW, which is the whole point. A shift drops the
    // engine speed in one step when the new gear is selected, but the gearbox then holds torque cut for the
    // rest of `shift time`. With a fixed rate the sweep finished in ~4 ticks while a 10-tick shift was still
    // cutting torque, so the revs sat parked at the new gear for the remaining 0.3 s and the drop visibly
    // (and audibly) disagreed with the shift. Deriving the rate from what is LEFT of the window makes the
    // sweep land as the window closes, for ANY authored `shift time` - 4 ticks or 20 - so the two can no
    // longer mismatch. Shortening `shift time` therefore speeds the drop up instead of leaving a gap.
    //
    // `shiftTimer` is the ticks left in the power interruption (0 = engaged), so "ticks left" is exactly how
    // long the torque cut still has to run.
    //
    // Lives here rather than in the entity or the client because it is pure math that BOTH the entity (which
    // applies it to the synced display value) and the client (the HUD and the engine mix, which must sweep
    // identically) need - and a dedicated server must not load the client's sound classes.
    public static float displayEase(int shiftTimer) {
        if (shiftTimer >= MIN_SHIFT_EASE_TICKS) {
            // Reach ~99% of the drop as the window closes (a time constant 1/5 of the time left).
            float tauSeconds = Math.max(1.0e-4F, shiftTimer / 20.0F / 5.0F);
            return 1.0F - (float) Math.exp(-0.05 / tauSeconds);
        }
        return 1.0F - (float) Math.exp(-0.05 / DISPLAY_RESPONSE_SECONDS); // == 0.7 at 20 Hz
    }

    // --- Thrust ---

    // Forward acceleration (m/s^2) at a road speed in a given gear, with a boost level in [0,1].
    // a = torque(rpm) x boost multiplier x total ratio x efficiency / (wheel radius x mass)
    //
    // This is the LOCKED-CLUTCH figure: the crank is wherever the gearing puts it. Used for everything that
    // reasons about a MOVING vehicle (gear scheduling, climb limits, the steady state of the estimate). A
    // standing START goes through driveAccelLaunching instead - see rpmUnderLoad.
    public double driveAccel(double speedMs, int gear, double mass, double boost) {
        return driveAccelAtRpm(rpmAt(speedMs, gear), gear, mass, boost);
    }

    // The same chain at an explicit crank speed. `rpm` is what the clutch decides: geared (rpmAt) once the
    // clutch is locked, the launch floor while it is still slipping (rpmUnderLoad).
    private double driveAccelAtRpm(double rpm, int gear, double mass, double boost) {
        if (mass <= 0.0) {
            return 0.0;
        }
        double torque = effectiveTorque(rpm, boost);
        double ratio = this.gearbox.totalRatio(gear);
        return torque * ratio * this.efficiency / (this.wheelRadius * mass);
    }

    // --- Clutch-slip launch (docs/grade.md §6.2) ---
    //
    // There is deliberately no clutch in this model, but a STANDING vehicle still launches through one, and
    // leaving that out had a visible consequence: `rpmAt(0, gear)` is floored at IDLE, so the thrust at a
    // standstill was the torque of the curve's first node - about two thirds of peak on the shipped engines -
    // and a powerful vehicle never asked the tires for more than they could pass. That is not a launch. With
    // the clutch still slipping the crank can sit at the speed that makes the most torque while the wheels
    // catch up, which is exactly what lets a big engine break the tires loose from a standstill.
    //
    // So the LOWEST forward gear (and the lowest reverse gear) gets an rpm FLOOR of the torque peak. Two
    // properties fall out of that on their own:
    //
    //   - the slip ENDS by itself: the floor is a `max`, so once the wheels have dragged the crank past the
    //     launch speed (that happens at speedAtRpm(1, launchRpm)) the geared value wins and the curve takes
    //     over again;
    //   - only 1st (and R1) is affected, because a clutch only ever slips from a standstill. Applying the
    //     floor in every gear would hand a vehicle cruising in 4th the peak torque it cannot make at that
    //     crank speed, which would be a far bigger change than this feature.
    //
    // `pedalDown` is the driver's foot. With the throttle released the clutch is at rest, so a standing
    // vehicle reads its idle speed and the floor is not applied.
    public double launchRpm() {
        return this.launchRpm;
    }

    // Crank speed to present for a road speed in a gear, WITH the launch floor where it belongs.
    public double rpmUnderLoad(double speedMs, int gear, boolean pedalDown) {
        double geared = rpmAt(speedMs, gear);
        if (!pedalDown || gear != 1) {
            return geared;
        }
        return Math.max(geared, this.launchRpm);
    }

    // The same for reverse, where only the lowest reverse gear (the creeper) can be launched from rest.
    public double rpmUnderLoadReverse(double speedMs, int reverseGear, boolean pedalDown) {
        double geared = rpmReverse(speedMs, reverseGear);
        if (!pedalDown || reverseGear != 1) {
            return geared;
        }
        return Math.max(geared, this.launchRpm);
    }

    // Thrust for a launch: the drivetrain may hold the crank at its launch speed while the clutch slips.
    // Identical to driveAccel() above that speed and outside 1st gear.
    public double driveAccelLaunching(double speedMs, int gear, double mass, double boost) {
        return driveAccelAtRpm(rpmUnderLoad(speedMs, gear, true), gear, mass, boost);
    }

    // Reverse acceleration (m/s^2, magnitude): the same chain through the reverse ratio.
    public double driveAccelReverse(double speedMs, double mass, double boost) {
        return driveAccelReverse(speedMs, mass, boost, 1);
    }

    // Reverse acceleration in a specific reverse gear (1 = lowest/creeper, last = fastest).
    public double driveAccelReverse(double speedMs, double mass, double boost, int reverseGear) {
        return driveAccelReverseAtRpm(rpmReverse(speedMs, reverseGear), mass, boost, reverseGear);
    }

    // Reverse with the clutch-slip launch floor (R1 only) - the mirror of driveAccelLaunching.
    public double driveAccelReverseLaunching(double speedMs, double mass, double boost, int reverseGear) {
        return driveAccelReverseAtRpm(rpmUnderLoadReverse(speedMs, reverseGear, true), mass, boost, reverseGear);
    }

    private double driveAccelReverseAtRpm(double rpm, double mass, double boost, int reverseGear) {
        if (mass <= 0.0) {
            return 0.0;
        }
        double torque = effectiveTorque(rpm, boost);
        return torque * this.gearbox.reverseTotalRatio(reverseGear) * this.efficiency
                / (this.wheelRadius * mass);
    }

    // Best forward acceleration available in 1st gear, m/s^2: the PEAK crank torque through 1st, the
    // chassis efficiency and the tyre radius. Used by the "max climb grade" stat (GradePhysics): a climb
    // is a sustained low-speed load, so the engine can sit at its strongest rpm rather than at idle, and
    // that peak - not the idle torque - sets what the vehicle can hold on a slope. Boost is taken as 0
    // (a low-speed climb happens before a turbo has spooled), which keeps the figure conservative.
    public double maxDriveAccel(double mass) {
        if (!(mass > 0.0)) {
            return 0.0;
        }
        double peakTorque = 0.0;
        for (TorqueNode node : this.engine.torque()) {
            if (Double.isFinite(node.torque())) {
                peakTorque = Math.max(peakTorque, node.torque());
            }
        }
        return peakTorque * this.gearbox.totalRatio(1) * this.efficiency / (this.wheelRadius * mass);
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

    // The TURBO has two states (see TurboSpec): the compressor shaft (slow, driven by exhaust energy) and the
    // manifold pressure (fast, gated by the throttle). One tick of each; both stay 0 without a turbo.
    // `loaded` = the driver's foot is on the pedal, `cutting` = the gearbox is in a torque cut right now.
    public double stepTurboShaft(double shaft, double rpm, boolean loaded, boolean cutting, double dt) {
        return this.turbo == null ? 0.0 : this.turbo.stepShaft(shaft, rpm, this.engine.redline(),
                loaded && !cutting, dt);
    }

    public double stepManifold(double boost, double shaft, boolean loaded, boolean cutting, double dt) {
        return this.turbo == null ? 0.0 : this.turbo.stepManifold(boost, shaft, loaded, cutting, dt);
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

    // Reverse gear (1-based, low to high) for a road speed. Same pure function of |v| as gearFor.
    public int reverseGearFor(double speedMs) {
        int r = this.gearbox.reverseGearCount();
        int g = 1;
        double v = Math.abs(speedMs);
        while (g < r && v >= this.reverseShiftSpeedMps[g]) {
            g++;
        }
        return g;
    }

    public int reverseGearCount() {
        return this.gearbox.reverseGearCount();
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
        double shaft = 0.0;
        double boost = 0.0;
        int gear = 1;
        int shiftTimer = 0;
        for (double t = 0.0; t < maxSeconds; t += dt) {
            int next = gearFor(v);
            if (next != gear) {
                gear = next;
                shiftTimer = this.gearbox.shiftTimeTicks();
            }
            boolean cutting = shiftTimer > 0;
            double cut = cutting ? SHIFT_TORQUE_SCALE : 1.0;
            if (cutting) {
                shiftTimer--;
            }
            // Full throttle throughout, so the clutch may slip in 1st exactly as it does at runtime (the
            // launch floor), and the crank speed the turbo sees is that same slipped speed.
            double crank = rpmUnderLoad(v, gear, true);
            v = Math.min(top, v + driveAccelAtRpm(crank, gear, mass, boost) * cut * dt);
            // A shift is a torque cut: the gate dips for the window, so the manifold loses part of its
            // pressure and snaps back when the cut ends - the same two states the runtime steps, so the
            // modelled 0-100 carries the same boost loss the driver feels.
            shaft = stepTurboShaft(shaft, crank, true, cutting, dt);
            boost = stepManifold(boost, shaft, true, cutting, dt);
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
        return String.format("idle=%.0f redline=%.0f shiftUp=%.0f launch=%.0f gears=%d final=%.2f rev=%.2f R=%.2f%s"
                        + " -> top=%.1fkm/h reverse=%.1fkm/h",
                this.engine.idleRpm(), this.engine.redline(), this.shiftUpRpm, this.launchRpm,
                this.gearbox.gearCount(),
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
