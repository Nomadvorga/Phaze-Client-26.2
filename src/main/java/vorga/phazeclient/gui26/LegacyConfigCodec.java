package vorga.phazeclient.gui26;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.List;

/**
 * Bidirectional adapter for the 1.21.4 {@code Phaze/configs/*.Phaze}
 * document shape. Runtime code keeps stable 26.2 ids internally, while disk
 * files and PHAZE1 share strings remain readable by both client generations.
 */
final class LegacyConfigCodec {
    private static final String[] THEME_NAMES = {
            "Lunar Blue", "Mocha Gold", "Rose Quartz", "Emerald Frost", "Arctic Mint",
            "Crimson Silk", "Solar Ember", "Midnight Bloom", "Desert Mirage", "Sapphire Steel",
            "Velvet Plum", "Frosted Peach", "Moss Smoke", "Polar Night", "Snow", "Obsidian",
            "Nebula", "Coral", "Jade", "Sunset", "Violet", "Ocean"
    };

    private LegacyConfigCodec() {
    }

    static boolean isLegacy(JsonObject root) {
        return root != null && root.has("modules") && !root.has("enabled");
    }

    static JsonObject toSnapshot(JsonObject legacy) {
        if (!isLegacy(legacy)) return legacy == null ? new JsonObject() : legacy.deepCopy();

        JsonObject extension = object(legacy, "phaze26");
        JsonObject snapshot = extension.deepCopy();
        JsonObject enabled = new JsonObject();
        JsonObject values = object(extension, "values").deepCopy();
        JsonObject binds = new JsonObject();
        JsonObject hud = new JsonObject();
        JsonObject modules = object(legacy, "modules");

        for (LegacyModuleCatalog.ModuleInfo module : PhazeRuntime.modules()) {
            JsonObject moduleData = object(modules, module.id());
            if (moduleData.size() == 0) continue;
            if (moduleData.has("enabled")) enabled.addProperty(module.id(), moduleData.get("enabled").getAsBoolean());
            if (moduleData.has("key")) binds.addProperty(module.id(), moduleData.get("key").getAsInt());

            JsonObject settings = object(moduleData, "settings");
            if (module.id().equals("low_health_warning")) settings = CombatFeedbackRuntime.migrateLegacySettings(settings);
            for (LegacyModuleCatalog.SettingInfo setting : module.settings()) {
                readSetting(values, setting, settings);
            }

            JsonObject placement = readPlacement(moduleData, legacy);
            if (placement != null) hud.add(module.id(), placement);
        }
        // The extension stores unescaped values and disambiguates labels that
        // the older flat serializer collapsed. Prefer it on a 26.2 round trip.
        for (var entry : object(extension, "values").entrySet()) values.add(entry.getKey(), entry.getValue().deepCopy());
        snapshot.add("enabled", enabled);
        snapshot.add("values", values);
        snapshot.add("binds", binds);
        snapshot.add("hud", hud);

        JsonObject global = object(extension, "global").deepCopy();
        JsonObject themeSettings = object(object(modules, "themes"), "settings");
        if (themeSettings.has("Language")) {
            String language = themeSettings.get("Language").getAsString();
            global.addProperty("language", language.equalsIgnoreCase("Russian") || language.equals("Русский") ? 1 : 0);
        }
        if (themeSettings.has("Hud Text Color")) global.addProperty("hudTextColor", themeSettings.get("Hud Text Color").getAsInt());
        if (legacy.has("theme")) global.addProperty("theme", themeIndex(legacy.get("theme").getAsString()));
        if (legacy.has("blurRadius")) global.addProperty("blur", legacy.get("blurRadius").getAsDouble() / 32.0D);
        if (legacy.has("customMainMenuEnabled")) global.addProperty("customMainMenu", legacy.get("customMainMenuEnabled").getAsBoolean());
        if (legacy.has("menuPanoramaSpeed")) global.addProperty("menuPanoramaSpeed", legacy.get("menuPanoramaSpeed").getAsDouble());
        if (legacy.has("menuGuiFpsLimit")) global.addProperty("menuFps", legacy.get("menuGuiFpsLimit").getAsDouble());
        if (legacy.has("menuGuiScale")) global.addProperty("menuScale", legacy.get("menuGuiScale").getAsDouble());
        if (legacy.has("menuPanoramaPreset")) global.addProperty("menuPanoramaName", legacy.get("menuPanoramaPreset").getAsString());
        snapshot.add("global", global);
        return snapshot;
    }

