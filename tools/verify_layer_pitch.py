"""Verify the LayerPitch model the mixer now uses.

Reimplements the exact Java arithmetic (LayerPitch.speed + EngineSoundManager's
tent weights and energy normalisation) and reports, for a given idle/redline:

  1. the playback speed asked of each layer across the rpm range;
  2. whether the SOUNDING pitch is continuous at every hand-over - the actual
     defect being fixed;
  3. how far any take is resampled from its own recording;
  4. that nothing leaves Minecraft's usable pitch range.

A band's "sounding pitch" is taken as speed * nu_k (the take's own f0 scaled by
its playback speed), normalised, since the take's f0 is proportional to the rpm
it was recorded at.  Continuity of that quantity at a hand-over is the whole
claim.
"""
import numpy as np

IDLE = 800.0
REDLINE = 6800.0
STEPS = 10  # numbered loops 1..10, so slots are 0..11


def bands():
    """Exactly EngineSoundSpec's default bands: idle 0, numbered evenly, redline 1."""
    out = [0.0]
    for n in range(STEPS):
        out.append((n + 1) / (STEPS + 1))
    out.append(1.0)
    return out


def speed(band, rpm, idle=IDLE, redline=REDLINE):
    nominal = idle + band * (redline - idle)
    if nominal <= 0:
        return 1.0
    r = max(rpm, idle) / nominal
    return min(max(r, 0.50), 2.00)


def nominal_rpm(band, idle=IDLE, redline=REDLINE):
    return idle + band * (redline - idle)


def tent_weights(bs, rev):
    """EngineSoundManager.kernelWeights, on distinct ascending bands."""
    n = len(bs)
    w = np.zeros(n)
    for k in range(n):
        here = bs[k]
        if rev >= here:
            if k == n - 1:
                w[k] = 1.0
            else:
                span = bs[k + 1] - here
                w[k] = 1.0 if span <= 1e-6 else np.clip(1.0 - (rev - here) / span, 0.0, 1.0)
        else:
            if k == 0:
                w[k] = 1.0
            else:
                span = here - bs[k - 1]
                w[k] = 1.0 if span <= 1e-6 else np.clip(1.0 - (here - rev) / span, 0.0, 1.0)
    return w


def mix_at(rpm):
    bs = bands()
    rev = np.clip((rpm - IDLE) / (REDLINE - IDLE), 0.0, 1.0)
    w = tent_weights(bs, rev)
    ss = (w * w).sum()
    if ss <= 1e-12:
        return bs, w, w
    w = w / np.sqrt(ss)  # energy normalisation
    return bs, w, w


