"""Offline check of the takeoff tumble: angle between world-down and the detection face normal, and the
spin rate it produces (VehicleWheelEntity.applyTakeoffSpin). Not shipped - a numeric probe."""
import math

GAIN = 2.0
MAX_RATE = 90.0
MIN_TILT = 1.0

LOC = [(-1.345, 0.0, 2.315), (1.345, 0.0, 2.315), (-1.345, 0.0, -2.315), (1.345, 0.0, -2.315)]
HEIGHT = 2.0
CG = (0.0, 1.0, 0.0)
FACES = [(0, 1, 3, 2), (4, 5, 7, 6), (0, 1, 5, 4), (1, 3, 7, 5), (3, 2, 6, 7), (2, 0, 4, 6)]
NAMES = ["bottom", "top", "front", "right", "rear", "left"]


def rot_z(v, deg):
    r = math.radians(deg)
    c, s = math.cos(r), math.sin(r)
    return (v[0] * c - v[1] * s, v[0] * s + v[1] * c, v[2])


def rot_x(v, deg):
    r = math.radians(deg)
    c, s = math.cos(r), math.sin(r)
    return (v[0], v[1] * c - v[2] * s, v[1] * s + v[2] * c)


def body(p, pitch, roll):
    return rot_x(rot_z(p, -roll), -pitch)


def corners(pitch, roll):
    loc = list(LOC) + [(x, y + HEIGHT, z) for (x, y, z) in LOC]
    return [body(p, pitch, roll) for p in loc]


def face_of(ws):
    c = tuple(sum(w[i] for w in ws) / 8.0 for i in range(3))
    cg = body(CG, pitch_deg, roll_deg)
    best, bestf = None, 0
    for f, ring in enumerate(FACES):
        a, b, cc = ws[ring[0]], ws[ring[1]], ws[ring[2]]
        u = tuple(b[i] - a[i] for i in range(3))
        v = tuple(cc[i] - a[i] for i in range(3))
        n = (u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0])
        ln = math.sqrt(sum(t * t for t in n))
        n = (0.0, -1.0, 0.0) if ln < 1e-9 else tuple(t / ln for t in n)
        mid = tuple(sum(ws[i][k] for i in ring) / 4.0 for k in range(3))
        if sum(n[i] * (mid[i] - c[i]) for i in range(3)) < 0.0:
            n = tuple(-t for t in n)
        if n[1] >= -1e-6:
            continue
        f0 = ws[ring[0]]
        t = sum(n[i] * (cg[i] - f0[i]) for i in range(3)) / n[1]
        if t >= 0.0 and (best is None or t < best):
            best, bestf = t, f
    return bestf, ws, c


def report(pitch, roll):
    global pitch_deg, roll_deg
    pitch_deg, roll_deg = pitch, roll
    ws = corners(pitch, roll)
    f, ws, c = face_of(ws)
    # outward normal of that face
    ring = FACES[f]
    a, b, cc = ws[ring[0]], ws[ring[1]], ws[ring[2]]
    u = tuple(b[i] - a[i] for i in range(3))
    v = tuple(cc[i] - a[i] for i in range(3))
    n = (u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0])
    ln = math.sqrt(sum(t * t for t in n))
    n = tuple(t / ln for t in n)
    mid = tuple(sum(ws[i][k] for i in ring) / 4.0 for k in range(3))
    if sum(n[i] * (mid[i] - c[i]) for i in range(3)) < 0.0:
        n = tuple(-t for t in n)
    angle = math.degrees(math.acos(max(-1.0, min(1.0, -n[1]))))
    tilt = math.hypot(pitch, roll)
    rate = 0.0 if tilt < MIN_TILT else min(MAX_RATE, angle * GAIN)
    return f, angle, tilt, rate


print("%7s %7s | %-7s %8s %7s %9s %9s" % ("pitch", "roll", "face", "face°", "tilt°", "rate°/s", "rot/1.5s"))
for pitch, roll in [(10, 0), (20, 0), (30, 0), (40, 0), (60, 0), (80, 0),
                    (0, 20), (0, 40), (0, 53), (0, 60), (0, 90), (0, 180),
                    (20, 20), (30, 10), (-20, 0)]:
    f, angle, tilt, rate = report(pitch, roll)
    print("%7d %7d | %-7s %8.1f %7.1f %9.1f %9.0f" % (pitch, roll, NAMES[f], angle, tilt, rate, rate * 1.5))
