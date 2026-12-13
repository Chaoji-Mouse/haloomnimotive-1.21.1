import com.cmhh.haloomnimotive.pack.model.EngineCurve;
import com.cmhh.haloomnimotive.pack.model.Gearbox;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.TorqueNode;

import java.util.ArrayList;
import java.util.List;

// Prints the two HUD shift-mark bands per gear: the last 5% below the UPSHIFT rpm ("+") and the 5% just
// above the DOWNSHIFT rpm ("-"). VehicleWheelEntity.getShiftDownRpm computes
//
//     downshiftRpm = shiftUpRpm * ratio(gear) / ratio(gear - 1)
//
// which is the rpm the CURRENT gear shows at the road speed where the box drops a gear. This probe shows
// that the two bands never overlap and that they land where the driver expects them (in km/h).
public class ShiftMarkProbe {

    static final double BAND = 0.05;        // HaloOmniMotiveClient.SHIFT_MARK_BAND
    static final double WHEEL_R = 0.35;

    static Powertrain v8() {
        List<TorqueNode> n = new ArrayList<>();
        n.add(new TorqueNode(1000, 351));
        n.add(new TorqueNode(4000, 420));
        n.add(new TorqueNode(4944, 386));
        List<Double> g = new ArrayList<>(List.of(3.80, 3.10, 2.40, 1.85, 1.55, 1.28, 1.05, 0.82));
        return new Powertrain(new EngineCurve(800, 4944, n), new Gearbox(g, 6.41, -4.80, 10), WHEEL_R, null, 1.0);
    }

    static Powertrain diesel() {
        List<TorqueNode> n = new ArrayList<>();
        n.add(new TorqueNode(1000, 350));
        n.add(new TorqueNode(2000, 780));
        n.add(new TorqueNode(3673, 628.4));
        List<Double> g = new ArrayList<>(List.of(3.50, 3.03, 2.63, 2.27, 1.97, 1.71, 1.48, 1.28, 1.11, 0.96, 0.83, 0.72));
        return new Powertrain(new EngineCurve(800, 3673, n), new Gearbox(g, 6.94, -4.56, 10), WHEEL_R, null, 1.0);
    }

    static double downshiftRpm(Powertrain p, int gear) {
        if (gear <= 1) {
            return 0.0;
        }
        double here = p.gearbox().totalRatio(gear);
        double below = p.gearbox().totalRatio(gear - 1);
        return p.shiftUpRpm() * here / below;
    }

    static void table(String name, Powertrain p) {
        System.out.println("================================================================================");
        System.out.printf("%s: shiftUp %.0f rpm, redline %.0f rpm%n", name, p.shiftUpRpm(), p.redline());
        System.out.println("================================================================================");
        System.out.printf("%5s %10s %10s %10s %10s %16s %16s %s%n",
                "gear", "up km/h", "down km/h", "up rpm", "down rpm", "'+' rpm band", "'-' rpm band", "overlap?");
        for (int g = 1; g <= p.gearCount(); g++) {
            double up = p.shiftUpRpm();
            double down = downshiftRpm(p, g);
            double upSpeed = p.speedAtRpm(g, up) * 3.6;
            double downSpeed = down > 0.0 ? p.speedAtRpm(g, down) * 3.6 : 0.0;
            double plusFrom = up * (1.0 - BAND);
            double plusTo = up * (1.0 + BAND);
            double minusTo = down * (1.0 + BAND);
            String overlap = down <= 0.0 ? "-" : (minusTo >= plusFrom ? "YES (bands meet)" : "no");
            System.out.printf("%5d %10.1f %10s %10.0f %10s %16s %16s %s%n",
                    g, upSpeed, down > 0.0 ? String.format("%.1f", downSpeed) : "-",
                    up, down > 0.0 ? String.format("%.0f", down) : "-",
                    String.format("%.0f..%.0f", plusFrom, plusTo),
                    down > 0.0 ? String.format("%.0f..%.0f", down, minusTo) : "-",
                    overlap);
        }
        System.out.println();
    }

    public static void main(String[] args) {
        table("carengine_v8 + trans_8sp", v8());
        table("dieselengine_v8 + trans_12sp", diesel());
        System.out.println("The mark is drawn from the DISPLAYED (partial-tick interpolated) rpm, so it appears and");
        System.out.println("disappears with the needle rather than stepping at 20 Hz.");
    }
}
