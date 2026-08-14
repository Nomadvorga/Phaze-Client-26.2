package vorga.phazeclient.gui26.remote;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import vorga.phazeclient.base.util.Lang;
import vorga.phazeclient.gui26.ConfigProfileService;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Complete 1.21.4 cloud-config API with non-blocking GUI entry points. */
public final class CloudConfigService {
    private static final int MAX_RESPONSE_BYTES = 512 * 1024;
    private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build();
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "phaze-cloud-config");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile String lastError = "";

    private CloudConfigService() { }

    public static String lastError() { return lastError; }

    public static CompletableFuture<String> uploadAsync(String share, String author, Integer maxUses, String name) {
        return CompletableFuture.supplyAsync(() -> upload(share, author, maxUses, name), IO);
    }

    public static CompletableFuture<String> downloadAndImportAsync(String code) {
        return CompletableFuture.supplyAsync(() -> downloadAndImport(code), IO);
    }

    public static String uploadCurrent(String author, Integer maxUses, String name) {
        return upload(ConfigProfileService.exportShare(), author, maxUses, name);
    }

    public static String upload(String share, String author, Integer maxUses, String name) {
        lastError = "";
        if (share == null || !share.startsWith("PHAZE1:")) {
            lastError = Lang.t("status.cloud_bad_payload");
            return null;
        }
        String base = apiBase();
        if (base == null) {
            lastError = Lang.t("status.cloud_disabled_detail");
            return null;
        }
        JsonObject body = new JsonObject();
        body.addProperty("payload", share);
        body.addProperty("clientId", RemoteRulesService.getInstance().clientId());
        String hwid = HardwareFingerprint.get();
        if (hwid != null) body.addProperty("hwid", hwid);
        if (author != null && !author.isBlank()) body.addProperty("author", author.trim());
        if (name != null && !name.isBlank()) body.addProperty("name", name.trim());
        if (maxUses != null && maxUses > 0) body.addProperty("maxUses", maxUses);
        try {
            Response response = send(base + "/api/configs", "POST", body.toString());
            if (response.statusCode() == 201) {
                JsonObject object = parseObject(response.body());
                String id = object != null && object.has("id") ? object.get("id").getAsString() : null;
                if (id != null && !id.isBlank()) return id;
                lastError = Lang.t("status.cloud_bad_response");
                return null;
            }
            lastError = describeUploadFailure(response.statusCode(), response.body());
        } catch (Exception ignored) {
            lastError = Lang.t("status.cloud_network_error");
        }
        return null;
    }

    public static DownloadResult downloadFull(String code) {
        lastError = "";
        if (code == null || code.isBlank()) {
            lastError = Lang.t("status.cloud_bad_code");
            return null;
        }
        String base = apiBase();
        if (base == null) {
            lastError = Lang.t("status.cloud_disabled_detail");
            return null;
        }
        try {
            Response response = send(base + "/api/configs/"
                    + URLEncoder.encode(code.trim().toLowerCase(), StandardCharsets.UTF_8), "GET", null);
            if (response.statusCode() == 200) {
                JsonObject object = parseObject(response.body());
                if (object == null || !object.has("payload")) {
                    lastError = Lang.t("status.cloud_bad_response");
                    return null;
                }
                String name = object.has("name") && !object.get("name").isJsonNull()
                        ? object.get("name").getAsString() : null;
                return new DownloadResult(object.get("payload").getAsString(), name);
            }
            lastError = describeDownloadFailure(response.statusCode());
        } catch (Exception ignored) {
            lastError = Lang.t("status.cloud_network_error");
        }
        return null;
    }

    public static String download(String code) {
        DownloadResult result = downloadFull(code);
        return result == null ? null : result.payload();
    }

    public static String downloadAndImport(String code) {
        DownloadResult result = downloadFull(code);
        if (result == null) return null;
        String imported = ConfigProfileService.importShare(result.payload(), result.name());
        if (imported == null) lastError = Lang.t("status.import_failed");
        return imported;
    }

    private static String describeUploadFailure(int status, String raw) {
        if (status == 429) {
            JsonObject object = parseObject(raw);
            String error = object != null && object.has("error") ? object.get("error").getAsString() : "";
            if ("quota_exceeded".equals(error)) {
                int limit = object.has("limit") ? object.get("limit").getAsInt() : 5;
                return Lang.t("status.cloud_quota_exceeded").replace("%d", String.valueOf(limit));
            }
            return Lang.t("status.cloud_rate_limited");
        }
        if (status == 400) return Lang.t("status.cloud_bad_payload");
        return Lang.t("status.cloud_server_error").replace("%d", String.valueOf(status));
    }

    private static String describeDownloadFailure(int status) {
        return switch (status) {
            case 400 -> Lang.t("status.cloud_bad_code");
            case 404 -> Lang.t("status.cloud_not_found");
            case 410 -> Lang.t("status.cloud_exhausted");
            case 429 -> Lang.t("status.cloud_rate_limited");
            default -> Lang.t("status.cloud_server_error").replace("%d", String.valueOf(status));
        };
    }

    private static String apiBase() {
        String value = RemoteRulesService.getInstance().apiBase();
        return value == null || value.isEmpty() ? null : value;
    }

    private static JsonObject parseObject(String raw) {
        try {
            JsonElement parsed = JsonParser.parseString(raw);
            return parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Response send(String url, String method, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30))
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT);
        if (body == null) request.GET();
        else request.header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        HttpResponse<InputStream> response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream input = response.body()) {
            byte[] raw = input == null ? new byte[0] : input.readNBytes(MAX_RESPONSE_BYTES + 1);
            int length = Math.min(raw.length, MAX_RESPONSE_BYTES);
            return new Response(response.statusCode(), new String(raw, 0, length, StandardCharsets.UTF_8));
        }
    }

    private record Response(int statusCode, String body) { }
    public record DownloadResult(String payload, String name) { }
}
