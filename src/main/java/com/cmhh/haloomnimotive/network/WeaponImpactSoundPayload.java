package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.client.sound.VehicleSoundManager;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.network.handling.IPayloadContext;

// Server -> client: one round of this crew's weapon just connected with an entity. Sent to EVERY player
// riding the firing vehicle (the gunner included), because that is who the `hit` / `super_hit` / `kill`
// audio is for - "that one landed" is crew feedback, not something a bystander needs.
//
//   sound - the pack identifier (FOLDER or FILE) to play, already resolved from the firing weapon's `sound`
//           block for the outcome that happened. Null never arrives: the dispatcher does not send a payload
//           for an event the weapon did not author.
//   x/y/z - the IMPACT POINT, not the vehicle: the round can land tens of blocks away, and the crew should
//           hear it coming from where it hit (LINEAR attenuation, same 48-block radius as every other pack
//           one-shot).
//
// WHY A PACKET, when the rest of this sound system proudly adds none (docs/engine-sound.md §8): those events
// are derivable on the client from synced state, so the client just recomputes them. An impact is not - the
// damage is server-authoritative, and whether the target died is only known there. The alternative, a synced
// counter, would also have to carry WHICH of the three sounds to play (and could not carry the impact point),
// so this one event gets a packet instead of pretending to be deterministic.
//
// WHY THE SOUND ID CAN TRAVEL AT ALL: pack audio is registered in no `sounds.json`, so a vanilla `playSound`
// broadcast would be resolved against the registry and silently dropped (see PackSoundInstance). Here the ID
// is just data; the client rebuilds the `Sound` itself, exactly like the local events do.
public record WeaponImpactSoundPayload(ResourceLocation sound, Vec3 pos, float volume)
        implements CustomPacketPayload {
    public static final Type<WeaponImpactSoundPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "weapon_impact_sound"));

    private static final StreamCodec<RegistryFriendlyByteBuf, Vec3> VEC3 = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, Vec3::x,
            ByteBufCodecs.DOUBLE, Vec3::y,
            ByteBufCodecs.DOUBLE, Vec3::z,
            Vec3::new);

    public static final StreamCodec<RegistryFriendlyByteBuf, WeaponImpactSoundPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ResourceLocation.STREAM_CODEC, WeaponImpactSoundPayload::sound,
                    VEC3, WeaponImpactSoundPayload::pos,
                    ByteBufCodecs.FLOAT, WeaponImpactSoundPayload::volume,
                    WeaponImpactSoundPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(WeaponImpactSoundPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.flow().isClientbound()) {
                VehicleSoundManager.playImpact(payload.sound(), payload.pos(), payload.volume());
            }
        });
    }
}
