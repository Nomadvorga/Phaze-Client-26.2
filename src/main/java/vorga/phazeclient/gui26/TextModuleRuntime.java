package vorga.phazeclient.gui26;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Styled-component ports of Mention Highlight and Nick Hider. */
public final class TextModuleRuntime {
    private static final long ECHO_WINDOW_MS = 2_000L;
    private static final long SOUND_COOLDOWN_MS = 350L;
    private static volatile String lastOutgoing = "";
    private static volatile long lastOutgoingAt;
    private static long lastMentionSoundAt;

    private TextModuleRuntime() { }

    public static void markOutgoing(String text) {
        if (!PhazeRuntime.enabled("mention_highlight")) return;
        lastOutgoing = normalize(text);
        lastOutgoingAt = System.currentTimeMillis();
    }

    public static Component processIncoming(Component original) {
        if (original == null) return null;
        Component result = mention(original);
        return hideNick(result);
    }

    public static Component decorateNametag(Component original) {
        if (original == null) return null;
        Component result = hideNick(original);
        if (!PhazeRuntime.enabled("totem_tracker")
                || !PhazeRuntime.bool("totem_tracker", "Nametag Suffix")) return result;
        String name = original.getString();
        int losses = UtilityModuleRuntime.totemLosses(name);
        if (losses <= 0) return result;
        return result.copy().append(Component.literal(" | -" + losses).withColor(0xFF5555));
    }

