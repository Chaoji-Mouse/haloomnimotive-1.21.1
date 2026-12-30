package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.entity.StudioCmdBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Client -> server: the "编辑工作室" page asks to resize this console's working area. The server validates
// the range (3..16), overlap with other studios and blocks in the newly acquired cells, then answers with
// a refreshed StudioInfoPayload carrying width/depth and a notice key (error or success).
public record StudioEditPayload(BlockPos pos, int width, int depth) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<StudioEditPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "studio_edit"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StudioEditPayload> STREAM_CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, StudioEditPayload::pos,
                    ByteBufCodecs.VAR_INT, StudioEditPayload::width,
                    ByteBufCodecs.VAR_INT, StudioEditPayload::depth,
                    StudioEditPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (player.distanceToSqr(Vec3.atCenterOf(this.pos)) > 64.0) {
                return;
            }
            if (player.level().getBlockEntity(this.pos) instanceof StudioCmdBlockEntity cmd) {
                String notice = cmd.requestResize(this.width, this.depth);
                if (player.level().getBlockState(this.pos).is(HaloOmniMotive.STUDIO_CMD_BLOCK.get())) {
                    player.displayClientMessage(Component.translatable(notice), true);
                }
                PacketDistributor.sendToPlayer(player, StudioInfoPayload.of(this.pos, cmd));
                PacketDistributor.sendToPlayer(player, StudioTuneInfoPayload.of(this.pos, cmd));
            }
        });
    }
}
