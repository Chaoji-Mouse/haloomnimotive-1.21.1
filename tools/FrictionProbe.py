"""Standalone numerical probe for VehicleWheelEntity.updateFrictionPhysics (docs/new-physics.md §14).

Mirrors the solver's equations with the real locator geometry / friction coefficients from the default
pack.  It is intentionally a small offline replay (no Minecraft classes): the callers pass the drive /
brake accelerations of the vehicle under test, so the point is to check the friction logic's signs,
clamping, inertia coupling and the handbrake / cruise / slope interactions.

Model rulings (2026-12-27, current): wheeled tyres use a friction ELLIPSE with lateral semi-axis =
lateral friction*N and longitudinal semi-axis = longitudinal friction*N (existing data: lateral slightly
larger, e.g. .80/.65 = 1.23x) - both demands are scaled by the normalized ellipse radius when outside;
lateral demand is relaxed by LAT_SOLVE_RELAX=0.5 (removes the 20 Hz over-shoot at ordinary 4-12 degree
corners); tracks keep separate lon/lat ceilings (lateral deliberately lower for pivot); 4WS keeps the
authored turning radius with front tan = total/(1+0.30) and rear = atan(0.30*tan(front)) (m12: 24.0/7.6
deg); a low-speed static-stick band handles the post-stop chatter; wheeled AWD drive is weighted by the
chassis `drive torque bias` (0=frontmost driven wheel, 1=rearmost; default 0.5; m12 0.7 -> 30/70) with
linear weights 1-|t-bias|. Engine RPM -> wheel spin is modelled only indirectly (wheelSpin flag ->
free-rev -> getWheelSpinRate in the game), not in this kinematics probe. Handbrake locks ALL contact
patches (four wheeled tyres for wheeled; four track patches). A locked WHEELED patch uses the same
anisotropic ellipse along the slip direction (straight slide -> mu_lon, side slide -> mu_lat; magnitude
changes a little with steering orientation but the vector still opposes contact velocity -> no normal
steering authority). Tracks keep their scalar capLon for locked.

Usage:  python tools/FrictionProbe.py
"""
import io
import json
import math
import os

DT = 0.05
G = 9.81
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
# Lateral demand relaxation for the wheeled friction ellipse (Java: LAT_SOLVE_RELAX).
LAT_SOLVE_RELAX = 0.5
# Four-wheel steering: tan(rear) = REAR_STEER_RATIO * tan(front), opposite sign.
REAR_STEER_RATIO = 0.30


def load(base):
    path = os.path.join(ROOT, 'src', 'main', 'resources', 'packs', 'default_vehicle', 'data', 'base', base + '.json')
    d = json.load(io.open(path, encoding='utf-8'))
    track = d.get('physics') == 'vehicle_track'
    locs = d.get('track locators') if track and d.get('track locators') else d.get('roll', {}).get('locators', [])
    turn = d.get('turning wheel locators', d.get('turning_wheel_locators', locs))
    return d, locs, turn


