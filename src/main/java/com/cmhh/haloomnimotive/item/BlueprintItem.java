package com.cmhh.haloomnimotive.item;

import com.cmhh.haloomnimotive.pack.PackManager;
import com.cmhh.haloomnimotive.pack.model.BaseVehicleData;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Blueprint: blank until the design desk writes a design into it. A written blueprint stores
// {vehicle, parts} (the same shape as the carkey) and glints; its tooltip shows the chassis name.
public class BlueprintItem extends Item {
    private static final String KEY_ID = "vehicle";
    private static final String KEY_PARTS = "parts";

    public BlueprintItem(Properties properties) {
        super(properties);
    }

    private static CompoundTag dataTag(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    public static boolean isWritten(ItemStack stack) {
        return stack.has(DataComponents.CUSTOM_DATA) && dataTag(stack).contains(KEY_ID);
    }

    public static void bindDesign(ItemStack stack, String vehicleId, Map<String, String> parts) {
        CompoundTag data = new CompoundTag();
        data.putString(KEY_ID, vehicleId == null ? "" : vehicleId);
        CompoundTag partsTag = new CompoundTag();
        if (parts != null) {
            for (Map.Entry<String, String> entry : parts.entrySet()) {
                partsTag.putString(entry.getKey(), entry.getValue());
            }
        }
        data.put(KEY_PARTS, partsTag);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
    }

    public static String getVehicleId(ItemStack stack) {
        CompoundTag tag = dataTag(stack);
        return tag.contains(KEY_ID) ? tag.getString(KEY_ID) : "";
    }

    public static Map<String, String> getParts(ItemStack stack) {
        CompoundTag tag = dataTag(stack);
        if (!tag.contains(KEY_PARTS)) {
            return Map.of();
        }
        CompoundTag partsTag = tag.getCompound(KEY_PARTS);
        Map<String, String> parts = new LinkedHashMap<>();
        for (String key : partsTag.getAllKeys()) {
            parts.put(key, partsTag.getString(key));
        }
        return parts;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return isWritten(stack); // written blueprints get the enchantment glint
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents, TooltipFlag isAdvanced) {
        if (isWritten(stack)) {
            String id = getVehicleId(stack);
            BaseVehicleData base = PackManager.getBase(id);
            Component name = base != null
                    ? Component.translatableWithFallback("haloomnimotive.base." + base.id(), base.id())
                    : Component.literal(id);
            tooltipComponents.add(name);
        }
    }
}
