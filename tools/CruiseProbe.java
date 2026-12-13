import com.cmhh.haloomnimotive.pack.model.EngineCurve;
import com.cmhh.haloomnimotive.pack.model.Gearbox;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.TorqueNode;

import java.util.ArrayList;
import java.util.List;

// Replays the Shift THROTTLE HOLD (VehicleWheelEntity.updateCruiseAssist) at 20 Hz against the real
// Powertrain, and shows the property that defines it: the pedal is captured once and then does not move,
// so a slope changes the speed instead of being corrected.
//
// The law (docs/new-physics.md §12):
//
//     pedal* = (drag + grade) / (thrust + drag)      // solved ONCE, at the moment the hold engages
//     pedal -> pedal*  at SLEW_UP / SLEW_DOWN        // the foot moving there, then it stays
//     dv/dt  = thrust*pedal - drag*(1 - pedal) - grade
//
// which is the drive branch of updateLongitudinal with the pedal held at a constant value.
public class CruiseProbe {

    static final double G = 9.81;
    static final double DT = 1.0 / 20.0;

    static final double NATURAL_DECEL = 2.5; // NATURAL_DECEL
    static final double REF_MASS = 3000.0;   // REF_MASS
    static final double RR_COEFF = 0.02;     // GradePhysics.RR_COEFF
    static final double SLIP = 0.75;         // SLIP_GRIP_FRACTION

    // m12 + carengine_v8 + trans_8sp + 4x wheel_offroad
    static final double MASS = 2345 + 200 + 115 + 4 * 30.0;
    static final double WHEEL_R = 0.35;
    static final double MU = 0.8;

    static Powertrain v8() {
        List<TorqueNode> n = new ArrayList<>();
        n.add(new TorqueNode(1000, 351));
        n.add(new TorqueNode(4000, 420));
        n.add(new TorqueNode(4944, 386));
        List<Double> g = new ArrayList<>(List.of(3.80, 3.10, 2.40, 1.85, 1.55, 1.28, 1.05, 0.82));
        return new Powertrain(new EngineCurve(800, 4944, n), new Gearbox(g, 6.41, -4.80, 10), WHEEL_R, null, 1.0);
    }

    static double drag() {
        return NATURAL_DECEL * Math.pow(REF_MASS / MASS, 1.5);
    }

    // GradePhysics.resistance: g*(tan + Crr/cos), Crr = RR_COEFF*mu*(REF_MASS/mass)
    static double grade(double deg) {
        double t = Math.toRadians(Math.max(-60, Math.min(60, deg)));
        double crr = RR_COEFF * MU * (REF_MASS / MASS);
        return G * (Math.tan(t) + crr / Math.cos(t));
    }

    record Tick(double t, double kmh, double pedal, double pedalTarget, int gear, boolean spin) {
    }

    record Run(List<Tick> ticks, double pedalTarget, double finalKmh, double spinSeconds) {
    }

    // `engageSlope` is the slope under the wheels when the hold starts (it is what the pedal is solved
    // for); `laterSlope` takes over at `switchAt` seconds - the pedal does NOT follow it.
    static Run run(Powertrain p, double startSpeed, double engageSlope, double laterSlope, double switchAt,
            double seconds) {
        double lim = MU * G;
        double v = startSpeed;
        double pedal = 0.0;
        int gear = Math.max(1, p.gearFor(v));
        int shiftTimer = 0;
        int cooldown = 20;
        int downHold = 0;
        boolean captured = false;
        double pedalTarget = 0.0;
        double spinSeconds = 0.0;
        List<Tick> ticks = new ArrayList<>();
        for (double t = 0.0; t < seconds; t += DT) {
            double slope = t < switchAt ? engageSlope : laterSlope;
            double gr = grade(slope);
            double d = drag();
            int next = p.gearFor(v);
            if (next == gear) {
                downHold = 0;
            } else if (cooldown > 0) {
                cooldown--;
            } else {
                boolean downshift = next < gear;
                if (downshift && pedal > 0.0 && ++downHold < 20) {
                    // hold the lower gear: updateGear's 1 s on-throttle downshift hold
                } else {
                    gear = next;
                    shiftTimer = p.gearbox().shiftTimeTicks();
                    cooldown = 20;
                    downHold = 0;
                }
            }
            boolean cutting = shiftTimer > 0;
            double cut = cutting ? Powertrain.SHIFT_TORQUE_SCALE : 1.0;
            if (cutting) {
                shiftTimer--;
            }
            double thrustFull = p.driveAccelLaunching(v, gear, MASS, 0.0);
            if (!captured) {
                // holdPedal(): solved ONCE, with the slope under the wheels at this moment.
                pedalTarget = thrustFull > 0.0 ? clamp((d + gr) / (thrustFull + d), 0.0, 1.0) : 0.0;
                captured = true;
            }
            // The entity SNAPS the captured pedal (no easing): nothing corrects afterwards, so an ease would
            // cost speed that is never taken back.
            pedal = pedalTarget;
            double thrust = thrustFull * cut;
            double delivered = thrust * pedal;
            boolean spin = false;
            double ceiling = lim * Math.cos(Math.toRadians(slope));
            if (delivered + Math.max(0.0, gr) > ceiling && pedal > 0.0) {
                spin = true;
                delivered = Math.min(delivered, ceiling * SLIP);
                spinSeconds += DT;
            }
            v = Math.max(0.0, v + (delivered - d * (1.0 - pedal) - gr) * DT);
            ticks.add(new Tick(t, v * 3.6, pedal, pedalTarget, gear, spin));
        }
        return new Run(ticks, pedalTarget, v * 3.6, spinSeconds);
    }

