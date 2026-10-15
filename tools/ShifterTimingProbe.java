// Exact tick-by-tick check of the two constants, because the previous probe reported 0.40 s for a 0.5 s
// cooldown and landed the 1 s hold on tick 19. Both are suspiciously one-off, so this counts precisely.
public class ShifterTimingProbe {

    static final int COOLDOWN = 11;
    static final int DOWN_HOLD = 21;
    static final double[] THRESH = {0.0, 0.0, 8.0, 14.0, 20.0, 27.0};
    static final int GEARS = THRESH.length - 1;

    static int gearFor(double speed) {
        int g = 1;
        double v = Math.abs(speed);
        while (g < GEARS && v >= THRESH[g + 1]) {
            g++;
        }
        return g;
    }

    static int gear = 1, shiftTimer, cooldown, cooldownDir, downHold;

    static boolean tick(double speed, double throttle) {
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
            return false;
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
            return false;
        }
        if (downshift && pedalDown && downHold < DOWN_HOLD) {
            return false;
        }
        gear = Math.max(1, Math.min(GEARS, next));
        shiftTimer = 2;
        downHold = 0;
        cooldownDir = -direction;
        cooldown = COOLDOWN;
        return true;
    }

    public static void main(String[] a) {
        System.out.println("================================================================================");
        System.out.println("A. DOWNHIFT HOLD OFF THROTTLE: exact tick the 1 s hold matures (off throttle => none)");
        System.out.println("================================================================================");
        gear = 3;
        shiftTimer = 0;
        cooldown = 0;
        cooldownDir = 0;
        downHold = 0;
        System.out.printf("%5s %10s %10s %8s %8s %8s%n", "tick", "speed", "throttle", "downHold", "cooldown", "gear");
        for (int t = 0; t <= 22; t++) {
            boolean shifted = tick(5.0, 1.0); // ON throttle, demands 1st
            System.out.printf("%5d %10.1f %10.1f %8d %8d %8s%n", t, 5.0, 1.0, downHold, cooldown,
                    shifted ? gear + "  <- SHIFTED" : String.valueOf(gear));
            if (shifted) {
                System.out.println();
                System.out.printf("  shifted on tick %d = %.2f s%n", t, t * 0.05);
                System.out.println("  note: this is a MULTI-GEAR demand (3 -> 1), tested below against a");
                System.out.println("  single-gear one, because the hold is what is under test here.");
                break;
            }
        }

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("B. SAME, but a ONE-gear downshift (3 -> 2) so only the hold is in play");
        System.out.println("================================================================================");
        gear = 3;
        shiftTimer = 0;
        cooldown = 0;
        cooldownDir = 0;
        downHold = 0;
        System.out.printf("%5s %9s %10s %9s %9s%n", "tick", "speed", "downHold", "cooldown", "gear");
        for (int t = 0; t <= 24; t++) {
            boolean shifted = tick(13.0, 1.0); // 13 m/s demands 2nd (>= 8, < 14): one gear down
            if (t <= 3 || t >= 17) {
                System.out.printf("%5d %9.1f %10d %9d %9s%n", t, 13.0, downHold, cooldown,
                        shifted ? gear + "  <- SHIFTED" : String.valueOf(gear));
            }
            if (shifted) {
                System.out.println();
                System.out.printf("  shifted on tick %d = %.2f s (target %.2f s)%n", t, t * 0.05, DOWN_HOLD * 0.05);
                System.out.println(t == DOWN_HOLD ? "  OK - exactly the hold" : "  off by " + (t - DOWN_HOLD));
                break;
            }
        }

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("C. COOLDOWN LENGTH: upshift, then demand a downshift with the pedal UP");
        System.out.println("================================================================================");
        gear = 3;
        shiftTimer = 0;
        cooldown = 0;
        cooldownDir = 0;
        downHold = 0;
        // ONE-gear upshift (3 -> 4) at 21 m/s, then the speed drops IMMEDIATELY to 13.5 m/s (one gear down,
        // 4 -> 3) so the cooldown is the only thing deciding. The demand is present from the first phase-2
        // tick, so counting the REFUSED ticks measures the cooldown itself - counting the tick it finally
        // succeeds, relative to a phase 1 that ran for a while, does not.
        boolean up = tick(21.0, 1.0);
        System.out.printf("  upshift accepted: %s -> gear %d, cooldown armed at %d blocking dir %+d%n",
                up, gear, cooldown, cooldownDir);
        int refused = 0;
        int at = -1;
        for (int t = 0; t < 40; t++) {
            int before = gear;
            tick(13.5, 0.0); // pedal UP => the hold does not apply, isolating the cooldown
            if (gear == before) {
                refused++;
            } else {
                at = t;
                break;
            }
        }
        System.out.printf("  the demanded 4 -> 3 downshift was refused for %d ticks (%.2f s) and taken on"
                + " tick %d%n", refused, refused * 0.05, at);
        System.out.println("  the cooldown is armed on the upshift tick and DECREMENTED before the check, so");
        System.out.println("  the tick that takes it to 0 is already unblocked: N ticks of blocking need");
        System.out.println("  GEAR_SHIFT_COOLDOWN_TICKS = N + 1, and N+1 = 11 gives N = 10 = 0.50 s.");
    }
}