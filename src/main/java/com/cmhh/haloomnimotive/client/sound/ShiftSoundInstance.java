package com.cmhh.haloomnimotive.client.sound;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;

// The gear-change one-shot: a short, NON-looping clunk fired once whenever a shift starts (the pack's
// optional shift.ogg - docs/engine-sound.md).
//
// Deliberately a separate voice from the engine mix. The engine layers are crossfaded by revs and run for
// as long as the engine does; this is a discrete event with its own length (a fraction of a second), so it
// must not be tied to the mix's weights or to the vehicle's rev range at all. One voice is created per
// shift and simply plays itself out.
//
// Like EngineSoundInstance it builds its own `Sound` and overrides resolve(), so the pack needs no
// sounds.json (see that class for the full reasoning).
//
// It is NOT a TickableSoundInstance: it does not need per-tick updates (it never loops and is anchored
// where the shift happened), so the manager plays it directly and reaps it once SoundManager.isActive()
// reports it finished.
public class ShiftSoundInstance extends AbstractSoundInstance {

    // The same audible radius as the engine mix, so the clunk fades out with the rest of the vehicle.
    // NOTE: SoundEngine latches the attenuation range from getVolume() at play time, so this must start at
    // its full gain - which it does, because the manager sets the mix before playing it.
    public static final int AUDIBLE_RADIUS = EngineSoundInstance.AUDIBLE_RADIUS;

    private final VehicleWheelEntity vehicle;
    private final WeighedSoundEvents resolved;
    private final Sound oneShot;

    public ShiftSoundInstance(VehicleWheelEntity vehicle, ResourceLocation id, ResourceLocation directory) {
        super(SoundEvent.createVariableRangeEvent(directory), SoundSource.NEUTRAL,
                SoundInstance.createUnseededRandom());
        this.vehicle = vehicle;
        // stream=false / preload=false: a sub-second sample, so decode it whole and only when it is used.
        this.oneShot = new Sound(id, ConstantFloat.of(1.0F), ConstantFloat.of(1.0F), 1,
                Sound.Type.FILE, false, false, AUDIBLE_RADIUS);
        this.resolved = new WeighedSoundEvents(directory, null);
        this.resolved.addSound(this.oneShot);

        this.looping = false; // a one-shot: SoundEngine removes it once the buffer finishes
        this.attenuation = SoundInstance.Attenuation.LINEAR;
        // Anchored where the gear changed - a clunk is an event at a place, not something that follows the
        // vehicle around (unlike the engine mix, which is re-positioned every tick).
        this.x = vehicle.getX();
        this.y = vehicle.getY();
        this.z = vehicle.getZ();
    }

    // Bypass the sounds.json registry: the Sound is already known (see EngineSoundInstance.resolve).
    @Override
    public WeighedSoundEvents resolve(SoundManager manager) {
        this.sound = this.oneShot;
        return this.resolved;
    }

    // The vehicle can be destroyed mid-clunk; let the engine drop the voice with it.
    @Override
    public boolean canPlaySound() {
        return !this.vehicle.isRemoved() && this.vehicle.isAlive();
    }

    // Scales this voice's pitch. Used to give a downshift a lower clunk than an upshift when the pack ships a
    // single sample (the field itself is protected, so the manager cannot set it directly).
    public void mulPitch(float factor) {
        this.pitch *= factor;
    }
}
