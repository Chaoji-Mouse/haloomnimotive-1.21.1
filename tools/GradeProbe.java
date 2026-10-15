import com.cmhh.haloomnimotive.pack.model.GradePhysics;

// Headless probe over the REAL GradePhysics implementation (no Minecraft dependency, so it
// compiles and runs standalone). Prints the numbers the docs quote.
public class GradeProbe {

    // The shipped pack's tire data (data/attachments/wheel/*.json).
    static final double MU_DRIFT = 0.4;
    static final double MU_OFFROAD = 0.8;
    static final double MU_STREET = 1.0;
    static final double MU_SPORT = 1.5;
    static final double MU_RACE = 2.0;
    static final double[] ALL_MU = {MU_DRIFT, MU_OFFROAD, MU_STREET, MU_SPORT, MU_RACE};

    // Vehicle mass: m12 chassis + offroad wheels (per the resolved-attribute path).
    static final double MASS_M12 = 3000.0;
    static final double MASS_HEAVY = 6000.0;
    static final double MASS_LIGHT = 1500.0;

    public static void main(String[] a) {
        System.out.println("========================================================================");
        System.out.println("GRADE RESISTANCE vs SLOPE (offroad tire, mu = " + MU_OFFROAD + ")");
        System.out.println("========================================================================");
        System.out.printf("%8s %10s %12s %12s %12s%n",
                "slope", "tan", "a_grade", "3t", "6t");
        for (double deg : new double[] {0, 2, 5, 10, 15, 20, 25, 30, 35, 38.66, 45, 60}) {
            double r3 = GradePhysics.resistance(deg, MU_OFFROAD, MASS_M12);
            double r6 = GradePhysics.resistance(deg, MU_OFFROAD, MASS_HEAVY);
            System.out.printf("%7.1f° %10.4f %12.3f %12.3f %12.3f%n",
                    deg, Math.tan(Math.toRadians(deg)), r3, r3, r6);
        }

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("MASS: gravity term is mass-independent, rolling term is not");
        System.out.println("========================================================================");
        System.out.printf("%8s %14s %14s %14s %12s%n",
                "slope", "1.5t", "3t", "6t", "6t - 1.5t");
        for (double deg : new double[] {5, 10, 20, 30}) {
            double l = GradePhysics.resistance(deg, MU_OFFROAD, MASS_LIGHT);
            double m = GradePhysics.resistance(deg, MU_OFFROAD, MASS_M12);
            double h = GradePhysics.resistance(deg, MU_OFFROAD, MASS_HEAVY);
            System.out.printf("%7.1f° %14.3f %14.3f %14.3f %12.3f%n", deg, l, m, h, h - l);
        }

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("TIRE: lower grip = less rolling resistance on a slope");
        System.out.println("========================================================================");
        System.out.printf("%8s %12s %12s %12s %16s%n",
                "slope", "mu 0.8", "mu 1.0", "mu 1.2", "climbable at mu");
        for (double deg : new double[] {5, 10, 20, 30}) {
            System.out.printf("%7.1f° %12.3f %12.3f %12.3f%n", deg,
                    GradePhysics.resistance(deg, 0.8, MASS_M12),
                    GradePhysics.resistance(deg, 1.0, MASS_M12),
                    GradePhysics.resistance(deg, 1.2, MASS_M12));
        }
        System.out.println();
        for (double mu : ALL_MU) {
            System.out.printf("  tire mu %.1f can hold up to %.2f° (tan = %.3f) - tan(theta) <= mu%n",
                    mu, GradePhysics.climbableGradeDeg(mu),
                    Math.tan(Math.toRadians(GradePhysics.climbableGradeDeg(mu))));
        }

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("SIGN: downhill must return a NEGATIVE value (gravity accelerates)");
        System.out.println("========================================================================");
        for (double deg : new double[] {10, 5, 0, -5, -10, -20}) {
            System.out.printf("  %+6.1f° -> %+8.3f m/s^2%n", deg,
                    GradePhysics.resistance(deg, MU_OFFROAD, MASS_M12));
        }

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("CAN THE ENGINE HOLD IT?  drive accel vs grade, 3t offroad");
        System.out.println("========================================================================");
        // massScaled(base) = base * (REF_MASS/mass)^1.5, per VehicleWheelEntity.
        double refMass = 3000.0;
        double mass = MASS_M12;
        double massFactor = Math.pow(refMass / mass, 1.5);
        // The doc quotes 2.5 m/s^2 throttle at the reference mass; that is the constant in play.
        double drive = 2.5 * massFactor;
        System.out.printf("  throttle accel at 3t: %.3f m/s^2 (mass factor %.3f)%n", drive, massFactor);
        System.out.printf("%8s %12s %12s %14s%n", "slope", "a_grade", "net accel", "verdict");
        double limit = GradePhysics.climbableGradeDeg(MU_OFFROAD);
        for (double deg : new double[] {0, 5, 10, 15, 20, 30, 40}) {
            double g = GradePhysics.resistance(deg, MU_OFFROAD, mass);
            double net = drive - g;
            String verdict = deg > limit ? "beyond tire limit"
                    : (net > 0 ? "climbs" : "stalls");
            System.out.printf("%7.1f° %12.3f %12.3f %14s%n", deg, g, net, verdict);
        }
        System.out.printf("  (offroad tire limit is %.1f°)%n", limit);

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("HEAVY VEHICLE ON THE SAME HILL");
        System.out.println("========================================================================");
        for (double m : new double[] {1500, 3000, 6000, 12000}) {
            double f = Math.pow(refMass / m, 1.5);
            double d = 2.5 * f;
            StringBuilder row = new StringBuilder(String.format("  %6.0f kg: throttle %.3f | ", m, d));
            for (double deg : new double[] {0, 5, 10, 20}) {
                double net = d - GradePhysics.resistance(deg, MU_OFFROAD, m);
                row.append(String.format("%2.0f°: %+6.2f  ", deg, net));
            }
            System.out.println(row);
        }
    }
}
