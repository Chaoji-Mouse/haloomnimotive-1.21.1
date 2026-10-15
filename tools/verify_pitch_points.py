"""Point-by-point check of the sounding pitch, at the mixer's own audibility
threshold, plus a hunt for any kink left in the curve.

The mixer drives a voice to SILENT_VOLUME (1e-4, -80 dB) when its weight is
below 1e-3; after the master gain that is around -60 dB, i.e. nothing.  So a
voice only counts here when its weight clears the threshold the mixer itself
uses to decide what is "sounding" (the same 1e-3 it prints in its diagnostic).
"""
import numpy as np
import importlib.util
import sys

spec = importlib.util.spec_from_file_location(
    "lp", r"tools\verify_layer_pitch.py")
lp = importlib.util.module_from_spec(spec)
sys.modules["lp"] = lp
spec.loader.exec_module(lp)

IDLE, REDLINE = lp.IDLE, lp.REDLINE
AUDIBLE = 1.0e-3


def state(rpm):
    bs = lp.bands()
    rev = np.clip((rpm - IDLE) / (REDLINE - IDLE), 0.0, 1.0)
    w = lp.tent_weights(bs, rev)
    ss = (w * w).sum()
    if ss > 1e-12:
        w = w / np.sqrt(ss)
    return bs, w


print("=" * 96)
print("WEIGHTS AND SPEEDS AROUND THE 0->1 HAND-OVER (idle 800, band 1 at 1345 rpm)")
print("=" * 96)
print(f"{'rpm':>7} {'w[0]':>8} {'w[1]':>8} {'spd[0]':>8} {'spd[1]':>8} {'sum sq':>8}")
for rpm in (800, 900, 1000, 1072, 1100, 1200, 1273, 1345, 1400):
    bs, w = state(rpm)
    ss = (lp.tent_weights(bs, (rpm - IDLE) / (REDLINE - IDLE)) ** 2).sum()
    print(f"{rpm:>7} {w[0]:>8.4f} {w[1]:>8.4f} {lp.speed(bs[0],rpm):>8.4f} "
          f"{lp.speed(bs[1],rpm):>8.4f} {ss:>8.4f}")

print()
print("=" * 96)
print("SAME, AT THE 4->5 HAND-OVER (2982 / 3527 rpm)")
print("=" * 96)
print(f"{'rpm':>7} {'w[3]':>7} {'w[4]':>7} {'w[5]':>7} {'w[6]':>7} "
      f"{'spd[4]':>8} {'spd[5]':>8} {'snd4':>9} {'snd5':>9} {'gap ct':>8}")
for rpm in (3100, 3150, 3200, 3255, 3300, 3350, 3400, 3450):
    bs, w = state(rpm)
    s4, s5 = lp.speed(bs[4], rpm), lp.speed(bs[5], rpm)
    f4, f5 = s4 * lp.nominal_rpm(bs[4]), s5 * lp.nominal_rpm(bs[5])
    print(f"{rpm:>7} {w[3]:>7.3f} {w[4]:>7.3f} {w[5]:>7.3f} {w[6]:>7.3f} "
          f"{s4:>8.4f} {s5:>8.4f} {f4:>9.1f} {f5:>9.1f} "
          f"{1200*np.log2(f4/f5):>+8.2f}")

print()
print("=" * 96)
print("AUDIBLE-TAKE RESAMPLING (weight >= mixer's audible threshold)")
print("=" * 96)
worst = 0.0
worst_at = None
for rpm in np.arange(IDLE, REDLINE + 0.5, 1.0):
    bs, w = state(rpm)
    for i, b in enumerate(bs):
        if w[i] < AUDIBLE:
            continue
        det = abs(1200 * np.log2(lp.speed(b, rpm)))
        if det > worst:
            worst, worst_at = det, (rpm, b, w[i])
rpm, b, wt = worst_at
print(f"worst audible resampling: {worst:.2f} cents ({worst/100:.2f} semitones)")
print(f"  at rpm {rpm:.0f}, band {b:.4f} (recorded at {lp.nominal_rpm(b):.0f} rpm), weight {wt:.3f}")
print(f"  that take's own nominal rpm is {lp.nominal_rpm(b):.0f}, i.e. the engine is "
      f"{rpm/lp.nominal_rpm(b)-1:+.1%} away from where it was recorded")

print()
print("=" * 96)
print("PITCH TRAJECTORY, FINE GRID (looking for any kink)")
print("=" * 96)
print("The dominant take changes at each band centre; the pitch itself must not.")
print(f"{'band centre rpm':>16} {'pitch below':>13} {'pitch above':>13} {'jump ct':>9} "
      f"{'dominant take below/above':>28}")
bs = lp.bands()
for k in range(1, len(bs)):
    centre = lp.nominal_rpm(bs[k])


    def pitch_at(r):
        bb, ww = state(r)
        ps = np.array([lp.speed(x, r) * lp.nominal_rpm(x) for x in bb])
        return float((ww * ps).sum() / ww.sum())


    lo = pitch_at(centre - 0.5)
    hi = pitch_at(centre + 0.5)
    print(f"{centre:>16.0f} {lo:>13.3f} {hi:>13.3f} {1200*np.log2(hi/lo):>+9.4f} "
          f"{'band ' + str(k-1) + ' -> band ' + str(k):>28}")

print()
print("A jump here of ~0.1 cent is the 1-rpm sampling step; a hand-over STEP would be")
print("100-200 cents (the takes are 1.09x-1.17x apart, i.e. 150-270 cents).")
