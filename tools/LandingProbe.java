// Verifies the landing event fires EXACTLY ONCE per landing, which is the fix for "fall never stops
// playing". Replicates the real tick: gravity -> move() -> verticalCollisionBelow -> onLanded.
//
// The bug it guards: while a vehicle RESTS on the ground, move() is blocked downward every single tick,
// so verticalCollisionBelow is true 20 times a second while fallSpeed re-accumulates from zero to
// GRAVITY*DT = 0.49 m/s. Calling onLanded on every one of those ticks fired the `fall` one-shot
// continuously. A 4 m/s threshold used to sit in front of it and hide the repetition, because 0.49 never
// cleared it - which is why removing the threshold exposed it.
public class LandingProbe {

    static final double GRAVITY = 9.81;
    static final double DT = 0.05;
    static final double MAX_FALL_SPEED = 15.0;
    static final double FALL_DAMAGE_THRESHOLD = 6.0;
    static final double FALL_DAMAGE_MIN_BLOCKS = 3.0;

    // --- entity state ---
    double y;
    double fallSpeed;
    boolean wasOnGroundBelow;
    double fallPeakY = Double.NaN;
    double fallDistance;

    // --- observed ---
    int landingEvents;
    int landingEventsHurt;
    double lastEventSpeed;

    void tick(double groundY) {
        // updateGravity
        fallSpeed = Math.min(fallSpeed + GRAVITY * DT, MAX_FALL_SPEED);
        // move(): descend, blocked by the ground
        double nextY = y - fallSpeed * DT;
        boolean collisionBelow = nextY <= groundY;
        y = collisionBelow ? groundY : nextY;
        // trackFallDistance
        if (collisionBelow) {
            if (!Double.isNaN(fallPeakY)) {
                fallDistance = Math.max(fallDistance, fallPeakY - y);
            }
        } else if (Double.isNaN(fallPeakY) || y > fallPeakY) {
            fallPeakY = y;
            fallDistance = 0.0;
        } else {
            fallDistance = Math.max(fallDistance, fallPeakY - y);
        }
        // THE FIX under test
        if (collisionBelow) {
            if (!wasOnGroundBelow) {
                onLanded(fallSpeed);
            }
            fallSpeed = 0.0;
        }
        wasOnGroundBelow = collisionBelow;
    }

    void onLanded(double impactSpeed) {
        landingEvents++;
        lastEventSpeed = impactSpeed;
        boolean hurts = impactSpeed >= FALL_DAMAGE_THRESHOLD && fallDistance > FALL_DAMAGE_MIN_BLOCKS;
        if (hurts) {
            landingEventsHurt++;
        }
        fallDistance = 0.0;
        fallPeakY = Double.NaN;
    }

    // "resting" = moves nothing but reports a blocked downward move every tick, exactly as a parked
    // vehicle does. This is what used to spam the sound.
    void tickResting(double groundY) {
        y = groundY;
        fallSpeed = Math.min(fallSpeed + GRAVITY * DT, MAX_FALL_SPEED);
        boolean collisionBelow = true;
        if (collisionBelow) {
            if (!wasOnGroundBelow) {
                onLanded(fallSpeed);
            }
            fallSpeed = 0.0;
        }
        wasOnGroundBelow = collisionBelow;
    }

    public static void main(String[] a) {
        System.out.println("========================================================================");
        System.out.println("LANDING EVENTS PER DROP, THEN 5 s OF RESTING ON THE GROUND");
        System.out.println("========================================================================");
        System.out.printf("%10s %12s %14s %16s %14s%n",
                "drop (blk)", "impact m/s", "events on land", "events while rest", "hurt?");
        for (double h : new double[] {0.5, 1, 2, 3, 3.5, 5, 10, 25}) {
            LandingProbe p = new LandingProbe();
            p.y = h;
            // fall until it lands (bounded)
            for (int t = 0; t < 400 && !p.wasOnGroundBelow; t++) {
                p.tick(0.0);
            }
            int onLand = p.landingEvents;
            int hurt = p.landingEventsHurt;
            // now rest for 100 ticks (5 seconds)
            for (int t = 0; t < 100; t++) {
                p.tickResting(0.0);
            }
            System.out.printf("%9.1f  %12.2f %14d %16d %14s%n",
                    h, p.lastEventSpeed, onLand, p.landingEvents - onLand,
                    hurt > 0 ? "YES" : "no");
        }

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("THE BUG, DEMONSTRATED: with the rising-edge guard REMOVED");
        System.out.println("========================================================================");
        // same probe but calling onLanded every tick it is blocked below, as the buggy version did
        int spam = 0;
        double fs = 0.0;
        for (int t = 0; t < 100; t++) {
            fs = Math.min(fs + GRAVITY * DT, MAX_FALL_SPEED);
            spam++;      // onLanded(this.fallSpeed) every tick
            fs = 0.0;
        }
        System.out.printf("  5 s parked on flat ground -> %d landing events (%.1f per second)%n",
                spam, spam / 5.0);
        System.out.println("  each one plays `fall`: that is the \"fall is always playing\" bug.");
        System.out.println("  impact speed at each of those is GRAVITY*DT = "
                + String.format("%.2f", GRAVITY * DT) + " m/s, which is why the old 4 m/s");
        System.out.println("  threshold hid it completely.");

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("FALL SOUND GATE = FALL DAMAGE GATE");
        System.out.println("========================================================================");
        System.out.println("`fall` now plays iff the landing cost HP, so:");
        System.out.printf("%10s %12s %16s %16s%n", "drop (blk)", "impact m/s", "damage?", "fall sound?");
        for (double h : new double[] {0.5, 1, 1.5, 2, 3, 3.5, 5, 10, 25}) {
            LandingProbe p = new LandingProbe();
            p.y = h;
            for (int t = 0; t < 400 && !p.wasOnGroundBelow; t++) {
                p.tick(0.0);
            }
            boolean dmg = p.landingEventsHurt > 0;
            System.out.printf("%9.1f  %12.2f %16s %16s%n", h, p.lastEventSpeed,
                    dmg ? "YES" : "no", dmg ? "plays" : "silent");
        }
    }
}
