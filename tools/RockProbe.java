// Numerical replay of VehicleWheelEntity.updateVisualTilt's ground fit for a ROLLED-OVER wreck that has
// lost its sliding speed (speed < ROLL_TUMBLE_MIN_SPEED = the fit alone owns the attitude), on uneven
// blocky terrain. It mirrors the Java code step by step:
//
//   hullCorners (8 prism corners + ground ray)  ->  restHullOnGround  ->  detection face  ->  want[]
//   (supported / NaN-hang / low-ground hang)    ->  Gauss-Newton + line search ->  step clamp (TILT_RATE)
//   ->  friction tumble + righting (skipped when speed < 1)  ->  hanging-side push  ->  pinHullCorner
//   ->  hullCorners again  ->  restHullOnGround
//
// The Minecraft raycast / move() are replaced by an analytic heightmap and a direct translation, which is
// enough to see the attitude oscillation and to A/B a fix.
//
// Usage:
//   java RockProbe                run the scenario battery with the CURRENT code
//                                 (3-point hold + low-contact rest latch)
//   java RockProbe nofix          run the pre-fix baseline for A/B
//   java RockProbe trace <n>      print every tick of scenario n
import java.util.*;

public class RockProbe {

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
    static final double ROLL_REST_EPS = 0.6;
    static final double ROLL_REST_DEADBAND = 0.005;
    static final double ROLL_PIN_BAND = 0.06;
    static final int ROLL_NORMAL = 0, ROLL_OVER = 1, ROLL_RIGHTING = 2;
    static final int ROLL_MODE_HYST = 3;
    static final int FACE_BOTTOM = 0;
    static final double HX = 1.345, HZ = 2.315, HEIGHT = 2.0, CGY = 1.0;
    static final double MAX_UP_STEP = 1.0; // only used as the "ceiling" clamp of highestGround
    // the new rule's contact band (blocks): candidate corner is "touching" if it is at most this far above
    // its ground
    static double CONTACT_GAP = 0.06;

    static boolean FIX = true;
    static final int LATCH_CONTACT_LIMIT = 2;          // low-contact rest latch: 1-2 touching corners
    static final int LATCH_RELEASE_TICKS = 3;          // face/mask must differ this many ticks to release
    static final float REST_REVERSE_STEP = 0.25f;      // deg: fit steps below this are noise for reversal
    static final double ATTITUDE_SPRING_OMEGA = 8.0;   // rad/s, critical angular spring (matches Java)
    static final double ATTITUDE_MAX_RATE = 360.0;     // deg/s normal/rolled cap (winch not modelled here)
    static final double ROLL_TUMBLE_REST_DAMPING = 5.0; // 1/s unified low-speed contact viscous damping
    static final double ROLL_PROBE_FALL_G = 10.0;      // blocks/s^2, falling-probe uniform acceleration
    static final double ROLL_PROBE_FALL_MIN_LEVER = 0.02; // blocks/deg, singularity floor -> alpha<=500
    static boolean NO_HANG_PUSH = false;
    static boolean NO_HANG_WANT = false;
    static boolean TRACE_MOVE = false;

