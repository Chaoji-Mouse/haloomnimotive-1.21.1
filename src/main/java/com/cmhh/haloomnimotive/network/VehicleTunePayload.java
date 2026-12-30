package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.network.handling.IPayloadContext;

// Server -> client: this vehicle's TUNE notch set ("载具调教"). Sent to a player the moment they
// become the driver (their client PREDICTS the physics, so it must know the tune before the first
// predicted tick) and broadcast to every tracking client when the studio console applies a new one.
// The receiving client folds the notches into its own resolved attributes through the very same
// applyTuning() the server runs, so both sides agree without any extra handshake.
public record VehicleTunePayload(int entityId, int[] notches) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<VehicleTunePayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "vehicle_tune"));

    public static VehicleTunePayload of(VehicleWheelEntity vehicle) {
        return new VehicleTunePayload(vehicle.getId(), vehicle.tuningNotches());
    }

    // A plain int[] prefix (entity id + length + varints): the notch count varies with the vehicle's
    // gear count, so a fixed-shape composite would need padding. Values are range-clamped per slot on
    // adoption (VehicleTuning.fromArray), so a hostile packet cannot push physics values out of bounds.
    public static final StreamCodec<RegistryFriendlyByteBuf, VehicleTunePayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public VehicleTunePayload decode(RegistryFriendlyByteBuf buf) {
                    int entityId = buf.readVarInt();
                    int n = buf.readVarInt();
                    int[] notches = new int[n];
                    for (int i = 0; i < n; i++) {
                        notches[i] = buf.readVarInt();
                    }
                    return new VehicleTunePayload(entityId, notches);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, VehicleTunePayload payload) {
                    buf.writeVarInt(payload.entityId);
                    buf.writeVarInt(payload.notches.length);
                    for (int notch : payload.notches) {
                        buf.writeVarInt(notch);
                    }
                }
            };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().level().getEntity(this.entityId) instanceof VehicleWheelEntity vehicle) {
                vehicle.applyTuningNotches(this.notches);
            }
        });
    }
}
