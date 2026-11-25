package vorga.phazeclient.gui26;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.contents.TranslatableContents;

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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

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
            .build();
    private static final AtomicInteger PENDING = new AtomicInteger();
    private static final Pattern PLAYER_CHAT = Pattern.compile("^.*?\\p{L}[\\p{L}\\p{N}_\\-]+\\s*[:»]\\s+.+$", Pattern.DOTALL);
    private static final Pattern HEADER = Pattern.compile("^(.*?[:>»])\\s+(.*)$", Pattern.DOTALL);
    private static final Map<String, Translation> CACHE = new LinkedHashMap<>(256, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Translation> eldest) { return size() > 256; }
    };
    private static boolean bypass;
    private static final Map<String, String> SLANG = Map.ofEntries(
            Map.entry("ur", "your"),
            Map.entry("pls", "please"), Map.entry("plz", "please"), Map.entry("thx", "thanks"),
            Map.entry("ty", "thank you"), Map.entry("idk", "I don't know"),
            Map.entry("imo", "in my opinion"), Map.entry("brb", "be right back"),
            Map.entry("omw", "on my way"), Map.entry("rn", "right now"),
            Map.entry("gg", "good game"), Map.entry("wp", "well played"),
            Map.entry("lol", "haha"), Map.entry("lmao", "haha"), Map.entry("lmfao", "haha"),
            Map.entry("rofl", "haha"), Map.entry("xd", "haha"), Map.entry("kek", "haha"),
            Map.entry("bbl", "be back later"), Map.entry("afk", "away from keyboard"),
            Map.entry("wtf", "what the heck"), Map.entry("wth", "what the heck"), Map.entry("omg", "oh my god"),
            Map.entry("dunno", "I don't know"), Map.entry("idc", "I don't care"), Map.entry("imho", "in my opinion"),
            Map.entry("tbh", "to be honest"), Map.entry("tbf", "to be fair"), Map.entry("ngl", "not gonna lie"),
            Map.entry("ikr", "I know right"), Map.entry("afaik", "as far as I know"), Map.entry("iirc", "if I recall correctly"),
            Map.entry("smh", "shaking my head"), Map.entry("fyi", "for your information"),
            Map.entry("tldr", "too long didn't read"), Map.entry("btw", "by the way"), Map.entry("nvm", "never mind"),
            Map.entry("asap", "as soon as possible"), Map.entry("tysm", "thank you so much"),
            Map.entry("np", "no problem"), Map.entry("yw", "you're welcome"), Map.entry("rly", "really"),
            Map.entry("srsly", "seriously"), Map.entry("ofc", "of course"), Map.entry("bc", "because"),
            Map.entry("cuz", "because"), Map.entry("coz", "because"), Map.entry("fr", "for real"),
            Map.entry("ig", "I guess"), Map.entry("irl", "in real life"), Map.entry("dm", "direct message"),
            Map.entry("ily", "I love you"), Map.entry("wbu", "what about you"), Map.entry("hbu", "how about you"),
            Map.entry("sup", "what's up"), Map.entry("ppl", "people"), Map.entry("smth", "something"),
            Map.entry("smthn", "something"), Map.entry("smb", "somebody"), Map.entry("gonna", "going to"),
            Map.entry("wanna", "want to"), Map.entry("gotta", "got to"), Map.entry("gimme", "give me"),
            Map.entry("lemme", "let me"), Map.entry("kinda", "kind of"), Map.entry("sorta", "sort of"),
            Map.entry("ggs", "good games"), Map.entry("ggwp", "good game well played"), Map.entry("ez", "easy"),
            Map.entry("gl", "good luck"), Map.entry("hf", "have fun"), Map.entry("glhf", "good luck have fun"),
            Map.entry("nt", "nice try"), Map.entry("rip", "rest in peace"), Map.entry("sus", "suspicious"),
            Map.entry("bff", "best friend"), Map.entry("bf", "boyfriend"), Map.entry("gf", "girlfriend"),
            Map.entry("op", "overpowered"), Map.entry("noob", "newbie"), Map.entry("tho", "though"),
            Map.entry("thru", "through"), Map.entry("yk", "you know"), Map.entry("kk", "okay"),
            Map.entry("tmrw", "tomorrow"), Map.entry("jk", "just kidding"), Map.entry("ffs", "for fucks sake"),
            Map.entry("goat", "greatest of all time"), Map.entry("hbd", "happy birthday"),
            Map.entry("mend", "Mending enchantment"));

    private TranslationService() { }

    public static boolean bypassing() { return bypass; }

    public static boolean onIncoming(String raw, boolean signedPlayerMessage) {
        return onIncoming(Component.literal(raw == null ? "" : raw), signedPlayerMessage);
    }

    public static boolean onIncoming(Component component, boolean signedPlayerMessage) {
        if (bypass || !PhazeRuntime.enabled("translator")) return false;
        if (component == null || isClientSystemMessage(component)) return false;
        String raw = component.getString();
        if (PhazeRuntime.multiContains("translator", "Translation Options", "Only Players")
                && !signedPlayerMessage && !isPlayerChat(raw)) return false;
        int minimum = Math.max(1, (int)Math.round(PhazeRuntime.number("translator", "Min Length")));
        String original = raw == null ? "" : raw.strip();
        if (translationWeight(original) < minimum || original.startsWith("[Translation]")) return false;
        MessageParts parts = splitNickname(original);
        if (translationWeight(parts.body()) < minimum || symbolic(parts.body())) return false;
        boolean replace = PhazeRuntime.multiContains("translator", "Translation Options", "Replace Message");
        String target = code(PhazeRuntime.text("translator", "Target Language"), "ru");
        boolean auto = PhazeRuntime.multiContains("translator", "Translation Options", "Auto-Detect Source");
        String source = auto ? "auto" : code(PhazeRuntime.text("translator", "Source Language"), "en");
        String text = PhazeRuntime.multiContains("translator", "Translation Options", "Expand Slang")
                && (source.equals("auto") || source.equals("en")) && asciiLettersOnly(parts.body())
                ? expandSlang(parts.body()) : parts.body();
        Request request = new Request(component.copy(), original, parts.prefix(), target, replace,
                PhazeRuntime.multiContains("translator", "Translation Options", "Skip Same Language"),
                PhazeRuntime.multiContains("translator", "Translation Options", "Show Direction"),
                PhazeRuntime.multiContains("translator", "Translation Options", "Show Original On Hover"),
                Minecraft.getInstance().getConnection());
        String provider = PhazeRuntime.text("translator", "Provider");
        String key = provider + '|' + source + '|' + target + '|' + text;
        Translation cached;
        synchronized (CACHE) { cached = CACHE.get(key); }
        if (cached != null) post(request, cached);
        else {
            if (PENDING.incrementAndGet() > 32) {
                PENDING.decrementAndGet();
                return false;
            }
            WORKERS.execute(() -> {
                try {
                    Translation result = provider.equalsIgnoreCase("Apify")
                            ? translateApify(text, source, target) : translateGoogle(text, source, target);
                    if (result == null || result.text().isBlank()) {
                        if (replace) postOriginal(request);
                        return;
                    }
                    synchronized (CACHE) { CACHE.put(key, result); }
                    post(request, result);
                } finally { PENDING.decrementAndGet(); }
            });
        }
        return replace;
    }

    private static Translation translateGoogle(String text, String source, String target) {
        try {
            String uri = "https://translate.googleapis.com/translate_a/single?client=gtx&dt=t&sl=" + source
                    + "&tl=" + target + "&q=" + URLEncoder.encode(text, StandardCharsets.UTF_8);
            HttpRequest request = HttpRequest.newBuilder(URI.create(uri)).timeout(Duration.ofSeconds(8))
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0.0.0 Safari/537.36")
                    .header("Accept", "application/json").GET().build();
            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return null;
            String body = response.body();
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

    private static void post(Request request, Translation translation) {
        String displayed = request.prefix() + translation.text();
        if (displayed.equalsIgnoreCase(request.raw())
                || request.skipSame() && translation.source().equalsIgnoreCase(request.target())) {
            if (request.replace()) postOriginal(request);
            return;
        }
        String suffix = request.direction() ? " (" + translation.source() + "2" + request.target() + ')' : "";
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.gui == null || minecraft.getConnection() != request.connection()) return;
            bypass = true;
            try {
                Component result = !PhazeRuntime.enabled("translator") && request.replace() ? request.original()
                        : Component.literal("[Translation] " + displayed + suffix);
                if (!PhazeRuntime.enabled("translator") && !request.replace()) return;
                if (request.hover()) {
                    result = result.copy().withStyle(style -> style.withHoverEvent(
                            new HoverEvent.ShowText(request.original())));
                }
                minecraft.gui.hud.getChat().addClientSystemMessage(result);
            } finally { bypass = false; }
        });
    }

    private static void postOriginal(Request request) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.gui == null || minecraft.getConnection() != request.connection()) return;
            bypass = true;
            try {
                minecraft.gui.hud.getChat().addClientSystemMessage(request.original());
            } finally { bypass = false; }
        });
    }

    private static MessageParts splitNickname(String text) {
        if (!PhazeRuntime.multiContains("translator", "Translation Options", "Skip Nicknames")) {
            return new MessageParts("", text);
        }
        Matcher match = HEADER.matcher(text);
        if (match.matches()) return splitAt(text, match.end(1));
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
        String normalized = name.strip().toLowerCase(Locale.ROOT);
        if (normalized.equals("zh") || normalized.startsWith("zh-") || normalized.startsWith("chinese")) return "zh-CN";
        return CODES.getOrDefault(normalized, normalized.length() <= 5 ? normalized : fallback);
    }

    private record MessageParts(String prefix, String body) { }
    private record Translation(String text, String source) { }
    private record Request(Component original, String raw, String prefix, String target, boolean replace,
                           boolean skipSame, boolean direction, boolean hover, Object connection) { }

    private static boolean isPlayerChat(String text) {
        if (text.startsWith("<")) {
            int close = text.indexOf("> ");
            if (close > 1 && close < text.length() - 2) {
                String name = text.substring(1, close);
                if (!name.contains("<") && name.codePoints().anyMatch(Character::isLetter)) return true;
            }
        }
        return PLAYER_CHAT.matcher(text).matches();
    }

    private static boolean isClientSystemMessage(Component component) {
        if (!(component.getContents() instanceof TranslatableContents contents)) return false;
        String key = contents.getKey();
        for (String prefix : new String[]{"debug.", "screenshot.", "narrator.", "commands.", "key.",
                "options.", "chat.cannotSend", "chat.disabled"})
            if (key.startsWith(prefix)) return true;
        return false;
    }

    private static boolean asciiLettersOnly(String text) {
        return text.codePoints().noneMatch(cp -> Character.isLetter(cp) && (cp < 'A' || cp > 'Z') && (cp < 'a' || cp > 'z'));
    }

    private static int translationWeight(String text) {
        return text.codePoints().map(cp -> cjk(cp) ? 2 : 1).sum();
    }

    private static boolean symbolic(String text) {
        return text.codePoints().filter(Character::isLetter).map(cp -> cjk(cp) ? 2 : 1).sum() < 2;
    }

    private static boolean cjk(int cp) {
        Character.UnicodeBlock block = Character.UnicodeBlock.of(cp);
        return block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS
                || block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A
                || block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_B
                || block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS
                || block == Character.UnicodeBlock.HIRAGANA || block == Character.UnicodeBlock.KATAKANA
                || block == Character.UnicodeBlock.HANGUL_SYLLABLES;
    }
}
