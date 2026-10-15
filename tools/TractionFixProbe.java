import com.cmhh.haloomnimotive.pack.model.EngineCurve;
import com.cmhh.haloomnimotive.pack.model.Gearbox;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.TorqueNode;

import java.util.ArrayList;
import java.util.List;

// Verifies the CORRECTED traction rule: friction must carry the thrust AND hold the vehicle on the slope.
//
// Replicates VehicleWheelEntity.applyTractionLimit(driveAccel, gradeAccel) + tractionLimitAccel().
public class TractionFixProbe {

    static final double G = 9.81;
    static final double SCALE = 1.15;      // LONGITUDINAL_GRIP_SCALE
    static final double SLIP = 0.75;       // SLIP_GRIP_FRACTION
    static final double WHEEL_R = 0.35;
    static final double MASS = 2345 + 340; // m12 + V8
    static final double PEDAL = 1.0;      // throttle level: 1 = full

    static Powertrain v8() {
        List<TorqueNode> n = new ArrayList<>();
        n.add(new TorqueNode(1000, 351));
        n.add(new TorqueNode(4000, 420));
        n.add(new TorqueNode(6500, 330));
        List<Double> g = new ArrayList<>(List.of(3.9, 2.88, 2.12, 1.56, 1.15, 0.85));
        return new Powertrain(new EngineCurve(800, 7000, n), new Gearbox(g, 5.88, -5.39, 10), WHEEL_R, null, 1.0);
    }

    static double limit(double gradeDeg, double mu) {
        double d = Math.max(-60, Math.min(60, gradeDeg));
        return mu * G * SCALE * Math.cos(Math.toRadians(d));
    }

    // returns {delivered, spinning 0/1}
    static double[] apply(double drive, double grade, double mu) {
        double lim = limit(grade, mu);
        if (drive <= 0.0) {
            return new double[] {drive, 0};
        }
        if (lim <= 0.0) {
            return new double[] {0, 1};
        }
        double demanded = drive * PEDAL + Math.max(0.0, grade);
        if (demanded <= lim) {
            return new double[] {drive, 0};
        }
        return new double[] {Math.min(drive, lim * SLIP), 1};
    }

    public static void main(String[] a) {
        Powertrain p = v8();

        System.out.println("================================================================================");
        System.out.println("1. THE BUG: a car STUCK on a slope used to report \"not slipping\"");
        System.out.println("   (offroad mu 0.8, 1st gear, creeping at walking pace)");
        System.out.println("================================================================================");
        System.out.printf("%8s %12s %12s %14s %14s %16s%n",
                "grade", "driveAccel", "gradeAccel", "limit", "needed", "verdict");
        for (double grade : new double[] {0, 10, 20, 30, 35, 38.7, 45}) {
            double v = 1.4; // ~5 km/h
            double drive = p.driveAccel(v, 1, MASS, 0.0);
            double gr = G * Math.tan(Math.toRadians(grade));
            double lim = limit(grade, 0.8);
            double need = drive + gr;
            double[] r = apply(drive, gr, 0.8);
            System.out.printf("%7.1f° %12.2f %12.2f %14.2f %14.2f %16s%n",
                    grade, drive, gr, lim, need, r[1] > 0 ? "SPINNING" : "gripping");
        }
        System.out.println("  before the fix the comparison ignored gradeAccel, so the 30-45 deg rows");
        System.out.println("  where driveAccel alone is under the limit wrongly read \"gripping\".");

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("2. FLAT GROUND MUST STILL GRIP (a launch may not spin)");
        System.out.println("================================================================================");
        System.out.printf("%-16s %6s %12s %12s %14s%n", "tire", "mu", "driveAccel", "limit", "verdict");
        for (var t : new Object[][] {{"wheel_drift", 0.4}, {"wheel_offroad", 0.8}, {"wheel_street", 1.0},
                {"wheel_sport", 1.5}, {"wheel_race", 2.0}}) {
            double mu = (Double) t[1];
            double drive = p.driveAccel(0.5, 1, MASS, 0.0);
            double gr = G * 0.02; // flat: only rolling resistance
            double[] r = apply(drive, gr, mu);
            System.out.printf("%-16s %6.2f %12.2f %12.2f %14s%n", t[0], mu, drive, limit(0, mu),
                    r[1] > 0 ? "SPINS <-- wrong" : "grips (ok)");
        }

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("3. WHERE SPIN NOW BEGINS, per tyre (1st gear, 1.4 m/s)");
        System.out.println("================================================================================");
        System.out.printf("%-16s %6s %20s%n", "tire", "mu", "spins above");
        for (var t : new Object[][] {{"wheel_drift", 0.4}, {"wheel_offroad", 0.8}, {"wheel_street", 1.0},
                {"wheel_sport", 1.5}, {"wheel_race", 2.0}}) {
            double mu = (Double) t[1];
            double cross = -1;
            for (double grade = 0; grade <= 60; grade += 0.1) {
                double drive = p.driveAccel(1.4, 1, MASS, 0.0);
                double gr = G * Math.tan(Math.toRadians(grade));
                if (apply(drive, gr, mu)[1] > 0) {
                    cross = grade;
                    break;
                }
            }
            System.out.printf("%-16s %6.2f %19s%n", t[0], mu,
                    cross < 0 ? "never" : String.format("%.1f deg", cross));
        }

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("4. ON A HILL THE VEHICLE EITHER MOVES OR SPINS (offroad)");
        System.out.println("================================================================================");
        System.out.printf("%8s %14s %14s %12s %s%n", "grade", "delivered", "gradeAccel", "net", "outcome");
        for (double grade : new double[] {10, 20, 25, 30, 35, 40}) {
            double drive = p.driveAccel(1.4, 1, MASS, 0.0);
            double gr = G * Math.tan(Math.toRadians(grade));
            double[] r = apply(drive, gr, 0.8);
            double net = r[0] - gr;
            System.out.printf("%7.1f° %14.2f %14.2f %12s  %s%n", grade, r[0], gr, String.format("%+.2f", net),
                    r[1] > 0 ? (net > 0 ? "spinning, creeping up" : "SPINNING, STUCK (smoke)") : "gripping");
        }
    }
}