    // ---------- vectors (same rotation conventions as the mod) ----------
    static final class V {
        final double x, y, z;
        V(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }
        V add(V o) { return new V(x + o.x, y + o.y, z + o.z); }
        V sub(V o) { return new V(x - o.x, y - o.y, z - o.z); }
        V scale(double s) { return new V(x * s, y * s, z * s); }
        double dot(V o) { return x * o.x + y * o.y + z * o.z; }
        V cross(V o) { return new V(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x); }
        double len2() { return x * x + y * y + z * z; }
        V normalize() { double l = Math.sqrt(len2()); return l < 1e-12 ? new V(0, 0, 0) : scale(1.0 / l); }
    }
    static V rotX(V v, double deg) {
        double r = Math.toRadians(deg), c = Math.cos(r), s = Math.sin(r);
        return new V(v.x, v.y * c - v.z * s, v.y * s + v.z * c);
    }
    static V rotZ(V v, double deg) {
        double r = Math.toRadians(deg), c = Math.cos(r), s = Math.sin(r);
        return new V(v.x * c - v.y * s, v.x * s + v.y * c, v.z);
    }
    static V[] corners() {
        V[] c = new V[8];
        c[0] = new V(-HX, 0, +HZ); // FL
        c[1] = new V(+HX, 0, +HZ); // FR
        c[2] = new V(-HX, 0, -HZ); // RL
        c[3] = new V(+HX, 0, -HZ); // RR
        for (int i = 0; i < 4; i++) c[i + 4] = new V(c[i].x, c[i].y + HEIGHT, c[i].z);
        return c;
    }
    static final int[][] FACES = {
            {0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {1, 3, 7, 5}, {3, 2, 6, 7}, {2, 0, 4, 6}};
    static final String[] CORNER_NAMES = {"FL", "FR", "RL", "RR", "FLt", "FRt", "RLt", "RRt"};

    interface Surface { double top(double wx, double wz); }

    // ---------- the simulated hull ----------
    static final class Sim {
        double x = 0, y = 64, z = 0;
        double yaw = 0;
        double pitch = 0, roll = 0;
        double pitchRate = 0, rollRate = 0; // deg/s true angular velocity when FIX=true (inertial state)
        int rollMode = ROLL_OVER;
        int rollFace = FACE_BOTTOM;
        int rollFaceTicks = 0;
        double speed = 0;
        Surface surf;
        boolean hullGrounded;
        // instrumentation
        int lastLive, lastContact, lastFace;
        double[] lastGap = new double[8];
        double[] lastWant = new double[8];
        double lastTargetP, lastTargetR;
        boolean lastFixApplied;
        // low-contact rest latch (mirrors VehicleWheelEntity)
        int restLatchMask = -1, restLatchFace = -1, restLatchReleaseTicks = 0;
        double restPrevStepP = 0, restPrevStepR = 0;
        boolean lastSupported;
        double lastPreY, lastPostY;
        int lastPinDx, lastPinDz;
        boolean traceMove = false;

        Sim(Surface s, double x, double y, double z, double yaw, double pitch, double roll, int mode) {
            this.surf = s; this.x = x; this.y = y; this.z = z; this.yaw = yaw;
            this.pitch = pitch; this.roll = roll; this.rollMode = mode;
        }

        V bodyToWorld(V local, double p, double r) {
            V q = rotX(rotZ(local, -r), -p);
            double rad = Math.toRadians(yaw), c = Math.cos(rad), s = Math.sin(rad);
            return new V(x + q.x * c - q.z * s, y + q.y, z + q.x * s + q.z * c);
        }

        /** groundHeightUnder: first solid top the vertical ray meets from p.y+ROLL_RAY_UP down TILT_RAY_RANGE. */
        double groundUnder(V p) {
            double from = p.y + ROLL_RAY_UP, to = p.y - TILT_RAY_RANGE;
            double top = surf.top(p.x, p.z);
            if (top > from) return Double.NaN; // starts inside a solid block: not a standing surface
            if (top < to) return Double.NaN;
            return top;
        }

        int hullCorners(double p, double r, V[] world, double[] ground) {
            V[] local = corners();
            int low = 0;
            double lowY = Double.MAX_VALUE;
            for (int i = 0; i < 8; i++) {
                world[i] = bodyToWorld(local[i], p, r);
                ground[i] = groundUnder(world[i]);
                if (world[i].y < lowY) { lowY = world[i].y; low = i; }
            }
            return low;
        }

        void restHullOnGround(V[] world, double[] ground) {
            if (rollMode == ROLL_NORMAL) return;
            double worst = Double.NaN;
            for (int i = 0; i < 8; i++) {
                if (Double.isNaN(ground[i])) continue;
                double dy = ground[i] - world[i].y;
                if (Double.isNaN(worst) || dy > worst) worst = dy;
            }
            hullGrounded = !Double.isNaN(worst) && worst >= -ROLL_REST_EPS;
            if (!hullGrounded || Math.abs(worst) < ROLL_REST_DEADBAND) return;
            y += worst;
            for (int i = 0; i < 8; i++) world[i] = world[i].add(new V(0, worst, 0));
        }

        static V faceNormal(V[] w, int face, V centre) {
            int[] ring = FACES[face];
            V a = w[ring[0]], b = w[ring[1]], c = w[ring[2]];
            V n = b.sub(a).cross(c.sub(a));
            n = n.len2() < 1e-12 ? new V(0, -1, 0) : n.normalize();
            V mid = a.add(b).add(c).add(w[ring[3]]).scale(0.25);
            return n.dot(mid.sub(centre)) < 0 ? n.scale(-1) : n;
        }

        int detectionFace(V[] w, V centre, double p, double r) {
            V cg = bodyToWorld(new V(0, CGY, 0), p, r);
            double best = Double.MAX_VALUE;
            int bestFace = FACE_BOTTOM;
            for (int f = 0; f < FACES.length; f++) {
                V n = faceNormal(w, f, centre);
                if (n.y >= -1e-6) continue;
                double t = n.dot(cg.sub(w[FACES[f][0]])) / n.y;
                if (t >= 0 && t < best) { best = t; bestFace = f; }
            }
            return bestFace;
        }

        void updateRollMode(int face) {
            rollFace = face;
            boolean over = face != FACE_BOTTOM;
            if (rollMode == ROLL_OVER) {
                boolean stillRolling = speed >= ROLL_TUMBLE_MIN_SPEED;
                rollFaceTicks = (over || stillRolling) ? 0 : rollFaceTicks + 1;
                if (rollFaceTicks >= ROLL_MODE_HYST) { rollMode = ROLL_NORMAL; rollFaceTicks = 0; }
            }
        }

        double fitCost(V[] local, int[] active, double[] want, double p, double r) {
            double cost = 0;
            for (int k = 0; k < 4; k++) {
                double d = want[k] - bodyToWorld(local[active[k]], p, r).y;
                cost += d * d;
            }
            return cost;
        }

        // --- runPhysicsAndMove's vertical part, mirrored so gravity and updateVisualTilt interleave as they do
        // in the game. The tilt runs inside updateObbState() at the END of the tick, i.e. AFTER the move that
        // gravity fed. A rolled hull only falls while hullGrounded is false.
        double fallSpeed = 0;

        /** Solid top the vanilla axis-aligned box stops on when it falls from y to y-fall. The box is the
         *  entity hitbox (m12: 2.5 wide, 1.5 tall), axis aligned in x/z, bottom at the entity origin y. */
        double boxFloor(double y0, double fall) {
            double half = 1.25;
            double best = Double.NEGATIVE_INFINITY;
            // sample the block columns the box footprint overlaps; any column whose top is at or below the
            // current bottom limits the fall to that top (the first one met on the way down is the highest).
            for (double sx = -half; sx <= half + 1e-9; sx += 0.5) {
                for (double sz = -half; sz <= half + 1e-9; sz += 0.5) {
                    double t = surf.top(x + sx, z + sz);
                    if (t <= y0 + 1e-9 && t > best) best = t;
                }
            }
            return best;
        }

        /** One full tick of the rolled hull: updateVisualTilt -> gravity/move -> updateVisualTilt (next). */
        void tick() {
            double p0 = pitch, r0 = roll;
            V[] local = corners();
            V[] world = new V[8];
            double[] ground = new double[8];
            int low = hullCorners(p0, r0, world, ground);
            if (rollMode != ROLL_NORMAL) restHullOnGround(world, ground);
            double preY = y;
            boolean supported = false;
            for (int i = 0; i < 8; i++) if (!Double.isNaN(ground[i]) && ground[i] >= world[i].y - 1.0) supported = true;
            lastSupported = supported;
            if (!supported) {
                // AIRBORNE branch of updateVisualTilt is not modelled here; in practice this only happens
                // when gravity has just dropped the hull off a ledge and the next rest pass catches it.
            }
            V sum = new V(0, 0, 0);
            for (V w : world) sum = sum.add(w);
            V centre = sum.scale(0.125);
            int face = detectionFace(world, centre, p0, r0);
            updateRollMode(face);
            lastFace = face;
            int[] active = FACES[face];
            double base = this.y;
            double highestGround = base + MAX_UP_STEP + 0.1;
            double[] want = new double[4];
            int live = 0;

            // --- probe classification --------------------------------------------------------------
            double[] g = new double[4];
            boolean anyFalling = false;
            boolean anyRaise = false;
            boolean[] hasGround = new boolean[4]; // probeHasGround(): ray hit AND ground within ROLL_LAUNCH_DROP of the datum
            boolean[] hanging = new boolean[4];   // the want would pull the probe DOWN
            double[] gap = new double[4];
            for (int k = 0; k < 4; k++) {
                V w = world[active[k]];
                double gg = ground[active[k]];
                g[k] = gg;
                gap[k] = Double.isNaN(gg) ? Double.POSITIVE_INFINITY : w.y - gg;
                // 2026-12-28 user: low ground (> CONTACT_GAP below the corner) also counts for g-fall.
                if (Double.isNaN(gg) || gap[k] > TILT_SUPPORT_DROP) anyFalling = true;
                hasGround[k] = !Double.isNaN(gg) && gg >= base - ROLL_LAUNCH_DROP;
                boolean nanHang = Double.isNaN(gg);
                boolean lowHang = !nanHang && (gg > highestGround ? false : gg < base - TILT_SUPPORT_DROP);
                hanging[k] = nanHang || lowHang;
            }
            // "contact" as a PHYSICAL probe sees it: the corner is touching when its ground is within the
            // contact band (gap <= CONTACT_GAP). A corner that has been buried by the rest-pose / pin lift
            // shows a NEGATIVE gap and is still in contact. A hanging corner's gap is its drop height.
            int contact = 0;
            int contactMask = 0;
            for (int k = 0; k < 4; k++)
                if (!Double.isNaN(g[k]) && gap[k] <= CONTACT_GAP) { contact++; contactMask |= 1 << k; }
            boolean hold = FIX && contact >= 3;
            lastContact = contact;

            for (int k = 0; k < 4; k++) {
                V w = world[active[k]];
                double gg = g[k];
                if (Double.isNaN(gg)) {
                    want[k] = w.y - ROLL_DEEP_DROP;
                } else if (gg > highestGround) {
                    want[k] = base;
                } else {
                    // 2026-12-27 up-only terrain adaptation: lower ground must NOT pull a corner down.
                    want[k] = Math.max(gg < base - TILT_SUPPORT_DROP ? gg : Math.max(gg, base), w.y);
                    if (gg >= base - ROLL_LAUNCH_DROP) live++;
                }
                if (NO_HANG_WANT && hanging[k]) want[k] = w.y;
                if (want[k] > w.y + 1e-3) anyRaise = true;
                lastWant[active[k]] = want[k];
                lastGap[active[k]] = gap[k];
            }
            // FIX (the user's rule): when >= 3 of the 4 detection-face probes touch the ground, the one
            // hanging probe must not be pulled down any more - hold it at its current height (zero residual
            // -> it contributes nothing to the fit) until the situation changes.
            if (hold) {
                for (int k = 0; k < 4; k++) {
                    boolean touches = !Double.isNaN(g[k]) && gap[k] <= CONTACT_GAP;
                    if (!touches) {
                        want[k] = world[active[k]].y;
                        lastWant[active[k]] = want[k];
                    }
                }
            }
            lastLive = live;
            lastFixApplied = hold;

            double tp = p0, tr = r0;
            double cost = fitCost(local, active, want, tp, tr);
            for (int it = 0; it < 8; it++) {
                double jpp = 0, jpr = 0, jrr = 0, ep = 0, er = 0;
                for (int k = 0; k < 4; k++) {
                    V b = local[active[k]];
                    double h = bodyToWorld(b, tp, tr).y;
                    double hp = bodyToWorld(b, tp + 0.05, tr).y;
                    double hr = bodyToWorld(b, tp, tr + 0.05).y;
                    double jp = (hp - h) / 0.05, jr = (hr - h) / 0.05;
                    double err = want[k] - h;
                    jpp += jp * jp; jpr += jp * jr; jrr += jr * jr; ep += jp * err; er += jr * err;
                }
                double det = jpp * jrr - jpr * jpr;
                if (Math.abs(det) < 1e-9) break;
                double sp = clamp((jrr * ep - jpr * er) / det, -60, 60);
                double sr = clamp((jpp * er - jpr * ep) / det, -60, 60);
                boolean improved = false;
                for (int ls = 0; ls < 7; ls++) {
                    double c = fitCost(local, active, want, tp + sp, tr + sr);
                    if (c < cost - 1e-9) { tp += sp; tr += sr; cost = c; improved = true; break; }
                    sp *= 0.5; sr *= 0.5;
                }
                if (!improved) break;
            }
            lastTargetP = tp; lastTargetR = tr;

            double maxStep = rollMode == ROLL_NORMAL && live < 4 ? ROLL_HANG_STEP : ROLL_MAX_STEP;
            double stepP = clamp((tp - p0) * TILT_RATE * DT, -maxStep, maxStep);
            double stepR = clamp((tr - r0) * TILT_RATE * DT, -maxStep, maxStep);

            // hang pushes (only whole-side pairs; probeHasGround criterion = ROLL_LAUNCH_DROP)
            boolean frontHang = !hasGround[0] && !hasGround[1];
            boolean rearHang = !hasGround[2] && !hasGround[3];
            boolean leftHang = !hasGround[3] && !hasGround[0];
            boolean rightHang = !hasGround[1] && !hasGround[2];
            boolean hangFront = frontHang != rearHang;
            boolean hangLeft = leftHang != rightHang;
            double extraAlphaP = 0, extraAlphaR = 0;
            if (hangFront && !NO_HANG_PUSH) {
                double dir = Math.abs(tp - p0) > 0.5 ? Math.signum(tp - p0) : (frontHang ? -1.0 : 1.0);
                stepP += dir * ROLL_HANG_PUSH_DEG;
                // 2026-12-27 tuning: no extra angular acceleration for a missing probe (it was
                // 3.5/DT^2 = 1400 deg/s^2 and dropped far too fast); stepP stays only for the latch check.
            }
            if (hangLeft && !NO_HANG_PUSH) {
                double dir = Math.abs(tr - r0) > 0.5 ? Math.signum(tr - r0) : (leftHang ? -1.0 : 1.0);
                stepR += dir * ROLL_HANG_PUSH_DEG;
            }
            // LOW-CONTACT REST LATCH (2026-12-27): only a reversal of the real applied step while at
            // rest with 1-2 touching corners; a steady tip is left alone. See VehicleWheelEntity.
            boolean latched = false;
            if (FIX && rollMode == ROLL_OVER && speed < ROLL_TUMBLE_MIN_SPEED && contact <= LATCH_CONTACT_LIMIT) {
                if (restLatchMask >= 0) {
                    if (face == restLatchFace && contactMask == restLatchMask) restLatchReleaseTicks = 0;
                    else restLatchReleaseTicks++;
                    if (restLatchReleaseTicks >= LATCH_RELEASE_TICKS) {
                        restLatchMask = -1;
                        restLatchReleaseTicks = 0;
                    } else {
                        stepP = 0;
                        stepR = 0;
                        latched = true;
                    }
                } else if ((Math.abs(stepP) > REST_REVERSE_STEP && Math.abs(restPrevStepP) > REST_REVERSE_STEP
                        && stepP * restPrevStepP < 0)
                        || (Math.abs(stepR) > REST_REVERSE_STEP && Math.abs(restPrevStepR) > REST_REVERSE_STEP
                        && stepR * restPrevStepR < 0)) {
                    restLatchMask = contactMask;
                    restLatchFace = face;
                    restLatchReleaseTicks = 0;
                    stepP = 0;
                    stepR = 0;
                    latched = true;
                }
                restPrevStepP = latched ? 0 : stepP;
                restPrevStepR = latched ? 0 : stepR;
            } else {
                restLatchMask = -1;
                restLatchReleaseTicks = 0;
                restPrevStepP = 0;
                restPrevStepR = 0;
            }
            if (FIX) {
                if (latched) {
                    pitchRate = 0; rollRate = 0; pitch = p0; roll = r0;
                } else {
                    double alphaP, alphaR;
                    boolean fallingCase = anyFalling && !hold && !anyRaise;
                    if (fallingCase) {
                        // g-fall restored (weight 1 at speed0) - compute its angular acceleration
                        double sumJp = 0, sumJr = 0; int nn = 0;
                        for (int k = 0; k < 4; k++) {
                            if (!Double.isNaN(g[k]) && gap[k] <= TILT_SUPPORT_DROP) continue;
                            V b = local[active[k]];
                            double h = bodyToWorld(b, p0, r0).y;
                            double hp = bodyToWorld(b, p0 + 0.05, r0).y;
                            double hr = bodyToWorld(b, p0, r0 + 0.05).y;
                            sumJp += (hp - h) / 0.05; sumJr += (hr - h) / 0.05; nn++;
                        }
                        alphaP = 0; alphaR = 0;
                        if (nn > 0) {
                            double avgJp = sumJp / nn, avgJr = sumJr / nn;
                            double len = Math.hypot(avgJp, avgJr);
                            if (len > 1e-9) {
                                double uP = -avgJp / len, uR = -avgJr / len;
                                double ce = Math.max(len, ROLL_PROBE_FALL_MIN_LEVER);
                                double ad = ROLL_PROBE_FALL_G / ce;
                                alphaP = uP * ad; alphaR = uR * ad;
                            }
                        }
                    } else {
                        double wn = ATTITUDE_SPRING_OMEGA;
                        alphaP = wn * wn * (tp - pitch) - 2.0 * wn * pitchRate + extraAlphaP;
                        alphaR = wn * wn * (tr - roll) - 2.0 * wn * rollRate + extraAlphaR;
                    }
                    pitchRate = clamp(pitchRate + alphaP * DT, -ATTITUDE_MAX_RATE, ATTITUDE_MAX_RATE);
                    rollRate = clamp(rollRate + alphaR * DT, -ATTITUDE_MAX_RATE, ATTITUDE_MAX_RATE);
                    double bl = 1.0 - Math.exp(-ROLL_TUMBLE_REST_DAMPING * DT);
                    pitchRate += (0.0 - pitchRate) * bl;
                    rollRate += (0.0 - rollRate) * bl;
                    pitch += pitchRate * DT;
                    roll += rollRate * DT;
                }
            } else {
                pitch = p0 + stepP;
                roll = r0 + stepR;
            }
            if (rollMode != ROLL_NORMAL) {
                pinHullCorner(local, world, world[low].y);
                V[] stepped = new V[8];
                double[] sg = new double[8];
                hullCorners(pitch, roll, stepped, sg);
                restHullOnGround(stepped, sg);
            }
            lastPreY = preY;
            lastPostY = y;
            // ---- physics: gravity + move, interleaved exactly as runPhysicsAndMove does ------------------
            if (rollMode == ROLL_NORMAL || !hullGrounded) {
                fallSpeed = Math.min(fallSpeed + 9.81 * DT, 15.0);
            } else {
                fallSpeed = 0;
            }
            double fall = fallSpeed * DT;
            // vanilla move: the hull's BOX slides down until its bottom face meets a block top.
            // The box is the axis-aligned entity box: half width = 1.25 blocks (m12 hitbox 2.5), height 1.5.
            // Its bottom sits `0.0` below the entity origin here (the origin is the bottom-centre).
            double boxTopGround = boxFloor(y, fall);
            double beforeMove = y;
            if (boxTopGround > Double.NEGATIVE_INFINITY) {
                y = Math.max(boxTopGround, y - fall);
                if (y <= boxTopGround + 1e-9) fallSpeed = 0;
            } else {
                y = y - fall;
            }
            if (TRACE_MOVE && traceMove) {
                System.out.printf("      [move] pre=%.3f floor=%.3f after=%.3f fallSpeed=%.2f hullGrounded=%b%n",
                        beforeMove, boxTopGround, y, fallSpeed, hullGrounded);
            }
            // keep angles in a readable range for the report
            if (rollMode == ROLL_NORMAL) {
                if (Math.abs(pitch) > 180 || Math.abs(roll) > 180) { pitch = wrap(pitch); roll = wrap(roll); }
            }
        }

        void pinHullCorner(V[] local, V[] before, double lowY) {
            double bx = 0, bz = 0, ax = 0, az = 0;
            int n = 0;
            for (int i = 0; i < 8; i++) {
                if (before[i].y > lowY + ROLL_PIN_BAND) continue;
                V after = bodyToWorld(local[i], pitch, roll);
                bx += before[i].x; bz += before[i].z; ax += after.x; az += after.z; n++;
            }
            if (n == 0) return;
            double dx = (bx - ax) / n, dz = (bz - az) / n;
            if (dx * dx + dz * dz < 1e-8) return;
            x += dx; z += dz;
        }
    }

    static void traceOne(Scenario s, int idx) {
        Sim sim = new Sim(s.surf, s.x, s.y, s.z, s.yaw, s.pitch, s.roll, s.mode);
        sim.traceMove = true;
        System.out.printf("--- [%d] %s ---%n", idx, s.name);
        for (int t = 0; t < 45; t++) {
            sim.tick();
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("t=%3d mode=%d y=%.3f x=%.2f z=%.2f pitch=%7.2f roll=%7.2f contact=%d hold=%b gaps:",
                    t, sim.rollMode, sim.y, sim.x, sim.z, sim.pitch, sim.roll, sim.lastContact, sim.lastFixApplied));
            for (int k = 0; k < 4; k++) {
                int c = FACES[sim.lastFace][k];
                sb.append(String.format(" %s=%s", CORNER_NAMES[c], Double.isNaN(sim.lastGap[c]) ? "NaN" : String.format("%.2f", sim.lastGap[c])));
            }
            sb.append(String.format("  y:%.3f->%.3f target=(%.2f,%.2f) want=[", sim.lastPreY, sim.lastPostY, sim.lastTargetP, sim.lastTargetR));
            for (int k = 0; k < 4; k++) {
                int c = FACES[sim.lastFace][k];
                sb.append(String.format("%s=%.2f ", CORNER_NAMES[c], sim.lastWant[c]));
            }
            sb.append("]");
            System.out.println(sb);
        }
    }

