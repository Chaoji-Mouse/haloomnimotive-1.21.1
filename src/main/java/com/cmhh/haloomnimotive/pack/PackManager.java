package com.cmhh.haloomnimotive.pack;

import com.cmhh.haloomnimotive.Config;
import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.pack.model.AttachmentBinding;
import com.cmhh.haloomnimotive.pack.model.AttachmentDef;
import com.cmhh.haloomnimotive.pack.model.BaseVehicleData;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;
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

// Content-pack registry + loader (see docs/architecture.md §4, docs/design.md §4 and the vehicle
// data spec docs/m12datasample.md).
//
// Packs are registered in Config.CUSTOM_PACKS (priority order, later packs override earlier ids).
// The bundled 'default_vehicle' pack is read from the mod jar's /packs/<name>/ (classpath); player
// packs are read from config/haloomnimotive/packs/<name>/ (disk). Each pack carries:
//   <pack>/info                       - pack metadata
//   <pack>/data/base/<id>.json        - chassis specs (attributes + attachment catalog + recipe)
//   <pack>/data/attachments/<part>/<id>.json - attachment parts (model + tag + own attributes)
public final class PackManager {
    private static final String BUNDLED_ROOT = "/packs/";                        // classpath root for bundled packs
    private static final Path DISK_ROOT = Paths.get("config", "haloomnimotive", "packs");

    // Packs bundled in the mod jar. On first run they are COPIED to config/haloomnimotive/packs/<name>/
    // (ensureBundledPacksOnDisk) so the definitions are editable like a player pack. The bundled
    // pack's MODEL/TEXTURE assets ship in the mod jar's built-in assets under the pack namespace.
    private static final List<String> BUNDLED_PACK_NAMES = List.of("default_vehicle");

    private static final String[] BUNDLED_PACK_FILES = {
            "info",
            "data/base/m12.json",
            "data/attachments/wheel/offroad.json",
    };

    private static Map<String, BaseVehicleData> baseVehicles;        // id -> chassis spec
    private static Map<String, Map<String, PartAppearance>> attachments; // partType -> (id -> part)
    private static boolean loaded;

    private PackManager() {
    }

    // Load every registered pack once (idempotent). Safe on both the client and a dedicated server.
    public static synchronized void init() {
        if (loaded) {
            return;
        }
        loaded = true;
        ensureBundledPacksOnDisk();
        baseVehicles = new LinkedHashMap<>();
        attachments = new LinkedHashMap<>();
        for (String packName : Config.CUSTOM_PACKS.get()) {
            loadPack(packName);
        }
        HaloOmniMotive.LOGGER.info("Content packs loaded: {} bases, {} attachment files",
                baseVehicles.size(), attachments.values().stream().mapToInt(Map::size).sum());
    }

