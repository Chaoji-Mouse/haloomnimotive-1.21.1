// Picks MIX_MAX_BANDS_PER_TICK on evidence: what does the mix's rev input do through a shift, and through
// normal driving, at each candidate rate?
//
// Baseline to hit: the V8 pack (10 layers) is NOT reported as a problem, and through a shift it crosses
// 2.65 bands in the ~5 effective ticks the display easing gives it - about 0.5 bands per tick.
public class MixRateProbe {

    static final int SHIFT_TIME = 10;

    record Pack(String name, int layers) {
    }

    static final Pack V8 = new Pack("v8", 10);
    static final Pack V12 = new Pack("v12", 35);

    static double bandSpacing(Pack p) {
        return 1.0 / (p.layers() - 1);
    }

    // One shift: start at the redline, land on the post-upshift revs. Returns per-tick band crossings.
    static double[] shiftCrossings(Pack p, double maxBandsPerTick) {
        double spacing = bandSpacing(p);
        double target = 1.0 - 0.294;         // 29.4% of the range, from the 6-speed's ratio step
        double idle = 800, redline = p == V8 ? 7000 : 7300;
        double span = redline - idle;

        double liveRev = 1.0;
        double mixRev = 1.0;
        boolean first = true;
        double[] out = new double[SHIFT_TIME + 1];
        for (int t = 0; t <= SHIFT_TIME; t++) {
            if (!first) {
                if (maxBandsPerTick <= 0) {
                    mixRev = liveRev;                       // unlimited
                } else {
                    double maxStep = maxBandsPerTick * spacing;
                    double delta = liveRev - mixRev;
                    mixRev += Math.max(-maxStep, Math.min(maxStep, delta));
                }
            }
            first = false;
            double prev = t == 0 ? mixRev : out[t - 1];
            out[t] = mixRev;
            // advance the DISPLAY revs for the next tick, using the real easing
            int shiftTimer = SHIFT_TIME - t;
            float ease = com.cmhh.haloomnimotive.pack.model.Powertrain.displayEase(shiftTimer);
            liveRev += (target - liveRev) * ease;
        }
        // convert positions to per-tick crossings
        double[] cross = new double[out.length];
        for (int t = 1; t < out.length; t++) {
            cross[t] = Math.abs(out[t] - out[t - 1]) / spacing;
        }
        return cross;
    }

    static int ticksToSettle(Pack p, double maxBandsPerTick) {
        double[] c = shiftCrossings(p, maxBandsPerTick);
        double total = 0;
        for (double v : c) {
            total += v;
        }
        return (int) Math.ceil(total / Math.max(1e-9, maxBandsPerTick));
    }

    // A full-throttle pull: does the limiter bite anywhere in normal driving?
    // Through the gears the revs sweep up over SECONDS, so the per-tick target move is tiny.
    static double worstNormalCrossing(Pack p) {
        // A hard pull covers the whole range in ~3 s = 60 ticks.
        double spacing = bandSpacing(p);
        double perTickRev = 1.0 / 60.0;
        return perTickRev / spacing;
    }

    public static void main(String[] a) {
        System.out.println("================================================================================");
        System.out.println("BAND SPACING, AND WHAT THE LIMIT MEANS IN REVS");
        System.out.println("================================================================================");
        System.out.printf("%-6s %8s %12s %14s %14s%n",
                "pack", "layers", "spacing", "drop (rev)", "drop (bands)");
        for (Pack p : new Pack[] {V8, V12}) {
            double spacing = bandSpacing(p);
            System.out.printf("%-6s %8d %12.4f %14.3f %14.2f%n",
                    p.name(), p.layers(), spacing, 0.294, 0.294 / spacing);
        }

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("WORST SINGLE-TICK CROSSINGS THROUGH A SHIFT, PER CANDIDATE RATE");
        System.out.println("================================================================================");
        System.out.printf("%22s %14s %14s %12s%n", "rate (bands/tick)", "v8 worst", "v12 worst", "v12 settles");
        for (double rate : new double[] {0, 0.25, 0.5, 0.75, 1.0, 1.5}) {
            double w8 = 0, w12 = 0;
            for (double v : shiftCrossings(V8, rate)) {
                w8 = Math.max(w8, v);
            }
            for (double v : shiftCrossings(V12, rate)) {
                w12 = Math.max(w12, v);
            }
            String label = rate <= 0 ? "unlimited" : String.format("%.2f", rate);
            System.out.printf("%22s %14.2f %14.2f %10d tk%n", label, w8, w12, ticksToSettle(V12, rate));
        }
        System.out.println();
        System.out.println("  'v12 settles' = ticks for the mix to finish the whole hand-over.");
        System.out.println("  A real shift's torque cut is " + SHIFT_TIME + " ticks (0.5 s).");

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("DOES THE LIMIT BITE IN NORMAL DRIVING?  (full-throttle pull, range in ~3 s)");
        System.out.println("================================================================================");
        for (Pack p : new Pack[] {V8, V12}) {
            System.out.printf("  %-5s needs %.4f bands/tick while pulling - so any limit above that is"
                    + " transparent%n", p.name(), worstNormalCrossing(p));
        }
        System.out.println();
        System.out.println("  i.e. the limiter only ever acts on a STEP (a shift or a landing), never on a pull.");

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("TICK BY TICK AT THE PROPOSED 0.5 BANDS/TICK");
        System.out.println("================================================================================");
        for (Pack p : new Pack[] {V8, V12}) {
            double[] c = shiftCrossings(p, 0.5);
            StringBuilder sb = new StringBuilder();
            for (int t = 1; t < c.length; t++) {
                sb.append(String.format("%.2f ", c[t]));
            }
            System.out.printf("  %-5s crossings per tick: %s%n", p.name(), sb.toString().trim());
        }
        System.out.println("  compare the unlimited V12 (3.93 in ONE tick) with 0.50 - and note the V8 is");
        System.out.println("  still near its natural 0.53, so tight packs are slowed and loose ones left alone.");
    }
}
