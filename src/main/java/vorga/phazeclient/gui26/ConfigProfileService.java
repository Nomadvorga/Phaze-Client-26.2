package vorga.phazeclient.gui26;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.Base64;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.nio.charset.StandardCharsets;

/** Real local config profiles replacing the old static demo list. */
public final class ConfigProfileService {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path DIRECTORY = FabricLoader.getInstance().getConfigDir().resolve("phazeclient").resolve("profiles");
    private static final Path ACTIVE_FILE = DIRECTORY.resolve(".active");
    private static final Path LEGACY_DIRECTORY = FabricLoader.getInstance().getGameDir().resolve("Phaze").resolve("configs");
    private static final Path LEGACY_ACTIVE_FILE = FabricLoader.getInstance().getGameDir().resolve("Phaze")
            .resolve("files").resolve("current_config.json");
    private static volatile String active = "default";
    private static String lastSnapshot;
    private static long pendingSince;
    private static boolean initialized;

    private ConfigProfileService() { }

    public static List<String> list() {
        Set<String> found = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        try {
            Files.createDirectories(DIRECTORY);
            Files.createDirectories(LEGACY_DIRECTORY);
            try (var stream = Files.list(DIRECTORY)) {
                stream.filter(path -> path.getFileName().toString().endsWith(".json"))
                        .map(path -> path.getFileName().toString().replaceFirst("\\.json$", ""))
                        .forEach(found::add);
            }
            try (var stream = Files.list(LEGACY_DIRECTORY)) {
                stream.filter(path -> path.getFileName().toString().endsWith(".Phaze"))
                        .map(path -> path.getFileName().toString().replaceFirst("\\.Phaze$", ""))
                        .forEach(found::add);
            }
        } catch (Exception ignored) {
            found.add("default");
        }
        List<String> names = new ArrayList<>();
        found.stream().filter(name -> name.equalsIgnoreCase("default")).findFirst().ifPresent(names::add);
        found.stream().filter(name -> !name.equalsIgnoreCase("default")).forEach(names::add);
        if (names.isEmpty()) names.add("default");
        return List.copyOf(names);
    }

    public static String active() {
        return active;
    }

    /** Initializes the profile store after PhazeRuntime has loaded its legacy config. */
    public static synchronized void initialize() {
        if (initialized) return;
        try {
            Files.createDirectories(DIRECTORY);
            Files.createDirectories(LEGACY_DIRECTORY);
            Path defaultFile = DIRECTORY.resolve("default.json");
            if (!Files.isRegularFile(defaultFile) && !Files.isRegularFile(legacyFile("default"))) {
                writeProfile("default", PhazeRuntime.snapshot());
            }
            String requested = readActiveName();
            String name = safeName(requested);
            if (name.isEmpty() || !profileExists(name)) name = "default";
            active = name;
            load(name);
            lastSnapshot = snapshotString();
            initialized = true;
        } catch (Exception ignored) {
            initialized = true;
            lastSnapshot = snapshotString();
        }
    }

    /** Debounced persistence for the currently selected profile. */
    public static synchronized void tick() {
        if (!initialized) return;
        String current = snapshotString();
        if (!current.equals(lastSnapshot)) {
            lastSnapshot = current;
            pendingSince = System.nanoTime();
        }
        if (pendingSince != 0L && System.nanoTime() - pendingSince >= 500_000_000L) {
            if (writeProfile(active, PhazeRuntime.snapshot())) {
                pendingSince = 0L;
                writeActiveName();
            }
        }
    }

    public static synchronized void saveActive() {
        initialize();
        if (writeProfile(active, PhazeRuntime.snapshot())) {
            lastSnapshot = snapshotString();
            pendingSince = 0L;
            writeActiveName();
        }
    }

