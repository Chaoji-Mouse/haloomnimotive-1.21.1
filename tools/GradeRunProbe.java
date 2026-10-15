import com.cmhh.haloomnimotive.pack.model.GradePhysics;

// End-to-end probe of the uphill behaviour: repeats the entity's own integration for a few
// scenarios and prints the speed curve, so "climbs / creeps / stalls / accelerates downhill" is
// observable rather than asserted.
//
// Replicates VehicleWheelEntity:
//   DT = 0.05 (20 tps)
//   massScaled(a) = a * (REF_MASS/mass)^1.5
//   forward advance per tick, then applyGrade(forward, gradeAccel) with the sign-flip hold,
//   then speed = |forward| capped at maxSpeed.
public class GradeRunProbe {

    static final double DT = 0.05;
    static final double REF_MASS = 3000.0;
    static final double MAX_SPEED = 27.78;   // 100 km/h
    static final double THROTTLE = 2.5;      // m/s^2 at REF_MASS (the tuning constant)
    static final double NATURAL_DECEL = 2.5; // m/s^2 at REF_MASS (coasting)
    static final double BRAKE = 11.0;        // m/s^2 at REF_MASS

    static double massScaled(double base, double mass) {
        return base * Math.pow(REF_MASS / mass, 1.5);
    }

    static double applyGrade(double forward, double gradeAccel) {
        if (gradeAccel == 0.0 || forward == 0.0) {
            return forward;
        }
        double applied = forward - gradeAccel * DT;
        if (forward > 0.0 ? applied < 0.0 : applied > 0.0) {
            return 0.0;
        }
        return applied;
    }

    // mode: 0 = throttle, 1 = coast, 2 = brake
    static double run(double gradeDeg, double mu, double mass, int mode, int ticks, boolean trace) {
        double gradeAccel = GradePhysics.resistance(gradeDeg, mu, mass);
        double forward = 0.0;
        if (trace) {
            System.out.printf("  t=0.0s speed=0.00 m/s   (grade %.1f deg, gradeAccel %.3f m/s^2)%n",
                    gradeDeg, gradeAccel);
        }
        for (int t = 1; t <= ticks; t++) {
            if (mode == 0) {
                forward += massScaled(THROTTLE, mass) * DT;
            } else if (mode == 1) {
                forward -= massScaled(NATURAL_DECEL, mass) * DT;
                if (forward < 0.0) {
                    forward = 0.0;
                }
            } else {
                forward -= massScaled(BRAKE, mass) * DT;
                if (forward < 0.0) {
                    forward = 0.0;
                }
            }
            forward = applyGrade(forward, gradeAccel);
            if (forward > MAX_SPEED) {
                forward = MAX_SPEED;
            }
            if (trace && t % 20 == 0) {
                System.out.printf("  t=%.1fs speed=%.3f m/s (%.1f km/h)%n",
                        t * DT, forward, forward * 3.6);
            }
        }
        return forward;
    }

    public static void main(String[] a) {
        System.out.println("========================================================================");
        System.out.println("CLIMBING FROM A STANDSTILL, FULL THROTTLE (3t, offroad mu 0.8, 20s)");
        System.out.println("========================================================================");
        System.out.printf("%8s %14s %14s %14s%n", "grade", "in 2 s", "in 5 s", "in 20 s");
        for (double deg : new double[] {0, 5, 10, 12, 13, 15, 20, 30}) {
            double v2 = run(deg, 0.8, 3000, 0, 40, false);
            double v5 = run(deg, 0.8, 3000, 0, 100, false);
            double v20 = run(deg, 0.8, 3000, 0, 400, false);
            System.out.printf("%7.1f° %11.2f m/s %11.2f m/s %11.2f m/s%n", deg, v2, v5, v20);
        }

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("TRACE: creep near the stall point, and the stall itself");
        System.out.println("========================================================================");
        for (double deg : new double[] {12.5, 13.033, 14.0}) {
            System.out.printf("grade %.3f deg:%n", deg);
            run(deg, 0.8, 3000, 0, 400, true);
            System.out.println();
        }

        System.out.println("========================================================================");
        System.out.println("MASS: same 10 deg hill, throttle, 20 s");
        System.out.println("========================================================================");
        System.out.printf("%10s %12s %12s %16s%n", "mass", "throttle", "v(20s)", "verdict");
        for (double m : new double[] {1500, 3000, 6000, 12000}) {
            double drive = massScaled(THROTTLE, m);
            double g = GradePhysics.resistance(10.0, 0.8, m);
            double v = run(10.0, 0.8, m, 0, 400, false);
            System.out.printf("%8.0f kg %10.3f %10.3f m/s %16s%n",
                    m, drive, v, drive > g ? "climbs" : "cannot hold");
        }

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("TIRE: 3t, throttle, 20 s, at grades that actually separate the tires");
        System.out.println("========================================================================");
        System.out.println("drive accel is 2.500 m/s^2 for EVERY tire - only the rolling part of the");
        System.out.println("resistance differs, and it is a few percent. What separates them is the");
        System.out.println("traction limit tan(theta) <= mu, so the interesting grade is just under the");
        System.out.println("weakest tire's limit.");
        System.out.println();
        System.out.printf("%8s %10s %10s %12s %14s %14s%n",
                "mu", "limit", "a_grade", "a_grade", "v(20s)@18deg", "v(20s)@22deg");
        for (double mu : new double[] {0.4, 0.8, 1.0, 1.5, 2.0}) {
            double limit = GradePhysics.climbableGradeDeg(mu);
            double g18 = GradePhysics.resistance(18.0, mu, 3000);
            double g22 = GradePhysics.resistance(22.0, mu, 3000);
            double v18 = run(18.0, mu, 3000, 0, 400, false);
            double v22 = run(22.0, mu, 3000, 0, 400, false);
            System.out.printf("%8.1f %9.1f° %10.3f %12.3f %14.3f %14.3f%n",
                    mu, limit, g18, g22, v18, v22);
        }
        System.out.println();
        System.out.println("  at 18 deg (tan = 0.325): every tire is inside its limit, and all of them");
        System.out.println("    stall anyway - the ENGINE (2.5 m/s^2) cannot beat gravity (3.2 m/s^2).");
        System.out.println("  at 22 deg (tan = 0.404): the mu = 0.4 drift tire is the only one past its");
        System.out.println("    limit, so it is the only one that cannot even hold on. But it stalls for");
        System.out.println("    the engine reason too, so the tire limit only shows up BELOW the");
        System.out.println("    engine's own stall grade - between 13 deg and 21.8 deg.");

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("DOWNHILL: coasting from 10 m/s (must ACCELERATE, not slow down)");
        System.out.println("========================================================================");
        System.out.printf("%8s %14s %14s%n", "grade", "a_grade", "v after 10 s");
        for (double deg : new double[] {10, 5, 0, -5, -10, -20}) {
            double g = GradePhysics.resistance(deg, 0.8, 3000);
            double forward = 10.0;
            for (int t = 0; t < 200; t++) {
                forward -= massScaled(NATURAL_DECEL, 3000) * DT;
                if (forward < 0.0) {
                    forward = 0.0;
                }
                forward = applyGrade(forward, g);
                if (forward > MAX_SPEED) {
                    forward = MAX_SPEED;
                }
            }
            System.out.printf("%7.1f° %11.3f m/s %11.3f m/s%n", deg, g, forward);
        }
        System.out.println("  (uphill it drains 10 m/s to 0; downhill it holds or gains)");
    }
}
