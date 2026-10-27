import com.cmhh.haloomnimotive.pack.model.EngineCurve;
import com.cmhh.haloomnimotive.pack.model.Gearbox;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.TorqueNode;

import java.util.List;

// Headless simulation of the m808 climbing a slope with the REAL Powertrain, replicating
// VehicleWheelEntity's updateGear (including the load-aware upshift hold / immediate downshift) and the
// W-throttle + grade + traction-limit integration. Prints speed/gear every 0.5 s, so a shift-induced
// stall (the thing that made the tank "garbage" on a hill) is visible as speed falling back to 0 while
// the throttle is held.
//
// Compile (JDK 21, after `gradlew build`):
//   javac -cp build/classes/java/main -d %TEMP%\climb tools/ShiftClimbProbe.java
//   java  -cp build/classes/java/main;%TEMP%\climb ShiftClimbProbe
public class ShiftClimbProbe {

    static final double DT = 0.05;
    static final double G = 9.81;
    static final double MASS = 66700.0;      // m808 + track_std + diesel V12 + trans_heavy
    static final double GRIP = 1.0;          // track_std maximum lateral g
    static final double LONG_GRIP = 1.3;     // VehicleWheelEntity.TRACK_LONGITUDINAL_GRIP_SCALE
    static final double SLIP_FRACTION = 0.75;
    static final double REF_MASS = 3000.0;
    static final int COOLDOWN = 11;          // GEAR_SHIFT_COOLDOWN_TICKS
    static final int DOWN_HOLD = 21;         // GEAR_DOWNSHIFT_HOLD_TICKS

    static final EngineCurve DIESEL = new EngineCurve(650, 4800, List.of(
            new TorqueNode(650, 1200), new TorqueNode(1100, 2300), new TorqueNode(1600, 2500),
            new TorqueNode(2400, 2400), new TorqueNode(3400, 1900), new TorqueNode(4800, 1100)));
    static final Gearbox HEAVY = new Gearbox(List.of(10.0, 6.33, 4.01, 2.54, 1.61, 1.02, 0.645, 0.407), 20.0, -5.0, 1);

    static final class Box {
        final Powertrain pt = new Powertrain(DIESEL, HEAVY, 0.45, null, 1.0);
        double speed;
        int gear = 1, shiftTimer, cooldown, cooldownDir, downHold;

        double grade(double deg) {
            double rad = Math.toRadians(deg);
            double crr = 0.02 * GRIP * (REF_MASS / MASS);
            return G * (Math.tan(rad) + crr / Math.cos(rad));
        }

        // One tick; returns whether the tires are spinning.
        boolean tick(double deg) {
            double grade = grade(deg);
            if (shiftTimer > 0) shiftTimer--;
            if (cooldown > 0) {
                cooldown--;
                if (cooldown == 0) cooldownDir = 0;
            }
            int next = pt.gearFor(speed);
            if (next != gear) {
                int direction = Integer.signum(next - gear);
                boolean downshift = direction < 0;
                boolean currentHolds = grade <= 0.0
                        || pt.driveAccel(speed, gear, MASS, 0.0) >= grade;
                if (!downshift && grade > 0.0
                        && pt.driveAccel(speed, next, MASS, 0.0) < grade) {
                    downHold = 0; // load-aware: hold this gear
                } else {
                    if (downshift) downHold++; else downHold = 0;
                    boolean blockedByCooldown = cooldown > 0 && direction == cooldownDir && currentHolds;
                    boolean blockedByHold = downshift && currentHolds && downHold < DOWN_HOLD;
                    if (!blockedByCooldown && !blockedByHold) {
                        gear = Math.max(1, Math.min(pt.gearCount(), next));
                        shiftTimer = 1;
                        downHold = 0;
                        cooldownDir = -direction;
                        cooldown = COOLDOWN;
                    }
                }
            } else {
                downHold = 0;
            }
            double drive = pt.driveAccel(speed, gear, MASS, 0.0);
            if (shiftTimer > 0) drive = 0.0;
            double limit = GRIP * G * LONG_GRIP * Math.cos(Math.toRadians(deg));
            double demanded = drive + Math.max(0.0, grade);
            boolean spin = demanded > limit;
            if (spin) drive = Math.min(drive, limit * SLIP_FRACTION);
            speed = Math.max(0.0, speed + (drive - grade) * DT);
            return spin;
        }
    }

    public static void main(String[] a) {
        for (double deg : new double[] {20, 25, 30, 35, 37}) {
            Box b = new Box();
            System.out.printf("%n=== %.0f° grade (start from rest, W held) ===%n", deg);
            for (int tick = 0; tick <= 20 * 12; tick++) {
                boolean spin = b.tick(deg);
                if (tick % 10 == 0) {
                    System.out.printf("  t=%4.1fs  v=%5.2f m/s  gear=%d  %s%n",
                            tick * DT, b.speed, b.gear, spin ? "spin" : "");
                }
            }
            System.out.printf("  final: v=%.2f m/s (%.1f km/h), gear=%d%n", b.speed, b.speed * 3.6, b.gear);
        }
    }
}