    static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }
    static double wrap(double a) { a %= 360; if (a >= 180) a -= 360; if (a < -180) a += 360; return a; }
    static boolean near(double a, double b, double eps) { return Math.abs(a - b) <= eps; }

    static double slopeDeg(short[] h, int x, int z, int dx, int dz) {
        return Math.toDegrees(Math.atan2(h[(z + dz) * 64 + (x + dx)] - h[z * 64 + x], 1.0));
    }

    // ---------- scenarios ----------
    static final class Scenario {
        String name;
        Surface surf;
        double x, y, z, yaw, pitch, roll;
        int mode;
        Scenario(String name, Surface surf, double x, double y, double z, double yaw, double pitch, double roll, int mode) {
            this.name = name; this.surf = surf; this.x = x; this.y = y; this.z = z; this.yaw = yaw;
            this.pitch = pitch; this.roll = roll; this.mode = mode;
        }
    }

    static List<Scenario> scenarios() {
        List<Scenario> out = new ArrayList<>();
        // A: two raised 1x1 pillars (top 64) standing in a 63 floor, placed diagonally under FL and RR.
        Surface pillars = (wx, wz) -> {
            // FL local (-1.345, +2.315) and RR local (+1.345, -2.315) at yaw 0: two 1-wide blocks
            if (wx > -2 && wx < -1 && wz > 1 && wz < 3) return 64.0;
            if (wx > 1 && wx < 2 && wz > -3 && wz < -1) return 64.0;
            return 63.0;
        };
        // initial: hull upright at y=64 over the pillar tops... probes at y=64; the pillars only under FL and RR.
        out.add(new Scenario("two diagonal 1x1 pillars, slight tilt", pillars, 0, 64, 0, 0, 2, -3, ROLL_OVER));
        out.add(new Scenario("two diagonal pillars, flat", pillars, 0, 64, 0, 0, 0, 0, ROLL_OVER));
        out.add(new Scenario("two diagonal pillars, yaw 30", pillars, 0, 64, 0, 30, 1, -2, ROLL_OVER));

        // B: an L-shaped step: top 64 where x>0 or z>0, 63 elsewhere (vehicle corner in the notch)
        Surface notch = (wx, wz) -> (wx > 0 || wz > 0) ? 64.0 : 63.0;
        out.add(new Scenario("quadrant notch (x>0|z>0 high)", notch, -1, 64, -1, 0, 0, 0, ROLL_OVER));

        // C: diagonal step: high where x+z > 0
        Surface diag = (wx, wz) -> (wx + wz > 0) ? 64.0 : 63.0;
        out.add(new Scenario("diagonal step x+z>0", diag, 0, 64, 0, 0, 3, -4, ROLL_OVER));

        // D: a single block (top 64) surrounded by 63, hull resting on its top corner-ish
        Surface block = (wx, wz) -> (wx > -0.5 && wx < 0.5 && wz > -0.5 && wz < 0.5) ? 64.0 : 63.0;
        out.add(new Scenario("single block under hull centre", block, 0, 64, 0, 0, 3, 2, ROLL_OVER));

        // E: a staircase of 1-block steps every block along a random-ish pattern around the origin
        Surface stair = (wx, wz) -> 64.0 + Math.floor(wx * 0.5) * 0.5;
        out.add(new Scenario("shallow ramp along x", stair, 0, 64, 0, 0, 2, -3, ROLL_OVER));

        // F: THREE probes touch the ground and ONE hangs. The hull is pitched nose-down over the lip of
        // a 2-block drop: ground at 64 for z < 2.0, 62 beyond. The nose corners hang over the lip.
        Surface lip = (wx, wz) -> wz < 2.0 ? 64.0 : 62.0;
        out.add(new Scenario("F:3 down, nose over a 2-block lip", lip, 0, 64, 0, 0, 12, 0, ROLL_OVER));
        out.add(new Scenario("F2: same lip, slight roll", lip, 0, 64, 0, 0, 10, 5, ROLL_OVER));
        // G: 3 corners on a plateau, the 4th over a 1-block step (a kerb notch at one corner)
        Surface corner = (wx, wz) -> (wx > 1 && wz > 1) ? 63.0 : 64.0;
        out.add(new Scenario("G: one corner over a 1-block notch", corner, 0, 64, 0, 0, 0, 0, ROLL_OVER));
        out.add(new Scenario("G2: one corner over notch, tilted", corner, 0, 64, 0, 0, 3, -4, ROLL_OVER));

        // 2026-12-27 recurrence: the exact attitudes from the 16:24:30-33 [hull] log, where the hull
        // rested with only 1-2 touching corners (threePointHold is false) and the fit flipped between
        // two solutions every tick. H = half-plane ledge, J = small block top.
        Surface halfLedge = (wx, wz) -> wz < 0.5 ? 64.0 : 62.0;
        Surface smallBlock = (wx, wz) -> (wx > -1.0 && wx < 1.0 && wz > -1.0 && wz < 1.0) ? 64.0 : 63.0;
        out.add(new Scenario("H: low-contact log pose 48.6/-128.2 on halfLedge", halfLedge, 0, 64, 0, 0, 48.6, -128.2, ROLL_OVER));
        out.add(new Scenario("J: low-contact log pose 48.6/-128.2 on smallBlock", smallBlock, 0, 64, 0, 0, 48.6, -128.2, ROLL_OVER));

        return out;
    }

    public static void main(String[] args) {
        boolean trace = false;
        int only = -1;
        for (int ai = 0; ai < args.length; ai++) {
            String a = args[ai];
            if (a.equals("fix")) FIX = true;
            else if (a.equals("nofix")) FIX = false;
            else if (a.equals("trace")) { trace = true; only = Integer.parseInt(args[++ai]); }
            else if (a.equals("gap")) CONTACT_GAP = Double.parseDouble(args[++ai]);
            else if (a.equals("nopush")) NO_HANG_PUSH = true;
            else if (a.equals("nowant")) NO_HANG_WANT = true;
            else if (a.equals("movetrace")) TRACE_MOVE = true;
        }
        List<Scenario> sc = scenarios();
        System.out.println("mode: " + (FIX ? "FIX (contact>=3 holds hanging probe, gap<=" + CONTACT_GAP + ")" : "CURRENT CODE"));
        for (int i = 0; i < sc.size(); i++) {
            if (only >= 0 && i != only) continue;
            if (trace && only >= 0) { traceOne(sc.get(i), i); continue; }
            Scenario s = sc.get(i);
            Sim sim = new Sim(s.surf, s.x, s.y, s.z, s.yaw, s.pitch, s.roll, s.mode);
            System.out.printf("%n--- [%d] %s ---%n", i, s.name);
            double minP = 1e9, maxP = -1e9, minR = 1e9, maxR = -1e9;
            double prevP = s.pitch, prevR = s.roll; int dirChanges = 0; double lastDirP = 0, lastDirR = 0;
            double prevEndP = s.pitch, prevEndR = s.roll;
            for (int t = 0; t < 240; t++) {
                sim.tick();
                if (t >= 100) {
                    minP = Math.min(minP, sim.pitch); maxP = Math.max(maxP, sim.pitch);
                    minR = Math.min(minR, sim.roll); maxR = Math.max(maxR, sim.roll);
                    double dP = Math.signum(sim.pitch - prevEndP), dR = Math.signum(sim.roll - prevEndR);
                    if (Math.abs(sim.pitch - prevEndP) > 1e-4) { if (dP != 0 && lastDirP != 0 && dP != lastDirP) dirChanges++; lastDirP = dP; }
                    if (Math.abs(sim.roll - prevEndR) > 1e-4) { if (dR != 0 && lastDirR != 0 && dR != lastDirR) dirChanges++; lastDirR = dR; }
                }
                prevEndP = sim.pitch; prevEndR = sim.roll;
            }
            System.out.printf("after 240 ticks: mode=%d face=%d y=%.3f pitch=%.2f roll=%.2f%n", sim.rollMode, sim.lastFace, sim.y, sim.pitch, sim.roll);
            System.out.printf("window t=100..239: pitch range %.3f..%.3f (span %.3f) roll range %.3f..%.3f (span %.3f) sign-changes=%d%n",
                    minP, maxP, maxP - minP, minR, maxR, maxR - minR, dirChanges);
            boolean chatter = dirChanges > 20; // a 20 Hz flip changes direction on almost every tick
            System.out.println(chatter ? "  => OSCILLATES (20Hz limit cycle)"
                    : ((maxP - minP > 0.5 || maxR - minR > 0.5) ? "  => slowly moves (no rapid reversal)" : "  => settles"));
            if (FIX && (s.name.startsWith("H:") || s.name.startsWith("J:")) && dirChanges > 20) {
                throw new AssertionError("low-contact rest still oscillates: " + s.name + " sign-changes=" + dirChanges);
            }
        }
    }
}
