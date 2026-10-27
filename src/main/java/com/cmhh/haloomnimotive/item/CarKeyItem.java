package com.cmhh.haloomnimotive.item;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.pack.PackManager;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Car key: right-click a configured vehicle_wheel to save its chassis + parts into the key (the
// vehicle despawns), then right-click a block with the bound key to respawn that vehicle. A bound
// key glints and its tooltip shows the recorded chassis id; both clear once the vehicle is respawned.
public class CarKeyItem extends Item {
    private static final String KEY_ID = "vehicle";
    private static final String KEY_PARTS = "parts";
    private static final String KEY_HEALTH = "health";

    public CarKeyItem(Properties properties) {
        super(properties);
    }

    // --- Bound-state helpers (static so the entity can bind without an item instance) ---
    // Vehicle data lives in the item's CUSTOM_DATA component (NeoForge 1.21 stores item NBT as data
    // components; there is no ItemStack.getTag()).

    private static CompoundTag dataTag(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    public static boolean isBound(ItemStack stack) {
        // The CUSTOM_DATA tag holds the data flat: {vehicle, parts}.
        return stack.has(DataComponents.CUSTOM_DATA) && dataTag(stack).contains(KEY_ID);
    }

    public static void bindVehicle(ItemStack stack, String vehicleId, Map<String, String> parts) {
        bindVehicle(stack, vehicleId, parts, Float.NaN);
    }

    // `health` < 0 / NaN means "no saved health" (a freshly crafted key starts at full health). A key taken
    // from an existing vehicle records its current HP, so retrieving and placing the vehicle preserves damage
    // instead of silently repairing it.
    public static void bindVehicle(ItemStack stack, String vehicleId, Map<String, String> parts, float health) {
        CompoundTag data = new CompoundTag();
        data.putString(KEY_ID, vehicleId == null ? "" : vehicleId);
        CompoundTag partsTag = new CompoundTag();
        if (parts != null) {
            for (Map.Entry<String, String> entry : parts.entrySet()) {
                partsTag.putString(entry.getKey(), entry.getValue());
            }
        }
        data.put(KEY_PARTS, partsTag);
        if (Float.isFinite(health) && health >= 0.0f) {
            data.putFloat(KEY_HEALTH, health);
        }
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
    }

    public static void clear(ItemStack stack) {
        stack.remove(DataComponents.CUSTOM_DATA);
    }

    public static String getVehicleId(ItemStack stack) {
        CompoundTag tag = dataTag(stack);
        return tag.contains(KEY_ID) ? tag.getString(KEY_ID) : "";
    }

    public static Map<String, String> getParts(ItemStack stack) {
        CompoundTag tag = dataTag(stack);
        if (!tag.contains(KEY_PARTS))
            return Map.of();
        CompoundTag partsTag = tag.getCompound(KEY_PARTS);
        Map<String, String> parts = new LinkedHashMap<>();
        for (String key : partsTag.getAllKeys()) {
            parts.put(key, partsTag.getString(key));
        }
        return parts;
    }

    // Saved hull HP, or -1 when the key carries none (old keys / freshly crafted keys -> full health).
    public static float getSavedHealth(ItemStack stack) {
        CompoundTag tag = dataTag(stack);
        return tag.contains(KEY_HEALTH) ? tag.getFloat(KEY_HEALTH) : -1.0f;
    }

    // --- Item behaviour ---

    @Override
    public boolean isFoil(ItemStack stack) {
        return isBound(stack); // enchantment glint while a vehicle is recorded
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents, TooltipFlag isAdvanced) {
        if (isBound(stack)) {
            String id = getVehicleId(stack);
            Component name = PackManager.getBase(id) != null
                    ? Component.translatableWithFallback("haloomnimotive.base." + id, id)
                    : Component.literal(id);
            tooltipComponents.add(Component.translatable("item.haloomnimotive.carkey.vehicle", name));
        }
    }

    // Right-click a block with a bound key: respawn the recorded vehicle there, then consume the key.
    @Override
    public InteractionResult useOn(UseOnContext context) {
        ItemStack stack = context.getItemInHand();
        if (!isBound(stack)) {
            return InteractionResult.PASS;
        }

        Level level = context.getLevel();
        if (!level.isClientSide) {
            Player player = context.getPlayer();
            if (player != null) {
                VehicleWheelEntity vehicle = new VehicleWheelEntity(HaloOmniMotive.VEHICLE_WHEEL.get(), level);
                vehicle.setVehicleId(getVehicleId(stack));
                vehicle.setParts(getParts(stack));
                float savedHealth = getSavedHealth(stack);
                if (savedHealth >= 0.0f) {
                    vehicle.setHealthFromSave(savedHealth);
                }
                BlockPos spawnPos = context.getClickedPos().relative(context.getClickedFace());
                vehicle.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5, player.getYRot(), 0.0f);
                level.addFreshEntity(vehicle);
                clear(stack); // recorded data consumed - glint + tooltip vanish with it
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
