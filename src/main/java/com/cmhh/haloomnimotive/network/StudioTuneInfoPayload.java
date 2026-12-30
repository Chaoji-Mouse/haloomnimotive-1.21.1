package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.entity.StudioCmdBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.network.handling.IPayloadContext;

// Server -> client: the parked vehicle's TUNE state plus everything the "载具调教" page needs to
// draw itself - capability flags (has electronics? has a turbo?), the gear count for the ratio slider
// tail, the engine's power peak and redline (so the red/blue sliders can show real rpm figures) and
// the untuned base mass (so the ballast sliders can show the total). Sent with every console refresh
// alongside StudioInfoPayload and after every apply.
public record StudioTuneInfoPayload(BlockPos pos, int[] notches, boolean hasVehicle,
                                    boolean electronicsCapable, boolean hasTurbo, int gearCount,
                                    int shiftUpRpm, int redlineRpm, int baseMass,
                                    int lockBasePct, int turboSpinPct, int turboFullPct,
                                    boolean driveBiasCapable)
        implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<StudioTuneInfoPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "studio_tune_info"));

    public static StudioTuneInfoPayload of(BlockPos pos, StudioCmdBlockEntity cmd) {
        StudioCmdBlockEntity.TuneInfo info = cmd.tuneInfo();
        return new StudioTuneInfoPayload(pos, info.notches(), info.hasVehicle(), info.electronicsCapable(),
                info.hasTurbo(), info.gearCount(), info.shiftUpRpm(), info.redlineRpm(), info.baseMass(),
                info.lockBasePct(), info.turboSpinPct(), info.turboFullPct(), info.driveBiasCapable());
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, StudioTuneInfoPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public StudioTuneInfoPayload decode(RegistryFriendlyByteBuf buf) {
                    BlockPos pos = BlockPos.STREAM_CODEC.decode(buf);
                    int n = buf.readVarInt();
                    int[] notches = new int[n];
                    for (int i = 0; i < n; i++) {
                        notches[i] = buf.readVarInt();
                    }
                    return new StudioTuneInfoPayload(pos, notches, buf.readBoolean(), buf.readBoolean(),
                            buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                            buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                            buf.readBoolean());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, StudioTuneInfoPayload payload) {
                    BlockPos.STREAM_CODEC.encode(buf, payload.pos);
                    buf.writeVarInt(payload.notches.length);
                    for (int notch : payload.notches) {
                        buf.writeVarInt(notch);
                    }
                    buf.writeBoolean(payload.hasVehicle);
                    buf.writeBoolean(payload.electronicsCapable);
                    buf.writeBoolean(payload.hasTurbo);
                    buf.writeVarInt(payload.gearCount);
                    buf.writeVarInt(payload.shiftUpRpm);
                    buf.writeVarInt(payload.redlineRpm);
                    buf.writeVarInt(payload.baseMass);
                    buf.writeVarInt(payload.lockBasePct);
                    buf.writeVarInt(payload.turboSpinPct);
                    buf.writeVarInt(payload.turboFullPct);
                    buf.writeBoolean(payload.driveBiasCapable);
                }
            };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> com.cmhh.haloomnimotive.menu.client.StudioCmdScreen.acceptTuneInfo(this));
    }
}
