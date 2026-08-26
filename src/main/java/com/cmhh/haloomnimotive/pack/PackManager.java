package com.cmhh.haloomnimotive.pack;

import com.cmhh.haloomnimotive.Config;
import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;
import com.cmhh.haloomnimotive.pack.model.VehicleDefinition;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Content-pack registry + loader (see docs/architecture.md §4 and docs/design.md §4).
//
// Packs are registered in Config.CUSTOM_PACKS (priority order, later packs override earlier ids).
// The bundled 'default_vehicle' pack is read from the mod jar's /packs/<name>/ (classpath); player
// packs are read from config/haloomnimotive/packs/<name>/ (disk). Each pack carries:
//   <pack>/info                       - pack metadata
//   <pack>/data/vehicle/<id>.json     - vehicle definitions
//   <pack>/data/appearance/<part>/<id>.json - part appearances
// The <pack>/assets/ folder is reserved for third-party resources (folder-resource-pack loading is
// a later step; default_vehicle references the built-in haloomnimotive: namespace instead).
public final class PackManager {
    private static final String BUNDLED_ROOT = "/packs/";                        // classpath root for bundled packs
    private static final Path DISK_ROOT = Paths.get("config", "haloomnimotive", "packs");

    // Packs bundled in the mod jar. On first run they are COPIED to config/haloomnimotive/packs/<name>/
    // (ensureBundledPacksOnDisk), so a bundled pack behaves like a player pack - its definitions are
    // read from disk by PackManager and remain editable. The bundled pack's MODEL/TEXTURE assets ship
    // in the mod jar's built-in assets under the pack's own namespace (assets/default_vehicle/...,
    // served by the mod's built-in resource pack, so they always load); only THIRD-PARTY packs use the
    // <pack>/assets/ resource-pack registration (HaloOmniMotiveClient.onAddPackFinders). Classpath
    // dirs cannot be enumerated, so the bundled file set is explicit.
    private static final List<String> BUNDLED_PACK_NAMES = List.of("default_vehicle");

    private static final String[] BUNDLED_PACK_FILES = {
            "info",
            "data/vehicle/m12.json",
            "data/appearance/base/m12.json",
            "data/appearance/wheel/offroad.json",
    };

    private static Map<String, VehicleDefinition> vehicles;
    private static Map<String, Map<String, PartAppearance>> appearances; // partType -> (id -> appearance)
    private static boolean loaded;

    private PackManager() {
    }

    // Load every registered pack once (idempotent). Called lazily from resolve()/getters; safe on
    // both the client and a dedicated server (pure Java + the COMMON config + disk/classpath).
    public static synchronized void init() {
        if (loaded) {
            return;
        }
        loaded = true;
        ensureBundledPacksOnDisk();
        vehicles = new LinkedHashMap<>();
        appearances = new LinkedHashMap<>();
        for (String packName : Config.CUSTOM_PACKS.get()) {
            loadPack(packName);
        }
        HaloOmniMotive.LOGGER.info("Content packs loaded: {} vehicles, {} appearance files",
                vehicles.size(), appearances.values().stream().mapToInt(Map::size).sum());
    }

