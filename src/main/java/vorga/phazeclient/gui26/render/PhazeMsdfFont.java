package vorga.phazeclient.gui26.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

final class PhazeMsdfFont {
    private static PhazeMsdfFont regular;
    private static PhazeMsdfFont bold;

    private final Identifier atlasId;
    private final float atlasWidth;
    private final float atlasHeight;
    private final float distanceRange;
    private final Map<Integer, Glyph> glyphs;

    private PhazeMsdfFont(String name) {
        atlasId = Identifier.fromNamespaceAndPath("minecraft", "msdf/" + name + ".png");
        Identifier dataId = Identifier.fromNamespaceAndPath("minecraft", "msdf/" + name + ".json");
        try {
            Resource resource = Minecraft.getInstance().getResourceManager().getResource(dataId).orElseThrow();
            JsonObject root;
            try (InputStreamReader reader = new InputStreamReader(resource.open(), StandardCharsets.UTF_8)) {
                root = JsonParser.parseReader(reader).getAsJsonObject();
            }
            JsonObject atlas = root.getAsJsonObject("atlas");
            atlasWidth = atlas.get("width").getAsFloat();
            atlasHeight = atlas.get("height").getAsFloat();
            distanceRange = atlas.get("distanceRange").getAsFloat();
            glyphs = readGlyphs(root.getAsJsonArray("glyphs"));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not load Phaze MSDF font " + name, exception);
        }
    }

    static PhazeMsdfFont regular() {
        if (regular == null) regular = new PhazeMsdfFont("medium");
        return regular;
    }

    static PhazeMsdfFont bold() {
        if (bold == null) bold = new PhazeMsdfFont("bold");
        return bold;
    }

    float width(String text, float size) {
        float result = 0;
        for (int index = 0; index < text.length();) {
            int codePoint = text.codePointAt(index);
            index += Character.charCount(codePoint);
            Glyph glyph = glyph(codePoint);
            if (glyph != null) result += glyph.advance * size;
        }
        return result;
    }

    /** Visible glyph bounds relative to the text origin used by {@link MsdfTextState}. */
    TextBounds textBounds(String text) {
        float top = Float.POSITIVE_INFINITY;
        float bottom = Float.NEGATIVE_INFINITY;
        if (text != null) {
            for (int index = 0; index < text.length();) {
                int codePoint = text.codePointAt(index);
                index += Character.charCount(codePoint);
                Glyph glyph = glyph(codePoint);
                Bounds plane = glyph == null ? null : glyph.plane();
                if (plane == null) continue;
                top = Math.min(top, 0.80F - plane.top());
                bottom = Math.max(bottom, 0.80F - plane.bottom());
            }
        }
        return Float.isFinite(top) && Float.isFinite(bottom)
                ? new TextBounds(top, bottom)
                : new TextBounds(0.0F, 1.0F);
    }

    Glyph glyph(int codePoint) {
        Glyph glyph = glyphs.get(codePoint);
        return glyph != null ? glyph : glyphs.get((int) '?');
    }

    AbstractTexture texture() {
        return Minecraft.getInstance().getTextureManager().getTexture(atlasId);
    }

    float atlasWidth() { return atlasWidth; }
    float atlasHeight() { return atlasHeight; }
    float distanceRange() { return distanceRange; }

    private static Map<Integer, Glyph> readGlyphs(JsonArray array) {
        Map<Integer, Glyph> result = new HashMap<>();
        for (JsonElement element : array) {
            JsonObject glyph = element.getAsJsonObject();
            int unicode = glyph.get("unicode").getAsInt();
            float advance = glyph.get("advance").getAsFloat();
            Bounds plane = bounds(glyph.getAsJsonObject("planeBounds"));
            Bounds atlas = bounds(glyph.getAsJsonObject("atlasBounds"));
            result.put(unicode, new Glyph(advance, plane, atlas));
        }
        return result;
    }

    private static Bounds bounds(JsonObject object) {
        if (object == null) return null;
        return new Bounds(object.get("left").getAsFloat(), object.get("bottom").getAsFloat(),
                object.get("right").getAsFloat(), object.get("top").getAsFloat());
    }

    record Glyph(float advance, Bounds plane, Bounds atlas) {}
    record Bounds(float left, float bottom, float right, float top) {}
    record TextBounds(float top, float bottom) {}
}
