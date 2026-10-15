// Replicates EngineSoundManager.kernelWeights with the REAL band sets (V8 = 10 layers, V12 = 35 layers,
// both "idle + numbered + redline" split evenly) and measures what a shift does to the mix.
//
// The question: the mixer's weights are a tent basis over rev, so crossing a band hands over between two
// recordings. How many hand-overs does one gearshift force, and how fast?
public class MixerLayerProbe {

    static final int SHIFT_TIME = 10; // trans_6sp `shift time`

    // The layer bands, exactly as EngineSoundSpec splits them: idle at 0, redline at 1, the numbered takes
    // evenly in between.
    static float[] bands(int layers) {
        float[] b = new float[layers];
        for (int k = 0; k < layers; k++) {
            b[k] = k / (float) (layers - 1);
        }
        return b;
    }

    // EngineSoundManager.tentWeight, verbatim.
    static float tentWeight(float[] band, int count, int k, float rev) {
        float here = band[k];
        if (rev >= here) {
            if (k == count - 1) {
                return 1.0F;
            }
            float span = band[k + 1] - here;
            return span <= 1.0e-6F ? 1.0F : clamp(1.0F - (rev - here) / span);
        }
        if (k == 0) {
            return 1.0F;
        }
        float span = here - band[k - 1];
        return span <= 1.0e-6F ? 1.0F : clamp(1.0F - (here - rev) / span);
    }

    static float clamp(float v) {
        return Math.max(0.0F, Math.min(1.0F, v));
    }

    // The full weight field: tent per band, then energy-normalised (EngineSoundManager.kernelWeights).
    static float[] weights(float[] band, float rev) {
        int n = band.length;
        float[] w = new float[n];
        float sumSq = 0.0F;
        for (int k = 0; k < n; k++) {
            w[k] = tentWeight(band, n, k, rev);
            sumSq += w[k] * w[k];
        }
        if (sumSq > 1e-12F) {
            float g = (float) (1.0 / Math.sqrt(sumSq));
            for (int k = 0; k < n; k++) {
                w[k] *= g;
            }
        }
        return w;
    }

    static boolean eq(float a, float b) {
        return Math.abs(a - b) < 1.0e-4F;
    }

    // How many bands carry weight above `floor`, the number of "live" recordings.
    static int liveCount(float[] w, float floor) {
        int c = 0;
        for (float v : w) {
            if (v > floor) {
                c++;
            }
        }
        return c;
    }

    public static void main(String[] a) {
        float[] v8 = bands(10);
        float[] v12 = bands(35);

        System.out.println("================================================================================");
        System.out.println("1. THE WEIGHT FIELD ITSELF IS CONTINUOUS (no seam anywhere on the rev scale)");
        System.out.println("================================================================================");
        for (var set : new Object[][] {{"V8 (10 layers)", v8}, {"V12 (35 layers)", v12}}) {
            @SuppressWarnings("unchecked")
            float[] band = (float[]) set[1];
            float worstJump = 0.0F;
            float worstAt = 0.0F;
            int worstLive = 0;
            float[] prev = weights(band, 0.0F);
            for (float rev = 0.0002F; rev <= 1.0F; rev += 0.0002F) { // 5000 steps
                float[] cur = weights(band, rev);
                for (int k = 0; k < cur.length; k++) {
                    float jump = Math.abs(cur[k] - prev[k]);
                    if (jump > worstJump) {
                        worstJump = jump;
                        worstAt = rev;
                    }
                }
                worstLive = Math.max(worstLive, liveCount(cur, 0.001F));
                prev = cur;
            }
            System.out.printf("  %-16s largest weight step over the whole scale: %.5f (at rev %.3f),"
                            + " most layers ever live: %d%n",
                    set[0], worstJump, worstAt, worstLive);
        }
        System.out.println("  (a smooth field means the mixer cannot crack by itself - it just hands over)");

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("2. A SHIFT: the rev drop, and how many hand-overs it forces");
        System.out.println("================================================================================");
        // The crank drop is set by the gearbox's 1->2 ratio step, NOT by the engine: same rev fraction for
        // both. Measured earlier with the real Powertrain: V8 29.5%, V12 29.4% of the range.
        double dropFraction = 0.294;
        for (var set : new Object[][] {{"V8 (10 layers)", v8}, {"V12 (35 layers)", v12}}) {
            @SuppressWarnings("unchecked")
            float[] band = (float[]) set[1];
            double bandsCrossed = dropFraction * (band.length - 1);
            System.out.printf("  %-16s drop %.1f%% of the range = %5.2f bands across%n",
                    set[0], dropFraction * 100, bandsCrossed);
        }

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("3. TICK BY TICK: the mix's rev input through the shift, using displayEase");
        System.out.println("================================================================================");
        System.out.printf("%5s %10s %10s %12s %12s%n",
                "tick", "ease", "rev", "V8 bands", "V12 bands");
        double target = 1.0 - dropFraction;
        for (var set : new Object[][] {{"v8", v8}, {"v12", v12}}) {
            @SuppressWarnings("unchecked")
            float[] band = (float[]) set[1];
            String label = (String) set[0];
            double rpm = 1.0;
            double prevRev = 1.0;
            double totalBands = 0.0;
            double worstPerTick = 0.0;
            System.out.println("  --- " + label + " ---");
            for (int t = 0; t <= SHIFT_TIME; t++) {
                int shiftTimer = SHIFT_TIME - t;
                float ease = com.cmhh.haloomnimotive.pack.model.Powertrain.displayEase(shiftTimer);
                double rev = rpm;
                double bandsMoved = Math.abs(rev - prevRev) * (band.length - 1);
                totalBands += bandsMoved;
                if (t > 0) {
                    worstPerTick = Math.max(worstPerTick, bandsMoved);
                }
                System.out.printf("  %3d %10.4f %10.4f %12s %12.2f%s%n",
                        t, ease, rev, "", bandsMoved, t == 0 ? "" : "");
                prevRev = rev;
                rpm += (target - rpm) * ease;
            }
            System.out.printf("  total band crossings: %.2f   worst single tick: %.2f bands%n",
                    totalBands, worstPerTick);
            System.out.printf("  -> one recording hands over every %.1f ticks on average%n",
                    SHIFT_TIME / Math.max(1e-9, totalBands));
            System.out.println();
        }
    }
}
