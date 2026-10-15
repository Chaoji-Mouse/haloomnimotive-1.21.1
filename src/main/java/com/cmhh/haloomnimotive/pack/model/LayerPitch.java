package com.cmhh.haloomnimotive.pack.model;

// Playback speed for ONE loop layer, as a function of the engine's actual rpm.
//
// THE PROBLEM THIS SOLVES
//
// A pack's loops are takes of the real engine recorded at EQUALLY SPACED rpm - `idle`, `1`, `2`, ... `redline`,
// per the author. The mixer crossfades between the two layers whose bands bracket the current revs, so at any
// moment the mix is one take fading into the next.
//
// Playing every take at its recorded speed (speed 1.0, which is what this used to do) makes that hand-over
// AUDIBLE AS A STEP: take k is a recording of rpm A and take k+1 a recording of rpm B, so the moment the mix
// leans from one onto the other the pitch jumps by B/A. On the shipped v8 set, whose neighbouring takes were
// measured one step apart by spectral rescaling, that is a 9-13% jump per hand-over - a semitone and a half to
// two semitones, right at the boundary, and it is what "the pitch is not smooth between layers" is.
//
// THE MODEL
//
// Each layer's band IS its own recorded rpm, on the same uniformly spaced ladder the takes were recorded on:
//
//     nominalRpm(band) = idle + band * (redline - idle)
//     speed(band, rpm) = rpm / nominalRpm(band)
//
// So a take plays at exactly its recorded speed (1.0) when the engine is at the rpm that take was recorded at,
// which is its own band centre, and it is resampled by however far the engine has moved from there - the same
// way a real engine's pitch tracks its speed.
//
// WHY THIS MAKES A HAND-OVER AS CLEAN AS A UNIFORM LADDER ALLOWS
//
// At the boundary between band k and band k+1 the engine is at one rpm, and both layers are handed THE SAME
// rpm and asked for their speed: layer k is pushed ABOVE its recorded rpm, layer k+1 pulled BELOW its, by the
// same band step.
//
// What that does NOT do is make the two sounding pitches equal, and an earlier version of this comment claimed
// it did ("the two corrections meet in the middle"). Measured with this class (tools/PitchContinuityProbe.java),
// at the midpoint of the band step the two takes disagree by
//
//     v12 (35 layers, step 191 rpm):  band 0->1 = 1.2390 vs 1.0000  ->  371 cents
//     v8  (10 layers, step 689 rpm):  band 0->1 = 1.8611 vs 1.0000  -> 1075 cents
//
// i.e. the disagreement is `nu_{k+1}/nu_k`, which is 1 + h/nu_k, and it is WORST AT THE BOTTOM (small nu_k).
// The two corrections can only meet exactly if the ladder advances by a constant RATIO, making the boundary rpm
// the GEOMETRIC mean; `idle + band*(redline-idle)` advances by a constant DIFFERENCE. Switching to a geometric
// ladder would cut the V12's disagreement to 113 cents and the V8's to 417 - but it would also mean playing
// every take at a pitch it was not recorded at (up to 1.128x instead of 1.119x), changing the character of the
// samples, which is the thing this curve exists to preserve.
//
// The arithmetic ladder is therefore kept deliberately, and it is a good choice rather than a compromise: on a
// uniform ladder it MINIMISES the disagreement, because `1 + h/nu_k` is smallest when the steps are smallest -
// which is why a 35-layer pack disagrees three times LESS at a hand-over than a 10-layer one. A dense pack
// needs no help here; its problem is the NUMBER of hand-overs, not their pitch (see
// EngineSoundManager.MIX_MAX_BANDS_PER_TICK).
//
// The correction is monotonic and continuous across the whole range, so the sounding pitch rises smoothly with
// the revs instead of stepping at every band. The most any take is ever resampled is half a band step: 195
// cents (1.119x) on the V12, 620 cents (1.431x) on the V8. That is the price of covering a continuous rev range
// with a finite set of recordings, and it shrinks as a pack gets denser.
//
// This REPLACES an earlier flat-at-1.0 curve that rejected all resampling. That rejection was right about the
// failure it was fixing - a pack-wide sweep detuned every take away from its recording for no reason - and
// wrong about the conclusion: refusing to resample AT ALL is what produced the pitch step at every hand-over.
// The distinction is that this curve is anchored to each take's OWN recorded rpm, so it is the identity at
// every band centre rather than a global detune.
public final class LayerPitch {

    // Safety rails only. Minecraft's SoundInstance treats the pitch as a raw playback rate, so a non-positive or
    // absurd value would be a bug rather than a tuning choice; the model itself stays well inside these for any
    // sane idle/redline pair.
    public static final float MIN_SPEED = 0.50F;
    public static final float MAX_SPEED = 2.00F;

    private LayerPitch() {
    }

    // The rpm a take on `band` was recorded at, given the engine it is being played on. Band 0 is the idle stop,
    // band 1 the redline, which is exactly how the pack's knots are authored (see EngineSoundSpec).
    public static double nominalRpm(float band, double idleRpm, double redlineRpm) {
        return idleRpm + band * (redlineRpm - idleRpm);
    }

    // The playback speed for a take on `band` while the engine is at `rpm`.
    //
    // The rpm is clamped to the idle stop first: the rev scale is measured from the idle stop, so below it there
    // is no slower take to move onto and pitching down would only make the idle take sound like a stall. Redline
    // and above is a free-revving engine being held against the limiter, where a rising pitch is correct, so the
    // upper end is left alone apart from MAX_SPEED.
    public static float speed(float band, double rpm, double idleRpm, double redlineRpm) {
        double nominal = nominalRpm(band, idleRpm, redlineRpm);
        if (!(nominal > 0.0) || !Double.isFinite(nominal)) {
            return 1.0F;
        }
        double at = Math.max(rpm, idleRpm);
        if (!Double.isFinite(at)) {
            return 1.0F;
        }
        double ratio = at / nominal;
        if (ratio < MIN_SPEED) {
            return MIN_SPEED;
        }
        if (ratio > MAX_SPEED) {
            return MAX_SPEED;
        }
        return (float) ratio;
    }
}
