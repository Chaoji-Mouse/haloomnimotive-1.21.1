package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import net.neoforged.neoforge.network.handling.IPayloadContext;

// Client -> server: the HULL POSE the driver's client is actually drawing.
//
// The hull is simulated on BOTH sides - the driver's client as a prediction, the server as the authority -
// and a rollover is chaotic enough (the tumble rate comes straight from the predicted speed, and the whole
// ground fit is a chain of raycasts) that the two drift apart. Nothing showed it until the rider got OUT: the
// client then stopped owning the hull, took the server's pose off the synced tag, and the vehicle visibly
// changed pose at that exact moment ("翻车之后下车载具会错位").
//
// So the ownership is made explicit, the same way the POSITION already works (the driver's client owns it and
// sends ServerboundMoveVehiclePacket): while a client drives, that client IS the hull, and the server mirrors
// it. The pose the driver sees and the pose every other player sees are then one and the same, and the
// handover on dismount has nothing left to reconcile.
//
// Only the vehicle's own controlling passenger is allowed to speak for it (see acceptDriverHullState), and the
// righting winch stays server-authoritative - the pose of a hull being winched is not up for debate.
public record VehicleHullStatePayload(int entityId, float pitch, float roll, float pitchRate, float rollRate,
                                      float speed, float velocityYaw, int mode)
        implements CustomPacketPayload {

    public static final Type<VehicleHullStatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "vehicle_hull_state"));

    public static final StreamCodec<FriendlyByteBuf, VehicleHullStatePayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.entityId());
                buf.writeFloat(payload.pitch());
                buf.writeFloat(payload.roll());
                buf.writeFloat(payload.pitchRate());
                buf.writeFloat(payload.rollRate());
                buf.writeFloat(payload.speed());
                buf.writeFloat(payload.velocityYaw());
                buf.writeByte(payload.mode());
            },
            buf -> new VehicleHullStatePayload(
                    buf.readVarInt(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readByte()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(VehicleHullStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!context.flow().isServerbound() || !(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (player.level().getEntity(payload.entityId()) instanceof VehicleWheelEntity vehicle) {
                vehicle.acceptDriverHullState(player, payload.pitch(), payload.roll(),
                        payload.pitchRate(), payload.rollRate(), payload.speed(), payload.velocityYaw(), payload.mode());
            }
        });
    }
}
