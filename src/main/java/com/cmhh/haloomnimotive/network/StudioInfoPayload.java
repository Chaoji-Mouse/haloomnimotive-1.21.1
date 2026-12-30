package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.entity.StudioCmdBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

// Server -> client: the rows the studio console's "载具详细" page draws, the station list, and the
// editable studio size (width/depth) for the last "编辑工作室" page. Sent when the GUI opens and again on
// every refresh request, so the screen itself holds no world knowledge.
public record StudioInfoPayload(BlockPos pos, List<Row> rows, List<Station> stations,
                                int width, int depth, String notice) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<StudioInfoPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "studio_info"));

    public record Row(String label, List<String> tooltip) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Row> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Row::label,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Row::tooltip,
                Row::new);
    }

    // One linked gas station: its kind ("diesel"/"gasoline"/"energy"/""), the stored amount and the capacity.
    public record Station(String kind, int amount, int capacity) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Station> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Station::kind,
                ByteBufCodecs.VAR_INT, Station::amount,
                ByteBufCodecs.VAR_INT, Station::capacity,
                Station::new);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, StudioInfoPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, StudioInfoPayload::pos,
            Row.STREAM_CODEC.apply(ByteBufCodecs.list()), StudioInfoPayload::rows,
            Station.STREAM_CODEC.apply(ByteBufCodecs.list()), StudioInfoPayload::stations,
            ByteBufCodecs.VAR_INT, StudioInfoPayload::width,
            ByteBufCodecs.VAR_INT, StudioInfoPayload::depth,
            ByteBufCodecs.STRING_UTF8, StudioInfoPayload::notice,
            StudioInfoPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    // Build the payload from a live block entity (server side).
    public static StudioInfoPayload of(BlockPos pos, StudioCmdBlockEntity entity) {
        List<Row> rows = new ArrayList<>();
        for (StudioCmdBlockEntity.Row row : entity.vehicleRows()) {
            rows.add(new Row(row.label(), row.tooltip()));
        }
        List<Station> stations = new ArrayList<>();
        for (StudioCmdBlockEntity.StationInfo info : entity.stationInfos()) {
            stations.add(new Station(info.kind(), info.amount(), info.capacity()));
        }
        return new StudioInfoPayload(pos, List.copyOf(rows), List.copyOf(stations),
                entity.width(), entity.depth(), entity.editNotice());
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> com.cmhh.haloomnimotive.menu.client.StudioCmdScreen.accept(this));
    }
}
