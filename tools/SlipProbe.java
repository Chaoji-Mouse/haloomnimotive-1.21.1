import com.cmhh.haloomnimotive.pack.model.EngineCurve;
import com.cmhh.haloomnimotive.pack.model.Gearbox;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.TorqueNode;

import java.util.ArrayList;
import java.util.List;

// Verifies the UNIFIED slip model: one ceiling, two sources of demand.
//
//   demand  = launch thrust (clutch-slip peak torque in 1st) + gravity's pull along the slope
//   ceiling = mu * g * cos(theta)            (mu = the tire's `maximum lateral g`, scale 1.0)
//   demand > ceiling  =>  the tires spin, and pass only ceiling * 0.75
//
// Sections:
//   1. LAUNCH: thrust at a standstill per engine/gearbox/tire, with the old idle-torque figure alongside
//   2. LAUNCH: what the spin costs - a 20 Hz replay of the tractive model (gears, shift cut, slip ceiling)
//   3. CLIMB:  the grade at which a creeping vehicle starts spinning, per tire (1.15 -> 1.0 shift)
//   4. 0-100:  what the clutch-slip launch is worth on the drivetrain alone (timeToSpeed, floor on/off)
//
// Data is the shipped default_vehicle pack (m12 chassis, `engine efficiency` 1).
public class SlipProbe {

    static final double G = 9.81;
    static final double CEILING_SCALE = 1.0;   // LONGITUDINAL_GRIP_SCALE (was 1.15)
    static final double OLD_SCALE = 1.15;
    static final double SLIP = 0.75;           // SLIP_GRIP_FRACTION
    static final double CHASSIS_MASS = 2345;   // m12
    static final double ETA = 1.0;             // m12 `engine efficiency`
    static final double DT = 1.0 / 20.0;

    // --- shipped engines: idle, redline, (rpm, N*m) nodes, mass ---
    record Eng(String id, double idle, double redline, double mass, double[][] curve) {
        EngineCurve engineCurve() {
            List<TorqueNode> n = new ArrayList<>();
            for (double[] c : this.curve) {
                n.add(new TorqueNode(c[0], c[1]));
            }
            return new EngineCurve(this.idle, this.redline, n);
        }
    }

    // --- shipped gearboxes ---
    record Trans(String id, double[] gears, double finalDrive, double reverseRatio, int shiftTime, double mass) {
        Gearbox box() {
            List<Double> g = new ArrayList<>();
            for (double v : this.gears) {
                g.add(v);
            }
            return new Gearbox(g, this.finalDrive, this.reverseRatio, this.shiftTime);
        }
    }

    record Tire(String id, double mu, double radius, double mass) {
    }

    static final List<Eng> ENGINES = List.of(
            new Eng("carengine_l4", 800, 4096, 130,
                    new double[][] {{1000, 170}, {3400, 210}, {4096, 196.9}}),
            new Eng("carengine_v6", 800, 4379, 175,
                    new double[][] {{1000, 230}, {3800, 290}, {4379, 273.1}}),
            new Eng("carengine_l6", 800, 4238, 200,
                    new double[][] {{1000, 291}, {4000, 330}, {4238, 321.7}}),
            new Eng("carengine_v8", 800, 4944, 200,
                    new double[][] {{1000, 351}, {4000, 420}, {4944, 386}}),
            new Eng("carengine_v12", 800, 5156, 300,
                    new double[][] {{1000, 365}, {4500, 560}, {5156, 538.9}}),
            new Eng("dieselengine_l4", 800, 3390, 190,
                    new double[][] {{1000, 330}, {2000, 430}, {3390, 335.7}}),
            new Eng("dieselengine_v6", 800, 3531, 250,
                    new double[][] {{1000, 340}, {2100, 520}, {3531, 416.4}}),
            new Eng("dieselengine_l6", 800, 3461, 290,
                    new double[][] {{1000, 345}, {1900, 620}, {3461, 489.9}}),
            new Eng("dieselengine_v8", 800, 3673, 350,
                    new double[][] {{1000, 350}, {2000, 780}, {3673, 628.4}}),
            new Eng("dieselengine_v12", 800, 3743, 480,
                    new double[][] {{1000, 365}, {1800, 1050}, {3743, 822.4}}),
            new Eng("electricmotor", 800, 8475, 500,
                    new double[][] {{1000, 690}, {5000, 900}, {8475, 639.4}}));

