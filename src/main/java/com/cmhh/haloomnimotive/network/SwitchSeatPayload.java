package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import net.neoforged.neoforge.network.handling.IPayloadContext;

// Client -> server: a rider pressed X to move to the next free seat. The server re-binds the rider's
// seat (the synced SEATS map then repositions every client); see VehicleWheelEntity.switchToNextFreeSeat.
public record SwitchSeatPayload() implements CustomPacketPayload {
    public static final Type<SwitchSeatPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "switch_seat"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SwitchSeatPayload> STREAM_CODEC =
            StreamCodec.unit(new SwitchSeatPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SwitchSeatPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.flow().isServerbound() && context.player() instanceof ServerPlayer player) {
                if (player.getVehicle() instanceof VehicleWheelEntity vehicle) {
                    vehicle.switchToNextFreeSeat(player);
                }
            }
        });
    }
}
