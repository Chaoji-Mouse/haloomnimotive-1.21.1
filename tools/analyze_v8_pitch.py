"""Layer -> nominal-RPM mapping for the v8 engine mix.

Goal: verify that the 12 loop takes are REAL recordings at (approximately)
equally spaced RPMs from idle to redline, because the per-layer pitch model
relies on it:

    nominalRpm(slot) = idleRpm + band(slot) * (redlineRpm - idleRpm)
    playbackSpeed(slot, rpm) = rpm / nominalRpm(slot)

Under that model the pitch is CONTINUOUS across a layer hand-over: at the
boundary both layers are asked for the same rpm, so they converge on the same
playback speed and there is no pitch step.

f0 is estimated with a harmonic sieve (sum of spectral magnitude at multiples of
the candidate), which is far more robust on engine noise than raw
autocorrelation - autocorrelation kept locking onto sub-harmonics (slots 1/2/8
came back at ~45 Hz, an octave+ below their neighbours, which is impossible in
an ascending rev sweep).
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


def f0_harmonic(x, sr, fmin=25.0, fmax=300.0, nharm=30, frame=16384, hop=8192):
    """Median harmonic-sieve f0 over frames.  Returns (f0, confidence)."""
    win = np.hanning(frame)
    freqs = np.fft.rfftfreq(frame, 1.0 / sr)
    lo_i = np.searchsorted(freqs, 20.0)
    hi_i = np.searchsorted(freqs, 1400.0)
    band = freqs[lo_i:hi_i]
    ests, confs = [], []
    for start in range(0, max(1, len(x) - frame), hop):
        seg = x[start:start + frame]
        if len(seg) < frame:
            break
        seg = (seg - seg.mean()) * win
        if np.sqrt((seg ** 2).mean()) < 1e-5:
            continue
        mag = np.abs(np.fft.rfft(seg))
        spec = mag[lo_i:hi_i]
        # local peak picking: only spectral peaks may count as harmonics
        peaks = np.zeros_like(spec, dtype=bool)
        peaks[1:-1] = (spec[1:-1] > spec[:-2]) & (spec[1:-1] >= spec[2:])
        if not peaks.any():
            continue
        pf = band[peaks]
        pm = spec[peaks]
        best, best_f0 = -1.0, float("nan")
        cand = np.arange(fmin, fmax, 0.25)
        for f0 in cand:
            nums = np.arange(1, nharm + 1)
            hs = f0 * nums
            keep_h = hs <= 1300.0
            hs = hs[keep_h]
            nums = nums[keep_h]
            if len(hs) < 3:
                continue
            # nearest spectral peak to each harmonic, within a quarter-harmonic
            tol = 0.25 * f0
            idx = np.searchsorted(pf, hs)
            idx = np.clip(idx, 1, len(pf) - 1)
            d = np.abs(pf[idx] - hs)
            d2 = np.abs(pf[idx - 1] - hs)
            take = np.where(d2 < d, idx - 1, idx)
            near = np.abs(pf[take] - hs)
            ok = near <= tol
            if ok.sum() < 3:
                continue
            # 1/h weighting: engine spectra tilt down, and it discourages
            # locking onto a high harmonic as if it were the fundamental
            score = float((pm[take][ok] / nums[ok]).sum())
            if score > best:
                best, best_f0 = score, f0
        if best <= 0:
            continue
        ests.append(best_f0)
        confs.append(best)
    if not ests:
        return float("nan"), 0.0
    ests = np.array(ests)
    confs = np.array(confs)
    # take the estimate from the most confident frames only
    keep = confs >= np.percentile(confs, 60)
    return float(np.median(ests[keep])), float(np.median(confs[keep]) / max(confs))


def main():
    print("=" * 108)
    print("HARMONIC-SIEVE f0 PER SLOT  (on-throttle takes)")
    print("=" * 108)
    hdr = f"{'slot':>5} {'name':>8} {'dur_s':>7} {'f0_Hz':>8} {'conf':>6} {'pred_f0':>9} {'meas/pred':>10} {'step_ratio':>11} {'pred_step':>10}"
    print(hdr)
    print("-" * 108)

    rows = []
    span = REDLINE_RPM - IDLE_RPM
    steps = len(SLOTS) - 1
    for i, name in enumerate(SLOTS):
        p = os.path.join(SRC, f"{name}.ogg")
        x, sr = load_mono(p)
        f0, conf = f0_harmonic(x, sr)
        band = i / steps
        rpm = IDLE_RPM + band * span
        rows.append(dict(slot=i, name=name, f0=f0, conf=conf, band=band, rpm=rpm,
                         dur=len(x) / sr))

    # predicted f0 is proportional to rpm; scale so the fit is over all slots
    good = [r for r in rows if np.isfinite(r["f0"])]
    if good:
        rp = np.array([r["rpm"] for r in good])
        f0m = np.array([r["f0"] for r in good])
        k = float((rp * f0m).sum() / (rp * rp).sum())  # through origin
        for r in rows:
            r["pred"] = k * r["rpm"]
    prev = None
    for r in rows:
        ratio = r["f0"] / r["pred"] if np.isfinite(r["f0"]) else float("nan")
        step = "" if prev is None else f"{r['f0']/prev:.4f}"
        pstep = "" if prev is None else f"{r['pred']/prev_pred:.4f}"
        print(f"{r['slot']:>5} {r['name']:>8} {r['dur']:>7.3f} {r['f0']:>8.1f} {r['conf']:>6.2f} "
              f"{r['pred']:>9.1f} {ratio:>10.3f} {step:>11} {pstep:>10}")
        prev = r["f0"] if np.isfinite(r["f0"]) else prev
        prev_pred = r["pred"]

    print()
    print("=" * 108)
    print("GOODNESS OF THE 'EQUAL RPM SPACING' HYPOTHESIS")
    print("=" * 108)
    print("If pitch is proportional to rpm, f0/redline_f0 should equal rpm/redline_rpm.")
    print(f"{'slot':>5} {'rpm':>7} {'rpm/redline':>12} {'f0/redline':>11} {'deviation':>10} {'semitones':>10}")
    f0r = rows[-1]["f0"]
    for r in rows:
        if not np.isfinite(r["f0"]) or not np.isfinite(f0r):
            continue
        a = r["rpm"] / REDLINE_RPM
        b = r["f0"] / f0r
        dev = b / a - 1.0
        semi = 12 * np.log2(b / a) if b > 0 and a > 0 else float("nan")
        print(f"{r['slot']:>5} {r['rpm']:>7.0f} {a:>12.3f} {b:>11.3f} {dev:>+10.1%} {semi:>+10.2f}")

    print()
    print("=" * 108)
    print("PITCH CONTINUITY UNDER THE PROPOSED MODEL")
    print("=" * 108)
    print("speed_k(rpm) = rpm / nominalRpm_k,  nominalRpm_k = idle + band_k*(redline-idle)")
    print("At a hand-over both layers are evaluated at the SAME rpm, so speeds match exactly.")
    print()
    print(f"{'rpm':>7} {'layer A':>9} {'spd A':>8} {'layer B':>9} {'spd B':>8} {'jump':>7}")
    for rpm in (800, 2000, 3350, 4500, 5200, 6073, 6500, 6800, 7200):
        rev = (rpm - IDLE_RPM) / span
        pos = rev * steps
        k = int(np.clip(np.floor(pos), 0, steps))
        k2 = min(k + 1, steps)
        s1 = rpm / (IDLE_RPM + (k / steps) * span)
        s2 = rpm / (IDLE_RPM + (k2 / steps) * span)
        print(f"{rpm:>7} {SLOTS[k]:>9} {s1:>8.3f} {SLOTS[k2]:>9} {s2:>8.3f} {abs(s1-s2):>7.3f}")

    print()
    print("worst-case playback speed over the whole range:")
    worst = 0.0
    worst_at = None
    for rpm in np.arange(400.0, 8000.0, 5.0):
        rev = (rpm - IDLE_RPM) / span
        pos = np.clip(rev, 0.0, 1.0) * steps
        k = int(np.clip(np.floor(pos), 0, steps))
        k = min(k, steps - 1) if rev < 1.0 else steps
        s = rpm / (IDLE_RPM + (k / steps) * span)
        if s > worst:
            worst, worst_at = s, (rpm, SLOTS[k])
    print(f"  max speed = {worst:.3f} at rpm={worst_at[0]:.0f} layer {worst_at[1]}  (MC safe range 0.5..2.0)")


if __name__ == "__main__":
    main()
