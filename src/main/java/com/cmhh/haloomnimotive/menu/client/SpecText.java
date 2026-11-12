package com.cmhh.haloomnimotive.menu.client;

import com.cmhh.haloomnimotive.pack.PackManager;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

// Localization helpers shared by the server-driven GUIs. The SERVER never sends display text: it sends a
// SPEC, and the client resolves it with its own language and its own copy of the content-pack data (part
// names live in the pack, not in the mod's lang file, so they cannot be translated on the server).
//
// Specs:
//   chassis|<baseId>        - the chassis name (haloomnimotive.base.<id>, falling back to the raw id)
//   part|<slotTag>|<partId> - "<slot name> - <part name>"; the slot from haloomnimotive.tag.<slot>, the
//                             part from the pack's per-part localization (PackManager.partLocalizedName)
//   k:<langKey>|args...     - a plain translation key plus its arguments
//   <anything else>         - verbatim text
public final class SpecText {
    private SpecText() {
    }

    // The localized name of a content-pack part (never null: falls back to the raw id).
    public static Component partName(String partId) {
        String lang = Minecraft.getInstance().getLanguageManager().getSelected();
        String name = PackManager.partLocalizedName(partId, lang);
        return Component.literal(name == null ? partId : name);
    }

    public static Component translate(String spec) {
        if (spec == null || spec.isEmpty()) {
            return Component.empty();
        }
        if (spec.startsWith("chassis|")) {
            String id = spec.substring("chassis|".length());
            return Component.translatableWithFallback("haloomnimotive.base." + id, id);
        }
        if (spec.startsWith("part|")) {
            String[] parts = spec.split("\\|", 3);
            String slotKey = parts.length > 1 ? parts[1] : "";
            String partId = parts.length > 2 ? parts[2] : "";
            Component slot = Component.translatableWithFallback("haloomnimotive.tag." + slotKey, slotKey);
            return Component.translatable("haloomnimotive.studio.row.part", slot, partName(partId));
        }
        String body = spec.startsWith("k:") ? spec.substring(2) : spec;
        String[] parts = body.split("\\|");
        if (parts.length == 1) {
            return Component.translatableWithFallback(parts[0], body);
        }
        Object[] args = new Object[parts.length - 1];
        System.arraycopy(parts, 1, args, 0, args.length);
        return Component.translatable(parts[0], args);
    }

    // A translation key with arguments, formatted the same way the specs above are.
    public static Component key(String langKey, Object... args) {
        return Component.translatable(langKey, args);
    }
}