    // Copy every bundled pack (default_vehicle) from the mod jar into config/haloomnimotive/packs/<name>/
    // on first run, so it behaves exactly like a player pack: its data is read from disk by the
    // loader and its assets/ folder is registered as a client resource pack via PathPackResources
    // (HaloOmniMotiveClient.onAddPackFinders). Idempotent; also called from commonSetup so the disk
    // copy exists before the client resource pack repository is built.
    public static void ensureBundledPacksOnDisk() {
        for (String packName : BUNDLED_PACK_NAMES) {
            Path dest = DISK_ROOT.resolve(packName);
            if (Files.exists(dest.resolve("info"))) {
                continue; // already copied
            }
            try {
                Files.createDirectories(dest);
            } catch (IOException e) {
                HaloOmniMotive.LOGGER.error("Failed to create pack directory {}", dest, e);
                continue;
            }
            for (String file : BUNDLED_PACK_FILES) {
                byte[] bytes = readClasspath(BUNDLED_ROOT + packName + "/" + file);
                if (bytes == null) {
                    HaloOmniMotive.LOGGER.warn("Bundled pack '{}' missing file {}", packName, file);
                    continue;
                }
                Path out = dest.resolve(file);
                try {
                    Files.createDirectories(out.getParent());
                    Files.write(out, bytes);
                } catch (IOException e) {
                    HaloOmniMotive.LOGGER.error("Failed to copy bundled pack file {} from pack {}", file, packName, e);
                }
            }
            HaloOmniMotive.LOGGER.info("Copied bundled pack '{}' to {}", packName, dest);
        }
    }

    private static void loadPack(String packName) {
        Path disk = DISK_ROOT.resolve(packName);
        if (Files.isDirectory(disk)) {
            loadDiskPack(packName, disk);
        } else {
            loadBundledPack(packName);
        }
    }

    private static void loadDiskPack(String packName, Path folder) {
        // data/vehicle/*.json
        Path vehiclesDir = folder.resolve("data").resolve("vehicle");
        if (Files.isDirectory(vehiclesDir)) {
            try (var stream = Files.list(vehiclesDir)) {
                stream.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(p -> {
                    try {
                        parseVehicleFile(packName + "/" + p.getFileName(), Files.readAllBytes(p));
                    } catch (IOException e) {
                        HaloOmniMotive.LOGGER.error("Failed to read vehicle file {}", p, e);
                    }
                });
            } catch (IOException e) {
                HaloOmniMotive.LOGGER.error("Failed to list vehicles in pack {}", packName, e);
            }
        }
        // data/appearance/<part>/*.json
        Path appearanceDir = folder.resolve("data").resolve("appearance");
        if (Files.isDirectory(appearanceDir)) {
            try (var parts = Files.list(appearanceDir)) {
                parts.filter(Files::isDirectory).forEach(partDir -> {
                    String partType = partDir.getFileName().toString();
                    try (var files = Files.list(partDir)) {
                        files.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(p -> {
                            try {
                                parseAppearanceFile(packName + "/" + partType + "/" + p.getFileName(),
                                        partType, Files.readAllBytes(p));
                            } catch (IOException e) {
                                HaloOmniMotive.LOGGER.error("Failed to read appearance file {}", p, e);
                            }
                        });
                    } catch (IOException e) {
                        HaloOmniMotive.LOGGER.error("Failed to list appearances for part {} in pack {}", partType, packName, e);
                    }
                });
            } catch (IOException e) {
                HaloOmniMotive.LOGGER.error("Failed to list appearance parts in pack {}", packName, e);
            }
        }
    }

    private static void loadBundledPack(String packName) {
        byte[] info = readClasspath(BUNDLED_ROOT + packName + "/info");
        if (info == null) {
            HaloOmniMotive.LOGGER.warn("Content pack '{}' not found on disk ({}) or bundled ({})",
                    packName, DISK_ROOT.resolve(packName), BUNDLED_ROOT + packName);
            return;
        }
        for (String file : BUNDLED_PACK_FILES) {
            if (!file.startsWith("data/")) {
                continue; // only definitions are loaded from classpath here; assets load via disk pack
            }
            byte[] bytes = readClasspath(BUNDLED_ROOT + packName + "/" + file);
            if (bytes == null) {
                HaloOmniMotive.LOGGER.warn("Bundled pack '{}' missing {}", packName, file);
                continue;
            }
            if (file.startsWith("data/vehicle/")) {
                parseVehicleFile(packName + "/" + file, bytes);
            } else if (file.startsWith("data/appearance/")) {
                String rel = file.substring("data/appearance/".length());   // <part>/<id>.json
                int slash = rel.indexOf('/');
                if (slash > 0) {
                    parseAppearanceFile(packName + "/" + file, rel.substring(0, slash), bytes);
                }
            }
        }
    }