    static JsonObject fromSnapshot(JsonObject snapshot) {
        if (isLegacy(snapshot)) return snapshot.deepCopy();
        JsonObject legacy = new JsonObject();
        JsonObject enabled = object(snapshot, "enabled");
        JsonObject values = object(snapshot, "values");
        JsonObject binds = object(snapshot, "binds");
        JsonObject hud = object(snapshot, "hud");
        JsonObject modules = new JsonObject();

        for (LegacyModuleCatalog.ModuleInfo module : PhazeRuntime.modules()) {
            JsonObject moduleData = new JsonObject();
            moduleData.addProperty("enabled", enabled.has(module.id())
                    ? enabled.get(module.id()).getAsBoolean() : module.enabledByDefault());
            moduleData.addProperty("key", binds.has(module.id()) ? binds.get(module.id()).getAsInt() : 0);

            JsonObject placement = object(hud, module.id());
            float xRatio = number(placement, "x", module.hudXRatio());
            float yRatio = number(placement, "y", module.hudYRatio());
            float scale = number(placement, "scale", module.hudScale());
            moduleData.addProperty("hud_x", xRatio * 1920.0F);
            moduleData.addProperty("hud_y", yRatio * 1080.0F);
            moduleData.addProperty("hud_ref_w", 1920);
            moduleData.addProperty("hud_ref_h", 1080);
            moduleData.addProperty("hud_x_ratio", xRatio);
            moduleData.addProperty("hud_y_ratio", yRatio);
            moduleData.addProperty("hud_scale", scale);

            JsonObject settings = new JsonObject();
            for (LegacyModuleCatalog.SettingInfo setting : module.settings()) {
                writeSetting(settings, setting, values);
            }
            moduleData.add("settings", settings);
            modules.add(module.id(), moduleData);
        }
        legacy.add("modules", modules);
        // Older clients ignore this field. Preserve settings that their flat
        // format cannot represent (GUI preferences and duplicate control names).
        JsonObject extension = new JsonObject();
        extension.add("global", object(snapshot, "global").deepCopy());
        extension.add("values", object(snapshot, "values").deepCopy());
        legacy.add("phaze26", extension);

        JsonObject global = object(snapshot, "global");
        int theme = (int)Math.round(number(global, "theme", 0));
        legacy.addProperty("theme", THEME_NAMES[Math.max(0, Math.min(THEME_NAMES.length - 1, theme))]);
        legacy.addProperty("blurRadius", number(global, "blur", .5F) * 32.0F);
        legacy.addProperty("customMainMenuEnabled", bool(global, "customMainMenu", true));
        legacy.addProperty("menuPanoramaSpeed", number(global, "menuPanoramaSpeed", 10));
        legacy.addProperty("menuGuiFpsLimit", number(global, "menuFps", 60));
        legacy.addProperty("menuGuiScale", number(global, "menuScale", 1));
        legacy.addProperty("menuPanoramaPreset", string(global, "menuPanoramaName", "Vanilla"));
        legacy.addProperty("menuPanoramaSpeedScaleVersion", 1);
        legacy.addProperty("screen_w", 1920);
        legacy.addProperty("screen_h", 1080);
        return legacy;
    }

    private static void readSetting(JsonObject target, LegacyModuleCatalog.SettingInfo setting, JsonObject source) {
        if (setting.moduleId().equals("auto_respawn")) {
            if (setting.qualifiedName().equals("Command Toggle")) {
                if (source.has("Command Enabled")) target.addProperty(setting.id(), source.get("Command Enabled").getAsBoolean());
                return;
            }
            if (setting.qualifiedName().equals("Command Text")) {
                if (source.has("Command")) target.addProperty(setting.id(), decodeText(source.get("Command").getAsString()));
                return;
            }
        }
        String sourceName = source.has(setting.qualifiedName()) ? setting.qualifiedName() : setting.name();
        if (!source.has(sourceName)) return;
        JsonElement element = source.get(sourceName);
        switch (setting.kind()) {
            case BUTTON -> {
                return;
            }
            case GROUP, ITEM -> {
                if (!element.isJsonObject()) {
                    if (element.isJsonPrimitive()) target.addProperty(setting.id(), element.getAsBoolean());
                    return;
                }
                JsonObject group = element.getAsJsonObject();
                String stateKey = setting.kind() == LegacyModuleCatalog.Kind.ITEM ? "enabled" : "state";
                if (group.has(stateKey)) target.addProperty(setting.id(), group.get(stateKey).getAsBoolean());
                for (LegacyModuleCatalog.SettingInfo child : setting.children()) {
                    if (group.has(child.name())) addDecoded(target, child, group.get(child.name()));
                }
            }
            default -> addDecoded(target, setting, element);
        }
    }

    private static void addDecoded(JsonObject target, LegacyModuleCatalog.SettingInfo setting, JsonElement value) {
        try {
            switch (setting.kind()) {
                case BOOLEAN -> target.addProperty(setting.id(), value.getAsBoolean());
                case VALUE -> target.addProperty(setting.id(), value.getAsDouble());
                case COLOR -> target.addProperty(setting.id(), value.getAsInt());
                case TEXT -> target.addProperty(setting.id(), decodeText(value.getAsString()));
                default -> target.addProperty(setting.id(), value.getAsString());
            }
        } catch (RuntimeException ignored) {
            // One malformed value must not prevent the remaining module state
            // from loading, matching the per-setting isolation in 1.21.4.
        }
    }

