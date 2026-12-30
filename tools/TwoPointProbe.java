// Numerical probe of VehicleWheelEntity.updateVisualTilt's ground fit on an uneven surface where only
// TWO DIAGONAL probes of the detection face have ground under them and the other two hang.
//
// It mirrors the fit verbatim (bodyToWorld, rotX/rotZ, want[], Gauss-Newton + line search, step clamp,
// tumble/righting branch, hang push) but replaces the Minecraft raycast with an analytic terrain
// function: `height(x, z)` = top of the first solid block under (x, z) looking from the probe upwards.
//
// Usage: java TwoPointProbe
public class TwoPointProbe {

    static final double DT = 0.05;
    static final double TILT_RATE = 4.0;
    static final float ROLL_MAX_STEP = 6.0f;
    static final float ROLL_HANG_STEP = 2.0f;
    static final double TILT_SUPPORT_DROP = 0.45;
    static final double ROLL_LAUNCH_DROP = 2.0;
    static final double ROLL_DEEP_DROP = 24.0;
    static final double ROLL_RAY_UP = 2.5;
    static final double TILT_RAY_RANGE = 8.0;
    static final float ROLL_HANG_PUSH_DEG = 3.5f;
    static final double ROLL_TUMBLE_MIN_SPEED = 1.0;

    // m12 geometry (data/base/m12.json)
    static final double HX = 1.345, HZ = 2.315, HEIGHT = 2.0, CGY = 1.0;

    // ---------- tiny vector maths, same rotation order as the mod ----------
    record V(double x, double y, double z) {
        V add(V o) { return new V(x + o.x, y + o.y, z + o.z); }
    }
    static V rotX(V v, double deg) {
        double r = Math.toRadians(deg), c = Math.cos(r), s = Math.sin(r);
        return new V(v.x, v.y * c - v.z * s, v.y * s + v.z * c);
    }
    static V rotZ(V v, double deg) {
        double r = Math.toRadians(deg), c = Math.cos(r), s = Math.sin(r);
        return new V(v.x * c - v.y * s, v.x * s + v.y * c, v.z);
    }

    // The eight prism corners in the vehicle-local frame: 0..3 base quad (FL, FR, RL, RR), 4..7 raised.
    static V[] corners() {
        V[] c = new V[8];
        c[0] = new V(-HX, 0, +HZ);
        c[1] = new V(+HX, 0, +HZ);
        c[2] = new V(-HX, 0, -HZ);
        c[3] = new V(+HX, 0, -HZ);
        for (int i = 0; i < 4; i++) c[i + 4] = new V(c[i].x, c[i].y + HEIGHT, c[i].z);
        return c;
    }
    static final int[][] FACES = {
            {0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {1, 3, 7, 5}, {3, 2, 6, 7}, {2, 0, 4, 6}};

    // ---------- world ----------
    double x = 0, y = 64, z = 0;
    double pitch = 0, roll = 0;

    // World shape -> overridden by scenarios
    interface Surface { double top(double wx, double wz); }
    Surface surf = (wx, wz) -> 64.0;

    V bodyToWorld(V local, double yaw, double p, double r) {
        V q = rotX(rotZ(local, -r), -p);
        double rad = Math.toRadians(yaw), c = Math.cos(rad), s = Math.sin(rad);
        return new V(this.x + q.x * c - q.z * s, this.y + q.y, this.z + q.x * s + q.z * c);
    }

    /** First solid top at or below (wx, p.y + ROLL_RAY_UP) down to p.y - TILT_RAY_RANGE, or NaN. */
    double ground(V p) {
        double from = p.y + ROLL_RAY_UP;
        double to = p.y - TILT_RAY_RANGE;
        // Column top as a function of the probe's own column: the ray is stopped by the first block whose
        // top is below `from` (a block ABOVE the ray origin is not hit on its way down).
        double top = surf.top(p.x, p.z);
        if (top > from) return Double.NaN;   // probe inside/under a solid ceiling: ray starts below the top
        if (top < to) return Double.NaN;
        return top;
    }

    V[] world = new V[8];
    double[] ground = new double[8];

    int sample() {
        double minTop = Double.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            world[i] = bodyToWorld(corners()[i], 0, pitch, roll);
            ground[i] = ground(world[i]);
            if (!Double.isNaN(ground[i])) minTop = Math.min(minTop, ground[i]);
        }
        return 0;
    }