    public static Component hideNick(Component original) {
        if (!PhazeRuntime.enabled("nick_hider")) return original;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getUser() == null) return original;
        String name = minecraft.getUser().getName();
        if (name == null || name.isEmpty()) return original;
        String full = original.getString();
        List<Integer> matches = exactMatches(full, name);
        if (matches.isEmpty()) return original;
        String replacement = PhazeRuntime.text("nick_hider", "Replacement");
        Set<Integer> starts = new HashSet<>(matches);
        MutableComponent rebuilt = Component.empty();
        int[] global = {0};
        int[] skip = {0};
        original.visit((style, fragment) -> {
            StringBuilder output = new StringBuilder(fragment.length());
            for (int i = 0; i < fragment.length(); i++) {
                int position = global[0]++;
                if (skip[0] > 0) {
                    skip[0]--;
                } else if (starts.contains(position)) {
                    output.append(replacement);
                    skip[0] = name.length() - 1;
                } else output.append(fragment.charAt(i));
            }
            if (!output.isEmpty()) rebuilt.append(Component.literal(output.toString()).setStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        return rebuilt;
    }

    private static Component mention(Component original) {
        if (!PhazeRuntime.enabled("mention_highlight")) return original;
        String flat = original.getString();
        List<Pattern> triggers = mentionTriggers();
        if (triggers.isEmpty() || triggers.stream().noneMatch(pattern -> pattern.matcher(flat).find())) return original;
        Minecraft minecraft = Minecraft.getInstance();
        String self = minecraft.getUser() == null ? "" : minecraft.getUser().getName();
        if (!self.isEmpty() && selfAuthored(flat, self)) return original;
        long now = System.currentTimeMillis();
        String normalized = normalize(flat);
        if (!lastOutgoing.isEmpty() && now - lastOutgoingAt <= ECHO_WINDOW_MS
                && matchesOutgoingEcho(normalized, lastOutgoing)) {
            lastOutgoing = "";
            return original;
        }
        if (PhazeRuntime.bool("mention_highlight", "Play Sound")
                && now - lastMentionSoundAt >= SOUND_COOLDOWN_MS) {
            float volume = (float)Math.max(0.0, Math.min(1.0,
                    PhazeRuntime.number("mention_highlight", "Volume")));
            float pitch = (float)Math.max(.5, Math.min(2.0,
                    PhazeRuntime.number("mention_highlight", "Pitch")));
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(
                    SoundEvents.NOTE_BLOCK_PLING.value(), pitch, volume));
            lastMentionSoundAt = now;
        }
        boolean recolor = PhazeRuntime.bool("mention_highlight", "Recolor Match");
        boolean bold = PhazeRuntime.bool("mention_highlight", "Bold");
        boolean underline = PhazeRuntime.bool("mention_highlight", "Underline");
        if (!recolor && !bold && !underline) return original;
        Pattern combined = combine(triggers);
        MutableComponent rebuilt = Component.empty();
        original.visit((base, fragment) -> {
            Matcher matcher = combined.matcher(fragment);
            int cursor = 0;
            while (matcher.find()) {
                if (matcher.start() > cursor)
                    rebuilt.append(Component.literal(fragment.substring(cursor, matcher.start())).setStyle(base));
                Style highlighted = base;
                if (recolor) highlighted = highlighted.withColor(
                        PhazeRuntime.color("mention_highlight", "Highlight Color", 0xFFFFAA00) & 0xFFFFFF);
                if (bold) highlighted = highlighted.withBold(true);
                if (underline) highlighted = highlighted.withUnderlined(true);
                rebuilt.append(Component.literal(fragment.substring(matcher.start(), matcher.end())).setStyle(highlighted));
                cursor = matcher.end();
            }
            if (cursor < fragment.length()) rebuilt.append(Component.literal(fragment.substring(cursor)).setStyle(base));
            return Optional.empty();
        }, Style.EMPTY);
        return rebuilt;
    }

    private static List<Pattern> mentionTriggers() {
        List<Pattern> result = new ArrayList<>();
        Minecraft minecraft = Minecraft.getInstance();
        if (PhazeRuntime.bool("mention_highlight", "Match Your Username") && minecraft.getUser() != null) {
            String username = minecraft.getUser().getName();
            if (!username.isEmpty()) result.add(Pattern.compile(Pattern.quote(username), Pattern.CASE_INSENSITIVE));
        }
        for (String raw : PhazeRuntime.text("mention_highlight", "Extra Triggers").split(",")) {
            String trigger = raw.trim();
            if (!trigger.isEmpty()) result.add(Pattern.compile("\\b" + Pattern.quote(trigger) + "\\b",
                    Pattern.CASE_INSENSITIVE));
        }
        return result;
    }

    private static Pattern combine(List<Pattern> patterns) {
        StringBuilder expression = new StringBuilder();
        for (Pattern pattern : patterns) {
            if (!expression.isEmpty()) expression.append('|');
            expression.append("(?:").append(pattern.pattern()).append(')');
        }
        return Pattern.compile(expression.toString(), Pattern.CASE_INSENSITIVE);
    }

    private static boolean selfAuthored(String text, String name) {
        int separator = -1;
        for (int i = 0; i < Math.min(text.length(), 80); i++) {
            char c = text.charAt(i);
            if (c == ':' || c == '»' || c == '>' || c == '›') {
                separator = i;
                break;
            }
        }
        if (separator < 0) return false;
        String header = text.substring(0, separator).toLowerCase(Locale.ROOT);
        return !exactMatches(header, name.toLowerCase(Locale.ROOT)).isEmpty();
    }

    private static String normalize(String value) {
        if (value == null) return "";
        return value.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}\\s]", "")
                .trim().replaceAll("\\s+", " ");
    }

    private static boolean matchesOutgoingEcho(String incoming, String outgoing) {
        if (incoming.isEmpty() || outgoing.isEmpty()) return false;
        if (incoming.contains(outgoing) || outgoing.contains(incoming)) return true;
        if (outgoing.length() < 6) return false;
        int matches = 0;
        for (String token : outgoing.split(" ")) {
            if (token.length() >= 3 && incoming.contains(token) && ++matches >= 2) return true;
        }
        return false;
    }

    private static List<Integer> exactMatches(String text, String name) {
        List<Integer> result = new ArrayList<>();
        int from = 0;
        while (true) {
            int found = text.indexOf(name, from);
            if (found < 0) return result;
            int end = found + name.length();
            if (boundary(text, found - 1) && boundary(text, end)) result.add(found);
            from = end;
        }
    }

    private static boolean boundary(String value, int index) {
        if (index < 0 || index >= value.length()) return true;
        char c = value.charAt(index);
        return c != '_' && !Character.isLetterOrDigit(c);
    }
}