    static final List<Trans> TRANS = List.of(
            new Trans("trans_4sp", new double[] {3.40, 2.28, 1.55, 1.00}, 5.26, -4.00, 12, 70),
            new Trans("trans_6sp", new double[] {3.90, 2.88, 2.12, 1.56, 1.15, 0.85}, 5.88, -5.39, 10, 95),
            new Trans("trans_8sp", new double[] {3.80, 3.10, 2.40, 1.85, 1.55, 1.28, 1.05, 0.82},
                    6.41, -4.80, 10, 115),
            new Trans("trans_12sp", new double[] {3.50, 3.03, 2.63, 2.27, 1.97, 1.71, 1.48, 1.28, 1.11,
                    0.96, 0.83, 0.72}, 6.94, -4.56, 10, 150),
            new Trans("trans_ele", new double[] {1.96}, 6.94, -3.00, 8, 150));

    static final List<Tire> TIRES = List.of(
            new Tire("wheel_drift", 0.4, 0.34, 20),
            new Tire("wheel_offroad", 0.8, 0.35, 30),
            new Tire("wheel_street", 1.0, 0.34, 20),
            new Tire("wheel_sport", 1.5, 0.35, 25),
            new Tire("wheel_race", 2.0, 0.36, 20));

    static double mass(Eng e, Trans t, Tire w) {
        return CHASSIS_MASS + e.mass + t.mass + 4 * w.mass;
    }

    static double ceiling(double mu, double gradeDeg) {
        double d = Math.max(-60, Math.min(60, gradeDeg));
        return mu * G * CEILING_SCALE * Math.cos(Math.toRadians(d));
    }

    static Powertrain train(Eng e, Trans t, Tire w) {
        return new Powertrain(e.engineCurve(), t.box(), w.radius, null, ETA);
    }

    // The gearbox the engine ships with in the docs' calibration tables.
    static Trans canonical(Eng e) {
        return switch (e.id) {
            case "carengine_v12", "dieselengine_v12" -> TRANS.get(3);
            case "carengine_v8", "dieselengine_v8", "carengine_l6" -> TRANS.get(2);
            case "electricmotor" -> TRANS.get(4);
            default -> TRANS.get(1);
        };
    }

    public static void main(String[] args) {
        section1();
        section2();
        section3();
        section4();
    }

