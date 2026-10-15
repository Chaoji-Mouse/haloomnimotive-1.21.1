package com.cmhh.haloomnimotive.client.sound;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.pack.model.EngineSoundSpec;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.valueproviders.ConstantFloat;

// One VOICE of a vehicle's engine: a seamless loop built straight from an .ogg inside the content pack.
//
// Minecraft normally only plays audio a `sounds.json` registered, because AbstractSoundInstance.resolve()
// looks the instance's location up in the SoundManager's registry and silently falls back to a volume-0
// "empty" sound when it misses. That would force every content pack to hand-write a sounds.json next to
// its .ogg files, which is exactly the boilerplate this mod's pack system exists to avoid. So this class
// overrides resolve() and hands the engine the Sound it built itself - a FILE sound pointing at the
// pack's own <ns>:sounds/... resource. A pack therefore only has to drop
// idle/low/medium/high/redline.ogg into the folder its engine JSON names, and audio - like
// geo/textures/animations - stays entirely data-driven with no registration anywhere
// (docs/engine-sound.md).
//
// This is one voice of the mix: EngineSoundManager builds one per EngineSoundSpec layer and owns the
// RPM -> (volume, pitch) maths that makes the set sound like one engine. Everything here is per voice:
// where it is, how loud, and the attenuation range it was started with.
public class EngineSoundInstance extends AbstractTickableSoundInstance {

    // Audible radius in blocks. This DOUBLE-DUTIES: it is both the voice's attenuation distance and the
    // master-distance fade the manager applies on top (EngineSoundManager.distanceFade). Setting it well
    // above vanilla's 16 keeps a neighbouring vehicle audible instead of cutting off a few blocks away.
    // NOTE: SoundEngine reads the range from getVolume() ONCE, when the sound starts, so a voice must
    // start at its full gain for this to take effect - which is why the mix only ramps volume after the
    // first tick (see EngineSoundManager.updateVehicle).
    public static final int AUDIBLE_RADIUS = 48;

    private final VehicleWheelEntity vehicle;

    // Prebuilt once: resolve() may be called while a voice is being (re)started, so it stays
    // allocation-free. A weight of 1 makes getSound() deterministically return this exact sound.
    private final WeighedSoundEvents resolved;
    private final Sound loop;

    // Mix state, pushed in every tick by EngineSoundManager and read back once per frame by the audio
    // engine through the getVolume()/getPitch() overrides below.
    private float masterVolume = 1.0F;
    private float pitch = 1.0F;

    public EngineSoundInstance(VehicleWheelEntity vehicle, EngineSoundSpec.Layer layer, ResourceLocation directory) {
        // All voices of one engine share the engine's sound DIRECTORY as their event location, so they
        // read as a group in the sound debug overlay. The audio itself is always the layer's own file.
        super(SoundEvent.createVariableRangeEvent(directory), SoundSource.NEUTRAL,
                SoundInstance.createUnseededRandom());
        this.vehicle = vehicle;
        // stream=false (load the whole loop into an OpenAL buffer - these are short seamless loops) and
        // preload=false (a parked vehicle should not cost a decode per engine).
        // NOTE: `Sound` is built from the vanilla ID, NOT the file path - Sound.getPath() re-adds
        // "sounds/" and ".ogg" when it loads the resource (see EngineSoundSpec's note on the two paths).
        this.loop = new Sound(layer.id(), ConstantFloat.of(1.0F), ConstantFloat.of(1.0F), 1,
                Sound.Type.FILE, false, false, AUDIBLE_RADIUS);
        // The event location is the engine's sound DIRECTORY, so the whole voice group reads as one entry
        // in the sound debug overlay.
        this.resolved = new WeighedSoundEvents(directory, null);
        this.resolved.addSound(this.loop);

        this.looping = true;
        this.attenuation = SoundInstance.Attenuation.LINEAR;
        this.positionAt(1.0F); // start at the vehicle's current position (no lerp on the first tick)
    }

    // The engine is only on while the vehicle still exists and actually has a drivetrain. Returning false
    // makes SoundEngine.tickNonPaused() stop this voice, so a destroyed or un-equipped vehicle goes quiet
    // without the manager having to reap it by hand.
    @Override
    public boolean canPlaySound() {
        return !this.vehicle.isRemoved() && this.vehicle.isAlive() && this.vehicle.hasDrivetrain();
    }

    // CRITICAL for a crossfaded mix: SoundEngine.play() refuses to start a sound whose volume is 0 unless
    // this returns true ("Skipped playing sound, volume was zero") and never gives it a channel. In this
    // mix every layer except the one or two currently carrying weight is at exactly 0, and the engine
    // consumes the queue a tick AFTER the voices are created - so by then the mix has already zeroed the
    // layers it does not need yet. Without this override those layers are dropped forever and only the
    // layer active at spawn ever plays. Starting them silent lets the per-tick mix bring each one in.
    @Override
    public boolean canStartSilent() {
        return true;
    }

    // Bypass the sounds.json registry: the Sound is already known, so there is nothing to look up.
    // `sound` is the protected field AbstractSoundInstance's own getVolume()/getPitch()/getSound() read.
    @Override
    public WeighedSoundEvents resolve(SoundManager manager) {
        this.sound = this.loop;
        return this.resolved;
    }

    @Override
    public void tick() {
        // The mix values arrive from EngineSoundManager before the engine ticks the sound, so there is
        // nothing to advance here. The position is re-read every tick and interpolated per frame, which
        // follows the vehicle's own partial-tick smoothing.
        this.positionAt(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
    }

    // --- Mix controls (called by EngineSoundManager once per tick) ---
    public void setMix(float masterVolume, float pitch) {
        this.masterVolume = Mth.clamp(masterVolume, 0.0F, 1.0F);
        this.pitch = Mth.clamp(pitch, 0.05F, 4.0F);
    }

    @Override
    public float getVolume() {
        return this.masterVolume * super.getVolume(); // super mixes in the Sound's own 1.0 sample
    }

    @Override
    public float getPitch() {
        return this.pitch * super.getPitch();
    }

    // --- Position ---

    // Interpolated world position, so a 20 Hz vehicle step does not make the engine jitter between
    // blocks. xOld/yOld/zOld are vanilla's per-tick "previous position" fields, so this matches the
    // renderer's own interpolation exactly.
    public void positionAt(float partialTick) {
        this.x = Mth.lerp(partialTick, this.vehicle.xOld, this.vehicle.getX());
        this.y = Mth.lerp(partialTick, this.vehicle.yOld, this.vehicle.getY());
        this.z = Mth.lerp(partialTick, this.vehicle.zOld, this.vehicle.getZ());
    }
}
