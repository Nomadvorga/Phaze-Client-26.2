package vorga.phazeclient.gui26.remote;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Best-effort online Phaze username cache used by badges/cosmetics. */
public final class RemotePresenceService {
    private static final RemotePresenceService INSTANCE = new RemotePresenceService();
    private static final String[] ENDPOINTS = {
            "/api/online-players", "/api/players", "/api/online-users", "/api/users",
            "/api/online-clients", "/api/clients", "/api/presence", "/api/online"
    };
    private final java.util.concurrent.ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "phaze-presence");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean refreshing = new AtomicBoolean();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    private volatile Set<String> usernames = Collections.emptySet();

    private RemotePresenceService() { }

    public static RemotePresenceService getInstance() {
        return INSTANCE;
    }

    public boolean isKnownUser(String username) {
        return username != null && usernames.contains(username.toLowerCase(Locale.ROOT));
    }

    public Set<String> usernames() {
        return usernames;
    }

    /** Finds a known username inside decorated chat/nametag text. */
    public String findKnownUserInText(String text) {
        if (text == null || text.isBlank()) return null;
        Set<String> users = usernames;
        int start = -1;
        for (int i = 0; i <= text.length(); i++) {
            char value = i < text.length() ? text.charAt(i) : '\0';
            if (i < text.length() && (value == '_' || Character.isLetterOrDigit(value))) {
                if (start < 0) start = i;
            } else if (start >= 0) {
                String token = text.substring(start, i).toLowerCase(Locale.ROOT);
                if (users.contains(token)) return token;
                start = -1;
            }
        }
        String lower = text.toLowerCase(Locale.ROOT);
        String best = null;
        for (String username : users) {
            int index = lower.indexOf(username);
            while (index >= 0) {
                int end = index + username.length();
                boolean left = index == 0 || !isUsernameChar(lower.charAt(index - 1));
                boolean right = end == lower.length() || !isUsernameChar(lower.charAt(end));
                if ((left && right || username.length() >= 4 && (left || right))
                        && (best == null || username.length() > best.length())) best = username;
                index = lower.indexOf(username, index + 1);
            }
        }
        return best;
    }

    public void acceptPayload(JsonObject object) {
        Set<String> next = new LinkedHashSet<>();
        addSelf(next);
        collect(object, next);
        if (next.size() > 1) usernames = Collections.unmodifiableSet(next);
        else requestRefresh();
    }

    public void requestRefresh() {
        if (!refreshing.compareAndSet(false, true)) return;
        worker.execute(() -> {
            Set<String> next = new LinkedHashSet<>();
            addSelf(next);
            String base = RemoteRulesService.getInstance().apiBase();
            try {
                for (String endpoint : ENDPOINTS) {
                    HttpRequest request = HttpRequest.newBuilder(URI.create(base + endpoint))
                            .timeout(Duration.ofSeconds(20)).header("Accept", "application/json")
                            .header("User-Agent", "Mozilla/5.0 PhazeClient/26.2").GET().build();
                    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                    if (response.statusCode() != 200) continue;
                    collect(JsonParser.parseString(response.body()), next);
                    if (next.size() > 1) break;
                }
                fetchAdminPlayers(base, next);
                usernames = Collections.unmodifiableSet(next);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (Throwable ignored) {
            } finally {
                refreshing.set(false);
            }
        });
    }

    private static void collect(JsonElement element, Set<String> result) {
        if (element == null || element.isJsonNull()) return;
        if (element instanceof JsonArray array) {
            for (JsonElement entry : array) {
                if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isString()) add(result, entry.getAsString());
                else if (entry.isJsonObject()) {
                    JsonObject object = entry.getAsJsonObject();
                    if (object.has("username")) add(result, object.get("username").getAsString());
                    else if (object.has("name")) add(result, object.get("name").getAsString());
                }
            }
            return;
        }
        if (!(element instanceof JsonObject object)) return;
        for (String key : new String[]{"usernames", "players", "onlinePlayers", "users", "onlineUsers", "clients"})
            collect(object.get(key), result);
    }

    private static void addSelf(Set<String> target) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null && minecraft.getUser() != null) add(target, minecraft.getUser().getName());
    }

    private static void add(Set<String> target, String username) {
        if (username != null && !username.isBlank()) target.add(username.toLowerCase(Locale.ROOT));
    }

    private void fetchAdminPlayers(String base, Set<String> target) {
        String token = loadAdminToken();
        if (token.isEmpty()) return;
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/admin/online-players"))
                    .timeout(Duration.ofSeconds(20)).header("Accept", "application/json")
                    .header("Authorization", "Bearer " + token)
                    .header("User-Agent", "Mozilla/5.0 PhazeClient/26.2").GET().build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) collect(JsonParser.parseString(response.body()), target);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Throwable ignored) { }
    }

    private static String loadAdminToken() {
        String property = System.getProperty("phaze.rules.adminToken", "").trim();
        if (!property.isEmpty()) return property;
        String environment = System.getenv("PHAZE_ADMIN_TOKEN");
        if (environment != null && !environment.isBlank()) return environment.trim();
        try {
            Minecraft minecraft = Minecraft.getInstance();
            Path root = minecraft != null && minecraft.gameDirectory != null
                    ? minecraft.gameDirectory.toPath() : Path.of(".");
            Path file = root.resolve("Phaze").resolve("files").resolve("admin_token");
            return Files.isRegularFile(file) ? Files.readString(file, StandardCharsets.UTF_8).trim() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static boolean isUsernameChar(char value) {
        return value == '_' || Character.isLetterOrDigit(value);
    }
}
