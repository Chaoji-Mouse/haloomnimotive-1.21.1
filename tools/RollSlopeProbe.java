// Replays the rolled-over ("wreck") physics at 20 Hz to check the two properties asked for in 2026-11-24:
//
//   1. a wreck on a hillside keeps rolling to the bottom instead of freezing halfway;
//   2. on the flat (or below ROLL_SLOPE_STOP_DEG) it still comes to rest.
//
// The model is the one in VehicleWheelEntity:
//
//   friction   = ROLL_OTHER_FACE_MU(0.2) * g * cos(slope)   (non-wheel faces, m/s^2)
//   speed     -= friction * dt
//   speed     += g * sin(slope) * ROLL_ROLL_ACCEL_FACTOR * dt                              (downhill only)
//   tumble w   = min(ROLL_TUMBLE_MAX_RATE, deg(speed / r) * ROLL_TUMBLE_GAIN)              (drives the rotation)
//
// so "the tumble drives the speed" is the same rolling relation read the other way: gravity feeds the SPEED,
// the speed feeds the rotation, and the rotation is what makes it look like rolling.
public class RollSlopeProbe {

    static final double G = 9.81;
    static final double DT = 0.05;

    // VehicleWheelEntity constants
    static final double ROLL_SLIDE_FRICTION = 6.0; // base face / wheels: quick recovery stop (not this probe's faces)
    static final double ROLL_OTHER_FACE_MU = 0.2;
    static final double ROLL_ROLL_ACCEL_FACTOR = 0.6;
    static final double ROLL_SLOPE_STOP_DEG = 6.0;
    static final double ROLL_SLIDE_STOP_SPEED = 0.25;
    static final double ROLL_TUMBLE_MAX_RATE = 60.0;
    static final double ROLL_TUMBLE_GAIN = 0.5;
    static final double ROLL_TUMBLE_MIN_SPEED = 1.0; // blend reference only (continuous law, not a cutoff)
    static final double ROLL_TUMBLE_ROLLING_RESISTANCE = 1.2; // m/s^2 extra while side-rolling (strength 1)

    // m12 side roll: the contact edge sits at this radius from the centre of mass.
    // 2026-12-28: side roll is the SHORT edge (halfX 1.345 < halfZ 2.315), so the aspect strength is 1.0 here.
    static final double RADIUS = 1.43;

    record Run(double distance, double seconds, double endSpeed, double totalRollDeg, boolean stillMoving) {
    }

    // `slopeLen` blocks of hillside; `startSpeed` the speed the wreck already had at the top.
    static Run run(double slopeDeg, double slopeLen, double startSpeed, double seconds) {
        double speed = startSpeed;
        double s = 0.0;
        double roll = 0.0;
        double t = 0.0;
        boolean moving = true;
        while (t < seconds) {
            double friction = ROLL_OTHER_FACE_MU * G * Math.cos(Math.toRadians(slopeDeg));
            speed = Math.max(0.0, speed - friction * DT);
            if (speed > 0.0) {
                speed = Math.max(0.0, speed - ROLL_TUMBLE_ROLLING_RESISTANCE * DT);
            }
            if (slopeDeg >= ROLL_SLOPE_STOP_DEG) {
                speed += G * Math.sin(Math.toRadians(slopeDeg)) * ROLL_ROLL_ACCEL_FACTOR * DT;
            } else if (speed < ROLL_SLIDE_STOP_SPEED) {
                speed = 0.0;
            }
            // 2026-12-28 unified law: the rolling drive is continuous through speed=1 (blend reference
            // only), and an actually rolling short edge gets the extra rolling resistance.
            double rate = Math.min(ROLL_TUMBLE_MAX_RATE, Math.toDegrees(speed / RADIUS) * ROLL_TUMBLE_GAIN);
            roll += rate * DT;
            s += speed * DT;
            t += DT;
            if (s >= slopeLen) {
                moving = speed > 0.01;
                return new Run(s, t, speed, roll, moving);
            }
            if (speed <= 0.0) {
                moving = false;
                break;
            }
        }
        return new Run(s, t, speed, roll, moving);
    }

    public static void main(String[] args) {
        System.out.printf("other-face friction: mu=%.2f -> %.3f m/s2 on flat (%.3f * cos(slope))%n",
                ROLL_OTHER_FACE_MU, ROLL_OTHER_FACE_MU * G, ROLL_OTHER_FACE_MU * G);
        System.out.printf("wheel/base face recovery friction: %.1f m/s2%n", ROLL_SLIDE_FRICTION);
        System.out.printf("gravity along slope: g*sin(slope)*%.1f%n%n", ROLL_ROLL_ACCEL_FACTOR);

        System.out.println("=== 1. starts at rest on the hill, 40 blocks of slope, 20 s budget ===");
        System.out.printf("%8s %10s %10s %10s %10s %s%n",
                "slope", "reached", "time", "end m/s", "rolled", "verdict");
        for (double deg : new double[] {0, 3, 4, 5, 6, 8, 10, 15, 20, 30, 45}) {
            Run r = run(deg, 40.0, 0.0, 20.0);
            boolean atBottom = r.distance() >= 39.99;
            String verdict = atBottom ? (r.endSpeed() > 0.5 ? "ROLLS DOWN" : "arrives, slow")
                    : (r.stillMoving() ? "still going (time out)" : "STOPS after " + fmt(r.distance()) + " blocks");
            System.out.printf("%7.0f° %10s %9.1fs %10.2f %9.0f° %s%n",
                    deg, atBottom ? "bottom" : fmt(r.distance()) + " blocks", r.seconds(), r.endSpeed(),
                    r.totalRollDeg(), verdict);
        }

        System.out.println();
        System.out.println("=== 2. it was already tumbling when it went over (start 8 m/s) ===");
        System.out.printf("%8s %10s %10s %10s %s%n", "slope", "reached", "time", "end m/s", "verdict");
        for (double deg : new double[] {0, 5, 10, 20, 30}) {
            Run r = run(deg, 40.0, 8.0, 20.0);
            boolean atBottom = r.distance() >= 39.99;
            System.out.printf("%7.0f° %10s %9.1fs %10.2f %s%n", deg,
                    atBottom ? "bottom" : fmt(r.distance()) + " blocks", r.seconds(), r.endSpeed(),
                    atBottom ? "ROLLS DOWN" : "STOPS after " + fmt(r.distance()) + " blocks");
        }

        System.out.println();
        System.out.println("NOTE: 0-4 deg is deliberately 'no pull' (ROLL_SLOPE_STOP_DEG): a wreck must still park on");
        System.out.println("flat ground. Above it gravity (g*sin*0.6) adds acceleration while the slide friction");
        System.out.println("(mu=0.2 -> 0.2*g*cos) plus the 1.2 m/s^2 rolling resistance decelerates; net acceleration is positive above ~29.6 deg.");
    }

    static String fmt(double v) {
        return String.format("%.1f", v);
    }
}