    private static byte[] readClasspath(String path) {
        try (InputStream in = PackManager.class.getResourceAsStream(path)) {
            if (in == null) {
                return null;
            }
            return in.readAllBytes();
        } catch (IOException e) {
            HaloOmniMotive.LOGGER.error("Failed to read bundled resource {}", path, e);
            return null;
        }
    }

    private static void parseVehicleFile(String source, byte[] bytes) {
        try {
            JsonObject o = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            String id = o.get("id").getAsString();
            String physics = o.has("physics") ? o.get("physics").getAsString() : "";
            Map<String, String> parts = new LinkedHashMap<>();
            if (o.has("parts")) {
                JsonObject partsObj = o.getAsJsonObject("parts");
                partsObj.entrySet().forEach(e -> parts.put(e.getKey(), e.getValue().getAsString()));
            }
            VehicleDefinition prev = vehicles.put(id, new VehicleDefinition(id, physics, parts));
            if (prev != null) {
                HaloOmniMotive.LOGGER.info("Vehicle '{}' overridden by {}", id, source);
            }
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Failed to parse vehicle file {}: {}", source, e.getMessage());
        }
    }

    private static void parseAppearanceFile(String source, String partType, byte[] bytes) {
        try {
            JsonObject o = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            String id = o.get("id").getAsString();
            ResourceLocation model = ResourceLocation.parse(o.get("model").getAsString());
            ResourceLocation texture = ResourceLocation.parse(o.get("texture").getAsString());
            ResourceLocation animation = o.has("animation") ? ResourceLocation.parse(o.get("animation").getAsString()) : null;
            List<String> bones = stringList(o, "bones");
            List<String> mirrorBones = stringList(o, "mirrorBones");
            PartAppearance app = new PartAppearance(partType, id, model, texture, animation, bones, mirrorBones);
            appearances.computeIfAbsent(partType, k -> new LinkedHashMap<>()).put(id, app);
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Failed to parse appearance file {}: {}", source, e.getMessage());
        }
    }

    private static List<String> stringList(JsonObject o, String key) {
        List<String> out = new ArrayList<>();
        if (o.has(key)) {
            JsonArray arr = o.getAsJsonArray(key);
            for (JsonElement el : arr) {
                out.add(el.getAsString());
            }
        }
        return out;
    }

    public static VehicleDefinition getVehicle(String id) {
        init();
        return id == null ? null : vehicles.get(id);
    }

    public static PartAppearance getAppearance(String partType, String id) {
        init();
        Map<String, PartAppearance> byType = appearances.get(partType);
        return byType == null ? null : byType.get(id);
    }

    // Resolve a vehicle id to its base + layered part appearances. Returns null for an unknown id
    // (the caller then renders a placeholder). hasPhysics is true when a base part is present and the
    // vehicle declares the "wheel" physics (the only physics this step).
    public static ResolvedVehicle resolve(String vehicleId) {
        init();
        VehicleDefinition def = getVehicle(vehicleId);
        if (def == null) {
            return null;
        }
        PartAppearance base = null;
        Map<String, PartAppearance> layered = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : def.parts().entrySet()) {
            PartAppearance app = getAppearance(e.getKey(), e.getValue());
            if (app == null) {
                HaloOmniMotive.LOGGER.warn("Vehicle '{}': missing appearance for part {}:{}", vehicleId, e.getKey(), e.getValue());
                continue;
            }
            if (app.isBase()) {
                base = app;
            } else {
                layered.put(e.getKey(), app);
            }
        }
        boolean hasPhysics = "wheel".equals(def.physics()) && base != null;
        return new ResolvedVehicle(def, base, layered, hasPhysics);
    }
}