class Sim:
    def __init__(self, base, mass, accel=4.0, brake=8.0, mu_lon=0.65, mu_lat=0.8,
                 max_steer_deg=30.0, brake_eff=1.0, slope_deg=0.0, track_auth=1.1,
                 drive_bias=None):
        d, locs, turn = load(base)
        self.mass = float(mass)
        self.accel = float(accel)          # full-health forward drive accel at the current speed (m/s^2)
        self.brake = float(brake)
        self.mu_lon, self.mu_lat = mu_lon, mu_lat
        self.locs = [(l[0], l[2]) for l in locs]
        self.turn = [(l[0], l[2]) for l in turn]
        self.track = d.get('physics') == 'vehicle_track'
        self.track_auth = track_auth
        self.track_pivot_speed = 1.0
        xs = [l[0] for l in self.locs]
        zs = [l[1] for l in self.locs]
        self.w = max(xs) - min(xs)
        self.l = max(zs) - min(zs)
        self.zmax = max(zs)
        self.zmin = min(zs)
        self.drive_bias = float(d.get('drive torque bias', 0.5) if drive_bias is None else drive_bias)
        self.drive_bias = max(0.0, min(1.0, self.drive_bias))
        self.I = self.mass * (self.w * self.w + self.l * self.l) / 12.0
        # Four-wheel steering (both axles, e.g. m12): rear is opposite at 30% of the front tan; front tan
        # is divided by (1+ratio) so tan(front)+tan(rear) = wheelbase/turningRadius (8 m stays 8 m).
        # default max_steer_deg=30 (single-axle data): m12 -> front atan(tan30/1.3)=24.0 deg, rear 7.6 deg.
        front = any(pz > 0.05 for (_, pz) in self.turn)
        rear = any(pz < -0.05 for (_, pz) in self.turn)
        self.four_ws = (not self.track) and front and rear
        self.max_steer = math.atan(math.tan(math.radians(max_steer_deg)) / (1.0 + REAR_STEER_RATIO if self.four_ws else 1.0))
        self.brake_eff = brake_eff
        self.slope_deg = slope_deg
        self.yaw = 0.0
        self.vx = 0.0
        self.vz = 0.0
        self.omega = 0.0
        self.steer = 0.0
        self.reversing = False
        self.hb = False
        self.left_factor = 1.0
        self.right_factor = 1.0
        self.drifting = False
        self.wheelSpin = False
        self.drag_acc = brake_eff * (3000.0 / self.mass) ** 1.5 * 2.5  # NATURAL_DECEL, massScaled, breakingEfficiency
        self.vmag = 0.0
        self.vf = 0.0
        self.STICK_SPEED = 0.35
        self.STICK_OMEGA = 0.45

    def step(self, w, s, a, d, pedal=None):
        self.last_yaw_before = self.yaw
        yaw_rad = math.radians(self.yaw)  # self.yaw is stored in DEGREES (as Java's getYRot is)
        fx, fz = -math.sin(yaw_rad), math.cos(yaw_rad)
        lx, lz = math.cos(yaw_rad), math.sin(yaw_rad)
        vx, vz, omega = self.vx, self.vz, self.omega
        drifting_last = self.drifting
        was_reversing = self.reversing

        # ---- steering target (keyboard; no view-steer / high-speed damping in this probe) ----
        inp = (1.0 if a else 0.0) - (1.0 if d else 0.0)
        target = 0.0 if self.track else -inp * self.max_steer
        # electronic stability omitted here (no curve in this probe)
        self.steer += (target - self.steer) * min(1.0, 8.0 * DT)
        steer_phi = -self.steer
        rear_phi = -math.atan(math.tan(steer_phi) * REAR_STEER_RATIO) if self.four_ws else -steer_phi

        # ---- drive / brake demand ----
        drive_signed = 0.0
        brake = 0.0
        driving = False
        if pedal is None:
            pedal = 1.0 if (w or (self.reversing and s)) else 0.0
        if not self.hb:
            if self.reversing:
                if s:
                    driving = True
                    drive_signed = -self.accel * pedal
                elif w:
                    brake = self.brake
            else:
                if w:
                    driving = True
                    drive_signed = self.accel * pedal
                elif s:
                    brake = self.brake

        n = len(self.locs)
        theta = math.radians(self.slope_deg)
        nload = self.mass * G * math.cos(theta) / n
        # Wheeled friction ELLIPSE: lateral semi-axis = lateral friction*N, longitudinal =
        # longitudinal friction*N (data: lateral slightly larger). Tracks keep independent caps
        # (the lateral one deliberately lower so the differential can pivot).
        cap_lat = self.mu_lat * nload
        cap_lon = self.mu_lon * nload
        cap_total = cap_lat  # legacy debug alias (no longer a single isotropic budget)
        share = self.mass / n
        # AWD torque bias: normalized linear weight along z (frontmost t=0, rearmost t=1).
        zspan = self.zmax - self.zmin
        drive_weights = []
        for _, pz in self.locs:
            t = (self.zmax - pz) / zspan if zspan > 1e-9 else 0.5
            drive_weights.append(max(0.0, 1.0 - abs(t - self.drive_bias)))
        drive_wsum = sum(drive_weights)
        if drive_wsum <= 1e-12:
            drive_weights = [1.0] * n
            drive_wsum = float(n)
        # semi-implicit: gravity enters the velocity before contact friction (same order as the Java)
        gacc = -G * math.tan(theta) if abs(theta) > 1e-4 else 0.0
        vx += gacc * fx * DT
        vz += gacc * fz * DT

        # ---- tracks: left/right drive differential (same torque request as the Java) ----
        diff = 0.0
        if self.track and not self.hb:
            omega_target = 0.0
            if a != d:
                omega_target = (-1 if a else 1) * self.track_auth
            torque_req = self.I * (omega_target - omega) * 8.0
            diff = torque_req / max(0.05, self.w * 0.5 * n)

        avg = max(0.0, (self.left_factor + self.right_factor) * 0.5)
        tfx = tfz = tq = 0.0
        any_long_slip = any_lat_slip = any_drive = False
        patch_dbg = []
        sum_fF = sum_fL = 0.0
        for idx, (px, pz) in enumerate(self.locs):
            phi = 0.0
            if not self.track and any(abs(px - tx) < 0.05 and abs(pz - tz) < 0.05 for tx, tz in self.turn):
                phi = steer_phi if pz > 0 else rear_phi
            c, sd = math.cos(phi), math.sin(phi)
            vpx = vx + omega * (px * fx - pz * lx)
            vpz = vz + omega * (px * fz - pz * lz)
            wfx, wfz = c * fx + sd * lx, c * fz + sd * lz
            wlx, wlz = c * lx - sd * fx, c * lz - sd * fz
            vlon = vpx * wfx + vpz * wfz
            vlat = vpx * wlx + vpz * wlz
            # Handbrake locks ALL contact patches (four wheeled tyres / four track patches). The locked
            # friction vector opposes the full contact-point velocity and is independent of steering.
            locked = self.hb
            flon = 0.0
            flat = 0.0
            if locked:
                slip = math.hypot(vlon, vlat)
                if self.track:
                    lock_cap = cap_lon
                else:
                    # Wheeled locked tyre: sliding friction on the same ellipse along the slip direction.
                    # slip/eNorm = ellipse-boundary force: straight slide -> cap_lon, side slide -> cap_lat.
                    e_norm = math.hypot(vlon / cap_lon, vlat / cap_lat)
                    lock_cap = slip / e_norm if e_norm > 1e-12 else 0.0
                fmag = min(lock_cap, share * slip / DT) if slip > 1e-9 else 0.0
                if slip > 1e-9:
                    flon = -vlon / slip * fmag
                    flat = -vlat / slip * fmag
                if abs(vlat) > 0.35 and slip > 1e-9 and share * slip / DT > lock_cap:
                    any_lat_slip = True
            else:
                if self.track:
                    # Tracks keep the independent lon/lat split: their lateral friction is deliberately
                    # lower than the longitudinal drive to allow the left/right differential to pivot.
                    flat_mag = min(cap_lat, share * abs(vlat) / DT)
                    flat = -flat_mag if vlat > 0 else (flat_mag if vlat < 0 else 0.0)
                    if abs(vlat) > 0.35 and share * abs(vlat) / DT > cap_lat:
                        any_lat_slip = True
                    fd = 0.0
                    if driving:
                        engine = self.mass * drive_signed * avg / n
                        if avg > 0.0:
                            side = self.left_factor if px >= 0 else self.right_factor
                            engine *= side / avg
                        fd += engine
                        any_drive = True
                    fd += diff if px >= 0 else -diff
                    if fd != 0.0:
                        if abs(fd) > cap_lon:
                            flon += math.copysign(cap_lon, fd)
                            any_long_slip = True
                        else:
                            flon += fd
                    elif brake > 0.0:
                        brake_force = self.mass * brake / n
                        stop = share * abs(vlon) / DT
                        mag = min(brake_force, cap_lon, stop)
                        flon += -mag if vlon > 0 else (mag if vlon < 0 else 0.0)
                        if brake_force > cap_lon and abs(vlon) > 0.35:
                            any_long_slip = True
                    if brake <= 0.0:
                        frr = self.mass * self.drag_acc * (1.0 - pedal) / n
                        frr = min(frr, share * abs(vlon) / DT)
                        flon += -frr if vlon > 0 else (frr if vlon < 0 else 0.0)
                    if abs(flon) > cap_lon:
                        flon = math.copysign(cap_lon, flon)
                else:
                    # WHEELED: friction ellipse - (flon/cap_lon)^2 + (flat/cap_lat)^2 <= 1.
                    flat_demand = -vlat * share / DT * LAT_SOLVE_RELAX
                    fd = 0.0
                    if driving:
                        engine = self.mass * drive_signed * drive_weights[idx] / drive_wsum
                        fd += engine
                        any_drive = True
                    if fd != 0.0:
                        flon = fd
                    elif brake > 0.0:
                        brake_force = self.mass * brake / n
                        stop = share * abs(vlon) / DT
                        mag = min(brake_force, stop)
                        flon += -mag if vlon > 0 else (mag if vlon < 0 else 0.0)
                    if brake <= 0.0:
                        frr = self.mass * self.drag_acc * (1.0 - pedal) / n
                        frr = min(frr, share * abs(vlon) / DT)
                        flon += -frr if vlon > 0 else (frr if vlon < 0 else 0.0)
                    e_norm = math.hypot(flon / cap_lon, flat_demand / cap_lat)
                    if e_norm > 1.0 and e_norm > 1e-12:
                        scale = 1.0 / e_norm
                        flon *= scale
                        flat = flat_demand * scale
                        if abs(vlat) > 0.35:
                            any_lat_slip = True
                        if driving and abs(fd) > 1e-9:
                            any_long_slip = True
                    else:
                        flat = flat_demand
            fF = flon * c - flat * sd
            fL = flon * sd + flat * c
            tfx += fF * fx + fL * lx
            tfz += fF * fz + fL * lz
            tq += px * fF - pz * fL
            sum_fF += fF
            sum_fL += fL
            patch_dbg.append((px, pz, flon, flat, vlon, vlat))

        # ---- rigid-body integration (gravity was folded in before the solve) ----
        self.last_total = (tfx, tfz, tq, diff, cap_lat, cap_lon)
        self.last_local = (sum_fF, sum_fL, fx, fz, lx, lz)
        self.last_patches = patch_dbg
        vx += (tfx / self.mass) * DT
        vz += (tfz / self.mass) * DT
        omega += (tq / self.I) * DT

        vmag = math.hypot(vx, vz)
        vf = vx * fx + vz * fz
        # LOW-SPEED STATIC STICK (wheeled): the explicit per-patch Coulomb projection overshoots at low
        # speed and produced a 20 Hz yaw limit cycle (omega flipping sign every tick) after stopping.
        # When there is no drive / foot-brake, the slope is within what the coast drag can hold, and
        # both v and omega are below the stick thresholds, snap the body to rest for this tick. Applying
        # the yaw after the check means a stuck tick does not rotate at all. `slope <= drag_acc` keeps
        # steep coasting (25 deg etc.) rolling; handbrake/steer are allowed (only drive/brake excluded).
        if (not self.track and not driving and brake <= 0.0
                and abs(gacc) <= self.drag_acc + 1e-9
                and vmag < self.STICK_SPEED and abs(omega) < self.STICK_OMEGA):
            vx = vz = omega = 0.0
            vmag = 0.0
            vf = 0.0
            any_lat_slip = False
        self.yaw += math.degrees(omega * DT)
        self.vx, self.vz, self.omega = vx, vz, omega
        self.vmag, self.vf = vmag, vf
        self.wheelSpin = any_drive and any_long_slip
        self.drifting = (not self.track) and (any_lat_slip or (self.hb and not was_reversing and vmag > 0.5))

        if self.reversing:
            if vf >= -1e-4:
                self.reversing = False
        elif not self.hb and s and not w:
            if vmag < 0.5 and vf <= 0.3:
                self.reversing = True

        if self.track and not self.hb and w and (a or d) and vmag < self.track_pivot_speed:
            self.wheelSpin = True

    def report(self, label):
        vel = None if self.vmag < 1e-3 else math.degrees(math.atan2(-self.vx, self.vz))
        print('%-46s v=%6.2f m/s  yaw=%7.2f deg  om=%6.3f rad/s  steer=%6.1f deg  rev=%-5s drift=%-5s spin=%s'
              % (label, self.vmag, self.yaw, self.omega, math.degrees(self.steer), self.reversing,
                 self.drifting, self.wheelSpin))
        return self


