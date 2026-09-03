package com.cmhh.haloomnimotive.pack;

import com.cmhh.haloomnimotive.Config;
import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.pack.model.AccelPhase;
import com.cmhh.haloomnimotive.pack.model.AttachmentBinding;
import com.cmhh.haloomnimotive.pack.model.AttachmentDef;
import com.cmhh.haloomnimotive.pack.model.BaseVehicleData;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;
import com.cmhh.haloomnimotive.pack.model.SeatDef;
import com.cmhh.haloomnimotive.pack.model.StabilityNode;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.ArrayList;
import java.util.HashMap;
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
            "data/attachments/wheel/wheel_offroad.json",
            "data/attachments/engine/carengine_v8.json",
            "data/attachments/engine/carengine_L6.json",
            "data/attachments/suspension/balanced_suspension.json",
            "data/attachments/suspension/sensitive_suspension.json",
            "data/attachments/suspension/stable_suspension.json",
            "data/attachments/front bumper/balanced_front_bumper.json",
            "data/attachments/front bumper/heavy_front_bumper.json",
            "data/attachments/front bumper/lite_front_bumper.json",
            "data/attachments/rear bumper/balanced_rear_bumper.json",
            "data/attachments/rear bumper/heavy_rear_bumper.json",
            "data/attachments/rear bumper/lite_rear_bumper.json",
            "data/attachments/other/balanced_electronic_devices.json",
            "data/attachments/other/sensitive_electronic_devices.json",
            "data/attachments/other/stable_electronic_devices.json",
            "data/attachments/fuel tank/extra_gas_tank.json",
            "data/attachments/fuel tank/extra_tank.json",
            // per-part localization files (pack assets: display names for each language)
            "assets/default_vehicle/lang/part/wheel_offroad.json",
            "assets/default_vehicle/lang/part/carengine_v8.json",
            "assets/default_vehicle/lang/part/carengine_L6.json",
            "assets/default_vehicle/lang/part/balanced_suspension.json",
            "assets/default_vehicle/lang/part/sensitive_suspension.json",
            "assets/default_vehicle/lang/part/stable_suspension.json",
            "assets/default_vehicle/lang/part/balanced_front_bumper.json",
            "assets/default_vehicle/lang/part/heavy_front_bumper.json",
            "assets/default_vehicle/lang/part/lite_front_bumper.json",
            "assets/default_vehicle/lang/part/balanced_rear_bumper.json",
            "assets/default_vehicle/lang/part/heavy_rear_bumper.json",
            "assets/default_vehicle/lang/part/lite_rear_bumper.json",
            "assets/default_vehicle/lang/part/balanced_electronic_devices.json",
            "assets/default_vehicle/lang/part/sensitive_electronic_devices.json",
            "assets/default_vehicle/lang/part/stable_electronic_devices.json",
            "assets/default_vehicle/lang/part/extra_gas_tank.json",
            "assets/default_vehicle/lang/part/extra_tank.json",
    };

    private static Map<String, BaseVehicleData> baseVehicles;        // id -> chassis spec
    private static Map<String, Map<String, PartAppearance>> attachments; // partType -> (id -> part)
    private static Map<String, Map<String, String>> partLocalizations; // partId -> (langCode -> display name)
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
        partLocalizations = new HashMap<>();
        for (String packName : Config.CUSTOM_PACKS.get()) {
            loadPack(packName);
        }
        HaloOmniMotive.LOGGER.info("Content packs loaded: {} bases, {} attachment files",
                baseVehicles.size(), attachments.values().stream().mapToInt(Map::size).sum());
    }

    // Sync every bundled pack from the mod classpath into config/haloomnimotive/packs/<name>/. The whole
    // pack is enumerated (dev: the resources dir; packaged: the mod jar entries), so newly added data /
    // asset files sync automatically without a code change. On later runs only NEW files are copied
    // (missing on disk) so the player's edits to existing files are preserved.
    public static void ensureBundledPacksOnDisk() {
        for (String packName : BUNDLED_PACK_NAMES) {
            Path dest = DISK_ROOT.resolve(packName);
            try {
                Files.createDirectories(dest);
            } catch (IOException e) {
                HaloOmniMotive.LOGGER.error("Failed to create pack directory {}", dest, e);
                continue;
            }
            Map<String, byte[]> files = bundledPackFiles(packName);
            int copied = 0;
            if (files != null && !files.isEmpty()) {
                for (Map.Entry<String, byte[]> e : files.entrySet()) {
                    Path out = dest.resolve(e.getKey());
                    if (Files.exists(out)) {
                        continue;
                    }
                    try {
                        Files.createDirectories(out.getParent());
                        Files.write(out, e.getValue());
                        copied++;
                    } catch (IOException ex) {
                        HaloOmniMotive.LOGGER.error("Failed to copy bundled pack file {}", e.getKey(), ex);
                    }
                }
            } else {
                copied = copyWhitelist(packName, dest);
            }
            HaloOmniMotive.LOGGER.info("Bundled pack '{}' synced {} new file(s) -> {}", packName, copied, dest);
        }
    }

    // Candidate filesystem roots for the bundled pack, in priority order. getResource can return null
    // for directories on some classloaders (NeoForge dev), so we also navigate from the code source
    // (IDE output dirs like bin/main, gradle build/resources/main) and the project source folder.
    private static List<Path> bundledPackDirs(String packName) {
        List<Path> dirs = new ArrayList<>();
        // 1) The info resource URL (a file: dir, or NeoForge's union: protocol wrapping a real folder).
        try {
            URL infoUrl = PackManager.class.getResource(BUNDLED_ROOT + packName + "/info");
            if (infoUrl != null) {
                if ("file".equals(infoUrl.getProtocol())) {
                    dirs.add(Paths.get(infoUrl.toURI()).getParent());
                } else if ("union".equals(infoUrl.getProtocol())) {
                    addUnionCandidates(dirs, infoUrl, packName);
                }
            }
        } catch (Exception ignored) {
        }
        // 2) The code source (classes output dir): resources are co-located or under build/resources/main.
        try {
            URL codeSource = PackManager.class.getProtectionDomain().getCodeSource().getLocation();
            if (codeSource != null) {
                if ("file".equals(codeSource.getProtocol())) {
                    addFromBase(dirs, Paths.get(codeSource.toURI()), packName);
                } else if ("union".equals(codeSource.getProtocol())) {
                    addUnionCandidates(dirs, codeSource, packName);
                }
            }
        } catch (Exception ignored) {
        }
        // 3) Project root (gradle cwd).
        dirs.add(Paths.get("src", "main", "resources", "packs", packName));

        List<Path> valid = new ArrayList<>();
        for (Path d : dirs) {
            if (d != null && Files.isDirectory(d) && Files.exists(d.resolve("info")) && !valid.contains(d)) {
                valid.add(d);
            }
        }
        return valid;
    }

    // NeoForge's "union" URL looks like: union:/abs/classes/%23191!packs/<name>/info.
    // Strip the protocol + the file-index marker to recover the classes directory.
    private static void addUnionCandidates(List<Path> dirs, URL url, String packName) {
        String s = url.toString();
        if (!s.startsWith("union:")) {
            return;
        }
        s = s.substring("union:".length());
        int bang = s.lastIndexOf('!');
        if (bang >= 0) {
            s = s.substring(0, bang); // .../build/classes/java/main/%23191
        }
        int marker = s.lastIndexOf('#');
        if (marker >= 0) {
            s = s.substring(0, marker); // .../build/classes/java/main
        }
        if (s.length() > 2 && s.charAt(0) == '/' && s.charAt(2) == ':') {
            s = s.substring(1); // "/D:/..." -> "D:/..." on Windows
        }
        try {
            addFromBase(dirs, Paths.get(s), packName);
        } catch (Exception ignored) {
        }
    }

    private static void addFromBase(List<Path> dirs, Path base, String packName) {
        dirs.add(base.resolve("packs").resolve(packName)); // co-located resources (e.g. bin/main)
        Path p = base;
        for (int i = 0; i < 6 && p != null; i++) {
            dirs.add(p.resolve("resources").resolve("main").resolve("packs").resolve(packName));
            dirs.add(p.resolve("src").resolve("main").resolve("resources").resolve("packs").resolve(packName));
            p = p.getParent();
        }
    }

    // Enumerate the bundled pack as {relativePath: bytes}. Works for a resources directory (dev) or the
    // mod jar (packaged launcher - the info URL there is NeoForge's union: protocol wrapping the jar).
    private static Map<String, byte[]> bundledPackFiles(String packName) {
        for (Path dir : bundledPackDirs(packName)) {
            HaloOmniMotive.LOGGER.info("Bundled pack '{}' reading from dir {}", packName, dir);
            Map<String, byte[]> files = readDirFiles(dir);
            if (!files.isEmpty()) {
                return files;
            }
        }
        Path jar = bundledPackJar(packName);
        if (jar != null) {
            HaloOmniMotive.LOGGER.info("Bundled pack '{}' reading from jar {}", packName, jar);
            return readJarFiles(jar, "packs/" + packName + "/");
        }
        return null;
    }

    private static Path bundledPackJar(String packName) {
        try {
            Path jar = jarFromUrl(PackManager.class.getResource(BUNDLED_ROOT + packName + "/info"));
            if (jar != null) {
                return jar;
            }
            return jarFromUrl(PackManager.class.getProtectionDomain().getCodeSource().getLocation());
        } catch (Exception ignored) {
        }
        return null;
    }

    // Recover the underlying .jar from a jar: or union: URL (NeoForge wraps files in "union" URLs).
    private static Path jarFromUrl(URL url) {
        if (url == null) {
            return null;
        }
        try {
            if ("jar".equals(url.getProtocol())) {
                return Paths.get(((JarURLConnection) url.openConnection()).getJarFileURL().toURI());
            }
            if ("union".equals(url.getProtocol())) {
                String s = url.toString().substring("union:".length());
                int bang = s.lastIndexOf('!');
                if (bang >= 0) {
                    s = s.substring(0, bang);
                }
                // Strip NeoForge's file-index marker: "#191" or URL-encoded "%23191".
                int marker = s.lastIndexOf('#');
                if (marker >= 0) {
                    s = s.substring(0, marker);
                } else {
                    int encoded = s.lastIndexOf("%23");
                    if (encoded >= 0) {
                        s = s.substring(0, encoded);
                    }
                }
                if (s.endsWith(".jar")) {
                    if (s.length() > 2 && s.charAt(0) == '/' && s.charAt(2) == ':') {
                        s = s.substring(1);
                    }
                    return Paths.get(s);
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static Map<String, byte[]> readDirFiles(Path dir) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        try (var stream = Files.walk(dir)) {
            for (Path p : stream.filter(Files::isRegularFile).toList()) {
                try {
                    files.put(dir.relativize(p).toString().replace('\\', '/'), Files.readAllBytes(p));
                } catch (IOException ignored) {
                }
            }
        } catch (IOException ignored) {
        }
        return files;
    }

    private static Map<String, byte[]> readJarFiles(Path jar, String prefix) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        try (JarFile jarFile = new JarFile(jar.toFile())) {
            Enumeration<JarEntry> entries = jarFile.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!name.startsWith(prefix) || entry.isDirectory()) {
                    continue;
                }
                try (InputStream in = jarFile.getInputStream(entry)) {
                    files.put(name.substring(prefix.length()), in.readAllBytes());
                } catch (IOException ignored) {
                }
            }
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Failed to read bundled pack jar {}", jar, e);
        }
        return files;
    }

    // Last-resort sync from the hardcoded whitelist (used when the classpath can't be walked).
    private static int copyWhitelist(String packName, Path dest) {
        int copied = 0;
        for (String file : BUNDLED_PACK_FILES) {
            byte[] bytes = readClasspath(BUNDLED_ROOT + packName + "/" + file);
            if (bytes == null) {
                continue;
            }
            Path out = dest.resolve(file);
            if (Files.exists(out)) {
                continue;
            }
            try {
                Files.createDirectories(out.getParent());
                Files.write(out, bytes);
                copied++;
            } catch (IOException e) {
                HaloOmniMotive.LOGGER.error("Failed to copy bundled pack file {} from pack {}", file, packName, e);
            }
        }
        return copied;
    }



    private static void loadPack(String packName) {
        // Load the bundled/classpath pack FIRST, then the disk pack: disk files override the bundled
        // ones (player edits win), while newly-added files that haven't reached disk yet still load
        // from the classpath. Adding pack content therefore needs no disk-sync round trip.
        loadBundledPack(packName);
        Path disk = DISK_ROOT.resolve(packName);
        if (Files.isDirectory(disk)) {
            loadDiskPack(packName, disk);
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
        loadPartLocalizations(folder);
    }

    // Read the pack's per-part localization files (<pack>/assets/<ns>/lang/part/<id>.json), each
    // {langCode: displayName}. Stored as partId -> (langCode -> name).
    private static void loadPartLocalizations(Path folder) {
        Path langDir = folder.resolve("assets").resolve("default_vehicle").resolve("lang").resolve("part");
        if (!Files.isDirectory(langDir)) {
            return;
        }
        try (var files = Files.list(langDir)) {
            files.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(p -> {
                try {
                    String partId = p.getFileName().toString().replace(".json", "");
                    JsonObject o = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
                    Map<String, String> byLang = new HashMap<>();
                    for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                        byLang.put(e.getKey(), e.getValue().getAsString());
                    }
                    partLocalizations.put(partId, byLang);
                } catch (Exception e) {
                    HaloOmniMotive.LOGGER.error("Failed to parse part localization file {}", p, e.getMessage());
                }
            });
        } catch (IOException e) {
            HaloOmniMotive.LOGGER.error("Failed to list part localizations in pack folder {}", folder, e);
        }
    }

    // Localized display name for a part id, for the given language code (falls back to en_us, then null).
    public static String partLocalizedName(String partId, String lang) {
        init();
        Map<String, String> byLang = partLocalizations.get(partId);
        if (byLang == null) {
            return null;
        }
        String name = byLang.get(lang);
        return name != null ? name : byLang.get("en_us");
    }

    // Load every file of the bundled pack straight from the classpath (dev: the resources dir on the
    // classpath; packaged: the mod jar entries), mirroring loadDiskPack. Enumerates the whole pack, so
    // newly-added files are loaded without touching any whitelist.
    private static void loadBundledPack(String packName) {
        int before = attachments.values().stream().mapToInt(Map::size).sum();
        Map<String, byte[]> files = bundledPackFiles(packName);
        if (files == null || files.isEmpty()) {
            HaloOmniMotive.LOGGER.warn("Content pack '{}' not found bundled", packName);
            return;
        }
        for (Map.Entry<String, byte[]> e : files.entrySet()) {
            String rel = e.getKey();
            if (rel.startsWith("data/base/")) {
                parseBaseFile(packName + "/" + rel, e.getValue());
            } else if (rel.startsWith("data/attachments/")) {
                String rest = rel.substring("data/attachments/".length()); // <part>/<id>.json
                int slash = rest.indexOf('/');
                if (slash > 0) {
                    parseAttachmentFile(packName + "/" + rel, rest.substring(0, slash), e.getValue());
                }
            }
        }
        loadBundledLocalizations(files);
        int after = attachments.values().stream().mapToInt(Map::size).sum();
        HaloOmniMotive.LOGGER.info("Bundled pack '{}' added {} attachment files", packName, after - before);
    }

    // Read the pack's per-part localization files from the bundled file map (assets/<ns>/lang/part/*.json).
    private static void loadBundledLocalizations(Map<String, byte[]> files) {
        String marker = "/lang/part/";
        for (Map.Entry<String, byte[]> e : files.entrySet()) {
            String rel = e.getKey();
            if (!rel.startsWith("assets/") || !rel.endsWith(".json") || !rel.contains(marker)) {
                continue;
            }
            String partId = rel.substring(rel.lastIndexOf('/') + 1, rel.length() - ".json".length());
            try {
                JsonObject o = JsonParser.parseString(new String(e.getValue(), StandardCharsets.UTF_8)).getAsJsonObject();
                Map<String, String> byLang = new HashMap<>();
                for (Map.Entry<String, JsonElement> le : o.entrySet()) {
                    byLang.put(le.getKey(), le.getValue().getAsString());
                }
                partLocalizations.put(partId, byLang);
            } catch (Exception ex) {
                HaloOmniMotive.LOGGER.error("Failed to parse bundled part localization {}", rel, ex);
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
            ResourceLocation icon = o.has("icon") ? ResourceLocation.parse(o.get("icon").getAsString()) : null;
            double mass = o.has("mass") ? o.get("mass").getAsDouble() : 0.0;
            double health = o.has("health") ? o.get("health").getAsDouble() : 0.0;
            double reliability = o.has("reliability") ? o.get("reliability").getAsDouble() : 0.0;
            String physics = o.has("physics") ? o.get("physics").getAsString() : "";
            double turningRadius = o.has("turning radius") ? o.get("turning radius").getAsDouble() : 8.0;
            double tankSize = o.has("tank size") ? o.get("tank size").getAsDouble() : 0.0;
            // Chassis "engine efficiency" (cannot be negative): scales the engine curve's speed nodes
            // and the fuel consumption, capping this chassis's top speed (docs/m12datasample.md).
            double engineEfficiency = o.has("engine efficiency") ? Math.max(0.0, o.get("engine efficiency").getAsDouble()) : 1.0;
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
                    int number = def.has("number") ? def.get("number").getAsInt() : 1;
                    boolean nonessential = def.has("nonessential") && def.get("nonessential").getAsBoolean();
                    attachments.put(tag, new AttachmentDef(tag, bone, wheelBones, cover, visibility, incompatible, number, nonessential));
                }
            }
            List<String> recipe = stringList(o, "recipe");
            List<String> defaultAppearance = o.has("default appearance") ? stringList(o, "default appearance") : null;
            List<SeatDef> seats = new ArrayList<>();
            if (o.has("passenger")) {
                // Mountable seats: {position:[x,y,z] (vehicle-local blocks), "is driver":bool,
                // "incompatible":[tags] (equipped attachments removing the seat), "prerequisites":[tags]
                // (attachments that must all be equipped for the seat), "yaw min"/"yaw max" (degrees,
                // clamps the seated rider's look; yaw max < yaw min = the back half),
                // "use advanced first-person":bool + "advanced first-person offset":{position:[x,y,z],
                // bone:"<name>"} (first person is bound to that vehicle-local point instead of the eye),
                // "advanced third-person":bool + "advanced third-person offset":{anchor:[x,y,z],
                // distance:num, bone:"<name>"} (third-person back camera orbits the anchor, `distance`
                // blocks away)}. See docs/m12datasample.md.
                for (JsonElement el : o.getAsJsonArray("passenger")) {
                    JsonObject s = el.getAsJsonObject();
                    if (s.has("position") && s.get("position").isJsonArray()) {
                        JsonArray pos = s.getAsJsonArray("position");
                        if (pos.size() >= 3) {
                            Double yawMin = s.has("yaw min") ? s.get("yaw min").getAsDouble() : null;
                            Double yawMax = s.has("yaw max") ? s.get("yaw max").getAsDouble() : null;
                            boolean advanced = s.has("use advanced first-person")
                                    && s.get("use advanced first-person").getAsBoolean();
                            Vec3 cameraOffset = null;
                            if (s.has("advanced first-person offset") && s.get("advanced first-person offset").isJsonObject()) {
                                JsonObject off = s.getAsJsonObject("advanced first-person offset");
                                if (off.has("position") && off.get("position").isJsonArray()) {
                                    JsonArray op = off.getAsJsonArray("position");
                                    if (op.size() >= 3) {
                                        cameraOffset = new Vec3(op.get(0).getAsDouble(),
                                                op.get(1).getAsDouble(), op.get(2).getAsDouble());
                                    }
                                }
                            }
                            boolean advancedThird = s.has("advanced third-person")
                                    && s.get("advanced third-person").getAsBoolean();
                            Vec3 thirdAnchor = null;
                            double thirdDistance = 4.0;
                            if (s.has("advanced third-person offset") && s.get("advanced third-person offset").isJsonObject()) {
                                JsonObject off = s.getAsJsonObject("advanced third-person offset");
                                if (off.has("anchor") && off.get("anchor").isJsonArray()) {
                                    JsonArray ap = off.getAsJsonArray("anchor");
                                    if (ap.size() >= 3) {
                                        thirdAnchor = new Vec3(ap.get(0).getAsDouble(),
                                                ap.get(1).getAsDouble(), ap.get(2).getAsDouble());
                                    }
                                }
                                if (off.has("distance")) {
                                    thirdDistance = off.get("distance").getAsDouble();
                                }
                            }
                            seats.add(new SeatDef(pos.get(0).getAsDouble(), pos.get(1).getAsDouble(),
                                    pos.get(2).getAsDouble(),
                                    s.has("is driver") && s.get("is driver").getAsBoolean(),
                                    stringList(s, "incompatible"),
                                    stringList(s, "prerequisites"),
                                    yawMin, yawMax, advanced, cameraOffset,
                                    advancedThird, thirdAnchor, thirdDistance));
                        }
                    }
                }
            }
            BaseVehicleData prev = baseVehicles.put(id,
                    new BaseVehicleData(id, model, texture, animation, icon, mass, health, reliability,
                            physics, turningRadius, tankSize, engineEfficiency, lockTrigger, lockMax, attachments, defaultAppearance, recipe, seats));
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
            // model/texture are optional - a part with visibility=false (e.g. an engine with no bone)
            // needs no model; the render layer skips it anyway.
            ResourceLocation model = o.has("model") ? ResourceLocation.parse(o.get("model").getAsString()) : null;
            ResourceLocation texture = o.has("texture") ? ResourceLocation.parse(o.get("texture").getAsString()) : null;
            ResourceLocation animation = o.has("animation") ? ResourceLocation.parse(o.get("animation").getAsString()) : null;
            List<String> bones = stringList(o, "bones");
            List<String> mirrorBones = stringList(o, "mirrorBones");
            String tag = o.has("tag") ? o.get("tag").getAsString() : null;
            double mass = o.has("mass") ? o.get("mass").getAsDouble() : 0.0;
            double health = o.has("health") ? o.get("health").getAsDouble() : 0.0;
            double reliability = o.has("reliability") ? o.get("reliability").getAsDouble() : 0.0;
            double maxLateralG = o.has("maximum lateral g") ? o.get("maximum lateral g").getAsDouble() : 0.0;
            double overcomingHeights = o.has("overcoming heights") ? o.get("overcoming heights").getAsDouble() : 0.0;
            double tankSize = o.has("tank size") ? o.get("tank size").getAsDouble() : 0.0;
            List<AccelPhase> phases = new ArrayList<>();
            if (o.has("acceleration phase")) {
                for (JsonElement el : o.getAsJsonArray("acceleration phase")) {
                    JsonObject node = el.getAsJsonObject();
                    phases.add(new AccelPhase(node.get("speed").getAsDouble(), node.get("acceleration").getAsDouble()));
                }
            }
            String fuel = o.has("fuel") ? o.get("fuel").getAsString() : "";
            double maxFuelConsumption = o.has("max fuel consumption") ? o.get("max fuel consumption").getAsDouble() : 0.0;
            double turnRadiusMultiplier = o.has("turning radius multiplier") ? o.get("turning radius multiplier").getAsDouble() : 1.0;
            Double lockTrigger = null, lockMax = null;
            if (o.has("high-speed steering lock")) {
                JsonObject lock = o.getAsJsonObject("high-speed steering lock");
                lockTrigger = lock.get("trigger speed ratio").getAsDouble();
                lockMax = lock.get("max lock ratio").getAsDouble();
            }
            // Electronic stability (electronic devices): a drift slide-angle (deg) -> with-turn
            // steering sensitivity curve; linear between nodes, first node must be sensitivity 1
            // (docs/attachmentsdatasample.md).
            List<StabilityNode> stability = new ArrayList<>();
            if (o.has("electronic stability")) {
                for (JsonElement el : o.getAsJsonArray("electronic stability")) {
                    JsonObject node = el.getAsJsonObject();
                    stability.add(new StabilityNode(node.get("angle").getAsDouble(), node.get("sensitivity").getAsDouble()));
                }
            }
            List<String> recipe = stringList(o, "recipe");
            PartAppearance app = new PartAppearance(partType, id, model, texture, animation,
                    bones, mirrorBones, tag, mass, health, reliability, maxLateralG, overcomingHeights,
                    phases, fuel, maxFuelConsumption, turnRadiusMultiplier, lockTrigger, lockMax, tankSize,
                    stability, recipe);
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

    // All loaded chassis, in pack load order (for the design desk chassis picker).
    public static List<BaseVehicleData> allBases() {
        init();
        return List.copyOf(baseVehicles.values());
    }

    // All parts belonging to a catalog tag (PartAppearance.tag() == tag), in load order. Used by the
    // design desk to list the selectable parts of each part tag.
    public static List<PartAppearance> partsForTag(String tag) {
        init();
        if (tag == null) {
            return List.of();
        }
        List<PartAppearance> result = new ArrayList<>();
        for (Map<String, PartAppearance> byType : attachments.values()) {
            for (PartAppearance app : byType.values()) {
                if (tag.equals(app.tag())) {
                    result.add(app);
                }
            }
        }
        return result;
    }

    // Whether two part tags conflict (either direction's `incompatible` list contains the other).
    // Used by the design desk to mark conflicting parts red.
    public static boolean tagsConflict(BaseVehicleData base, String tagA, String tagB) {
        if (base == null || tagA == null || tagB == null || tagA.equals(tagB)) {
            return false;
        }
        AttachmentDef defA = base.attachments().get(tagA);
        AttachmentDef defB = base.attachments().get(tagB);
        return (defA != null && defA.incompatible().contains(tagB))
                || (defB != null && defB.incompatible().contains(tagA));
    }

    // One crafting material: an item + how many are needed.
    public record Material(Item item, int count) {
    }

    // The crafting materials for a design: the chassis recipe + each equipped part's recipe. A part's
    // recipe describes ONE unit; the chassis catalog's `number` (e.g. 4 for the m12's medium wheels)
    // multiplies it. Recipe entries look like "minecraft:iron_ingot 5"; the count is summed per item.
    public static List<Material> designMaterials(String vehicleId, Map<String, String> parts) {
        List<Material> out = new ArrayList<>();
        ResolvedVehicle v = resolve(vehicleId, parts);
        if (v == null) {
            return out;
        }
        for (String entry : v.base().recipe()) {
            addMaterial(out, entry, 1);
        }
        for (PartAppearance app : v.equippedParts().values()) {
            int multiplier = 1;
            String tag = app.tag();
            if (tag != null) {
                AttachmentDef def = v.base().attachments().get(tag);
                if (def != null) {
                    multiplier = Math.max(1, def.number());
                }
            }
            for (String entry : app.recipe()) {
                addMaterial(out, entry, multiplier);
            }
        }
        return out;
    }

    private static void addMaterial(List<Material> out, String entry, int multiplier) {
        int idx = entry.lastIndexOf(' ');
        if (idx <= 0) {
            return;
        }
        try {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(entry.substring(0, idx)));
            int count = Integer.parseInt(entry.substring(idx + 1).trim()) * multiplier;
            if (item == null || item == Items.AIR) {
                return;
            }
            for (int i = 0; i < out.size(); i++) {
                if (out.get(i).item() == item) {
                    out.set(i, new Material(item, out.get(i).count() + count));
                    return;
                }
            }
            out.add(new Material(item, count));
        } catch (Exception ignored) {
            // unparseable recipe entry - skip
        }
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
        double tankSize = base.tankSize();
        double maxLateralG = 0.0, overcomingHeights = 0.0, maxFuelConsumption = 0.0;
        double turnRadiusMultiplier = 1.0;
        List<AccelPhase> phases = List.of();
        String fuel = "";
        Double lockTrigger = null, lockMax = null;
        List<StabilityNode> stability = List.of(); // electronic stability (off by default)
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
                // Mass of a counted part (e.g. wheels) is per-unit x the chassis attachment's number.
                mass += app.mass() * (def == null ? 1 : def.number());
                health += app.health();
                reliability += app.reliability();
                tankSize += app.tankSize();
                if (app.maxLateralG() > 0) {
                    maxLateralG = app.maxLateralG();
                }
                if (app.overcomingHeights() > 0) {
                    overcomingHeights = app.overcomingHeights();
                }
                if (!app.accelerationPhases().isEmpty()) {
                    phases = app.accelerationPhases();
                }
                if (!app.fuel().isEmpty()) {
                    fuel = app.fuel();
                }
                if (app.maxFuelConsumption() > 0) {
                    maxFuelConsumption = app.maxFuelConsumption();
                }
                if (app.turnRadiusMultiplier() != 0) {
                    turnRadiusMultiplier = app.turnRadiusMultiplier();
                }
                if (app.lockTriggerRatio() != null) {
                    lockTrigger = app.lockTriggerRatio();
                }
                if (app.lockMaxRatio() != null) {
                    lockMax = app.lockMaxRatio();
                }
                if (!app.electronicStability().isEmpty()) {
                    stability = app.electronicStability();
                }
            }
        }
        // Defaults when the corresponding attachment isn't equipped.
        if (maxLateralG <= 0) {
            maxLateralG = 1.0; // grip limit (was DRIFT_G_ENTER)
        }
        if (overcomingHeights <= 0) {
            overcomingHeights = 2.0; // max climb (was STEP_HEIGHT)
        }
        if (phases.isEmpty()) {
            phases = List.of(new AccelPhase(0, 2.5), new AccelPhase(100, 0)); // default flat engine
        }
        // The chassis's "engine efficiency" caps the engine: it scales every speed node of the engine
        // curve (the acceleration values are unchanged) and the fuel consumption, so the chassis sets
        // the top-speed limit (docs/m12datasample.md). Applied after the default fallback too.
        double engineEfficiency = base.engineEfficiency();
        if (engineEfficiency != 1.0) {
            List<AccelPhase> scaled = new ArrayList<>(phases.size());
            for (AccelPhase p : phases) {
                scaled.add(new AccelPhase(p.speedKmh() * engineEfficiency, p.acceleration()));
            }
            phases = scaled;
            maxFuelConsumption *= engineEfficiency;
        }
        double lockTriggerRatio = lockTrigger != null ? lockTrigger : base.lockTriggerRatio();
        double lockMaxRatio = lockMax != null ? lockMax : base.lockMaxRatio();
        double maxSpeed = getMaxSpeedFromPhases(phases);
        reliability = Math.min(reliability, 1.0);
        boolean hasPhysics = "vehicle_wheel".equals(base.physics());
        return new ResolvedVehicle(base, equipped, bindings, mass, health, reliability, tankSize,
                maxLateralG, overcomingHeights, phases, fuel, maxFuelConsumption, turnRadiusMultiplier,
                lockTriggerRatio, lockMaxRatio, stability, maxSpeed, hasPhysics);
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

    // The engine curve's top speed = the last node's speed (km/h -> m/s); where the curve ends the
    // acceleration has reached 0. The default curve ends at 100 km/h.
    private static double getMaxSpeedFromPhases(List<AccelPhase> phases) {
        if (phases.isEmpty()) {
            return 27.78;
        }
        return phases.get(phases.size() - 1).speedKmh() / 3.6;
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
