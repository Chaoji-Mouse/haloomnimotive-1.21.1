import com.cmhh.haloomnimotive.pack.model.LayerPitch;

// Is LayerPitch actually continuous at a hand-over, as it claims?
//
// The claim: at the boundary the two takes are handed the same rpm and "the two corrections meet in the
// middle", so they sound at the same pitch and the crossfade is a timbre change only.
//
// Checked with the REAL class. If the correction is a UNIFORM LADDER RATIO nu_k1/nu_k it can only meet in the
// middle if the ladder is geometric; nu_k = idle + band*(redline-idle) is arithmetic.
public class PitchContinuityProbe {

    // What the pitch WOULD be if each layer's playback speed were blended with the mixer's own band weights
    // (the alternative fix): the crossfaded sounding pitch.
    static double cents(double a, double b) {
        return Math.abs(1200.0 * Math.log(Math.max(1e-9, a) / Math.max(1e-9, b)) / Math.log(2));
    }

    public static void main(String[] a) {
        for (var set : new Object[][] {
                {"carengine_v8  (10 layers)", 800.0, 7000.0, 10},
                {"carengine_v12 (35 layers)", 800.0, 7300.0, 35}}) {
            String name = (String) set[0];
            double idle = (Double) set[1];
            double redline = (Double) set[2];
            int layers = (Integer) set[3];

            System.out.println("================================================================================");
            System.out.println(name + "   idle=" + (int) idle + "  redline=" + (int) redline
                    + "  layers=" + layers);
            System.out.println("================================================================================");

            float[] band = new float[layers];
            for (int k = 0; k < layers; k++) {
                band[k] = k / (float) (layers - 1);
            }

            // --- the worst pitch disagreement at a hand-over, with the CURRENT nominal ---
            double worst = 0;
            double worstBand = 0;
            System.out.printf("%12s %12s %12s %12s %14s%n",
                    "boundary", "rpm", "speed low", "speed high", "cents apart");
            for (int k = 0; k + 1 < layers; k++) {
                double rpm = idle + band[k + 1] * (redline - idle); // arithmetic midpoint
                double low = LayerPitch.speed(band[k], rpm, idle, redline);
                double high = LayerPitch.speed(band[k + 1], rpm, idle, redline);
                double c = cents(low, high);
                if (c > worst) {
                    worst = c;
                    worstBand = band[k + 1] * (layers - 1);
                }
                if (k < 3 || k == layers - 2) {
                    System.out.printf("%12s %12.0f %12.4f %12.4f %14.1f%n",
                            String.format("%d->%d", k, k + 1), rpm, low, high, c);
                }
            }
            System.out.printf("  WORST pitch disagreement at a hand-over: %.1f cents (band %.0f)%n%n",
                    worst, worstBand);

            // --- how far each take is ever resampled from its own recording, with the current nominal ---
            double maxDetune = 0;
            for (int k = 0; k < layers; k++) {
                // worst case is at an edge of the take's own band
                for (double f : new double[] {0, 1}) {
                    double b = Math.max(0, Math.min(1, band[k] + (f - 0.5) * 2 * (1.0 / (layers - 1)) / 2));
                    double rpm = idle + b * (redline - idle);
                    double sp = LayerPitch.speed(band[k], rpm, idle, redline);
                    maxDetune = Math.max(maxDetune, cents(sp, 1.0));
                }
            }
            System.out.printf("  most any take is ever resampled from its own recording: %.0f cents"
                    + " (%.3fx)%n%n", maxDetune, Math.pow(2, maxDetune / 1200.0));

            // --- the SAME two numbers for a GEOMETRIC ladder (the candidate fix) ---
            System.out.println("  --- candidate: geometric ladder, nominal_k = idle * (redline/idle)^band ---");
            double geoWorst = 0;
            for (int k = 0; k + 1 < layers; k++) {
                // geometric midpoint between the two bands
                double nu_k = idle * Math.pow(redline / idle, band[k]);
                double nu_k1 = idle * Math.pow(redline / idle, band[k + 1]);
                double rpm = Math.sqrt(nu_k * nu_k1); // the rpm where both takes agree
                double low = rpm / nu_k;
                double high = rpm / nu_k1;
                geoWorst = Math.max(geoWorst, cents(low, high));
            }
            double geoMaxDetune = 0;
            for (int k = 0; k < layers; k++) {
                double nu = idle * Math.pow(redline / idle, band[k]);
                double edge = 1.0 / (layers - 1);
                double bEdge = band[k] + edge / 2;
                double rpmEdge = idle * Math.pow(redline / idle, Math.min(1.0, bEdge));
                geoMaxDetune = Math.max(geoMaxDetune, cents(rpmEdge / nu, 1.0));
            }
            System.out.printf("  geometric ladder: worst disagreement %.1f cents,"
                            + " most resampled %.0f cents (%.3fx)%n",
                    geoWorst, geoMaxDetune, Math.pow(2, geoMaxDetune / 1200.0));
            System.out.println();
        }

        System.out.println("================================================================================");
        System.out.println("WHY THE CURRENT ONE CANNOT MEET IN THE MIDDLE");
        System.out.println("================================================================================");
        System.out.println("  A uniform band ladder means layer k is recorded at nu_k and layer k+1 at nu_k1.");
        System.out.println("  A crossfade at a single rpm sounds clean only where rpm/nu_k == rpm/nu_k1, i.e.");
        System.out.println("  never (that needs nu_k == nu_k1). The two corrections are equal only if the ladder");
        System.out.println("  advances by a constant RATIO, so that the boundary rpm is the GEOMETRIC mean.");
        System.out.println("  nu_k = idle + band*(redline-idle) advances by a constant DIFFERENCE instead, so the");
        System.out.println("  disagreement is largest low down - exactly where a V12 has the most layers packed in.");
    }
}
