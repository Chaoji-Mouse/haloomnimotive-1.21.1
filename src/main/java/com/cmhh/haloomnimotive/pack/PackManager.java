package com.cmhh.haloomnimotive.pack;

import com.cmhh.haloomnimotive.Config;
import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.pack.model.AccelPhase;
import com.cmhh.haloomnimotive.pack.model.AnimationInfo;
import com.cmhh.haloomnimotive.pack.model.ArmorSet;
import com.cmhh.haloomnimotive.pack.model.AttachmentBinding;
import com.cmhh.haloomnimotive.pack.model.CrosshairDef;
import com.cmhh.haloomnimotive.pack.model.AttachmentDef;
import com.cmhh.haloomnimotive.pack.model.BaseVehicleData;
import com.cmhh.haloomnimotive.pack.model.ChassisSoundSpec;
import com.cmhh.haloomnimotive.pack.model.EngineCurve;
import com.cmhh.haloomnimotive.pack.model.ExplosionDef;
import com.cmhh.haloomnimotive.pack.model.Gearbox;
import com.cmhh.haloomnimotive.pack.model.HitboxDef;
import com.cmhh.haloomnimotive.pack.model.LightBloomDef;
import com.cmhh.haloomnimotive.pack.model.ObbDef;
import com.cmhh.haloomnimotive.pack.model.ObbUnit;
import com.cmhh.haloomnimotive.pack.model.EngineSoundSpec;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.TorqueNode;
import com.cmhh.haloomnimotive.pack.model.TurboSpec;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.PartRequirement;
import com.cmhh.haloomnimotive.pack.model.PartSoundSpec;
import com.cmhh.haloomnimotive.pack.model.ResolvedObb;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;
import com.cmhh.haloomnimotive.pack.model.PlayerAnimationDef;
import com.cmhh.haloomnimotive.pack.model.SeatDef;
import com.cmhh.haloomnimotive.pack.model.ScreenCover;
import com.cmhh.haloomnimotive.pack.model.StabilityNode;
import com.cmhh.haloomnimotive.pack.model.TurretTraverse;
import com.cmhh.haloomnimotive.pack.model.TurretView;
import com.cmhh.haloomnimotive.pack.model.WeaponDef;
import com.cmhh.haloomnimotive.pack.model.WeaponEntry;
import com.cmhh.haloomnimotive.pack.model.WeaponMount;
import com.cmhh.haloomnimotive.pack.model.WeaponSoundSpec;
import com.cmhh.haloomnimotive.pack.model.WeaponTextureSpec;
import com.cmhh.haloomnimotive.pack.model.ZoomSound;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.annotation.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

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
    // Validation warnings collected during one load, logged as one summary at the end. A bad field is
    // skipped/clamped and the rest of the vehicle still loads; pack authors get a single actionable list
    // instead of having to scrape interleaved per-file logs.
    private static final List<String> LOAD_ISSUES = new ArrayList<>();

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
        LOAD_ISSUES.clear();
        for (String packName : Config.CUSTOM_PACKS.get()) {
            loadPack(packName);
        }
        if (!LOAD_ISSUES.isEmpty()) {
            HaloOmniMotive.LOGGER.warn("Content pack validation: {} issue(s) (bad fields clamped/skipped):",
                    LOAD_ISSUES.size());
            int shown = 0;
            for (String issue : LOAD_ISSUES) {
                if (++shown > 20) {
                    HaloOmniMotive.LOGGER.warn("  ... {} more issue(s); see the per-file warnings above",
                            LOAD_ISSUES.size() - 20);
                    break;
                }
                HaloOmniMotive.LOGGER.warn("  - {}", issue);
            }
        }
        HaloOmniMotive.LOGGER.info("Content packs loaded: {} bases, {} attachment files",
                baseVehicles.size(), attachments.values().stream().mapToInt(Map::size).sum());
    }
    // One seat's `animation` block (see PlayerAnimationDef): the clip names are looked up INSIDE the JSON that
    // `file` points at, and the two `face` values say which way the rider's body is turned while the get-in /
    // get-out clip runs. Everything is optional; an unreadable `file` or an unknown `face` is reported as a pack
    // issue and dropped instead of failing the whole chassis.
    private static PlayerAnimationDef parseSeatAnimation(JsonObject seat, String vehicleId) {
        if (!seat.has("animation") || !seat.get("animation").isJsonObject()) {
            return PlayerAnimationDef.NONE;
        }
        JsonObject o = seat.getAsJsonObject("animation");
        // `lock body` is independent of the clips: honour it even when no file is given.
        boolean lockBody = o.has("lock body") && o.get("lock body").isJsonPrimitive()
                && o.get("lock body").getAsBoolean();
        if (!o.has("file") || !o.get("file").isJsonPrimitive()) {
            if (!lockBody) {
                packIssue("Vehicle '" + vehicleId + "': seat 'animation' has no 'file' - the block is ignored");
            }
            return new PlayerAnimationDef(null, null, null, null, null, null, null, null, lockBody);
        }
        String raw = o.get("file").getAsString().trim();
        ResourceLocation file = raw.isEmpty() ? null : ResourceLocation.tryParse(raw);
        if (file == null) {
            packIssue("Vehicle '" + vehicleId + "': seat 'animation.file' is not a resource location: \"" + raw
                    + "\" - ignored");
            return new PlayerAnimationDef(null, null, null, null, null, null, null, null, lockBody);
        }
        return new PlayerAnimationDef(file,
                animationName(o, "get in"),
                animationName(o, "get out"),
                animationName(o, "idle"),
                animationName(o, "left"),
                animationName(o, "right"),
                animationFace(o, "get in face", vehicleId),
                animationFace(o, "get out face", vehicleId),
                lockBody);
    }

    @Nullable
    private static String animationName(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonPrimitive()) {
            return null;
        }
        String value = o.get(key).getAsString().trim();
        return value.isEmpty() ? null : value;
    }

    @Nullable
    private static String animationFace(JsonObject o, String key, String vehicleId) {
        if (!o.has(key) || !o.get(key).isJsonPrimitive()) {
            return null;
        }
        String value = o.get(key).getAsString().trim().toLowerCase(java.util.Locale.ROOT);
        if ("front".equals(value) || "back".equals(value) || "left".equals(value) || "right".equals(value)) {
            return value;
        }
        packIssue("Vehicle '" + vehicleId + "': seat 'animation." + key
                + "' must be \"front\", \"back\", \"left\" or \"right\", got \"" + value + "\" - ignored");
        return null;
    }

    private static void packIssue(String message) {
        LOAD_ISSUES.add(message);
    }
    // Number accessors that never throw on a wrong JSON type and reject NaN/Infinity. A malformed field
    // falls back to its default and the caller records a packIssue(), so one typo does not discard the
    // whole chassis/part file.
    private static double finiteOr(JsonObject o, String key, double fallback) {
        if (!o.has(key) || !o.get(key).isJsonPrimitive() || !o.get(key).getAsJsonPrimitive().isNumber()) {
            return fallback;
        }
        double value = o.get(key).getAsDouble();
        return Double.isFinite(value) ? value : fallback;
    }
    private static int intOr(JsonObject o, String key, int fallback) {
        if (!o.has(key) || !o.get(key).isJsonPrimitive() || !o.get(key).getAsJsonPrimitive().isNumber()) {
            return fallback;
        }
        return o.get(key).getAsInt();
    }

    // A `[x, y, z]` point (blocks). Malformed entries degrade to `fallback` rather than failing the file,
    // same as every other optional chassis field.
    private static Vec3 vec3Or(JsonObject o, String key, Vec3 fallback) {
        if (!o.has(key) || !o.get(key).isJsonArray()) {
            return fallback;
        }
        JsonArray arr = o.getAsJsonArray(key);
        if (arr.size() < 3) {
            return fallback;
        }
        double x = arr.get(0).getAsDouble();
        double y = arr.get(1).getAsDouble();
        double z = arr.get(2).getAsDouble();
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            return fallback;
        }
        return new Vec3(x, y, z);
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
                // Remove files that were DELETED from the bundled pack. Without this, an old disk copy keeps
                // e.g. renamed/removed audio layers and the game silently plays a stale mix (a V8 that has
                // long.ogg/9.ogg from an older pack sounds different from the shipped one). The bundled pack
                // is a mirror of the jar, not a user-editable pack (use a separately-named pack for edits).
                int removed = 0;
                try (var walk = Files.walk(dest)) {
                    for (Path path : walk.filter(Files::isRegularFile).toList()) {
                        String rel = dest.relativize(path).toString().replace('\\', '/');
                        if (!files.containsKey(rel)) {
                            Files.deleteIfExists(path);
                            removed++;
                        }
                    }
                } catch (IOException ex) {
                    HaloOmniMotive.LOGGER.error("Failed to prune stale files under {}", dest, ex);
                }
                HaloOmniMotive.LOGGER.info("Bundled pack '{}' synced {} new file(s), removed {} stale file(s) -> {}",
                        packName, copied, removed, dest);
            } else {
                // No whitelist fallback any more (it drifted out of date and silently synced a PARTIAL
                // pack). If the classpath cannot be enumerated the pack has to be copied by hand; say so
                // loudly rather than shipping half a pack that looks fine.
                HaloOmniMotive.LOGGER.error(
                        "Cannot enumerate the bundled pack '{}' on the classpath, so it could not be synced to {}. "
                                + "Copy src/main/resources/packs/{} there manually.", packName, dest, packName);
                continue;
            }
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
        Path assetsDir = folder.resolve("assets");
        if (!Files.isDirectory(assetsDir)) {
            return;
        }
        try (var namespaces = Files.list(assetsDir)) {
            namespaces.filter(Files::isDirectory).forEach(nsDir ->
                    loadPartLocalizationsFrom(nsDir.resolve("lang").resolve("part")));
        } catch (IOException e) {
            HaloOmniMotive.LOGGER.error("Failed to list namespaces for part localizations in pack folder {}", folder, e);
        }
    }
    // Read every assets/<namespace>/lang/part/<id>.json of a pack. Scanning the namespace folders (rather
    // than hardcoding default_vehicle) is what lets third-party packs use their own namespace, which is the
    // whole point of the content-pack platform.
    private static void loadPartLocalizationsFrom(Path langDir) {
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
            HaloOmniMotive.LOGGER.error("Failed to list part localizations in {}", langDir, e);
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
    // `storage`: how much cargo a CHASSIS or a PART carries. Only the three documented sizes exist;
    // anything else (or an absent field) means "no storage", with a logged issue so a typo does not
    // silently do nothing. The actual containers live on the vehicle entity (see VehicleWheelEntity).
    private static String parseStorage(JsonObject o) {
        if (!o.has("storage") || !o.get("storage").isJsonPrimitive()) {
            return "";
        }
        String raw = o.get("storage").getAsString().trim().toLowerCase(java.util.Locale.ROOT);
        if (raw.isEmpty()) {
            return "";
        }
        if ("mini".equals(raw) || "medium".equals(raw) || "large".equals(raw)) {
            return raw;
        }
        packIssue("Unknown `storage` value '" + raw + "' (expected mini / medium / large) - ignored");
        return "";
    }

    // Slot count of a `storage` value: mini = 9 (dispenser), medium = 27 (chest), large = 54 (large chest).
    public static int storageSlots(String storage) {
        if (storage == null) {
            return 0;
        }
        return switch (storage.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "mini" -> 9;
            case "medium" -> 27;
            case "large" -> 54;
            default -> 0;
        };
    }

    private static void parseBaseFile(String source, byte[] bytes) {
        try {
            JsonObject o = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            String id = o.get("id").getAsString();
            ResourceLocation model = ResourceLocation.parse(o.get("model").getAsString());
            ResourceLocation texture = ResourceLocation.parse(o.get("texture").getAsString());
            ResourceLocation animation = o.has("animation") ? ResourceLocation.parse(o.get("animation").getAsString()) : null;
            ResourceLocation icon = o.has("icon") ? ResourceLocation.parse(o.get("icon").getAsString()) : null;
            double mass = Math.max(0.0, finiteOr(o, "mass", 0.0));
            double health = finiteOr(o, "health", 0.0);
            double reliability = finiteOr(o, "reliability", 0.0);
            // `storage`: the CHASSIS's own cargo hold ("mini" 9 / "medium" 27 / "large" 54 slots). See
            // VehicleWheelEntity's per-part storage containers and the vehicle GUI's 存储 page.
            String storage = parseStorage(o);
            String physics = o.has("physics") ? o.get("physics").getAsString() : "";
            double turningRadius = Math.max(0.1, finiteOr(o, "turning radius", 8.0));
            double tankSize = Math.max(0.0, finiteOr(o, "tank size", 0.0));
            // Chassis "engine efficiency" (cannot be negative): scales the engine curve's speed nodes
            // and the fuel consumption, capping this chassis's top speed (docs/m12datasample.md).
            double engineEfficiency = Math.max(0.0, finiteOr(o, "engine efficiency", 1.0));
            // Chassis "breaking efficiency" (the pack's spelling; "braking efficiency" is accepted as
            // an alias): multiplies the coast-down and braking forces (docs/new-physics.md §7). It is
            // a SEPARATE knob from `engine efficiency`, which only scales the drive force. Cannot be
            // negative; absent = 1 (the previous behaviour for every chassis that does not author it).
            double breakingEfficiency = Math.max(0.0, o.has("breaking efficiency")
                    ? finiteOr(o, "breaking efficiency", 1.0)
                    : finiteOr(o, "braking efficiency", 1.0));
            // Chassis `air resistance` (cannot be negative, absent = 1): multiplies the rate the vehicle
            // loses speed at while AIRBORNE. A long-standing field in the vehicle data that nothing read until
            // 2026-11-26; 1 keeps the old natural deceleration, 2 halves the airtime loss distance.
            double airResistance = Math.max(0.0, finiteOr(o, "air resistance", 1.0));
            // Chassis "armor": the BARE HULL's protection in millimetres (50 mm = 1 AV, see ArmorMath).
            // It scales the damage of hits on the hull box itself; parts carry their own `armor`.
            ArmorSet chassisArmor = ArmorSet.parse(o.get("armor"));
            double lockTrigger = 0.5, lockMax = 0.7;
            if (o.has("high-speed steering lock")) {
                JsonObject lock = o.getAsJsonObject("high-speed steering lock");
                lockTrigger = Mth.clamp(finiteOr(lock, "trigger speed ratio", 0.5), 0.0, 1.0);
                lockMax = Mth.clamp(finiteOr(lock, "max lock ratio", 0.7), 0.0, 1.0);
            }
            Map<String, AttachmentDef> attachments = new LinkedHashMap<>();
            if (o.has("attachments")) {
                attachments = parseAttachmentCatalog(o.getAsJsonObject("attachments"));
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
                            // `vision`: the view this seat puts its rider into, and how long the camera
                            // takes to travel there from wherever it already was.
                            String visionDefault = null;
                            double visionSmooth = 0.0;
                            if (s.has("vision") && s.get("vision").isJsonObject()) {
                                JsonObject vision = s.getAsJsonObject("vision");
                                if (vision.has("default") && vision.get("default").isJsonPrimitive()) {
                                    String mode = vision.get("default").getAsString().trim().toUpperCase(java.util.Locale.ROOT);
                                    if ("TP".equals(mode) || "FP".equals(mode)) {
                                        visionDefault = mode;
                                    } else {
                                        packIssue("Seat 'vision.default' must be \"TP\" or \"FP\", got \""
                                                + mode + "\" - ignored");
                                    }
                                }
                                visionSmooth = Mth.clamp(finiteOr(vision, "smooth time", 0.0), 0.0, 5.0);
                            }
                            // `animation`: this seat's PLAYER animations (get in / get out / idle / left /
                            // right) plus the way the rider faces while the get-in/out clip runs. See
                            // PlayerAnimationDef and docs/player-animation.md.
                            PlayerAnimationDef seatAnim = parseSeatAnimation(s, id);
                            seats.add(new SeatDef(pos.get(0).getAsDouble(), pos.get(1).getAsDouble(),
                                    pos.get(2).getAsDouble(),
                                    s.has("is driver") && s.get("is driver").getAsBoolean(),
                                    stringList(s, "incompatible"),
                                    stringList(s, "prerequisites"),
                                    yawMin, yawMax, advanced, cameraOffset,
                                    advancedThird, thirdAnchor, thirdDistance, turretIndex,
                                    axialRotation, axialYaw, axialPitch,
                                    visionDefault, visionSmooth, seatAnim));
                        }
                    }
                }
            }
            double wheelbase = Math.max(0.1, finiteOr(o, "wheelbase", BaseVehicleData.DEFAULT_WHEELBASE));
            double track = Math.max(0.1, finiteOr(o, "track", BaseVehicleData.DEFAULT_TRACK));
            // Wheeled AWD torque distribution along the driven wheels: 0 = frontmost, 1 = rearmost,
            // 0.5 = balanced (default). See BaseVehicleData.driveTorqueBias / docs/new-physics.md §14.
            double driveTorqueBias = Mth.clamp(
                    finiteOr(o, "drive torque bias", BaseVehicleData.DEFAULT_DRIVE_TORQUE_BIAS), 0.0, 1.0);
            // `roll` - body lean + the ROLLOVER BOX (docs/m12datasample.md):
            //   - `locators`: the FOUR ground-contact points. They used to be the top-level
            //     `wheel locators` key; they moved in here because they are also the box's base quad, so
            //     one set of points now drives the wheels, the smoke, the terrain tilt AND the tumble.
            //   - `height`: how far the box stands above that quad - the 8 corners are the tumble probes.
            //   - `mass center`: centre of mass; the world-vertical line through it picks the DETECTION
            //     FACE (whichever face it leaves through is the one lying on the ground).
            //   - `center`: rotation point, kept for data compatibility (see the entity's rollover block).
            //   - `angle per g`: degrees of G-force body lean per g.
            double rollAnglePerG = BaseVehicleData.DEFAULT_ROLL_ANGLE_PER_G;
            double rollHeight = BaseVehicleData.DEFAULT_ROLL_HEIGHT;
            Vec3 rollMassCenter = BaseVehicleData.DEFAULT_ROLL_MASS_CENTER;
            Vec3 rollCenter = BaseVehicleData.DEFAULT_ROLL_CENTER;
            JsonObject roll = o.has("roll") && o.get("roll").isJsonObject()
                    ? o.getAsJsonObject("roll") : null;
            List<Vec3> wheelLocators = parseWheelLocators(id, roll, wheelbase, track);
            List<Vec3> turningWheelLocators = parseTurningWheelLocators(o, wheelLocators);
            double rollExtentX = 0.0;
            double rollExtentZ = 0.0;
            for (Vec3 p : wheelLocators) {
                rollExtentX = Math.max(rollExtentX, Math.abs(p.x));
                rollExtentZ = Math.max(rollExtentZ, Math.abs(p.z));
            }
            if (roll != null) {
                rollAnglePerG = finiteOr(roll, "angle per g", BaseVehicleData.DEFAULT_ROLL_ANGLE_PER_G);
                rollHeight = finiteOr(roll, "height", BaseVehicleData.DEFAULT_ROLL_HEIGHT);
                rollMassCenter = vec3Or(roll, "mass center", BaseVehicleData.DEFAULT_ROLL_MASS_CENTER);
                rollCenter = vec3Or(roll, "center", BaseVehicleData.DEFAULT_ROLL_CENTER);
            }
            // A negative lean or a degenerate box is meaningless; NaN already fell back above. The mass
            // centre is kept strictly INSIDE the prism (a centre on a face would make the detection face
            // ambiguous - the hull would be neither upright nor over), and so is the rotation point.
            rollAnglePerG = Math.max(0.0, rollAnglePerG);
            rollHeight = Math.max(BaseVehicleData.MIN_ROLL_EXTENT, rollHeight);
            rollMassCenter = new Vec3(
                    Mth.clamp(rollMassCenter.x, -rollExtentX * 0.98, rollExtentX * 0.98),
                    Mth.clamp(rollMassCenter.y, 0.05, Math.max(0.06, rollHeight - 0.05)),
                    Mth.clamp(rollMassCenter.z, -rollExtentZ * 0.98, rollExtentZ * 0.98));
            rollCenter = new Vec3(
                    Mth.clamp(rollCenter.x, -rollExtentX, rollExtentX),
                    Mth.clamp(rollCenter.y, 0.0, rollHeight),
                    Mth.clamp(rollCenter.z, -rollExtentZ, rollExtentZ));
            // Tracked chassis geometry (only read by the vehicle_track physics, see docs/new-physics.md §11).
            List<Vec3> trackLocators = parseTrackLocators(o);
            boolean dualFlow = o.has("dual-flow transmission")
                    && o.get("dual-flow transmission").isJsonPrimitive()
                    && o.get("dual-flow transmission").getAsBoolean();
            boolean motorcycleCenterOfGravity = o.has("motorcycle center of gravity")
                    && o.get("motorcycle center of gravity").isJsonPrimitive()
                    && o.get("motorcycle center of gravity").getAsBoolean();
            // `spring force rate`: divides the G-force body lean (2 = half). Clamped so a typo cannot blow up.
            double springForceRate = Math.max(0.05,
                    finiteOr(o, "spring force rate", BaseVehicleData.DEFAULT_SPRING_FORCE_RATE));
            double visualWheelRadius = Math.max(0.05,
                    finiteOr(o, "visual wheel radius", BaseVehicleData.DEFAULT_VISUAL_WHEEL_RADIUS));
            BaseVehicleData prev = baseVehicles.put(id,
                    new BaseVehicleData(id, model, texture, animation, icon, mass, health, reliability,
                            storage,
                            physics, turningRadius, tankSize, engineEfficiency, breakingEfficiency, airResistance,
                            chassisArmor,
                            lockTrigger, lockMax, attachments, defaultAppearance, recipe, seats,
                            // Chassis-body OBBs (the vehicle hull itself, not a slot's box).
                            parseObbs(o, "obb"),
                            // The chassis's vanilla collision box ("hitbox"): width/height of the plain
                            // axis-aligned box the game blocks and steps the vehicle with (see HitboxDef).
                            parseHitbox(o),
                            // Blocks per model unit of the base geo (PART obbs anchor to bones through
                            // this; default matches the VehicleWheelEntity.MODEL_SCALE tuning).
                            o.has("model scale") ? Math.max(1.0e-6, o.get("model scale").getAsDouble())
                                    : BaseVehicleData.DEFAULT_MODEL_SCALE,
                            // Physical wheel geometry (terrain tilt / smoke / steering).
                            wheelbase, track, wheelLocators, turningWheelLocators, visualWheelRadius,
                            // Chassis one-shot audio (fall / crash / hurt / skid / brake).
                            parseChassisSound(o, id),
                            // Screen-space lamp glows (headlights / brake / reverse lights).
                            parseLightBlooms(o, id),
                            // Tracked-chassis contact patches + dual-flow steering (vehicle_track only).
                            trackLocators, dualFlow,
                            // High-CG motorcycle: bank INTO corners (invert the G-force body roll).
                            motorcycleCenterOfGravity,
                            // G-force lean divisor (`spring force rate`).
                            springForceRate,
                            // Body lean per g of acceleration (`roll.angle per g`).
                            rollAnglePerG,
                            // The rollover box: height above the locator quad + centre of mass
                            // (`roll.height` / `roll.mass center`; the base quad is `roll.locators`).
                            rollHeight, rollMassCenter, rollCenter, driveTorqueBias));
            if (prev != null) {
                HaloOmniMotive.LOGGER.info("Base '{}' overridden by {}", id, source);
            }
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Failed to parse base file {}: {}", source, e.getMessage(), e);
        }
    }
    // One `attachments` object -> tag -> AttachmentDef. Used for the CHASSIS catalog and for a PART's
    // own child catalog (a turret mount offering a "medium weapon" slot), so the two levels can never
    // drift apart. Malformed entries degrade to a logged issue rather than failing the whole file.
    private static Map<String, AttachmentDef> parseAttachmentCatalog(JsonObject atts) {
        Map<String, AttachmentDef> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : atts.entrySet()) {
            String tag = e.getKey();
            if (!e.getValue().isJsonObject()) {
                packIssue("Attachment tag '" + tag + "' must map to an object - ignored");
                continue;
            }
            JsonObject def = e.getValue().getAsJsonObject();
            // `use tag`: the PART tag this slot accepts, when it should differ from the slot's own name.
            // It is what lets one part tag fill two slots (m808: chassis `light weapon` and the
            // `light weapon1` child slot under "extra seats" both take parts tagged `light weapon`),
            // while the slot keeps its own bone/index/traverse. Absent = the slot accepts its own name.
            String useTag = tag;
            if (def.has("use tag") && def.get("use tag").isJsonPrimitive()) {
                String alias = def.get("use tag").getAsString().trim();
                if (!alias.isEmpty()) {
                    useTag = alias;
                }
            }
            String bone = def.has("bone") && def.get("bone").isJsonPrimitive()
                    ? def.get("bone").getAsString() : null;
            Map<String, List<String>> wheelBones = null;
            if (def.has("bone") && def.get("bone").isJsonObject()) {
                // Each slot is a LIST of bones: a wheel part names one, a TRACK names every road wheel on
                // that side (the m808 binds 11 per side). A string value is the single-bone shorthand.
                wheelBones = new LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> be : def.getAsJsonObject("bone").entrySet()) {
                    List<String> names = new ArrayList<>();
                    JsonElement v = be.getValue();
                    if (v.isJsonArray()) {
                        for (JsonElement el : v.getAsJsonArray()) {
                            if (el.isJsonPrimitive()) {
                                String s = el.getAsString().trim();
                                if (!s.isEmpty()) {
                                    names.add(s);
                                }
                            }
                        }
                    } else if (v.isJsonPrimitive()) {
                        String s = v.getAsString().trim();
                        if (!s.isEmpty()) {
                            names.add(s);
                        }
                    }
                    if (!names.isEmpty()) {
                        wheelBones.put(be.getKey(), List.copyOf(names));
                    }
                }
                if (wheelBones.isEmpty()) {
                    wheelBones = null;
                }
            }
            // `appearance cover` accepts one bone name or an array of them (see boneNames): the bones
            // this slot shows as part of the BASE model - the cover/stub the part bolts onto (a turret
            // ring, a wheel well, a bumper mount). Authored as an array by the m274's mini-turret slot,
            // which covers both the launcher base and the turret shell.
            List<String> cover = boneNames(def, "appearance cover");
            // `appearance hide`: base-model bones this slot HIDES while a part is mounted. The inverse
            // of `appearance cover`, and the stronger of the two - it also overrides the chassis
            // `default appearance` (the m274 keeps its windshield glass by default and drops it once
            // the mini turret occupies that spot). See AttachmentDef.
            List<String> hide = boneNames(def, "appearance hide");
            boolean visibility = def.has("visibility")
                    ? def.get("visibility").getAsBoolean()
                    : (bone != null || wheelBones != null);
            List<String> incompatible = stringList(def, "incompatible");
            int number = Math.max(1, intOr(def, "number", 1));
            boolean nonessential = def.has("nonessential") && def.get("nonessential").getAsBoolean();
            // Slot index of this attachment tag: seats with a matching "turret index" operate a
            // weapon of this tag's part (docs/m12datasample.md).
            int index = Math.max(0, intOr(def, "index", 0));
            // Slot-level OBBs: the box used while a part of this tag is mounted (a part's own `obb`
            // array overrides it - see resolve).
            List<ObbDef> slotObbs = parseObbs(def, "obb");
            // Slot-level traverse: the OUTERMOST layer of the chassis -> mount -> weapon merge.
            TurretTraverse traverse = parseTurretTraverse(def);
            // `cover`: parameters forced by this slot over the part mounted in it. View fields are
            // collected into a view-shaped patch (position/zoom under first-person offset, screen cover
            // at the view top level); traverse fields are parsed directly.
            JsonObject coverBlock = def.has("cover") && def.get("cover").isJsonObject()
                    ? def.getAsJsonObject("cover") : null;
            JsonObject coverView = parseCoverView(coverBlock);
            TurretTraverse coverTraverse = coverBlock == null ? null : parseTurretTraverse(coverBlock);
            // `cover.attachments`: extra CHILD slots this slot hands to the part mounted in it (the m808
            // "extra seats" -> a `light weapon` on the chassis stub `turret2_weapon`). Same shape as a
            // part's own `attachments`, parsed by the same code so the two levels cannot drift apart.
            Map<String, AttachmentDef> coverAttachments = Map.of();
            if (coverBlock != null && coverBlock.has("attachments")
                    && coverBlock.get("attachments").isJsonObject()) {
                coverAttachments = parseAttachmentCatalog(coverBlock.getAsJsonObject("attachments"));
            }
            // Wheel slots: how far each wheel bone may float up/down for terrain adaptation (blocks).
            double terrainAdaptation = Math.max(0.0, finiteOr(def, "terrain adaptation", 0.0));
            // `keep view`: the mounted part keeps the parent camera rig instead of its own `view`.
            boolean keepView = def.has("keep view") && def.get("keep view").getAsBoolean();
            // `animation info` on the SLOT (see parseAnimationInfo): the outermost layer of the clip/axis
            // merge, and the only place a part-less chassis geometry can be told to aim with its gun.
            AnimationInfo slotAnimation = parseAnimationInfo(def);
            out.put(tag, new AttachmentDef(tag, useTag, bone, wheelBones, cover, hide, visibility, incompatible,
                    number, nonessential, index, slotObbs, traverse, slotAnimation, terrainAdaptation, coverView,
                    coverTraverse, keepView, coverAttachments));
        }
        return out;
    }
    // The child catalog a part actually offers while mounted: its own `attachments` PLUS the extra
    // slots its chassis slot forces through `cover.attachments` (the m808's "extra seats" opens a
    // `light weapon` slot on the chassis stub `turret2_weapon`, so a weapon can be bolted to the
    // mini-turret's weapon bone even when no mini-turret part is installed). The cover's entry WINS
    // for the same tag - `cover` means "force".
    //
    // Only the CHASSIS catalog is consulted for the cover, i.e. a `cover.attachments` written on a
    // slot opens the level BELOW that slot: for a top-level slot that is the mounted part's child
    // level. (A `cover.attachments` on a part's own child slot is not injected - the chassis catalog
    // is where a `cover` may open a new attachment point.)
    public static Map<String, AttachmentDef> childCatalog(PartAppearance part, @Nullable BaseVehicleData base) {
        if (part == null) {
            return Map.of();
        }
        Map<String, AttachmentDef> own = part.attachments();
        AttachmentDef slot = chassisSlotAccepting(part.tag(), base);
        Map<String, AttachmentDef> injected = slot == null ? Map.of() : slot.coverAttachments();
        if (injected.isEmpty()) {
            return own;
        }
        Map<String, AttachmentDef> out = new LinkedHashMap<>(own);
        out.putAll(injected); // cover wins over the part's own slot of the same tag
        return out;
    }
    // The chassis slot that takes parts tagged `partTag`: normally the slot NAMED after the tag, else the
    // first slot whose `use tag` names it (a slot may be renamed while still accepting the same parts).
    @Nullable
    private static AttachmentDef chassisSlotAccepting(@Nullable String partTag, @Nullable BaseVehicleData base) {
        if (partTag == null || base == null) {
            return null;
        }
        AttachmentDef byName = base.attachments().get(partTag);
        if (byName != null) {
            return byName;
        }
        for (AttachmentDef def : base.attachments().values()) {
            if (def.accepts(partTag)) {
                return def;
            }
        }
        return null;
    }
    // The chassis slot a part is mounted in, given the key the design used for it (a blueprint stores
    // `slot name -> part id`, so the key is the slot). Falls back to the slot NAMED after the part's tag
    // for older blueprints whose key was the part's folder/id.
    @Nullable
    private static AttachmentDef chassisSlotFor(String key, PartAppearance app, BaseVehicleData base) {
        AttachmentDef byKey = base.attachments().get(key);
        if (byKey != null && byKey.accepts(app.tag())) {
            return byKey;
        }
        AttachmentDef byTag = app.tag() == null ? null : base.attachments().get(app.tag());
        return byTag != null && byTag.accepts(app.tag()) ? byTag : null;
    }
    private static void parseAttachmentFile(String source, String partType, byte[] bytes) {
        try {
            JsonObject o = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            String id = o.get("id").getAsString();
            // model/texture are optional - a part with visibility=false (e.g. an engine with no bone)
            // needs no model; the render layer skips it anyway.
            ResourceLocation model = parseOptionalRl(o, "model");
            ResourceLocation texture = parseOptionalRl(o, "texture");
            ResourceLocation animation = parseOptionalRl(o, "animation");
            // Optional design-desk icon (part card + the top-right selected-mods strip).
            ResourceLocation icon = parseOptionalRl(o, "icon");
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
            // `use tag` on a PART: the catalog tag this part counts as, replacing its own `tag`. The
            // mirror image of the slot-level key of the same name (see AttachmentDef.useTag): the SLOT
            // side says what part tag it takes, the PART side says what tag it offers. Either side can
            // spell the alias, so one part file can be mounted in a differently-named slot without
            // duplicating the file.
            if (o.has("use tag") && o.get("use tag").isJsonPrimitive()) {
                String alias = o.get("use tag").getAsString().trim();
                if (!alias.isEmpty()) {
                    tag = alias;
                }
            }
            double mass = Math.max(0.0, finiteOr(o, "mass", 0.0));
            double health = finiteOr(o, "health", 0.0);
            // `armor`: this part's protection in millimetres (50 mm = 1 AV). See ArmorMath and
            // PartAppearance.armor: it scales hit damage AND caps what one hit may take out of the part.
            ArmorSet armor = ArmorSet.parse(o.get("armor"));
            double reliability = finiteOr(o, "reliability", 0.0);
            // `storage`: this PART's own cargo hold ("mini" 9 / "medium" 27 / "large" 54 slots).
            String storage = parseStorage(o);
            // Friction coefficients for the friction motion model (docs/new-physics.md §14).
            // 0 = not authored -> resolve defaults lateral = 1.0, longitudinal = 0.8 x lateral for tyres /
            // 1.6 x for tracks (independent longitudinal/lateral caps).
            double longitudinalFriction = Math.max(0.0, finiteOr(o, "longitudinal friction", 0.0));
            double lateralFriction = Math.max(0.0, finiteOr(o, "lateral friction", 0.0));
            double overcomingHeights = Math.max(0.0, finiteOr(o, "overcoming heights", 0.0));
            // Tyre rolling radius (metres, wheels only): the gearing's last link, so it belongs on the
            // tyre rather than the gearbox (docs/powertrain.md §2.2). 0 = not declared.
            double wheelRadius = Math.max(0.0, finiteOr(o, "wheel radius", 0.0));
            double tankSize = Math.max(0.0, finiteOr(o, "tank size", 0.0));
            List<AccelPhase> phases = new ArrayList<>();
            if (o.has("acceleration phase")) {
                for (JsonElement el : o.getAsJsonArray("acceleration phase")) {
                    JsonObject node = el.getAsJsonObject();
                    phases.add(new AccelPhase(node.get("speed").getAsDouble(), node.get("acceleration").getAsDouble()));
                }
            }
            String fuel = o.has("fuel") ? o.get("fuel").getAsString() : "";
            double maxFuelConsumption = Math.max(0.0, finiteOr(o, "max fuel consumption", 0.0));
            // Cranking time in ticks before this engine runs (`startup time`). 0 / absent = starts instantly,
            // which is what a part written before the field existed gets - so nothing changes for them.
            int startupTicks = o.has("startup time") ? Math.max(0, o.get("startup time").getAsInt()) : 0;
            double turnRadiusMultiplier = Math.max(0.05, finiteOr(o, "turning radius multiplier", 1.0));
            Double lockTrigger = null, lockMax = null;
            if (o.has("high-speed steering lock")) {
                JsonObject lock = o.getAsJsonObject("high-speed steering lock");
                lockTrigger = Mth.clamp(finiteOr(lock, "trigger speed ratio", 0.5), 0.0, 1.0);
                lockMax = Mth.clamp(finiteOr(lock, "max lock ratio", 0.7), 0.0, 1.0);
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
            // "steer with view": the Halo-style look steering (see PartAppearance.steerWithView).
            boolean steerWithView = o.has("steer with view") && o.get("steer with view").getAsBoolean();
            List<String> recipe = stringList(o, "recipe");
            List<WeaponDef> weapons = parseWeapons(o);
            TurretView view = parseTurretViewKey(o, "view");
            TurretView muzzle = parseTurretViewKey(o, "muzzle");
            // Optional gunner-HUD reticle. TWO forms:
            //   - legacy string: ONE texture drawn at the predicted impact point;
            //   - object (current): { "center dot": <tex>, "outer": { "way": "x-cross"|"horizontal", <piece>: <tex> } }
            //     - a reticle SPREAD around the screen centre, each piece pushed outward by the impact offset.
            ResourceLocation crosshair = null;
            CrosshairDef crosshairDef = null;
            if (o.has("crosshair")) {
                JsonElement crosshairJson = o.get("crosshair");
                if (crosshairJson.isJsonObject()) {
                    crosshairDef = parseCrosshairDef(crosshairJson.getAsJsonObject(), id);
                } else if (crosshairJson.isJsonPrimitive()) {
                    try {
                        crosshair = ResourceLocation.parse(crosshairJson.getAsString());
                    } catch (Exception e) {
                        HaloOmniMotive.LOGGER.error("Part '{}': ignoring `crosshair` - {}", id, e.getMessage());
                    }
                }
            }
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
            // A part may itself offer child slots (a turret mount's "medium weapon"), turning the
            // attachment model into a tree: chassis -> mount -> weapon. Empty for leaf parts.
            Map<String, AttachmentDef> childAttachments = new LinkedHashMap<>();
            if (o.has("attachments") && o.get("attachments").isJsonObject()) {
                childAttachments = parseAttachmentCatalog(o.getAsJsonObject("attachments"));
            }
            // The part's own `animation info` (see AnimationInfo / parseAnimationInfo): clip roles +
            // which aim axes this model follows. Absent = EMPTY (the historical hardcoded behaviour).
            AnimationInfo animationInfo = parseAnimationInfo(o);
            warnMissingAnimationClips(animation, animationInfo, "Part '" + id + "'");
            PartAppearance app = new PartAppearance(partType, id, model, texture, animation, animationInfo, icon,
                    bones, mirrorBones, tag, mass, health, reliability, storage, armor, sound, partSound,
                    longitudinalFriction, lateralFriction,
                    overcomingHeights,
                    wheelRadius, phases, engine, gearbox, turbo,
                    fuel, maxFuelConsumption, startupTicks, turnRadiusMultiplier, lockTrigger, lockMax, tankSize,
                    stability, steerWithView, recipe, weapons, view, muzzle, crosshair, crosshairCenterDot, crosshairDef, traverse,
                    requirement, condition, incompatibleTags, childAttachments, parseObbs(o, "obb"),
                    o.has("view") && o.get("view").isJsonObject()
                            ? o.getAsJsonObject("view").deepCopy() : null);
            attachments.computeIfAbsent(partType, k -> new LinkedHashMap<>()).put(id, app);
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Failed to parse attachment file {}: {}", source, e.getMessage(), e);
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
            try {
            String ammo = w.has("ammo") ? normalizeAmmoId(w.get("ammo").getAsString()) : "";
            int rpm = w.has("rpm") ? Math.max(0, w.get("rpm").getAsInt()) : 0;
            // Optional spin-up: start rate, acceleration per shot, and per-tick cooldown when not firing.
            int rpmStart = w.has("rpm start") ? Math.max(0, w.get("rpm start").getAsInt()) : -1;
            int rpmPerShot = w.has("rpm per shot") ? Math.max(0, w.get("rpm per shot").getAsInt()) : 0;
            int rpmCooldown = w.has("rpm cooldown") ? Math.max(0, w.get("rpm cooldown").getAsInt()) : 0;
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
            // `magazine index`: same non-negative index = shared magazine well; switching empties/reloads.
            int magazineIndex = w.has("magazine index") ? w.get("magazine index").getAsInt() : -1;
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
            out.add(new WeaponDef(ammo, rpm, rpmStart, rpmPerShot, rpmCooldown, heatPerShot, heat,
                    cooldownTicks, damage, initialSpeed, spread, range, decayStart, lifeTicks, magazineType,
                    magazineIndex, magazineSize, reloadTimeTicks, reloadAmount, fireMode, rapidNumber,
                    explosion, weaponSound, weaponTexture, smokeTrail));
            } catch (Exception e) {
                packIssue("Weapon entry in part '" + (o.has("id") ? o.get("id").getAsString() : "?")
                        + "' skipped: " + e.getMessage());
            }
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
        ResourceLocation hudTexture = parseOptionalRl(t, "hud texture");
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
        return new WeaponTextureSpec(entity, size, flash, flashSize, hudTexture);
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
    // A chassis's optional wheel geometry:
    //
    //   "wheelbase": 4.63, "track": 2.69,
    //   "roll": { "locators": [[-1.35, 0, 2.32], [1.35, 0, 2.32], [-1.35, 0, -2.32], [1.35, 0, -2.32]], ... }
    //   "visual wheel radius": 0.7
    //
    // `roll.locators` is the FOUR-point ground-contact quad - vehicle-local, ordered front-left,
    // front-right, rear-left, rear-right. The count is FIXED: the same four points are the rollover box's
    // base quad, so a malformed list falls back to the wheelbase/track rectangle (which is what every
    // chassis authored before the move got anyway). `roll` itself may be absent - then the default
    // rectangle is used.
    private static List<Vec3> parseWheelLocators(String id, JsonObject roll, double wheelbase, double track) {
        if (roll == null || !roll.has("locators") || !roll.get("locators").isJsonArray()) {
            return defaultWheelLocators(wheelbase, track);
        }
        JsonArray arr = roll.getAsJsonArray("locators");
        List<Vec3> locators = new ArrayList<>();
        for (JsonElement el : arr) {
            if (!el.isJsonArray() || el.getAsJsonArray().size() < 2) {
                HaloOmniMotive.LOGGER.warn("Chassis '{}': ignoring malformed `roll.locators` entry {}", id, el);
                continue;
            }
            try {
                JsonArray p = el.getAsJsonArray();
                double x = p.get(0).getAsDouble();
                double y = p.size() >= 3 ? p.get(1).getAsDouble() : 0.0;
                double z = p.size() >= 3 ? p.get(2).getAsDouble() : p.get(1).getAsDouble();
                if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
                    continue;
                }
                locators.add(new Vec3(x, y, z));
            } catch (Exception e) {
                HaloOmniMotive.LOGGER.warn("Chassis '{}': ignoring non-numeric `roll.locators` entry {}", id, el);
            }
        }
        if (locators.size() != 4) {
            HaloOmniMotive.LOGGER.warn("Chassis '{}': `roll.locators` needs exactly 4 entries, got {} - using the wheelbase/track rectangle",
                    id, locators.size());
            return defaultWheelLocators(wheelbase, track);
        }
        return List.copyOf(locators);
    }
    // A chassis's optional steering-wheel subset:
    //
    //   "turning wheel locators": [[-0.935, 0, 1.279], [0.935, 0, 1.279]]
    //
    // Same vehicle-local point format as `wheel locators`, but ANY count >= 1 is valid: their average
    // x/z is the yaw pivot (the body rotates around the centre of the steering wheels). Absent / empty /
    // fully malformed falls back to ALL wheel locators, which keeps old packs pivoting at the origin
    // (and is correct for a symmetric four-wheel-steer chassis).
    private static List<Vec3> parseTurningWheelLocators(JsonObject o, List<Vec3> fallback) {
        if (!o.has("turning wheel locators") || !o.get("turning wheel locators").isJsonArray()) {
            return fallback;
        }
        JsonArray arr = o.getAsJsonArray("turning wheel locators");
        List<Vec3> locators = new ArrayList<>();
        for (JsonElement el : arr) {
            if (!el.isJsonArray() || el.getAsJsonArray().size() < 2) {
                HaloOmniMotive.LOGGER.warn("Chassis '{}': ignoring malformed turning wheel locator {}",
                        o.has("id") ? o.get("id").getAsString() : "?", el);
                continue;
            }
            try {
                JsonArray p = el.getAsJsonArray();
                double x = p.get(0).getAsDouble();
                double y = p.size() >= 3 ? p.get(1).getAsDouble() : 0.0;
                double z = p.size() >= 3 ? p.get(2).getAsDouble() : p.get(1).getAsDouble();
                if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
                    continue;
                }
                locators.add(new Vec3(x, y, z));
            } catch (Exception e) {
                HaloOmniMotive.LOGGER.warn("Chassis '{}': ignoring non-numeric turning wheel locator {}",
                        o.has("id") ? o.get("id").getAsString() : "?", el);
            }
        }
        if (locators.isEmpty()) {
            HaloOmniMotive.LOGGER.warn("Chassis '{}': empty `turning wheel locators` - using all wheel locators",
                    o.has("id") ? o.get("id").getAsString() : "?");
            return fallback;
        }
        return List.copyOf(locators);
    }
    private static List<Vec3> defaultWheelLocators(double wheelbase, double track) {
        return List.of(
                new Vec3(-track / 2.0, 0.0, wheelbase / 2.0),
                new Vec3(track / 2.0, 0.0, wheelbase / 2.0),
                new Vec3(-track / 2.0, 0.0, -wheelbase / 2.0),
                new Vec3(track / 2.0, 0.0, -wheelbase / 2.0));
    }
    // A TRACKED chassis's optional contact patches:
    //
    //   "track locators": [[-3.86, 0, 6.5], [3.86, 0, 6.5], [-3.86, 0, -6.5], [3.86, 0, -6.5]]
    //
    // Vehicle-local points on the two tracks, same [x,y,z] format as `wheel locators`. ANY count >= 1
    // is valid: the differential only needs the x spread (a two-point left/right pair is enough), and
    // the four-corner form additionally gives terrain tilt / dust the real contact rectangle. Absent or
    // empty returns an empty list, which makes the track physics fall back to the wheel locators.
    private static List<Vec3> parseTrackLocators(JsonObject o) {
        if (!o.has("track locators") || !o.get("track locators").isJsonArray()) {
            return List.of();
        }
        JsonArray arr = o.getAsJsonArray("track locators");
        List<Vec3> locators = new ArrayList<>();
        for (JsonElement el : arr) {
            if (!el.isJsonArray() || el.getAsJsonArray().size() < 2) {
                HaloOmniMotive.LOGGER.warn("Chassis '{}': ignoring malformed track locator {}",
                        o.has("id") ? o.get("id").getAsString() : "?", el);
                continue;
            }
            try {
                JsonArray p = el.getAsJsonArray();
                double x = p.get(0).getAsDouble();
                double y = p.size() >= 3 ? p.get(1).getAsDouble() : 0.0;
                double z = p.size() >= 3 ? p.get(2).getAsDouble() : p.get(1).getAsDouble();
                if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
                    continue;
                }
                locators.add(new Vec3(x, y, z));
            } catch (Exception e) {
                HaloOmniMotive.LOGGER.warn("Chassis '{}': ignoring non-numeric track locator {}",
                        o.has("id") ? o.get("id").getAsString() : "?", el);
            }
        }
        return locators.isEmpty() ? List.of() : List.copyOf(locators);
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
        // Reverse: either `reverse ratios` (low gear first) or the legacy single `reverse ratio`. The
        // single field also accepts an array so an existing file can grow without renaming the key.
        List<Double> reverseRatios = new ArrayList<>();
        JsonElement reverseElement = g.has("reverse ratios") ? g.get("reverse ratios")
                : g.get("reverse ratio");
        if (reverseElement != null && reverseElement.isJsonArray()) {
            for (JsonElement el : reverseElement.getAsJsonArray()) {
                reverseRatios.add(el.getAsDouble());
            }
        }
        double reverseRatio = reverseRatios.isEmpty() ? -4.8 : reverseRatios.get(0);
        if (reverseElement != null && !reverseElement.isJsonArray()) {
            reverseRatio = reverseElement.getAsDouble();
        }
        Gearbox box = new Gearbox(gears,
                g.has("final drive") ? g.get("final drive").getAsDouble() : 0.0,
                reverseRatio,
                g.has("shift time") ? Math.max(0, g.get("shift time").getAsInt()) : 4,
                reverseRatios);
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
                t.has("lag") ? t.get("lag").getAsDouble() : 0.4,
                // Blow-off: how fast the MANIFOLD empties once the throttle shuts (a lift, or the gate dip of a
                // shift). A quarter of the spool time is a good default: a dump is always quicker than a spool.
                t.has("dump lag") ? t.get("dump lag").getAsDouble() : 0.1,
                // Shaft inertia: how long the compressor keeps spinning with no exhaust energy. Seconds - this
                // is the slow side of a turbo, and the reason the boost comes straight back after a shift.
                t.has("coast") ? t.get("coast").getAsDouble() : 1.5,
                // How far the throttle stays open for the compressor while the gearbox is cutting torque.
                t.has("shift drop") ? t.get("shift drop").getAsDouble() : 0.5);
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
    // A traverse spec (optional): `yawspeed` / `pitchspeed` in degrees per second, `yawlimits` /
    // `pitchlimits` as [min, max] arrays. Returns null when none of the keys is present. Fields the
    // author omitted stay NULL so the chassis -> mount -> weapon merge can inherit them from the
    // layer above (TurretTraverse.merge); the runtime applies the historical defaults afterwards.
    private static TurretTraverse parseTurretTraverse(JsonObject o) {
        boolean hasYawSpeed = o.has("yawspeed");
        boolean hasPitchSpeed = o.has("pitchspeed");
        boolean hasYawLimits = o.has("yawlimits");
        boolean hasPitchLimits = o.has("pitchlimits");
        if (!hasYawSpeed && !hasPitchSpeed && !hasYawLimits && !hasPitchLimits) {
            return null;
        }
        Double yawSpeed = hasYawSpeed ? Math.max(0.0, finiteOr(o, "yawspeed", 0.0)) : null;
        Double pitchSpeed = hasPitchSpeed ? Math.max(0.0, finiteOr(o, "pitchspeed", 0.0)) : null;
        double[] yaw = hasYawLimits ? limitPair(o, "yawlimits", -180.0, 180.0) : null;
        double[] elev = hasPitchLimits ? limitPair(o, "pitchlimits", -90.0, 90.0) : null;
        return new TurretTraverse(yawSpeed, pitchSpeed,
                yaw == null ? null : yaw[0], yaw == null ? null : yaw[1],
                elev == null ? null : elev[0], elev == null ? null : elev[1]);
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
    // `crosshair` authored as an object: { "center dot": <tex>, "outer": { "way": <string>, <piece>: <tex>, ... } }.
    // Piece KEYS are kept as authored: the renderer places a piece by the words in its key ("left"/"right" push it
    // sideways, "top"/"bottom" vertically), so a new arrangement only needs data.
    private static CrosshairDef parseCrosshairDef(JsonObject o, String ownerId) {
        ResourceLocation centerDot = null;
        if (o.has("center dot") && o.get("center dot").isJsonPrimitive()) {
            try {
                centerDot = ResourceLocation.parse(o.get("center dot").getAsString());
            } catch (Exception e) {
                HaloOmniMotive.LOGGER.error("Part '{}': ignoring `crosshair.center dot` - {}", ownerId,
                        e.getMessage());
            }
        }
        String way = "";
        Map<String, ResourceLocation> outer = new java.util.LinkedHashMap<>();
        if (o.has("outer") && o.get("outer").isJsonObject()) {
            JsonObject outerJson = o.getAsJsonObject("outer");
            if (outerJson.has("way") && outerJson.get("way").isJsonPrimitive()) {
                way = outerJson.get("way").getAsString().trim().toLowerCase(java.util.Locale.ROOT);
            }
            for (Map.Entry<String, JsonElement> entry : outerJson.entrySet()) {
                if ("way".equals(entry.getKey()) || !entry.getValue().isJsonPrimitive()) {
                    continue;
                }
                try {
                    outer.put(entry.getKey().trim().toLowerCase(java.util.Locale.ROOT),
                            ResourceLocation.parse(entry.getValue().getAsString()));
                } catch (Exception e) {
                    HaloOmniMotive.LOGGER.error("Part '{}': ignoring `crosshair.outer.{}` - {}", ownerId,
                            entry.getKey(), e.getMessage());
                }
            }
        }
        if (centerDot == null && outer.isEmpty()) {
            return CrosshairDef.NONE;
        }
        return new CrosshairDef(centerDot, way, Map.copyOf(outer));
    }

    private static TurretView parseTurretViewKey(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonObject()) {
            return null;
        }
        return parseTurretView(o.getAsJsonObject(key));
    }
    // Parse an `animation info` block (see AnimationInfo). Accepts the canonical keys and tolerates a
    // missing block: it returns AnimationInfo.EMPTY, never null, so the record stays non-null.
    //
    //   "animation info": {
    //     "idle": "idle", "fire": "fire", "reload": "reload",
    //     "roll yaw": true, "roll pitch": true
    //   }
    //
    // Every key is optional; a malformed value loses only that key (cosmetics, never the part itself).
    public static AnimationInfo parseAnimationInfo(JsonObject owner) {
        if (owner == null || !owner.has("animation info") || !owner.get("animation info").isJsonObject()) {
            return AnimationInfo.EMPTY;
        }
        return parseAnimationInfoBlock(owner.getAsJsonObject("animation info"));
    }

    private static String clipOrNull(JsonObject block, String key) {
        if (!block.has(key) || !block.get(key).isJsonPrimitive()) {
            return null;
        }
        String name = block.get(key).getAsString().trim();
        return name.isEmpty() ? null : name;
    }

    @Nullable
    private static Boolean boolOrNull(JsonObject block, String key) {
        if (!block.has(key) || !block.get(key).isJsonPrimitive()) {
            return null;
        }
        try {
            return block.get(key).getAsBoolean();
        } catch (Exception e) {
            return null;
        }
    }

    // The `animation info` block a slot's `cover` forces onto the mounted part (child-wins layer).
    // Returns null when the cover says nothing, so merge() can tell "no opinion" from "empty block".
    @Nullable
    public static AnimationInfo parseCoverAnimationInfo(@Nullable JsonObject coverBlock) {
        if (coverBlock == null || !coverBlock.has("animation info")
                || !coverBlock.get("animation info").isJsonObject()) {
            return null;
        }
        return parseAnimationInfoBlock(coverBlock.getAsJsonObject("animation info"));
    }

    private static AnimationInfo parseAnimationInfoBlock(JsonObject block) {
        return new AnimationInfo(clipOrNull(block, "idle"), clipOrNull(block, "fire"), clipOrNull(block, "reload"),
                boolOrNull(block, "roll yaw"), boolOrNull(block, "roll pitch"));
    }

    // Warn (once per part/asset pair) when `animation info` names a clip the animation file does not have.
    // This is the ONE authoring mistake in this system that is otherwise completely silent: the renderer
    // simply falls back to "aim only", so a typo'd clip name looks exactly like a part with no animation.
    // Reads the pack's own animation JSON, so it works both from disk packs and the bundled jar.
    private static final Set<String> ANIMATION_CLIP_WARNED = ConcurrentHashMap.newKeySet();

    private static void warnMissingAnimationClips(@Nullable ResourceLocation animation, AnimationInfo info,
            String what) {
        if (animation == null || info == null || !info.namesAnyClip()) {
            return;
        }
        String key = animation + "|" + what;
        if (!ANIMATION_CLIP_WARNED.add(key)) {
            return;
        }
        JsonObject animations = null;
        byte[] bytes = readPackAsset(animation);
        if (bytes != null) {
            try {
                JsonObject root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                animations = root.has("animations") && root.get("animations").isJsonObject()
                        ? root.getAsJsonObject("animations") : new JsonObject();
            } catch (Exception e) {
                HaloOmniMotive.LOGGER.warn("{}: cannot read animation file {} - {}", what, animation, e.toString());
                return;
            }
        }
        if (animations == null) {
            HaloOmniMotive.LOGGER.warn("{}: `animation info` names clips but {} is missing from the pack",
                    what, animation);
            return;
        }
        List<String> missing = new ArrayList<>();
        // Only the clips the pack actually NAMED: a part that writes just "idle" must not be warned about
        // the default "fire"/"reload" names, which are simply never used when the file has no such clip.
        for (String clip : new String[]{info.idleClip(), info.fireClip(), info.reloadClip()}) {
            if (clip != null && !animations.has(clip)) {
                missing.add(clip);
            }
        }
        if (!missing.isEmpty()) {
            HaloOmniMotive.LOGGER.warn("{}: `animation info` names clip(s) {} that {} does not define - "
                    + "those states will fall back to aiming only", what, missing, animation);
        }
    }

    // The effective `animation info` for one equipped part: chassis slot -> parent (mount) part -> this
    // part -> the slot's `cover` (which forces itself over the mounted part). Child wins per field.
    // Never null: a chain that authored nothing yields AnimationInfo.EMPTY (the old hardcoded behaviour).
    public static AnimationInfo effectiveAnimationInfo(PartAppearance part, @Nullable AttachmentDef slot,
            @Nullable PartAppearance parent) {
        AnimationInfo info = slot == null ? null : slot.animationInfo();
        info = AnimationInfo.merge(info, parent == null ? null : parent.animationInfo());
        info = AnimationInfo.merge(info, part == null ? null : part.animationInfo());
        info = AnimationInfo.merge(info, slot == null ? null : parseCoverAnimationInfo(slot.coverView()));
        return info == null ? AnimationInfo.EMPTY : info;
    }

    // Turn a slot's `cover` block into a view-shaped JSON patch. Direct view fields (position, axial,
    // hide flags, zoom) go under `first-person offset`; screen cover/sound/stabilizer stay at the view
    // top level; a nested `view` object is accepted as-is. Traverse keys are handled separately, and
    // `animation info` is NOT a view field - it is parsed by parseCoverAnimationInfo.
    private static JsonObject parseCoverView(JsonObject cover) {
        if (cover == null) {
            return null;
        }
        JsonObject out = new JsonObject();
        if (cover.has("view") && cover.get("view").isJsonObject()) {
            out = mergeViewJson(out, cover.getAsJsonObject("view"));
        }
        JsonObject fp = new JsonObject();
        for (Map.Entry<String, JsonElement> e : cover.entrySet()) {
            String key = e.getKey();
            if (key.equals("view") || key.equals("yawspeed") || key.equals("pitchspeed")
                    || key.equals("yawlimits") || key.equals("pitchlimits")
                    || key.equals("animation info") || key.equals("attachments")) {
                continue;
            }
            if (key.equals("first-person offset")) {
                if (e.getValue().isJsonObject()) {
                    JsonObject wrapper = new JsonObject();
                    wrapper.add("first-person offset", e.getValue().getAsJsonObject());
                    out = mergeViewJson(out, wrapper);
                }
            } else if (key.equals("third-person offset") || key.equals("screen cover")
                    || key.equals("sound") || key.equals("stabilizer")) {
                out.add(key, e.getValue().deepCopy());
            } else {
                fp.add(key, e.getValue().deepCopy());
            }
        }
        if (!fp.isEmpty()) {
            JsonObject wrapper = new JsonObject();
            wrapper.add("first-person offset", fp);
            out = mergeViewJson(out, wrapper);
        }
        return out.isEmpty() ? null : out;
    }
    // Parse an already-resolved view object (used directly and for parent+child field-level merges).
    private static TurretView parseTurretView(JsonObject view) {
        if (view == null) {
            return null;
        }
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
        boolean stabilizer = view.has("stabilizer") && view.get("stabilizer").getAsBoolean();
        // Optional first-person HUD suppression (`first-person offset` or view top level):
        //   "hide hand": true      - no first-person hand / held item
        //   "hide inventory": true - no hotbar / XP bar / selected item name
        boolean hideHand = (fp != null && fp.has("hide hand") && fp.get("hide hand").getAsBoolean())
                || (view.has("hide hand") && view.get("hide hand").getAsBoolean());
        boolean hideInventory = (fp != null && fp.has("hide inventory") && fp.get("hide inventory").getAsBoolean())
                || (view.has("hide inventory") && view.get("hide inventory").getAsBoolean());
        // Optional first-person HUD overlay (`screen cover`): the sight housing / scope screen. Read from
        // the first-person offset when present, else from the view top level. Accepts either a plain
        // texture id (legacy) or the object form:
        //   { "default texture": str|[str...], "zoom texture": str|[str...], "stretch": bool, "zoom stretch": bool }
        // A texture LIST is composited with index 0 on TOP (drawn last-to-first).
        ScreenCover screenCover = null;
        JsonObject coverHolder = fp != null && fp.has("screen cover") ? fp
                : (view.has("screen cover") ? view : null);
        if (coverHolder != null) {
            JsonElement coverElement = coverHolder.get("screen cover");
            if (coverElement.isJsonPrimitive()) {
                ResourceLocation texture = parseTexture(coverElement.getAsString(), "screen cover");
                if (texture != null) {
                    screenCover = new ScreenCover(List.of(texture), List.of(), true, false);
                }
            } else if (coverElement.isJsonObject()) {
                JsonObject cover = coverElement.getAsJsonObject();
                List<ResourceLocation> defaultTextures = parseTextureList(cover.get("default texture"),
                        "screen cover default texture");
                List<ResourceLocation> zoomTextures = parseTextureList(cover.get("zoom texture"),
                        "screen cover zoom texture");
                boolean stretch = !cover.has("stretch") || cover.get("stretch").getAsBoolean();
                boolean zoomStretch = cover.has("zoom stretch") && cover.get("zoom stretch").getAsBoolean();
                if (!defaultTextures.isEmpty() || !zoomTextures.isEmpty()) {
                    screenCover = new ScreenCover(defaultTextures, zoomTextures, stretch, zoomStretch);
                }
            }
        }
        // Optional first-person zoomin/zoomout one-shots (`view.first-person offset.sound`):
        //   { "zoomin": "...", "zoomout": "...", "volume": 1 }
        ZoomSound zoomSound = null;
        JsonObject soundHolder = fp != null && fp.has("sound") ? fp
                : (view.has("sound") ? view : null);
        if (soundHolder != null && soundHolder.get("sound").isJsonObject()) {
            JsonObject sound = soundHolder.getAsJsonObject("sound");
            ResourceLocation zoomIn = sound.has("zoomin")
                    ? parseTexture(sound.get("zoomin").getAsString(), "zoom sound zoomin") : null;
            ResourceLocation zoomOut = sound.has("zoomout")
                    ? parseTexture(sound.get("zoomout").getAsString(), "zoom sound zoomout") : null;
            float volume = sound.has("volume") ? Math.max(0.0f, sound.get("volume").getAsFloat()) : 1.0f;
            if (zoomIn != null || zoomOut != null) {
                zoomSound = new ZoomSound(zoomIn, zoomOut, volume);
            }
        }
        return new TurretView(cameraOffset, canZoom, zoomDistance, axialRotation,
                axialYaw, axialPitch, thirdAnchor, thirdDistance, stabilizer,
                hideHand, hideInventory, screenCover, zoomSound);
    }
    // A texture field that may be a single id or a list of ids; blank/malformed entries are skipped.
    private static List<ResourceLocation> parseTextureList(JsonElement element, String field) {
        if (element == null) {
            return List.of();
        }
        List<ResourceLocation> textures = new ArrayList<>();
        if (element.isJsonArray()) {
            for (JsonElement entry : element.getAsJsonArray()) {
                if (entry.isJsonPrimitive()) {
                    ResourceLocation texture = parseTexture(entry.getAsString(), field);
                    if (texture != null) {
                        textures.add(texture);
                    }
                }
            }
        } else if (element.isJsonPrimitive()) {
            ResourceLocation texture = parseTexture(element.getAsString(), field);
            if (texture != null) {
                textures.add(texture);
            }
        }
        return textures;
    }
    // Parse an optional texture id; a blank value or malformed id loses only the field.
    @Nullable
    private static ResourceLocation parseTexture(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ResourceLocation.parse(raw);
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Ignoring `{}` - {}", field, e.getMessage());
            return null;
        }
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
            // Optional per-box armour (`av`) and own HP (`health`): see ObbDef. A non-positive `health`
            // means "inherit the part and stay a plain box".
            double boxAv = b.has("av") && b.get("av").isJsonPrimitive()
                    && b.get("av").getAsJsonPrimitive().isNumber() ? b.get("av").getAsDouble() : Double.NaN;
            double boxHealth = b.has("health") && b.get("health").isJsonPrimitive()
                    && b.get("health").getAsJsonPrimitive().isNumber() ? b.get("health").getAsDouble() : 0.0;
            out.add(new ObbDef(center, size, joint, Double.isFinite(boxAv) ? Math.max(0.0, boxAv) : Double.NaN,
                    Math.max(0.0, boxHealth)));
        }
        return out;
    }
    // --- OBB bone anchoring ------------------------------------------------------------------------
    // PART obbs are authored relative to the part's BINDING BONE (the same anchor the render layer
    // uses: a turret box orbits the turret pivot, one wheel entry lands on every wheel bone). The
    // anchors come from the base geo model's bone pivots, converted into vehicle-local blocks.
    //
    // The conversion must mirror what GeckoLib actually DRAWS, which is not the naive "180-yaw" pose:
    // GeckoLib bakes every bone pivot and cube with x NEGATED (BakedModelFactory.constructBone:
    // -pivot.x; constructCube: -(origin.x + size.x)) and draws bones at `pivot / 16` blocks, while the
    // entity renderer rotates the model by (180 - yaw). The two x flips cancel, so
    //     local.x = +pivot.x / 16,  local.y = +pivot.y / 16,  local.z = -pivot.z / 16
    // (only z keeps the 180-yaw sign). That asymmetry is exactly the documented "the local X is
    // mirrored against the visible Blockbench model" note (docs/m12datasample.md, docs/turret-view.md:
    // local +x = the vehicle's LEFT). Flipping x once, as this used to, mirrored every bone-anchored
    // box in x: invisible on symmetric parts (wheels, centred turrets) and wrong on an off-centre
    // mount - the xm250 sits on the cannon's `axial_barrel` at x = -14.25 units.
    //
    // The SCALE is 1/16 block per model unit for the same reason, NOT the chassis "model scale": that
    // constant is the wheel-locator/physics tuning (5/68). Evidence: a turret part is authored against
    // the chassis geo (m808_turret's geometry starts 3.2 units below its root so it overlaps the hull
    // ring) and only sits flush at 1/16, and the chassis-body obbs authored in the packs (m808 hull
    // [3,2.5,8], m12 [3,2.5,5]) only match the drawn hull at 1/16 as well.
    //
    // A bone's rest position is its OWN pivot: GeckoLib poses compose as T(P) R T(-P), so ancestors
    // cancel at rest. Accumulating the parent chain, as this used to, throws bones with non-zero
    // ancestors (the m808's wheelL0 under wheelsL/TrackL) blocks away from the drawn bone.
    // The chassis slot's `obb` and the chassis-body `obb` stay vehicle-local and are never anchored.
    // THREAD-SAFE: resolve() runs on BOTH the client thread (rendering) and the integrated server thread (entity
    // ticks), and both walk this cache. A plain HashMap's computeIfAbsent threw ConcurrentModificationException
    // the moment the two threads first resolved the same chassis model at the same time (crash on loading a
    // save, "Ticking entity"). ConcurrentHashMap makes the load atomic per model.
    private static final Map<String, Map<String, double[]>> BONE_PIVOT_CACHE = new ConcurrentHashMap<>();
    // One conversion for every model-unit offset that has to land in the vehicle-local frame (part
    // obbs, barrel pivots). See the block comment above for why x is NOT negated but z is.
    private static Vec3 modelUnitsToLocal(double x, double y, double z) {
        return new Vec3(x / 16.0, y / 16.0, -z / 16.0);
    }
    private static List<Vec3> boneAnchors(PartAppearance part, AttachmentDef def, BaseVehicleData base) {
        // Binding bones, mirroring buildBinding's precedence: the slot's wheel map (wheels) or bone,
        // else the part's own `bones` list.
        List<String> names = new ArrayList<>();
        if (def != null && def.wheelBones() != null) {
            for (List<String> slot : def.wheelBones().values()) {
                for (String name : slot) {
                    if (!name.isEmpty()) {
                        names.add(name);
                    }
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
            // Model pivot -> vehicle-local blocks (see the block comment above).
            anchors.add(p == null ? Vec3.ZERO : modelUnitsToLocal(p[0], p[1], p[2]));
        }
        return anchors;
    }
    private static Map<String, double[]> baseModelBonePivots(BaseVehicleData base) {
        // get + putIfAbsent rather than computeIfAbsent: no lock is held while the model is parsed, so this can
        // never deadlock or trip a recursive-update guard, and a duplicate parse (two threads racing on the
        // same new model) is a harmless waste rather than a crash.
        String key = base.model().toString();
        Map<String, double[]> cached = BONE_PIVOT_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        Map<String, double[]> parsed = parseBonePivots(base.model());
        Map<String, double[]> raced = BONE_PIVOT_CACHE.putIfAbsent(key, parsed);
        return raced != null ? raced : parsed;
    }
    // Parse a geo model into bone name -> OWN pivot (absolute model space, model units - Blockbench
    // publishes absolute pivots and GeckoLib keeps them that way). Ancestors are deliberately NOT
    // summed: a bone's rest position is its own pivot (see the block comment above boneAnchors).
    // A missing/unreadable model yields an empty map: part obbs then anchor at the vehicle origin
    // (the failure is logged once per model by the cache loader).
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
            for (JsonElement el : bones) {
                JsonObject b = el.getAsJsonObject();
                String name = b.get("name").getAsString();
                double[] pivot = new double[]{0.0, 0.0, 0.0};
                if (b.has("pivot") && b.get("pivot").isJsonArray() && b.getAsJsonArray("pivot").size() >= 3) {
                    JsonArray p = b.getAsJsonArray("pivot");
                    pivot = new double[]{p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble()};
                }
                own.put(name, pivot);
            }
            return own;
        } catch (Exception e) {
            HaloOmniMotive.LOGGER.error("Failed to parse bone pivots from base model {}: {}", model, e.getMessage());
            return Map.of();
        }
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
    // THREAD-SAFE for the same reason as BONE_PIVOT_CACHE. A CHM cannot hold the "known missing" null, so that
    // case is stored as MISSING_BARREL_OFFSET instead.
    private static final Map<String, double[]> PART_BARREL_OFFSET_CACHE = new ConcurrentHashMap<>();
    private static final double[] MISSING_BARREL_OFFSET = new double[0];
    private static final Set<String> OBB_JOINT_WARNED = ConcurrentHashMap.newKeySet();
    // Model-unit offset from the part root bone's own pivot to the pitch ("barrel") bone's own pivot,
    // or null when it cannot be determined. The pitch bone is the root's first DIRECT child whose name
    // starts with "barrel" - the same rule as the client's TurretPartAnimation.findPitchBone, needed
    // because the parts name it barrel / barrel5 while barrel2 / barrel4 / flare / laser are
    // descendants that must not match.
    @Nullable
    private static double[] partBarrelOffset(ResourceLocation partModel) {
        String key = partModel.toString();
        double[] cached = PART_BARREL_OFFSET_CACHE.get(key);
        if (cached != null) {
            return cached.length == 0 ? null : cached; // includes the cached "known missing" case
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
                    // Some models name the pitch bone `axial_barrel` (m808_cannon) rather than starting
                    // with "barrel". Accept a direct child CONTAINING "barrel" as the fallback.
                    if (pitchBone == null) {
                        for (String name : own.keySet()) {
                            if (name.toLowerCase().contains("barrel") && root.equals(parents.get(name))) {
                                pitchBone = name;
                                break;
                            }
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
        PART_BARREL_OFFSET_CACHE.put(key, result == null ? MISSING_BARREL_OFFSET : result);
        return result;
    }
    private static void warnObbJointOnce(String key, String message) {
        if (OBB_JOINT_WARNED.add(key)) {
            HaloOmniMotive.LOGGER.warn(message);
        }
    }
    // Vehicle-local pivot of a PART's binding bone, walking up the attachment tree: a top-level part
    // binds to a chassis bone, while a child binds to a bone in its PARENT PART's model (the child-slot
    // `bone`, e.g. m808can's "axial_barrel"). This must be recursive: using the chassis model for a
    // grandchild (xm250 under m808can) lands its OBB near the vehicle origin.
    private static Vec3 partBindingAnchor(String key, PartAppearance app, Map<String, String> parentOf,
            Map<String, PartAppearance> resolved, BaseVehicleData base) {
        String parentKey = parentOf.get(key);
        if (parentKey == null) {
            AttachmentDef def = defForKey(key, app, parentOf, resolved, base);
            List<Vec3> anchors = boneAnchors(app, def, base);
            return anchors.isEmpty() ? Vec3.ZERO : anchors.get(0);
        }
        PartAppearance parent = resolved.get(parentKey);
        if (parent == null) {
            return Vec3.ZERO;
        }
        Vec3 parentAnchor = partBindingAnchor(parentKey, parent, parentOf, resolved, base);
        AttachmentDef def = defForKey(key, app, parentOf, resolved, base);
        String bone = def != null && def.bone() != null && !def.bone().isEmpty()
                ? def.bone() : (app.bones().isEmpty() ? null : app.bones().get(0));
        Vec3 offset = partBoneOffset(parent.model(), bone, base);
        if (offset != null) {
            return parentAnchor.add(offset);
        }
        // The parent part's model has no such bone. A slot-level `cover.attachments` child slot is
        // allowed to bind a CHASSIS bone instead (the m808's `turret2_weapon` mini-turret stub lives in
        // m808.geo.json, not in the seat rack's model), so resolve it against the base model exactly
        // like a top-level part - absolute, not relative to the parent's mount point.
        Vec3 chassis = chassisBoneAnchor(bone, base);
        if (chassis != null) {
            return chassis;
        }
        return parentAnchor; // unknown bone: keep the old behaviour (the parent's own pivot)
    }
    // The turret-ring anchor of a child's STATION: the topmost ancestor's binding pivot. A grandchild
    // weapon (xm250 under m808can) yaws about the heavy turret ring, not about its immediate parent's
    // barrel pivot; its own `childAnchor` (partBindingAnchor) remains the pitch pivot.
    private static Vec3 stationAnchor(String key, Map<String, String> parentOf,
            Map<String, PartAppearance> resolved, BaseVehicleData base) {
        String station = stationKey(key, parentOf);
        PartAppearance app = resolved.get(station);
        if (app == null) {
            return Vec3.ZERO;
        }
        AttachmentDef def = defForKey(station, app, parentOf, resolved, base);
        List<Vec3> anchors = boneAnchors(app, def, base);
        return anchors.isEmpty() ? Vec3.ZERO : anchors.get(0);
    }
    // The top-level part key of the station `key` belongs to (itself for a top-level part).
    private static String stationKey(String key, Map<String, String> parentOf) {
        String station = key;
        while (parentOf.get(station) != null) {
            station = parentOf.get(station);
        }
        return station;
    }
    // The chassis slot `index` of the station `key` belongs to: which aim state (and which seat's
    // "turret index") its boxes and its rendered mount follow. Two stations never share an index unless
    // the data says they are the same station.
    private static int stationSlotIndex(String key, Map<String, String> parentOf,
            Map<String, PartAppearance> resolved, BaseVehicleData base) {
        String station = stationKey(key, parentOf);
        PartAppearance app = resolved.get(station);
        if (app == null) {
            return 0;
        }
        AttachmentDef def = defForKey(station, app, parentOf, resolved, base);
        return def == null ? 0 : def.index();
    }
    // Offset (vehicle-local blocks) from a part model's root pivot to one of its bones. The parent part's
    // model is the frame; VehiclePartLayer.translate moves between those pivots with 1/16 block per
    // model unit, so the same modelUnitsToLocal conversion applies (x unchanged, z negated). The
    // chassis `model scale` used to be applied here, which drifted child OBBs off the drawn bone.
    // NULL = that model has no such bone (or no readable model); the caller then tries the CHASSIS
    // model, because a slot-level `cover.attachments` child slot may name a base-model bone (the m808's
    // `turret2_weapon` stub) instead of a bone inside the mounted part's own geo.
    @Nullable
    private static Vec3 partBoneOffset(@Nullable ResourceLocation model, @Nullable String bone,
            BaseVehicleData base) {
        if (model == null || bone == null || bone.isEmpty()) {
            return null;
        }
        byte[] bytes = readPackAsset(model);
        if (bytes == null) {
            return null;
        }
        try {
            JsonObject g = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray bones = g.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject()
                    .getAsJsonArray("bones");
            Map<String, double[]> own = new LinkedHashMap<>();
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
                    root = name;
                }
            }
            if (root == null || !own.containsKey(bone)) {
                return null;
            }
            double[] pr = own.get(root);
            double[] pb = own.get(bone);
            return modelUnitsToLocal(pb[0] - pr[0], pb[1] - pr[1], pb[2] - pr[2]);
        } catch (Exception e) {
            return null;
        }
    }
    // Vehicle-local pivot of a bone in the CHASSIS model (absolute, like a top-level part's anchor), or
    // null when the base model has no such bone. Used by child slots that name a base-model bone.
    @Nullable
    private static Vec3 chassisBoneAnchor(@Nullable String bone, BaseVehicleData base) {
        if (bone == null || bone.isEmpty()) {
            return null;
        }
        double[] p = baseModelBonePivots(base).get(bone);
        return p == null ? null : modelUnitsToLocal(p[0], p[1], p[2]);
    }
    // A part's OBB no longer needs an explicit `bone`: a weapon part's boxes follow its barrel
    // (yaw + pitch), a mount/part that only offers child slots follows the turret ring (yaw), and a
    // static accessory/wheel stays body-only. An authored `bone` still wins.
    // The child slots are the EFFECTIVE ones (see childCatalog): a slot whose `cover.attachments`
    // hands the mounted part a weapon slot counts as a mount even though the part authors none.
    @Nullable
    private static String inferObbJoint(PartAppearance part, @Nullable BaseVehicleData base) {
        if (!part.weapons().isEmpty()) {
            return "barrel";
        }
        if (!childCatalog(part, base).isEmpty()) {
            return "turret";
        }
        return null;
    }
    // One part obb -> its resolved box: the bone anchor is baked into the centre and the joint pivots
    // the OBB layer rotates about are attached (see ResolvedObb). An unknown joint keeps today's
    // behaviour (body-only) with a one-time warning.
    private static ResolvedObb resolvePartObb(PartAppearance part, ObbDef d, Vec3 anchor, int stationIndex,
            BaseVehicleData base) {
        String joint = d.joint() != null ? d.joint() : inferObbJoint(part, base);
        if (joint == null) {
            return ResolvedObb.plain(anchor.add(d.center()), d.size());
        }
        if (joint.equals("turret")) {
            return ResolvedObb.turretJoint(d, anchor, stationIndex);
        }
        if (joint.equals("barrel")) {
            double[] off = part.model() == null ? null : partBarrelOffset(part.model());
            if (off == null) {
                return ResolvedObb.turretJoint(d, anchor, stationIndex); // yaw-only (already warned)
            }
            // Model pivot -> vehicle-local blocks (same conversion as every other bone anchor).
            Vec3 barrelPivot = anchor.add(modelUnitsToLocal(off[0], off[1], off[2]));
            return ResolvedObb.barrelJoint(d, anchor, barrelPivot, stationIndex);
        }
        warnObbJointOnce("part/" + part.id() + "/" + joint, "Unknown obb 'bone':'" + joint + "' on part '"
                + part.id() + "' - the box follows the body only (accepted values: turret, barrel)");
        return ResolvedObb.plain(anchor.add(d.center()), d.size());
    }
    // Read a pack ASSET file (the base geo model) by resource location: every loaded pack's folder on
    // disk first (bundled packs are synced there at init), then the bundled classpath copy.
    // Public read for the client-side player-animation loader: an `assets/<namespace>/<path>` file out of the
    // loaded packs (disk first, then the bundled copy) - the same lookup every other pack asset uses.
    @Nullable
    public static byte[] readAsset(@Nullable ResourceLocation rl) {
        return rl == null ? null : readPackAsset(rl);
    }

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
        if (!o.has(key)) {
            return out;
        }
        if (!o.get(key).isJsonArray()) {
            packIssue("`" + key + "` in " + (o.has("id") ? o.get("id").getAsString() : "?")
                    + " must be an array of strings - ignored");
            return out;
        }
        for (JsonElement el : o.getAsJsonArray(key)) {
            if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
                out.add(el.getAsString());
            } else {
                packIssue("`" + key + "` in " + (o.has("id") ? o.get("id").getAsString() : "?")
                        + " contains a non-string entry - skipped");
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
    // Find a part by id when the map key is not its partType. Blueprints and keys written before a
    // part moved folders (the old `turret/m41hmg` -> `weapon/m41hmg` split) still carry the old key;
    // resolve() uses this so an existing saved vehicle keeps working instead of silently losing its gun.
    @Nullable
    public static PartAppearance findAttachmentById(String id) {
        init();
        if (id == null || id.isEmpty()) {
            return null;
        }
        for (Map<String, PartAppearance> byType : attachments.values()) {
            PartAppearance app = byType.get(id);
            if (app != null) {
                return app;
            }
        }
        return null;
    }
    // All loaded chassis, in pack load order (for the design desk chassis picker).
    public static List<BaseVehicleData> allBases() {
        init();
        return List.copyOf(baseVehicles.values());
    }
    // All parts belonging to a catalog tag (PartAppearance.tag() == tag), sorted by part id. Used by
    // the design desk to list the selectable parts of each part tag (the card grid order).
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
        result.sort(Comparator.comparing(PartAppearance::id));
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
    // The car-key recipe the lathe adds to every design. The lathe creates the bound key itself, so
    // the key is a material requirement instead of an item the player has to bring.
    public static List<Material> keyMaterials() {
        List<Material> out = new ArrayList<>();
        addMaterial(out, Items.REPEATER, 1);   // redstone repeater
        addMaterial(out, Items.IRON_INGOT, 1); // iron ingot
        return out;
    }
    // The crafting materials for one recipe list (a chassis or one part), merged per item and
    // multiplied by `multiplier`. Recipe entries look like "minecraft:iron_ingot 5".
    public static List<Material> recipeMaterials(List<String> recipe, int multiplier) {
        List<Material> out = new ArrayList<>();
        if (recipe != null) {
            for (String entry : recipe) {
                addMaterial(out, entry, multiplier);
            }
        }
        return out;
    }
    // The materials for one equipped part. A part's recipe describes ONE unit; the chassis catalog's
    // `number` (e.g. 4 for the m12's medium wheels) multiplies it - the same rule designMaterials uses.
    public static List<Material> partMaterials(BaseVehicleData base, PartAppearance app) {
        if (app == null) {
            return List.of();
        }
        int multiplier = 1;
        String tag = app.tag();
        if (base != null && tag != null) {
            AttachmentDef def = base.attachments().get(tag);
            if (def != null) {
                multiplier = Math.max(1, def.number());
            }
        }
        return recipeMaterials(app.recipe(), multiplier);
    }
    // The crafting materials for a design: the chassis recipe + each equipped part's recipe. The count
    // is summed per item, so two parts needing iron ingots report a single total.
    public static List<Material> designMaterials(String vehicleId, Map<String, String> parts) {
        List<Material> out = new ArrayList<>();
        ResolvedVehicle v = resolve(vehicleId, parts);
        if (v == null) {
            return out;
        }
        for (Material m : recipeMaterials(v.base().recipe(), 1)) {
            addMaterial(out, m.item(), m.count());
        }
        for (PartAppearance app : v.equippedParts().values()) {
            for (Material m : partMaterials(v.base(), app)) {
                addMaterial(out, m.item(), m.count());
            }
        }
        return out;
    }
    // Everything the lathe consumes for one design: the chassis + part recipes plus the car key recipe.
    // This is the aggregate list the lathe checks and consumes; the per-tab lists above are its
    // breakdown. The key's iron ingot merges with any iron the vehicle itself needs.
    public static List<Material> latheMaterials(String vehicleId, Map<String, String> parts) {
        List<Material> out = new ArrayList<>(designMaterials(vehicleId, parts));
        for (Material m : keyMaterials()) {
            addMaterial(out, m.item(), m.count());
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
            addMaterial(out, item, count);
        } catch (Exception ignored) {
            // unparseable recipe entry - skip
        }
    }
    private static void addMaterial(List<Material> out, Item item, int count) {
        if (item == null || item == Items.AIR || count <= 0) {
            return;
        }
        for (int i = 0; i < out.size(); i++) {
            if (out.get(i).item() == item) {
                out.set(i, new Material(item, out.get(i).count() + count));
                return;
            }
        }
        out.add(new Material(item, count));
    }
    // Resolve a vehicle: the chassis (base) + the equipped attachments (NBT `parts`). Returns null for
    // an unknown base id (the caller then renders a placeholder). hasPhysics is true when the chassis
    // declares a physics type this build implements ("vehicle_wheel" or "vehicle_track").
    // Incompatible attachment tags are skipped with a warning.
    //
    // The attachment model is a TREE: a chassis catalog tag is level 1, and a mounted part may bring
    // its own `attachments` catalog for level 2 (turret mount -> weapon). Parts are matched by their
    // `tag`, not by the map key, so old blueprints/keys whose key is the part's old folder still load
    // (findAttachmentById). A child whose parent is missing/conflicting is dropped with a warning.
    public static ResolvedVehicle resolve(String vehicleId, Map<String, String> parts) {
        init();
        BaseVehicleData base = getBase(vehicleId);
        if (base == null) {
            return null;
        }
        // Pass 1: every entry -> a part, regardless of whether its key is the current partType.
        Map<String, PartAppearance> resolved = new LinkedHashMap<>();
        if (parts != null) {
            for (Map.Entry<String, String> e : parts.entrySet()) {
                PartAppearance app = getAttachment(e.getKey(), e.getValue());
                if (app == null) {
                    app = findAttachmentById(e.getValue());
                }
                if (app == null) {
                    HaloOmniMotive.LOGGER.warn("Vehicle '{}': missing attachment {}:{}", vehicleId, e.getKey(), e.getValue());
                    continue;
                }
                resolved.put(e.getKey(), app);
            }
        }
        // Level 1 = the part is mounted in a CHASSIS slot. A design key names its slot, so the key is
        // tried first; older blueprints whose key was the part's folder/id fall back to matching the
        // part's tag against a matching chassis slot (see chassisSlotFor). Everything else must be a
        // child of a selected part whose catalog takes that part tag; otherwise it has no mount point.
        //
        // EXCEPTION: a slot's `cover.attachments` may name a slot that IS a chassis slot. While that
        // covering slot is occupied, its entry SHADOWS the chassis slot: the part mounts under the
        // covering slot instead (the m808's "extra seats" cover moves `light weapon` onto the chassis
        // stub `turret2_weapon`, so the chassis-level `light weapon` slot is not used in that build).
        // Without this a cover could never win over an always-present chassis slot and would be dead data.
        Set<String> shadowedTags = new LinkedHashSet<>();
        for (PartAppearance app : resolved.values()) {
            AttachmentDef slot = chassisSlotAccepting(app.tag(), base);
            if (slot != null) {
                shadowedTags.addAll(slot.coverAttachments().keySet());
            }
        }
        List<String> topKeys = new ArrayList<>();
        Map<String, String> parentOf = new LinkedHashMap<>();
        for (String key : resolved.keySet()) {
            PartAppearance app = resolved.get(key);
            // Explicit: the design key names a chassis slot that takes this part.
            AttachmentDef chassisSlot = base.attachments().get(key);
            if (chassisSlot != null && chassisSlot.accepts(app.tag()) && !shadowedTags.contains(key)) {
                topKeys.add(key);
                continue;
            }
            // Explicit: the design key names a CHILD slot of some equipped part that takes this part
            // (the m808 "light weapon1" slot under "extra seats") - resolved as a child below.
            if (childSlotNamed(key, app.tag(), resolved, base) != null) {
                continue;
            }
            // Legacy: the key is not a slot name, so classify by the part's tag.
            if (chassisSlotFor(key, app, base) != null && !shadowedTags.contains(app.tag())) {
                topKeys.add(key);
            }
        }
        for (String key : resolved.keySet()) {
            if (topKeys.contains(key)) {
                continue;
            }
            String parent = findParentKey(key, resolved, base);
            if (parent == null) {
                HaloOmniMotive.LOGGER.warn("Vehicle '{}': attachment {} (tag '{}') has no parent slot - skipped",
                        vehicleId, key, resolved.get(key).tag());
                continue;
            }
            parentOf.put(key, parent);
        }
        // Chassis slot conflicts remain a TOP-LEVEL rule (the chassis catalog describes slots). Child
        // catalogs can declare their own `incompatible` too, but they are judged against siblings only.
        Map<String, PartAppearance> candidates = new LinkedHashMap<>();
        for (String key : topKeys) {
            PartAppearance app = resolved.get(key);
            String tag = app.tag();
            AttachmentDef def = chassisSlotFor(key, app, base);
            if (isConflicting(app, def, tag, candidates, base)) {
                HaloOmniMotive.LOGGER.warn("Vehicle '{}': attachment {}:{} (tag '{}') conflicts with an equipped attachment - skipped",
                        vehicleId, key, app.id(), tag);
                continue;
            }
            candidates.put(key, app);
        }
        // Children are only equipped if their parent survived the slot-conflict pass. Walk the tree
        // from the selected top-level parts: a child whose parent is absent never reaches the set.
        for (boolean added = true; added; ) {
            added = false;
            for (Map.Entry<String, String> e : parentOf.entrySet()) {
                if (!candidates.containsKey(e.getKey()) && candidates.containsKey(e.getValue())) {
                    candidates.put(e.getKey(), resolved.get(e.getKey()));
                    added = true;
                }
            }
        }
        // Requirements are judged over the whole selected set (a child weapon can satisfy a mount's
        // requirement). Dropping a part can orphan a child, so the two rules run to a fixed point.
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Map.Entry<String, PartAppearance> e : new ArrayList<>(candidates.entrySet())) {
                if (!requirementSatisfied(e.getValue(), candidates.values())) {
                    HaloOmniMotive.LOGGER.warn(
                            "Vehicle '{}': attachment {}:{} (tag '{}') does not match its required counterpart - skipped",
                            vehicleId, e.getKey(), e.getValue().id(), e.getValue().tag());
                    candidates.remove(e.getKey());
                    changed = true;
                }
            }
            for (Map.Entry<String, String> e : parentOf.entrySet()) {
                if (!candidates.containsKey(e.getKey()) || candidates.containsKey(e.getValue())) {
                    continue;
                }
                candidates.remove(e.getKey());
                changed = true;
            }
        }
        // Stable tree order: each top-level part followed by its children (depth-first), so the render
        // layer, OBB list and weapon-mount list are deterministic regardless of the NBT map order.
        Map<String, List<String>> childrenOf = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : parentOf.entrySet()) {
            if (candidates.containsKey(e.getKey()) && candidates.containsKey(e.getValue())) {
                childrenOf.computeIfAbsent(e.getValue(), k -> new ArrayList<>()).add(e.getKey());
            }
        }
        List<String> ordered = new ArrayList<>();
        for (String key : topKeys) {
            if (candidates.containsKey(key)) {
                appendSubtree(key, childrenOf, ordered);
            }
        }
        Map<String, PartAppearance> equipped = new LinkedHashMap<>();
        Map<String, AttachmentBinding> bindings = new LinkedHashMap<>();
        for (String key : ordered) {
            PartAppearance app = candidates.get(key);
            String parentKey = parentOf.get(key);
            AttachmentDef def = defForKey(key, app, parentOf, resolved, base);
            equipped.put(key, app);
            // Clips/aim grants: chassis slot -> parent (mount) part -> this part -> slot `cover`, child
            // winning per field (see AnimationInfo). Never null (EMPTY = the old hardcoded behaviour).
            AnimationInfo anim = effectiveAnimationInfo(app, def, parentKey == null ? null : resolved.get(parentKey));
            bindings.put(key, parentKey == null
                    ? buildBinding(app, def, anim)
                    : buildChildBinding(app, def, parentKey,
                            chassisChildOffset(key, app, def, parentKey, parentOf, resolved, base), anim));
        }
        // Aggregate the survivors (nothing is added or removed past this point).
        Set<String> hiddenBones = new LinkedHashSet<>();
        double mass = base.mass();
        double health = base.health();
        double reliability = base.reliability();
        double tankSize = base.tankSize();
        double longitudinalFriction = 0.0, lateralFriction = 0.0, overcomingHeights = 0.0, maxFuelConsumption = 0.0;
        int startupTicks = 0;
        double wheelRadius = 0.0; // from the wheel part; 0 = none declared (Powertrain falls back)
        double turnRadiusMultiplier = 1.0;
        List<AccelPhase> phases = List.of();
        String fuel = "";
        Double lockTrigger = null, lockMax = null;
        List<StabilityNode> stability = List.of(); // electronic stability (off by default)
        boolean steerWithView = false;              // Halo-style look steering (off by default)
        EngineCurve engineCurve = null;             // drivetrain pieces, assembled into a Powertrain below
        Gearbox gearbox = null;
        TurboSpec turbo = null;
        for (String key : ordered) {
            PartAppearance app = candidates.get(key);
            AttachmentDef def = defForKey(key, app, parentOf, resolved, base);
            if (parentOf.get(key) == null && def != null) {
                // Base-model bones hidden by an occupied TOP-LEVEL slot ("appearance hide"): the union
                // over the slots, so a chassis with two mini-turret-like slots hides both windshields.
                hiddenBones.addAll(def.appearanceHide());
            }
            // Mass of a counted part (e.g. wheels) is per-unit x its catalog slot's `number`.
            mass += app.mass() * (def == null ? 1 : def.number());
            // A part's `health` is its OWN structural HP (see the armour model: it is what a hit on that
            // part's OBB spends), NOT a contribution to the vehicle's HP pool. Only the chassis `health`
            // makes up the hull's HP, so knocking parts out never changes how much hull there is.
            reliability += app.reliability();
            tankSize += app.tankSize();
            if (app.longitudinalFriction() > 0) {
                longitudinalFriction = app.longitudinalFriction();
            }
            if (app.lateralFriction() > 0) {
                lateralFriction = app.lateralFriction();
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
            if (app.steerWithView()) {
                steerWithView = true;
            }
        }
        // Defaults when the corresponding attachment isn't equipped.
        // Friction-model coefficients (docs/new-physics.md §14): authored `lateral friction` /
        // `longitudinal friction` win; absent lateral defaults to 1.0.
        // WHEELED tyres: friction ELLIPSE with lateralFriction (lateral, slightly larger by default) and
        // longitudinalFriction (longitudinal, default 0.8*lateral) as the two semi-axes. TRACKS:
        // longitudinal > lateral (default 1.6*lateral), kept as two independent caps so the left/right
        // drive differential can overcome the sideways friction moment and a dual-flow track vehicle can pivot.
        if (lateralFriction <= 0) {
            lateralFriction = 1.0;
        }
        if (longitudinalFriction <= 0) {
            boolean tracked = "vehicle_track".equalsIgnoreCase(base.physics());
            longitudinalFriction = lateralFriction * (tracked ? 1.6 : 0.8);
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
                if (HaloOmniMotive.LOGGER.isDebugEnabled()) {
                    HaloOmniMotive.LOGGER.debug("Vehicle '{}': drivetrain {}", vehicleId, candidate.describe());
                }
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
        boolean hasPhysics = "vehicle_wheel".equals(base.physics()) || "vehicle_track".equals(base.physics());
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
            obbs.add(ResolvedObb.plain(d.center(), d.size()).part(null, base.armor()));
        }
        // CHASSIS bones that aim with a station (a slot's `animation info` says `roll yaw`): bone name ->
        // station slot index. Filled while walking the top-level parts below; the renderer turns those
        // bones and the muzzle/camera math already reads the same station angles.
        Map<String, Integer> stationBones = new LinkedHashMap<>();
        for (String key : ordered) {
            PartAppearance app = candidates.get(key);
            AttachmentDef def = defForKey(key, app, parentOf, resolved, base);
            String parentKey = parentOf.get(key);
            if (parentKey == null) {
                addTopLevelObbs(obbs, app, def, base, key, stationBones);
            } else {
                addChildObbs(obbs, key, app, def, parentKey, parentOf, resolved, base);
            }
        }
        List<WeaponMount> weaponMounts = buildWeaponMounts(candidates, topKeys, childrenOf, parentOf, resolved, base, vehicleId);
        return new ResolvedVehicle(base, equipped, bindings, mass, health, reliability, tankSize,
                longitudinalFriction, lateralFriction, overcomingHeights, wheelRadius, phases, fuel, maxFuelConsumption,
                startupTicks, turnRadiusMultiplier, lockTriggerRatio, lockMaxRatio, stability, steerWithView, maxSpeed, hasPhysics,
                powertrain, List.copyOf(obbs), base.hitbox(), List.copyOf(hiddenBones), base.sound(), weaponMounts,
                Map.copyOf(stationBones));
    }

    // The CHASSIS bones a TOP-LEVEL slot binds (in order of preference: the slot's mount bone, then the
    // part's own fallback bones). Used only when the slot's `animation info` grants `roll yaw`, i.e. the
    // base geometry the gun is bolted to should turn with the station. A wheel-slot `bone` map is not a
    // single mount point, so it contributes nothing here.
    private static List<String> slotAimBones(@Nullable AttachmentDef def, PartAppearance app) {
        if (def != null && def.bone() != null && !def.bone().isEmpty()) {
            return List.of(def.bone());
        }
        if (def != null && def.wheelBones() != null) {
            return List.of();
        }
        return app == null ? List.of() : app.bones();
    }

    // The selected part whose effective child catalog (childCatalog: own slots + a chassis slot's
    // `cover.attachments`) takes `key`'s part, or null. Several equipped parts can take the same part
    // tag, so three rules break the tie (highest first):
    //   1. the slot NAMED `key` - a blueprint keys its parts by slot name, so an exact hit is the
    //      designer's own placement (the m808's "light weapon1" child slot vs its `light weapon` chassis
    //      slot: both take parts tagged `light weapon`, and only the key tells them apart);
    //   2. a slot the CHASSIS hands out via `cover.attachments` beats a part-authored child slot - the
    //      chassis is stating where that part goes on this vehicle;
    //   3. otherwise the DEEPEST candidate wins (an m808 with a heavy turret and a mini turret takes
    //      "light weapon" twice; the nested weapon is the one the player means), otherwise a child can
    //      silently attach to the wrong station and its OBB lands elsewhere.
    @Nullable
    private static String findParentKey(String key, Map<String, PartAppearance> resolved, BaseVehicleData base) {
        PartAppearance app = resolved.get(key);
        String tag = app == null ? null : app.tag();
        if (tag == null) {
            return null;
        }
        String best = null;
        int bestScore = Integer.MIN_VALUE;
        for (Map.Entry<String, PartAppearance> e : resolved.entrySet()) {
            if (e.getKey().equals(key)) {
                continue;
            }
            AttachmentDef slot = acceptingSlot(childCatalog(e.getValue(), base), tag, key);
            if (slot == null) {
                continue;
            }
            int score = (key.equals(slot.tag()) ? 2_000_000 : 0)
                    + (isCoverInjected(e.getValue(), base, tag) ? 1_000_000 : 0)
                    + attachmentDepth(e.getKey(), resolved, base, new HashSet<>());
            if (score > bestScore) {
                bestScore = score;
                best = e.getKey();
            }
        }
        return best;
    }
    // The entry of `catalog` that takes a part tagged `tag`: the slot NAMED `key` when it takes that tag
    // (the design's explicit placement), else the first slot that does.
    @Nullable
    private static AttachmentDef acceptingSlot(Map<String, AttachmentDef> catalog, String tag, String key) {
        AttachmentDef exact = catalog.get(key);
        if (exact != null && exact.accepts(tag)) {
            return exact;
        }
        for (AttachmentDef slot : catalog.values()) {
            if (slot.accepts(tag)) {
                return slot;
            }
        }
        return null;
    }
    // The slot NAMED `key` in some equipped part's effective catalog, when it takes a part tagged `tag`.
    @Nullable
    private static AttachmentDef childSlotNamed(String key, @Nullable String tag,
            Map<String, PartAppearance> resolved, BaseVehicleData base) {
        if (tag == null) {
            return null;
        }
        for (PartAppearance part : resolved.values()) {
            AttachmentDef slot = childCatalog(part, base).get(key);
            if (slot != null && slot.accepts(tag)) {
                return slot;
            }
        }
        return null;
    }
    // True when a slot taking parts tagged `partTag` is not authored by the part but handed to it by its
    // chassis slot's `cover.attachments` (see childCatalog). Such a slot outranks a part-authored one.
    private static boolean isCoverInjected(PartAppearance part, @Nullable BaseVehicleData base, String partTag) {
        AttachmentDef slot = chassisSlotAccepting(part.tag(), base);
        if (slot == null) {
            return false;
        }
        for (AttachmentDef injected : slot.coverAttachments().values()) {
            if (injected.accepts(partTag)) {
                return true;
            }
        }
        return false;
    }
    // Number of parent slots above `key`; 0 = a chassis top-level slot.
    private static int attachmentDepth(String key, Map<String, PartAppearance> resolved,
            BaseVehicleData base, Set<String> visiting) {
        PartAppearance app = resolved.get(key);
        if (app == null || app.tag() == null || !visiting.add(key)) {
            return 0;
        }
        if (base.attachments().containsKey(app.tag())) {
            visiting.remove(key);
            return 0;
        }
        int best = 0;
        for (Map.Entry<String, PartAppearance> e : resolved.entrySet()) {
            if (!e.getKey().equals(key)
                    && acceptingSlot(childCatalog(e.getValue(), base), app.tag(), key) != null) {
                best = Math.max(best, 1 + attachmentDepth(e.getKey(), resolved, base, visiting));
            }
        }
        visiting.remove(key);
        return best;
    }
    // The catalog entry that placed `key` in the tree: the chassis slot for a top-level part, or the
    // parent part's child slot for a nested one.
    //
    // A nested part's own catalog entry is looked up FIRST: a slot-level `cover.attachments` may hand
    // the parent a slot that should win over the chassis one, and then the cover's definition - not the
    // chassis one - is the mount point.
    @Nullable
    private static AttachmentDef defForKey(String key, PartAppearance app, Map<String, String> parentOf,
            Map<String, PartAppearance> resolved, BaseVehicleData base) {
        String tag = app.tag();
        if (tag == null) {
            return null;
        }
        String parentKey = parentOf.get(key);
        if (parentKey != null) {
            PartAppearance parent = resolved.get(parentKey);
            AttachmentDef child = parent == null ? null
                    : acceptingSlot(childCatalog(parent, base), tag, key);
            if (child != null) {
                return child;
            }
        }
        return chassisSlotFor(key, app, base);
    }
    private static void appendSubtree(String key, Map<String, List<String>> childrenOf, List<String> out) {
        out.add(key);
        for (String child : childrenOf.getOrDefault(key, List.of())) {
            appendSubtree(child, childrenOf, out);
        }
    }
    // A CHILD part renders inside its parent's model: its `bones` name bones in the PARENT PART's geo
    // (a turret's "barrel"), not the chassis. The render layer uses `parentKey` to nest it under the
    // parent's pose, and applies the inherited yaw/pitch on the way. `chassisBoneOffset` is the
    // exception: the parent model has no such bone, so the slot points at a CHASSIS bone and the render
    // layer has to walk from the parent's mount point to it (see the field's javadoc).
    private static AttachmentBinding buildChildBinding(PartAppearance app, @Nullable AttachmentDef def,
            String parentKey, @Nullable Vec3 chassisBoneOffset, AnimationInfo animationInfo) {
        List<String> bones;
        if (def != null && def.wheelBones() != null) {
            bones = def.wheelBones().values().stream().flatMap(List::stream)
                    .filter(s -> !s.isEmpty()).distinct().toList();
        } else if (def != null && def.bone() != null && !def.bone().isEmpty()) {
            bones = List.of(def.bone());
        } else {
            bones = app.bones();
        }
        boolean visible = def == null || def.visibility();
        return new AttachmentBinding(bones, List.of(), null, visible,
                def == null ? List.of() : def.appearanceCover(),
                def == null ? List.of() : def.appearanceHide(),
                parentKey, animationInfo, def == null ? 0.0 : def.terrainAdaptation(), chassisBoneOffset);
    }
    // Vehicle-local offset from the parent part's mount point to a CHILD slot's bone, for the render
    // layer, when that bone is NOT in the parent part's model (a `cover.attachments` slot naming a
    // chassis bone, e.g. the m808's `turret2_weapon`). Null in the normal case (the bone is in the
    // parent's geo, which the render layer reads directly), and when the bone cannot be resolved at all.
    @Nullable
    private static Vec3 chassisChildOffset(String key, PartAppearance app, @Nullable AttachmentDef def,
            String parentKey, Map<String, String> parentOf, Map<String, PartAppearance> resolved,
            BaseVehicleData base) {
        PartAppearance parent = resolved.get(parentKey);
        if (parent == null) {
            return null;
        }
        String bone = def != null && def.bone() != null && !def.bone().isEmpty()
                ? def.bone() : (app.bones().isEmpty() ? null : app.bones().get(0));
        if (bone == null || partBoneOffset(parent.model(), bone, base) != null) {
            return null; // the parent's own model carries that bone - the render layer finds it there
        }
        Vec3 chassis = chassisBoneAnchor(bone, base);
        if (chassis == null) {
            return null;
        }
        return chassis.subtract(partBindingAnchor(parentKey, parent, parentOf, resolved, base));
    }
    private static void addTopLevelObbs(List<ResolvedObb> obbs, PartAppearance app, @Nullable AttachmentDef def,
            BaseVehicleData base, String key, Map<String, Integer> stationBones) {
        // A top-level part IS its own station: its slot index names the aim state its boxes follow.
        int stationIndex = def == null ? 0 : def.index();
        // CHASSIS bones that aim with this station: the SLOT's own `animation info` says `roll yaw`.
        // Slot-level only, on purpose: the part's own block describes ITS model, and honouring it here
        // would double-rotate a turret that already aims itself. This is the case the field exists for -
        // a part with no visible model (the m808's seat rack, the m274's mini turret) whose GUN is bolted
        // to base geometry, so the base geometry is the only thing that can turn.
        AnimationInfo slotAnim = def == null ? null : def.animationInfo();
        if (slotAnim != null && Boolean.TRUE.equals(slotAnim.yawGrant())
                && (app.model() == null || !def.visibility())) {
            for (String bone : slotAimBones(def, app)) {
                stationBones.putIfAbsent(bone, stationIndex);
            }
        }
        // WHEELS / TRACKS are made of independent units (one tire per bone, one segment per box), each with
        // its own HP: losing one degrades grip / steering / per-side drive instead of the part dying as a
        // whole (see ObbUnit and VehicleWheelEntity.updateDriveIntegrity).
        ObbUnit.Kind unitKind = unitKindOf(app, def);
        // Running per-slot counter so a box's unit key is stable on every side (`partKey#n`).
        int[] unitIndex = {0};
        List<ObbDef> partObbs = app.obbs();
        if (!partObbs.isEmpty()) {
            List<BoneAnchor> anchors = slotBoneAnchors(app, def, base);
            for (BoneAnchor anchor : anchors) {
                ObbUnit.Kind kind = anchor.steering() ? ObbUnit.Kind.STEERING_WHEEL : unitKind;
                for (ObbDef d : partObbs) {
                    ResolvedObb box = resolvePartObb(app, d, anchor.anchor(), stationIndex, base)
                            .part(key, app.armor());
                    obbs.add(withUnit(box, app, d, kind, key, unitIndex, anchor.anchor(), anchor.bone()));
                }
            }
        } else if (def != null) {
            // Slot-level OBBs are authored in vehicle-local space, but they belong to the part mounted in
            // the slot and should follow that part's joint automatically. `bone` is optional: weapons get
            // the barrel (yaw+pitch), mounts get the turret ring (yaw), static parts stay body-only.
            String inferred = inferObbJoint(app, base);
            List<Vec3> anchors = boneAnchors(app, def, base);
            for (ObbDef d : def.obbs()) {
                String joint = d.joint() != null ? d.joint() : inferred;
                if (joint == null || anchors.isEmpty()) {
                    ResolvedObb box = ResolvedObb.plain(d.center(), d.size()).part(key, app.armor());
                    obbs.add(withUnit(box, app, d, unitKind, key, unitIndex, d.center(), null));
                    continue;
                }
                Vec3 anchor = anchors.get(0);
                // The authored centre of a SLOT-level box is already vehicle-local (see the comment above),
                // so only the PIVOT comes from the bone. Adding the anchor to the centre as well (what
                // turretJoint/barrelJoint do, for PART and CHILD boxes which really are bone-relative)
                // pushed the m808's `extra seats` box a whole turret2 height above the ring.
                ResolvedObb box;
                if (joint.equals("turret")) {
                    box = new ResolvedObb(d.center(), d.size(), anchor, null, stationIndex, key, app.armor(), null);
                } else if (joint.equals("barrel")) {
                    double[] off = app.model() == null ? null : partBarrelOffset(app.model());
                    Vec3 barrelPivot = off == null ? null : anchor.add(modelUnitsToLocal(off[0], off[1], off[2]));
                    box = new ResolvedObb(d.center(), d.size(), anchor, barrelPivot, stationIndex, key,
                            app.armor(), null);
                } else {
                    warnObbJointOnce("chassis-slot/" + base.id() + "/" + def.tag() + "/" + joint,
                            "Unknown obb 'bone':'" + joint + "' on chassis slot '" + def.tag()
                                    + "' of '" + base.id() + "' - the box follows the body only");
                    box = ResolvedObb.plain(d.center(), d.size()).part(key, app.armor());
                }
                obbs.add(withUnit(box, app, d, unitKind, key, unitIndex, d.center(), null));
            }
        }
    }
    // Attach the ARMOUR UNIT this box represents, when the part is a wheel/track (or the box authored its
    // own `health`). The unit's HP is its own `health`, else the part's; its armour is its own `av`, else
    // NaN so the part's per-face `armor` block applies. `signedCenter` only decides which SIDE a track
    // segment is on: the vehicle-local +x axis points to the vehicle's LEFT.
    private static ResolvedObb withUnit(ResolvedObb box, PartAppearance app, ObbDef d, @Nullable ObbUnit.Kind kind,
            String partKey, int[] unitIndex, Vec3 signedCenter, @Nullable String bone) {
        boolean unitPart = kind != null || d.health() > 0.0;
        if (!unitPart) {
            return box;
        }
        ObbUnit.Kind resolvedKind = kind != null ? kind : ObbUnit.Kind.WHEEL;
        double health = d.health() > 0.0 ? d.health() : Math.max(1.0, app.health());
        ObbUnit unit = new ObbUnit(partKey + "#" + unitIndex[0], health, d.av(), resolvedKind,
                signedCenter.x > 0.0, bone);
        unitIndex[0]++;
        return box.unit(unit);
    }
    // Which armour unit this slot's part is made of: a wheel/track part is split into one unit per box,
    // everything else keeps a single part-wide HP pool (null).
    @Nullable
    private static ObbUnit.Kind unitKindOf(PartAppearance app, @Nullable AttachmentDef def) {
        String type = app.partType() + " " + app.tag();
        if (def != null) {
            type += " " + def.tag();
        }
        ObbUnit.Kind byName = ObbUnit.kindByName(type);
        if (byName != null) {
            return byName;
        }
        return app.wheelRadius() > 0.0 ? ObbUnit.Kind.WHEEL : null;
    }
    // One binding bone of a slot, with the meaning the slot's `bone` map key gives it: the m12 declares
    // "left front steering wheel"/"right front steering wheel", which is what makes those tires count for
    // STEERING and not only for grip.
    private record BoneAnchor(Vec3 anchor, boolean steering, @Nullable String bone) {
    }
    private static List<BoneAnchor> slotBoneAnchors(PartAppearance part, @Nullable AttachmentDef def,
            BaseVehicleData base) {
        List<BoneAnchor> out = new ArrayList<>();
        if (def != null && def.wheelBones() != null) {
            Map<String, double[]> pivots = baseModelBonePivots(base);
            for (Map.Entry<String, List<String>> e : def.wheelBones().entrySet()) {
                boolean steering = e.getKey().toLowerCase(java.util.Locale.ROOT).contains("steer");
                for (String name : e.getValue()) {
                    if (name.isEmpty()) {
                        continue;
                    }
                    double[] p = pivots.get(name);
                    out.add(new BoneAnchor(p == null ? Vec3.ZERO : modelUnitsToLocal(p[0], p[1], p[2]), steering,
                            name));
                }
            }
        }
        if (!out.isEmpty()) {
            return out;
        }
        for (Vec3 anchor : boneAnchors(part, def, base)) {
            out.add(new BoneAnchor(anchor, false, null));
        }
        return out;
    }
    // A weapon child's boxes are authored around the bone it binds to in its PARENT PART's model (the
    // turret's "barrel", the cannon's "axial_barrel"), so the anchor is that bone's pivot, not a
    // chassis bone. Yaw orbits the turret ring (the station anchor) and pitch orbits the PARENT's
    // binding pivot - chassis -> turret ring -> parent barrel.
    private static void addChildObbs(List<ResolvedObb> obbs, String key, PartAppearance app,
            @Nullable AttachmentDef def, String parentKey, Map<String, String> parentOf,
            Map<String, PartAppearance> resolved, BaseVehicleData base) {
        List<ObbDef> partObbs = app.obbs();
        if (partObbs.isEmpty()) {
            return; // a child without its own boxes adds nothing (the slot-level box would be ambiguous)
        }
        // Yaw orbits the station's turret ring. Walking the parent chain is required for nested
        // weapons: xm250 under m808can must not anchor at the vehicle origin.
        Vec3 parentAnchor = stationAnchor(key, parentOf, resolved, base);
        Vec3 childAnchor = partBindingAnchor(key, app, parentOf, resolved, base);
        // Pitch pivot: VehiclePartLayer.renderChild applies the barrel pitch ONCE per station, on the
        // POSE STACK, right after translating to the binding bone of the FIRST layer under the station -
        // so every part of that subtree (this box included) rotates about that bone, not about a bone
        // inside its own model (a child's clip is driven with aim 0/0 and never pitches). A direct child
        // of the station therefore pitches about its own binding pivot; a grandchild (xm250) about its
        // parent's. Pitching the xm250 box about its own binding bone left it level while the drawn
        // marker rose from the cannon's muzzle.
        String pitchKey = pitchAncestorKey(key, parentOf);
        Vec3 pitchPivot = resolved.get(pitchKey) == null
                ? childAnchor
                : partBindingAnchor(pitchKey, resolved.get(pitchKey), parentOf, resolved, base);
        // The station this child belongs to = the topmost ancestor's chassis slot; its `index` is the aim
        // state the box has to follow (each station aims on its own).
        int stationIndex = stationSlotIndex(key, parentOf, resolved, base);
        for (ObbDef d : partObbs) {
            Vec3 center = childAnchor.add(d.center());
            String joint = d.joint() != null ? d.joint() : inferObbJoint(app, base);
            if (joint == null) {
                obbs.add(ResolvedObb.plain(center, d.size()).part(key, app.armor()));
            } else if (joint.equals("turret")) {
                obbs.add(new ResolvedObb(center, d.size(), parentAnchor, null, stationIndex, key, app.armor(), null));
            } else if (joint.equals("barrel")) {
                obbs.add(new ResolvedObb(center, d.size(), parentAnchor, pitchPivot, stationIndex, key, app.armor(), null));
            } else {
                warnObbJointOnce("child/" + app.id() + "/" + joint, "Unknown obb 'bone':'" + joint
                        + "' on child part '" + app.id() + "' - the box follows the body only");
                obbs.add(ResolvedObb.plain(center, d.size()).part(key, app.armor()));
            }
        }
    }
    // The part that owns this child's pitch rotation: the FIRST layer under the weapon station. Walk up
    // while the current part still has a parent that is itself a child (i.e. not the station's top
    // part); the first layer's binding bone is the pivot VehiclePartLayer.renderChild pitches about.
    private static String pitchAncestorKey(String key, Map<String, String> parentOf) {
        String current = key;
        while (true) {
            String parent = parentOf.get(current);
            if (parent == null || parentOf.get(parent) == null) {
                return current; // `current` is a first layer under the station (or unparented)
            }
            current = parent;
        }
    }
    // Resolve every weapon station, walking chassis slot -> mount -> child weapon. Traverse/view/
    // muzzle/crosshair are merged per FIELD with child-wins semantics (TurretTraverse.merge), which is
    // the documented "deepest layer wins" rule. A station without a gun still exists (an empty turret
    // can traverse), but `armed()` is false so seats do not reserve the fire key for it.
    // One station per slot `index` (see the merge below): the index is the GUNNER, not the slot.
    private static List<WeaponMount> buildWeaponMounts(Map<String, PartAppearance> candidates,
            List<String> topKeys, Map<String, List<String>> childrenOf, Map<String, String> parentOf,
            Map<String, PartAppearance> resolved, BaseVehicleData base, String vehicleId) {
        List<WeaponMount> out = new ArrayList<>();
        Map<Integer, WeaponMount> byIndex = new LinkedHashMap<>();
        for (String topKey : topKeys) {
            PartAppearance mount = candidates.get(topKey);
            if (mount == null || (childCatalog(mount, base).isEmpty() && mount.weapons().isEmpty())) {
                continue;
            }
            AttachmentDef topDef = defForKey(topKey, mount, parentOf, resolved, base);
            int slotIndex = topDef == null ? 0 : topDef.index();
            // Chassis slot -> mount -> weapon: the mount's own spec is the middle layer, not the base
            // slot's. A weapon child then overrides only the fields it actually authored. A slot with
            // `keep view` refuses that part's `view` (the parent camera rig stays in force).
            TurretTraverse traverse = TurretTraverse.merge(topDef == null ? null : topDef.traverse(), mount.traverse());
            // Weird-looking but deliberate: an animation layer is merged with the SAME precedence as
            // traverse/view - the slot's block is the outermost layer, yet a part's own block outranks it
            // (effectiveAnimationInfo applies part over slot). The `cover` block of a slot is the strongest
            // layer of its own level and is handled by effectiveAnimationInfo.
            AnimationInfo animation = effectiveAnimationInfo(mount, topDef, null);
            boolean topKeepView = topDef != null && topDef.keepView();
            JsonObject viewJson = topKeepView ? null : mount.viewJson();
            TurretView view = topKeepView ? null : mount.view();
            TurretView muzzle = mount.muzzle();
            ResourceLocation crosshair = mount.crosshair();
            ResourceLocation centerDot = mount.crosshairCenterDot();
            CrosshairDef crosshairDef = mount.crosshairDef();
            if (topDef != null) {
                traverse = TurretTraverse.merge(traverse, topDef.coverTraverse());
                if (topDef.coverView() != null) {
                    viewJson = mergeViewJson(viewJson, topDef.coverView());
                    view = parseTurretView(viewJson);
                }
            }
            PartAppearance weaponPart = null;
            List<WeaponEntry> entries = new ArrayList<>();
            for (WeaponDef weapon : mount.weapons()) {
                entries.add(new WeaponEntry(weapon, mount, view, muzzle, crosshair, centerDot, crosshairDef,
                        traverse, animation));
                if (weaponPart == null) {
                    weaponPart = mount;
                }
            }
            String currentKey = topKey;
            // Walk the whole chain and CONCATENATE every layer's weapons (a heavy turret, its m808
            // turret and a light turret all live under the same station index). Each child inherits
            // the parent's view/muzzle/crosshair/traverse/animation field by field unless it authors its own.
            while (true) {
                String childKey = null;
                for (String key : childrenOf.getOrDefault(currentKey, List.of())) {
                    if (candidates.containsKey(key)) {
                        childKey = key;
                        break;
                    }
                }
                if (childKey == null) {
                    break;
                }
                PartAppearance child = candidates.get(childKey);
                AttachmentDef childDef = defForKey(childKey, child, parentOf, resolved, base);
                traverse = TurretTraverse.merge(traverse, child.traverse());
                animation = effectiveAnimationInfo(child, childDef, candidates.get(currentKey));
                boolean childKeepView = childDef != null && childDef.keepView();
                if (!childKeepView) {
                    if (child.viewJson() != null) {
                        viewJson = mergeViewJson(viewJson, child.viewJson());
                        view = parseTurretView(viewJson);
                    } else if (child.view() != null && viewJson == null) {
                        view = child.view();
                    }
                }
                if (child.muzzle() != null) {
                    muzzle = child.muzzle();
                }
                if (child.crosshair() != null) {
                    crosshair = child.crosshair();
                }
                if (child.crosshairCenterDot() != null) {
                    centerDot = child.crosshairCenterDot();
                }
                if (child.crosshairDef() != null) {
                    crosshairDef = child.crosshairDef();
                }
                if (childDef != null) {
                    // Slot `cover` is the strongest layer: it forces the mounted part's view and traverse.
                    traverse = TurretTraverse.merge(traverse, childDef.coverTraverse());
                    if (childDef.coverView() != null) {
                        viewJson = mergeViewJson(viewJson, childDef.coverView());
                        view = parseTurretView(viewJson);
                    }
                }
                for (WeaponDef weapon : child.weapons()) {
                    entries.add(new WeaponEntry(weapon, child, view, muzzle, crosshair, centerDot, crosshairDef,
                        traverse,
                            animation));
                    if (weaponPart == null) {
                        weaponPart = child;
                    }
                }
                currentKey = childKey;
            }
            List<WeaponDef> weapons = entries.stream().map(WeaponEntry::weapon).toList();
            if (weapons.isEmpty()) {
                HaloOmniMotive.LOGGER.debug("Vehicle '{}': mount '{}' (slot {}) carries no weapon", vehicleId,
                        mount.id(), slotIndex);
            }
            // ONE station per mount, keyed by its OWN slot `index`. Stations are independent: their own
            // aim state, traverse, heat/spin and camera rig. Two mounts that happen to share an index
            // would answer the same gunner + trigger, so the data gives each mount its own index (the
            // m808's "extra seats" uses index 1 for the mini-turret light weapon). Wrapping several
            // mounts into one list (the old behaviour) made the light weapon share the main gun's aim,
            // which dragged the main turret around at the light weapon's ±120° limits.
            WeaponMount station = new WeaponMount(slotIndex, topKey, mount, weaponPart, traverse, animation, view,
                    muzzle, crosshair, centerDot, crosshairDef, List.copyOf(weapons), List.copyOf(entries), List.of(topKey));
            out.add(station);
            if (byIndex.put(slotIndex, station) != null) {
                HaloOmniMotive.LOGGER.warn(
                        "Vehicle '{}': two mounts share slot index {} ('{}' and an earlier one) - both exist, "
                                + "but one seat can only drive one station. Give one of them its own `index`.",
                        vehicleId, slotIndex, topKey);
            }
        }
        return List.copyOf(out);
    }
    // Deep-merge a child `view` onto the parent's: child keys win, parent keys fill the gaps. Nested
    // objects (first/third-person offset, screen cover, sound) merge recursively; arrays/scalars replace.
    private static JsonObject mergeViewJson(JsonObject parent, JsonObject child) {
        if (parent == null) {
            return child == null ? null : child.deepCopy();
        }
        JsonObject out = parent.deepCopy();
        if (child == null) {
            return out;
        }
        for (Map.Entry<String, JsonElement> e : child.entrySet()) {
            if (out.has(e.getKey()) && out.get(e.getKey()).isJsonObject() && e.getValue().isJsonObject()) {
                out.add(e.getKey(), mergeViewJson(out.getAsJsonObject(e.getKey()),
                        e.getValue().getAsJsonObject()));
            } else {
                out.add(e.getKey(), e.getValue().deepCopy());
            }
        }
        return out;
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
    private static AttachmentBinding buildBinding(PartAppearance app, AttachmentDef def, AnimationInfo animationInfo) {
        List<String> cover = def == null ? List.of() : def.appearanceCover();
        List<String> hide = def == null ? List.of() : def.appearanceHide();
        if (def != null) {
            if (def.wheelBones() != null) {
                List<String> bones = def.wheelBones().values().stream().flatMap(List::stream)
                        .filter(s -> !s.isEmpty()).distinct().toList();
                List<String> mirror = def.wheelBones().entrySet().stream()
                        .filter(e -> e.getKey().startsWith("left"))
                        .flatMap(e -> e.getValue().stream())
                        .filter(s -> !s.isEmpty()).distinct().toList();
                return new AttachmentBinding(bones, mirror, def.wheelBones(), def.visibility(), cover, hide, null,
                animationInfo, def.terrainAdaptation(), null);
            }
            // A slot with a named mount bone renders the part model there.
            if (def.bone() != null && !def.bone().isEmpty()) {
                return new AttachmentBinding(List.of(def.bone()), List.of(), null, def.visibility(), cover, hide, null,
                animationInfo, 0.0, null);
            }
        }
        // No mount bone for this tag in the catalog. The part may still bring its own bones (a part with a
        // model but no catalog entry), and the cover/hide lists STILL apply - they name BASE-model bones, so
        // they are the chassis's business, not the part's. That case is not exotic: a slot whose whole
        // appearance IS the base model (the m274's mini turret, whose part has no model at all and whose
        // `appearance cover` names the turret shell to show) has no mount bone by definition, and losing the
        // cover here would leave the slot with nothing to render and nothing hidden.
        boolean visible = def == null || def.visibility();
        return new AttachmentBinding(app.bones(), app.mirrorBones(), null, visible, cover, hide, null,
                animationInfo, 0.0, null);
    }
}
