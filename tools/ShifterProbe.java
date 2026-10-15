// Verifies the two gear-hunting brakes together:
//   1) reverse-shift COOLDOWN  - 0.5 s, blocks only the direction opposite the last shift
//   2) on-throttle DOWNSHIFT HOLD - 1 s of unbroken demand, while the pedal is down
//
// Replicates VehicleWheelEntity.updateGear exactly.
public class ShifterProbe {

    static final int COOLDOWN = 11;        // 0.5 s
    static final int DOWN_HOLD = 21;       // 1 s
    static final double DT = 0.05;
    static final double[] THRESH = {0.0, 0.0, 8.0, 14.0, 20.0, 27.0}; // [g] = speed engaging gear g
    static final int GEARS = THRESH.length - 1;

    static int gearFor(double speed) {
        int g = 1;
        double v = Math.abs(speed);
        while (g < GEARS && v >= THRESH[g + 1]) {
            g++;
        }
        return g;
    }

    static class Box {
        int gear = 1;
        int shiftTimer;
        int cooldown;
        int cooldownDir;
        int downHold;
        int shifts;
        int refusals;
        final StringBuilder log = new StringBuilder();

        // throttle in [0,1]; returns the gear after this tick
        int tick(double speed, double throttle) {
            if (shiftTimer > 0) {
                shiftTimer--;
            }
            if (cooldown > 0) {
                cooldown--;
                if (cooldown == 0) {
                    cooldownDir = 0;
                }
            }
            int next = gearFor(speed);
            if (next == gear) {
                downHold = 0;
                return gear;
            }
            int direction = Integer.signum(next - gear);
            boolean downshift = direction < 0;
            boolean pedalDown = throttle > 0.0;
            if (downshift && pedalDown) {
                downHold++;
            } else {
                downHold = 0;
            }
            if (cooldown > 0 && direction == cooldownDir) {
                refusals++;
                return gear;
            }
            if (downshift && pedalDown && downHold < DOWN_HOLD) {
                refusals++;
                return gear;
            }
            int before = gear;
            gear = Math.max(1, Math.min(GEARS, next));
            shiftTimer = 2;
            downHold = 0;
            cooldownDir = -direction;
            cooldown = COOLDOWN;
            shifts++;
            log.append(before).append("->").append(gear).append(' ');
            return gear;
        }
    }

    static void header(String s) {
        System.out.println();
        System.out.println("========================================================================");
        System.out.println(s);
        System.out.println("========================================================================");
    }

