package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.network.FriendlyByteBuf;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.network.handling.IPayloadContext;

// Server -> tracking clients: the motion state that the remote client cannot derive because it does not
// run the vehicle's physics (only the local driver predicts). These flags drive skid sounds, slipping
// wheel animation and the remote gear/shift one-shot.
//
// A custom payload rather than more SynchedEntityData fields: VehicleWheelEntity's accessor block is at
// the project's documented limit, and this state is only needed by nearby observers, not by every client
// that tracks the entity.
public record VehicleMotionStatePayload(
        int entityId,
        boolean drifting,
        boolean wheelSpin,
        boolean wallSliding,
        int gear,
        int shiftTimer) implements CustomPacketPayload {

    public static final Type<VehicleMotionStatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "vehicle_motion_state"));

    public static final StreamCodec<FriendlyByteBuf, VehicleMotionStatePayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.entityId());
                buf.writeBoolean(payload.drifting());
                buf.writeBoolean(payload.wheelSpin());
                buf.writeBoolean(payload.wallSliding());
                buf.writeVarInt(payload.gear());
                buf.writeVarInt(payload.shiftTimer());
            },
            buf -> new VehicleMotionStatePayload(
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(VehicleMotionStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.flow().isClientbound() && context.player() != null
                    && context.player().level().getEntity(payload.entityId()) instanceof VehicleWheelEntity vehicle) {
                vehicle.applyRemoteMotionState(payload.drifting(), payload.wheelSpin(),
                        payload.wallSliding(), payload.gear(), payload.shiftTimer());
            }
        });
    }
}
