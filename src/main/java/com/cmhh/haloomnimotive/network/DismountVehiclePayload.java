package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import net.neoforged.neoforge.network.handling.IPayloadContext;

// Client -> server: the driver finished the 3-second hold-J to dismount. The server dismounts the
// player (the vehicle's removePassenger override only blocks Shift-dismounts, so a normal
// stopRiding passes through).
public record DismountVehiclePayload() implements CustomPacketPayload {
    public static final Type<DismountVehiclePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "dismount_vehicle"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DismountVehiclePayload> STREAM_CODEC =
            StreamCodec.unit(new DismountVehiclePayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(DismountVehiclePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.flow().isServerbound() && context.player() instanceof ServerPlayer player) {
                if (player.getVehicle() instanceof VehicleWheelEntity vehicle) {
                    // A rider whose seat was taken from under them (forced swap) is attached only as a transient
                    // entry: they must leave even if they happen to be holding Shift.
                    if (vehicle.isBeingEjected(player)) {
                        vehicle.allowForcedDismount();
                    }
                    player.stopRiding();
                }
            }
        });
    }
}
