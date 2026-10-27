package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.item.BlueprintItem;
import com.cmhh.haloomnimotive.item.CarKeyItem;
import com.cmhh.haloomnimotive.menu.LatheMenu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;

// Client -> server: the lathe's "confirm vehicle" card. The server re-reads the written blueprint the
// player is holding, checks the full material list (chassis + parts + the car-key recipe) against the
// player's inventory and adjacent storage, consumes it, and gives the player a freshly bound car key.
// Unlike the old flow there is no key slot and no blank key requirement: the lathe creates the key.
public record CreateVehiclePayload() implements CustomPacketPayload {
    public static final Type<CreateVehiclePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "create_vehicle"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CreateVehiclePayload> STREAM_CODEC =
            StreamCodec.unit(new CreateVehiclePayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(CreateVehiclePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!context.flow().isServerbound() || !(context.player() instanceof ServerPlayer player)
                    || !(player.containerMenu instanceof LatheMenu menu)) {
                return;
            }
            ItemStack blueprint = menu.heldWrittenBlueprint();
            if (!BlueprintItem.isWritten(blueprint)) {
                player.displayClientMessage(Component.translatable("haloomnimotive.lathe.need_blueprint"), true);
                return;
            }
            if (!menu.hasAllMaterials()) {
                player.displayClientMessage(Component.translatable("haloomnimotive.lathe.need_materials"), true);
                return;
            }
            if (!menu.consumeAllMaterials()) {
                player.displayClientMessage(Component.translatable("haloomnimotive.lathe.need_materials"), true);
                return;
            }
            String vehicleId = BlueprintItem.getVehicleId(blueprint);
            Map<String, String> parts = BlueprintItem.getParts(blueprint);
            ItemStack key = new ItemStack(HaloOmniMotive.CAR_KEY.get());
            CarKeyItem.bindVehicle(key, vehicleId, parts);
            if (!player.getInventory().add(key)) {
                player.drop(key, false);
            }
            player.displayClientMessage(Component.translatable("haloomnimotive.lathe.key_given"), true);
            player.closeContainer();
        });
    }
}
