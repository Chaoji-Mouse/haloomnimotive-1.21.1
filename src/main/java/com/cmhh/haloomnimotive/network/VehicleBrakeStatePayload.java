package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.network.handling.IPayloadContext;

// Server -> client: whether the vehicle's driver is currently BRAKING. This exists only for the
// `light_bloom` brake-light condition. The remote client cannot see another player's brake/handbrake
// keys, and LONG_G is not a substitute: it is zero when the car is stationary with the brake held (the
// exact case a brake light must still show).
//
// A custom payload rather than a new SynchedEntityData field: VehicleWheelEntity is already at the
// hard limit of synched values (see the warning in that class - one more accessor throws in the
// entity constructor). The packet is edge-triggered and re-sent every 10 ticks while braking, so a
// client that starts tracking mid-brake still picks it up.
public record VehicleBrakeStatePayload(int entityId, boolean braking) implements CustomPacketPayload {
    public static final Type<VehicleBrakeStatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "vehicle_brake_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VehicleBrakeStatePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, VehicleBrakeStatePayload::entityId,
                    ByteBufCodecs.BOOL, VehicleBrakeStatePayload::braking,
                    VehicleBrakeStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(VehicleBrakeStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.flow().isClientbound() && context.player() != null
                    && context.player().level().getEntity(payload.entityId()) instanceof VehicleWheelEntity vehicle) {
                vehicle.setRemoteBraking(payload.braking());
            }
        });
    }
}
