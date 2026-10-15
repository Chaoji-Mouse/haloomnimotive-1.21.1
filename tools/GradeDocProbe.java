import com.cmhh.haloomnimotive.pack.model.GradePhysics;

// Numbers for docs/grade.md, computed with the REAL GradePhysics class.
public class GradeDocProbe {

    static final double G = 9.81;

    record Tire(String name, double mu) {
    }

    static final Tire[] TIRES = {
            new Tire("wheel_drift", 0.4),
            new Tire("wheel_offroad", 0.8),
            new Tire("wheel_street", 1.0),
            new Tire("wheel_sport", 1.5),
            new Tire("wheel_race", 2.0),
    };

    public static void main(String[] a) {
        double m12 = 2345.0;      // chassis base mass
        double withV8 = 2345.0 + 340.0; // + carengine_v8 mass, for a representative figure

        System.out.println("================================================================================");
        System.out.println("1. ROLLING RESISTANCE Crr = RR_COEFF * mu * (REF_MASS / mass)");
        System.out.println("================================================================================");
        System.out.printf("%-16s %6s %14s%n", "tire", "mu", "Crr");
        for (Tire t : TIRES) {
            // recover Crr from the model: at a tiny angle the rolling term dominates, so probe it directly
            // by evaluating resistance' rolling part through the public API at a small angle is awkward;
            // recompute the documented formula instead.
            double crr = GradePhysics.RR_COEFF * t.mu() * Math.max(0.1, GradePhysics.REF_MASS / m12);
            System.out.printf("%-16s %6.2f %14.5f%n", t.name(), t.mu(), crr);
        }
        System.out.printf("  (at the reference mass %.0f kg Crr is exactly RR_COEFF*mu = 0.02*mu)%n",
                GradePhysics.REF_MASS);
        System.out.println();

        System.out.println("================================================================================");
        System.out.println("2. FLAT GROUND: the cos term alone is the coasting drag");
        System.out.println("================================================================================");
        System.out.printf("%-16s %18s %20s%n", "tire", "resistance (m/s^2)", "as a fraction of g");
        for (Tire t : TIRES) {
            double r = GradePhysics.resistance(0.0, t.mu(), m12);
            System.out.printf("%-16s %18.4f %20.5f%n", t.name(), r, r / G);
        }
        System.out.println("  (theta = 0 leaves only G*Crr, i.e. the same coefficient is the rolling drag)");
        System.out.println();

        System.out.println("================================================================================");
        System.out.println("3. RESISTANCE vs GRADE, m/s^2  (m12 + V8 = " + (int) withV8 + " kg)");
        System.out.println("================================================================================");
        System.out.printf("%-16s", "grade ->");
        double[] grades = {5, 10, 15, 20, 30, 40};
        for (double gr : grades) {
            System.out.printf("%9.0f°", gr);
        }
        System.out.println();
        for (Tire t : TIRES) {
            System.out.printf("%-16s", t.name());
            for (double gr : grades) {
                System.out.printf("%9.2f", GradePhysics.resistance(gr, t.mu(), withV8));
            }
            System.out.println();
        }
        System.out.println("  uphill POSITIVE (costs speed); downhill the same magnitude is NEGATIVE (adds speed)");
        System.out.println();

        System.out.println("================================================================================");
        System.out.println("4. THE TRACTION LIMIT: tan(theta) <= mu  (what each tire can hold)");
        System.out.println("================================================================================");
        System.out.printf("%-16s %6s %22s%n", "tire", "mu", "steepest holdable grade");
        for (Tire t : TIRES) {
            System.out.printf("%-16s %6.2f %20.1f°%n", t.name(), t.mu(),
                    GradePhysics.climbableGradeDeg(t.mu()));
        }
        System.out.println();

        System.out.println("================================================================================");
        System.out.println("5. MASS SENSITIVITY: only the ROLLING term carries mass");
        System.out.println("================================================================================");
        System.out.println("  on a 15 degree climb, offroad tire:");
        System.out.printf("%12s %16s %16s %16s%n", "mass kg", "total", "gravity part", "rolling part");
        for (double m : new double[] {1000, 2000, 3000, 6000, 12000}) {
            double total = GradePhysics.resistance(15.0, 0.8, m);
            double grav = G * Math.tan(Math.toRadians(15.0));
            System.out.printf("%12.0f %16.3f %16.3f %16.3f%n", m, total, grav, total - grav);
        }
        System.out.println("  the gravity part is a CONSTANT 2.629 m/s^2 at any mass - which is the");
        System.out.println("  classic result that a heavy and a light vehicle lose the same speed to a hill.");
        System.out.println();

        System.out.println("================================================================================");
        System.out.println("6. WHAT MAINTAINS WHICH SPEED ON A 10 DEGREE CLIMB (offroad, m12+V8)");
        System.out.println("================================================================================");
        // Which constant drive acceleration balances the grade resistance?
        double res10 = GradePhysics.resistance(10.0, 0.8, withV8);
        double res20 = GradePhysics.resistance(20.0, 0.8, withV8);
        System.out.printf("  a 10 degree climb resists %.2f m/s^2; holding speed needs that much thrust%n", res10);
        System.out.printf("  a 20 degree climb resists %.2f m/s^2%n", res20);
        System.out.printf("  a 38 degree climb resists %.2f m/s^2 (near the offroad tire's 38.7 degree limit)%n",
                GradePhysics.resistance(38.0, 0.8, withV8));
        System.out.println("  compare the V8's 1st-gear launch thrust: 0.76 g = "
                + String.format("%.2f", 0.76 * G) + " m/s^2");
        System.out.println("  -> a 10 degree climb costs about a third of the launch thrust, a 20 degree one");
        System.out.println("     about two thirds. Both are climbable; what changes is the speed reached.");
        System.out.println();

        System.out.println("================================================================================");
        System.out.println("7. THE CLAMP AT MAX_GRADE_DEG = " + (int) GradePhysics.MAX_GRADE_DEG);
        System.out.println("================================================================================");
        System.out.println("  a raycast artefact reporting 80 degrees would give tan(80) = "
                + String.format("%.2f", Math.tan(Math.toRadians(80.0))) + " * g = "
                + String.format("%.1f", G * Math.tan(Math.toRadians(80.0))) + " m/s^2,");
        System.out.println("  which would stop the vehicle dead for a tick. Clamped to "
                + (int) GradePhysics.MAX_GRADE_DEG + " degrees it is "
                + String.format("%.2f", G * Math.tan(Math.toRadians(GradePhysics.MAX_GRADE_DEG)))
                + " m/s^2 - still past anything climbable, so the clamp cannot change gameplay.");
    }
}
