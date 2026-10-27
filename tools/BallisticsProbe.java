// Self-contained check of the Ballistics.aimDirection math (no Minecraft classpath needed): same
// continuous solver, then a 20 Hz semi-implicit Euler replay like LargeCaliberBulletEntity. A correct
// solution leaves only the sub-0.2 m Euler-vs-continuous difference at these speeds/ranges.
public final class BallisticsProbe {
    static final double G = 9.81;

    static double[] sub(double[] a, double[] b) { return new double[]{a[0]-b[0], a[1]-b[1], a[2]-b[2]}; }
    static double[] add(double[] a, double[] b) { return new double[]{a[0]+b[0], a[1]+b[1], a[2]+b[2]}; }
    static double[] scale(double[] a, double s) { return new double[]{a[0]*s, a[1]*s, a[2]*s}; }
    static double len2(double[] a) { return a[0]*a[0]+a[1]*a[1]+a[2]*a[2]; }
    static double len(double[] a) { return Math.sqrt(len2(a)); }

    static double error2(double[] delta, double[] platform, double speed, double t) {
        double[] required = add(sub(delta, scale(platform, t)), new double[]{0, 0.5*G*t*t, 0});
        double st = speed * t;
        return len2(required) - st*st;
    }

    static double distPointSegment(double[] p, double[] a, double[] b) {
        double[] ab = sub(b, a);
        double denom = len2(ab);
        if (denom < 1.0e-12) return len(sub(p, a));
        double t = ((p[0]-a[0])*ab[0] + (p[1]-a[1])*ab[1] + (p[2]-a[2])*ab[2]) / denom;
        t = Math.max(0.0, Math.min(1.0, t));
        return len(sub(p, add(a, scale(ab, t))));
    }
    static double[] aim(double[] origin, double[] target, double speed, double[] platform, double maxTime) {
        double[] delta = sub(target, origin);
        double prevT = 0, prevF = len2(delta);
        int samples = 64;
        for (int i = 1; i <= samples; i++) {
            double t = maxTime * i / samples;
            double f = error2(delta, platform, speed, t);
            if (f <= 0 && prevF > 0) {
                double lo = prevT, hi = t;
                for (int j = 0; j < 48; j++) {
                    double mid = (lo + hi) * 0.5;
                    if (error2(delta, platform, speed, mid) <= 0) hi = mid; else lo = mid;
                }
                double[] required = add(sub(delta, scale(platform, hi)), new double[]{0, 0.5*G*hi*hi, 0});
                return scale(required, 1.0 / len(required));
            }
            prevT = t; prevF = f;
        }
        return null;
    }

    public static void main(String[] args) {
        double[] muzzle = {0, 3, 0};
        double speed = 500;
        double[][] targets = {
                {0, 3, 64}, {0, 3, 128}, {0, 3, 256}, {100, 3, 100}, {-80, 20, 180}
        };
        double[][] platforms = { {0, 0, 0}, {0, 0, 27.78}, {20, 0, 10} };
        for (double[] p : platforms) {
            System.out.println("platform=" + p[0] + "," + p[1] + "," + p[2]);
            for (double[] target : targets) {
                double[] dir = aim(muzzle, target, speed, p, 4.0);
                if (dir == null) {
                    System.out.println("  target=" + target[0] + "," + target[1] + "," + target[2] + " -> no solution");
                    continue;
                }
                double[] pos = muzzle;
                double[] vel = add(scale(dir, speed), p);
                double best = Double.MAX_VALUE;
                for (int i = 0; i < 80; i++) {
                    vel = add(vel, new double[]{0, -G/20.0, 0});
                    double[] next = add(pos, scale(vel, 1.0/20.0));
                    best = Math.min(best, distPointSegment(target, pos, next));
                    pos = next;
                }
                System.out.printf("  target=%s -> dir=(%.4f,%.4f,%.4f) miss=%.3f m%n",
                        java.util.Arrays.toString(target), dir[0], dir[1], dir[2], best);
            }
        }
    }
}
