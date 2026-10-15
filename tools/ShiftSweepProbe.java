import com.cmhh.haloomnimotive.pack.model.EngineCurve;
import com.cmhh.haloomnimotive.pack.model.Gearbox;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.TorqueNode;

import java.util.ArrayList;
import java.util.List;

// How fast does the engine mix's rev input sweep during a SHIFT, and how many layer bands does that cross?
//
// The mixer's weights are a tent basis over rev (EngineSoundManager.kernelWeights), so crossing a band means
// handing over between two takes. A shift drops the crank by (1 - ratio step) of the rev range in
// `shift time` ticks, and the display easing (Powertrain.displayEase) spreads that over the window.
public class ShiftSweepProbe {

    record Eng(String name, double idle, double redline, double[][] torque) {
    }

    static final Eng[] ENGINES = {
            new Eng("carengine_v8", 800, 7000, new double[][] {{1000, 351}, {4000, 420}, {6500, 330}}),
            new Eng("carengine_v12", 800, 7300, new double[][] {{1000, 365}, {4500, 560}, {7300, 470}}),
            new Eng("electricmotor", 800, 12000, new double[][] {{1000, 690}, {5000, 900}, {12000, 375}}),
    };

    static final int LAYERS = 11;      // idle + 1..10 + redline, as the shipped v8/v12 pack ships
    static final int SHIFT_TIME = 10;  // trans_6sp `shift time`

    static double[] bands() {
        double[] b = new double[LAYERS + 1];   // +1 because two takes share a band
        int i = 0;
        for (int k = 0; k < LAYERS; k++) {
            b[i++] = k / (double) (LAYERS - 1);
        }
        return b;
    }

    // EngineSoundManager.kernelWeights, distilled: tent over distinct band positions, energy-normalised.
    static float[] weights(double[] distinct, float rev) {
        int n = distinct.length;
        float[] w = new float[n];
        for (int k = 0; k < n; k++) {
            float here = (float) distinct[k];
            if (rev >= here) {
                if (k == n - 1) {
                    w[k] = 1.0F;
                } else {
                    float span = (float) (distinct[k + 1] - here);
                    w[k] = span <= 1e-6F ? 1.0F : Math.max(0.0F, Math.min(1.0F, 1.0F - (rev - here) / span));
                }
            } else {
                if (k == 0) {
                    w[k] = 1.0F;
                } else {
                    float span = (float) (here - distinct[k - 1]);
                    w[k] = span <= 1e-6F ? 1.0F : Math.max(0.0F, Math.min(1.0F, 1.0F - (here - rev) / span));
                }
            }
        }
        float sumSq = 0.0F;
        for (float v : w) {
            sumSq += v * v;
        }
        if (sumSq > 1e-12F) {
            float inv = (float) (1.0 / Math.sqrt(sumSq));
            for (int k = 0; k < n; k++) {
                w[k] *= inv;
            }
        }
        return w;
    }

    public static void main(String[] a) {
        double[] distinct = bands();

        System.out.println("================================================================================");
        System.out.println("THE CRANK DROP ACROSS A 1->2 UPSHIFT (trans_6sp, ratio step 0.738)");
        System.out.println("================================================================================");
        System.out.printf("%-16s %8s %10s %10s %12s %14s%n",
                "engine", "redline", "rpm after", "rpm lost", "% of range", "bands crossed");
        for (Eng e : ENGINES) {
            EngineCurve c = new EngineCurve(e.idle(), e.redline(), nodes(e));
            Gearbox gb = new Gearbox(List.of(3.9, 2.88, 2.12, 1.56, 1.15, 0.85), 5.88, -5.39, SHIFT_TIME);
            Powertrain pt = new Powertrain(c, gb, 0.36, null, 1.0);
            double up = pt.speedAtRpm(1, pt.shiftUpRpm());
            double after = pt.rpmAt(up, 2);
            double span = e.redline() - e.idle();
            double frac = (pt.shiftUpRpm() - after) / span;
            System.out.printf("%-16s %8.0f %10.0f %10.0f %11.1f%% %14.2f%n",
                    e.name(), e.redline(), after, pt.shiftUpRpm() - after, frac * 100,
                    frac * (LAYERS - 1));
        }

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("V12: THE MIX'S REV INPUT, TICK BY TICK THROUGH THE SHIFT");
        System.out.println("================================================================================");
        EngineCurve v12 = new EngineCurve(800, 7300, nodes(ENGINES[1]));
        Gearbox gb = new Gearbox(List.of(3.9, 2.88, 2.12, 1.56, 1.15, 0.85), 5.88, -5.39, SHIFT_TIME);
        Powertrain pt = new Powertrain(v12, gb, 0.36, null, 1.0);

        double start = pt.shiftUpRpm();
        double target = pt.rpmAt(pt.speedAtRpm(1, pt.shiftUpRpm()), 2);
        System.out.printf("displayEase reach: shift time = %d ticks, so 20/%.0f of the drop per tick%n",
                SHIFT_TIME, 20.0 / SHIFT_TIME / 5.0);

        double rpm = start;
        double prevRev = -1;
        int prevLoudest = -1;
        System.out.printf("%5s %10s %9s %10s %12s %30s%n",
                "tick", "rpm", "rev", "band pos", "loudest", "weights (top 3)");
        for (int t = 0; t <= SHIFT_TIME; t++) {
            double rev = (rpm - 800) / (7300 - 800);
            float[] w = weights(distinct, (float) rev);
            int loudest = 0;
            for (int k = 1; k < w.length; k++) {
                if (w[k] > w[loudest]) {
                    loudest = k;
                }
            }
            // top three by weight
            Integer[] idx = new Integer[w.length];
            for (int k = 0; k < w.length; k++) {
                idx[k] = k;
            }
            java.util.Arrays.sort(idx, (x, y) -> Float.compare(w[y], w[x]));
            String top = String.format("b%d=%.2f b%d=%.2f b%d=%.2f",
                    idx[0], w[idx[0]], idx[1], w[idx[1]], idx[2], w[idx[2]]);
            System.out.printf("%5d %10.0f %9.4f %10.4f %12s %30s%s%n",
                    t, rpm, rev, rev * (LAYERS - 1), "b" + loudest, top,
                    (loudest != prevLoudest && prevLoudest >= 0) ? "   <- HAND-OVER" : "");
            prevLoudest = loudest;
            prevRev = rev;

            int shiftTimer = SHIFT_TIME - t;
            float ease = Powertrain.displayEase(shiftTimer);
            rpm += (target - rpm) * ease;
        }
        System.out.println();
        System.out.println("  every row marked HAND-OVER is a switch of which take dominates. At one band");
        System.out.println("  per ~1.3 ticks that is several switches inside half a second - each one a");
        System.out.println("  different recording, at a different playback rate (LayerPitch).");
    }

    static List<TorqueNode> nodes(Eng e) {
        List<TorqueNode> out = new ArrayList<>();
        for (double[] n : e.torque()) {
            out.add(new TorqueNode(n[0], n[1]));
        }
        return out;
    }
}
