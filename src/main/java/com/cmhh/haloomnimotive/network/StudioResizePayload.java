package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.entity.StudioCmdBlockEntity;
import com.cmhh.haloomnimotive.block.entity.StudioMarkBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.network.handling.IPayloadContext;

// Server -> client: a studio console was RESIZED (StudioCmdBlockEntity.applyResize). The vanilla
// block-entity data sync proved unreliable for the already-loaded clients in this setup (user,
// 2026-12-29, TWICE: "工作站调整完大小后辉光贴图与范围框框都不显示了" - even with getUpdateTag shipping
// width/depth and the marks carrying their own stamped geometry), so the client console kept the
// OLD width/depth and every freshly moved mark failed its findStudioContaining -> the corner glow
// and the area outlines died until a relog. This payload pushes the new size through the custom
// payload channel instead (the same transport every other studio packet uses), and the receiving
// client adopts it immediately + drops every loaded mark's blink cache, so the next render frame
// re-resolves with the real rectangle.
public record StudioResizePayload(BlockPos pos, int width, int depth) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<StudioResizePayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "studio_resize"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StudioResizePayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, StudioResizePayload::pos,
                    ByteBufCodecs.VAR_INT, StudioResizePayload::width,
                    ByteBufCodecs.VAR_INT, StudioResizePayload::depth,
                    StudioResizePayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player().level() instanceof net.minecraft.world.level.Level level) || !level.isClientSide()) {
                return;
            }
            if (level.getBlockEntity(this.pos) instanceof StudioCmdBlockEntity cmd) {
                cmd.adoptClientSize(this.width, this.depth);
            }
            // Every loaded mark re-resolves on its next query - the freshly moved ones are
            // already at slot -1, but a stale cached one must not outlive the resize either.
            StudioMarkBlockEntity.invalidateAllBlinkCaches();
        });
    }
}
