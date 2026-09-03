package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;

import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.network.handling.IPayloadContext;

// Server -> client: the player right-clicked the design desk without holding a blueprint - show the
// "需要蓝图" hint above the item bar (the desk only opens with a blueprint in hand).
public record DesignDeskHintPayload() implements CustomPacketPayload {
    public static final Type<DesignDeskHintPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "design_desk_hint"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DesignDeskHintPayload> STREAM_CODEC =
            StreamCodec.unit(new DesignDeskHintPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(DesignDeskHintPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.flow().isClientbound()) {
                Minecraft.getInstance().gui.setOverlayMessage(
                        Component.translatable("haloomnimotive.design.need_blueprint"), false);
            }
        });
    }
}
