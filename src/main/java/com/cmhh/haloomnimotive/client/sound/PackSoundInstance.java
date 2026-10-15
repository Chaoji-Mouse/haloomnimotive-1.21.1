package com.cmhh.haloomnimotive.client.sound;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;

// A one-shot voice built straight from a pack file, for every short event sound: impacts, landings and the
// tire squeal. It anchors itself where the event happened and plays once.
//
// The reason this class exists at all is resolve(): Minecraft only plays audio registered in a `sounds.json`,
// because AbstractSoundInstance.resolve() looks the instance up in the SoundManager's registry and silently
// falls back to a volume-0 "empty" sound when it misses. Building the Sound ourselves and returning it here
// is what lets a content pack ship audio with NO registration, exactly like its geo/textures/animations
// (docs/engine-sound.md §4). See EngineSoundInstance for the looping equivalent.
public class PackSoundInstance extends AbstractSoundInstance {

    // Matches the engine mix, so a one-shot fades out over the same distance the vehicle's loop does.
    public static final int AUDIBLE_RADIUS = EngineSoundInstance.AUDIBLE_RADIUS;

    private final WeighedSoundEvents resolved;
    private final Sound oneShot;

    // `id` is the vanilla sound ID (ns:path, no "sounds/" prefix and no ".ogg"); `directory` is the pack
    // folder it came from and is only used as the event location, so one-shots group sensibly in the sound
    // debug overlay.
    public PackSoundInstance(ResourceLocation id, ResourceLocation directory, double x, double y, double z,
            float volume, float pitch) {
        super(SoundEvent.createVariableRangeEvent(directory), SoundSource.NEUTRAL,
                SoundInstance.createUnseededRandom());
        this.oneShot = new Sound(id, ConstantFloat.of(1.0F), ConstantFloat.of(1.0F), 1,
                Sound.Type.FILE, false, false, AUDIBLE_RADIUS);
        this.resolved = new WeighedSoundEvents(directory, null);
        this.resolved.addSound(this.oneShot);

        this.looping = false; // SoundEngine drops it once the buffer finishes
        this.attenuation = SoundInstance.Attenuation.LINEAR;
        this.volume = volume;
        this.pitch = pitch;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public WeighedSoundEvents resolve(SoundManager manager) {
        this.sound = this.oneShot;
        return this.resolved;
    }
}
