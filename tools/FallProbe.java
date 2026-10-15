// Fall-height gate check. Replicates VehicleWheelEntity's fall simulation + trackFallDistance +
// onLanded gate, so "does a drop of h blocks hurt / speak?" is measured rather than assumed.
//
// Entity constants (VehicleWheelEntity):
//   GRAVITY = 9.81, DT = 0.05, MAX_FALL_SPEED = 15.0
//   FALL_DAMAGE_THRESHOLD = 6.0 m/s, FALL_DAMAGE_MIN_BLOCKS = 3.0, FALL_DAMAGE_COEFF = 0.12
//   FALL_SOUND_MIN_SPEED = 4.0 m/s (entity), FALL_SOUND_FLOOR_SPEED = 4.0 (client)
public class FallProbe {

    static final double GRAVITY = 9.81;
    static final double DT = 0.05;
    static final double MAX_FALL_SPEED = 15.0;
    static final double FALL_DAMAGE_THRESHOLD = 6.0;
    static final double FALL_DAMAGE_MIN_BLOCKS = 3.0;
    static final double FALL_DAMAGE_COEFF = 0.12;

    // Mirrors trackFallDistance: PEAK-anchored, and the drop is a running MAXIMUM since the peak (not a sum).
    static double fallPeakY = Double.NaN;
    static double fallDistance;

    static void reset() {
        fallPeakY = Double.NaN;
        fallDistance = 0.0;
    }

    // Mirrors trackFallDistance for one tick, given the y after move() and whether the move hit the ground.
    static void track(double y, boolean landed) {
        if (landed) {
            if (!Double.isNaN(fallPeakY)) {
                fallDistance = Math.max(fallDistance, fallPeakY - y);
            }
            return;
        }
        if (Double.isNaN(fallPeakY) || y > fallPeakY) {
            fallPeakY = y;
            fallDistance = 0.0;
            return;
        }
        fallDistance = Math.max(fallDistance, fallPeakY - y);
    }

    // Returns the drop in blocks at the moment of landing, or NaN if it never lands within maxTicks.
    static double drop(double heightBlocks, boolean verbose) {
        reset();
        double y = heightBlocks;      // start `heightBlocks` above the ground at y = 0
        double fallSpeed = 0.0;
        for (int t = 0; t < 400; t++) {
            // updateGravity
            fallSpeed = Math.min(fallSpeed + GRAVITY * DT, MAX_FALL_SPEED);
            // move()
            double nextY = y - fallSpeed * DT;
            boolean landed = nextY <= 0.0;
            if (landed) {
                nextY = 0.0;
            }
            y = nextY;
            track(y, landed);
            if (landed) {
                return fallDistance;
            }
        }
        return Double.NaN;
    }

    static double impactSpeed(double heightBlocks) {
        double fallSpeed = 0.0;
        double y = heightBlocks;
        for (int t = 0; t < 400; t++) {
            fallSpeed = Math.min(fallSpeed + GRAVITY * DT, MAX_FALL_SPEED);
            double nextY = y - fallSpeed * DT;
            if (nextY <= 0.0) {
                return fallSpeed;
            }
            y = nextY;
        }
        return Double.NaN;
    }

