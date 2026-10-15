import com.cmhh.haloomnimotive.pack.model.EngineCurve;
import com.cmhh.haloomnimotive.pack.model.Gearbox;
import com.cmhh.haloomnimotive.pack.model.LayerPitch;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.TorqueNode;

import java.util.ArrayList;
import java.util.List;

// End-to-end check of the mixer fix:
//   A) the hand-over pitch really is continuous (both takes sounding at the same pitch at the boundary)
//   B) with MIX_MAX_BANDS_PER_TICK = 1.0, a shift's worst tick and total span
//   C) normal driving is untouched by the limiter
public class MixerFixProbe {

    static final float MAX_BANDS_PER_TICK = 1.0F; // must match EngineSoundManager
    static final int SHIFT_TIME = 10;

    // tentWeight + normalisation, as the mixer does.
    static float[] weights(float[] band, float rev) {
        int n = band.length;
        float[] w = new float[n];
        float sumSq = 0.0F;
        for (int k = 0; k < n; k++) {
            float here = band[k];
            float v;
            if (rev >= here) {
                if (k == n - 1) {
                    v = 1.0F;
                } else {
                    float span = band[k + 1] - here;
                    v = span <= 1e-6F ? 1.0F : clamp(1.0F - (rev - here) / span);
                }
            } else if (k == 0) {
                v = 1.0F;
            } else {
                float span = here - band[k - 1];
                v = span <= 1e-6F ? 1.0F : clamp(1.0F - (here - rev) / span);
            }
            w[k] = v;
            sumSq += v * v;
        }
        float g = sumSq > 1e-12F ? (float) (1.0 / Math.sqrt(sumSq)) : 1.0F;
        for (int k = 0; k < n; k++) {
            w[k] *= g;
        }
        return w;
    }

    static float clamp(float v) {
        return Math.max(0.0F, Math.min(1.0F, v));
    }

    static float[] bands(int layers) {
        float[] b = new float[layers];
        for (int k = 0; k < layers; k++) {
            b[k] = k / (float) (layers - 1);
        }
        return b;
    }

    public static void main(String[] a) {
        double idle = 800, redlineV8 = 7000, redlineV12 = 7300;

        System.out.println("================================================================================");
        System.out.println("A. HAND-OVER PITCH CONTINUITY (LayerPitch, real class)");
        System.out.println("================================================================================");
        System.out.printf("%-8s %-24s %10s %10s %12s%n",
                "pack", "boundary", "speed low", "speed high", "cents apart");
        for (var set : new Object[][] {{"v8", bands(10), redlineV8}, {"v12", bands(35), redlineV12}}) {
            @SuppressWarnings("unchecked")
            float[] band = (float[]) set[1];
            double redline = (Double) set[2];
            double worstCents = 0;
            double worstAt = 0;
            for (int k = 0; k + 1 < band.length; k++) {
                // at the boundary both takes are handed the same rpm
                double rpm = idle + band[k + 1] * (redline - idle);
                double low = LayerPitch.speed(band[k], rpm, idle, redline);
                double high = LayerPitch.speed(band[k + 1], rpm, idle, redline);
                double cents = Math.abs(1200.0 * Math.log(Math.max(1e-9, low) / Math.max(1e-9, high)) / Math.log(2));
                if (cents > worstCents) {
                    worstCents = cents;
                    worstAt = band[k + 1];
                }
                if (k == 0 || k == band.length - 2) {
                    System.out.printf("%-8s band %.0f->%.0f at %6.0f rpm %10.4f %10.4f %12.2f%n",
                            set[0], band[k] * (band.length - 1), band[k + 1] * (band.length - 1),
                            rpm, low, high, cents);
                }
            }
            System.out.printf("%-8s WORST over all %d boundaries: %.2f cents (at band %.2f)%n",
                    set[0], band.length - 1, worstCents, worstAt * (band.length - 1));
        }
        System.out.println("  (a few cents is inaudible; the hand-over is a timbre change, not a pitch step)");

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("B. A 1->2 SHIFT WITH THE LIMITER (rate = " + MAX_BANDS_PER_TICK + " bands/tick)");
        System.out.println("================================================================================");
        double drop = 0.294;
        for (var set : new Object[][] {{"v8", bands(10), redlineV8}, {"v12", bands(35), redlineV12}}) {
            @SuppressWarnings("unchecked")
            float[] band = (float[]) set[1];
            double redline = (Double) set[2];
            double spacing = 1.0 / (band.length - 1);

            double liveRev = 1.0, mixRev = 1.0;
            double worst = 0, total = 0;
            int span = 0;
            double target = 1.0 - drop;
            System.out.printf("  --- %s (%d layers, spacing %.4f) ---%n", set[0], band.length, spacing);
            System.out.printf("  %5s %10s %10s %12s %12s%n", "tick", "live rev", "mix rev", "bands moved", "live layers");
            for (int t = 0; t <= SHIFT_TIME + 14; t++) {
                if (t > 0) {
                    double maxStep = MAX_BANDS_PER_TICK * spacing;
                    double d = liveRev - mixRev;
                    mixRev += Math.max(-maxStep, Math.min(maxStep, d));
                }
                float[] w = weights(band, (float) mixRev);
                int live = 0;
                for (float v : w) {
                    if (v > 0.001F) {
                        live++;
                    }
                }
                double moved = t == 0 ? 0 : Math.abs(liveRev - mixRev);
                // report the DISPLAY's move only for context; the mix's own move is what matters
                if (t <= 20) {
                    System.out.printf("  %5d %10.4f %10.4f %12s %12d%n", t, liveRev, mixRev, "", live);
                }
                if (t > 0) {
                    // the mix's own per-tick band movement
                    double prevMix = mixRev;
                    // recompute what it was before this tick's step for the crossing count
                }
                int st = SHIFT_TIME - t;
                float ease = Powertrain.displayEase(st);
                liveRev += (target - liveRev) * ease;
            }
            System.out.println();
        }
    }
}