    public static boolean save(String rawName) {
        String name = safeName(rawName);
        if (name.isEmpty()) return false;
        try {
            Files.createDirectories(DIRECTORY);
            Files.createDirectories(LEGACY_DIRECTORY);
            if (!writeProfile(name, PhazeRuntime.snapshot())) return false;
            active = name;
            lastSnapshot = snapshotString();
            pendingSince = 0L;
            writeActiveName();
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static boolean load(String rawName) {
        String name = safeName(rawName);
        if (name.isEmpty()) return false;
        Path file = profileFile(name);
        if (file == null) return false;
        if (initialized && !active.equalsIgnoreCase(name)) {
            // Persist the outgoing profile before resetting/applying the next
            // one. This closes the short window where a change made less than
            // the debounce ago used to disappear on an immediate switch.
            saveActive();
        }
        try {
            JsonObject root = readWithBackup(file);
            if (root == null) return false;
            PhazeRuntime.applySnapshot(LegacyConfigCodec.toSnapshot(root));
            active = name;
            lastSnapshot = snapshotString();
            pendingSince = 0L;
            writeActiveName();
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static boolean delete(String rawName) {
        String name = safeName(rawName);
        if (name.isEmpty()) return false;
        try {
            boolean wasActive = active.equalsIgnoreCase(name);
            boolean deleted = Files.deleteIfExists(DIRECTORY.resolve(name + ".json"));
            deleted |= Files.deleteIfExists(legacyFile(name));
            Files.deleteIfExists(DIRECTORY.resolve(name + ".json.bak"));
            Path legacy = legacyFile(name);
            Files.deleteIfExists(legacy.resolveSibling(legacy.getFileName() + ".bak"));
            if (wasActive) {
                String fallback = profileExists("default") && !name.equalsIgnoreCase("default") ? "default" : null;
                if (fallback == null) {
                    for (String candidate : list()) {
                        if (!candidate.equalsIgnoreCase(name) && profileExists(candidate)) {
                            fallback = candidate;
                            break;
                        }
                    }
                }
                if (fallback != null) {
                    active = fallback; // prevent load() from re-saving the deleted outgoing profile
                    load(fallback);
                } else {
                    active = "default";
                    PhazeRuntime.applySnapshot(new JsonObject());
                    writeProfile(active, PhazeRuntime.snapshot());
                    lastSnapshot = snapshotString();
                    pendingSince = 0L;
                }
            }
            writeActiveName();
            return deleted;
        } catch (Exception ignored) { return false; }
    }

    public static String exportShare() {
        return encodeSnapshot(PhazeRuntime.snapshot());
    }

    /** Exports a named profile without activating or mutating it. */
    public static String exportShare(String rawName) {
        String name = safeName(rawName);
        if (name.isEmpty()) return null;
        if (name.equalsIgnoreCase(active)) return exportShare();
        Path file = profileFile(name);
        if (file == null) return null;
        try {
            JsonObject stored = readWithBackup(file);
            return stored == null ? null : encodeSnapshot(LegacyConfigCodec.toSnapshot(stored));
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String encodeSnapshot(JsonObject snapshot) {
        try {
            byte[] json = GSON.toJson(LegacyConfigCodec.fromSnapshot(snapshot)).getBytes(StandardCharsets.UTF_8);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(output)) { gzip.write(json); }
            return "PHAZE1:" + Base64.getEncoder().withoutPadding().encodeToString(output.toByteArray());
        } catch (Exception ignored) { return null; }
    }

    public static String importShare(String share, String preferredName) {
        if (share == null) return null;
        String trimmed = share.trim();
        if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length() > 1)
            trimmed = trimmed.substring(1, trimmed.length() - 1);
        if (!trimmed.startsWith("PHAZE1:")) return null;
        try {
            byte[] compressed = Base64.getDecoder().decode(trimmed.substring(7));
            byte[] raw;
            try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
                raw = gzip.readAllBytes();
            }
            JsonObject stored = GSON.fromJson(new String(raw, StandardCharsets.UTF_8), JsonObject.class);
            if (stored == null) return null;
            JsonObject root = LegacyConfigCodec.toSnapshot(stored);
            String base = safeName(preferredName);
            if (base.isEmpty() || base.equalsIgnoreCase("default")) base = "imported";
            java.util.Set<String> existing = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            existing.addAll(list());
            String name = base;
            for (int suffix = 1; existing.contains(name); suffix++) name = base + '_' + suffix;
            // Importing activates the new profile. Persist the outgoing one
            // before applying the imported snapshot, exactly like a normal
            // profile switch; otherwise edits made inside the 500 ms debounce
            // window are silently overwritten by the imported state.
            saveActive();
            PhazeRuntime.applySnapshot(root);
            return save(name) ? name : null;
        } catch (Exception ignored) { return null; }
    }

    private static String safeName(String raw) {
        if (raw == null) return "";
        return raw.trim().replaceAll("[^a-zA-Z0-9._-]+", "-").replaceAll("^-+|-+$", "");
    }

    private static String snapshotString() {
        return GSON.toJson(PhazeRuntime.snapshot());
    }

    private static boolean writeSnapshot(Path target, JsonObject snapshot) {
        try {
            Files.createDirectories(target.getParent());
            Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                GSON.toJson(snapshot, writer);
            }
            Path backup = target.resolveSibling(target.getFileName() + ".bak");
            if (Files.isRegularFile(target)) {
                try { Files.move(target, backup, StandardCopyOption.REPLACE_EXISTING); }
                catch (Exception ignored) { }
            }
            try {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static void writeActiveName() {
        try {
            Files.createDirectories(DIRECTORY);
            Files.writeString(ACTIVE_FILE, active, StandardCharsets.UTF_8);
            Files.createDirectories(LEGACY_ACTIVE_FILE.getParent());
            JsonObject legacy = new JsonObject();
            legacy.addProperty("current_config", active);
            try (Writer writer = Files.newBufferedWriter(LEGACY_ACTIVE_FILE, StandardCharsets.UTF_8)) {
                GSON.toJson(legacy, writer);
            }
        } catch (Exception ignored) { }
    }

    private static boolean writeProfile(String name, JsonObject snapshot) {
        boolean current = writeSnapshot(DIRECTORY.resolve(name + ".json"), snapshot);
        boolean legacy = writeSnapshot(legacyFile(name), LegacyConfigCodec.fromSnapshot(snapshot));
        return current || legacy;
    }

    private static Path legacyFile(String name) {
        return LEGACY_DIRECTORY.resolve(name + ".Phaze");
    }

    private static boolean profileExists(String name) {
        return Files.isRegularFile(DIRECTORY.resolve(name + ".json")) || Files.isRegularFile(legacyFile(name));
    }

    private static Path profileFile(String name) {
        Path current = DIRECTORY.resolve(name + ".json");
        Path legacy = legacyFile(name);
        boolean hasCurrent = Files.isRegularFile(current);
        boolean hasLegacy = Files.isRegularFile(legacy);
        if (hasCurrent && hasLegacy) {
            try {
                return Files.getLastModifiedTime(legacy).compareTo(Files.getLastModifiedTime(current)) > 0 ? legacy : current;
            } catch (Exception ignored) {
                return current;
            }
        }
        if (hasCurrent) return current;
        return hasLegacy ? legacy : null;
    }

    private static JsonObject readWithBackup(Path file) {
        for (Path candidate : List.of(file, file.resolveSibling(file.getFileName() + ".bak"))) {
            if (!Files.isRegularFile(candidate)) continue;
            try (Reader reader = Files.newBufferedReader(candidate, StandardCharsets.UTF_8)) {
                JsonObject root = GSON.fromJson(reader, JsonObject.class);
                if (root != null) return root;
            } catch (Exception ignored) { }
        }
        return null;
    }

    private static String readActiveName() {
        try {
            if (Files.isRegularFile(ACTIVE_FILE)) return Files.readString(ACTIVE_FILE, StandardCharsets.UTF_8).trim();
            if (Files.isRegularFile(LEGACY_ACTIVE_FILE)) {
                JsonObject root = readWithBackup(LEGACY_ACTIVE_FILE);
                if (root != null && root.has("current_config")) return root.get("current_config").getAsString();
            }
        } catch (Exception ignored) { }
        return "default";
    }
}
