// Replays the rolled-over ("wreck") physics at 20 Hz to check the two properties asked for in 2026-11-24:
//
//   1. a wreck on a hillside keeps rolling to the bottom instead of freezing halfway;
//   2. on the flat (or below ROLL_SLOPE_STOP_DEG) it still comes to rest.
//
// The model is the one in VehicleWheelEntity:
//
//   friction   = slope >= ROLL_SLOPE_STOP_DEG ? ROLL_ROLL_FRICTION : ROLL_SLIDE_FRICTION   (m/s^2)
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
    static final double ROLL_SLIDE_FRICTION = 6.0;
    static final double ROLL_ROLL_FRICTION = 0.5;
    static final double ROLL_ROLL_ACCEL_FACTOR = 0.6;
    static final double ROLL_SLOPE_STOP_DEG = 6.0;
    static final double ROLL_SLIDE_STOP_SPEED = 0.25;
    static final double ROLL_TUMBLE_MAX_RATE = 60.0;
    static final double ROLL_TUMBLE_GAIN = 0.5;
    static final double ROLL_TUMBLE_MIN_SPEED = 1.0;

    // m12 side roll: the contact edge sits at this radius from the centre of mass.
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
            double friction = slopeDeg >= ROLL_SLOPE_STOP_DEG ? ROLL_ROLL_FRICTION : ROLL_SLIDE_FRICTION;
            speed = Math.max(0.0, speed - friction * DT);
            if (slopeDeg >= ROLL_SLOPE_STOP_DEG) {
                speed += G * Math.sin(Math.toRadians(slopeDeg)) * ROLL_ROLL_ACCEL_FACTOR * DT;
            } else if (speed < ROLL_SLIDE_STOP_SPEED) {
                speed = 0.0;
            }
            double rate = speed >= ROLL_TUMBLE_MIN_SPEED
                    ? Math.min(ROLL_TUMBLE_MAX_RATE, Math.toDegrees(speed / RADIUS) * ROLL_TUMBLE_GAIN)
                    : 0.0;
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
        System.out.printf("friction: scrape %.1f m/s2 (flat) / rolling %.1f m/s2 (slope >= %.0f deg)%n",
                ROLL_SLIDE_FRICTION, ROLL_ROLL_FRICTION, ROLL_SLOPE_STOP_DEG);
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
        System.out.println("flat ground. Above it gravity (g*sin*0.6) beats the rolling resistance (0.5 m/s2), so");
        System.out.println("anything from ~5 deg up keeps going.");
    }

    static String fmt(double v) {
        return String.format("%.1f", v);
    }
}
