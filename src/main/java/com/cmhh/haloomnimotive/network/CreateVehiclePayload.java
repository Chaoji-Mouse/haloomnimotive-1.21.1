package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.item.BlueprintItem;
import com.cmhh.haloomnimotive.item.CarKeyItem;
import com.cmhh.haloomnimotive.menu.LatheMenu;
import com.cmhh.haloomnimotive.pack.PackManager;
import com.cmhh.haloomnimotive.pack.PackManager.Material;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.Map;

// Client -> server: the lathe's "create vehicle" button. The server validates the lathe's slots
// (written blueprint + blank car key), checks the player has all crafting materials, then consumes
// the materials and binds the car key to the blueprint's design.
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
            if (context.flow().isServerbound() && context.player() instanceof ServerPlayer player
                    && player.containerMenu instanceof LatheMenu menu) {
                ItemStack blueprint = menu.getBlueprintStack();
                ItemStack key = menu.getCarkeyStack();
                if (BlueprintItem.isWritten(blueprint)
                        && key.is(HaloOmniMotive.CAR_KEY.get()) && !CarKeyItem.isBound(key)) {
                    String vehicleId = BlueprintItem.getVehicleId(blueprint);
                    Map<String, String> parts = BlueprintItem.getParts(blueprint);
                    List<Material> materials = PackManager.designMaterials(vehicleId, parts);
                    boolean creative = player.getAbilities().instabuild;
                    if (creative || hasMaterials(player, materials)) {
                        if (!creative) {
                            for (Material m : materials) {
                                // Also passes the machine container: its blueprint/key items never match
                                // material items, so only the player's inventory is consumed.
                                player.getInventory().clearOrCountMatchingItems(
                                        s -> s.is(m.item()), m.count(), menu.getMachineContainer());
                            }
                        }
                        CarKeyItem.bindVehicle(key, vehicleId, parts);
                    }
                }
            }
        });
    }

    private static boolean hasMaterials(ServerPlayer player, List<Material> materials) {
        for (Material m : materials) {
            int have = 0;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack s = player.getInventory().getItem(i);
                if (s.is(m.item())) {
                    have += s.getCount();
                }
            }
            if (have < m.count()) {
                return false;
            }
        }
        return true;
    }
}