    // ---------------------------------------------------------------------------------------------
    static void section1() {
        System.out.println("================================================================================");
        System.out.println("1. LAUNCH THRUST vs THE TIRE'S OWN CEILING (1st gear, full throttle, standing still)");
        System.out.println("   old = idle-torque figure (rpm floored at idle)   new = clutch-slip peak torque");
        System.out.println("================================================================================");
        for (Tire w : TIRES) {
            System.out.printf("%n-- %s (mu %.1f, ceiling %.2f m/s2 = %.2f g)%n",
                    w.id, w.mu, ceiling(w.mu, 0), w.mu);
            System.out.printf("%-19s %-11s %7s %7s %7s %7s   %s%n",
                    "engine", "gearbox", "old", "new", "old g", "new g", "verdict");
            for (Eng e : ENGINES) {
                Trans t = canonical(e);
                Powertrain p = train(e, t, w);
                double m = mass(e, t, w);
                double before = p.driveAccel(0.0, 1, m, 0.0);
                double now = p.driveAccelLaunching(0.0, 1, m, 0.0);
                double lim = ceiling(w.mu, 0);
                System.out.printf("%-19s %-11s %7.2f %7.2f %7.2f %7.2f   %s%n",
                        e.id, t.id, before, now, before / G, now / G,
                        now <= lim ? "grips" : "SPINS");
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // A 20 Hz replay of the tractive model on the flat, full throttle from rest: gears from the
    // speed table, the shift torque cut, the slip ceiling and the clutch-slip launch floor.
    record Run(double seconds, double spinEndSpeed, double spinSeconds, boolean endsStillSpinning) {
    }

    static Run replay(Eng e, Trans t, Tire w, double target) {
        Powertrain p = train(e, t, w);
        double m = mass(e, t, w);
        double lim = ceiling(w.mu, 0);
        // Rolling drag is left out on purpose: it is 0.1-0.2 m/s^2, and subtracting it makes the speed
        // fall during a shift's torque cut, which lets this simplified gear selection hunt 2<->3 forever.
        // The real entity has a 1 s downshift hold and a per-direction cooldown that this does not.
        double v = 0.0, boost = 0.0, shaft = 0.0;
        int gear = 1;
        int shiftTimer = 0;
        boolean spin = false;
        double spinEnd = -1.0;
        double spinSeconds = 0.0;
        for (double time = 0.0; time < 120.0; time += DT) {
            int next = p.gearFor(v);
            if (next != gear) {
                gear = next;
                shiftTimer = p.gearbox().shiftTimeTicks();
            }
            boolean cutting = shiftTimer > 0;
            double cut = cutting ? Powertrain.SHIFT_TORQUE_SCALE : 1.0;
            if (cutting) {
                shiftTimer--;
            }
            double thrust = p.driveAccelLaunching(v, gear, m, boost) * cut;
            double delivered = thrust;
            // applyTractionLimit, flat ground: the demand is the thrust, the ceiling is mu * g.
            if (thrust > lim) {
                spin = true;
                delivered = Math.min(thrust, lim * SLIP);
            } else if (spin) {
                spin = false;
                spinEnd = v;
            }
            if (spin) {
                spinSeconds += DT;
            }
            v = v + delivered * DT;
            shaft = p.stepTurboShaft(shaft, p.rpmUnderLoad(v, gear, true), true, cutting, DT);
            boost = p.stepManifold(boost, shaft, true, cutting, DT);
            if (v >= target) {
                return new Run(time + DT, spinEnd, spinSeconds, spin);
            }
        }
        return new Run(-1.0, spinEnd, spinSeconds, spin);
    }

    static void section2() {
        System.out.println();
        System.out.println("================================================================================");
        System.out.println("2. WHAT THE SPIN COSTS (flat, full throttle, 0-100 km/h, shipped gearbox per engine)");
        System.out.println("   slip ends = speed the tires stop spinning at (still = spinning at 100 km/h)");
        System.out.println("================================================================================");
        for (Tire w : TIRES) {
            System.out.printf("%n-- %s (mu %.1f)%n", w.id, w.mu);
            System.out.printf("%-19s %10s %14s %14s%n",
                    "engine", "0-100 s", "slip ends", "time spinning");
            for (Eng e : ENGINES) {
                Run r = replay(e, canonical(e), w, 27.78);
                System.out.printf("%-19s %10s %14s %11.2f s%n", e.id,
                        r.seconds < 0 ? ">120" : String.format("%.2f", r.seconds),
                        r.endsStillSpinning ? "still" : String.format("%.2f m/s", r.spinEndSpeed),
                        r.spinSeconds);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    static void section3() {
        System.out.println();
        System.out.println("================================================================================");
        System.out.println("3. UPHILL: the grade at which a CREEPING vehicle starts spinning (1.4 m/s, 1st gear)");
        System.out.println("   same formula as the launch, with the slope's own pull added to the demand;");
        System.out.println("   0.0 deg = the tires already spin on the FLAT (launch spin, the slope is irrelevant)");
        System.out.println("================================================================================");
        System.out.printf("%-19s %-11s %8s %11s %10s %9s %9s%n",
                "engine", "gearbox", "thrust", "drift .4", "offroad .8", "street 1.0", "sport 1.5");
        for (Eng e : ENGINES) {
            Trans t = canonical(e);
            StringBuilder row = new StringBuilder();
            double thrust = 0;
            for (Tire w : TIRES) {
                Powertrain p = train(e, t, w);
                double m = mass(e, t, w);
                double drive = p.driveAccelLaunching(1.4, 1, m, 0.0);
                if (w.id.equals("wheel_offroad")) {
                    thrust = drive;
                }
                if (w.id.equals("wheel_race")) {
                    continue;
                }
                row.append(String.format(" %9s", firstSpinGrade(drive, w.mu, CEILING_SCALE)
                        .replace(" deg", "")));
            }
            System.out.printf("%-19s %-11s %8.2f%s%n", e.id, t.id, thrust, row);
        }
        System.out.println();
        System.out.println("  race tire 2.0 g:");
        for (Eng e : ENGINES) {
            Trans t = canonical(e);
            Powertrain p = train(e, t, TIRES.get(4));
            double m = mass(e, t, TIRES.get(4));
            double drive = p.driveAccelLaunching(1.4, 1, m, 0.0);
            System.out.printf("    %-19s %-11s %s%n", e.id, t.id,
                    firstSpinGrade(drive, TIRES.get(4).mu, CEILING_SCALE));
        }

        System.out.println();
        System.out.printf("  detail: carengine_v6 + trans_6sp + offroad (a case where the SLOPE decides)%n");
        System.out.printf("%-10s %10s %12s %12s %12s %12s %s%n",
                "grade", "driveAccel", "gradeAccel", "ceiling", "demand", "delivered", "outcome");
        Powertrain p = train(ENGINES.get(1), TRANS.get(1), TIRES.get(1));
        double m = mass(ENGINES.get(1), TRANS.get(1), TIRES.get(1));
        double drive = p.driveAccelLaunching(1.4, 1, m, 0.0);
        for (double grade : new double[] {0, 10, 20, 25, 30, 35, 40}) {
            double gr = G * Math.tan(Math.toRadians(grade)) + G * 0.02 * TIRES.get(1).mu * (3000.0 / m);
            double lim = ceiling(TIRES.get(1).mu, grade);
            boolean spin = drive + Math.max(0.0, gr) > lim;
            double delivered = spin ? Math.min(drive, lim * SLIP) : drive;
            double net = delivered - gr;
            System.out.printf("%9.1f° %10.2f %12.2f %12.2f %12.2f %12.2f %s%n",
                    grade, drive, gr, lim, drive + Math.max(0, gr), delivered,
                    spin ? (net > 0 ? "spinning, creeping up" : "SPINNING, STUCK") : "gripping");
        }
    }
    static String firstSpinGrade(double drive, double mu, double scale) {
        for (double grade = 0.0; grade <= 60.0; grade += 0.1) {
            double lim = mu * G * scale * Math.cos(Math.toRadians(grade));
            double gr = G * Math.tan(Math.toRadians(grade));
            if (drive + gr > lim) {
                return String.format("%.1f deg", grade);
            }
        }
        return "never";
    }

    // ---------------------------------------------------------------------------------------------
    static void section4() {
        System.out.println();
        System.out.println("================================================================================");
        System.out.println("4. WHAT THE CLUTCH-SLIP LAUNCH IS WORTH: 0-100 km/h, floor OFF vs ON");
        System.out.println("   (Powertrain.timeToSpeed semantics - drivetrain only, NO tire traction)");
        System.out.println("================================================================================");
        System.out.printf("%-19s %-11s %10s %10s %8s%n", "engine", "gearbox", "off", "on", "delta");
        for (Eng e : ENGINES) {
            for (Trans t : e.id.equals("electricmotor") ? List.of(TRANS.get(4)) : TRANS) {
                Powertrain p = train(e, t, TIRES.get(1));
                double m = mass(e, t, TIRES.get(1));
                double off = integrate(p, m, 27.78, false);
                double on = integrate(p, m, 27.78, true);
                if (off < 0 || on < 0) {
                    continue;
                }
                System.out.printf("%-19s %-11s %9.2f %10.2f %8s%n", e.id, t.id, off, on,
                        String.format("%+.2f", on - off));
            }
        }
    }

    // Copies Powertrain.timeToSpeed, with the launch floor switchable so the delta is visible.
    static double integrate(Powertrain p, double mass, double target, boolean launchFloor) {
        if (target > p.topSpeedMs()) {
            return -1.0;
        }
        double v = 0.0;
        double shaft = 0.0;
        double boost = 0.0;
        int gear = 1;
        int shiftTimer = 0;
        for (double t = 0.0; t < 120.0; t += DT) {
            int next = p.gearFor(v);
            if (next != gear) {
                gear = next;
                shiftTimer = p.gearbox().shiftTimeTicks();
            }
            boolean cutting = shiftTimer > 0;
            double cut = cutting ? Powertrain.SHIFT_TORQUE_SCALE : 1.0;
            if (cutting) {
                shiftTimer--;
            }
            double crank = launchFloor ? p.rpmUnderLoad(v, gear, true) : p.rpmAt(v, gear);
            double thrust = launchFloor
                    ? p.driveAccelLaunching(v, gear, mass, boost)
                    : p.driveAccel(v, gear, mass, boost);
            v = Math.min(p.topSpeedMs(), v + thrust * cut * DT);
            shaft = p.stepTurboShaft(shaft, crank, true, cutting, DT);
            boost = p.stepManifold(boost, shaft, true, cutting, DT);
            if (v >= target) {
                return t + DT;
            }
        }
        return -1.0;
    }
}
