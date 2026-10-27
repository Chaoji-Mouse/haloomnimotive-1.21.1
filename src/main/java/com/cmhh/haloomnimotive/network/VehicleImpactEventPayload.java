package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.network.FriendlyByteBuf;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.network.handling.IPayloadContext;

// Server -> tracking clients: a landing or wall-impact one-shot. The remote client does not run the
// vehicle's collision/fall simulation, so it cannot derive these events itself (unlike the local driver,
// whose own prediction already sets them).
public record VehicleImpactEventPayload(
        int entityId,
        boolean landing,
        boolean hurt,
        double speed) implements CustomPacketPayload {

    public static final Type<VehicleImpactEventPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "vehicle_impact_event"));

    public static final StreamCodec<FriendlyByteBuf, VehicleImpactEventPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.entityId());
                buf.writeBoolean(payload.landing());
                buf.writeBoolean(payload.hurt());
                buf.writeDouble(payload.speed());
            },
            buf -> new VehicleImpactEventPayload(
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readDouble()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(VehicleImpactEventPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.flow().isClientbound() && context.player() != null
                    && context.player().level().getEntity(payload.entityId()) instanceof VehicleWheelEntity vehicle) {
                vehicle.applyRemoteImpact(payload.landing(), payload.hurt(), payload.speed());
            }
        });
    }
}
