package com.cmhh.haloomnimotive.pack;

import com.cmhh.haloomnimotive.Config;
import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.pack.model.AccelPhase;
import com.cmhh.haloomnimotive.pack.model.AttachmentBinding;
import com.cmhh.haloomnimotive.pack.model.AttachmentDef;
import com.cmhh.haloomnimotive.pack.model.BaseVehicleData;
import com.cmhh.haloomnimotive.pack.model.ChassisSoundSpec;
import com.cmhh.haloomnimotive.pack.model.EngineCurve;
import com.cmhh.haloomnimotive.pack.model.ExplosionDef;
import com.cmhh.haloomnimotive.pack.model.Gearbox;
import com.cmhh.haloomnimotive.pack.model.HitboxDef;
import com.cmhh.haloomnimotive.pack.model.LightBloomDef;
import com.cmhh.haloomnimotive.pack.model.ObbDef;
import com.cmhh.haloomnimotive.pack.model.EngineSoundSpec;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.TorqueNode;
import com.cmhh.haloomnimotive.pack.model.TurboSpec;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.PartRequirement;
import com.cmhh.haloomnimotive.pack.model.PartSoundSpec;
import com.cmhh.haloomnimotive.pack.model.ResolvedObb;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;
import com.cmhh.haloomnimotive.pack.model.SeatDef;
import com.cmhh.haloomnimotive.pack.model.StabilityNode;
import com.cmhh.haloomnimotive.pack.model.TurretTraverse;
import com.cmhh.haloomnimotive.pack.model.TurretView;
import com.cmhh.haloomnimotive.pack.model.WeaponDef;
import com.cmhh.haloomnimotive.pack.model.WeaponSoundSpec;
import com.cmhh.haloomnimotive.pack.model.WeaponTextureSpec;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.annotation.Nullable;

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
import java.util.Arrays;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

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
    // (ensureBundledPacksOnDisk) so the definitions are editable like a player pack. The pack carries
    // its OWN assets (`<pack>/assets/<ns>/`, registered as a client resource pack), so everything a
    // pack needs lives under `packs/`.
    private static final List<String> BUNDLED_PACK_NAMES = List.of("default_vehicle");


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
    // pack is ENUMERATED (dev: the resources dir; packaged: the mod jar entries), so newly added data /
    // asset files sync automatically and there is no file list to maintain. A file that differs from the
    // bundled copy is overwritten, so the disk copy tracks the shipped jar (edits belong in the source
    // under packs/, or in a separately-named player pack). If the classpath cannot be enumerated the
    // sync is refused outright with an error - see the else branch: it used to fall back to a hardcoded
    // file list, which silently synced a PARTIAL pack once that list drifted out of date.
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
                    // Overwrite when missing OR different from the bundled copy: a bundled pack's data
                    // must track the shipped jar (edits should go to the source under packs/, or to a
                    // separately-named player pack). Copy-only-if-missing silently left stale content
                    // behind after pack changes (broken data/models until the folder was deleted by hand).
                    if (Files.exists(out) && filesMatch(out, e.getValue())) {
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
                // No whitelist fallback any more (it drifted out of date and silently synced a PARTIAL
                // pack). If the classpath cannot be enumerated the pack has to be copied by hand; say so
                // loudly rather than shipping half a pack that looks fine.
                HaloOmniMotive.LOGGER.error(
                        "Cannot enumerate the bundled pack '{}' on the classpath, so it could not be synced to {}. "
                                + "Copy src/main/resources/packs/{} there manually.", packName, dest, packName);
                continue;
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
                    // `appearance cover` accepts one bone name or an array of them (see boneNames): the
                    // bones this slot shows as part of the BASE model - the cover/stub the part bolts onto
                    // (a turret ring, a wheel well, a bumper mount). Authored as an array by the m274's
                    // mini-turret slot, which covers both the launcher base and the turret shell.
                    List<String> cover = boneNames(def, "appearance cover");
                    // `appearance hide`: base-model bones this slot HIDES while a part is mounted. The
                    // inverse of `appearance cover`, and the stronger of the two - it also overrides the
                    // chassis `default appearance` (the m274 keeps its windshield glass by default and
                    // drops it once the mini turret occupies that spot). See AttachmentDef.
                    List<String> hide = boneNames(def, "appearance hide");
                    boolean visibility = def.has("visibility")
                            ? def.get("visibility").getAsBoolean()
                            : (bone != null || wheelBones != null);
                    List<String> incompatible = stringList(def, "incompatible");
                    int number = def.has("number") ? def.get("number").getAsInt() : 1;
                    boolean nonessential = def.has("nonessential") && def.get("nonessential").getAsBoolean();
                    // Slot index of this attachment tag: seats with a matching "turret index" operate
                    // a weapon of this tag's part (docs/m12datasample.md).
                    int index = def.has("index") ? def.get("index").getAsInt() : 0;
                    // Slot-level OBBs: the box used while a part of this tag is mounted (a part's own
                    // `obb` array overrides it - see resolve).
                    List<ObbDef> slotObbs = parseObbs(def, "obb");
                    attachments.put(tag, new AttachmentDef(tag, bone, wheelBones, cover, hide, visibility, incompatible, number, nonessential, index, slotObbs));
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
                // "advanced first-person":bool (was "use advanced first-person", kept as a fallback) +
                // "advanced first-person offset":{position:[x,y,z], bone:"<name>"} (first person is bound
                // to that point instead of the eye; bone = a model bone to follow, see SeatCameraAnchor),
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
                            boolean advanced = s.has("advanced first-person")
                                    ? s.get("advanced first-person").getAsBoolean()
                                    : (s.has("use advanced first-person") && s.get("use advanced first-person").getAsBoolean());
                            Vec3 cameraOffset = null;
                            boolean axialRotation = false;
                            Vec3 axialYaw = null;
                            Vec3 axialPitch = null;
                            if (s.has("advanced first-person offset") && s.get("advanced first-person offset").isJsonObject()) {
                                JsonObject off = s.getAsJsonObject("advanced first-person offset");
                                if (off.has("position") && off.get("position").isJsonArray()) {
                                    JsonArray op = off.getAsJsonArray("position");
                                    if (op.size() >= 3) {
                                        cameraOffset = new Vec3(op.get(0).getAsDouble(),
                                                op.get(1).getAsDouble(), op.get(2).getAsDouble());
                                    }
                                }
                                // Two-axis camera rig ("camera -> pitch -> yaw"), vehicle-local pivots.
                                axialRotation = off.has("axial rotation") && off.get("axial rotation").getAsBoolean();
                                axialYaw = vec3Array(off, "axial yaw");
                                axialPitch = vec3Array(off, "axial pitch");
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
                            // Weapon-slot this seat's rider operates (-1 = operates no weapon).
                            int turretIndex = s.has("turret index") ? s.get("turret index").getAsInt() : -1;
                            seats.add(new SeatDef(pos.get(0).getAsDouble(), pos.get(1).getAsDouble(),
                                    pos.get(2).getAsDouble(),
                                    s.has("is driver") && s.get("is driver").getAsBoolean(),
                                    stringList(s, "incompatible"),
                                    stringList(s, "prerequisites"),
                                    yawMin, yawMax, advanced, cameraOffset,
                                    advancedThird, thirdAnchor, thirdDistance, turretIndex,
                                    axialRotation, axialYaw, axialPitch));
                        }
                    }
                }
            }
            BaseVehicleData prev = baseVehicles.put(id,
                    new BaseVehicleData(id, model, texture, animation, icon, mass, health, reliability,
                            physics, turningRadius, tankSize, engineEfficiency, lockTrigger, lockMax, attachments, defaultAppearance, recipe, seats,
                            // Chassis-body OBBs (the vehicle hull itself, not a slot's box).
                            parseObbs(o, "obb"),
                            // The chassis's vanilla collision box ("hitbox"): width/height of the plain
                            // axis-aligned box the game blocks and steps the vehicle with (see HitboxDef).
                            parseHitbox(o),
                            // Blocks per model unit of the base geo (PART obbs anchor to bones through
                            // this; default matches the VehicleWheelEntity.MODEL_SCALE tuning).
                            o.has("model scale") ? Math.max(1.0e-6, o.get("model scale").getAsDouble())
                                    : BaseVehicleData.DEFAULT_MODEL_SCALE,
                            // Chassis one-shot audio (fall / crash / hurt / skid / brake).
                            parseChassisSound(o, id),
                            // Screen-space lamp glows (headlights / brake / reverse lights).
                            parseLightBlooms(o, id)));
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
            // Optional engine audio block (`sound`), e.g.
            //   "sound": { "file": "ns:sounds/appearance/v8", "volume": 0.7,
            //              "idle": 0.1, "low": 0.4, "medium": 0.7, "high": 0.9, "redline": 1.1 }
            // `file` is the loop folder, `volume` a master gain, and the five keys are where each loop sits
            // in the rev range as a fraction of the redline. Resolved client-side (docs/engine-sound.md).
            EngineSoundSpec sound = parseEngineSound(o, id);
            // The same `sound` key on a NON-engine part is a one-shot spec instead (a wheel's tire audio,
            // for instance), so the two are told apart by whether the block describes loop layers.
            PartSoundSpec partSound = parsePartSound(o, id);
            List<String> bones = stringList(o, "bones");
            List<String> mirrorBones = stringList(o, "mirrorBones");
            String tag = o.has("tag") ? o.get("tag").getAsString() : null;
            double mass = o.has("mass") ? o.get("mass").getAsDouble() : 0.0;
            double health = o.has("health") ? o.get("health").getAsDouble() : 0.0;
            double reliability = o.has("reliability") ? o.get("reliability").getAsDouble() : 0.0;
            double maxLateralG = o.has("maximum lateral g") ? o.get("maximum lateral g").getAsDouble() : 0.0;
            double overcomingHeights = o.has("overcoming heights") ? o.get("overcoming heights").getAsDouble() : 0.0;
            // Tyre rolling radius (metres, wheels only): the gearing's last link, so it belongs on the
            // tyre rather than the gearbox (docs/powertrain.md §2.2). 0 = not declared.
            double wheelRadius = o.has("wheel radius") ? o.get("wheel radius").getAsDouble() : 0.0;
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
            // Cranking time in ticks before this engine runs (`startup time`). 0 / absent = starts instantly,
            // which is what a part written before the field existed gets - so nothing changes for them.
            int startupTicks = o.has("startup time") ? Math.max(0, o.get("startup time").getAsInt()) : 0;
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
            List<WeaponDef> weapons = parseWeapons(o);
            TurretView view = parseTurretViewKey(o, "view");
            TurretView muzzle = parseTurretViewKey(o, "muzzle");
            // Optional gunner-HUD crosshair texture RL (drawn verbatim - a bad path shows the purple tile).
            ResourceLocation crosshair = o.has("crosshair") ? ResourceLocation.parse(o.get("crosshair").getAsString()) : null;
            // Optional FIXED-centre reticle texture (`crosshair center dot`): the dot the gunner aims along,
            // as opposed to `crosshair` which marks the predicted impact point. Per part, so a turret can
            // bring its own sight picture; absent = the mod's generic dot (see HaloOmniMotiveClient).
            // Parsed defensively (a malformed id loses only this field) like every other optional RL here.
            ResourceLocation crosshairCenterDot = null;
            if (o.has("crosshair center dot") && o.get("crosshair center dot").isJsonPrimitive()) {
                try {
                    crosshairCenterDot = ResourceLocation.parse(o.get("crosshair center dot").getAsString());
                } catch (Exception e) {
                    HaloOmniMotive.LOGGER.error("Part '{}': ignoring `crosshair center dot` - {}", id, e.getMessage());
                }
            }
            // Turret traverse (weapon parts): degrees/second + arc/elevation limits, see TurretTraverse.
            TurretTraverse traverse = parseTurretTraverse(o);
            // Modern drivetrain (docs/powertrain.md): at most one of these is present per part - an
            // engine carries `engine`, a transmission `gearbox`, a turbocharger `turbo`.
            // Part pairing rule: `requirement` (what this part needs elsewhere) and `condition`
            // (what this part offers). Optional on both sides.
            PartRequirement requirement = parseRequirement(o, id);
            String condition = o.has("condition") ? o.get("condition").getAsString() : "";
            // Part-level `incompatible`: tags this part refuses to coexist with (see PartAppearance).
            List<String> incompatibleTags = stringList(o, "incompatible");
            EngineCurve engine = parseEngine(o, id);
            Gearbox gearbox = parseGearbox(o, id);
            TurboSpec turbo = parseTurbo(o, id);
            PartAppearance app = new PartAppearance(partType, id, model, texture, animation,
                    bones, mirrorBones, tag, mass, health, reliability, sound, partSound, maxLateralG, overcomingHeights,
                    wheelRadius, phases, engine, gearbox, turbo,
                    fuel, maxFuelConsumption, startupTicks, turnRadiusMultiplier, lockTrigger, lockMax, tankSize,
                    stability, recipe, weapons, view, muzzle, crosshair, crosshairCenterDot, traverse,
                    requirement, condition, incompatibleTags, parseObbs(o, "obb"));
            attachments.computeIfAbsent(partType, k -> new LinkedHashMap<>()).put(id, app);
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Failed to parse attachment file {}: {}", source, e.getMessage());
        }
    }

    // An engine part's optional `sound` block -> EngineSoundSpec (docs/engine-sound.md). Null when absent.
    // The block is:
    //   "file"   - the loop folder inside the pack, e.g. "default_vehicle:sounds/appearance/v8"
    //   "volume" - master gain for this engine (default 1.0 = the mixer's own tuning)
    //   "idle" / "1" / "2" / ... / "redline" - OPTIONAL overrides for where each loop sits on the rev scale
    //              (0 = the idle stop, 1 = the redline). Omit them and the loops are split EVENLY across the
    //              range, which is the normal case - see EngineSoundSpec.
    // A malformed block is logged and treated as "no audio" rather than failing the whole attachment, so
    // bad audio data can never cost you the engine part itself.
    private static EngineSoundSpec parseEngineSound(JsonObject o, String id) {
        if (!o.has("sound") || !o.get("sound").isJsonObject()) {
            return null;
        }
        JsonObject s = o.getAsJsonObject("sound");
        if (!s.has("file")) {
            HaloOmniMotive.LOGGER.error("Part '{}': `sound` block has no \"file\" - engine will be silent", id);
            return null;
        }
        try {
            ResourceLocation directory = ResourceLocation.parse(s.get("file").getAsString());
            float volume = s.has("volume") ? s.get("volume").getAsFloat() : EngineSoundSpec.DEFAULT_VOLUME;
            List<Float> knots = new ArrayList<>(EngineSoundSpec.layerCount());
            for (int i = 0; i < EngineSoundSpec.layerCount(); i++) {
                // Each slot reads its own key; null means "use the even split". `low`/`medium`/`high`/`max`
                // are still accepted as aliases for slots 1..4 so engines authored against the older naming
                // keep their positions.
                Float knot = null;
                for (String key : EngineSoundSpec.layerFileNames(i)) {
                    if (s.has(key)) {
                        knot = s.get(key).getAsFloat();
                        break;
                    }
                    if (key.equals(EngineSoundSpec.primaryLayerName(i))) {
                        break; // only the slot's own name and its legacy alias are consulted
                    }
                }
                knots.add(knot);
            }
            return EngineSoundSpec.authored(directory, volume, knots);
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Part '{}': ignoring `sound` block - {}", id, e.getMessage());
            return null;
        }
    }

    // A chassis's optional `sound` block -> ChassisSoundSpec (docs/engine-sound.md). Never null: a chassis
    // without audio gets ChassisSoundSpec.EMPTY so the callers never null-check.
    //
    //   "fall" / "crash" / "hurt" - a FOLDER each (one .ogg is picked at random from it)
    //
    // `hurt` ALSO accepts the older weighted form, a list of { "persent": <weight>, "file": <folder> }, so
    // packs authored against it keep working. It is no longer the recommended shape: all three events are
    // now one-shot-per-occurrence with a flat random pick, which a plain folder already gives. A weighted
    // entry can still express "mostly this folder, occasionally that one" for `hurt` alone.
    //
    // Tire noise is NOT here (it lives on the wheel part, see parsePartSound).
    //
    // Every entry is optional, and a malformed one is skipped rather than failing the whole chassis: audio
    // must never be able to break a vehicle definition.
    private static ChassisSoundSpec parseChassisSound(JsonObject o, String id) {
        if (!o.has("sound") || !o.get("sound").isJsonObject()) {
            return ChassisSoundSpec.EMPTY;
        }
        JsonObject s = o.getAsJsonObject("sound");
        try {
            ResourceLocation fall = folder(s, "fall", id);
            ResourceLocation crash = folder(s, "crash", id);
            List<ChassisSoundSpec.WeightedSound> hurt = new ArrayList<>();
            if (s.has("hurt") && s.get("hurt").isJsonArray()) {
                for (JsonElement el : s.getAsJsonArray("hurt")) {
                    if (!el.isJsonObject()) {
                        continue;
                    }
                    JsonObject h = el.getAsJsonObject();
                    if (!h.has("file")) {
                        continue;
                    }
                    // "persent" is the pack's spelling; treat it as a relative weight (default 1 = always).
                    double weight = h.has("persent") ? h.get("persent").getAsDouble() : 1.0;
                    hurt.add(new ChassisSoundSpec.WeightedSound(weight,
                            ResourceLocation.parse(h.get("file").getAsString())));
                }
            } else {
                // Plain string (or absent): one folder, every file in it equally likely.
                ResourceLocation plain = folder(s, "hurt", id);
                if (plain != null) {
                    hurt.add(new ChassisSoundSpec.WeightedSound(1.0, plain));
                }
            }
            return new ChassisSoundSpec(fall, crash, List.copyOf(hurt));
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Base '{}': ignoring `sound` block - {}", id, e.getMessage());
            return ChassisSoundSpec.EMPTY;
        }
    }

    // A chassis's optional `light_bloom` array -> LightBloomDef list. Each entry is one lamp group:
    //   {"bone": ["light1", ...] or "light1", "size": 1,
    //    "texture": "ns:textures/bloom/white_bloom.png",
    //    "yaw angle range": 30, "pitch angle range": 30,
    //    "line direction": 0, "line pitch": 0, "distance": 64,
    //    "condition": {"driving": true, "breaking": true, "reversing": true, ...}}
    //
    // `angle`-era data is not accepted: the fields above are the current contract (yaw/pitch half-ranges
    // plus the lamp's own line direction). A malformed entry is skipped without failing the chassis,
    // because a visual extra must never be able to make a vehicle unloadable.
    private static List<LightBloomDef> parseLightBlooms(JsonObject o, String id) {
        // Accept a root-level empty key as a fallback: it was briefly used while these fields were being
        // reworked. A stale config/ pack copy then still lights up instead of silently doing nothing.
        JsonArray blooms = null;
        if (o.has("light_bloom") && o.get("light_bloom").isJsonArray()) {
            blooms = o.getAsJsonArray("light_bloom");
        } else if (o.has("") && o.get("").isJsonArray()) {
            blooms = o.getAsJsonArray("");
        }
        if (blooms == null) {
            return List.of();
        }
        List<LightBloomDef> out = new ArrayList<>();
        for (JsonElement el : blooms) {
            try {
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject b = el.getAsJsonObject();
                List<String> bones = boneNames(b, "bone");
                if (bones.isEmpty() || !b.has("texture")) {
                    HaloOmniMotive.LOGGER.warn("Base '{}': light_bloom entry without bone/texture skipped", id);
                    continue;
                }
                ResourceLocation texture = ResourceLocation.parse(b.get("texture").getAsString());
                double size = b.has("size") ? b.get("size").getAsDouble() : 1.0;
                double yawRange = b.has("yaw angle range") ? b.get("yaw angle range").getAsDouble() : 30.0;
                double pitchRange = b.has("pitch angle range") ? b.get("pitch angle range").getAsDouble() : 30.0;
                double lineDirection = b.has("line direction") ? b.get("line direction").getAsDouble() : 0.0;
                double linePitch = b.has("line pitch") ? b.get("line pitch").getAsDouble() : 0.0;
                double distance = b.has("distance") ? b.get("distance").getAsDouble() : 64.0;
                if (!(size > 0.0) || !(distance > 0.0)) {
                    HaloOmniMotive.LOGGER.warn("Base '{}': light_bloom entry with non-positive size/distance skipped", id);
                    continue;
                }
                LightBloomDef.Condition condition = null;
                if (b.has("condition") && b.get("condition").isJsonObject()) {
                    JsonObject c = b.getAsJsonObject("condition");
                    condition = new LightBloomDef.Condition(
                            bool(c, "driving"),
                            // `breaking` is the spelling in the shipped m12 data; `braking` is the correct one.
                            bool(c, "braking") || bool(c, "breaking"),
                            bool(c, "reversing"),
                            bool(c, "turning left"),
                            bool(c, "turning right"));
                }
                out.add(new LightBloomDef(List.copyOf(bones), size, texture,
                        Math.max(0.001, yawRange), Math.max(0.001, pitchRange),
                        lineDirection, linePitch, distance, condition));
            } catch (Exception e) {
                HaloOmniMotive.LOGGER.warn("Base '{}': skipping malformed light_bloom entry - {}", id, e.getMessage());
            }
        }
        return List.copyOf(out);
    }

    private static boolean bool(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsBoolean();
    }

    // One optional folder-valued key of the chassis `sound` block.
    @Nullable
    private static ResourceLocation folder(JsonObject sound, String key, String id) {
        if (!sound.has(key)) {
            return null;
        }
        try {
            return ResourceLocation.parse(sound.get(key).getAsString());
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Base '{}': bad `sound.{}` - {}", id, key, e.getMessage());
            return null;
        }
    }

    // A non-engine part's `sound` block -> PartSoundSpec (docs/engine-sound.md). Returns null when the block
    // is absent OR when it is really an ENGINE block (i.e. it declares rev-range loop knots), so the two uses
    // of the same `sound` key never collide.
    //
    //   "file"   - the folder this part's one-shots draw from (a wheel's tire noise, say)
    //   "volume" - gain for those one-shots (default 1.0)
    private static PartSoundSpec parsePartSound(JsonObject o, String id) {
        if (!o.has("sound") || !o.get("sound").isJsonObject()) {
            return null;
        }
        JsonObject s = o.getAsJsonObject("sound");
        // An engine block carries the loop-layer knots; it belongs to EngineSoundSpec, not here.
        for (int i = 0; i < EngineSoundSpec.layerCount(); i++) {
            if (s.has(EngineSoundSpec.knotKey(i))) {
                return null;
            }
        }
        try {
            ResourceLocation file = s.has("file") ? ResourceLocation.parse(s.get("file").getAsString()) : null;
            if (file == null) {
                return null;
            }
            float volume = s.has("volume") ? s.get("volume").getAsFloat() : PartSoundSpec.DEFAULT_VOLUME;
            return new PartSoundSpec(file,
                    volume > 0.0F && Float.isFinite(volume) ? volume : PartSoundSpec.DEFAULT_VOLUME);
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Part '{}': ignoring `sound` block - {}", id, e.getMessage());
            return null;
        }
    }

    // A weapon part's `weapon` array -> WeaponDefs. Each entry carries the ammo id, rate and ballistic
    // spec (see WeaponDef); fields are optional and default sensibly. An ammo id without a namespace is
    // resolved under this mod's namespace (e.g. "large_caliber_bullet" -> haloomnimotive:...).
    private static List<WeaponDef> parseWeapons(JsonObject o) {
        List<WeaponDef> out = new ArrayList<>();
        if (!o.has("weapon") || !o.get("weapon").isJsonArray()) {
            return out;
        }
        for (JsonElement el : o.getAsJsonArray("weapon")) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject w = el.getAsJsonObject();
            String ammo = w.has("ammo") ? normalizeAmmoId(w.get("ammo").getAsString()) : "";
            int rpm = w.has("rpm") ? Math.max(0, w.get("rpm").getAsInt()) : 0;
            int heatPerShot = w.has("heat per shot") ? Math.max(0, w.get("heat per shot").getAsInt()) : 1;
            int heat = w.has("heat") ? Math.max(0, w.get("heat").getAsInt()) : 0;
            int cooldownTicks = w.has("cooldown") ? Math.max(0, w.get("cooldown").getAsInt()) : 0;
            double damage = w.has("damage") ? w.get("damage").getAsDouble() : 0.0;
            double initialSpeed = w.has("initial speed") ? w.get("initial speed").getAsDouble() : 0.0;
            double spread = w.has("spread") ? w.get("spread").getAsDouble() : 0.0;
            double range = w.has("range") ? w.get("range").getAsDouble() : 0.0;
            double decayStart = w.has("decay start") ? w.get("decay start").getAsDouble() : 0.0;
            int lifeTicks = w.has("life") ? Math.max(1, (int) Math.round(w.get("life").getAsDouble() * 20.0)) : 200;
            String magazineType = w.has("magazine type") ? w.get("magazine type").getAsString() : "";
            // Magazine feed: `magazine size` is what actually turns the gun into a magazine feeder;
            // `magazine type` stays a descriptive label. `reload time` is in TICKS (unlike `life`).
            int magazineSize = w.has("magazine size") ? Math.max(0, w.get("magazine size").getAsInt()) : 0;
            int reloadTimeTicks = w.has("reload time") ? Math.max(0, w.get("reload time").getAsInt()) : 0;
            int reloadAmount = w.has("reload amount") ? Math.max(1, w.get("reload amount").getAsInt()) : 1;
            String fireMode = w.has("fire mode") ? w.get("fire mode").getAsString() : "";
            // Burst length for `fire mode: "rapid"` - how many rounds one trigger press fires. Clamped to
            // at least 1 so a missing, zero or negative value degrades to a single round (the historical
            // non-automatic behaviour) rather than a burst that never terminates. Ignored by other modes.
            int rapidNumber = w.has("rapid number") ? Math.max(1, w.get("rapid number").getAsInt()) : 1;
            ExplosionDef explosion = parseExplosion(w);
            WeaponSoundSpec weaponSound = parseWeaponSound(w);
            WeaponTextureSpec weaponTexture = parseWeaponTexture(w);
            // `smoke trail`: the round leaves smoke behind it while in flight (drawn client-side).
            boolean smokeTrail = w.has("smoke trail") && w.get("smoke trail").getAsBoolean();
            out.add(new WeaponDef(ammo, rpm, heatPerShot, heat, cooldownTicks, damage, initialSpeed,
                    spread, range, decayStart, lifeTicks, magazineType, magazineSize, reloadTimeTicks,
                    reloadAmount, fireMode, rapidNumber, explosion, weaponSound, weaponTexture, smokeTrail));
        }
        return out;
    }

    // A weapon's `texture` block -> WeaponTextureSpec (see WeaponTextureSpec for the shape). Every part is
    // optional: a missing block (or a malformed one) yields EMPTY, which is the built-in round texture and no
    // muzzle glow - the behaviour before the block existed, so old packs are unaffected.
    //
    //   "texture": { "entity_texture": "...", "texture_size": 1,
    //                "flash_texture": "...", "flash_size": 0.5 }
    //
    // Parsed defensively per field, like the other optional resource locations in this file: a bad id loses
    // only that field instead of failing the whole weapon.
    private static WeaponTextureSpec parseWeaponTexture(JsonObject w) {
        if (!w.has("texture") || !w.get("texture").isJsonObject()) {
            return WeaponTextureSpec.EMPTY;
        }
        JsonObject t = w.getAsJsonObject("texture");
        ResourceLocation entity = parseOptionalRl(t, "entity_texture");
        ResourceLocation flash = parseOptionalRl(t, "flash_texture");
        float size = t.has("texture_size") ? (float) t.get("texture_size").getAsDouble()
                : WeaponTextureSpec.DEFAULT_TEXTURE_SIZE;
        float flashSize = t.has("flash_size") ? (float) t.get("flash_size").getAsDouble()
                : WeaponTextureSpec.DEFAULT_FLASH_SIZE;
        // A non-positive size would make the quad invisible; fall back rather than silently showing nothing.
        if (!(size > 0.0f)) {
            size = WeaponTextureSpec.DEFAULT_TEXTURE_SIZE;
        }
        if (!(flashSize > 0.0f)) {
            flashSize = WeaponTextureSpec.DEFAULT_FLASH_SIZE;
        }
        return new WeaponTextureSpec(entity, size, flash, flashSize);
    }

    // An optional resource-location field: null when absent, non-primitive or unparsable (logged, not fatal).
    private static ResourceLocation parseOptionalRl(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonPrimitive()) {
            return null;
        }
        String raw = o.get(key).getAsString();
        if (raw.isEmpty()) {
            return null;
        }
        try {
            return ResourceLocation.parse(raw);
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Weapon `texture`: ignoring `{}` = '{}' - {}", key, raw, e.getMessage());
            return null;
        }
    }

    // A chassis's `hitbox` array -> HitboxDef (the vanilla collision box, see HitboxDef):
    //
    //   "hitbox": [ { "height": 2.5, "size": 2.5 } ]
    //
    // `size` is the square footprint's side (x AND z, as vanilla mob boxes are square) and `height` the
    // box's height, the bottom sitting at the entity's own Y. The FIRST valid entry wins: an entity has
    // exactly one collision box, so extra entries cannot all apply - they are reported rather than
    // silently half-applied. Absent / empty / wholly malformed input falls back to HitboxDef.DEFAULT,
    // which is the box the entity was hardcoded to before this field existed, so existing packs (and the
    // m274, should it author nothing) keep their old collision behaviour.
    private static HitboxDef parseHitbox(JsonObject o) {
        if (!o.has("hitbox") || !o.get("hitbox").isJsonArray()) {
            return HitboxDef.DEFAULT;
        }
        JsonArray arr = o.getAsJsonArray("hitbox");
        String id = o.has("id") ? o.get("id").getAsString() : "?";
        HitboxDef found = null;
        int ignored = 0;
        for (JsonElement el : arr) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject b = el.getAsJsonObject();
            if (!b.has("size") || !b.has("height")) {
                HaloOmniMotive.LOGGER.warn("Chassis '{}': ignoring malformed hitbox entry (needs size + height)", id);
                continue;
            }
            float size = b.get("size").getAsFloat();
            float height = b.get("height").getAsFloat();
            if (!Float.isFinite(size) || !Float.isFinite(height)
                    || size < HitboxDef.MIN_SIZE || height < HitboxDef.MIN_SIZE) {
                HaloOmniMotive.LOGGER.warn("Chassis '{}': ignoring hitbox entry with non-positive size/height", id);
                continue;
            }
            // Clamped, not rejected: a pack asking for an absurd box still gets a usable vehicle, and
            // 4.0 is where vanilla stops resolving an entity that grew into terrain (see HitboxDef).
            if (size > HitboxDef.MAX_SIZE || height > HitboxDef.MAX_SIZE) {
                HaloOmniMotive.LOGGER.warn("Chassis '{}': clamping hitbox {}x{} to the {} block limit",
                        id, size, height, HitboxDef.MAX_SIZE);
                size = Math.min(size, HitboxDef.MAX_SIZE);
                height = Math.min(height, HitboxDef.MAX_SIZE);
            }
            if (found == null) {
                found = new HitboxDef(size, height);
            } else {
                ignored++;
            }
        }
        if (ignored > 0) {
            HaloOmniMotive.LOGGER.warn(
                    "Chassis '{}': {} extra hitbox entries ignored - a vehicle has ONE vanilla collision box",
                    id, ignored);
        }
        return found == null ? HitboxDef.DEFAULT : found;
    }

    // One `weapon` entry's optional `sound` block -> WeaponSoundSpec. Never null: a weapon without audio gets
    // WeaponSoundSpec.EMPTY so the callers never null-check.
    //
    //   "sound": { "fire": "<folder or file>", "hit": "<folder>", "super_hit": "<folder>",
    //              "kill": "<folder>", "volume": 1 }
    //
    // Every key is a FOLDER (one .ogg is picked at random per event); `fire` may also name a single FILE. Each
    // key is optional and independent - a weapon can author only a shot, only an impact, or any mix - so a
    // missing key is simply null, not an error. A malformed block is skipped rather than failing the weapon:
    // audio must never be able to break a gun definition.
    private static WeaponSoundSpec parseWeaponSound(JsonObject w) {
        if (!w.has("sound") || !w.get("sound").isJsonObject()) {
            return WeaponSoundSpec.EMPTY;
        }
        JsonObject s = w.getAsJsonObject("sound");
        try {
            float volume = s.has("volume") ? s.get("volume").getAsFloat() : WeaponSoundSpec.DEFAULT_VOLUME;
            if (volume <= 0.0F || !Float.isFinite(volume)) {
                volume = WeaponSoundSpec.DEFAULT_VOLUME;
            }
            return new WeaponSoundSpec(
                    soundFolder(s, "fire"),
                    soundFolder(s, "hit"),
                    soundFolder(s, "super_hit"),
                    soundFolder(s, "kill"),
                    volume);
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Weapon '{}': ignoring `sound` block - {}",
                    w.has("ammo") ? w.get("ammo").getAsString() : "?", e.getMessage());
            return WeaponSoundSpec.EMPTY;
        }
    }

    // One sound key of a `sound` block -> the pack identifier it names, or null when the key is absent.
    // Parsed per key rather than as a whole block so that ONE bad identifier loses only its own event instead
    // of silently silencing the gun's shot as well.
    @Nullable
    private static ResourceLocation soundFolder(JsonObject s, String key) {
        if (!s.has(key) || !s.get(key).isJsonPrimitive()) {
            return null;
        }
        try {
            return ResourceLocation.parse(s.get(key).getAsString());
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Weapon sound '{}': ignoring - {}", key, e.getMessage());
            return null;
        }
    }

    // A part's optional `requirement` object -> PartRequirement: {"attachment tag": <tag>,
    // "attachment condition": <string>}. Absent or malformed means the part requires nothing.
    private static PartRequirement parseRequirement(JsonObject o, String id) {
        if (!o.has("requirement") || !o.get("requirement").isJsonObject()) {
            return null;
        }
        JsonObject r = o.getAsJsonObject("requirement");
        String tag = r.has("attachment tag") ? r.get("attachment tag").getAsString() : "";
        String condition = r.has("attachment condition") ? r.get("attachment condition").getAsString() : "";
        if (tag.isEmpty() || condition.isEmpty()) {
            HaloOmniMotive.LOGGER.error("Part '{}': `requirement` needs both \"attachment tag\" and \"attachment condition\" - ignored", id);
            return null;
        }
        return new PartRequirement(tag, condition);
    }

    // An engine part's `engine` block -> EngineCurve (docs/powertrain.md §1). Null when absent, and null
    // (with an error logged) when malformed, so bad data falls back to the legacy acceleration-phase
    // path instead of driving the physics with nonsense numbers.
    private static EngineCurve parseEngine(JsonObject o, String id) {
        if (!o.has("engine") || !o.get("engine").isJsonObject()) {
            return null;
        }
        JsonObject e = o.getAsJsonObject("engine");
        double idle = e.has("idle rpm") ? e.get("idle rpm").getAsDouble() : 800.0;
        double redline = e.has("redline") ? e.get("redline").getAsDouble() : 0.0;
        List<TorqueNode> nodes = new ArrayList<>();
        if (e.has("torque") && e.get("torque").isJsonArray()) {
            for (JsonElement el : e.getAsJsonArray("torque")) {
                JsonObject n = el.getAsJsonObject();
                nodes.add(new TorqueNode(n.get("rpm").getAsDouble(), n.get("torque").getAsDouble()));
            }
        }
        EngineCurve curve = new EngineCurve(idle, redline, nodes);
        String err = curve.validate();
        if (err != null) {
            HaloOmniMotive.LOGGER.error("Part '{}': ignoring `engine` block - {}", id, err);
            return null;
        }
        return curve;
    }

    // A transmission part's `gearbox` block -> Gearbox (docs/powertrain.md §2). No `shift up` (derived
    // from the engine's power peak) and no `wheel radius` (a tyre property) live here any more.
    private static Gearbox parseGearbox(JsonObject o, String id) {
        if (!o.has("gearbox") || !o.get("gearbox").isJsonObject()) {
            return null;
        }
        JsonObject g = o.getAsJsonObject("gearbox");
        List<Double> gears = new ArrayList<>();
        if (g.has("gears") && g.get("gears").isJsonArray()) {
            for (JsonElement el : g.getAsJsonArray("gears")) {
                gears.add(el.getAsDouble());
            }
        }
        Gearbox box = new Gearbox(gears,
                g.has("final drive") ? g.get("final drive").getAsDouble() : 0.0,
                g.has("reverse ratio") ? g.get("reverse ratio").getAsDouble() : -4.8,
                g.has("shift time") ? Math.max(0, g.get("shift time").getAsInt()) : 4);
        String err = box.validate();
        if (err != null) {
            HaloOmniMotive.LOGGER.error("Part '{}': ignoring `gearbox` block - {}", id, err);
            return null;
        }
        return box;
    }

    // A turbocharger part's `turbo` block -> TurboSpec (docs/powertrain.md §3). The spool points are
    // fractions of the engine's redline (not absolute rpm), so one turbo suits any engine.
    private static TurboSpec parseTurbo(JsonObject o, String id) {
        if (!o.has("turbo") || !o.get("turbo").isJsonObject()) {
            return null;
        }
        JsonObject t = o.getAsJsonObject("turbo");
        TurboSpec spec = new TurboSpec(
                t.has("boost") ? t.get("boost").getAsDouble() : 0.0,
                t.has("spin up ratio") ? t.get("spin up ratio").getAsDouble() : 0.0,
                t.has("full boost ratio") ? t.get("full boost ratio").getAsDouble() : 1.0,
                t.has("lag") ? t.get("lag").getAsDouble() : 0.4);
        String err = spec.validate();
        if (err != null) {
            HaloOmniMotive.LOGGER.error("Part '{}': ignoring `turbo` block - {}", id, err);
            return null;
        }
        return spec;
    }

    // A weapon entry's optional `explosion` object -> ExplosionDef: the round detonates on impact with
    // this radius / flat damage / knockback, destroying terrain only when `destroy blocks` is set.
    // Absent or malformed means NONE (plain kinetic impact).
    private static ExplosionDef parseExplosion(JsonObject w) {
        if (!w.has("explosion") || !w.get("explosion").isJsonObject()) {
            return ExplosionDef.NONE;
        }
        JsonObject e = w.getAsJsonObject("explosion");
        float radius = e.has("radius") ? Math.max(0.0f, e.get("radius").getAsFloat()) : 0.0f;
        float damage = e.has("damage") ? Math.max(0.0f, e.get("damage").getAsFloat()) : 0.0f;
        float knockback = e.has("knockback") ? Math.max(0.0f, e.get("knockback").getAsFloat()) : 0.0f;
        boolean destroyBlocks = e.has("destroy blocks") && e.get("destroy blocks").getAsBoolean();
        return new ExplosionDef(radius, damage, knockback, destroyBlocks);
    }

    // A weapon part's turret traverse spec (optional): `yawspeed` / `pitchspeed` in degrees per second,
    // `yawlimits` / `pitchlimits` as [min, max] arrays. Returns null when none of the keys is present, so
    // parts that don't declare speeds keep snapping to the gunner's aim (see TurretTraverse).
    private static TurretTraverse parseTurretTraverse(JsonObject o) {
        if (!o.has("yawspeed") && !o.has("pitchspeed") && !o.has("yawlimits") && !o.has("pitchlimits")) {
            return null;
        }
        double yawSpeed = o.has("yawspeed") ? Math.max(0.0, o.get("yawspeed").getAsDouble()) : 0.0;
        double pitchSpeed = o.has("pitchspeed") ? Math.max(0.0, o.get("pitchspeed").getAsDouble()) : 0.0;
        double[] yaw = limitPair(o, "yawlimits", -180.0, 180.0);
        double[] elev = limitPair(o, "pitchlimits", -90.0, 90.0);
        return new TurretTraverse(yawSpeed, pitchSpeed, yaw[0], yaw[1], elev[0], elev[1]);
    }

    // A [min, max] limits array; missing/malformed falls back to the given defaults, and a reversed pair is
    // sorted so pack authors can write either order.
    private static double[] limitPair(JsonObject o, String key, double defMin, double defMax) {
        if (!o.has(key) || !o.get(key).isJsonArray() || o.getAsJsonArray(key).size() < 2) {
            return new double[]{defMin, defMax};
        }
        JsonArray arr = o.getAsJsonArray(key);
        double lo = arr.get(0).getAsDouble();
        double hi = arr.get(1).getAsDouble();
        return lo <= hi ? new double[]{lo, hi} : new double[]{hi, lo};
    }

    // A weapon part's `view` / `muzzle` object (optional): a turret-local rig (camera or muzzle point,
    // coordinates relative to the turret's own origin, see TurretView). Null when absent.
    private static TurretView parseTurretViewKey(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonObject()) {
            return null;
        }
        JsonObject view = o.getAsJsonObject(key);
        // A `view` rig wraps its camera data under "first-person offset" / "third-person offset"; a
        // `muzzle` rig (e.g. the turret m41hmg) puts "position" and the axial pivots directly at its top
        // level. Accept both shapes: read from the first-person wrapper when present, else from the block
        // itself, so `muzzle` actually resolves to a cameraOffset instead of staying null.
        JsonObject fp = view.has("first-person offset") && view.get("first-person offset").isJsonObject()
                ? view.getAsJsonObject("first-person offset") : null;
        JsonObject tp = view.has("third-person offset") && view.get("third-person offset").isJsonObject()
                ? view.getAsJsonObject("third-person offset") : null;
        JsonObject rig = fp != null ? fp : view;
        Vec3 cameraOffset = vec3Array(rig, "position");
        boolean canZoom = fp != null && fp.has("canzoom") && fp.get("canzoom").getAsBoolean();
        double zoomDistance = fp != null && fp.has("zoom distance") ? fp.get("zoom distance").getAsDouble() : 4.0;
        boolean axialRotation = rig.has("axial rotation") && rig.get("axial rotation").getAsBoolean();
        Vec3 axialYaw = vec3Array(rig, "axial yaw");
        Vec3 axialPitch = vec3Array(rig, "axial pitch");
        Vec3 thirdAnchor = tp == null ? null : vec3Array(tp, "anchor");
        double thirdDistance = tp != null && tp.has("distance") ? tp.get("distance").getAsDouble() : 4.0;
        return new TurretView(cameraOffset, canZoom, zoomDistance, axialRotation,
                axialYaw, axialPitch, thirdAnchor, thirdDistance);
    }

    // Resolve a bare ammo id under the mod namespace (kept local: the bundle's ammo ids are mod items).
    private static String normalizeAmmoId(String ammo) {
        return ammo.contains(":") ? ammo : HaloOmniMotive.MODID + ":" + ammo;
    }

    // A [x,y,z] array field as a Vec3 (null when absent/short).
    private static Vec3 vec3Array(JsonObject o, String key) {
        if (o.has(key) && o.get(key).isJsonArray()) {
            JsonArray a = o.getAsJsonArray(key);
            if (a.size() >= 3) {
                return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
            }
        }
        return null;
    }

    // An `obb` array: [{"position":[x,y,z], "size":[x,y,z], "bone":"turret"}, ...] - the box CENTRE in
    // vehicle-local blocks (same frame as the chassis passenger offsets: +x right, +y up, +z front)
    // plus the FULL size on each local axis (see ObbDef). The optional `bone` names the JOINT the box
    // follows - a part-model joint ("turret" / "barrel"), NOT a binding bone (see ObbDef for the name
    // clash with the chassis catalog's `bone`). Malformed entries are skipped with a warning; empty
    // input yields an empty list (no OBBs authored = the vanilla box only).
    private static List<ObbDef> parseObbs(JsonObject o, String key) {
        List<ObbDef> out = new ArrayList<>();
        if (!o.has(key) || !o.get(key).isJsonArray()) {
            return out;
        }
        for (JsonElement el : o.getAsJsonArray(key)) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject b = el.getAsJsonObject();
            Vec3 center = vec3Array(b, "position");
            Vec3 size = vec3Array(b, "size");
            if (center == null || size == null) {
                HaloOmniMotive.LOGGER.warn("Ignoring malformed obb entry (needs position:[x,y,z] + size:[x,y,z]) in {}", o.has("id") ? o.get("id").getAsString() : "?");
                continue;
            }
            if (size.x <= 0 || size.y <= 0 || size.z <= 0) {
                HaloOmniMotive.LOGGER.warn("Ignoring obb entry with non-positive size in {}", o.has("id") ? o.get("id").getAsString() : "?");
                continue;
            }
            String joint = null;
            if (b.has("bone") && b.get("bone").isJsonPrimitive()) {
                String s = b.get("bone").getAsString().trim();
                if (!s.isEmpty()) {
                    joint = s;
                }
            }
            out.add(new ObbDef(center, size, joint));
        }
        return out;
    }

    // --- OBB bone anchoring ------------------------------------------------------------------------
    // PART obbs are authored relative to the part's BINDING BONE (the same anchor the render layer
    // uses: a turret box orbits the turret pivot, one wheel entry lands on every wheel bone). The
    // anchors come from the base geo model's bone pivots (parent chain accumulated), converted into
    // vehicle-local blocks: the render pose mirrors the model frame in x/z (180-yaw) and units scale
    // by the chassis "model scale". The chassis slot's `obb` and the chassis-body `obb` stay
    // vehicle-local and are never anchored.
    private static final Map<String, Map<String, double[]>> BONE_PIVOT_CACHE = new HashMap<>();

    private static List<Vec3> boneAnchors(PartAppearance part, AttachmentDef def, BaseVehicleData base) {
        // Binding bones, mirroring buildBinding's precedence: the slot's wheel map (wheels) or bone,
        // else the part's own `bones` list.
        List<String> names = new ArrayList<>();
        if (def != null && def.wheelBones() != null) {
            for (String name : def.wheelBones().values()) {
                if (!name.isEmpty()) {
                    names.add(name);
                }
            }
        } else if (def != null && def.bone() != null && !def.bone().isEmpty()) {
            names.add(def.bone());
        } else {
            names.addAll(part.bones());
        }
        if (names.isEmpty()) {
            return List.of(Vec3.ZERO); // unbound part: obb offsets are vehicle-local already
        }
        Map<String, double[]> pivots = baseModelBonePivots(base);
        List<Vec3> anchors = new ArrayList<>(names.size());
        for (String name : names) {
            double[] p = pivots.get(name);
            // Model pivot -> vehicle-local blocks: mirror x/z like the renderer's 180-yaw pose.
            anchors.add(p == null ? Vec3.ZERO
                    : new Vec3(-p[0] * base.modelScale(), p[1] * base.modelScale(), -p[2] * base.modelScale()));
        }
        return anchors;
    }

    private static Map<String, double[]> baseModelBonePivots(BaseVehicleData base) {
        return BONE_PIVOT_CACHE.computeIfAbsent(base.model().toString(), key -> parseBonePivots(base.model()));
    }

    // Parse a geo model into bone name -> ACCUMULATED pivot (the bone's pivot plus every ancestor's,
    // in model units). A missing/unreadable model yields an empty map: part obbs then anchor at the
    // vehicle origin (the failure is logged once per model by the cache loader).
    private static Map<String, double[]> parseBonePivots(ResourceLocation model) {
        byte[] bytes = readPackAsset(model);
        if (bytes == null) {
            HaloOmniMotive.LOGGER.warn("Cannot read base model {} - part obbs anchor at the vehicle origin", model);
            return Map.of();
        }
        try {
            JsonObject g = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray bones = g.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
            Map<String, double[]> own = new HashMap<>();
            Map<String, String> parents = new HashMap<>();
            for (JsonElement el : bones) {
                JsonObject b = el.getAsJsonObject();
                String name = b.get("name").getAsString();
                double[] pivot = new double[]{0.0, 0.0, 0.0};
                if (b.has("pivot") && b.get("pivot").isJsonArray() && b.getAsJsonArray("pivot").size() >= 3) {
                    JsonArray p = b.getAsJsonArray("pivot");
                    pivot = new double[]{p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble()};
                }
                own.put(name, pivot);
                if (b.has("parent")) {
                    parents.put(name, b.get("parent").getAsString());
                }
            }
            Map<String, double[]> accumulated = new HashMap<>();
            for (String name : own.keySet()) {
                accumulated.put(name, accumulatePivot(name, own, parents, new HashMap<>(), new HashSet<>()));
            }
            return accumulated;
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Failed to parse bone pivots from base model {}: {}", model, e.getMessage());
            return Map.of();
        }
    }

    // Sum a bone's pivot with its ancestors'. `memo` caches results, `visiting` breaks parent cycles;
    // a name that is referenced but not defined counts as the origin.
    private static double[] accumulatePivot(String name, Map<String, double[]> own, Map<String, String> parents,
                                            Map<String, double[]> memo, Set<String> visiting) {
        double[] memoized = memo.get(name);
        if (memoized != null) {
            return memoized;
        }
        double[] p = own.get(name);
        if (p == null) {
            return new double[]{0.0, 0.0, 0.0};
        }
        String parent = parents.get(name);
        if (parent == null || !visiting.add(name)) {
            memo.put(name, p);
            return p;
        }
        double[] pp = accumulatePivot(parent, own, parents, memo, visiting);
        visiting.remove(name);
        double[] out = new double[]{p[0] + pp[0], p[1] + pp[1], p[2] + pp[2]};
        memo.put(name, out);
        return out;
    }

    // --- OBB joints ---------------------------------------------------------------------------------
    // A part obb may name a JOINT via its `bone` key (ObbDef.joint): "turret" takes the turret's
    // horizontal (yaw) rotation, "barrel" takes the barrel's vertical (pitch) rotation and then the
    // turret's yaw (chassis -> turret -> barrel). The turret's pivot IS the part's binding-bone anchor
    // (the render layer aligns the part root pivot onto it), but the BARREL's pivot lives inside the
    // PART geo.
    //
    // GeckoLib pivots are ABSOLUTE model-space coordinates and a bone rotates as T(P_own)*R*T(-P_own),
    // with the parent's transform outside; VehiclePartLayer aligns the part root onto the base bone
    // pivot with translate((baseBonePivot - partRootPivot)/16). So a point rigidly attached to the
    // barrel maps to P_base + Ry(yaw)*(P_barrel + Rx(pitch)*(q - P_barrel) - P_root): the barrel
    // pivot's offset from the part root is the plain difference of the two OWN pivots. It is NOT the
    // ancestor-accumulated sum boneAnchors uses, which would add the root pivot a second time.
    private static final Map<String, double[]> PART_BARREL_OFFSET_CACHE = new HashMap<>();
    private static final Set<String> OBB_JOINT_WARNED = new HashSet<>();

    // Model-unit offset from the part root bone's own pivot to the pitch ("barrel") bone's own pivot,
    // or null when it cannot be determined. The pitch bone is the root's first DIRECT child whose name
    // starts with "barrel" - the same rule as the client's TurretPartAnimation.findPitchBone, needed
    // because the parts name it barrel / barrel5 while barrel2 / barrel4 / flare / laser are
    // descendants that must not match.
    @Nullable
    private static double[] partBarrelOffset(ResourceLocation partModel) {
        String key = partModel.toString();
        if (PART_BARREL_OFFSET_CACHE.containsKey(key)) {
            return PART_BARREL_OFFSET_CACHE.get(key); // includes the cached "known missing" null
        }
        double[] result = null;
        byte[] bytes = readPackAsset(partModel);
        if (bytes == null) {
            warnObbJointOnce("barrel-model/" + key, "Cannot read part model " + key
                    + " - a 'bone':'barrel' obb falls back to the turret (yaw only)");
        } else {
            try {
                JsonObject g = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                JsonArray bones = g.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
                Map<String, double[]> own = new LinkedHashMap<>(); // file order matters for the root/child pick
                Map<String, String> parents = new HashMap<>();
                String root = null;
                for (JsonElement el : bones) {
                    JsonObject b = el.getAsJsonObject();
                    String name = b.get("name").getAsString();
                    double[] pivot = new double[]{0.0, 0.0, 0.0};
                    if (b.has("pivot") && b.get("pivot").isJsonArray() && b.getAsJsonArray("pivot").size() >= 3) {
                        JsonArray p = b.getAsJsonArray("pivot");
                        pivot = new double[]{p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble()};
                    }
                    own.put(name, pivot);
                    if (b.has("parent")) {
                        parents.put(name, b.get("parent").getAsString());
                    } else if (root == null) {
                        root = name; // first parentless bone == GeckoLib's topLevelBones().get(0)
                    }
                }
                String pitchBone = null;
                if (root != null) {
                    for (String name : own.keySet()) { // file order
                        if (name.startsWith("barrel") && root.equals(parents.get(name))) {
                            pitchBone = name;
                            break;
                        }
                    }
                }
                if (root == null) {
                    warnObbJointOnce("barrel-root/" + key, "Part model " + key
                            + " has no root bone - a 'bone':'barrel' obb falls back to the turret (yaw only)");
                } else if (pitchBone == null) {
                    warnObbJointOnce("barrel-child/" + key, "Part model " + key
                            + " has no direct 'barrel*' child of '" + root
                            + "' - a 'bone':'barrel' obb falls back to the turret (yaw only)");
                } else {
                    double[] pr = own.get(root);
                    double[] pb = own.get(pitchBone);
                    result = new double[]{pb[0] - pr[0], pb[1] - pr[1], pb[2] - pr[2]};
                }
            } catch (Exception e) {
                warnObbJointOnce("barrel-parse/" + key, "Failed to parse bone pivots from part model " + key
                        + ": " + e.getMessage() + " - a 'bone':'barrel' obb falls back to the turret (yaw only)");
            }
        }
        PART_BARREL_OFFSET_CACHE.put(key, result);
        return result;
    }

    private static void warnObbJointOnce(String key, String message) {
        if (OBB_JOINT_WARNED.add(key)) {
            HaloOmniMotive.LOGGER.warn(message);
        }
    }

    // One part obb -> its resolved box: the bone anchor is baked into the centre and the joint pivots
    // the OBB layer rotates about are attached (see ResolvedObb). An unknown joint keeps today's
    // behaviour (body-only) with a one-time warning.
    private static ResolvedObb resolvePartObb(PartAppearance part, ObbDef d, Vec3 anchor, BaseVehicleData base) {
        String joint = d.joint();
        if (joint == null) {
            return ResolvedObb.plain(anchor.add(d.center()), d.size());
        }
        if (joint.equals("turret")) {
            return ResolvedObb.turretJoint(d, anchor);
        }
        if (joint.equals("barrel")) {
            double[] off = part.model() == null ? null : partBarrelOffset(part.model());
            if (off == null) {
                return ResolvedObb.turretJoint(d, anchor); // degraded to yaw-only (already warned)
            }
            // Model pivot -> vehicle-local blocks: mirror x/z exactly like boneAnchors, so the barrel
            // pivot lands in the same frame as the anchor it is derived from.
            Vec3 barrelPivot = anchor.add(new Vec3(-off[0] * base.modelScale(),
                    off[1] * base.modelScale(), -off[2] * base.modelScale()));
            return ResolvedObb.barrelJoint(d, anchor, barrelPivot);
        }
        warnObbJointOnce("part/" + part.id() + "/" + joint, "Unknown obb 'bone':'" + joint + "' on part '"
                + part.id() + "' - the box follows the body only (accepted values: turret, barrel)");
        return ResolvedObb.plain(anchor.add(d.center()), d.size());
    }

    // Read a pack ASSET file (the base geo model) by resource location: every loaded pack's folder on
    // disk first (bundled packs are synced there at init), then the bundled classpath copy.
    private static byte[] readPackAsset(ResourceLocation rl) {
        String rel = "assets/" + rl.getNamespace() + "/" + rl.getPath();
        List<String> packs = new ArrayList<>(BUNDLED_PACK_NAMES);
        packs.addAll(Config.CUSTOM_PACKS.get());
        for (String pack : packs) {
            Path p = DISK_ROOT.resolve(pack).resolve(rel);
            if (Files.isRegularFile(p)) {
                try {
                    return Files.readAllBytes(p);
                } catch (IOException ignored) {
                }
            }
        }
        for (String pack : packs) {
            try (InputStream in = PackManager.class.getResourceAsStream(BUNDLED_ROOT + pack + "/" + rel)) {
                if (in != null) {
                    return in.readAllBytes();
                }
            } catch (IOException ignored) {
            }
        }
        return null;
    }

    // A key that names ONE bone as a bare string, or several as an array. Accepting both is what keeps the
    // catalog readable: the common case (a slot covers exactly one base bone) is a plain string, and a slot
    // that needs several switches to an array without the single form ever being a trap. Any other shape
    // (number, object, absent) yields an empty list, so a typo degrades to "nothing named" rather than
    // throwing inside a chassis parse. Empty/blank names are dropped: `"appearance cover": ""` is the
    // documented way to say "this slot covers nothing", and a bone is never named "".
    private static List<String> boneNames(JsonObject o, String key) {
        List<String> out = new ArrayList<>();
        if (!o.has(key)) {
            return out;
        }
        JsonElement el = o.get(key);
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
            addBoneName(out, el.getAsString());
        } else if (el.isJsonArray()) {
            for (JsonElement item : el.getAsJsonArray()) {
                if (item.isJsonPrimitive() && item.getAsJsonPrimitive().isString()) {
                    addBoneName(out, item.getAsString());
                }
            }
        }
        return out;
    }

    private static void addBoneName(List<String> out, String name) {
        String trimmed = name.trim();
        if (!trimmed.isEmpty()) {
            out.add(trimmed);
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

    // Whether an on-disk pack file already matches the bundled bytes (false on any read error so the
    // file gets re-written).
    private static boolean filesMatch(Path file, byte[] bundled) {
        try {
            return Arrays.equals(Files.readAllBytes(file), bundled);
        } catch (IOException e) {
            return false;
        }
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
    // --- The mutual requirement/condition pairing rule (docs/attachmentsdatasample.md) --------------
    // A part may declare a `requirement` ({"attachment tag": T, "attachment condition": C}: "I need a
    // part under tag T carrying condition C") and/or a `condition` (what this part offers). The two are
    // MUTUAL: a requirement is only ever answered by a matching condition, so
    //   - a part with NO requirement never pairs with a part that declares a condition, and
    //   - a part WITH a requirement never pairs with a part that declares none.
    // A declaration on one side must be answered by a declaration on the other; parts that declare
    // nothing stay free to pair with anything.
    //
    // Checked per part against the whole equipped set, NOT pairwise: a requirement names the tag it
    // points at, so unrelated slots are never dragged in (an engine requiring a transmission must not
    // be flagged for the wheels that happen to be equipped alongside it).
    public static boolean requirementSatisfied(PartAppearance part, Collection<PartAppearance> equipped) {
        PartRequirement req = part.requirement();
        if (req != null) {
            boolean answered = false;
            for (PartAppearance other : equipped) {
                if (other != part && req.tag().equals(other.tag())
                        && req.condition().equals(conditionOf(other))) {
                    answered = true;
                    break;
                }
            }
            if (!answered) {
                return false;
            }
        }
        String cond = conditionOf(part);
        if (!cond.isEmpty()) {
            boolean answered = false;
            for (PartAppearance other : equipped) {
                PartRequirement back = other == part ? null : other.requirement();
                if (back != null && back.tag().equals(part.tag()) && back.condition().equals(cond)) {
                    answered = true;
                    break;
                }
            }
            if (!answered) {
                return false;
            }
        }
        return true;
    }

    private static String conditionOf(PartAppearance part) {
        return part.condition() == null ? "" : part.condition();
    }

    // The design's tags whose SELECTED part fails the rule above (tag -> part id, "" = none). The design
    // desk paints those rows red; resolve() applies the same rule to actually drop the part.
    public static Set<String> unsatisfiedRequirementTags(Map<String, String> selection) {
        Set<String> bad = new HashSet<>();
        Map<String, PartAppearance> byTag = selectedParts(selection);
        for (Map.Entry<String, PartAppearance> e : byTag.entrySet()) {
            if (!requirementSatisfied(e.getValue(), byTag.values())) {
                bad.add(e.getKey());
            }
        }
        return bad;
    }

    // The selected part of every tag in a design ({tag -> part id} -> {tag -> part}).
    public static Map<String, PartAppearance> selectedParts(Map<String, String> selection) {
        Map<String, PartAppearance> byTag = new LinkedHashMap<>();
        if (selection == null) {
            return byTag;
        }
        for (Map.Entry<String, String> e : selection.entrySet()) {
            String id = e.getValue();
            if (id == null || id.isEmpty()) {
                continue;
            }
            for (PartAppearance app : partsForTag(e.getKey())) {
                if (app.id().equals(id)) {
                    byTag.put(e.getKey(), app);
                    break;
                }
            }
        }
        return byTag;
    }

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
        // Base-model bones hidden by the equipped slots (see the "appearance hide" gather below).
        // Insertion-ordered + de-duplicated, so the resolved list is stable for logging and comparison.
        Set<String> hiddenBones = new LinkedHashSet<>();
        double mass = base.mass();
        double health = base.health();
        double reliability = base.reliability();
        double tankSize = base.tankSize();
        double maxLateralG = 0.0, overcomingHeights = 0.0, maxFuelConsumption = 0.0;
        int startupTicks = 0;
        double wheelRadius = 0.0; // from the wheel part; 0 = none declared (Powertrain falls back)
        double turnRadiusMultiplier = 1.0;
        List<AccelPhase> phases = List.of();
        String fuel = "";
        Double lockTrigger = null, lockMax = null;
        List<StabilityNode> stability = List.of(); // electronic stability (off by default)
        EngineCurve engineCurve = null;             // drivetrain pieces, assembled into a Powertrain below
        Gearbox gearbox = null;
        TurboSpec turbo = null;
        // Pass 1: resolve every entry to a part, dropping what cannot coexist - the chassis's own
        // `incompatible` rules first (those are order-dependent, so they stay in this pass) ...
        Map<String, PartAppearance> candidates = new LinkedHashMap<>();
        Map<String, String> tagsByType = new LinkedHashMap<>(); // partType -> attachment tag
        if (parts != null) {
            for (Map.Entry<String, String> e : parts.entrySet()) {
                PartAppearance app = getAttachment(e.getKey(), e.getValue());
                if (app == null) {
                    HaloOmniMotive.LOGGER.warn("Vehicle '{}': missing attachment {}:{}", vehicleId, e.getKey(), e.getValue());
                    continue;
                }
                String tag = app.tag();
                AttachmentDef def = tag == null ? null : base.attachments().get(tag);
                if (isConflicting(app, def, tag, candidates, base)) {
                    HaloOmniMotive.LOGGER.warn("Vehicle '{}': attachment {}:{} (tag '{}') conflicts with an equipped attachment - skipped",
                            vehicleId, e.getKey(), e.getValue(), tag);
                    continue;
                }
                candidates.put(e.getKey(), app);
                tagsByType.put(e.getKey(), tag);
            }
        }
        // Pass 2: the mutual requirement/condition pairing, which can only be judged on the WHOLE set -
        // a requirement may be answered by a part that appears later in the map. Re-run until stable,
        // because dropping one part can leave another part's requirement unanswered.
        for (boolean dropped = true; dropped; ) {
            dropped = false;
            for (Map.Entry<String, PartAppearance> e : new ArrayList<>(candidates.entrySet())) {
                if (!requirementSatisfied(e.getValue(), candidates.values())) {
                    HaloOmniMotive.LOGGER.warn(
                            "Vehicle '{}': attachment {}:{} (tag '{}') does not match its required counterpart - skipped",
                            vehicleId, e.getKey(), e.getValue().id(), tagsByType.get(e.getKey()));
                    candidates.remove(e.getKey());
                    tagsByType.remove(e.getKey());
                    dropped = true;
                    break;
                }
            }
        }
        // Pass 3: aggregate the survivors (nothing is added or removed past this point).
        for (Map.Entry<String, PartAppearance> e : candidates.entrySet()) {
            PartAppearance app = e.getValue();
            String tag = tagsByType.get(e.getKey());
            AttachmentDef def = tag == null ? null : base.attachments().get(tag);
            {
                equipped.put(e.getKey(), app);
                bindings.put(e.getKey(), buildBinding(app, def));
                // Base-model bones hidden by an occupied slot ("appearance hide"): gathered as the slots
                // are walked, since the render pass needs the union - a chassis with two mini-turret-like
                // slots should hide both windshields, not whichever slot happened to be parsed last.
                if (def != null && !def.appearanceHide().isEmpty()) {
                    hiddenBones.addAll(def.appearanceHide());
                }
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
                if (app.wheelRadius() > 0) {
                    wheelRadius = app.wheelRadius();
                }
                // MAXIMUM, not sum: two engines must not start faster than the slower one alone, and a
                // non-engine part contributes 0 so it can never shorten the crank.
                startupTicks = Math.max(startupTicks, app.startupTicks());
                if (!app.accelerationPhases().isEmpty()) {
                    phases = app.accelerationPhases();
                }
                if (app.engine() != null) {
                    engineCurve = app.engine();
                }
                if (app.gearbox() != null) {
                    gearbox = app.gearbox();
                }
                if (app.turbo() != null) {
                    turbo = app.turbo();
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
        // Modern drivetrain: only when BOTH an engine torque curve and a gearbox are equipped, so
        // vehicles built from legacy parts (or missing the transmission) keep the acceleration-phase
        // behaviour untouched (docs/powertrain.md §5.1).
        Powertrain powertrain = null;
        if (engineCurve != null && gearbox != null) {
            Powertrain candidate = new Powertrain(engineCurve, gearbox,
                    wheelRadius > 0 ? wheelRadius : Powertrain.DEFAULT_WHEEL_RADIUS, turbo, engineEfficiency);
            String err = candidate.validate();
            if (err != null) {
                HaloOmniMotive.LOGGER.error("Vehicle '{}': ignoring drivetrain - {} (falling back to the acceleration curve)",
                        vehicleId, err);
            } else {
                powertrain = candidate;
                HaloOmniMotive.LOGGER.info("Vehicle '{}': drivetrain {}", vehicleId, candidate.describe());
                if (candidate.topSpeedKmh() > Powertrain.TOP_SPEED_WARN_KMH) {
                    HaloOmniMotive.LOGGER.warn("Vehicle '{}': top speed {} km/h is above the {} km/h target for a ground vehicle (docs/powertrain.md §5.4)",
                            vehicleId, String.format("%.1f", candidate.topSpeedKmh()), Powertrain.TOP_SPEED_WARN_KMH);
                }
            }
        }
        // Top speed comes from the gearing when there is a drivetrain, otherwise from the legacy curve's
        // last node. Everything downstream (HUD dial scale, steer damping, body clamp) reads this.
        double maxSpeed = powertrain != null ? powertrain.topSpeedMs() : getMaxSpeedFromPhases(phases);
        reliability = Math.min(reliability, 1.0);
        boolean hasPhysics = "vehicle_wheel".equals(base.physics());
        // OBB composition (entity collision + damage detection): the chassis-body obbs first, then one
        // group per equipped part. PRIORITY RULE: the PART's own `obb` array wins over the chassis
        // slot's - e.g. a turret slot declaring obb [1,1,1] while the mounted turret declares
        // [2,2,2] resolves to [2,2,2] - because the part model knows its own hull best. A part without
        // its own obbs falls back to its slot's, and a slot without either contributes nothing.
        // FRAMES: slot + chassis-body obbs are VEHICLE-LOCAL (around the entity origin), while PART
        // obbs are BONE-RELATIVE - each entry is replicated per binding bone and offset by that bone's
        // pivot, so one wheel entry lands on all four wheel bones (see boneAnchors). A part obb may
        // additionally name a JOINT to follow ("turret"/"barrel"), attached here as the pivots the OBB
        // layer rotates it about (see ResolvedObb / resolvePartObb); chassis-body and slot obbs have no
        // bone anchor, so a joint on those is ignored with a warning.
        List<ResolvedObb> obbs = new ArrayList<>(base.obbs().size() + 8);
        for (ObbDef d : base.obbs()) {
            if (d.joint() != null) {
                warnObbJointOnce("chassis-body/" + base.id() + "/" + d.joint(),
                        "Ignoring obb 'bone':'" + d.joint() + "' on the chassis-body obb of '" + base.id()
                        + "' - joints apply to PART obbs only (chassis-body and slot obbs are vehicle-local, with no bone anchor)");
            }
            obbs.add(ResolvedObb.plain(d.center(), d.size()));
        }
        for (Map.Entry<String, PartAppearance> e : candidates.entrySet()) {
            String tag = tagsByType.get(e.getKey());
            AttachmentDef def = tag == null ? null : base.attachments().get(tag);
            List<ObbDef> partObbs = e.getValue().obbs();
            if (!partObbs.isEmpty()) {
                List<Vec3> anchors = boneAnchors(e.getValue(), def, base);
                for (Vec3 anchor : anchors) {
                    for (ObbDef d : partObbs) {
                        obbs.add(resolvePartObb(e.getValue(), d, anchor, base));
                    }
                }
            } else if (def != null) {
                for (ObbDef d : def.obbs()) {
                    if (d.joint() != null) {
                        warnObbJointOnce("chassis-slot/" + base.id() + "/" + tag + "/" + d.joint(),
                                "Ignoring obb 'bone':'" + d.joint() + "' on the chassis slot '" + tag
                                + "' of '" + base.id() + "' - joints apply to PART obbs only (slot obbs are vehicle-local, with no bone anchor)");
                    }
                    obbs.add(ResolvedObb.plain(d.center(), d.size()));
                }
            }
        }
        return new ResolvedVehicle(base, equipped, bindings, mass, health, reliability, tankSize,
                maxLateralG, overcomingHeights, wheelRadius, phases, fuel, maxFuelConsumption,
                startupTicks, turnRadiusMultiplier, lockTriggerRatio, lockMaxRatio, stability, maxSpeed, hasPhysics,
                powertrain, List.copyOf(obbs), base.hitbox(), List.copyOf(hiddenBones), base.sound());
    }

    // A new part (tag T, def D) conflicts if any already-equipped part's tag is in D.incompatible,
    // or if T is in an already-equipped part's def incompatible list.
    // Two independent sources of "these two cannot coexist", checked in both directions:
    //   1. the CHASSIS catalog's `incompatible` - a rule about the SLOT the attachment occupies
    //      (AttachmentDef.incompatible), and
    //   2. the PART's own `incompatible` list - a rule about the PART itself, e.g. an electric motor
    //      against any forced-induction part, which no slot knows anything about.
    // Either side declaring the other's tag is enough to reject the pair.
    private static boolean isConflicting(PartAppearance app, AttachmentDef def, String tag,
                                         Map<String, PartAppearance> equipped, BaseVehicleData base) {
        List<String> ownList = app.incompatible() == null ? List.of() : app.incompatible();
        for (PartAppearance existing : equipped.values()) {
            String existingTag = existing.tag();
            if (existingTag == null) {
                continue;
            }
            if (def != null && def.incompatible().contains(existingTag)) {
                return true;
            }
            AttachmentDef existingDef = base.attachments().get(existingTag);
            if (existingDef != null && existingDef.incompatible().contains(tag)) {
                return true;
            }
            if (ownList.contains(existingTag)) {
                return true;
            }
            if (existing.incompatible() != null && existing.incompatible().contains(tag)) {
                return true;
            }
        }
        return false;
    }

    // The design's tags whose SELECTED part declares an `incompatible` tag that another selected part
    // occupies, or is named by one - the PART-level counterpart of tagsConflict (which is the chassis
    // catalog's rule). The design desk paints both sides of such a pair red.
    public static Set<String> incompatiblePartTags(Map<String, String> selection) {
        Set<String> bad = new HashSet<>();
        Map<String, PartAppearance> byTag = selectedParts(selection);
        for (Map.Entry<String, PartAppearance> e : byTag.entrySet()) {
            PartAppearance mine = e.getValue();
            List<String> ownList = mine.incompatible() == null ? List.of() : mine.incompatible();
            for (PartAppearance other : byTag.values()) {
                if (other == mine || other.tag() == null) {
                    continue;
                }
                List<String> otherList = other.incompatible() == null ? List.of() : other.incompatible();
                if (ownList.contains(other.tag()) || (mine.tag() != null && otherList.contains(mine.tag()))) {
                    bad.add(e.getKey());
                }
            }
        }
        return bad;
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
        List<String> cover = def == null ? List.of() : def.appearanceCover();
        List<String> hide = def == null ? List.of() : def.appearanceHide();
        if (def != null) {
            if (def.wheelBones() != null) {
                List<String> bones = def.wheelBones().values().stream()
                        .filter(s -> !s.isEmpty()).distinct().toList();
                List<String> mirror = def.wheelBones().entrySet().stream()
                        .filter(e -> e.getKey().startsWith("left") && !e.getValue().isEmpty())
                        .map(Map.Entry::getValue).distinct().toList();
                return new AttachmentBinding(bones, mirror, def.wheelBones(), def.visibility(), cover, hide);
            }
            // A slot with a named mount bone renders the part model there.
            if (def.bone() != null && !def.bone().isEmpty()) {
                return new AttachmentBinding(List.of(def.bone()), List.of(), null, def.visibility(), cover, hide);
            }
        }
        // No mount bone for this tag in the catalog. The part may still bring its own bones (a part with a
        // model but no catalog entry), and the cover/hide lists STILL apply - they name BASE-model bones, so
        // they are the chassis's business, not the part's. That case is not exotic: a slot whose whole
        // appearance IS the base model (the m274's mini turret, whose part has no model at all and whose
        // `appearance cover` names the turret shell to show) has no mount bone by definition, and losing the
        // cover here would leave the slot with nothing to render and nothing hidden.
        boolean visible = def == null || def.visibility();
        return new AttachmentBinding(app.bones(), app.mirrorBones(), null, visible, cover, hide);
    }
}
