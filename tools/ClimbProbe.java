import com.cmhh.haloomnimotive.pack.model.EngineCurve;
import com.cmhh.haloomnimotive.pack.model.Gearbox;
import com.cmhh.haloomnimotive.pack.model.GradePhysics;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.TorqueNode;

import java.util.List;

// Headless probe over the REAL GradePhysics + Powertrain (no Minecraft dependency): prints the two
// climb ceilings (grip vs drive) plus the top speed for the shipped combinations. `a_start` is the
// thrust from geared idle torque (a standing start); `a_peak` is the peak-torque figure the design desk
// uses. The heavy gearbox cases answer "would trans_heavy be an upgrade on a light vehicle?".
//
// Compile against the built classes (JDK 21):
//   javac -cp build/classes/java/main -d %TEMP%\climb tools/ClimbProbe.java
//   java  -cp build/classes/java/main;%TEMP%\climb ClimbProbe
public class ClimbProbe {

    // Engine curves copied from data/attachments/engine/*.json (peak torque matters here).
    static final EngineCurve V8 = new EngineCurve(800, 7000, List.of(
            new TorqueNode(1000, 351), new TorqueNode(4000, 420), new TorqueNode(6500, 330)));
    static final EngineCurve DIESEL_V12 = new EngineCurve(800, 5300, List.of(
            new TorqueNode(1000, 365), new TorqueNode(1800, 1050), new TorqueNode(5300, 640)));
    // m808's heavy diesel (data/attachments/engine/heavy_dieselengine_v12.json).
    static final EngineCurve HEAVY_DIESEL = new EngineCurve(650, 4800, List.of(
            new TorqueNode(650, 1200), new TorqueNode(1100, 2300), new TorqueNode(1600, 2500),
            new TorqueNode(2400, 2400), new TorqueNode(3400, 1900), new TorqueNode(4800, 1100)));
    static final EngineCurve L4 = new EngineCurve(800, 5800, List.of(
            new TorqueNode(1000, 170), new TorqueNode(3400, 210), new TorqueNode(5800, 165)));

    // Gearboxes from data/attachments/transmission/*.json.
    static final Gearbox TRANS_6SP = new Gearbox(List.of(3.9, 2.88, 2.12, 1.56, 1.15, 0.85), 5.88, -5.39, 10);
    static final Gearbox TRANS_HEAVY = new Gearbox(List.of(10.0, 6.33, 4.01, 2.54, 1.61, 1.02, 0.645, 0.407), 20.0, -5.0, 1);

    record Case(String name, EngineCurve engine, Gearbox gearbox, double wheelRadius,
                double efficiency, double mass, double grip) {
    }

    public static void main(String[] a) {
        // Masses include the driven chassis + 4 offroad tyres (4 x 30) + engine + gearbox.
        List<Case> cases = List.of(
                new Case("m12 + V8 + 6sp (eff 1)", V8, TRANS_6SP, 0.35, 1.0, 2760, 0.8),
                new Case("m12 + L4 + 6sp (eff 1)", L4, TRANS_6SP, 0.35, 1.0, 2690, 0.8),
                new Case("m12 + V8 + 6sp (eff 0.7)", V8, TRANS_6SP, 0.35, 0.7, 2760, 0.8),
                new Case("m12 + V8 + heavy (eff 1)", V8, TRANS_HEAVY, 0.35, 1.0, 3565, 0.8),
                new Case("m12 + L4 + heavy (eff 1)", L4, TRANS_HEAVY, 0.35, 1.0, 3495, 0.8),
                new Case("m274 + V8 + 6sp (eff 0.7)", V8, TRANS_6SP, 0.35, 0.7, 465, 0.8),
                new Case("m274 + V8 + heavy (eff 0.7)", V8, TRANS_HEAVY, 0.35, 0.7, 1270, 0.8),
                // m808: 60000 + 4 x 1100 track + engine + gearbox mass.
                new Case("m808 + diesel + 6sp (eff 3)", DIESEL_V12, TRANS_6SP, 0.45, 3.0, 64975, 1.0),
                new Case("m808 + diesel + heavy (eff 3)", DIESEL_V12, TRANS_HEAVY, 0.45, 3.0, 65780, 1.0),
                new Case("m808 + diesel + heavy (eff 1)", DIESEL_V12, TRANS_HEAVY, 0.45, 1.0, 65780, 1.0),
                // Current m808: heavy diesel V12 + trans_heavy, chassis engine efficiency = 5.
                new Case("m808 + heavy diesel + heavy (eff 5)", HEAVY_DIESEL, TRANS_HEAVY, 0.45, 5.0, 66700, 1.0),
                new Case("m808 + heavy diesel + heavy (eff 1)", HEAVY_DIESEL, TRANS_HEAVY, 0.45, 1.0, 66700, 1.0));

        System.out.printf("%-32s %8s %8s %8s %9s %9s %8s%n",
                "case", "a_start", "a_peak", "grip", "climbPk", "climbSt", "topKmh");
        for (Case c : cases) {
            Powertrain pt = new Powertrain(c.engine(), c.gearbox(), c.wheelRadius(), null, c.efficiency());
            double launch = pt.driveAccel(0.0, 1, c.mass(), 0.0);
            double peak = pt.maxDriveAccel(c.mass());
            double gripMax = GradePhysics.climbableGradeDeg(c.grip());
            double climbPeak = GradePhysics.maxClimbGradeDeg(c.grip(), peak, c.mass());
            double climbStart = GradePhysics.maxClimbGradeDeg(c.grip(), launch, c.mass());
            System.out.printf("%-32s %8.2f %8.2f %7.1f  %8.1f  %8.1f  %7.1f%n",
                    c.name(), launch, peak, gripMax, climbPeak, climbStart, pt.topSpeedKmh());
        }
    }
}