    static double fitCost(V[] local, int[] active, double[] want, TwoPointProbe self, double yaw, double p, double r) {
        double cost = 0;
        for (int k = 0; k < 4; k++) {
            double d = want[k] - self.bodyToWorld(local[active[k]], yaw, p, r).y;
            cost += d * d;
        }
        return cost;
    }

    /** One call of the solver. Returns the *pre-clamp* target and the applied step. */
    double[] step(int face) {
        V[] local = corners();
        sample();
        int[] active = FACES[face];
        double base = this.y;
        double highestGround = base + 1.0 + 0.1;
        double[] want = new double[4], raw = new double[4];
        int live = 0;
        for (int k = 0; k < 4; k++) {
            V w = world[active[k]];
            double g = ground[active[k]];
            if (Double.isNaN(g)) { want[k] = w.y - ROLL_DEEP_DROP; raw[k] = base - TILT_RAY_RANGE; continue; }
            if (g > highestGround) g = base;
            want[k] = g < base - TILT_SUPPORT_DROP ? g : Math.max(g, base);
            raw[k] = g;
            if (g >= base - ROLL_LAUNCH_DROP) live++;
        }
        double p0 = pitch, r0 = roll;
        double tp = p0, tr = r0;
        double cost = fitCost(local, active, want, this, 0, tp, tr);
        for (int it = 0; it < 8; it++) {
            double jpp = 0, jpr = 0, jrr = 0, ep = 0, er = 0;
            for (int k = 0; k < 4; k++) {
                V b = local[active[k]];
                double h = bodyToWorld(b, 0, tp, tr).y;
                double hp = bodyToWorld(b, 0, tp + 0.05, tr).y;
                double hr = bodyToWorld(b, 0, tp, tr + 0.05).y;
                double jp = (hp - h) / 0.05, jr = (hr - h) / 0.05;
                double err = want[k] - h;
                jpp += jp * jp; jpr += jp * jr; jrr += jr * jr; ep += jp * err; er += jr * err;
            }
            double det = jpp * jrr - jpr * jpr;
            if (Math.abs(det) < 1.0e-9) break;
            double sp = clamp((jrr * ep - jpr * er) / det, -60, 60);
            double sr = clamp((jpp * er - jpr * ep) / det, -60, 60);
            boolean improved = false;
            for (int ls = 0; ls < 7; ls++) {
                double c = fitCost(local, active, want, this, 0, tp + sp, tr + sr);
                if (c < cost - 1e-9) { tp += sp; tr += sr; cost = c; improved = true; break; }
                sp *= 0.5; sr *= 0.5;
            }
            if (!improved) break;
        }
        double maxStep = live < 4 ? ROLL_HANG_STEP : ROLL_MAX_STEP; // ROLL_HANG_STEP for any unsupported probe in NORMAL
        double sp = clamp((tp - p0) * TILT_RATE * DT, -maxStep, maxStep);
        double sr = clamp((tr - r0) * TILT_RATE * DT, -maxStep, maxStep);
        return new double[]{tp, tr, sp, sr, cost, live};
    }

    static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }

    public static void main(String[] args) {
        // ---- scenario 1: a 1-block-high ledge running along the X axis (z < 0 low, z >= 0 high) or vice versa.
        System.out.println("=== yaw 0, pitch 6.2 roll -10.8 (from a tumble) resting on a STEP ===");
        System.out.println("terrain: top = 64 on z >= 0 ; 63 on z < 0  (1-block step along X at z=0)");
        TwoPointProbe sim = new TwoPointProbe();
        sim.surf = (wx, wz) -> wz >= 0 ? 64.0 : 63.0;
        sim.pitch = 6.2; sim.roll = -10.8;
        sim.y = 64.0; // entity origin
        System.out.printf("%3s %-28s %-28s %-28s %s%n", "t", "target(pitch,roll)", "applied step(dP,dR)", "want[]", "ground[]");
        for (int t = 0; t < 30; t++) {
            double[] s = sim.step(0);
            sim.pitch += s[2];
            sim.roll += s[3];
            System.out.printf("%3d target=(%7.2f,%7.2f) step=(%7.2f,%7.2f) pitch=%7.2f roll=%7.2f live=%d%n",
                    t, s[0], s[1], s[2], s[3], sim.pitch, sim.roll, (int) s[5]);
        }
        System.out.println("final pitch=" + sim.pitch + " roll=" + sim.roll);
    }
}
