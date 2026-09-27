package com.cmhh.haloomnimotive.command;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.LargeCaliberBulletEntity;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import java.util.LinkedHashMap;
import java.util.Map;

import net.neoforged.neoforge.event.RegisterCommandsEvent;

// Debug/test commands for the content-pack vehicle system (see docs/architecture.md §4).
public final class VehicleCommands {
    private VehicleCommands() {
    }

    // /haloomi test [engine] [transmission] - spawn an m12-configured vehicle_wheel in front of the
    // player (NBT-equivalent of /summon haloomnimotive:vehicle_wheel {vehicle:"m12"}).
    // The optional arguments swap the engine and add a transmission, so the geared drivetrain
    // (docs/powertrain.md) can be exercised without touching the default loadout - the bare command
    // keeps equipping the V8 with no transmission, which is the legacy acceleration-phase baseline.
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("haloomi")
                        .then(Commands.literal("test")
                                .executes(ctx -> spawnTest(ctx, "carengine_v8", "", ""))
                                .then(Commands.argument("engine", StringArgumentType.word())
                                        .executes(ctx -> spawnTest(ctx,
                                                StringArgumentType.getString(ctx, "engine"), "", ""))
                                        .then(Commands.argument("transmission", StringArgumentType.word())
                                                .executes(ctx -> spawnTest(ctx,
                                                        StringArgumentType.getString(ctx, "engine"),
                                                        StringArgumentType.getString(ctx, "transmission"), ""))
                                                .then(Commands.argument("turbo", StringArgumentType.word())
                                                        .executes(ctx -> spawnTest(ctx,
                                                                StringArgumentType.getString(ctx, "engine"),
                                                                StringArgumentType.getString(ctx, "transmission"),
                                                                StringArgumentType.getString(ctx, "turbo")))))))
                        // /haloomi fire - test-fire one large-caliber bullet along the player's look
                        // (reserve debugging for the S1-4 turret system; the turret later calls
                        // LargeCaliberBulletEntity.shoot(...) instead).
                        .then(Commands.literal("fire")
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    Vec3 muzzle = player.getEyePosition().add(player.getLookAngle().scale(0.4));
                                    LargeCaliberBulletEntity.shoot(player.serverLevel(), player, muzzle,
                                            player.getLookAngle(), 70.0, 8.0f);
                                    player.sendSystemMessage(Component.literal("Fired a large-caliber bullet"));
                                    return 1;
                                })));
    }

    // Spawn the m12 test rig. `engine` / `transmission` / `turbo` are part ids; an empty transmission
    // means none equipped, which leaves the engine on the legacy acceleration curve (docs/powertrain.md).
    private static int spawnTest(CommandContext<CommandSourceStack> ctx, String engine, String transmission,
            String turbo) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        VehicleWheelEntity vehicle = new VehicleWheelEntity(
                HaloOmniMotive.VEHICLE_WHEEL.get(), player.serverLevel());
        vehicle.setVehicleId("m12"); // synced before the entity spawns
        // Equip the full default loadout: wheel + engine + suspension + electronics (+ optional gearbox/turbo).
        Map<String, String> parts = new LinkedHashMap<>();
        parts.put("wheel", "wheel_offroad");
        parts.put("engine", engine);
        parts.put("suspension", "balanced_suspension");
        parts.put("other", "balanced_electronic_devices");
        parts.put("turret", "m41hmg");
        if (!transmission.isEmpty()) {
            parts.put("transmission", transmission);
        }
        if (!turbo.isEmpty()) {
            // Key is the part TYPE (the folder under data/attachments/), i.e. "turbocharger" - NOT the
            // command argument's own name. Getting this wrong silently equips nothing: resolve() just
            // logs "missing attachment" and skips it.
            parts.put("turbocharger", turbo);
        }
        vehicle.setParts(parts);
        Vec3 pos = player.position()
                .add(player.getLookAngle().scale(2.0))
                .add(0.0, 0.5, 0.0); // 2 blocks ahead, slightly up
        vehicle.moveTo(pos.x, pos.y, pos.z, player.getYRot(), 0.0f);
        player.serverLevel().addFreshEntity(vehicle);
        player.sendSystemMessage(Component.literal("Spawned m12 vehicle_wheel [engine=" + engine
                + ", transmission=" + (transmission.isEmpty() ? "none" : transmission)
                + ", turbo=" + (turbo.isEmpty() ? "none" : turbo) + "]"));
        return 1;
    }
}