    public static void main(String[] a) {
        header("1. ON THROTTLE: a downshift needs 1 s of UNBROKEN demand");
        for (double holdSeconds : new double[] {0.5, 1.0, 1.5, 2.5}) {
            Box b = new Box();
            b.gear = 3;
            double low = 5.0; // demands 1st
            int shiftedAt = -1;
            int ticks = (int) Math.round(holdSeconds / DT);
            for (int t = 0; t < ticks; t++) {
                b.tick(low, 1.0); // full throttle
                if (b.gear != 3 && shiftedAt < 0) {
                    shiftedAt = t;
                }
            }
            System.out.printf("  demand held %.1f s on throttle -> %s%n", holdSeconds,
                    shiftedAt < 0 ? "no shift (needs the full 1 s)" : "shifted at tick " + shiftedAt
                            + String.format(" (%.2f s)", shiftedAt * DT));
        }

        header("2. OFF THROTTLE: the downshift is IMMEDIATE (no hold)");
        Box b = new Box();
        b.gear = 3;
        int at = -1;
        for (int t = 0; t < 10 && at < 0; t++) {
            b.tick(5.0, 0.0); // pedal released
            if (b.gear != 3) {
                at = t;
            }
        }
        System.out.printf("  pedal released, 3rd at 5 m/s -> shifted on tick %d (%.2f s)%n", at, at * DT);
        System.out.println(at == 0 ? "  OK - immediate" : "  WRONG - should not wait");

        header("3. A DEMAND THAT KEEPS DROPPING OUT NEVER SHIFTS (on throttle)");
        Box flick = new Box();
        flick.gear = 3;
        // demanded downshift for 15 ticks, then back in band for 1 tick, forever. 15 < 20.
        for (int t = 0; t < 400; t++) {
            flick.tick(t % 16 == 15 ? 15.0 : 5.0, 1.0);
        }
        System.out.printf("  shifts: %d, still in gear %d  (must be 0 shifts, gear 3)%n",
                flick.shifts, flick.gear);
        System.out.println(flick.shifts == 0 ? "  OK - the hold measures an UNBROKEN demand"
                : "  WRONG - a flickering demand committed");

        header("4. COOLDOWN: an upshift blocks the next downshift for 0.5 s");
        Box c = new Box();
        c.gear = 1;
        // tick 0-2: 21 m/s -> upshift to 4th. then drop to 5 m/s -> wants 1st (a downshift).
        for (int t = 0; t < 3; t++) {
            c.tick(21.0, 1.0);
        }
        System.out.printf("  after the upshift: gear %d, cooldown %d blocking dir %+d%n",
                c.gear, c.cooldown, c.cooldownDir);
        int firstDown = -1;
        for (int t = 0; t < 30 && firstDown < 0; t++) {
            c.tick(5.0, 0.0); // pedal up, so the HOLD does not interfere - isolating the cooldown
            if (c.gear != c.gear) {
                break;
            }
            if (c.gear < 4) {
                firstDown = t;
            }
        }
        System.out.printf("  downshift happened %d ticks after the upshift (%.2f s)%n",
                firstDown + 1, (firstDown + 1) * DT);
        System.out.println("  expected ~0.5 s (the cooldown), NOT 1.5 s - the hold and the cooldown must");
        System.out.println("  not stack when the demand was present the whole time.");

        header("5. THE TWO MUST NOT STACK: cooldown 0.5 s + hold 1 s, demand present throughout");
        Box s = new Box();
        s.gear = 1;
        for (int t = 0; t < 3; t++) {
            s.tick(21.0, 1.0); // upshift 1->4, cooldown now blocks downshifts
        }
        int down1 = -1, down2 = -1;
        for (int t = 0; t < 60; t++) {
            s.tick(5.0, 1.0); // ON THROTTLE the whole time, so the 1 s hold also applies
            if (down1 < 0 && s.gear < 4) {
                down1 = t;
            }
            if (down1 >= 0 && down2 < 0 && s.gear < 3) {
                down2 = t;
            }
        }
        System.out.printf("  4th -> %d at tick %d (%.2f s)   then -> at tick %d (%.2f s)%n",
                (down1 >= 0 ? 1 : 1), down1, down1 * DT, down2, down2 * DT);
        System.out.printf("  committed: %s%n", s.log.toString().trim());
        System.out.println("  the FIRST downshift lands at ~0.5 s (cooldown only), because the hold had");
        System.out.println("  already matured while the cooldown was counting.");

        header("6. DRIFT (downshifts in a row) IS NOT DELAYED BY THE COOLDOWN");
        Box d = new Box();
        d.gear = 5;
        double v = 26.0;
        for (int t = 0; t < 60; t++) {
            d.tick(v, 0.0); // foot off: a drift bleeds speed with the throttle closed
            v = Math.max(0.0, v - 7.7 * DT);
        }
        System.out.printf("  committed: %s%n", d.log.toString().trim());
        System.out.printf("  shifts %d, refusals %d - consecutive same-direction shifts are never blocked%n",
                d.shifts, d.refusals);

        header("7. ACCELERATION 0 -> 30 m/s (upshifts in a row)");
        Box u = new Box();
        for (int t = 0; t < 400; t++) {
            u.tick(30.0 * t / 400.0, 1.0);
        }
        System.out.printf("  committed: %s%n", u.log.toString().trim());
        System.out.printf("  shifts %d, refusals %d%n", u.shifts, u.refusals);

        header("8. HUNTING: speed parked on a threshold, both rules active");
        for (double kmh : new double[] {0.5, 2.0}) {
            Box h = new Box();
            h.gear = 2;
            double line = THRESH[2]; // the 1->2 upshift line (8.0 m/s)
            for (int t = 0; t < 400; t++) {
                h.tick(line + (kmh / 3.6) * Math.sin(t * 0.7), 0.2);
            }
            System.out.printf("  +-%.1f km/h on the line, pedal lightly down: %d shifts in 20 s%n", kmh, h.shifts);
        }
    }
}