def warmup_m12(accel=4.0, mass=2780.0, **kw):
    c = Sim('m12', mass, accel=accel, brake=9.85, mu_lon=0.65, mu_lat=0.8, **kw)
    return c


print('=== 1. flat straight drive + coast (m12, 2780 kg, offroad 0.65/0.80, accel 4.0) ===')
c = warmup_m12()
for _ in range(40):
    c.step(True, False, False, False)
c.report('W 2s')
v0 = c.vmag
for _ in range(20):
    c.step(False, False, False, False)
c.report('then coast 1s')
print('  coast decel = %.2f m/s^2 (expected drag_acc = %.2f)' % ((v0 - c.vmag) / 1.0, c.drag_acc))

print('\n=== 2. cruise throttle hold at speed (pedal solved by holdPedal formula) ===')
c = warmup_m12()
for _ in range(80):
    c.step(True, False, False, False)
c.report('W 4s before engaging hold')
v_target = c.vmag
thrust = c.accel
drag = c.drag_acc
p = max(0.0, min(1.0, (drag + G * math.tan(math.radians(c.slope_deg))) / (thrust + drag)))
for _ in range(160):
    c.step(True, False, False, False, pedal=p)
c.report('hold 8s at pedal %.3f' % p)
print('  speed drift over 8 s = %.3f m/s' % (c.vmag - v_target))

