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
                        // Debug/test commands: keep them OP-only. Without this, the literal's default
                        // requirement is "everyone", so any survival player could spawn a free vehicle.
                        .requires(source -> source.hasPermission(2))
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
                        // /haloomi track [engine] [transmission] [turbo] - spawn the m808 tracked test rig
                        // (vehicle_track physics: differential steering + dual-flow transmission). The
                        // m808's track is a placeholder, so this equips the shipped `track_std` plus the
                        // heavy gearbox and the heavy diesel V12 by default - the stock car gearboxes are
                        // far too tall for a 65 t hull (see docs/grade.md §5.1).
                        .then(Commands.literal("track")
                                .executes(ctx -> spawnTrack(ctx, "heavy_dieselengine_v12", "trans_heavy", ""))
                                .then(Commands.argument("engine", StringArgumentType.word())
                                        .executes(ctx -> spawnTrack(ctx,
                                                StringArgumentType.getString(ctx, "engine"), "trans_heavy", ""))
                                        .then(Commands.argument("transmission", StringArgumentType.word())
                                                .executes(ctx -> spawnTrack(ctx,
                                                        StringArgumentType.getString(ctx, "engine"),
                                                        StringArgumentType.getString(ctx, "transmission"), ""))
                                                .then(Commands.argument("turbo", StringArgumentType.word())
                                                        .executes(ctx -> spawnTrack(ctx,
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
        parts.put("turret", "vertical_turret");
        parts.put("weapon", "m41hmg");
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

    // Spawn the m808 tracked test rig. Only the tags the chassis actually offers are equipped: the
    // placeholder `track` slot, a car engine (the m808 slot is "car engine") and a stock `transmission`.
    // An empty transmission is allowed for the no-drivetrain fallback.
    private static int spawnTrack(CommandContext<CommandSourceStack> ctx, String engine, String transmission,
            String turbo) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        VehicleWheelEntity vehicle = new VehicleWheelEntity(
                HaloOmniMotive.VEHICLE_WHEEL.get(), player.serverLevel());
        vehicle.setVehicleId("m808");
        Map<String, String> parts = new LinkedHashMap<>();
        parts.put("track", "track_std");
        parts.put("engine", engine);
        if (!transmission.isEmpty()) {
            parts.put("transmission", transmission);
        }
        if (!turbo.isEmpty()) {
            parts.put("turbocharger", turbo);
        }
        vehicle.setParts(parts);
        Vec3 pos = player.position()
                .add(player.getLookAngle().scale(6.0)) // a Scorpion is long: spawn it further ahead
                .add(0.0, 0.5, 0.0);
        vehicle.moveTo(pos.x, pos.y, pos.z, player.getYRot(), 0.0f);
        player.serverLevel().addFreshEntity(vehicle);
        player.sendSystemMessage(Component.literal("Spawned m808 vehicle_track [engine=" + engine
                + ", transmission=" + (transmission.isEmpty() ? "none" : transmission)
                + ", turbo=" + (turbo.isEmpty() ? "none" : turbo) + "]"));
        return 1;
    }
}
