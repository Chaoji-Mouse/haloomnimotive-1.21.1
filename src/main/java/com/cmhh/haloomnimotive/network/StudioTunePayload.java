package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.entity.StudioCmdBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Client -> server: the "载具调教" page asks to apply a full TUNE notch set to the PARKED vehicle.
// The server re-scans for the parked vehicle (it may have been driven away since the page opened),
// adopts the notches (per-slot range-clamped), persists them with the vehicle and broadcasts a
// VehicleTunePayload to every tracking client - then answers with refreshed info payloads like the
// studio's other pages do.
public record StudioTunePayload(BlockPos pos, int[] notches) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<StudioTunePayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "studio_tune"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StudioTunePayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public StudioTunePayload decode(RegistryFriendlyByteBuf buf) {
                    BlockPos pos = BlockPos.STREAM_CODEC.decode(buf);
                    int n = buf.readVarInt();
                    int[] notches = new int[n];
                    for (int i = 0; i < n; i++) {
                        notches[i] = buf.readVarInt();
                    }
                    return new StudioTunePayload(pos, notches);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, StudioTunePayload payload) {
                    BlockPos.STREAM_CODEC.encode(buf, payload.pos);
                    buf.writeVarInt(payload.notches.length);
                    for (int notch : payload.notches) {
                        buf.writeVarInt(notch);
                    }
                }
            };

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
                String notice = cmd.requestTune(this.notches);
                if (player.level().getBlockState(this.pos).is(HaloOmniMotive.STUDIO_CMD_BLOCK.get())) {
                    player.displayClientMessage(Component.translatable(notice), true);
                }
                PacketDistributor.sendToPlayer(player, StudioInfoPayload.of(this.pos, cmd));
                PacketDistributor.sendToPlayer(player, StudioTuneInfoPayload.of(this.pos, cmd));
            }
        });
    }
}