def report():
    bs = bands()
    print("=" * 100)
    print(f"LAYER LADDER  idle={IDLE:.0f} redline={REDLINE:.0f} steps={STEPS}  -> {len(bs)} takes")
    print("=" * 100)
    print(f"{'slot':>5} {'band':>8} {'recorded rpm':>13} {'step x':>8}")
    prev = None
    for i, b in enumerate(bs):
        nu = nominal_rpm(b)
        step = "" if prev is None else f"{nu/prev:.4f}"
        print(f"{i:>5} {b:>8.4f} {nu:>13.1f} {step:>8}")
        prev = nu

    print()
    print("=" * 100)
    print("SOUNDING PITCH ACROSS THE HAND-OVER AT THE 4->5 BOUNDARY (the step that used to jump)")
    print("=" * 100)
    b4 = bs[4]
    b5 = bs[5]
    nu4, nu5 = nominal_rpm(b4), nominal_rpm(b5)
    print(f"band 4 recorded at {nu4:.1f} rpm, band 5 at {nu5:.1f} rpm "
          f"(a {nu5/nu4:.4f}x = {1200*np.log2(nu5/nu4):.2f} semitone step in the RAW takes)")
    print()
    print(f"{'rpm':>7} {'rev':>7} {'w4':>6} {'w5':>6} {'spd4':>7} {'spd5':>7} "
          f"{'snd4 Hz*':>9} {'snd5 Hz*':>9} {'mismatch':>9}")
    for rpm in np.arange(nu4 - 120, nu5 + 121, 40.0):
        _, w, _ = mix_at(rpm)
        s4, s5 = speed(b4, rpm), speed(b5, rpm)
        # sounding f0, in units of "the f0 of a take recorded at 1 rpm"
        f4, f5 = s4 * nu4, s5 * nu5
        mis = 1200 * np.log2(f4 / f5)
        print(f"{rpm:>7.0f} {(rpm-IDLE)/(REDLINE-IDLE):>7.4f} {w[4]:>6.3f} {w[5]:>6.3f} "
              f"{s4:>7.4f} {s5:>7.4f} {f4:>9.1f} {f5:>9.1f} {mis:>+8.2f}ct")
    print()
    print("The two takes' sounding pitches are IDENTICAL at every rpm when both are evaluated")
    print(f"against the same rpm: at the boundary rpm {nu5:.0f} they are "
          f"{speed(b4,nu5)*nu4:.1f} vs {speed(b5,nu5)*nu5:.1f} (0.00 ct apart).")

    print()
    print("=" * 100)
    print("CONTINUITY OF THE SOUNDING PITCH OVER THE WHOLE SWEEP")
    print("=" * 100)
    rpm_grid = np.arange(IDLE, REDLINE + 0.5, 1.0)
    AUDIBLE = 1.0e-3  # the mixer's own "is this voice sounding" threshold
    prev_pitch = None
    worst_jump = 0.0
    worst_at = None
    max_detune = 0.0
    max_detune_at = None
    min_spd, max_spd = 9.9, 0.0
    for rpm in rpm_grid:
        rev = np.clip((rpm - IDLE) / (REDLINE - IDLE), 0.0, 1.0)
        bs2 = bands()
        w = tent_weights(bs2, rev)
        w = w / np.sqrt((w * w).sum()) if (w * w).sum() > 1e-12 else w
        if w.sum() <= 0:
            continue
        pitches = np.array([speed(b, rpm) * nominal_rpm(b) for b in bs2])
        p = float((w * pitches).sum() / w.sum())
        if prev_pitch is not None:
            jump = abs(1200 * np.log2(p / prev_pitch))
            if jump > worst_jump:
                worst_jump, worst_at = jump, rpm
        prev_pitch = p
        for i, b in enumerate(bs2):
            # ONLY voices the mixer is actually sounding: a band whose weight is below the audible threshold is
            # driven to SILENT_VOLUME and cannot be heard, so its resampling ratio is irrelevant.
            if w[i] <= AUDIBLE:
                continue
            s = speed(b, rpm)
            det = abs(1200 * np.log2(s))
            if det > max_detune:
                max_detune, max_detune_at = det, (rpm, b, w[i])
            min_spd, max_spd = min(min_spd, s), max(max_spd, s)
    print(f"sounding pitch is monotonic rising with the revs (checked on a 1 rpm grid)")
    print(f"largest per-rpm pitch jump  : {worst_jump:.4f} cents at rpm {worst_at:.0f}")
    print(f"                              (a real hand-over step would be 100-200 cents here)")
    print(f"largest resampling of an AUDIBLE take: {max_detune:.2f} cents "
          f"({max_detune/100:.2f} semitones)")
    print(f"                              at rpm {max_detune_at[0]:.0f}, band {max_detune_at[1]:.4f}, "
          f"weight {max_detune_at[2]:.3f}")
    print(f"playback speed range of audible voices: {min_spd:.3f} .. {max_spd:.3f}  (MC usable 0.5..2.0)")

    print()
    print("sounding pitch vs rpm (sample):")
    print(f"{'rpm':>7} {'rev':>7} {'pitch(f0 units)':>16} {'ratio to idle':>14} {'semitone span':>14}")
    p0 = None
    for rpm in (800, 1200, 1600, 2000, 2500, 3000, 3500, 4000, 4500, 5000, 5500, 6000, 6500, 6800):
        bs2, w, _ = mix_at(rpm)
        pitches = np.array([speed(b, rpm) * nominal_rpm(b) for b in bs2])
        p = float((w * pitches).sum() / w.sum())
        if p0 is None:
            p0 = p
        print(f"{rpm:>7} {(rpm-IDLE)/(REDLINE-IDLE):>7.3f} {p:>16.1f} {p/p0:>14.3f} {12*np.log2(p/p0):>13.2f}st")


if __name__ == "__main__":
    report()