    private static void writeSetting(JsonObject target, LegacyModuleCatalog.SettingInfo setting, JsonObject values) {
        JsonElement value = values.has(setting.id()) ? values.get(setting.id()) : primitive(setting.defaultValue());
        if (setting.moduleId().equals("auto_respawn")) {
            if (setting.qualifiedName().equals("Command Toggle")) {
                target.addProperty("Command Enabled", value.getAsBoolean());
                return;
            }
            if (setting.qualifiedName().equals("Command Text")) {
                target.addProperty("Command", encodeText(value.getAsString()));
                return;
            }
        }
        switch (setting.kind()) {
            case BUTTON -> {
                return;
            }
            case GROUP, ITEM -> {
                if (setting.kind() == LegacyModuleCatalog.Kind.ITEM
                        && setting.moduleId().equals("item_highlighter")
                        && setting.name().startsWith("Custom Item ")) {
                    LegacyModuleCatalog.SettingInfo active = setting.children().stream()
                            .filter(child -> child.name().equals("active")).findFirst().orElse(null);
                    JsonElement activeValue = active != null && values.has(active.id())
                            ? values.get(active.id()) : primitive(false);
                    if (!activeValue.getAsBoolean()) {
                        target.addProperty(setting.name(), false);
                        return;
                    }
                }
                JsonObject group = new JsonObject();
                group.addProperty(setting.kind() == LegacyModuleCatalog.Kind.ITEM ? "enabled" : "state", value.getAsBoolean());
                for (LegacyModuleCatalog.SettingInfo child : setting.children()) {
                    JsonElement childValue = values.has(child.id()) ? values.get(child.id()) : primitive(child.defaultValue());
                    group.add(child.name(), encodeValue(child, childValue));
                }
                target.add(setting.name(), group);
            }
            default -> {
                target.add(setting.name(), encodeValue(setting, value));
                if (!setting.qualifiedName().equals(setting.name())) {
                    target.add(setting.qualifiedName(), encodeValue(setting, value));
                }
            }
        }
    }

    private static JsonElement encodeValue(LegacyModuleCatalog.SettingInfo setting, JsonElement value) {
        if (setting.kind() == LegacyModuleCatalog.Kind.TEXT) {
            return primitive(encodeText(value.getAsString()));
        }
        return value.deepCopy();
    }

    private static JsonObject readPlacement(JsonObject module, JsonObject root) {
        if (module.has("hud_x_ratio") && module.has("hud_y_ratio")) {
            JsonObject result = new JsonObject();
            result.addProperty("x", module.get("hud_x_ratio").getAsFloat());
            result.addProperty("y", module.get("hud_y_ratio").getAsFloat());
            result.addProperty("scale", number(module, "hud_scale", 1));
            return result;
        }
        if (!module.has("hud_x") || !module.has("hud_y")) return null;
        float refW = number(module, "hud_ref_w", number(root, "screen_w", 1920));
        float refH = number(module, "hud_ref_h", number(root, "screen_h", 1080));
        JsonObject result = new JsonObject();
        result.addProperty("x", clamp01(module.get("hud_x").getAsFloat() / Math.max(1, refW)));
        result.addProperty("y", clamp01(module.get("hud_y").getAsFloat() / Math.max(1, refH)));
        result.addProperty("scale", number(module, "hud_scale", 1));
        return result;
    }

    private static JsonElement primitive(Object value) {
        if (value instanceof Boolean bool) return new com.google.gson.JsonPrimitive(bool);
        if (value instanceof Number number) return new com.google.gson.JsonPrimitive(number);
        return new com.google.gson.JsonPrimitive(String.valueOf(value));
    }

    private static JsonObject object(JsonObject parent, String name) {
        return parent != null && parent.has(name) && parent.get(name).isJsonObject()
                ? parent.getAsJsonObject(name) : new JsonObject();
    }

    private static float number(JsonObject object, String name, float fallback) {
        try { return object.has(name) ? object.get(name).getAsFloat() : fallback; }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static boolean bool(JsonObject object, String name, boolean fallback) {
        try { return object.has(name) ? object.get(name).getAsBoolean() : fallback; }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static String string(JsonObject object, String name, String fallback) {
        try { return object.has(name) ? object.get(name).getAsString() : fallback; }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static int themeIndex(String name) {
        for (int i = 0; i < THEME_NAMES.length; i++) if (THEME_NAMES[i].equalsIgnoreCase(name)) return i;
        return 0;
    }

    private static String encodeText(String text) {
        return text == null ? "" : text.replace(" ", "%%").replace("/", "++");
    }

    private static String decodeText(String text) {
        return text == null ? "" : text.replace("%%", " ").replace("++", "/");
    }

    private static float clamp01(float value) {
        return Math.max(0, Math.min(1, value));
    }
}
