package vorga.phazeclient.gui26.waypoints;

import com.google.gson.*;
import net.minecraft.client.Minecraft;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** Local storage and validation, with immutable snapshots and coalesced atomic file writes. */
public final class WaypointStore {
    public static final int MAX_PER_WORLD = 100;
    public static final int NAME_MAX = 32;
    public static final double COORD_LIMIT = 30_000_000;
    public static final double Y_LIMIT = 4096;
    private static final Pattern WORLD_KEY = Pattern.compile("(?:sp-)?[0-9a-f]{64}");
    private static final Pattern DIMENSION = Pattern.compile("[a-z0-9_.-]{1,32}:[a-z0-9_./-]{1,48}");
    private static final WaypointStore INSTANCE = new WaypointStore();
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Phaze-Waypoints-Writer"); thread.setDaemon(true); return thread;
    });
    private static Supplier<String> worldKeyResolver;
    private final Map<String, List<Waypoint>> worlds = new LinkedHashMap<>();
    private final AtomicReference<String> pendingJson = new AtomicReference<>();
    private final AtomicBoolean writing = new AtomicBoolean();
    private int version;
    private long lastId;
    private boolean loaded;
    private Object cachedWorld;
    private String cachedKey;

    private WaypointStore() { }
    public static WaypointStore get() { INSTANCE.loadOnce(); return INSTANCE; }
    public synchronized int version() { return version; }
    /** Messenger integration can supply its existing server+realm key, preserving network isolation. */
    public static void worldKeyResolver(Supplier<String> resolver) { worldKeyResolver = resolver; }
    public static String currentWorldKey() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { INSTANCE.cachedWorld = null; INSTANCE.cachedKey = null; return null; }
        if (worldKeyResolver != null) {
            String key = worldKeyResolver.get();
            if (isValidWorldKey(key)) return key;
        }
        if (INSTANCE.cachedWorld == mc.level) return INSTANCE.cachedKey;
        String identity;
        boolean single = mc.getSingleplayerServer() != null;
        if (single) identity = "phaze-world-v1:" + mc.getSingleplayerServer().getWorldData().getLevelName();
        else if (mc.getCurrentServer() != null) {
            String host=mc.getCurrentServer().ip.trim().toLowerCase(Locale.ROOT);
            int colon=host.indexOf(':');
            if (colon >= 0) host=host.substring(0,colon);
            identity = "phaze-server-v1:" + host;
        }
        else return null;
        try {
            INSTANCE.cachedKey = (single ? "sp-" : "") + HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8)));
            INSTANCE.cachedWorld = mc.level;
            return INSTANCE.cachedKey;
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    public static boolean isValidWorldKey(String key) { return key != null && WORLD_KEY.matcher(key).matches(); }
    public static boolean isValidDimension(String dim) { return dim != null && DIMENSION.matcher(dim).matches(); }
    public synchronized List<Waypoint> list(String world) { return List.copyOf(worlds.getOrDefault(world, List.of())); }
    public synchronized List<Waypoint> snapshot(String world, String dimension) {
        return list(world).stream().filter(p -> p.dimension().equals(dimension)).toList();
    }
    public synchronized Waypoint find(String world, long id) {
        return list(world).stream().filter(p -> p.id() == id).findFirst().orElse(null);
    }
    public synchronized Waypoint findByMessage(String world, long id) {
        return id == 0 ? null : list(world).stream().filter(p -> p.messageId() == id).findFirst().orElse(null);
    }
    public synchronized boolean isFull(String world) { return worlds.getOrDefault(world, List.of()).size() >= MAX_PER_WORLD; }
    public synchronized Waypoint put(String world, Waypoint point) {
        if (!isValidWorldKey(world)) return null;
        Waypoint clean = sanitize(point);
        if (clean == null || (!worlds.containsKey(world) && worlds.size() >= 256)) return null;
        List<Waypoint> list = worlds.computeIfAbsent(world, k -> new ArrayList<>());
        for (int i = 0; clean.id() != 0 && i < list.size(); i++) {
            if (list.get(i).id() == clean.id()) { list.set(i, clean); changed(); return clean; }
        }
        if (list.size() >= MAX_PER_WORLD) return null;
        lastId = Math.max(lastId + 1, System.currentTimeMillis());
        clean = clean.withId(lastId); list.add(clean); changed(); return clean;
    }
    public synchronized void remove(String world, long id) {
        List<Waypoint> list = worlds.get(world);
        if (list == null || !list.removeIf(p -> p.id() == id)) return;
        if (list.isEmpty()) worlds.remove(world);
        changed();
    }
    public static Waypoint sanitize(Waypoint p) {
        if (p == null || !isValidDimension(p.dimension()) || !Double.isFinite(p.x())
                || !Double.isFinite(p.y()) || !Double.isFinite(p.z())) return null;
        return new Waypoint(Math.max(0, p.id()), cleanName(p.name()), p.dimension(), coordinate(p.x(), COORD_LIMIT),
                coordinate(p.y(), Y_LIMIT), coordinate(p.z(), COORD_LIMIT), 0xFF000000 | p.color() & 0xFFFFFF,
                p.showText(), p.highlight(), p.showBeam(), p.showDistance(), Math.max(0, p.createdAt()), Math.max(0, p.messageId()));
    }
    public static String cleanName(String name) {
        if (name == null) return "";
        StringBuilder out = new StringBuilder(); int count = 0; boolean space = false;
        for (int i = 0; i < name.length() && count < NAME_MAX;) {
            int cp = name.codePointAt(i); i += Character.charCount(cp);
            if (cp == 0xA7 || Character.isISOControl(cp) || Character.getType(cp) == Character.FORMAT) continue;
            if (Character.isWhitespace(cp)) { space = !out.isEmpty(); continue; }
            if (space) { out.append(' '); count++; space = false; if (count >= NAME_MAX) break; }
            out.appendCodePoint(cp); count++;
        }
        return out.toString().strip();
    }
    private static double coordinate(double v, double limit) { return Math.round(Math.clamp(v, -limit, limit) * 100) / 100.0; }
    private synchronized void loadOnce() {
        if (loaded) return;
        loaded = true;
        try {
            Path file = file();
            if (!Files.isRegularFile(file) || Files.size(file) > 2 * 1024 * 1024) return;
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject().getAsJsonObject("worlds");
            if (root == null) return;
            for (var entry : root.entrySet()) {
                if (worlds.size() >= 256) break;
                if (!isValidWorldKey(entry.getKey()) || !entry.getValue().isJsonArray()) continue;
                ArrayList<Waypoint> list = new ArrayList<>(); Set<Long> ids = new HashSet<>();
                for (JsonElement element : entry.getValue().getAsJsonArray()) {
                    if (list.size() >= MAX_PER_WORLD) break;
                    try {
                        JsonObject o = element.getAsJsonObject();
                        Waypoint p = sanitize(new Waypoint(o.get("id").getAsLong(), o.get("name").getAsString(),
                                o.get("dimension").getAsString(), o.get("x").getAsDouble(), o.get("y").getAsDouble(),
                                o.get("z").getAsDouble(), o.get("color").getAsInt(), flag(o,"text"), flag(o,"highlight"),
                                flag(o,"beam"), flag(o,"distance"), o.has("created") ? o.get("created").getAsLong() : 0,
                                o.has("message") ? o.get("message").getAsLong() : 0));
                        if (p != null && p.id() > 0 && ids.add(p.id())) { list.add(p); lastId = Math.max(lastId, p.id()); }
                    } catch (RuntimeException malformed) { /* Ignore only the malformed entry. */ }
                }
                if (!list.isEmpty()) worlds.put(entry.getKey(), list);
            }
            version++;
        } catch (Exception e) { LoggerFactory.getLogger("PhazeWaypoints").warn("Could not read waypoints", e); }
    }
    private static boolean flag(JsonObject o, String key) { return !o.has(key) || o.get(key).getAsBoolean(); }
    private void changed() {
        version++;
        JsonObject root = new JsonObject(), data = new JsonObject(); root.addProperty("format", 1);
        for (var entry : worlds.entrySet()) {
            JsonArray array = new JsonArray();
            for (Waypoint p : entry.getValue()) {
                JsonObject o = new JsonObject();
                o.addProperty("id",p.id()); o.addProperty("name",p.name()); o.addProperty("dimension",p.dimension());
                o.addProperty("x",p.x()); o.addProperty("y",p.y()); o.addProperty("z",p.z()); o.addProperty("color",p.color());
                o.addProperty("text",p.showText()); o.addProperty("highlight",p.highlight()); o.addProperty("beam",p.showBeam());
                o.addProperty("distance",p.showDistance()); o.addProperty("created",p.createdAt()); o.addProperty("message",p.messageId());
                array.add(o);
            }
            data.add(entry.getKey(),array);
        }
        root.add("worlds", data); pendingJson.set(root.toString()); scheduleWrite();
    }
    private void scheduleWrite() {
        if (!writing.compareAndSet(false, true)) return;
        WRITER.execute(() -> {
            try {
                for (String json; (json = pendingJson.getAndSet(null)) != null;) {
                    Path target = file(), temp = target.resolveSibling("waypoints.json.tmp");
                    Files.createDirectories(target.getParent()); Files.writeString(temp, json, StandardCharsets.UTF_8);
                    try { Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE); }
                    catch (AtomicMoveNotSupportedException e) { Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING); }
                }
            } catch (Exception e) { LoggerFactory.getLogger("PhazeWaypoints").warn("Could not save waypoints", e); }
            finally { writing.set(false); if (pendingJson.get() != null) scheduleWrite(); }
        });
    }
    private static Path file() { return Minecraft.getInstance().gameDirectory.toPath().resolve("Phaze/files/waypoints.json"); }
}
