package vorga.phazeclient.base.util;

import org.joml.Matrix4f;
import vorga.phazeclient.implement.menu.UiMsdfIconAtlas;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/**
 * Shared badge helpers for marking known Phaze users in vanilla text
 * surfaces (chat, tab list, world nametags) without rewriting the
 * actual glyph stream into a custom font/icon character.
 */
public final class PhazeBadgeUtil {
    public static final Identifier BADGE_ICON = Identifier.fromNamespaceAndPath("phaze", "textures/menu/phaze_brand.png");
    public static final String BADGE_GLYPH = "\uE000";
    private static final String BADGE_PADDING = "  ";
    private static final Pattern LEADING_TAGS = Pattern.compile("^(?:\\[[^\\]]*]\\s*)+");
    private static final FormattedCharSequence CHAT_BADGE_TEXT = Component.literal(BADGE_GLYPH).getVisualOrderText();

    private PhazeBadgeUtil() {
    }

    public static boolean isPhazeUser(String username) {
        return vorga.phazeclient.gui26.remote.RemoteRulesService.getInstance().isKnownClientUser(username);
    }

    public static boolean hasBadgePadding(Component text) {
        return text != null && hasBadgePadding(text.getString());
    }

    public static boolean hasBadgePadding(String text) {
        return text != null && text.startsWith(BADGE_PADDING);
    }

    public static Component withBadgePadding(Component text) {
        return withBadgePadding(text, BADGE_PADDING.length());
    }

    public static Component withBadgePadding(Component text, int spaces) {
        if (text == null || hasBadgePadding(text)) {
            return text;
        }
        MutableComponent prefixed = Component.literal(" ".repeat(Math.max(1, spaces)));
        prefixed.append(text.copy());
        return prefixed;
    }

    public static String extractChatSender(String flat) {
        if (flat == null || flat.isBlank()) {
            return null;
        }

        String trimmed = stripBadgePadding(flat).stripLeading();
        if (trimmed.startsWith("<")) {
            int close = trimmed.indexOf('>');
            if (close > 1) {
                return sanitizeUsername(trimmed.substring(1, close));
            }
        }

        int separator = findHeaderSeparator(trimmed, 80);
        if (separator < 0) {
            return findKnownUserNearChatStart(trimmed);
        }

        String header = trimmed.substring(0, separator).trim();
        String detected = findKnownUserNearChatStart(header);
        if (detected != null) {
            return detected;
        }

        header = LEADING_TAGS.matcher(header).replaceFirst("").trim();
        int trailingTag = header.lastIndexOf(']');
        if (trailingTag >= 0 && trailingTag + 1 < header.length()) {
            header = header.substring(trailingTag + 1).trim();
        }

        if (header.isEmpty()) {
            return null;
        }

        String[] tokens = header.split("\\s+");
        return tokens.length == 0 ? null : sanitizeUsername(tokens[tokens.length - 1]);
    }

    public static String extractNametagIdentity(String flat) {
        if (flat == null || flat.isBlank()) {
            return null;
        }
        String trimmed = stripBadgePadding(flat).trim();
        int suffix = trimmed.indexOf(" | ");
        if (suffix > 0) {
            trimmed = trimmed.substring(0, suffix);
        }
        String direct = sanitizeUsername(trimmed);
        if (direct != null && isPhazeUser(direct)) {
            return direct;
        }

        String embedded = PhazePlayerPresence.getInstance().findKnownUserInText(trimmed);
        if (embedded != null) {
            return embedded;
        }

        return direct;
    }

    public static float guiBadgeSize(Font renderer) {
        if (renderer == null) {
            return 12.0F;
        }
        return Math.max(8.0F, renderer.lineHeight - 1.0F) * 1.5F;
    }

    public static int alphaWhite(int color) {
        return (color & 0xFF000000) | 0x00FFFFFF;
    }

