"""Recover the RPM spacing of the v8 takes WITHOUT needing an absolute f0.

Single-take f0 estimation is unreliable here: at idle the V8 crank order sits
near 27 Hz and the firing order near 53 Hz, where the takes have little energy,
so any single-take estimator keeps locking onto an octave (or a 5th harmonic) of
the truth.  Slot 8/9/10 happened to read cleanly and their f0 ratios (0.961,
1.090) already match the equal-RPM-spacing prediction (0.959, 1.089).

So instead of estimating f0 per take, this measures the ratio BETWEEN takes by
spectral rescaling: if take B is take A played r times faster, then resampling
B's magnitude spectrum's frequency axis by r lines it up with A's.  That is
immune to octave errors - the h-th harmonic of B rescales onto the h-th harmonic
of A for every h simultaneously - and it is what we actually need, because the
pitch ratio between neighbouring layers is the quantity that decides whether a
hand-over is audible.

Output: the ratio between each consecutive pair, then a check of whether those
ratios follow a single linear RPM progression.
"""
import os
import numpy as np
import soundfile as sf

SRC = r"src\main\resources\packs\default_vehicle\assets\default_vehicle\sounds\appearance\v8"
SLOTS = ["idle"] + [str(i) for i in range(1, 11)] + ["redline"]
IDLE_RPM = 800.0
REDLINE_RPM = 6800.0


def load_mono(path):
    x, sr = sf.read(path, always_2d=True)
    return x.mean(axis=1).astype(np.float64), sr


def avg_spectrum(x, sr, frame=32768, hop=16384):
    """Average log-magnitude spectrum, lightly smoothed.  Averaging over frames
    kills the per-revolution modulation and leaves the harmonic template."""
    win = np.hanning(frame)
    acc = None
    n = 0
    for s in range(0, max(1, len(x) - frame), hop):
        seg = x[s:s + frame]
        if len(seg) < frame:
            break
        if np.sqrt((seg ** 2).mean()) < 1e-5:
            continue
        mag = np.abs(np.fft.rfft((seg - seg.mean()) * win))
        acc = mag if acc is None else acc + mag
        n += 1
    if acc is None:
        return None, None
    acc /= n
    freqs = np.fft.rfftfreq(frame, 1.0 / sr)
    # smooth over ~1/3 semitone-ish bins to reduce noise, keep harmonic peaks
    k = 5
    ker = np.ones(k) / k
    acc = np.convolve(acc, ker, mode="same")
    return freqs, 20 * np.log10(np.maximum(acc, 1e-12))


def best_ratio(fa, sa, fb, sb, rmin=0.5, rmax=2.0, band=(60.0, 1000.0), steps=400):
    """Ratio r such that B played r times faster aligns with A over `band`."""
    lo, hi = band
    grid = np.linspace(lo, hi, 1200)
    # interpolate A onto the grid
    A = np.interp(grid, fa, sa)
    A = A - A.mean()
    best, best_r = -2.0, float("nan")
    for r in np.linspace(rmin, rmax, steps):
        B = np.interp(grid / r, fb, sb, left=np.nan, right=np.nan)
        m = np.isfinite(B)
        if m.sum() < 300:
            continue
        bb = B[m] - B[m].mean()
        aa = A[m] - A[m].mean()
        d = np.sqrt((aa ** 2).sum() * (bb ** 2).sum())
        if d <= 0:
            continue
        c = float((aa * bb).sum() / d)
        if c > best:
            best, best_r = c, r
    return best_r, best


def main():
    specs = []
    for name in SLOTS:
        x, sr = load_mono(os.path.join(SRC, f"{name}.ogg"))
        f, s = avg_spectrum(x, sr)
        specs.append((f, s, len(x) / sr))
        print(f"loaded {name:>8}  {len(x)/sr:5.3f}s  bins={len(f)}")

    print()
    print("=" * 96)
    print("RATIO BETWEEN CONSECUTIVE TAKES (spectral rescaling, octave-proof)")
    print("=" * 96)
    print(f"{'pair':>16} {'ratio_meas':>11} {'corr':>7} {'pred_equal_rpm':>15} {'meas/pred':>10}")
    steps = len(SLOTS) - 1
    span = REDLINE_RPM - IDLE_RPM
    ratios = []
    for k in range(len(SLOTS) - 1):
        fa, sa, _ = specs[k]
        fb, sb, _ = specs[k + 1]
        r, c = best_ratio(fa, sa, fb, sb)
        rpmA = IDLE_RPM + (k / steps) * span
        rpmB = IDLE_RPM + ((k + 1) / steps) * span
        pred = rpmB / rpmA
        ratios.append((r, pred, c))
        print(f"{SLOTS[k]+'->'+SLOTS[k+1]:>16} {r:>11.4f} {c:>7.3f} {pred:>15.4f} {r/pred:>10.3f}")

    print()
    print("=" * 96)
    print("IS IT ONE LINEAR RPM PROGRESSION?")
    print("=" * 96)
    print("Under equal RPM spacing the ratio between neighbours is (N+k+1)/(N+k) where")
    print("N = idle/step.  Check whether the measured ratios are all >= 1 and fall")
    print("monotonically as k rises (the signature of a linear RPM ladder).")
    print()
    print(f"{'k':>3} {'measured':>9} {'monotonic?':>11} {'predicted':>10}")
    prev = None
    mono_ok = True
    for k, (r, pred, c) in enumerate(ratios):
        flag = "-"
        if prev is not None:
            flag = "ok" if r <= prev else "UP!"
            if r > prev:
                mono_ok = False
        print(f"{k:>3} {r:>9.4f} {flag:>11} {pred:>10.4f}")
        prev = r
    print()
    print(f"monotone decreasing: {mono_ok}")
    lo = min(r for r, _, _ in ratios)
    hi = max(r for r, _, _ in ratios)
    print(f"ratio range {lo:.4f} .. {hi:.4f}  (ratio of ratios {hi/lo:.3f})")

    print()
    print("=" * 96)
    print("CUMULATIVE PITCH vs CUMULATIVE RPM (all relative to idle take)")
    print("=" * 96)
    print(f"{'slot':>5} {'name':>8} {'meas pitch x':>13} {'rpm x':>8} {'semitones off':>14}")
    cum = 1.0
    for k in range(len(SLOTS)):
        if k > 0:
            cum *= ratios[k - 1][0]
        rpmx = (IDLE_RPM + (k / steps) * span) / IDLE_RPM
        semi = 12 * np.log2(cum / rpmx) if cum > 0 else float("nan")
        print(f"{k:>5} {SLOTS[k]:>8} {cum:>13.3f} {rpmx:>8.3f} {semi:>+14.2f}")


if __name__ == "__main__":
    main()
