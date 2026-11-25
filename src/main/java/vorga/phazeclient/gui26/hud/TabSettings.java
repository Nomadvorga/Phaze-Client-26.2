package vorga.phazeclient.gui26.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import vorga.phazeclient.gui26.PhazeRuntime;

import java.util.Locale;
import java.util.Optional;

/** Shared Tab Editor rules, with aliases for the older 1.21.11 setting names. */
public final class TabSettings {
    private TabSettings() { }

    public static boolean option(String name, String legacy, boolean fallback) {
        Object value = PhazeRuntime.value("tab_hud", name);
        if (value == null && legacy != null) value = PhazeRuntime.value("tab_hud", legacy);
        return value instanceof Boolean enabled ? enabled : fallback;
    }

    public static int pingColor(int latency) {
        String setting = latency < 65 ? "Low Ping Color (< 65)" : latency <= 120
                ? "Medium Ping Color (> 65)" : latency <= 250 ? "High Ping Color (> 120)"
                : "Extremely High Ping Color (> 250)";
        int fallback = latency < 65 ? 0xFF55FF55 : latency <= 120 ? 0xFFFFFF55
                : latency <= 250 ? 0xFFFF5555 : 0xFFAA0000;
        return 0xFF000000 | PhazeRuntime.color("tab_hud", setting, fallback);
    }

    public static boolean containsName(String text, String nickname) {
        if (text == null || nickname == null || nickname.isEmpty()) return false;
        String lower = text.toLowerCase(Locale.ROOT);
        String needle = nickname.toLowerCase(Locale.ROOT);
        for (int at = lower.indexOf(needle); at >= 0; at = lower.indexOf(needle, at + 1)) {
            int end = at + needle.length();
            if ((at == 0 || !nameChar(lower.charAt(at - 1)))
                    && (end == lower.length() || !nameChar(lower.charAt(end)))) return true;
        }
        return false;
    }

    public static boolean isSelf(PlayerInfo info) {
        Minecraft minecraft = Minecraft.getInstance();
        return info != null && minecraft.player != null
                && (info.getProfile().id().equals(minecraft.player.getUUID())
                || info.getProfile().name().equalsIgnoreCase(minecraft.player.getGameProfile().name()));
    }

    public static Component styleOwnName(PlayerInfo info, Component text) {
        Minecraft minecraft = Minecraft.getInstance();
        if (text == null || minecraft.player == null || !PhazeRuntime.enabled("tab_hud")
                || !option("Highlight Own Name On Tab", "Highlight Own Name", true)) return text;
        String nickname = minecraft.player.getGameProfile().name();
        if (!isSelf(info) && !containsName(text.getString(), nickname)) return text;
        int rgb = PhazeRuntime.color("tab_hud", "Tab Name Color", 0xFFFF5555) & 0xFFFFFF;
        String flat = text.getString();
        int start = flat.toLowerCase(Locale.ROOT).indexOf(nickname.toLowerCase(Locale.ROOT));
        if (start < 0) return text.copy().withColor(rgb);
        int end = start + nickname.length();
        int[] offset = {0};
        MutableComponent output = Component.empty();
        text.visit((style, part) -> {
            int from = offset[0];
            offset[0] += part.length();
            int cutStart = Math.max(start, from) - from;
            int cutEnd = Math.min(end, offset[0]) - from;
            if (cutStart >= cutEnd) {
                if (!part.isEmpty()) output.append(Component.literal(part).setStyle(style));
            } else {
                if (cutStart > 0) output.append(Component.literal(part.substring(0, cutStart)).setStyle(style));
                output.append(Component.literal(part.substring(cutStart, cutEnd)).setStyle(style.withColor(rgb)));
                if (cutEnd < part.length()) output.append(Component.literal(part.substring(cutEnd)).setStyle(style));
            }
            return Optional.empty();
        }, Style.EMPTY);
        return output;
    }

    private static boolean nameChar(char character) {
        return character == '_' || Character.isLetterOrDigit(character);
    }
}
