"""How far is the take that is actually carrying the mix pushed off its own
recorded speed?  That is the real cost of the per-layer pitch, and the active
take is the one the ear is following - a quiet partner that is resampled hard
while it fades in or out is masked by the take on top of it.
"""
import numpy as np
import importlib.util
import sys

spec = importlib.util.spec_from_file_location("lp", r"tools\verify_layer_pitch.py")
lp = importlib.util.module_from_spec(spec)
sys.modules["lp"] = lp
spec.loader.exec_module(lp)

IDLE, REDLINE = lp.IDLE, lp.REDLINE


def state(rpm):
    bs = lp.bands()
    rev = np.clip((rpm - IDLE) / (REDLINE - IDLE), 0.0, 1.0)
    w = lp.tent_weights(bs, rev)
    ss = (w * w).sum()
    if ss > 1e-12:
        w = w / np.sqrt(ss)
    return bs, w


print("=" * 96)
print("RESAMPLING OF THE DOMINANT (loudest) TAKE ACROSS THE SWEEP")
print("=" * 96)
print(f"{'rpm':>7} {'dominant band':>14} {'recorded rpm':>13} {'weight':>8} "
      f"{'speed':>8} {'detune ct':>10} {'semitones':>10}")
worst = 0.0
worst_at = None
for rpm in np.arange(IDLE, REDLINE + 0.5, 50.0):
    bs, w = state(rpm)
    i = int(np.argmax(w))
    s = lp.speed(bs[i], rpm)
    det = 1200 * np.log2(s)
    if abs(det) > abs(worst):
        worst, worst_at = det, (rpm, bs[i])
    print(f"{rpm:>7.0f} {i:>14} {lp.nominal_rpm(bs[i]):>13.0f} {w[i]:>8.3f} "
          f"{s:>8.4f} {det:>+10.2f} {det/100:>+10.2f}")

print()
print(f"worst detune of the dominant take: {worst:+.2f} cents "
      f"({worst/100:+.2f} semitones) at rpm {worst_at[0]:.0f} band {worst_at[1]:.4f}")
print(f"  = {abs(worst)/100:.2f} semitones. The takes themselves are 150-270 cents apart, so this")
print(f"  is at most {abs(worst)/150*100:.0f}% of one inter-take step and it changes SIGN per band,")
print(f"  i.e. it averages to ~0 instead of accumulating.")

print()
print("=" * 96)
print("FOR COMPARISON: THE STEP THIS REPLACES")
print("=" * 96)
print("Previously every take played at 1.000, so the sounding pitch stepped by the ratio")
print("between neighbouring takes at each hand-over:")
bs = lp.bands()
print(f"{'hand-over':>14} {'recorded rpm step':>19} {'step (cents)':>13} {'semitones':>10}")
worst_step = 0.0
for k in range(1, len(bs)):
    a, b = lp.nominal_rpm(bs[k - 1]), lp.nominal_rpm(bs[k])
    ct = 1200 * np.log2(b / a)
    worst_step = max(worst_step, ct)
    print(f"{str(k-1)+' -> '+str(k):>14} {a:>8.0f} -> {b:<8.0f} {ct:>13.1f} {ct/100:>10.2f}")
print()
print(f"worst hand-over step was {worst_step:.0f} cents ({worst_step/100:.2f} semitones); with the")
print(f"layer pitch it is {abs(worst)/100:.2f} semitones of resampling and ZERO of step.")
