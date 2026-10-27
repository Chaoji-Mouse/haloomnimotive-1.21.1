import com.cmhh.haloomnimotive.pack.model.EngineCurve;
import com.cmhh.haloomnimotive.pack.model.Gearbox;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.TorqueNode;

import java.util.List;

// Reverse-range probe: verifies that trans_heavy's three reverse ratios are selected by speed, that the
// top reverse is the tallest gear (not the creeper), and the rpm/thrust at each step. Compile/run with
// the JDK 21 javac/java after `gradlew build` (same as ClimbProbe/ShiftClimbProbe).
public final class ReverseProbe {
    static final EngineCurve DIESEL = new EngineCurve(650, 4800, List.of(
            new TorqueNode(650, 1200), new TorqueNode(1100, 2300), new TorqueNode(1600, 2500),
            new TorqueNode(2400, 2400), new TorqueNode(3400, 1900), new TorqueNode(4800, 1100)));
    static final Gearbox HEAVY = new Gearbox(
            List.of(10.0, 6.33, 4.01, 2.54, 1.61, 1.02, 0.645, 0.407),
            20.0, -10.0, 1, List.of(-10.0, -3.7, -1.35));

    public static void main(String[] args) {
        Powertrain pt = new Powertrain(DIESEL, HEAVY, 0.45, null, 1.0);
        System.out.printf("reverse gears=%d  top=%.2f km/h  shiftUp=%.0f rpm%n",
                pt.reverseGearCount(), pt.reverseTopSpeedMs() * 3.6, pt.shiftUpRpm());
        for (double v : new double[] {0.0, 0.5, 1.0, 2.0, 3.0, 5.0, 10.0, 16.0}) {
            int g = pt.reverseGearFor(v);
            System.out.printf("  v=%5.1f m/s -> R%d  rpm=%5.0f  a=%5.2f m/s2%n",
                    v, g, pt.rpmReverse(v, g), pt.driveAccelReverse(v, 66700.0, 0.0, g));
        }
    }
}