    static double clamp(double x, double lo, double hi) {
        return Math.max(lo, Math.min(hi, x));
    }

    public static void main(String[] args) {
        Powertrain p = v8();
        System.out.printf("data: m12 + carengine_v8 + trans_8sp + wheel_offroad, mass %.0f kg, "
                + "drag %.2f m/s2, flat grade %.2f m/s2%n", MASS, drag(), grade(0));
        System.out.println("law: pedal* = (drag + grade) / (thrust + drag), solved ONCE at engage, then frozen");
        System.out.println();

        section1(p);
        section2(p);
        section3(p);
    }

    static void section1(Powertrain p) {
        System.out.println("================================================================================");
        System.out.println("1. ENGAGE AT 45 km/h ON THE FLAT: the pedal is captured and stays there");
        System.out.println("================================================================================");
        Run r = run(p, 12.5, 0.0, 0.0, 1.0e9, 6.0);
        System.out.printf("%6s %8s %8s %8s %5s %s%n", "t", "km/h", "pedal", "target", "gear", "wheelspin");
        for (Tick tick : r.ticks()) {
            int i = (int) Math.round(tick.t() * 20);
            if (i % 10 == 0) {
                System.out.printf("%5.2fs %8.2f %8.3f %8.3f %5d %s%n", tick.t(), tick.kmh(), tick.pedal(),
                        tick.pedalTarget(), tick.gear(), tick.spin() ? "SPIN" : "");
            }
        }
        System.out.printf("  captured pedal = %.3f, speed after 6 s = %.2f km/h%n%n",
                r.pedalTarget(), r.finalKmh());
    }

    static void section2(Powertrain p) {
        System.out.println("================================================================================");
        System.out.println("2. THE POINT: engage on the FLAT (pedal captured for the flat), then the slope changes");
        System.out.println("   at t = 1 s. The pedal does NOT move, so the speed drifts and is NOT corrected.");
        System.out.println("================================================================================");
        System.out.printf("%10s %14s %14s %12s %10s%n",
                "slope", "held speed", "after 15 s", "change", "pedal");
        for (double deg : new double[] {-15, -10, -5, 0, 5, 10, 15}) {
            Run r = run(p, 12.5, 0.0, deg, 1.0, 16.0);
            double held = 45.0;
            System.out.printf("%9.1f° %13.2f %13.2f %+11.2f %10.3f%n",
                    deg, held, r.finalKmh(), r.finalKmh() - held, r.pedalTarget());
        }
        System.out.println("  (the pedal column is the captured value, identical in every row - it never follows the hill)");
        System.out.println();
    }

    static void section3(Powertrain p) {
        System.out.println("================================================================================");
        System.out.println("3. THE OTHER WAY ROUND: engage ON the slope (pedal captured FOR that slope), then it");
        System.out.println("   flattens at t = 1 s. The pedal still does not move, so the vehicle runs away.");
        System.out.println("================================================================================");
        System.out.printf("%10s %14s %14s %12s %10s%n",
                "slope", "held speed", "after 15 s", "change", "pedal");
        for (double deg : new double[] {-10, -5, 5, 10}) {
            Run r = run(p, 12.5, deg, 0.0, 1.0, 16.0);
            System.out.printf("%9.1f° %13.2f %13.2f %+11.2f %10.3f%n",
                    deg, 45.0, r.finalKmh(), r.finalKmh() - 45.0, r.pedalTarget());
        }
        System.out.println("  (a captured-on-a-slope pedal is the slope's own pedal: on the flat it is now too much)");
    }
}