    // Copy every bundled pack from the mod jar into config/haloomnimotive/packs/<name>/ on first run.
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
        Path baseDir = folder.resolve("data").resolve("base");
        if (Files.isDirectory(baseDir)) {
            try (var stream = Files.list(baseDir)) {
                stream.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(p -> {
                    try {
                        parseBaseFile(packName + "/base/" + p.getFileName(), Files.readAllBytes(p));
                    } catch (IOException e) {
                        HaloOmniMotive.LOGGER.error("Failed to read base file {}", p, e);
                    }
                });
            } catch (IOException e) {
                HaloOmniMotive.LOGGER.error("Failed to list bases in pack {}", packName, e);
            }
        }
        Path attachmentsDir = folder.resolve("data").resolve("attachments");
        if (Files.isDirectory(attachmentsDir)) {
            try (var parts = Files.list(attachmentsDir)) {
                parts.filter(Files::isDirectory).forEach(partDir -> {
                    String partType = partDir.getFileName().toString();
                    try (var files = Files.list(partDir)) {
                        files.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(p -> {
                            try {
                                parseAttachmentFile(packName + "/" + partType + "/" + p.getFileName(),
                                        partType, Files.readAllBytes(p));
                            } catch (IOException e) {
                                HaloOmniMotive.LOGGER.error("Failed to read attachment file {}", p, e);
                            }
                        });
                    } catch (IOException e) {
                        HaloOmniMotive.LOGGER.error("Failed to list attachments for part {} in pack {}", partType, packName, e);
                    }
                });
            } catch (IOException e) {
                HaloOmniMotive.LOGGER.error("Failed to list attachment parts in pack {}", packName, e);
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
                continue;
            }
            byte[] bytes = readClasspath(BUNDLED_ROOT + packName + "/" + file);
            if (bytes == null) {
                HaloOmniMotive.LOGGER.warn("Bundled pack '{}' missing {}", packName, file);
                continue;
            }
            if (file.startsWith("data/base/")) {
                parseBaseFile(packName + "/" + file, bytes);
            } else if (file.startsWith("data/attachments/")) {
                String rel = file.substring("data/attachments/".length());   // <part>/<id>.json
                int slash = rel.indexOf('/');
                if (slash > 0) {
                    parseAttachmentFile(packName + "/" + file, rel.substring(0, slash), bytes);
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

    private static void parseBaseFile(String source, byte[] bytes) {
        try {
            JsonObject o = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            String id = o.get("id").getAsString();
            ResourceLocation model = ResourceLocation.parse(o.get("model").getAsString());
            ResourceLocation texture = ResourceLocation.parse(o.get("texture").getAsString());
            ResourceLocation animation = o.has("animation") ? ResourceLocation.parse(o.get("animation").getAsString()) : null;
            double mass = o.has("mass") ? o.get("mass").getAsDouble() : 0.0;
            double health = o.has("health") ? o.get("health").getAsDouble() : 0.0;
            double reliability = o.has("reliability") ? o.get("reliability").getAsDouble() : 0.0;
            String physics = o.has("physics") ? o.get("physics").getAsString() : "";
            double turningRadius = o.has("turning radius") ? o.get("turning radius").getAsDouble() : 8.0;
            double lockTrigger = 0.5, lockMax = 0.7;
            if (o.has("high-speed steering lock")) {
                JsonObject lock = o.getAsJsonObject("high-speed steering lock");
                lockTrigger = lock.get("trigger speed ratio").getAsDouble();
                lockMax = lock.get("max lock ratio").getAsDouble();
            }
            Map<String, AttachmentDef> attachments = new LinkedHashMap<>();
            if (o.has("attachments")) {
                JsonObject atts = o.getAsJsonObject("attachments");
                for (Map.Entry<String, JsonElement> e : atts.entrySet()) {
                    String tag = e.getKey();
                    JsonObject def = e.getValue().getAsJsonObject();
                    String bone = def.has("bone") && def.get("bone").isJsonPrimitive()
                            ? def.get("bone").getAsString() : null;
                    Map<String, String> wheelBones = null;
                    if (def.has("bone") && def.get("bone").isJsonObject()) {
                        wheelBones = new LinkedHashMap<>();
                        for (Map.Entry<String, JsonElement> be : def.getAsJsonObject("bone").entrySet()) {
                            wheelBones.put(be.getKey(), be.getValue().getAsString());
                        }
                    }
                    String cover = def.has("appearance cover") ? def.get("appearance cover").getAsString() : null;
                    boolean visibility = def.has("visibility")
                            ? def.get("visibility").getAsBoolean()
                            : (bone != null || wheelBones != null);
                    List<String> incompatible = stringList(def, "incompatible");
                    attachments.put(tag, new AttachmentDef(tag, bone, wheelBones, cover, visibility, incompatible));
                }
            }
            List<String> recipe = stringList(o, "recipe");
            BaseVehicleData prev = baseVehicles.put(id,
                    new BaseVehicleData(id, model, texture, animation, mass, health, reliability,
                            physics, turningRadius, lockTrigger, lockMax, attachments, recipe));
            if (prev != null) {
                HaloOmniMotive.LOGGER.info("Base '{}' overridden by {}", id, source);
            }
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Failed to parse base file {}: {}", source, e.getMessage());
        }
    }

    private static void parseAttachmentFile(String source, String partType, byte[] bytes) {
        try {
            JsonObject o = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            String id = o.get("id").getAsString();
            ResourceLocation model = ResourceLocation.parse(o.get("model").getAsString());
            ResourceLocation texture = ResourceLocation.parse(o.get("texture").getAsString());
            ResourceLocation animation = o.has("animation") ? ResourceLocation.parse(o.get("animation").getAsString()) : null;
            List<String> bones = stringList(o, "bones");
            List<String> mirrorBones = stringList(o, "mirrorBones");
            String tag = o.has("tag") ? o.get("tag").getAsString() : null;
            double mass = o.has("mass") ? o.get("mass").getAsDouble() : 0.0;
            double health = o.has("health") ? o.get("health").getAsDouble() : 0.0;
            double reliability = o.has("reliability") ? o.get("reliability").getAsDouble() : 0.0;
            PartAppearance app = new PartAppearance(partType, id, model, texture, animation,
                    bones, mirrorBones, tag, mass, health, reliability);
            attachments.computeIfAbsent(partType, k -> new LinkedHashMap<>()).put(id, app);
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Failed to parse attachment file {}: {}", source, e.getMessage());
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

    // Names of the packs bundled in the mod jar.
    public static List<String> bundledPackNames() {
        return BUNDLED_PACK_NAMES;
    }

    public static boolean isBundledPack(String packName) {
        return BUNDLED_PACK_NAMES.contains(packName);
    }

    public static BaseVehicleData getBase(String id) {
        init();
        return id == null ? null : baseVehicles.get(id);
    }

    public static PartAppearance getAttachment(String partType, String id) {
        init();
        Map<String, PartAppearance> byType = attachments.get(partType);
        return byType == null ? null : byType.get(id);
    }

    // Resolve a vehicle: the chassis (base) + the equipped attachments (NBT `parts`). Returns null for
    // an unknown base id (the caller then renders a placeholder). hasPhysics is true when the chassis
    // declares the "vehicle_wheel" physics. Incompatible attachment tags are skipped with a warning.
    public static ResolvedVehicle resolve(String vehicleId, Map<String, String> parts) {
        init();
        BaseVehicleData base = getBase(vehicleId);
        if (base == null) {
            return null;
        }
        Map<String, PartAppearance> equipped = new LinkedHashMap<>();
        Map<String, AttachmentBinding> bindings = new LinkedHashMap<>();
        double mass = base.mass();
        double health = base.health();
        double reliability = base.reliability();
        if (parts != null) {
            for (Map.Entry<String, String> e : parts.entrySet()) {
                PartAppearance app = getAttachment(e.getKey(), e.getValue());
                if (app == null) {
                    HaloOmniMotive.LOGGER.warn("Vehicle '{}': missing attachment {}:{}", vehicleId, e.getKey(), e.getValue());
                    continue;
                }
                String tag = app.tag();
                AttachmentDef def = tag == null ? null : base.attachments().get(tag);
                if (def != null && isConflicting(def, tag, equipped, base)) {
                    HaloOmniMotive.LOGGER.warn("Vehicle '{}': attachment {}:{} (tag '{}') conflicts with an equipped attachment - skipped",
                            vehicleId, e.getKey(), e.getValue(), tag);
                    continue;
                }
                equipped.put(e.getKey(), app);
                bindings.put(e.getKey(), buildBinding(app, def));
                mass += app.mass();
                health += app.health();
                reliability += app.reliability();
            }
        }
        reliability = Math.min(reliability, 1.0);
        boolean hasPhysics = "vehicle_wheel".equals(base.physics());
        return new ResolvedVehicle(base, equipped, bindings, mass, health, reliability, hasPhysics);
    }

    // A new part (tag T, def D) conflicts if any already-equipped part's tag is in D.incompatible,
    // or if T is in an already-equipped part's def incompatible list.
    private static boolean isConflicting(AttachmentDef def, String tag, Map<String, PartAppearance> equipped,
                                         BaseVehicleData base) {
        for (PartAppearance existing : equipped.values()) {
            String existingTag = existing.tag();
            if (existingTag != null) {
                if (def.incompatible().contains(existingTag)) {
                    return true;
                }
                AttachmentDef existingDef = base.attachments().get(existingTag);
                if (existingDef != null && existingDef.incompatible().contains(tag)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static AttachmentBinding buildBinding(PartAppearance app, AttachmentDef def) {
        if (def != null) {
            if (def.wheelBones() != null) {
                List<String> bones = def.wheelBones().values().stream()
                        .filter(s -> !s.isEmpty()).distinct().toList();
                List<String> mirror = def.wheelBones().entrySet().stream()
                        .filter(e -> e.getKey().startsWith("left") && !e.getValue().isEmpty())
                        .map(Map.Entry::getValue).distinct().toList();
                return new AttachmentBinding(bones, mirror, def.wheelBones(), def.visibility(), def.appearanceCover());
            }
            if (def.bone() != null && !def.bone().isEmpty()) {
                return new AttachmentBinding(List.of(def.bone()), List.of(), null, def.visibility(), def.appearanceCover());
            }
        }
        // No bone for this tag in the catalog (or no catalog entry): fall back to the part's own bones.
        boolean visible = def == null || def.visibility();
        String cover = def == null ? null : def.appearanceCover();
        return new AttachmentBinding(app.bones(), app.mirrorBones(), null, visible, cover);
    }
}