print('\n=== 3. steering direction / static / reverse ===')
c = warmup_m12()
for _ in range(60):
    c.step(True, False, True, False)
c.report('W+A from rest 3s (A must yaw negative)')
c = warmup_m12()
for _ in range(40):
    c.step(False, False, True, False)
c.report('A only 2s at rest (must not yaw)')
c = warmup_m12(accel=3.0)
for _ in range(40):
    c.step(False, True, False, False)
c.report('S 2s reverse')
for _ in range(40):
    c.step(False, True, True, False)
c.report('then S+A 2s (reverse mirrors)')

print('\n=== 4. foot brake from 8 m/s ===')
c = warmup_m12()
for _ in range(40):
    c.step(True, False, False, False)
c.report('W 2s')
t = 0
while c.vmag > 0.05 and t < 200:
    c.step(False, True, False, False)
    t += 1
c.report('braked to stop in %.2f s' % (t * DT))
print('  after still holding S a little:', end=' ')
for _ in range(20):
    c.step(False, True, False, False)
c.report('S held +1s')

print('\n=== 5. handbrake from 8 m/s: straight and with A ===')
c = warmup_m12()
for _ in range(40):
    c.step(True, False, False, False)
c.hb = True
for _ in range(20):
    c.step(False, False, False, False)
