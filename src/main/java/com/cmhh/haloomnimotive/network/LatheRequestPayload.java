package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.menu.LatheMenu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Client -> server: the lathe screen asks for fresh material counts (on open and once per second).
// The server recomputes them from the player's inventory plus adjacent storage and answers with a
// LatheCountsPayload. Counts live in a payload instead of menu data slots because chest inventories
// are not normally synced to a client that does not have the chest's own menu open.
public record LatheRequestPayload() implements CustomPacketPayload {
    public static final Type<LatheRequestPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "lathe_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LatheRequestPayload> STREAM_CODEC =
            StreamCodec.unit(new LatheRequestPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(LatheRequestPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.flow().isServerbound() && context.player() instanceof ServerPlayer player
                    && player.containerMenu instanceof LatheMenu menu) {
                PacketDistributor.sendToPlayer(player, new LatheCountsPayload(menu.materialCounts()));
            }
        });
    }
}
