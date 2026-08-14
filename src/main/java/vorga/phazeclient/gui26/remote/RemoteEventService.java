package vorga.phazeclient.gui26.remote;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vorga.phazeclient.gui26.cosmetics.CosmeticsSyncService;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Server-sent event channel used by the 1.21.4 remote service. */
public final class RemoteEventService implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger("PhazeEvents");
    private static final RemoteEventService INSTANCE = new RemoteEventService();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "phaze-events");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean started = new AtomicBoolean();
    private volatile boolean running;
    private volatile boolean connected;

    private RemoteEventService() { }

    public static RemoteEventService getInstance() {
        return INSTANCE;
    }

    public void start() {
        if (!started.compareAndSet(false, true)) return;
        running = true;
        worker.execute(this::run);
    }

    public boolean connected() {
        return connected;
    }

    private void run() {
        long delay = 5_000L;
        while (running) {
            try {
                listen();
                delay = 5_000L;
            } catch (Throwable error) {
                if (running) LOGGER.debug("Phaze event stream ended: {}", error.toString());
            } finally {
                connected = false;
            }
            if (!running) break;
            try {
                Thread.sleep(delay + (long)(Math.random() * delay * .25));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                break;
            }
            delay = Math.min(300_000L, delay * 2L);
        }
    }

    private void listen() throws Exception {
        RemoteRulesService rules = RemoteRulesService.getInstance();
        if (rules.apiBase().isEmpty()) return;
        String url = rules.apiBase() + "/api/events?clientId="
                + URLEncoder.encode(rules.clientId(), StandardCharsets.UTF_8);
        HttpURLConnection connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
        try {
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(15_000);
            connection.setReadTimeout(90_000);
            connection.setRequestProperty("Accept", "text/event-stream");
            connection.setRequestProperty("Cache-Control", "no-cache");
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 PhazeClient/26.2");
            if (connection.getResponseCode() != 200) return;
            connected = true;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    connection.getInputStream(), StandardCharsets.UTF_8))) {
                String event = null;
                String data = null;
                String line;
                while (running && (line = reader.readLine()) != null) {
                    if (line.isEmpty()) {
                        if (event != null) dispatch(event, data);
                        event = data = null;
                    } else if (line.startsWith("event:")) event = line.substring(6).trim();
                    else if (line.startsWith("data:")) {
                        String part = line.substring(5).trim();
                        data = data == null ? part : data + part;
                    }
                }
            }
        } finally {
            connection.disconnect();
        }
    }

    private void dispatch(String event, String data) {
        try {
            switch (event) {
                case "rules" -> RemoteRulesService.getInstance().requestRefresh();
                case "announcement" -> {
                    JsonElement parsed = JsonParser.parseString(data == null ? "{}" : data);
                    if (parsed.isJsonObject()) {
                        JsonElement announcement = parsed.getAsJsonObject().get("announcement");
                        if (announcement != null && announcement.isJsonObject())
                            PhazeAnnouncements.accept(announcement.getAsJsonObject());
                    }
                }
                case "announcement_expired" -> {
                    JsonObject object = JsonParser.parseString(data == null ? "{}" : data).getAsJsonObject();
                    if (object.has("id")) PhazeAnnouncements.dismiss(object.get("id").getAsInt());
                }
                case "kick" -> kick(data);
                case "cosmetic" -> cosmetic(data, 0);
                case "pulse_cosmetic" -> cosmetic(data, 1);
                case "pulse_graffiti" -> cosmetic(data, 2);
                case "hello" -> {
                    CosmeticsSyncService.getInstance().requestRefresh();
                    RemotePresenceService.getInstance().requestRefresh();
                }
                case "ping" -> cosmetic(data, 3);
                default -> LOGGER.debug("Unknown remote event '{}'", event);
            }
        } catch (Throwable error) {
            LOGGER.warn("Failed to process remote event '{}': {}", event, error.toString());
        }
    }

    private void cosmetic(String data, int kind) {
        JsonElement parsed = JsonParser.parseString(data == null ? "{}" : data);
        if (!parsed.isJsonObject()) return;
        JsonObject object = parsed.getAsJsonObject();
        CosmeticsSyncService cosmetics = CosmeticsSyncService.getInstance();
        switch (kind) {
            case 0 -> cosmetics.acceptEvent(object);
            case 1 -> cosmetics.acceptPulseEvent(object);
            case 2 -> cosmetics.acceptPulseGraffitiEvent(object);
            case 3 -> cosmetics.acceptPushCheckpoint(object);
            default -> { }
        }
    }

    private void kick(String data) {
        String message = "Disconnected by a Phaze administrator";
        try {
            JsonObject object = JsonParser.parseString(data == null ? "{}" : data).getAsJsonObject();
            if (object.has("message") && !object.get("message").isJsonNull()) message = object.get("message").getAsString();
        } catch (Throwable ignored) { }
        final String reason = message;
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.hasSingleplayerServer() || minecraft.getConnection() == null) return;
            minecraft.getConnection().getConnection().disconnect(Component.literal(reason));
        });
    }

    @Override
    public void close() {
        running = false;
        worker.shutdownNow();
    }
}
