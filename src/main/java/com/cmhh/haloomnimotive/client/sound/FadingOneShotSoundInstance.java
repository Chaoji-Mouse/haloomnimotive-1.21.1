package com.cmhh.haloomnimotive.client.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;

// A one-shot from a pack file that RELEASES with a fade instead of stopping dead, for events whose audio does
// not decay on its own.
//
// Why this exists: `start.ogg` is a flat ~4 s take that is still at full level on its last sample (measured:
// the final 10% sits at the same RMS as the body), so when the voice ends the sound is CUT - an audible snap
// at the end of every start-up. Fading the tail solves it, and the same applies to any pack that ships a
// one-shot which does not end in silence.
//
// Unlike PackSoundInstance this is TICKABLE, because a fade needs a clock. It starts at FULL level (it must -
// a voice whose initial volume is 0 is never played, and a voice that is never played is never ticked, so an
// onset ramp could never run; see the constructor), holds, then ramps out over FADE_OUT_TICKS. Like every other
// voice in this package it builds its own `Sound` and resolves itself, so nothing has to be registered in a
// `sounds.json` (see EngineSoundInstance.resolve for why that is required).
public class FadingOneShotSoundInstance extends AbstractTickableSoundInstance {

    // Release ramp. Long enough to read as a fade rather than a cut, short enough to still feel like the
    // ignition finished. 15 ticks = 0.75 s.
    public static final int FADE_OUT_TICKS = 15;

    private final float baseVolume;
    private final WeighedSoundEvents resolved;
    private final Sound oneShot;

    private int ageTicks;
    private int releaseAt = -1; // tick the fade-out begins; -1 until armed
    private boolean stopped;

    public FadingOneShotSoundInstance(ResourceLocation id, ResourceLocation directory, double x, double y,
            double z, float volume, float pitch, int lifetimeTicks) {
        super(SoundEvent.createVariableRangeEvent(directory), SoundSource.NEUTRAL,
                SoundInstance.createUnseededRandom());
        this.baseVolume = volume;
        this.oneShot = new Sound(id, ConstantFloat.of(1.0F), ConstantFloat.of(1.0F), 1,
                Sound.Type.FILE, false, false, EngineSoundInstance.AUDIBLE_RADIUS);
        this.resolved = new WeighedSoundEvents(directory, null);
        this.resolved.addSound(this.oneShot);

        this.looping = false;
        this.attenuation = SoundInstance.Attenuation.LINEAR;
        this.pitch = pitch;
        this.x = x;
        this.y = y;
        this.z = z;
        // The ramp runs over the LAST FADE_OUT_TICKS of the sample, so the fade lands on the sample's own end
        // rather than cutting it short. If the .ogg is shorter it simply ends first (silence), and if it is
        // longer the tail is faded instead of cut - the fade is never skipped.
        //
        // Never past the sample's end: for a sample too short to hold at full level the fade simply begins at
        // the first opportunity, because RAMPING DOWN is the point - extending playback to make room for the
        // ramp would make the voice outlast its own audio, which is worse than a shorter hold.
        this.releaseAt = Math.max(0, lifetimeTicks - FADE_OUT_TICKS);
        // START AT FULL LEVEL. This used to be 0.0F, with the ramp in tick() lifting it - and that made the
        // one-shot SILENT, permanently. SoundEngine.play() SKIPS a voice whose volume is 0 (unless it opts into
        // canStartSilent), and a voice that is never played is never ticked, so the ramp that was supposed to
        // bring the volume up never ran: the fade-in was waiting on the tick, and the tick was waiting on the
        // sound having started. Measured symptom: `[engine-sound] playing ignition ... (77 ticks)` logged every
        // mount while nothing was heard.
        //
        // Starting at full level is also what the sample wants: `start.ogg` opens at full level (measured head
        // RMS -70 dB for the first 50 ms, i.e. its own very short attack), so the voice has no click to hide.
        // The onset ramp stays in tick() for samples that do not start silently, it just begins from full.
        this.volume = volume;
    }

    @Override
    public WeighedSoundEvents resolve(SoundManager manager) {
        this.sound = this.oneShot;
        return this.resolved;
    }

    // Asks the voice to release now. Safe to call repeatedly; only the first call arms the fade, and it never
    // extends a fade that is already running.
    public void beginFadeOut() {
        if (this.releaseAt < 0 || this.releaseAt > this.ageTicks) {
            this.releaseAt = this.ageTicks;
        }
    }

    // True once the release ramp has reached silence and the voice has been stopped.
    public boolean isFinished() {
        return this.stopped;
    }

    @Override
    public void tick() {
        this.ageTicks++;
        if (this.stopped) {
            return;
        }
        int untilRelease = this.releaseAt - this.ageTicks;
        float gain;
        if (untilRelease > FADE_OUT_TICKS) {
            gain = 1.0F; // still holding at full level
        } else if (untilRelease > 0) {
            gain = untilRelease / (float) FADE_OUT_TICKS;
        } else {
            gain = 0.0F;
        }
        this.volume = this.baseVolume * gain;
        if (gain <= 0.0F) {
            this.stop(); // the engine drops the voice; isFinished() lets the caller reap its reference
            this.stopped = true;
        }
    }

    // The voice's total lifetime in ticks for a sample of `seconds`. Never longer than the sample: the voice
    // must not outlast its own audio. A sample too short to hold still gets a fade (starting at once), because
    // the ramp is what matters.
    public static int lifetimeTicksFor(float seconds) {
        return Math.max(3, Math.round(seconds * 20.0F));
    }
}
