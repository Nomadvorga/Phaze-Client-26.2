package vorga.phazeclient.gui26;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Async incoming-chat translator. It never performs network IO on the client/render thread. */
public final class TranslationService {
    private static final Map<String, String> CODES = Map.ofEntries(
            Map.entry("russian", "ru"), Map.entry("english", "en"), Map.entry("ukrainian", "uk"),
            Map.entry("belarusian", "be"), Map.entry("spanish", "es"), Map.entry("french", "fr"),
            Map.entry("german", "de"), Map.entry("italian", "it"), Map.entry("portuguese", "pt"),
            Map.entry("polish", "pl"), Map.entry("turkish", "tr"), Map.entry("chinese", "zh-CN"),
            Map.entry("japanese", "ja"), Map.entry("korean", "ko"), Map.entry("arabic", "ar"),
            Map.entry("hindi", "hi"), Map.entry("vietnamese", "vi"), Map.entry("indonesian", "id"));
    private static final ExecutorService WORKERS = Executors.newFixedThreadPool(2, runnable -> {
        Thread thread = new Thread(runnable, "Phaze Translator");
        thread.setDaemon(true);
        return thread;
    });
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4))
            .executor(WORKERS).build();
    private static final Map<String, Translation> CACHE = new LinkedHashMap<>(256, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Translation> eldest) { return size() > 256; }
    };
    private static boolean bypass;
    private static final Map<String, String> SLANG = Map.ofEntries(
            Map.entry("u", "you"), Map.entry("ur", "your"), Map.entry("r", "are"),
            Map.entry("pls", "please"), Map.entry("plz", "please"), Map.entry("thx", "thanks"),
            Map.entry("ty", "thank you"), Map.entry("idk", "I don't know"),
            Map.entry("imo", "in my opinion"), Map.entry("brb", "be right back"),
            Map.entry("omw", "on my way"), Map.entry("rn", "right now"),
            Map.entry("gg", "good game"), Map.entry("wp", "well played"));

    private TranslationService() { }

    public static boolean bypassing() { return bypass; }

    public static boolean onIncoming(String raw, boolean signedPlayerMessage) {
        if (bypass || !PhazeRuntime.enabled("translator")) return false;
        if (PhazeRuntime.multiContains("translator", "Translation Options", "Only Players") && !signedPlayerMessage) return false;
        int minimum = Math.max(1, (int)Math.round(PhazeRuntime.number("translator", "Min Length")));
        String original = raw == null ? "" : raw.strip();
        if (original.length() < minimum || original.startsWith("[Translation]")) return false;
        MessageParts parts = splitNickname(original);
        String text = PhazeRuntime.multiContains("translator", "Translation Options", "Expand Slang")
                ? expandSlang(parts.body()) : parts.body();
        if (text.length() < minimum) return false;
        boolean replace = PhazeRuntime.multiContains("translator", "Translation Options", "Replace Message");
        String target = code(PhazeRuntime.text("translator", "Target Language"), "ru");
        boolean auto = PhazeRuntime.multiContains("translator", "Translation Options", "Auto-Detect Source");
        String source = auto ? "auto" : code(PhazeRuntime.text("translator", "Source Language"), "en");
        String provider = PhazeRuntime.text("translator", "Provider");
        String key = provider + '|' + source + '|' + target + '|' + text;
        Translation cached;
        synchronized (CACHE) { cached = CACHE.get(key); }
        if (cached != null) post(original, parts.prefix(), target, cached);
        else WORKERS.execute(() -> {
            Translation result = provider.equalsIgnoreCase("Apify")
                    ? translateApify(text, source, target) : translateGoogle(text, source, target);
            if (result == null || result.text().isBlank()) {
                if (replace) postOriginal(original);
                return;
            }
            synchronized (CACHE) { CACHE.put(key, result); }
            post(original, parts.prefix(), target, result);
        });
        return replace;
    }

    private static Translation translateGoogle(String text, String source, String target) {
        try {
            String uri = "https://translate.googleapis.com/translate_a/single?client=gtx&dt=t&sl=" + source
                    + "&tl=" + target + "&q=" + URLEncoder.encode(text, StandardCharsets.UTF_8);
            HttpRequest request = HttpRequest.newBuilder(URI.create(uri)).timeout(Duration.ofSeconds(8))
                    .header("User-Agent", "PhazeClient/26.2").GET().build();
            String body = HTTP.send(request, HttpResponse.BodyHandlers.ofString()).body();
            JsonArray root = JsonParser.parseString(body).getAsJsonArray();
            StringBuilder output = new StringBuilder();
            for (var part : root.get(0).getAsJsonArray()) {
                JsonArray row = part.getAsJsonArray();
                if (!row.isEmpty() && !row.get(0).isJsonNull()) output.append(row.get(0).getAsString());
            }
            String detected = root.size() > 2 && !root.get(2).isJsonNull() ? root.get(2).getAsString() : source;
            return new Translation(output.toString(), detected);
        } catch (Exception ignored) { return null; }
    }

    private static Translation translateApify(String text, String source, String target) {
        try {
            String token = PhazeRuntime.text("translator", "Apify Token").strip();
            String actor = PhazeRuntime.text("translator", "Apify Actor").strip();
            if (token.isEmpty() || actor.isEmpty()) return null;
            JsonObject payload = new JsonObject();
            payload.addProperty("text", text);
            payload.addProperty("sourceLanguage", source);
            payload.addProperty("targetLanguage", target);
            URI uri = URI.create("https://api.apify.com/v2/acts/" + actor
                    + "/run-sync-get-dataset-items?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8));
            HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(65))
                    .header("User-Agent", "PhazeClient/26.2")
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString())).build();
            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) return null;
            JsonElement parsed = JsonParser.parseString(response.body());
            if (!parsed.isJsonArray() || parsed.getAsJsonArray().isEmpty()
                    || !parsed.getAsJsonArray().get(0).isJsonObject()) return null;
            JsonObject item = parsed.getAsJsonArray().get(0).getAsJsonObject();
            if (!item.has("translatedText")) return null;
            String detected = item.has("sourceLanguage") ? code(item.get("sourceLanguage").getAsString(), source) : source;
            return new Translation(item.get("translatedText").getAsString(), detected);
        } catch (Exception ignored) { return null; }
    }

    private static void post(String original, String prefix, String target, Translation translation) {
        String displayed = prefix + translation.text();
        if (displayed.equalsIgnoreCase(original)) return;
        if (PhazeRuntime.multiContains("translator", "Translation Options", "Skip Same Language")
                && translation.source().equalsIgnoreCase(target)) return;
        String suffix = PhazeRuntime.multiContains("translator", "Translation Options", "Show Direction")
                ? " (" + translation.source() + "2" + target + ')' : "";
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.gui == null) return;
            bypass = true;
            try {
                Component result = Component.literal("[Translation] " + displayed + suffix);
                if (PhazeRuntime.multiContains("translator", "Translation Options", "Show Original On Hover")) {
                    result = result.copy().withStyle(style -> style.withHoverEvent(
                            new HoverEvent.ShowText(Component.literal("Original message:\n" + original))));
                }
                minecraft.gui.hud.getChat().addClientSystemMessage(result);
            } finally { bypass = false; }
        });
    }

    private static void postOriginal(String original) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.gui == null) return;
            bypass = true;
            try {
                minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal(original));
            } finally { bypass = false; }
        });
    }

    private static MessageParts splitNickname(String text) {
        if (!PhazeRuntime.multiContains("translator", "Translation Options", "Skip Nicknames")) {
            return new MessageParts("", text);
        }
        if (text.startsWith("<")) {
            int end = text.indexOf('>');
            if (end > 0 && end < 40) return splitAt(text, end + 1);
        }
        int colon = text.indexOf(':');
        if (colon > 0 && colon < 40 && text.substring(0, colon).indexOf(' ') < 0) return splitAt(text, colon + 1);
        return new MessageParts("", text);
    }

    private static MessageParts splitAt(String text, int boundary) {
        int body = boundary;
        while (body < text.length() && Character.isWhitespace(text.charAt(body))) body++;
        return new MessageParts(text.substring(0, body), text.substring(body));
    }

    private static String expandSlang(String text) {
        String[] words = text.split("(?<=\\b)|(?=\\b)");
        StringBuilder result = new StringBuilder(text.length() + 16);
        for (String word : words) result.append(SLANG.getOrDefault(word.toLowerCase(Locale.ROOT), word));
        return result.toString();
    }

    private static String code(String name, String fallback) {
        if (name == null || name.isBlank()) return fallback;
        String normalized = name.toLowerCase(Locale.ROOT);
        if (normalized.length() <= 5) return normalized;
        return CODES.getOrDefault(normalized, fallback);
    }

    private record MessageParts(String prefix, String body) { }
    private record Translation(String text, String source) { }
}
