package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.network.handling.IPayloadContext;

// Client -> server, sent every tick while the player mans a muzzle-rig turret:
//   muzzle - the barrel tip in world space (turret origin + the muzzle rig at the turret's ACTUAL aim)
//   target - the world point under that actual aim the round is zeroed on: the first surface along the
//            turret's aim ray from the sight anchor, so rounds leave the barrel and land under the
//            crosshair once the turret has slewed onto it (VehicleWheelEntity.fireWeapon)
//   aim    - the gunner's REQUESTED aim direction (the centre-crosshair ray, view tilt included): the
//            turret slews toward it at the part's `yawspeed` / `pitchspeed` and clamps to its
//            `yawlimits` / `pitchlimits` (see TurretTraverse), so while it is still traversing - or when
//            the requested aim sits outside the arc - the rounds follow `target`, not `aim`.
public record GunnerAimPayload(Vec3 muzzle, Vec3 target, Vec3 aim) implements CustomPacketPayload {
    public static final Type<GunnerAimPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "gunner_aim"));
    private static final StreamCodec<ByteBuf, Vec3> VEC3 = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, Vec3::x,
            ByteBufCodecs.DOUBLE, Vec3::y,
            ByteBufCodecs.DOUBLE, Vec3::z,
            Vec3::new);

    public static final StreamCodec<RegistryFriendlyByteBuf, GunnerAimPayload> STREAM_CODEC =
            StreamCodec.composite(
                    VEC3, GunnerAimPayload::muzzle,
                    VEC3, GunnerAimPayload::target,
                    VEC3, GunnerAimPayload::aim,
                    GunnerAimPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(GunnerAimPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.flow().isServerbound() && context.player() instanceof Player player
                    && player.getVehicle() instanceof VehicleWheelEntity vehicle) {
                vehicle.setGunnerAim(player, payload.muzzle(), payload.target(), payload.aim());
            }
        });
    }
}
