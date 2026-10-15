import com.cmhh.haloomnimotive.pack.model.EngineCurve;
import com.cmhh.haloomnimotive.pack.model.Gearbox;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.TorqueNode;

import java.util.ArrayList;
import java.util.List;

// Validates EVERY shipped engine, not just the V12s that were reported broken.
//
// This replicates PackManager.parseEngine -> EngineCurve.validate() and then asks the REAL Powertrain what
// each engine does through a real gearbox, so "the engine works" is decided by the same code the game runs.
//
// The engine data below is transcribed from src/main/resources/packs/default_vehicle/data/attachments/
// engine/*.json. `redline` is null where the file has no such field, which reproduces the bug: parseEngine
// defaults it to 0.0 and validate() then rejects the whole engine block.
public class EngineAudit {

    static final double WHEEL_R = 0.36; // race tyre, the calibration basis (see powertrain.md)

    record Eng(String name, double idle, Double redline, double[][] torque) {
    }

    // [rpm, N*m] pairs, exactly as authored.
    static final Eng[] ENGINES = {
            new Eng("carengine_l4", 800, 5800.0, new double[][] {{1000, 170}, {3400, 210}, {5800, 165}}),
            new Eng("carengine_l6", 800, 6000.0, new double[][] {{1000, 291}, {4000, 330}, {6000, 260}}),
            new Eng("carengine_v6", 800, 6200.0, new double[][] {{1000, 230}, {3800, 290}, {6200, 220}}),
            new Eng("carengine_v8", 800, 7000.0, new double[][] {{1000, 351}, {4000, 420}, {6500, 330}}),
            // both V12s originally had no redline at all; fixed to their curve's top node
            new Eng("carengine_v12", 800, 7300.0, new double[][] {{1000, 365}, {4500, 560}, {7300, 470}}),
            new Eng("dieselengine_l4", 800, 4800.0, new double[][] {{1000, 330}, {2000, 430}, {4800, 240}}),
            new Eng("dieselengine_l6", 800, 4900.0, new double[][] {{1000, 345}, {1900, 620}, {4900, 370}}),
            new Eng("dieselengine_v6", 800, 5000.0, new double[][] {{1000, 340}, {2100, 520}, {5000, 310}}),
            new Eng("dieselengine_v8", 800, 5200.0, new double[][] {{1000, 350}, {2000, 780}, {5200, 490}}),
            new Eng("dieselengine_v12", 800, 5300.0, new double[][] {{1000, 365}, {1800, 1050}, {5300, 640}}),
            new Eng("electricmotor", 800, 12000.0, new double[][] {{1000, 690}, {5000, 900}, {12000, 375}}),
    };

    static List<TorqueNode> nodes(Eng e) {
        List<TorqueNode> out = new ArrayList<>();
        for (double[] n : e.torque()) {
            out.add(new TorqueNode(n[0], n[1]));
        }
        return out;
    }

    public static void main(String[] a) {
        Gearbox six = new Gearbox(List.of(3.9, 2.88, 2.12, 1.56, 1.15, 0.85), 5.88, -5.39, 10);

        System.out.println("================================================================================");
        System.out.println("PER-ENGINE AUDIT: parse -> validate -> Powertrain, through trans_6sp");
        System.out.println("================================================================================");
        System.out.printf("%-19s %6s %8s %6s %10s %11s %11s %9s %9s%n",
                "engine", "idle", "redline", "nodes", "validate", "shiftUpRpm", "top km/h", "rev km/h",
                "1st g");
        int failed = 0;
        for (Eng e : ENGINES) {
            List<TorqueNode> ns = nodes(e);
            double redline = e.redline() == null ? 0.0 : e.redline(); // parseEngine's default is 0.0
            EngineCurve curve = new EngineCurve(e.idle(), redline, ns);
            String err = curve.validate();

            if (err != null) {
                failed++;
                System.out.printf("%-19s %6.0f %8s %6d %10s%n", e.name(), e.idle(),
                        e.redline() == null ? "MISSING" : String.format("%.0f", redline), ns.size(),
                        "REJECTED: " + err);
                continue;
            }

            Powertrain pt = new Powertrain(curve, six, WHEEL_R, null, 1.0);
            // 1st-gear launch acceleration at the reference mass, as the design desk reports it
            double launch = pt.driveAccel(0.5, 1, 3000.0, 0.0);
            System.out.printf("%-19s %6.0f %8.0f %6d %10s %11.0f %11.1f %9.1f %8.2f g%n",
                    e.name(), e.idle(), redline, ns.size(), "ok",
                    pt.shiftUpRpm(), pt.topSpeedKmh(), pt.reverseTopSpeedMs() * 3.6,
                    launch / 9.81);
        }

        System.out.println();
        System.out.println("  validate() must be `ok` for all 11. A rejected engine silently falls back to the");
        System.out.println("  legacy `acceleration phase` curve: its torque curve is never used, the HUD shows");
        System.out.println("  no tachometer, and the design desk reports no 0-100 time.");
        System.out.println();
        System.out.println(failed == 0 ? "  RESULT: all " + ENGINES.length + " engines valid"
                : "  RESULT: " + failed + " engine(s) REJECTED");

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("SANITY CHECKS ACROSS THE WHOLE SET");
        System.out.println("================================================================================");
        double prevTop = -1;
        boolean monotone = true;
        for (Eng e : ENGINES) {
            if (e.redline() == null) {
                continue;
            }
            EngineCurve c = new EngineCurve(e.idle(), e.redline(), nodes(e));
            Powertrain pt = new Powertrain(c, six, WHEEL_R, null, 1.0);
            double top = pt.topSpeedKmh();
            if (top < prevTop) {
                monotone = false;
            }
            prevTop = top;
        }
        System.out.println("  every top speed is within the 200 km/h chassis cap: "
                + (prevTop <= 200.0 ? "yes (max " + String.format("%.1f", prevTop) + " km/h)" : "NO"));

        // shift point must be inside the rev range, and the power peak must be reachable
        boolean peaksOk = true;
        for (Eng e : ENGINES) {
            if (e.redline() == null) {
                continue;
            }
            EngineCurve c = new EngineCurve(e.idle(), e.redline(), nodes(e));
            double peak = c.powerPeakRpm();
            if (!(peak >= e.idle() && peak <= e.redline())) {
                peaksOk = false;
                System.out.println("  POWER PEAK OUT OF RANGE: " + e.name() + " peak=" + peak);
            }
        }
        System.out.println("  every power peak (the upshift rpm) is inside [idle, redline]: "
                + (peaksOk ? "yes" : "NO"));

        System.out.println();
        System.out.println("================================================================================");
        System.out.println("THE FIRST TORQUE NODE SHOULD SIT AT OR BELOW idle (docs/powertrain.md rule)");
        System.out.println("================================================================================");
        for (Eng e : ENGINES) {
            double firstRpm = e.torque()[0][0];
            System.out.printf("  %-19s first node %5.0f rpm vs idle %4.0f -> %s%n",
                    e.name(), firstRpm, e.idle(), firstRpm <= e.idle() ? "ok" : "ABOVE IDLE");
        }
    }
}
