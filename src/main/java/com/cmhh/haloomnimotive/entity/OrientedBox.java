package com.cmhh.haloomnimotive.entity;

import com.cmhh.haloomnimotive.pack.model.ArmorSet;
import com.cmhh.haloomnimotive.pack.model.ObbDef;
import com.cmhh.haloomnimotive.pack.model.ResolvedObb;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// A world-space oriented bounding box assembled from a resolved OBB (vehicle-local centre + full size,
// plus the joint pivots it follows) and the vehicle body's current orientation. The rotation mirrors
// the renderer's chain exactly (VehicleWheelRenderer.applyRotations): world = Ry(180-yaw) * Rx(pitch) *
// Rz(roll), applied to the vehicle-LOCAL point with its x/z flipped (the local frame used by the
// chassis `passenger` offsets, where +x = right, +y = up, +z = front). Because of the flip, the basis
// vectors below already point the local +x/+y/+z ways, so world = centre + ax*l.x + ay*l.y + az*l.z for
// a local point l. A box with joint pivots (turret yaw / barrel pitch) is rotated by those joints in
// the vehicle-local frame first - see the ResolvedObb overload of of().
//
// Used for the two jobs the OBB layer owns (block collision stays with the vanilla box):
//   - entity collision: pushOutAabb() (SAT) finds the minimal push separating an entity box;
//   - damage detection: clipRay() is the slab test projectiles are hit-tested with.
public final class OrientedBox {
    private final Vec3 center;      // world
    private final Vec3 ax, ay, az;  // unit world directions of the local x/y/z axes
    private final Vec3 half;        // local half extents

    private OrientedBox(Vec3 center, Vec3 ax, Vec3 ay, Vec3 az, Vec3 half) {
        this.center = center;
        this.ax = ax;
        this.ay = ay;
        this.az = az;
        this.half = half;
    }

    // Build the world box for `def` around a vehicle at `origin` with the given body orientation
    // (degrees). pitch/roll are the visual tilt values (see VehicleWheelEntity.updateVisualTilt).
    public static OrientedBox of(ObbDef def, Vec3 origin, float yawDeg, float pitchDeg, float rollDeg) {
        return of(def.center(), def.halfExtents(), origin, yawDeg, pitchDeg, rollDeg, UNIT_X, UNIT_Y, UNIT_Z);
    }

    // Build the world box for a RESOLVED def, additionally applying the box's JOINT rotation (turret
    // yaw / barrel pitch) in the vehicle-local frame BEFORE the body transform. `turretYawDeg` is the
    // synced TURRET_YAW (degrees, chassis-relative) and `barrelPitchDeg` the synced BARREL_PITCH
    // (degrees, MC xRot: positive = below the horizon) - both raw, the signs are applied here. A def
    // with no joint pivots reproduces the plain body-only box exactly.
    //
    // Signs: the renderer's joint chain (TurretPartAnimation.applyAim) is Ry(-turretYaw) * Rx(-pitch)
    // in MODEL space, while the joints below are applied in the vehicle-local frame, which is the model
    // frame mirrored by M = diag(-1, 1, -1) = Ry(180). Ry commutes with M, but M*Rx(t)*M = Rx(-t), so
    // the local angles are -turretYaw (unchanged) and +barrelPitch (FLIPPED). This agrees with the
    // independently in-game-tuned camera constants (VehicleWheelEntity.MUZZLE_YAW_SIGN = -1 and
    // MUZZLE_PITCH_SIGN = +1, see its turretLocalPoint) - do not "fix" a mismatch by editing those.
    public static OrientedBox of(ResolvedObb def, Vec3 origin, float yawDeg, float pitchDeg, float rollDeg,
                                 float turretYawDeg, float barrelPitchDeg) {
        Vec3 turretPivot = def.turretPivot();
        if (turretPivot == null) {
            return of(def.center(), def.halfExtents(), origin, yawDeg, pitchDeg, rollDeg, UNIT_X, UNIT_Y, UNIT_Z);
        }
        // Joint chain, innermost first: pitch about the barrel pivot, then the turret's yaw about the
        // turret pivot. The box's own axes start aligned with the vehicle-local axes.
        Vec3 c = def.center();
        Vec3 lx = UNIT_X, ly = UNIT_Y, lz = UNIT_Z;
        Vec3 barrelPivot = def.barrelPivot();
        if (barrelPivot != null) {
            c = rotX(c.subtract(barrelPivot), barrelPitchDeg).add(barrelPivot);
            lx = rotX(lx, barrelPitchDeg);
            ly = rotX(ly, barrelPitchDeg);
            lz = rotX(lz, barrelPitchDeg);
        }
        c = rotY(c.subtract(turretPivot), -turretYawDeg).add(turretPivot);
        lx = rotY(lx, -turretYawDeg);
        ly = rotY(ly, -turretYawDeg);
        lz = rotY(lz, -turretYawDeg);
        return of(c, def.halfExtents(), origin, yawDeg, pitchDeg, rollDeg, lx, ly, lz);
    }

