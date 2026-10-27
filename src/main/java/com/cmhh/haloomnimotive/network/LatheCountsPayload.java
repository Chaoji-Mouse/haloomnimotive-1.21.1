package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.menu.client.LatheScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;

// Server -> client: available counts for the lathe design's required items (registry id -> count),
// including adjacent storage. The lathe screen uses them to colour material cards green/red and to
// decide whether the "confirm vehicle" tab can appear.
public record LatheCountsPayload(Map<String, Integer> counts) implements CustomPacketPayload {
    public static final Type<LatheCountsPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "lathe_counts"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LatheCountsPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_INT),
                    LatheCountsPayload::counts,
                    LatheCountsPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(LatheCountsPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.flow().isClientbound()
                    && Minecraft.getInstance().screen instanceof LatheScreen screen) {
                screen.acceptCounts(payload.counts());
            }
        });
    }
}
