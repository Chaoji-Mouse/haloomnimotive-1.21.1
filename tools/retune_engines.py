"""Rewrite every engine's redline / torque tail / fallback speed nodes so the V12 tops out at 140 km/h.

Scale is applied to the REDLINE (the only quantity that sets top speed - see docs/powertrain.md 4.4), and the
legacy `acceleration phase` speed nodes are rescaled so the no-gearbox fallback tops out at the same speed.
The tank engine (heavy_dieselengine_v12) is left untouched on purpose.
"""
import json
import math
import pathlib
import sys

# km/h per rpm for a multi-gear box:  top gear x final drive = 0.85 x 5.88 = 4.998 (trans_6sp), tire R=0.36
K_COMBUSTION = 2.0 * math.pi * 0.36 * 3.6 / (60.0 * 0.85 * 5.88)
# single-speed electric box: 1.96 x 6.94 = 13.6024 (trans_ele)
K_ELECTRIC = 2.0 * math.pi * 0.36 * 3.6 / (60.0 * 1.96 * 6.94)

V12_OLD_KMH = 7300.0 * K_COMBUSTION       # 198.23
TARGET_KMH = 140.0
SCALE = TARGET_KMH / V12_OLD_KMH

ENGINES = pathlib.Path("src/main/resources/packs/default_vehicle/data/attachments/engine")
SKIP = {"heavy_dieselengine_v12"}


def interpolate(nodes, rpm):
    """Torque at `rpm` on the authored piecewise-linear curve."""
    if rpm <= nodes[0]["rpm"]:
        return nodes[0]["torque"]
    for a, b in zip(nodes, nodes[1:]):
        if rpm <= b["rpm"]:
            span = b["rpm"] - a["rpm"]
            t = 0.0 if span <= 1e-6 else (rpm - a["rpm"]) / span
            return a["torque"] + (b["torque"] - a["torque"]) * t
    return nodes[-1]["torque"]


def power_peak(nodes, idle, redline):
    """Same 25 rpm scan the game uses (EngineCurve.powerPeakRpm), clamped to the rev range."""
    best_rpm, best = idle, -1.0
    rpm = idle
    while rpm <= redline:
        power = interpolate(nodes, rpm) * rpm
        if power > best:
            best, best_rpm = power, rpm
        rpm += 25.0
    return min(best_rpm, redline)


def main():
    print("scale = %.6f   (V12 %.2f km/h -> %.2f km/h)" % (SCALE, V12_OLD_KMH, TARGET_KMH))
    print()
    print("%-24s %8s %8s %8s %10s %10s" % ("engine", "redline", "new", "shiftUp", "old km/h", "new km/h"))
    for path in sorted(ENGINES.glob("*.json")):
        data = json.loads(path.read_text(encoding="utf-8"))
        eid = data["id"]
        if eid in SKIP:
            print("%-24s   (tank engine - unchanged)" % eid)
            continue
        k = K_ELECTRIC if eid == "electricmotor" else K_COMBUSTION
        engine = data["engine"]
        old_redline = engine["redline"]
        new_redline = round(old_redline * SCALE)
        target = new_redline * k
        old_top = old_redline * k
        idle = engine["idle rpm"]

        nodes = engine["torque"]
        if new_redline < nodes[-1]["rpm"]:
            # Trim the curve's tail onto the new limiter: same line, so torque below the limiter is unchanged.
            tail = interpolate(nodes, new_redline)
            nodes = nodes[:-1] + [{"rpm": new_redline, "torque": round(tail, 1)}]
            if nodes[-1]["rpm"] <= nodes[-2]["rpm"]:
                sys.exit("ERROR %s: trimmed node collides with the previous one" % eid)
        engine["torque"] = nodes
        engine["redline"] = new_redline
        shift_up = power_peak(nodes, idle, new_redline)

        phases = data["acceleration phase"]
        last = phases[-1]["speed"]
        factor = target / last
        for p in phases:
            p["speed"] = round(p["speed"] * factor, 1)

        path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        print("%-24s %8d %8d %8d %10.1f %10.1f" % (eid, old_redline, new_redline, shift_up, old_top, target))


if __name__ == "__main__":
    main()