    private static final Vec3 UNIT_X = new Vec3(1, 0, 0);
    private static final Vec3 UNIT_Y = new Vec3(0, 1, 0);
    private static final Vec3 UNIT_Z = new Vec3(0, 0, 1);

    // The body transform. `c` is the box centre and `lx/ly/lz` its own axes, both expressed in the
    // vehicle-local frame; the identity axes give the plain body-only box.
    private static OrientedBox of(Vec3 c, Vec3 half, Vec3 origin, float yawDeg, float pitchDeg, float rollDeg,
                                  Vec3 lx, Vec3 ly, Vec3 lz) {
        double A = Math.toRadians(180.0f - yawDeg);
        double P = Math.toRadians(pitchDeg);
        double R = Math.toRadians(rollDeg);
        double cA = Math.cos(A), sA = Math.sin(A);
        double cP = Math.cos(P), sP = Math.sin(P);
        double cR = Math.cos(R), sR = Math.sin(R);

        // M = Ry(A)*Rx(P)*Rz(R), column-vector convention (matches Axis.YP/Xp/ZP mulPose order).
        double m00 = cA * cR + sA * sP * sR, m01 = -cA * sR + sA * sP * cR, m02 = sA * cP;
        double m10 = cP * sR, m11 = cP * cR, m12 = -sP;
        double m20 = -sA * cR + cA * sP * sR, m21 = sA * sR + cA * sP * cR, m22 = cA * cP;

        // Basis for the FLIPPED local frame: ax = M*(-1,0,0), ay = M*(0,1,0), az = M*(0,0,-1).
        Vec3 ax = new Vec3(-m00, -m10, -m20);
        Vec3 ay = new Vec3(m01, m11, m21);
        Vec3 az = new Vec3(-m02, -m12, -m22);

        // ax/ay/az are the world images of the local +x/+y/+z, so a local direction l maps to
        // ax*l.x + ay*l.y + az*l.z (the local frame is orthonormal).
        Vec3 center = origin.add(ax.scale(c.x)).add(ay.scale(c.y)).add(az.scale(c.z));
        Vec3 wax = ax.scale(lx.x).add(ay.scale(lx.y)).add(az.scale(lx.z));
        Vec3 way = ax.scale(ly.x).add(ay.scale(ly.y)).add(az.scale(ly.z));
        Vec3 waz = ax.scale(lz.x).add(ay.scale(lz.y)).add(az.scale(lz.z));
        return new OrientedBox(center, wax, way, waz, half);
    }

    // Rotate a vehicle-local vector about the local +y axis (same as MC's Vec3.yRot).
    private static Vec3 rotY(Vec3 v, float deg) {
        return v.yRot((float) Math.toRadians(deg));
    }

    // Rotate a vehicle-local vector about the local +x axis (same as VehicleWheelEntity.rotX).
    private static Vec3 rotX(Vec3 v, float deg) {
        double r = Math.toRadians(deg);
        double c = Math.cos(r);
        double s = Math.sin(r);
        return new Vec3(v.x, v.y * c - v.z * s, v.y * s + v.z * c);
    }

    public Vec3 center() {
        return this.center;
    }

    // The OUTWARD normal of the box face nearest `point`: the local axis on which the point sits
    // furthest out, pointing away from the centre. Used by the armour model, which measures the impact
    // angle from the surface normal (0 = dead-on, 90 = grazing) - see ArmorMath.impactAngle.
    public Vec3 faceNormal(Vec3 point) {
        Vec3 rel = point.subtract(this.center);
        double lx = Math.abs(rel.dot(this.ax));
        double ly = Math.abs(rel.dot(this.ay));
        double lz = Math.abs(rel.dot(this.az));
        // Compare how "saturated" each axis is, so a long thin box still reports the face it was hit on
        // rather than the face with the largest absolute distance.
        double nx = this.half.x <= 0 ? 0 : lx / this.half.x;
        double ny = this.half.y <= 0 ? 0 : ly / this.half.y;
        double nz = this.half.z <= 0 ? 0 : lz / this.half.z;
        Vec3 axis;
        double signed;
        if (nx >= ny && nx >= nz) {
            axis = this.ax;
            signed = rel.dot(this.ax);
        } else if (ny >= nz) {
            axis = this.ay;
            signed = rel.dot(this.ay);
        } else {
            axis = this.az;
            signed = rel.dot(this.az);
        }
        return signed < 0.0 ? axis.scale(-1.0) : axis;
    }

