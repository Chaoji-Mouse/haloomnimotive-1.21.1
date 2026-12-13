package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import net.neoforged.neoforge.network.handling.IPayloadContext;

// Client -> server: everything the vehicle GUI can ask for. One payload with an action string instead of
// one payload per button, because all of them are the same shape (this vehicle, maybe one part key / one
// direction):
//   "refresh"      - re-send the whole panel (sent on open and every two seconds while the screen is up);
//   "repair_start" - start the repair DIRECTION CODE for `key` (a slot tag, "$chassis", or "$fault"). The
//                    server checks that the part is actually repairable (a fault code has no cooldown), rolls
//                    ONE group of 5..7 arrows and sends it back;
//   "repair_step"  - one direction key of that code; `key` is the direction ("up"/"down"/"left"/"right"). The
//                    server is the only judge: a wrong arrow reshuffles the group, completing it is what
//                    actually repairs the part;
//   "open"         - open the vehicle GUI itself (the E key while riding; sneak-right-click opens it directly);
//   "storage"      - open `key`'s cargo hold as the matching vanilla container;
//   "cruise"       - the DRIVER's speed-stabiliser key (sneak / Shift) went down ("1") or up ("0"). It needs
//                    its own bit because vanilla CONSUMES the sneak flag while riding (LocalPlayer.rideTick
//                    clears input.shiftKeyDown, and Player.rideTick clears the shared flag server-side), so
//                    neither isShiftKeyDown() nor the input packet can carry a HELD sneak. See
//                    VehicleWheelEntity.cruiseKey and docs/new-physics.md §12.
// Every action re-sends the panel afterwards, so an ignored action simply leaves the screen unchanged.
public record VehicleActionPayload(int entityId, String action, String key) implements CustomPacketPayload {
    public static final String REFRESH = "refresh";
    public static final String REPAIR_START = "repair_start";
    public static final String REPAIR_STEP = "repair_step";
    public static final String OPEN = "open";
    public static final String STORAGE = "storage";
    public static final String CRUISE = "cruise";

    public static final Type<VehicleActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "vehicle_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VehicleActionPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, VehicleActionPayload::entityId,
                    ByteBufCodecs.STRING_UTF8, VehicleActionPayload::action,
                    ByteBufCodecs.STRING_UTF8, VehicleActionPayload::key,
                    VehicleActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(VehicleActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!context.flow().isServerbound() || !(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!(player.level().getEntity(payload.entityId()) instanceof VehicleWheelEntity vehicle)) {
                return;
            }
            // The screen is only reachable from inside the vehicle or right next to it; anything further
            // away is a client that should not be driving this menu (and would fail stillValid anyway).
            if (player.distanceToSqr(vehicle) > 64.0) {
                return;
            }
            switch (payload.action()) {
                case REFRESH -> vehicle.requestPanel(player);
                // Both code actions answer with a fresh panel themselves (that is how the screen sees the
                // next group, the reshuffle, or the finished repair).
                case REPAIR_START -> vehicle.startRepairCode(player, payload.key());
                case REPAIR_STEP -> vehicle.stepRepairCode(player, payload.key());
                case OPEN -> vehicle.openVehicleMenu(player);
                case STORAGE -> vehicle.openPartStorage(player, payload.key());
                // The driver's stabiliser key. Only the driver may move it: a passenger holding sneak must not
                // take the accelerator away from the driver. (Both sides then read the same field; see
                // VehicleWheelEntity.cruiseKey.)
                case CRUISE -> {
                    if (vehicle.getControllingPassenger() == player) {
                        vehicle.setCruiseKey("1".equals(payload.key()));
                    }
                }
                default -> {
                }
            }
        });
    }
}
