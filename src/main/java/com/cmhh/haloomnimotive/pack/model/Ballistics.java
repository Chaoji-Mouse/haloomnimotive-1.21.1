package com.cmhh.haloomnimotive.pack.model;

import net.minecraft.world.phys.Vec3;

/**
 * Ballistic zeroing helper: given a muzzle point, a target point, the projectile's muzzle speed, the
 * launcher's inherited velocity and gravity, find the launch direction that makes the round hit the target.
 *
 * <p>Uses the exact projectile equation (no drag):
 * <pre>target - origin = (dir*speed + platform) * t + (0, -0.5*g*t^2, 0)</pre>
 * Rearranged for a chosen flight time t:
 * <pre>dir*speed*t = (target-origin) - platform*t + (0, 0.5*g*t^2, 0)</pre>
 * A valid unit direction exists exactly when the right-hand side has length {@code speed*t}, so the helper
 * brackets that scalar equation in t and bisects it. The smallest positive root is the flat trajectory.
 *
 * <p>Used by the turret to keep the barrel zeroed on the fixed centre-crosshair target: the barrel points
 * slightly above/off the target to cancel gravity and the platform velocity, while the player's view stays
 * on the target.
 */
public final class Ballistics {
    private static final double GRAVITY = 9.81;
    private static final int SAMPLES = 64;
    private static final int BISECTIONS = 48;

    private Ballistics() {
    }

    /**
     * @return a unit launch direction, or null when the target is unreachable with this speed/platform.
     */
    public static Vec3 aimDirection(Vec3 origin, Vec3 target, double speed, Vec3 platformVelocity,
                                    double maxTime) {
        if (origin == null || target == null || !(speed > 1.0e-6) || !(maxTime > 1.0e-6)) {
            return null;
        }
        Vec3 platform = platformVelocity == null ? Vec3.ZERO : platformVelocity;
        Vec3 delta = target.subtract(origin);
        double prevT = 0.0;
        double prevF = delta.lengthSqr(); // |delta|^2 - (speed*0)^2 > 0
        for (int i = 1; i <= SAMPLES; i++) {
            double t = maxTime * i / SAMPLES;
            double f = errorSquared(delta, platform, speed, t);
            if (f <= 0.0 && prevF > 0.0) {
                double lo = prevT;
                double hi = t;
                for (int j = 0; j < BISECTIONS; j++) {
                    double mid = (lo + hi) * 0.5;
                    if (errorSquared(delta, platform, speed, mid) <= 0.0) {
                        hi = mid;
                    } else {
                        lo = mid;
                    }
                }
                Vec3 required = delta.subtract(platform.scale(hi)).add(0.0, 0.5 * GRAVITY * hi * hi, 0.0);
                double length = required.length();
                if (length < 1.0e-9) {
                    return null;
                }
                return required.scale(1.0 / length);
            }
            prevT = t;
            prevF = f;
        }
        return null; // no flat/high arc within the weapon's lifetime
    }

    private static double errorSquared(Vec3 delta, Vec3 platform, double speed, double t) {
        Vec3 required = delta.subtract(platform.scale(t)).add(0.0, 0.5 * GRAVITY * t * t, 0.0);
        double st = speed * t;
        return required.lengthSqr() - st * st;
    }
}
