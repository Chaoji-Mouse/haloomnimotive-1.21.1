// Verifies the engine `startup time` (ticks): while cranking there is no torque, no rpm and no loop audio,
// and the ignition one-shot plays exactly once per mount.
//
// Replicates VehicleWheelEntity.updateEngineStart / isEngineRunning / forwardDriveAccel, plus the phase logic
// in EngineSoundManager (ignition fires on the mount; loops only once the engine runs).
public class StartupProbe {

    static final int STARTUP = 40; // `startup time` on carengine_v8 / dieselengine_v8

    static int startupTicksLeft;
    static int startupTicksTotal;
    static boolean hadDriverLastTick;

    // --- sound-side state ---
    static boolean startFired;
    static boolean voicesRunning;
    static int ignitionPlays;
    static int loopStarts;

    static void reset() {
        startupTicksLeft = 0;
        startupTicksTotal = STARTUP;
        hadDriverLastTick = false;
        startFired = false;
        voicesRunning = false;
        ignitionPlays = 0;
        loopStarts = 0;
    }

    // VehicleWheelEntity.updateEngineStart
    static void updateEngineStart(boolean hasDriver) {
        if (!hasDriver) {
            startupTicksLeft = 0;
        } else {
            if (startupTicksLeft > 0) {
                startupTicksLeft--;
            }
            if (startupTicksLeft <= 0 && !hadDriverLastTick) {
                startupTicksLeft = startupTicksTotal;
            }
        }
        hadDriverLastTick = hasDriver;
    }

    static boolean isEngineRunning(boolean hasDriver) {
        return hasDriver && startupTicksLeft <= 0;
    }

    // EngineSoundManager's phase logic (the parts that matter here).
    static void soundTick(boolean hasDriver) {
        if (!hasDriver) {
            if (voicesRunning || startFired) {
                if (voicesRunning) {
                    voicesRunning = false;
                }
                startFired = false;
            }
            return;
        }
        if (!startFired) {
            startFired = true;
            ignitionPlays++;
        }
        if (!isEngineRunning(hasDriver)) {
            if (voicesRunning) {
                voicesRunning = false;
            }
            return;
        }
        if (!voicesRunning) {
            voicesRunning = true;
            loopStarts++;
        }
    }

    // forwardDriveAccel: 0 while cranking, a positive number once running.
    static double thrust(boolean hasDriver) {
        return isEngineRunning(hasDriver) ? 3.5 : 0.0;
    }

    public static void main(String[] a) {
        System.out.println("========================================================================");
        System.out.println("MOUNT, CRANK, CATCH (startup time = " + STARTUP + " ticks = " + (STARTUP / 20.0) + " s)");
        System.out.println("========================================================================");
        reset();
        System.out.printf("%6s %10s %12s %12s %12s %12s %10s%n",
                "tick", "driver", "crankLeft", "running?", "thrust", "ignitions", "loops");
        for (int t = 0; t <= STARTUP + 4; t++) {
            updateEngineStart(true);
            soundTick(true);
            if (t <= 3 || t == STARTUP - 1 || t == STARTUP || t == STARTUP + 1) {
                System.out.printf("%6d %10s %12d %12s %12.1f %12d %10d%n",
                        t, "yes", startupTicksLeft, isEngineRunning(true), thrust(true),
                        ignitionPlays, loopStarts);
            }
        }
        System.out.println();
        System.out.printf("  ignition one-shots: %d (must be exactly 1 for one mount)%n", ignitionPlays);
        System.out.printf("  loop starts: %d (must be exactly 1, and only after the crank)%n", loopStarts);
        System.out.println("  so during the crank the engine is silent except for the ignition sound, and");
        System.out.println("  thrust stands at 0 - the vehicle cannot move under power.");

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("THE CRANK IS " + (STARTUP / 20.0) + " s AND THE THRUST GATE MATCHES IT");
        System.out.println("========================================================================");
        reset();
        int firstThrustTick = -1;
        for (int t = 0; t < STARTUP + 5; t++) {
            updateEngineStart(true);
            if (firstThrustTick < 0 && thrust(true) > 0.0) {
                firstThrustTick = t;
            }
        }
        System.out.printf("  first tick with thrust: %d (%.2f s)%n", firstThrustTick, firstThrustTick / 20.0);
        System.out.println(firstThrustTick == STARTUP
                ? "  OK - exactly `startup time` ticks of no power"
                : "  UNEXPECTED");

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("DISMOUNT RE-ARMS THE IGNITION (a fresh mount gets its own start sound)");
        System.out.println("========================================================================");
        reset();
        for (int t = 0; t < STARTUP + 5; t++) {
            updateEngineStart(true);
            soundTick(true);
        }
        // dismount
        updateEngineStart(false);
        soundTick(false);
        System.out.printf("  after dismount: running=%s crankLeft=%d startFired=%s%n",
                isEngineRunning(false), startupTicksLeft, startFired);
        // remount
        updateEngineStart(true);
        soundTick(true);
        System.out.printf("  after remount : running=%s crankLeft=%d ignitions=%d (must be 2)%n",
                isEngineRunning(true), startupTicksLeft, ignitionPlays);
        System.out.println(ignitionPlays == 2
                ? "  OK - one ignition per mount"
                : "  WRONG");

        System.out.println();
        System.out.println("========================================================================");
        System.out.println("NO `startup time` (absent / 0): the engine is running the moment a driver sits");
        System.out.println("========================================================================");
        reset();
        startupTicksTotal = 0;
        updateEngineStart(true);
        soundTick(true);
        System.out.printf("  first tick: running=%s thrust=%.1f crankLeft=%d%n",
                isEngineRunning(true), thrust(true), startupTicksLeft);
        System.out.println(isEngineRunning(true) && thrust(true) > 0.0
                ? "  OK - unchanged behaviour for engines that declare no startup time"
                : "  WRONG - those engines must start instantly");
    }
}
