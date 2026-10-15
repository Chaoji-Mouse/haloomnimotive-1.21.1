import com.cmhh.haloomnimotive.pack.model.EngineCurve;
import com.cmhh.haloomnimotive.pack.model.Gearbox;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.TorqueNode;

import java.util.List;

// Independent check of the numbers the reconstructed docs assert, using the REAL Powertrain class.
// Data: carengine_v8 (idle 800, torque 351/420/330 at 1000/4000/6500) + trans_6sp (3.9..0.85, final 5.88)
// + wheel_offroad (radius 0.35).
public class VerifyDocNumbers {

    public static void main(String[] a) {
        EngineCurve v8 = new EngineCurve(800, 7000, List.of(
                new TorqueNode(1000, 351), new TorqueNode(4000, 420), new TorqueNode(6500, 330)));
        Gearbox t6 = new Gearbox(List.of(3.9, 2.88, 2.12, 1.56, 1.15, 0.85), 5.88, -5.39, 10);
        Powertrain pt = new Powertrain(v8, t6, 0.35, null, 1.0);

        System.out.println("upshift rpm (power peak, clamped to redline) = " + pt.shiftUpRpm());
        System.out.println("top speed = " + String.format("%.2f m/s = %.1f km/h", pt.topSpeedMs(), pt.topSpeedKmh()));
        System.out.println("reverse top = " + String.format("%.2f m/s = %.1f km/h",
                pt.reverseTopSpeedMs(), pt.reverseTopSpeedMs() * 3.6));
        System.out.println();
        System.out.printf("%-14s %10s %10s %14s%n", "gear", "shift km/h", "rpm entry", "rpm after up");
        for (int g = 1; g <= t6.gearCount(); g++) {
            double shiftSpeed = pt.speedAtRpm(g, pt.shiftUpRpm());
            double rpmHere = pt.rpmAt(shiftSpeed, g);
            double rpmNext = g < t6.gearCount() ? pt.rpmAt(shiftSpeed, g + 1) : Double.NaN;
            System.out.printf("  %d -> %-8s %10.1f %10.0f %14s%n",
                    g, g < t6.gearCount() ? String.valueOf(g + 1) : "-",
                    shiftSpeed * 3.6, rpmHere,
                    Double.isNaN(rpmNext) ? "-" : String.format("%.0f", rpmNext));
        }
        System.out.println();
        System.out.println("The docs claim the V8 + 6sp upshifts at 41.4 / 56.1 / 76.2 / 103.6 / 140.5 km/h");
        System.out.println("(those figures came from the ORIGINAL doc, measured with R = 0.36).");
        System.out.println("With the offroad tyre actually fitted (R = 0.35) the real figures are above -");
        System.out.println("a smaller radius is a shorter final drive, so every shift speed scales down.");
        System.out.println();
        System.out.println("The docs also claim the 1->2 shift drops 7000 -> 5169 rpm: got "
                + String.format("%.0f", pt.rpmAt(pt.speedAtRpm(1, pt.shiftUpRpm()), 2)) + " rpm.");
    }
}
