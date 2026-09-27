package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import net.neoforged.neoforge.network.handling.IPayloadContext;

// Client -> server: a rider holding/releasing the fire trigger. The server records the hold on their
// vehicle (VehicleWheelEntity.setFiring) and the weapon tick only fires while it is held - so the
// client sends one packet per press/release edge, not one per tick.
public record VehicleFirePayload(boolean firing) implements CustomPacketPayload {
    public static final Type<VehicleFirePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "vehicle_fire"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VehicleFirePayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, VehicleFirePayload::firing, VehicleFirePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(VehicleFirePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.flow().isServerbound() && context.player() instanceof Player player
                    && player.getVehicle() instanceof VehicleWheelEntity vehicle) {
                vehicle.setFiring(player, payload.firing());
            }
        });
    }
}