    public static void drawGuiBadge(GuiGraphics context, float x, float y, float size, int color) {
        UiMsdfIconAtlas.renderIcon(context, BADGE_ICON, x, y, size, size, color, true);
    }

    public static void drawChatBadgeAsText(GuiGraphics context, Font renderer, float x, float y, int color) {
        float scale = 1.0F / 1.1F;
        // 1.21.11: DrawContext.getMatrices() is a 2D Matrix3x2fStack - the Z argument of
        // translate/scale is gone. Both were no-ops here (z == 0 / z == 1), so behaviour is identical.
        context.pose().pushMatrix();
        context.pose().translate((float) Math.round(x), (float) Math.round(y + 1.0F));
        context.pose().scale(scale, scale);
        context.drawString(renderer, CHAT_BADGE_TEXT, 0, 0, color, false);
        context.pose().popMatrix();
    }

    public static void drawWorldBadge(
            Matrix4f matrix,
            MultiBufferSource vertexConsumers,
            Font.DisplayMode layerType,
            float x,
            float y,
            float size,
            int light,
            int color
    ) {
        VertexConsumer vertexConsumer = vertexConsumers.getBuffer(resolveTextRenderLayer(layerType));
        vertexConsumer.addVertex(matrix, x, y, 0.0F).setColor(color).setUv(0.0F, 0.0F).setLight(light);
        vertexConsumer.addVertex(matrix, x, y + size, 0.0F).setColor(color).setUv(0.0F, 1.0F).setLight(light);
        vertexConsumer.addVertex(matrix, x + size, y + size, 0.0F).setColor(color).setUv(1.0F, 1.0F).setLight(light);
        vertexConsumer.addVertex(matrix, x + size, y, 0.0F).setColor(color).setUv(1.0F, 0.0F).setLight(light);
    }

    private static String stripBadgePadding(String text) {
        if (text == null) {
            return null;
        }
        return text.startsWith(BADGE_PADDING) ? text.substring(BADGE_PADDING.length()) : text;
    }

    private static int findHeaderSeparator(String text, int maxChars) {
        int limit = Math.min(text.length(), maxChars);
        for (int i = 0; i < limit; i++) {
            char c = text.charAt(i);
            if (c == ':' || c == '»' || c == '>' || c == '\u203A' || c == '\u2192' || c == '\u279C' || c == '\u27A4' || c == '\u27A1') {
                return i;
            }
        }
        return -1;
    }

    private static String findKnownUserNearChatStart(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String head = text.substring(0, Math.min(text.length(), 96)).trim();
        if (head.isEmpty()) {
            return null;
        }
        return PhazePlayerPresence.getInstance().findKnownUserInText(head);
    }

    private static String sanitizeUsername(String raw) {
        if (raw == null) {
            return null;
        }

        int start = 0;
        int end = raw.length();
        while (start < end && !isUsernameChar(raw.charAt(start))) {
            start++;
        }
        while (end > start && !isUsernameChar(raw.charAt(end - 1))) {
            end--;
        }
        if (start >= end) {
            return null;
        }

        String candidate = raw.substring(start, end).trim();
        return candidate.isEmpty() ? null : candidate.toLowerCase(Locale.ROOT);
    }

    private static boolean isUsernameChar(char c) {
        return c == '_' || Character.isLetterOrDigit(c);
    }

    private static RenderType resolveTextRenderLayer(Font.DisplayMode layerType) {
        // 1.21.11: the RenderLayer static factories moved to net.minecraft.client.render.RenderLayers
        // (getTextX -> textX). Same memoized instances, same blend/depth semantics.
        return switch (layerType) {
            case SEE_THROUGH -> RenderTypes.textSeeThrough(BADGE_ICON);
            case POLYGON_OFFSET -> RenderTypes.textPolygonOffset(BADGE_ICON);
            case NORMAL -> RenderTypes.text(BADGE_ICON);
        };
    }
}