c.report('handbrake straight 1s')
c = warmup_m12()
for _ in range(40):
    c.step(True, False, False, False)
c.hb = True
for _ in range(20):
    c.step(False, False, True, False)
c.report('handbrake + A 1s')
print('  expected: ALL tyres locked -> steering angle moves, but the car stops straight (no yaw)')

print('\n=== 6. slope: handbrake should hold, free roll should not ===')
c = warmup_m12(accel=4.0, slope_deg=5.0)
for _ in range(40):
    c.step(True, False, False, False)
c.report('W 2s uphill 5 deg')
c.hb = True
z0 = c.z = 0.0
for i in range(100):
    c.step(False, False, False, False)
    z0 += c.vz * DT
c.report('handbrake 5s on 5 deg slope')
print('  handbrake stopping distance on the 5 deg slope = %.3f m' % z0)
c = warmup_m12(accel=4.0, slope_deg=5.0)
c.step(False, False, False, False)
for _ in range(19):
    c.step(False, False, False, False)
c.report('free 1s on 5 deg slope')

print('\n=== 7. m808 track: pivot, drive and damaged track ===')
def m808(**kw):
    return Sim('m808', 60000.0, accel=1.0, brake=6.0, mu_lon=1.0, mu_lat=0.6, max_steer_deg=0.0, **kw)
