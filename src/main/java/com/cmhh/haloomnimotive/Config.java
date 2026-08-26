package com.cmhh.haloomnimotive;

import java.util.List;

import net.neoforged.neoforge.common.ModConfigSpec;

// Content-pack configuration (see docs/architecture.md §4).
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    // Content packs to load, in priority order (later packs override earlier ids). 'default_vehicle'
    // is bundled with the mod; player packs live in config/haloomnimotive/packs/<packname>/.
    public static final ModConfigSpec.ConfigValue<List<? extends String>> CUSTOM_PACKS = BUILDER
            .comment("Content packs to load, in priority order (later packs override earlier).",
                    "'default_vehicle' is bundled with the mod.",
                    "Player packs live in config/haloomnimotive/packs/<packname>/")
            .defineListAllowEmpty("custom_pack", List.of("default_vehicle"), () -> "", o -> o instanceof String);

    static final ModConfigSpec SPEC = BUILDER.build();
}
