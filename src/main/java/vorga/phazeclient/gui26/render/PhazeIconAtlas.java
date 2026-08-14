package vorga.phazeclient.gui26.render;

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

/** Original 1.21.11 RGB-MSDF icon atlas and exact UV metadata. */
final class PhazeIconAtlas {
    private static PhazeIconAtlas instance;
    private final Identifier textureId = Identifier.fromNamespaceAndPath("phaze", "msdf/ui_icons.png");
    private final Map<String, Icon> icons = new HashMap<>();

    private PhazeIconAtlas() {
        Identifier dataId = Identifier.fromNamespaceAndPath("phaze", "msdf/ui_icons.json");
        try {
            Resource resource = Minecraft.getInstance().getResourceManager().getResource(dataId).orElseThrow();
            JsonObject root;
            try (InputStreamReader reader = new InputStreamReader(resource.open(), StandardCharsets.UTF_8)) {
                root = JsonParser.parseReader(reader).getAsJsonObject();
            }
            JsonObject atlas = root.getAsJsonObject("atlas");
            float width = atlas.get("width").getAsFloat();
            float height = atlas.get("height").getAsFloat();
            for (JsonElement element : root.getAsJsonArray("icons")) {
                JsonObject entry = element.getAsJsonObject();
                JsonObject bounds = entry.getAsJsonObject("atlasBounds");
                float aspect = entry.get("contentAspectRatio").getAsFloat();
                icons.put(entry.get("id").getAsString(), new Icon(
                        (bounds.get("left").getAsFloat() + 1) / width,
                        (bounds.get("top").getAsFloat() + 1) / height,
                        (bounds.get("right").getAsFloat() - 1) / width,
                        (bounds.get("bottom").getAsFloat() - 1) / height,
                        aspect > 0 ? aspect : 1));
            }
        } catch (Exception exception) {
            throw new IllegalStateException("Could not load the original Phaze icon atlas", exception);
        }
    }

    static PhazeIconAtlas get() {
        if (instance == null) instance = new PhazeIconAtlas();
        return instance;
    }

    Icon icon(String id) {
        return icons.get(id);
    }

    AbstractTexture texture() {
        return Minecraft.getInstance().getTextureManager().getTexture(textureId);
    }

    record Icon(float minU, float minV, float maxU, float maxV, float aspect) { }
}