c = m808()
for _ in range(40):
    c.step(False, False, True, False)
c.report('A only 2s at rest (pivot, yaw negative)')
c = m808()
for _ in range(40):
    c.step(True, False, True, False)
c.report('W+A 2s')
c = m808()
c.left_factor = 0.0
c.right_factor = 1.0
for _ in range(40):
    c.step(True, False, False, False)
c.report('left track dead, W 2s (must pull left)')
c = m808()
for _ in range(40):
    c.step(True, False, False, False)
c.hb = True
for _ in range(20):
    c.step(False, False, False, False)
c.report('m808 handbrake from ~2 m/s, 1s')

print('\n=== 8. low-speed stop (static stick): no 20 Hz yaw limit cycle ===')
c = warmup_m12()
for _ in range(40):
    c.step(True, False, True, False)
for _ in range(100):
    c.step(False, False, False, False)
c.report('W+A 2s then release all 5s')
c = warmup_m12()
for _ in range(40):
    c.step(True, False, True, False)
c.hb = True
for _ in range(100):
    c.step(False, False, True, False)
c.report('W+A 2s then handbrake+A 5s')

print('\n=== checks ===')
c = warmup_m12()
for _ in range(40):
    c.step(True, False, False, False)
assert abs(c.vmag - 8.0) < 1.0e-6, c.vmag
v0 = c.vmag
for _ in range(20):
    c.step(False, False, False, False)
assert abs((v0 - c.vmag) - 2.80) < 0.03, v0 - c.vmag
c = warmup_m12()
for _ in range(80):
    c.step(True, False, False, False)
vhold = c.vmag
p = (c.drag_acc) / (c.accel + c.drag_acc)
for _ in range(160):
    c.step(True, False, False, False, pedal=p)
assert abs(c.vmag - vhold) < 1.0e-3, (vhold, c.vmag)
c = warmup_m12()
for _ in range(40):
    c.step(True, False, True, False)
radius = c.vmag / max(1.0e-9, abs(c.omega))
assert 6.5 < radius < 9.5, radius
c = warmup_m12()
for _ in range(40):
    c.step(False, False, True, False)
assert c.vmag < 1.0e-9 and abs(c.yaw) < 1.0e-9, (c.vmag, c.yaw)
c = warmup_m12()
for _ in range(40):
    c.step(True, False, True, False)
for _ in range(100):
    c.step(False, False, False, False)
assert c.vmag < 1.0e-9 and abs(c.omega) < 1.0e-9, (c.vmag, c.omega)
c = warmup_m12()
for _ in range(40):
    c.step(True, False, True, False)
c.hb = True
for _ in range(100):
    c.step(False, False, True, False)
assert c.vmag < 1.0e-9 and abs(c.omega) < 1.0e-9, (c.vmag, c.omega)
c = m808()
for _ in range(40):
    c.step(False, False, True, False)
