package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import net.neoforged.neoforge.network.handling.IPayloadContext;

// Client -> server: the gunner pressed the weapon-switch key. The server cycles the selected index in
// the station's `weapon` list (the synced WEAPON_SELECTION tag then updates every client's HUD and the
// next shot uses the new weapon spec); see VehicleWheelEntity.cycleWeapon.
public record SwitchWeaponPayload() implements CustomPacketPayload {
    public static final Type<SwitchWeaponPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "switch_weapon"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SwitchWeaponPayload> STREAM_CODEC =
            StreamCodec.unit(new SwitchWeaponPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SwitchWeaponPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.flow().isServerbound() && context.player() instanceof ServerPlayer player) {
                if (player.getVehicle() instanceof VehicleWheelEntity vehicle) {
                    vehicle.cycleWeapon(player);
                }
            }
        });
    }
}
