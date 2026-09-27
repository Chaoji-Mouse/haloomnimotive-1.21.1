package com.cmhh.haloomnimotive;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.world.entity.player.Player;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

// Blocks a vehicle rider's left/right-click world interactions while they are busy: the DRIVER (they
// drive with WASD only) and a GUNNER (their left click is the turret fire key, see HaloOmniMotiveClient)
// must not swing / break blocks / use items / mount other things. Right-click to MOUNT the vehicle is
// unaffected (the player is not yet a rider then). The gate is VehicleWheelEntity.blocksPassengerInteractions.
@EventBusSubscriber(modid = HaloOmniMotive.MODID)
public final class VehicleRiderInputEvents {
    private VehicleRiderInputEvents() {
    }

    private static boolean shouldBlock(Player player) {
        return player.getVehicle() instanceof VehicleWheelEntity vehicle
                && vehicle.blocksPassengerInteractions(player);
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (shouldBlock(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (shouldBlock(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (shouldBlock(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (shouldBlock(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (shouldBlock(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    // Left click on an entity (attack).
    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        if (shouldBlock(event.getEntity())) {
            event.setCanceled(true);
        }
    }
}
