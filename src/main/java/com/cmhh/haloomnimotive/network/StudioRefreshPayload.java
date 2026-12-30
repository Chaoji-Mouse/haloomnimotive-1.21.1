package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.entity.StudioCmdBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Client -> server: "re-scan the studio and send me the rows again" - the console's big button. The server
// answers with a StudioInfoPayload, so the screen never has to guess what is parked out there.
public record StudioRefreshPayload(BlockPos pos) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<StudioRefreshPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "studio_refresh"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StudioRefreshPayload> STREAM_CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, StudioRefreshPayload::pos, StudioRefreshPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (player.level().getBlockEntity(this.pos) instanceof StudioCmdBlockEntity cmd
                    && player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(this.pos)) <= 64.0) {
                PacketDistributor.sendToPlayer(player, StudioInfoPayload.of(this.pos, cmd));
                PacketDistributor.sendToPlayer(player, StudioTuneInfoPayload.of(this.pos, cmd));
            }
        });
    }
}
