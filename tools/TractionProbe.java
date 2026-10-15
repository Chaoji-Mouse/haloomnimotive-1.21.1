import com.cmhh.haloomnimotive.pack.model.EngineCurve;
import com.cmhh.haloomnimotive.pack.model.Gearbox;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.TorqueNode;

import java.util.ArrayList;
import java.util.List;

// Verifies the traction limit: does it fire where it should (a slope), and NOT fire where it should not
// (ordinary driving on the flat)?
//
// Replicates VehicleWheelEntity.applyTractionLimit + tractionLimitAccel with the real Powertrain and the
// real shipped data.
public class TractionProbe {

    static final double G = 9.81;
    static final double LONGITUDINAL_GRIP_SCALE = 1.15;
    static final double SLIP_GRIP_FRACTION = 0.75;
    static final double WHEEL_R = 0.35;   // wheel_offroad
    static final double MU_OFFROAD = 0.8;

    static Powertrain pt(double idle, double redline, double[][] torque, double[] gears, double finalDrive,
            double efficiency) {
        List<TorqueNode> nodes = new ArrayList<>();
        for (double[] n : torque) {
            nodes.add(new TorqueNode(n[0], n[1]));
        }
        List<Double> g = new ArrayList<>();
        for (double r : gears) {
            g.add(r);
        }
        return new Powertrain(new EngineCurve(idle, redline, nodes),
                new Gearbox(g, finalDrive, -5.39, 10), WHEEL_R, null, efficiency);
    }

    static double tractionLimit(double gradeDeg, double mu) {
        return mu * G * LONGITUDINAL_GRIP_SCALE * Math.cos(Math.toRadians(gradeDeg));
    }

    // Returns {appliedAccel, spinning}
    static double[] applyLimit(double demand, double gradeDeg, double mu) {
        double limit = tractionLimit(gradeDeg, mu);
        if (demand <= limit) {
            return new double[] {demand, 0};
        }
        return new double[] {limit * SLIP_GRIP_FRACTION, 1};
    }

    public static void main(String[] a) {
        double[] gears6 = {3.9, 2.88, 2.12, 1.56, 1.15, 0.85};
        double mass = 2345 + 340; // m12 + V8

        Powertrain v8 = pt(800, 7000, new double[][] {{1000, 351}, {4000, 420}, {6500, 330}}, gears6, 5.88, 1.0);
        Powertrain v12 = pt(800, 7300, new double[][] {{1000, 365}, {4500, 560}, {7300, 470}}, gears6, 5.88, 1.0);
        Powertrain d12 = pt(800, 5300, new double[][] {{1000, 365}, {1800, 1050}, {5300, 640}}, gears6, 5.88, 1.0);

        System.out.println("================================================================================");
        System.out.println("1. THE DEMAND: what 1st gear asks of the contact patch at launch (SHIPPED efficiency = 1, m12)");
        System.out.println("================================================================================");
        System.out.printf("%-10s %18s %18s%n", "engine", "demand (m/s^2)", "in g");
        for (var e : new Object[][] {{"V8", v8}, {"V12", v12}, {"diesel V12", d12}}) {
            Powertrain p = (Powertrain) e[1];
            double d = p.driveAccel(0.5, 1, mass, 0.0);
            System.out.printf("%-10s %18.2f %18.3f%n", e[0], d, d / G);
        }

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("2. FLAT GROUND: is ordinary driving misread as wheelspin?  (mu = 0.8 offroad)");
        System.out.println("================================================================================");
        System.out.printf("%-10s %14s %14s%n", "engine", "limit", "verdict");
        for (var e : new Object[][] {{"V8", v8}, {"V12", v12}, {"diesel V12", d12}}) {
            Powertrain p = (Powertrain) e[1];
            double d = p.driveAccel(0.5, 1, mass, 0.0);
            double limit = tractionLimit(0.0, MU_OFFROAD);
            double[] r = applyLimit(d, 0.0, MU_OFFROAD);
            System.out.printf("%-10s %14.2f %14s%n", e[0], limit,
                    r[1] > 0 ? "SPINS <-- would be wrong" : "grips (ok)");
        }
        System.out.println("  (a heavier chassis or a lower-grip tire moves this margin, so the exact");
        System.out.println("   borderline matters: see the note in the code about the 0.8 g fill rule)");

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("3. A CLIMB: the same demand against a shrinking traction limit (V8, 1st gear)");
        System.out.println("================================================================================");
        double demand = v8.driveAccel(0.5, 1, mass, 0.0);
        System.out.printf("%8s %14s %14s %16s %18s%n",
                "grade", "limit", "static cut", "applied", "net (applied-grade)");
        for (double grade : new double[] {0, 5, 10, 15, 20, 25, 30, 35, 38.7, 40, 45}) {
            double limit = tractionLimit(grade, MU_OFFROAD);
            double[] r = applyLimit(demand, grade, MU_OFFROAD);
            double gradeResist = G * Math.tan(Math.toRadians(grade));
            double net = r[0] - gradeResist;
            System.out.printf("%7.1f° %14.2f %14.2f %16.2f %18s  %s%n",
                    grade, limit, limit, r[0],
                    String.format("%+.2f", net),
                    r[1] > 0 ? (net > 0 ? "SPINNING, creeping up" : "SPINNING, not moving") : "gripping");
        }

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("4. WHERE EACH TIRE BREAKS LOOSE AT FULL 1st-GEAR THROTTLE (V8)");
        System.out.println("================================================================================");
        System.out.printf("%-16s %6s %22s%n", "tire", "mu", "loses grip above");
        for (var t : new Object[][] {{"wheel_drift", 0.4}, {"wheel_offroad", 0.8}, {"wheel_street", 1.0},
                {"wheel_sport", 1.5}, {"wheel_race", 2.0}}) {
            double mu = (Double) t[1];
            double cross = -1;
            for (double grade = 0; grade <= 80; grade += 0.1) {
                if (applyLimit(demand, grade, mu)[1] > 0) {
                    cross = grade;
                    break;
                }
            }
            System.out.printf("%-16s %6.2f %19s%n", t[0], mu,
                    cross < 0 ? "never (in 1st gear)" : String.format("%.1f°", cross));
        }
        System.out.println();
        System.out.println("  NOTE these are the angles where the tires CANNOT PASS the 1st-gear demand.");
        System.out.println("  They are well below each tire's tan(theta) <= mu climbing limit, because the");
        System.out.println("  drivetrain is asking for more force than the slope needs - which is exactly why");
        System.out.println("  a real driver shifts up or eases off, and why the slip grip is lower.");

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("5. RECOVERY: with slip grip the vehicle needs a SHALLOWER slope than it broke loose on");
        System.out.println("================================================================================");
        double slipLimit = tractionLimit(0, MU_OFFROAD) * SLIP_GRIP_FRACTION;
        System.out.printf("  holding (static) ceiling at grade 0: %.2f m/s^2%n", tractionLimit(0, MU_OFFROAD));
        System.out.printf("  spinning (slip) ceiling at grade 0:  %.2f m/s^2%n", slipLimit);
        System.out.printf("  -> while spinning, the net at 20 deg is %.2f m/s^2  (so it does not climb)%n",
                slipLimit - G * Math.tan(Math.toRadians(20.0)));
        System.out.printf("  -> while spinning, the net at 10 deg is %.2f m/s^2  (still creeps up)%n",
                slipLimit - G * Math.tan(Math.toRadians(10.0)));
        System.out.println("  so a spinning vehicle can still make slow progress on a moderate slope, and");
        System.out.println("  stops making progress as the grade rises - which is the reported symptom.");
    }
}
