package com.cmhh.haloomnimotive.command;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

import net.neoforged.neoforge.event.RegisterCommandsEvent;

// Debug/test commands for the content-pack vehicle system (see docs/architecture.md §4).
public final class VehicleCommands {
    private VehicleCommands() {
    }

    // /haloomi test - spawn an m12-configured vehicle_wheel in front of the player (NBT-equivalent
    // of /summon haloomnimotive:vehicle_wheel {vehicle:"m12"}).
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("haloomi")
                        .then(Commands.literal("test")
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    VehicleWheelEntity vehicle = new VehicleWheelEntity(
                                            HaloOmniMotive.VEHICLE_WHEEL.get(), player.serverLevel());
                                    vehicle.setVehicleId("m12"); // synced before the entity spawns
                                    // Equip the full default loadout: wheel + engine + suspension + electronics.
                                    vehicle.setParts(Map.of("wheel", "wheel_offroad", "engine", "carengine_v8",
                                            "suspension", "balanced_suspension", "other", "balanced_electronic_devices"));
                                    Vec3 pos = player.position()
                                            .add(player.getLookAngle().scale(2.0))
                                            .add(0.0, 0.5, 0.0); // 2 blocks ahead, slightly up
                                    vehicle.moveTo(pos.x, pos.y, pos.z, player.getYRot(), 0.0f);
                                    player.serverLevel().addFreshEntity(vehicle);
                                    player.sendSystemMessage(Component.literal("Spawned m12 vehicle_wheel"));
                                    return 1;
                                })));
    }
}
