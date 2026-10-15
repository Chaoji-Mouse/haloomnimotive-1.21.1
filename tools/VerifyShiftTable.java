import com.cmhh.haloomnimotive.pack.model.EngineCurve;
import com.cmhh.haloomnimotive.pack.model.Gearbox;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.TorqueNode;

import java.util.List;

// Checks the 1->2 upshift table the reconstructed docs print, for every shipped gearbox.
// Basis it claims: V8 (idle 800, redline 7000), race tyre radius 0.36.
public class VerifyShiftTable {

    static final double R = 0.36;

    public static void main(String[] a) {
        EngineCurve v8 = new EngineCurve(800, 7000, List.of(
                new TorqueNode(1000, 351), new TorqueNode(4000, 420), new TorqueNode(6500, 330)));

        Object[][] boxes = {
                {"trans_4sp", new double[] {3.4, 2.22, 1.45, 0.95}, 5.26, -6.02},
                {"trans_6sp", new double[] {3.9, 2.88, 2.12, 1.56, 1.15, 0.85}, 5.88, -5.39},
                {"trans_8sp", new double[] {3.8, 3.03, 2.42, 1.93, 1.54, 1.23, 0.98, 0.78}, 6.41, -4.94},
                {"trans_12sp", new double[] {3.5, 3.03, 2.63, 2.27, 1.97, 1.71, 1.48, 1.28, 1.11, 0.96, 0.83, 0.72}, 6.94, -4.56},
        };
        // what the docs print
        String[][] claimed = {
                {"trans_4sp", "53.1", "4571", "2429", "0.653"},
                {"trans_6sp", "41.4", "5169", "1831", "0.737"},
                {"trans_8sp", "39.0", "5582", "1418", "0.797"},
                {"trans_12sp", "39.1", "6060", "940", "0.866"},
        };

        System.out.printf("%-12s %10s %10s %10s %10s   %s%n",
                "gearbox", "1->2 km/h", "rpm after", "rpm lost", "ratio step", "matches docs?");
        for (int i = 0; i < boxes.length; i++) {
            String name = (String) boxes[i][0];
            double[] ratios = (double[]) boxes[i][1];
            double finalDrive = (Double) boxes[i][2];
            List<Double> list = new java.util.ArrayList<>();
            for (double r : ratios) {
                list.add(r);
            }
            Gearbox gb = new Gearbox(list, finalDrive, (Double) boxes[i][3], 10);
            Powertrain pt = new Powertrain(v8, gb, R, null, 1.0);

            double shiftSpeed = pt.speedAtRpm(1, pt.shiftUpRpm()) * 3.6;
            double rpmAfter = pt.rpmAt(pt.speedAtRpm(1, pt.shiftUpRpm()), 2);
            double lost = pt.shiftUpRpm() - rpmAfter;
            double step = ratios[1] / ratios[0];

            boolean ok = Math.abs(shiftSpeed - Double.parseDouble(claimed[i][1])) < 0.15
                    && Math.abs(rpmAfter - Double.parseDouble(claimed[i][2])) < 1.0
                    && Math.abs(lost - Double.parseDouble(claimed[i][3])) < 1.0
                    && Math.abs(step - Double.parseDouble(claimed[i][4])) < 0.001;

            System.out.printf("%-12s %10.1f %10.0f %10.0f %10.3f   %s%n",
                    name, shiftSpeed, rpmAfter, lost, step, ok ? "YES" : "NO  <-- docs wrong");
        }
        System.out.println();
        System.out.println("docs table: 4sp 53.1/4571/2429 (0.653), 6sp 41.4/5169/1831 (0.737),");
        System.out.println("            8sp 39.0/5582/1418 (0.797), 12sp 39.1/6060/940 (0.866)");

        System.out.println();
        System.out.println("--- and the top-speed table (redline in top gear) ---");
        System.out.printf("%-12s %14s %14s%n", "gearbox", "top km/h", "reverse km/h");
        for (Object[] b : boxes) {
            List<Double> list = new java.util.ArrayList<>();
            for (double r : (double[]) b[1]) {
                list.add(r);
            }
            Powertrain pt = new Powertrain(v8, new Gearbox(list, (Double) b[2], (Double) b[3], 10), R, null, 1.0);
            System.out.printf("%-12s %14.1f %14.1f%n", (String) b[0],
                    pt.topSpeedKmh(), pt.reverseTopSpeedMs() * 3.6);
        }
    }
}