    // WHICH authored face of the box `point` lies on, in the packs' `armor` naming. The box's local frame
    // is the vehicle-local one (see the class comment): +z = front, +x = the vehicle's LEFT (so the
    // right-hand plate is local -x), +y = up.
    public ArmorSet.Face localFace(Vec3 point) {
        Vec3 rel = point.subtract(this.center);
        double lx = rel.dot(this.ax);
        double ly = rel.dot(this.ay);
        double lz = rel.dot(this.az);
        double nx = this.half.x <= 0 ? 0 : Math.abs(lx) / this.half.x;
        double ny = this.half.y <= 0 ? 0 : Math.abs(ly) / this.half.y;
        double nz = this.half.z <= 0 ? 0 : Math.abs(lz) / this.half.z;
        if (nx >= ny && nx >= nz) {
            return lx >= 0.0 ? ArmorSet.Face.LEFT : ArmorSet.Face.RIGHT;
        }
        if (ny >= nz) {
            return ly >= 0.0 ? ArmorSet.Face.TOP : ArmorSet.Face.BOTTOM;
        }
        return lz >= 0.0 ? ArmorSet.Face.FRONT : ArmorSet.Face.REAR;
    }

    // The 12 edges of the box as corner-index pairs (for the F3+B debug wireframe).
    public static final int[][] EDGES = {
            {0, 1}, {2, 3}, {4, 5}, {6, 7}, // bottom / top quads along x
            {0, 2}, {1, 3}, {4, 6}, {5, 7}, // along y
            {0, 4}, {1, 5}, {2, 6}, {3, 7}, // along z
    };

    // The 8 world-space corners (index bits: 1 = +local x, 2 = +local y, 4 = +local z).
    public Vec3 corner(int index) {
        double sx = (index & 1) != 0 ? this.half.x : -this.half.x;
        double sy = (index & 2) != 0 ? this.half.y : -this.half.y;
        double sz = (index & 4) != 0 ? this.half.z : -this.half.z;
        return this.center.add(this.ax.scale(sx)).add(this.ay.scale(sy)).add(this.az.scale(sz));
    }    // Smallest world AABB containing the rotated box (broadphase for entity queries).
    public AABB enclosing() {
        double ex = Math.abs(this.ax.x) * this.half.x + Math.abs(this.ay.x) * this.half.y + Math.abs(this.az.x) * this.half.z;
        double ey = Math.abs(this.ax.y) * this.half.x + Math.abs(this.ay.y) * this.half.y + Math.abs(this.az.y) * this.half.z;
        double ez = Math.abs(this.ax.z) * this.half.x + Math.abs(this.ay.z) * this.half.y + Math.abs(this.az.z) * this.half.z;
        return new AABB(this.center.subtract(new Vec3(ex, ey, ez)), this.center.add(new Vec3(ex, ey, ez)));
    }

    // Slab test of the segment [from, to] against this box. Returns the entry parameter t in [0,1]
    // (0 = the segment starts inside), or -1 when the segment misses. The hit point is from + (to-from)*t.
    public double clipRay(Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        Vec3 rel = from.subtract(this.center);
        double ox = rel.dot(this.ax), oy = rel.dot(this.ay), oz = rel.dot(this.az);
        double dx = d.dot(this.ax), dy = d.dot(this.ay), dz = d.dot(this.az);
        double tmin = 0.0, tmax = 1.0;
        double[][] slabs = {
                {ox, dx, this.half.x},
                {oy, dy, this.half.y},
                {oz, dz, this.half.z},
        };
        for (double[] slab : slabs) {
            double o = slab[0], dir = slab[1], h = slab[2];
            if (Math.abs(dir) < 1.0e-9) {
                if (o < -h || o > h) {
                    return -1.0; // parallel to this axis and outside the slab
                }
                continue;
            }
            double t1 = (-h - o) / dir;
            double t2 = (h - o) / dir;
            if (t1 > t2) {
                double tmp = t1;
                t1 = t2;
                t2 = tmp;
            }
            tmin = Math.max(tmin, t1);
            tmax = Math.min(tmax, t2);
            if (tmin > tmax) {
                return -1.0;
            }
        }
        return tmin;
    }

