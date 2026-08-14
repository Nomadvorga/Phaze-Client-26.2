package vorga.phazeclient.gui26.remote;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Remote announcement inbox ported from the 1.21.4 client. */
public final class PhazeAnnouncements {
    private static final long BANNER_MS = 10_000L;
    private static final Set<String> SEEN = new LinkedHashSet<>();
    private static final List<Banner> BANNERS = new ArrayList<>();

    private PhazeAnnouncements() { }

    public record Banner(int id, String text, int color, long shownAt, long expiresAt) {
        public float progress(long now) {
            float enter = Math.min(1.0F, (now - shownAt) / 260.0F);
            float leave = Math.min(1.0F, (expiresAt - now) / 260.0F);
            return Math.max(0.0F, Math.min(enter, leave));
        }
    }

    public static synchronized List<Banner> activeBanners() {
        long now = System.currentTimeMillis();
        BANNERS.removeIf(banner -> now >= banner.expiresAt());
        return List.copyOf(BANNERS);
    }

    public static synchronized void dismiss(int id) {
        BANNERS.removeIf(banner -> banner.id() == id);
    }

    public static void acceptAll(JsonElement element) {
        if (!(element instanceof JsonArray array)) return;
        for (JsonElement entry : array) if (entry.isJsonObject()) accept(entry.getAsJsonObject());
    }

    public static void accept(JsonObject json) {
        if (json == null || !json.has("id") || !json.has("text")) return;
        final int id;
        final int repeat;
        try {
            id = json.get("id").getAsInt();
            repeat = json.has("repeatCount") ? json.get("repeatCount").getAsInt() : 0;
        } catch (RuntimeException malformed) {
            return;
        }
        synchronized (PhazeAnnouncements.class) {
            if (!SEEN.add(id + ":" + repeat)) return;
        }
        String text = string(json, "text");
        if (text == null) return;
        int color = color(string(json, "color"));
        String sound = string(json, "sound");
        String chat = json.has("chatEnabled") && json.get("chatEnabled").getAsBoolean()
                ? string(json, "chatText") : null;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) return;
        minecraft.execute(() -> {
            long now = System.currentTimeMillis();
            synchronized (PhazeAnnouncements.class) {
                BANNERS.add(new Banner(id, text, color, now, now + BANNER_MS));
            }
            playSound(minecraft, sound);
            if (chat != null && minecraft.player != null) {
                minecraft.player.sendSystemMessage(Component.literal("Phaze Client · " + chat));
            }
        });
    }

    private static void playSound(Minecraft minecraft, String key) {
        SoundEvent sound = switch (key == null ? "" : key) {
            case "ping" -> SoundEvents.NOTE_BLOCK_PLING.value();
            case "levelup" -> SoundEvents.PLAYER_LEVELUP;
            case "bell" -> SoundEvents.NOTE_BLOCK_BELL.value();
            case "chime" -> SoundEvents.AMETHYST_BLOCK_CHIME;
            case "xp" -> SoundEvents.EXPERIENCE_ORB_PICKUP;
            case "challenge" -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
            case "click" -> SoundEvents.UI_BUTTON_CLICK.value();
            default -> null;
        };
        if (sound != null) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, 1.0F));
    }

    private static String string(JsonObject object, String field) {
        if (!object.has(field) || object.get(field).isJsonNull()) return null;
        String value = object.get(field).getAsString().trim();
        return value.isEmpty() ? null : value;
    }

    private static int color(String key) {
        return switch (key == null ? "" : key) {
            case "gray" -> 0xFF9CA3AF;
            case "red" -> 0xFFFF5555;
            case "orange" -> 0xFFFFA33F;
            case "yellow" -> 0xFFFFD93D;
            case "green" -> 0xFF4ADE80;
            case "aqua" -> 0xFF3FE0D0;
            case "blue" -> 0xFF5B9DFF;
            case "purple" -> 0xFFB57BFF;
            case "pink" -> 0xFFFF7BC2;
            default -> 0xFFFFFFFF;
        };
    }
}
