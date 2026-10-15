// Quantifies the damage-camera-kick choppiness and verifies the interpolation fix.
//
// The kick is a sin envelope over KICK_TOTAL_TICKS = 16 ticks (0.8 s, so 8 ticks out and 8 back).
// kickTicks advances once per TICK (20 Hz) but the camera reads the offset once per FRAME, so without
// partial-tick interpolation the camera is driven by a 20 Hz staircase: one whole tick's worth of
// movement in a single frame, then nothing until the next tick.
//
// What matters is the frame-to-frame step. At 60 fps a smooth camera moves ~2 deg per frame at the peak
// of the envelope; a staircase moves the whole 5.9 deg tick in one frame and 0 in the other two.
public class KickProbe {

    static final int KICK_TOTAL_TICKS = 16;
    static final double TICK_SECONDS = 0.05;
    // Peak amplitudes at full damage magnitude (VehicleWheelEntity.updateVisualState).
    static final double YAW_PEAK = 30.0;

    // The curve at an arbitrary animation progress in ticks. Tick-resolution sampling of THIS is the old
    // behaviour; continuous sampling is the new one - the curve itself is identical either way.
    static double envelope(double peak, double progressTicks) {
        if (progressTicks >= KICK_TOTAL_TICKS) {
            return 0.0;
        }
        return peak * Math.sin(Math.PI * progressTicks / KICK_TOTAL_TICKS);
    }

    public static void main(String[] a) {
        for (double fps : new double[] {30, 60, 144}) {
            double dt = 1.0 / fps;
            int framesPerTick = (int) Math.round(TICK_SECONDS / dt);

            double prevStep = Double.NaN;
            double prevInterp = Double.NaN;
            double maxStep = 0.0, maxInterp = 0.0;
            int zeroStep = 0, zeroInterp = 0;
            int frames = 0;

            // Walk every frame across the whole kick.
            for (double t = 0.0; t <= KICK_TOTAL_TICKS * TICK_SECONDS + dt; t += dt) {
                int tickIndex = (int) Math.floor(t / TICK_SECONDS);
                // staircase: the value is whatever the last whole tick produced
                double stepped = envelope(YAW_PEAK, Math.min(tickIndex, KICK_TOTAL_TICKS));
                // interpolated: continuous progress, which is what partialTick gives
                double interp = envelope(YAW_PEAK, t / TICK_SECONDS);
                if (frames > 0) {
                    double dStep = Math.abs(stepped - prevStep);
                    double dInterp = Math.abs(interp - prevInterp);
                    maxStep = Math.max(maxStep, dStep);
                    maxInterp = Math.max(maxInterp, dInterp);
                    if (dStep < 1.0e-9) {
                        zeroStep++;
                    }
                    if (dInterp < 1.0e-9) {
                        zeroInterp++;
                    }
                }
                prevStep = stepped;
                prevInterp = interp;
                frames++;
            }

            System.out.println("========================================================================");
            System.out.printf("%.0f fps  (%.1f frames per tick)%n", fps, TICK_SECONDS / dt);
            System.out.println("========================================================================");
            System.out.printf("  largest frame-to-frame step, staircase   : %6.3f deg%n", maxStep);
            System.out.printf("  largest frame-to-frame step, interpolated: %6.3f deg%n", maxInterp);
            System.out.printf("  frames out of %d that move NOTHING:%n", frames - 1);
            System.out.printf("    staircase    : %d  (%.0f%%)%n", zeroStep, 100.0 * zeroStep / (frames - 1));
            System.out.printf("    interpolated : %d  (%.0f%%)%n", zeroInterp, 100.0 * zeroInterp / (frames - 1));
            System.out.println();
        }

        System.out.println("========================================================================");
        System.out.println("WHY IT IS VISIBLE");
        System.out.println("========================================================================");
        double peakRate = Math.PI * YAW_PEAK / (KICK_TOTAL_TICKS * TICK_SECONDS);
        System.out.printf("  envelope peak rate        : %.1f deg/s%n", peakRate);
        System.out.printf("  movement in one TICK (50 ms): %.2f deg   <- what a staircase does in ONE frame%n",
                peakRate * TICK_SECONDS);
        System.out.printf("  movement in one FRAME (60fps): %.2f deg  <- what smooth motion should do%n",
                peakRate / 60.0);
        System.out.println();
        System.out.println("  So at the peak the old code jerked the camera 5.9 deg in a single frame and");
        System.out.println("  then held it dead still for the next two - 20 times a second for 0.8 s.");
        System.out.println("  That is the reported choppiness, and it is a factor of "
                + String.format("%.0f", (peakRate * TICK_SECONDS) / (peakRate / 60.0)) + "x the");
        System.out.println("  correct per-frame motion.");

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("ENDS: the kick must leave and return to neutral continuously");
        System.out.println("========================================================================");
        System.out.println("  sin(pi*t) is 0 at both t=0 and t=KICK_TOTAL_TICKS. The guard tests BOTH");
        System.out.println("  prevKickTicks and kickTicks so the FINAL tick still interpolates down to 0");
        System.out.println("  instead of being cut off at the previous tick's value (5.9 deg):");
        for (int k = KICK_TOTAL_TICKS - 2; k <= KICK_TOTAL_TICKS; k++) {
            int prev = Math.max(0, Math.min(k - 1, KICK_TOTAL_TICKS));
            int cur = Math.min(k, KICK_TOTAL_TICKS);
            boolean done = cur >= KICK_TOTAL_TICKS && prev >= KICK_TOTAL_TICKS;
            double lastFrame = envelope(YAW_PEAK, prev + (cur - prev) * 0.9999);
            System.out.printf("    tick %2d: prev=%2d cur=%2d -> %s%n", k, prev, cur,
                    done ? "0.000 deg (finished)" : String.format("%.3f deg at the last frame", lastFrame));
        }
    }
}
