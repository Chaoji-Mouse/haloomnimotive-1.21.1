package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.item.BlueprintItem;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;

// Client -> server: the design desk's "generate design" button. The server overwrites the blueprint
// the player is holding (they must hold one to open the desk) with the new design - no new stack is
// created, the held blueprint is rewritten in place.
public record GenerateBlueprintPayload(String vehicleId, Map<String, String> parts) implements CustomPacketPayload {
    public static final Type<GenerateBlueprintPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "generate_blueprint"));

    public static final StreamCodec<ByteBuf, GenerateBlueprintPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, GenerateBlueprintPayload::vehicleId,
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.STRING_UTF8), GenerateBlueprintPayload::parts,
            GenerateBlueprintPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(GenerateBlueprintPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.flow().isServerbound() && context.player() instanceof ServerPlayer player) {
                ItemStack held = player.getMainHandItem();
                if (!held.is(HaloOmniMotive.BLUE_PRINT.get())) {
                    held = player.getOffhandItem();
                }
                if (held.is(HaloOmniMotive.BLUE_PRINT.get())) {
                    BlueprintItem.bindDesign(held, payload.vehicleId(), payload.parts());
                }
            }
        });
    }
}
