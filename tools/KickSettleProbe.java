// Verifies the damage-camera-kick SETTLES. This guards the bug where the view jittered forever after being
// hit: the finished-state guard could never become true, so the envelope was evaluated for the rest of the
// session at a progress that sat just under the end - a permanent, frame-varying offset.
//
// The three fields (VehicleWheelEntity):
//   kickTicks      increments while advancing, CAPPED at KICK_TOTAL_TICKS
//   prevKickTicks  last tick's value, for partial-tick interpolation - stops advancing at the cap
//   kickProgress   the animation's own clock, keeps counting PAST the cap (the fix)
public class KickSettleProbe {

    static final int KICK_TOTAL_TICKS = 16;
    static final double TICK_SECONDS = 0.05;
    static final double YAW_PEAK = 30.0;

    // One simulated entity's kick state.
    static int kickTicks;
    static int prevKickTicks;
    static double kickProgress;

    static void reset() {
        kickTicks = 0;
        prevKickTicks = 0;
        kickProgress = 0.0;
    }

    // One entity tick of the kick advance (VehicleWheelEntity.updateVisualState).
    static void tick() {
        if (kickTicks < KICK_TOTAL_TICKS) {
            prevKickTicks = kickTicks;
            kickTicks++;
            kickProgress += 1.0;
        }
    }

    // OLD guard: read the (kickTicks, prevKickTicks) pair.
    static double oldCurve(double partialTick) {
        if (kickTicks >= KICK_TOTAL_TICKS && prevKickTicks >= KICK_TOTAL_TICKS) {
            return 0.0;
        }
        double progress = prevKickTicks + partialTick * (kickTicks - prevKickTicks);
        return YAW_PEAK * Math.sin(Math.PI * progress / KICK_TOTAL_TICKS);
    }

    // NEW guard: read the animation clock.
    static double newCurve(double partialTick) {
        if (kickProgress >= KICK_TOTAL_TICKS) {
            return 0.0;
        }
        double progress = prevKickTicks + partialTick * (kickTicks - prevKickTicks);
        progress = Math.max(0.0, Math.min(KICK_TOTAL_TICKS, progress));
        return YAW_PEAK * Math.sin(Math.PI * progress / KICK_TOTAL_TICKS);
    }

    public static void main(String[] a) {
        double fps = 300.0; // high, so the partial-tick sweep within a tick is well sampled
        double dt = 1.0 / fps;

        System.out.println("========================================================================");
        System.out.println("WHY IT CANNOT SETTLE: the field values after the animation has run out");
        System.out.println("========================================================================");
        reset();
        for (int t = 0; t < KICK_TOTAL_TICKS + 4; t++) {
            if (t < KICK_TOTAL_TICKS + 2) {
                System.out.printf("  tick %2d -> kickTicks=%2d prevKickTicks=%2d kickProgress=%.0f%n",
                        t, kickTicks, prevKickTicks, kickProgress);
            }
            tick();
        }
        System.out.println();
        System.out.printf("  OLD guard (kickTicks>=%d && prevKickTicks>=%d): %s%n",
                KICK_TOTAL_TICKS, KICK_TOTAL_TICKS,
                (kickTicks >= KICK_TOTAL_TICKS && prevKickTicks >= KICK_TOTAL_TICKS)
                        ? "true" : "FALSE forever -> sin() keeps being evaluated");
        System.out.printf("  NEW guard (kickProgress>=%d): %s%n",
                KICK_TOTAL_TICKS, (kickProgress >= KICK_TOTAL_TICKS) ? "true -> returns 0" : "false");

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("THE PERMANENT OFFSET, 60 SECONDS AFTER BEING HIT");
        System.out.println("========================================================================");
        reset();
        // run the kick out
        for (int t = 0; t < KICK_TOTAL_TICKS + 2; t++) {
            tick();
        }
        // then measure, frame by frame, for 60 more seconds
        double oldMin = Double.MAX_VALUE, oldMax = -Double.MAX_VALUE;
        double newMin = Double.MAX_VALUE, newMax = -Double.MAX_VALUE;
        double elapsed = 0.0;
        long frames = 0;
        while (elapsed < 60.0) {
            double partial = (elapsed % TICK_SECONDS) / TICK_SECONDS;
            double o = oldCurve(partial);
            double n = newCurve(partial);
            oldMin = Math.min(oldMin, o);
            oldMax = Math.max(oldMax, o);
            newMin = Math.min(newMin, n);
            newMax = Math.max(newMax, n);
            elapsed += dt;
            frames++;
        }
        System.out.printf("  over %d frames (60 s):%n", frames);
        System.out.printf("    OLD  offset range: %+.3f .. %+.3f deg  -> swing of %.3f deg, FOREVER%n",
                oldMin, oldMax, oldMax - oldMin);
        System.out.printf("    NEW  offset range: %+.3f .. %+.3f deg  -> constant (no jitter)%n",
                newMin, newMax);
        System.out.println();
        System.out.printf("  the old residual sits at sin(pi*15/16) = %.4f of the peak, i.e. %.2f deg at a%n",
                Math.sin(Math.PI * 15.0 / 16.0), YAW_PEAK * Math.sin(Math.PI * 15.0 / 16.0));
        System.out.printf("  %.0f deg peak - a visible lean, wobbling at the frame|tick beat rate.%n", YAW_PEAK);

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("THE ANIMATION ITSELF IS UNCHANGED (16 ticks, 0 -> peak -> 0)");
        System.out.println("========================================================================");
        reset();
        System.out.printf("%6s %16s %16s%n", "tick", "old curve", "new curve");
        for (int t = 0; t <= KICK_TOTAL_TICKS + 2; t++) {
            double o = oldCurve(1.0);
            double n = newCurve(1.0);
            System.out.printf("%6d %16.3f %16.3f%n", t, o, n);
            tick();
        }
        System.out.println();
        System.out.println("  both start at 0 and end at 0; the fix only changes what happens AFTER.");
    }
}