    // Separating-axis test against an axis-aligned entity box: returns the minimal vector that pushes
    // the ENTITY BOX out of this OBB, or null when they do not overlap. The candidate axes are the OBB's
    // three axes, the world axes and their pairwise crosses - the standard 15-axis OBB-vs-AABB set.
    public Vec3 pushOutAabb(AABB box) {
        Vec3 boxCenter = box.getCenter();
        Vec3 rel = boxCenter.subtract(this.center);
        double bx = (box.getXsize()) / 2.0, by = (box.getYsize()) / 2.0, bz = (box.getZsize()) / 2.0;

        Vec3 bestAxis = null;
        double bestOverlap = Double.MAX_VALUE;
        for (Vec3 a : satAxes()) {
            double lenSq = a.lengthSqr();
            if (lenSq < 1.0e-8) {
                continue; // near-parallel cross pair: degenerate axis, carries no separation info
            }
            a = a.scale(1.0 / Math.sqrt(lenSq)); // normalized, so overlaps compare across axes
            double dist = rel.dot(a);
            double rBox = bx * Math.abs(a.x) + by * Math.abs(a.y) + bz * Math.abs(a.z);
            double rBoxRot = this.half.x * Math.abs(this.ax.dot(a)) + this.half.y * Math.abs(this.ay.dot(a))
                    + this.half.z * Math.abs(this.az.dot(a));
            double overlap = rBox + rBoxRot - Math.abs(dist);
            if (overlap <= 0.0) {
                return null; // separated on this axis: no overlap at all
            }
            if (overlap < bestOverlap) {
                bestOverlap = overlap;
                bestAxis = dist < 0.0 ? a.scale(-overlap) : a.scale(overlap);
            }
        }
        return bestAxis; // pushes the entity box away from this box's centre
    }

    // Separating-axis test against ANOTHER OBB: the minimal vector that pushes THIS box out of `other`, or
    // null when they do not overlap. The 15-axis set (this box's three axes, the other's three, and their
    // nine crosses) is the exact OBB-vs-OBB test - which is what a vehicle needs to stop hull-to-hull against
    // another vehicle, instead of at the coarse vanilla AABB the entity itself uses against blocks.
    public Vec3 pushOutObb(OrientedBox other) {
        Vec3 rel = other.center.subtract(this.center);
        Vec3 bestAxis = null;
        double bestOverlap = Double.MAX_VALUE;
        for (Vec3 a : satAxesWith(other)) {
            double lenSq = a.lengthSqr();
            if (lenSq < 1.0e-8) {
                continue; // near-parallel cross pair: degenerate axis, carries no separation info
            }
            a = a.scale(1.0 / Math.sqrt(lenSq));
            double dist = rel.dot(a);
            double rThis = this.half.x * Math.abs(this.ax.dot(a)) + this.half.y * Math.abs(this.ay.dot(a))
                    + this.half.z * Math.abs(this.az.dot(a));
            double rOther = other.half.x * Math.abs(other.ax.dot(a)) + other.half.y * Math.abs(other.ay.dot(a))
                    + other.half.z * Math.abs(other.az.dot(a));
            double overlap = rThis + rOther - Math.abs(dist);
            if (overlap <= 0.0) {
                return null; // separated on this axis: no overlap at all
            }
            if (overlap < bestOverlap) {
                bestOverlap = overlap;
                // `dist` is OTHER's centre relative to THIS one: when the other box sits on the +a side,
                // this box has to move along -a to get out of it.
                bestAxis = dist > 0.0 ? a.scale(-overlap) : a.scale(overlap);
            }
        }
        return bestAxis;
    }

    private Vec3[] satAxesWith(OrientedBox other) {
        Vec3[] axes = new Vec3[15];
        axes[0] = this.ax;
        axes[1] = this.ay;
        axes[2] = this.az;
        axes[3] = other.ax;
        axes[4] = other.ay;
        axes[5] = other.az;
        int i = 6;
        for (Vec3 a : new Vec3[]{this.ax, this.ay, this.az}) {
            for (Vec3 b : new Vec3[]{other.ax, other.ay, other.az}) {
                axes[i++] = a.cross(b);
            }
        }
        return axes;
    }

    private Vec3[] satAxes() {
        Vec3 wx = new Vec3(1, 0, 0), wy = new Vec3(0, 1, 0), wz = new Vec3(0, 0, 1);
        return new Vec3[]{
                this.ax, this.ay, this.az,
                wx, wy, wz,
                cross(this.ax, wx), cross(this.ax, wy), cross(this.ax, wz),
                cross(this.ay, wx), cross(this.ay, wy), cross(this.ay, wz),
                cross(this.az, wx), cross(this.az, wy), cross(this.az, wz),
        };
    }

    // Cross product normalized (near-parallel pairs give a ~zero vector, which the SAT loop then
    // handles harmlessly since its projections all become 0 -> overlap stays positive; a degenerate
    // axis can never be the separating one because the three face-axes pairs already cover it).
    private static Vec3 cross(Vec3 a, Vec3 b) {
        return a.cross(b);
    }
}