    public static void main(String[] a) {
        System.out.println("========================================================================");
        System.out.println("DROP HEIGHT -> measured fallDistance, impact speed, verdict");
        System.out.println("========================================================================");
        System.out.printf("%10s %14s %13s %11s %12s %12s%n",
                "drop (blk)", "fallDistance", "impact m/s", "sqrt(2gh)", "hurts?", "speaks?");
        for (double h : new double[] {0.5, 1, 1.5, 2, 2.5, 2.9, 3.0, 3.1, 3.5, 4, 5,
                6, 8, 10, 12, 15, 20, 30, 50}) {
            double d = drop(h, false);
            double v = impactSpeed(h);
            boolean hurts = v >= FALL_DAMAGE_THRESHOLD && d > FALL_DAMAGE_MIN_BLOCKS;
            // entity gate AND client floor
            boolean speaks = hurts && v >= 4.0;
            System.out.printf("%9.1f  %13.3f %12.2f %11.2f %12s %12s%n",
                    h, d, v, Math.sqrt(2 * 9.81 * h), hurts ? "YES" : "no", speaks ? "YES" : "no");
        }

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("THE BOUNDARY: a 3-block drop must NOT hurt, and speak only above it");
        System.out.println("========================================================================");
        double prevH = -1;
        for (double h = 2.90; h <= 3.30; h += 0.02) {
            double d = drop(h, false);
            double v = impactSpeed(h);
            boolean hurts = v >= FALL_DAMAGE_THRESHOLD && d > FALL_DAMAGE_MIN_BLOCKS;
            System.out.printf("  drop %5.2f blk -> fallDistance %6.3f, v %5.2f m/s, hurts=%s%n",
                    h, d, v, hurts);
            if (prevH > 0 && hurts) {
                // report the flip point
            }
            prevH = h;
        }

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("WHICH GATE BINDS?  (height vs speed)");
        System.out.println("========================================================================");
        System.out.println("A 3-block drop already lands at ~7.7 m/s, well past the 6.0 m/s damage");
        System.out.println("threshold, so for SHORT drops the HEIGHT is the binding constraint and the");
        System.out.println("speed test never rejects anything the height test accepted.");
        System.out.println();
        System.out.printf("  drop where impact reaches 6.0 m/s : %.2f blocks%n", dropForSpeed(6.0));
        System.out.printf("  drop where impact reaches 4.0 m/s : %.2f blocks%n", dropForSpeed(4.0));
        System.out.printf("  drop where impact reaches 15 m/s (terminal): %.1f blocks%n", dropForSpeed(15.0));

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("WHY NOT A SPEED THRESHOLD: speed saturates, distance does not");
        System.out.println("========================================================================");
        System.out.printf("%10s %14s %14s%n", "drop (blk)", "impact m/s", "fallDistance");
        for (double h : new double[] {10, 11, 12, 15, 20, 40, 80}) {
            System.out.printf("%9.1f  %13.2f %14.2f%n", h, impactSpeed(h), drop(h, false));
        }
        System.out.println("  past ~11.5 blocks the impact speed is pinned at the 15 m/s cap, so a speed");
        System.out.println("  gate cannot tell a 12-block drop from an 80-block one - but the damage,");
        System.out.println("  the fiction and the sound all should. The height keeps scaling.");

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("STEP UP THEN DOWN: must net to nothing, not compound");
        System.out.println("========================================================================");
        // flat ground, then a 2-block step up, then straight back down 2 blocks
        reset();
        double y = 0.0;
        double fallSpeed = 0.0;
        // 20 ticks standing still on the flat
        for (int t = 0; t < 20; t++) {
            track(y, true);
        }
        double afterFlat = fallDistance;
        // step UP by 2 (vanilla step-up is not a fall: the entity is lifted, no downward displacement)
        y += 2.0;
        for (int t = 0; t < 20; t++) {
            track(y, true);
        }
        double afterUp = fallDistance;
        // now walk off and fall the 2 blocks back down
        fallSpeed = 0.0;
        double dropBlocks = 0;
        for (int t = 0; t < 400; t++) {
            fallSpeed = Math.min(fallSpeed + GRAVITY * DT, MAX_FALL_SPEED);
            double nextY = y - fallSpeed * DT;
            boolean landed = nextY <= 0.0;
            if (landed) {
                nextY = 0.0;
            }
            y = nextY;
            track(y, landed);
            if (landed) {
                dropBlocks = fallDistance;
                break;
            }
        }
        System.out.printf("  standing on the flat     : fallDistance = %.3f%n", afterFlat);
        System.out.printf("  after stepping up 2 blk  : fallDistance = %.3f%n", afterUp);
        System.out.printf("  after dropping back 2 blk: fallDistance = %.3f  (report at landing)%n", dropBlocks);
        System.out.println("  a 2-block drop must NOT hurt; the earlier flat/step-up part must not add to it");
        System.out.printf("  verdict: hurts = %s%n",
                (impactSpeed(2.0) >= FALL_DAMAGE_THRESHOLD && dropBlocks > FALL_DAMAGE_MIN_BLOCKS));
        System.out.println();
        System.out.println("  NOTE: the 2-block drop alone already lands at 6.38 m/s, past the 6.0 m/s");
        System.out.println("  speed threshold, so it is the HEIGHT gate that keeps it silent - which is");
        System.out.println("  exactly the point of adding it.");
    }

    static double dropForSpeed(double target) {
        double fallSpeed = 0.0;
        double y = 0.0;
        for (int t = 0; t < 400; t++) {
            fallSpeed = Math.min(fallSpeed + GRAVITY * DT, MAX_FALL_SPEED);
            if (fallSpeed >= target) {
                return y;
            }
            y += fallSpeed * DT;
        }
        return Double.NaN;
    }
}
