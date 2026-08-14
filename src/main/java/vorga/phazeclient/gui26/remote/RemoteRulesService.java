package vorga.phazeclient.gui26.remote;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vorga.phazeclient.gui26.PhazeRuntime;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Minecraft 26.2 port of the 1.21.4 remote module-rule service.
 * Network work never runs on the render thread; render and tick hooks only
 * read immutable snapshots.
 */
public final class RemoteRulesService implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger("PhazeRules");
    private static final String DEFAULT_API = "https://phazeclient.ru";
    private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";
    private static final long REFRESH_SECONDS = 600L;
    private static final long STARTUP_GRACE_MS = 45_000L;
    private static final long LOCKDOWN_AFTER_MS = 20L * 60L * 1000L;
    private static final Set<String> OFFLINE_HIDDEN = Set.of(
            "auc_helper", "auto_respawn", "auto_eat", "autonear", "autopotion",
            "autoreissue", "autoswap", "binds", "elytrautility", "fast_swap", "shifttap"
    );

    private static final RemoteRulesService INSTANCE = new RemoteRulesService();

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "phaze-rules-poll");
        thread.setDaemon(true);
        return thread;
    });
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final AtomicBoolean started = new AtomicBoolean();
    private final AtomicBoolean requestInFlight = new AtomicBoolean();
    private final AtomicBoolean manifestUploaded = new AtomicBoolean();
    private final String apiBase;
    private final String clientId;
    private final long serviceStartedAt = System.currentTimeMillis();

    private volatile Set<String> blocked = Collections.emptySet();
    private volatile Set<String> allowed = Collections.emptySet();
    private volatile String requestedHost;
    private volatile String appliedHost;
    private volatile long lastSuccessAt;
    private volatile int onlineCount = -1;

    private RemoteRulesService() {
        String configured = System.getProperty("phaze.rules.api", DEFAULT_API).trim();
        while (configured.endsWith("/")) configured = configured.substring(0, configured.length() - 1);
        apiBase = configured;
        clientId = loadOrCreateClientId();
    }

    public static RemoteRulesService getInstance() {
        return INSTANCE;
    }

    public void start() {
        if (apiBase.isEmpty() || !started.compareAndSet(false, true)) return;
        scheduler.scheduleWithFixedDelay(this::refreshCurrentHost, 0L, REFRESH_SECONDS, TimeUnit.SECONDS);
        RemoteEventService.getInstance().start();
    }

    /** Called from the client tick so a server change refreshes immediately. */
    public void tick(Minecraft minecraft) {
        if (!started.get()) return;
        String host = currentHost(minecraft);
        if (!host.equals(requestedHost)) {
            requestedHost = host;
            scheduler.execute(() -> request(host, true));
        }
    }

    public void requestRefresh() {
        if (started.get()) scheduler.execute(this::refreshCurrentHost);
    }

    public int onlineCount() {
        return onlineCount;
    }

    public String onlineText() {
        return onlineCount < 0 ? "Phaze: connecting..." : "Phaze: " + onlineCount + " online";
    }

    public String clientId() {
        return clientId;
    }

    public String apiBase() {
        return apiBase;
    }

    public boolean isKnownClientUser(String username) {
        return RemotePresenceService.getInstance().isKnownUser(username);
    }

    public Set<String> blockedModules() {
        return blocked;
    }

    public boolean explicitlyAllowed(String moduleId) {
        return moduleId != null && !rulesUnavailable() && allowed.contains(normalize(moduleId));
    }

    /** Matches Module#isVisible from the 1.21.4 client. */
    public boolean shouldHide(String moduleId) {
        if (moduleId == null || moduleId.isBlank()) return false;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null && minecraft.isLocalServer()) return false;
        String normalized = normalize(moduleId);
        if (rulesUnavailable()) {
            if (ServerPolicy.hasMirroredRule(normalized)) {
                return !ServerPolicy.isAllowedByMirroredRules(normalized);
            }
            return OFFLINE_HIDDEN.contains(normalized);
        }
        if (allowed.contains(normalized)) return false;
        if (!ServerPolicy.isAllowedByMirroredRules(normalized)) return true;
        return blocked.contains(normalized)
                || HolyWorldFeatureControlService.getInstance().isFeatureDisabled(normalized);
    }

    /** Fast immutable-snapshot check used by all module hooks. */
    public boolean isBlocked(String moduleId) {
        return shouldHide(moduleId);
    }

    private void refreshCurrentHost() {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            String host = currentHost(minecraft);
            requestedHost = host;
            request(host, !host.equals(appliedHost));
        } catch (Throwable throwable) {
            LOGGER.warn("Remote rules heartbeat failed", throwable);
        }
    }

    private void request(String host, boolean fresh) {
        if (apiBase.isEmpty() || !requestInFlight.compareAndSet(false, true)) return;
        try {
            Minecraft minecraft = Minecraft.getInstance();
            String username = minecraft == null || minecraft.getUser() == null
                    ? "" : minecraft.getUser().getName();
            String uri = apiBase + "/api/module-rules?host=" + encode(host)
                    + "&clientId=" + encode(clientId)
                    + "&username=" + encode(username)
                    + (fresh ? "&fresh=1" : "");
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(uri))
                    .timeout(Duration.ofSeconds(30))
                    .header("Accept", "application/json")
                    .header("User-Agent", USER_AGENT)
                    .GET();
            if (fresh) builder.header("Cache-Control", "no-cache, no-store, max-age=0")
                    .header("Pragma", "no-cache");
            HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                LOGGER.warn("Remote rules returned HTTP {}", response.statusCode());
                return;
            }
            apply(host, JsonParser.parseString(response.body()));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Throwable throwable) {
            LOGGER.warn("Remote rules request failed for host '{}': {}", host, throwable.toString());
        } finally {
            requestInFlight.set(false);
        }
    }

    private void apply(String host, JsonElement payload) {
        if (!payload.isJsonObject()) return;
        JsonObject object = payload.getAsJsonObject();
        Set<String> newBlocked = ids(object, "blocked");
        Set<String> newAllowed = ids(object, "allowed");
        if (object.has("online") && object.get("online").isJsonPrimitive()) {
            try {
                onlineCount = object.get("online").getAsInt();
            } catch (RuntimeException ignored) {
            }
        }
        PhazeAnnouncements.acceptAll(object.get("announcements"));
        RemotePresenceService.getInstance().acceptPayload(object);
        if (!host.equals(requestedHost)) return;
        blocked = Collections.unmodifiableSet(newBlocked);
        allowed = Collections.unmodifiableSet(newAllowed);
        appliedHost = host;
        lastSuccessAt = System.currentTimeMillis();
        if (manifestUploaded.compareAndSet(false, true)) {
            try {
                pushManifest();
            } catch (Throwable error) {
                manifestUploaded.set(false);
                LOGGER.warn("Module manifest upload failed: {}", error.toString());
            }
        }
    }

    private boolean rulesUnavailable() {
        if (apiBase.isEmpty()) return true;
        long now = System.currentTimeMillis();
        if (now - serviceStartedAt < STARTUP_GRACE_MS) return false;
        return lastSuccessAt == 0L || now - lastSuccessAt > LOCKDOWN_AFTER_MS;
    }

    private static Set<String> ids(JsonObject object, String field) {
        Set<String> result = new HashSet<>();
        JsonElement element = object.get(field);
        if (element instanceof JsonArray array) {
            for (JsonElement entry : array) {
                if (entry.isJsonPrimitive()) result.add(normalize(entry.getAsString()));
            }
        }
        return result;
    }

    private static String currentHost(Minecraft minecraft) {
        return minecraft == null ? "" : ServerPolicy.currentHost();
    }

    private void pushManifest() throws IOException, InterruptedException {
        byte[] manifestBytes;
        String signature;
        try (InputStream manifest = RemoteRulesService.class.getResourceAsStream("/phaze/module-manifest.json");
             InputStream signatureStream = RemoteRulesService.class.getResourceAsStream("/phaze/module-manifest.sig")) {
            if (manifest == null || signatureStream == null) throw new IOException("signed module manifest missing");
            manifestBytes = manifest.readAllBytes();
            signature = new String(signatureStream.readAllBytes(), StandardCharsets.US_ASCII).trim();
        }
        if (manifestBytes.length == 0 || signature.isEmpty()) throw new IOException("signed module manifest empty");
        JsonObject body = new JsonObject();
        body.addProperty("clientId", clientId);
        body.addProperty("payload", Base64.getEncoder().encodeToString(manifestBytes));
        body.addProperty("signature", signature);
        HttpRequest request = HttpRequest.newBuilder(URI.create(apiBase + "/api/manifest"))
                .timeout(Duration.ofSeconds(30))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("User-Agent", USER_AGENT)
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
        if (status != 200 && status != 204) throw new IOException("manifest POST returned " + status);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private static String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private static String loadOrCreateClientId() {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            Path root = minecraft != null && minecraft.gameDirectory != null
                    ? minecraft.gameDirectory.toPath() : Path.of(".");
            Path file = root.resolve("Phaze").resolve("files").resolve("client_id");
            if (Files.isRegularFile(file)) {
                String stored = Files.readString(file, StandardCharsets.UTF_8).trim();
                return UUID.fromString(stored).toString();
            }
            String legacy = PhazeRuntime.globalText("clientId", "").trim();
            String created;
            try { created = UUID.fromString(legacy).toString(); }
            catch (IllegalArgumentException ignored) { created = UUID.randomUUID().toString(); }
            Files.createDirectories(file.getParent());
            Files.writeString(file, created, StandardCharsets.UTF_8);
            return created;
        } catch (Throwable error) {
            return UUID.randomUUID().toString();
        }
    }

    @Override
    public void close() {
        RemoteEventService.getInstance().close();
        scheduler.shutdownNow();
    }
}