assert c.yaw < -60.0, c.yaw
# m12 4WS full lock angles (front tan / (1+0.3)): ~24.0 deg front, rear 7.6 deg implicit.
c = warmup_m12()
assert 23.7 < math.degrees(c.max_steer) < 24.2, math.degrees(c.max_steer)
# drive torque bias: m12 JSON writes 0.7; first straight W tick splits engine force 30% front / 70% rear.
assert abs(c.drive_bias - 0.7) < 1.0e-9, c.drive_bias
c.step(True, False, False, False)
p = c.last_patches
assert abs(p[0][2] - p[1][2]) < 1e-6 and abs(p[2][2] - p[3][2]) < 1e-6
assert abs(p[2][2] / p[0][2] - 7.0 / 3.0) < 1.0e-3, (p[0][2], p[2][2])
c = warmup_m12(); c.drive_bias = 0.5
c.step(True, False, False, False)
p = c.last_patches
assert abs(p[2][2] / p[0][2] - 1.0) < 1.0e-6, (p[0][2], p[2][2])
# No 20 Hz chatter at an ordinary 8 m/s, front-8-degree corner: hold speed for 6 s, last 2 s tightly stable.
c = warmup_m12()
c.max_steer = math.radians(8.0)
for _ in range(40):
    c.step(True, False, False, False)
ped = 0.4
oms = []
for i in range(120):
    ped = max(0.0, min(1.0, ped + 0.3 * (8.0 - c.vmag)))
    c.step(True, False, True, False, pedal=ped)
    if i >= 80:
        oms.append(c.omega)
        assert not c.drifting and not c.wheelSpin, (i, c.drifting, c.wheelSpin)
assert max(oms) - min(oms) < 0.02, (min(oms), max(oms))
# Handbrake = ALL tyres locked: from 8 m/s the wheel angle follows A, but the car must not yaw at all.
c = warmup_m12()
for _ in range(40):
    c.step(True, False, False, False)
c.hb = True
for _ in range(10):
    c.step(False, False, True, False)
assert abs(c.steer) > 0.25, c.steer                      # steering wheel/tyre angle did move (rad)
assert abs(c.yaw) < 1.0e-6 and abs(c.omega) < 1.0e-6, (c.yaw, c.omega)
for _ in range(20):
    c.step(False, False, True, False)
assert c.vmag == 0.0, c.vmag
# Even out of a slide: with handbrake held, A vs D (different steering angles) stays essentially the
# same skid. Under the anisotropic ellipse the locked force magnitude changes slightly with the tyre
# orientation, but the force still opposes contact velocity - there is no normal steering authority.
c1 = warmup_m12(); c2 = warmup_m12()
for cc in (c1, c2):
    for _ in range(40):
        cc.step(True, False, True, False)
    cc.hb = True
for _ in range(10):
    c1.step(False, False, True, False)
    c2.step(False, False, False, True)
assert abs(c1.yaw - c2.yaw) < 0.5 and abs(c1.omega - c2.omega) < 0.05 and abs(c1.vmag - c2.vmag) < 0.2, \
    (c1.yaw, c2.yaw, c1.omega, c2.omega, c1.vmag, c2.vmag)
assert abs(c1.steer - c2.steer) > 0.1, (c1.steer, c2.steer)
# Friction ELLIPSE: existing tyre data has lateral semi-axis > longitudinal (offroad .80/.65 = 1.23x).
c = warmup_m12()
c.step(True, False, False, False)
cap_lat, cap_lon = c.last_total[4], c.last_total[5]
assert cap_lat > cap_lon and abs(cap_lat / cap_lon - 0.80 / 0.65) < 1.0e-3, (cap_lat, cap_lon)
# A straight foot-brake is limited by the longitudinal semi-axis: first tick decel = mu_lon*g.
c = warmup_m12()
for _ in range(40):
    c.step(True, False, False, False)
c.step(False, True, False, False)
assert abs((8.0 - c.vmag) / DT - c.mu_lon * G) < 0.05, (8.0 - c.vmag) / DT
# Handbrake holds on the wheeled longitudinal ellipse up to 28 deg; 30 deg exceeds mu_lon hold (~tan
# theta <= mu*cos): it slides (probe 6s v=.85). (0.8 circle used to hold 30.)
for deg, should_hold in ((28.0, True), (30.0, False)):
    c = warmup_m12(slope_deg=deg)
    c.hb = True
    for _ in range(120):
        c.step(False, False, False, False)
    if should_hold:
        assert c.vmag == 0.0, (deg, c.vmag)
    else:
        assert c.vmag > 0.1, (deg, c.vmag)
print('ALL CHECKS OK')
