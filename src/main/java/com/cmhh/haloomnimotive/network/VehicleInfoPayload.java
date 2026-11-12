package com.cmhh.haloomnimotive.network;

import com.cmhh.haloomnimotive.HaloOmniMotive;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

// Server -> client: everything the vehicle GUI draws (see VehicleScreen). The client cannot compute any of
// it on its own: a part's structural HP, its knocked-out flag, the per-part cargo contents and the per-part
// repair cooldowns are all server-side state, and the part NAMES live in the content pack's per-part
// localization files. So the screen is a pure view of this payload, re-requested on open, every two seconds,
// and after every action (so a repair click / a code key reacts on the next tick).
//
// Labels are localization SPECS resolved on the client (exactly like StudioInfoPayload):
//   chassis|<baseId>         -> haloomnimotive.base.<id>
//   part|<slotTag>|<partId>  -> "<tag name> - <part name>", both translated client-side
// Icons are carried as the raw texture id (empty = none).
//
//   parts     - one row per repairable thing: the chassis first, then every equipped part. Each row carries
//               its OWN repair cooldown (`readyAt`, absolute game time) - cooldowns are per part.
//   storages  - one row per part that authors `storage` (mini/medium/large), the chassis included
//   fuel      - the ENGINE's fuel type, the tank capacity AND the current level (mB for diesel/gasoline, FE for
//               `electric`), plus the max consumption. The level refreshes with every panel request, so the fuel
//               page tracks the tank while the vehicle burns and refuels.
//   crew      - one row per rider (uuid for the skin, name, health, seat role)
//   faults    - bit mask of the active random malfunctions (VehicleWheelEntity.Malfunction.ordinal()), so the
//               repair page can name the one the direction code is fixing
//   code      - the running repair direction code, null when no code is being entered
public record VehicleInfoPayload(
        int entityId,
        List<Part> parts,
        List<StorageRow> storages,
        String fuelType,
        float tankSize,
        float fuelAmount,
        float fuelConsumption,
        List<Crew> crew,
        int faultMask,
        @Nullable Code code) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<VehicleInfoPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "vehicle_info"));

    // One repairable row. `key` is what a repair click sends back (the slot tag, or "$chassis").
    // `units` > 0 means the part is made of armour units (tires / tread segments) with no shared HP pool:
    // the screen then shows "alive / total" instead of hp / maxHp.
    // `readyAt` is the absolute game time from which THIS part may be repaired again (0 = ready now).
    public record Part(String key, String label, String icon, float hp, float maxHp,
                       boolean knockedOut, int units, int unitsAlive, long readyAt) {
        void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(this.key);
            buf.writeUtf(this.label);
            buf.writeUtf(this.icon);
            buf.writeFloat(this.hp);
            buf.writeFloat(this.maxHp);
            buf.writeBoolean(this.knockedOut);
            buf.writeVarInt(this.units);
            buf.writeVarInt(this.unitsAlive);
            buf.writeLong(this.readyAt);
        }

        static Part read(RegistryFriendlyByteBuf buf) {
            return new Part(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readFloat(), buf.readFloat(),
                    buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readLong());
        }
    }

    // One cargo hold. `kind` is "mini" / "medium" / "large"; `slots` its size and `used` how many slots hold
    // something (shown on the card so the player can see a hold is not empty).
    public record StorageRow(String key, String label, String icon, String kind, int slots, int used) {
        void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(this.key);
            buf.writeUtf(this.label);
            buf.writeUtf(this.icon);
            buf.writeUtf(this.kind);
            buf.writeVarInt(this.slots);
            buf.writeVarInt(this.used);
        }

        static StorageRow read(RegistryFriendlyByteBuf buf) {
            return new StorageRow(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(),
                    buf.readVarInt(), buf.readVarInt());
        }
    }

    // One rider. `role` is "driver" / "gunner" / "passenger" (translated client-side).
    public record Crew(String uuid, String name, float health, float maxHealth, String role) {
        void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(this.uuid);
            buf.writeUtf(this.name);
            buf.writeFloat(this.health);
            buf.writeFloat(this.maxHealth);
            buf.writeUtf(this.role);
        }

        static Crew read(RegistryFriendlyByteBuf buf) {
            return new Crew(buf.readUtf(), buf.readUtf(), buf.readFloat(), buf.readFloat(), buf.readUtf());
        }
    }

    // The running repair code ("stratagem"): the group's arrows (a code is a SINGLE group of 5..7 arrows now;
    // `group`/`groups` are kept on the wire so the layout did not have to change). `entered` is how many of
    // these arrows the player already got right (drawn greyed out). `nonce` goes up whenever the code is
    // rolled or reshuffled, which is how the screen tells "progress" from "you got one wrong, the group was
    // reshuffled, start over".
    public record Code(boolean active, String partKey, int group, int groups, int entered,
                       List<String> arrows, int nonce) {
        void write(RegistryFriendlyByteBuf buf) {
            buf.writeBoolean(this.active);
            buf.writeUtf(this.partKey);
            buf.writeVarInt(this.group);
            buf.writeVarInt(this.groups);
            buf.writeVarInt(this.entered);
            buf.writeVarInt(this.arrows.size());
            for (String arrow : this.arrows) {
                buf.writeUtf(arrow);
            }
            buf.writeVarInt(this.nonce);
        }

        static Code read(RegistryFriendlyByteBuf buf) {
            boolean active = buf.readBoolean();
            String partKey = buf.readUtf();
            int group = buf.readVarInt();
            int groups = buf.readVarInt();
            int entered = buf.readVarInt();
            int count = buf.readVarInt();
            List<String> arrows = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                arrows.add(buf.readUtf());
            }
            int nonce = buf.readVarInt();
            return new Code(active, partKey, group, groups, entered, List.copyOf(arrows), nonce);
        }
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, VehicleInfoPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public VehicleInfoPayload decode(RegistryFriendlyByteBuf buf) {
                    return VehicleInfoPayload.read(buf);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, VehicleInfoPayload payload) {
                    payload.write(buf);
                }
            };

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(this.entityId);
        buf.writeVarInt(this.parts.size());
        for (Part part : this.parts) {
            part.write(buf);
        }
        buf.writeVarInt(this.storages.size());
        for (StorageRow row : this.storages) {
            row.write(buf);
        }
        buf.writeUtf(this.fuelType);
        buf.writeFloat(this.tankSize);
        buf.writeFloat(this.fuelAmount);
        buf.writeFloat(this.fuelConsumption);
        buf.writeVarInt(this.crew.size());
        for (Crew member : this.crew) {
            member.write(buf);
        }
        buf.writeVarInt(this.faultMask);
        buf.writeBoolean(this.code != null);
        if (this.code != null) {
            this.code.write(buf);
        }
    }

    private static VehicleInfoPayload read(RegistryFriendlyByteBuf buf) {
        int entityId = buf.readVarInt();
        int partCount = buf.readVarInt();
        List<Part> parts = new ArrayList<>(partCount);
        for (int i = 0; i < partCount; i++) {
            parts.add(Part.read(buf));
        }
        int storageCount = buf.readVarInt();
        List<StorageRow> storages = new ArrayList<>(storageCount);
        for (int i = 0; i < storageCount; i++) {
            storages.add(StorageRow.read(buf));
        }
        String fuelType = buf.readUtf();
        float tankSize = buf.readFloat();
        float fuelAmount = buf.readFloat();
        float fuelConsumption = buf.readFloat();
        int crewCount = buf.readVarInt();
        List<Crew> crew = new ArrayList<>(crewCount);
        for (int i = 0; i < crewCount; i++) {
            crew.add(Crew.read(buf));
        }
        int faultMask = buf.readVarInt();
        Code code = buf.readBoolean() ? Code.read(buf) : null;
        return new VehicleInfoPayload(entityId, List.copyOf(parts), List.copyOf(storages), fuelType, tankSize,
                fuelAmount, fuelConsumption, List.copyOf(crew), faultMask, code);
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> com.cmhh.haloomnimotive.menu.client.VehicleScreen.accept(this));
    }
}
