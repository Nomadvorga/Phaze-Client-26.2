package vorga.phazeclient.gui26;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import vorga.phazeclient.gui26.remote.RemoteRulesService;

/** Shared 26.2 module state used by both Click GUI and live render hooks. */
public final class PhazeRuntime {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("phazeclient.json");
    private static final Path LEGACY_CONFIG = FabricLoader.getInstance().getConfigDir().resolve("phaze-26.2.json");
    private static final LegacyModuleCatalog.ModuleInfo[] MODULES = LegacyModuleCatalog.modules();
    private static final boolean[] ENABLED = new boolean[MODULES.length];
    private static final RuntimeValueMap VALUES = new RuntimeValueMap();
    private static final Map<String, Integer> MODULE_INDEX = new HashMap<>();
    private static final Map<String, LegacyModuleCatalog.SettingInfo> SETTINGS = new HashMap<>();
    private static final Map<String, LegacyModuleCatalog.SettingInfo> SETTINGS_BY_ID = new HashMap<>();
    private static final Map<String, Integer> BINDS = new HashMap<>();
    private static final boolean[] BIND_DOWN = new boolean[MODULES.length];
    private static final Map<String, HudPlacement> HUD = new HashMap<>();
    private static final Map<String, Object> GLOBAL = new HashMap<>();
    private static boolean loading;
    private static boolean dirty;
    private static long dirtySince;
    private static int revision;

    static {
        loading = true;
        resetGlobals();
        for (int i = 0; i < MODULES.length; i++) {
            LegacyModuleCatalog.ModuleInfo module = MODULES[i];
            MODULE_INDEX.put(module.id(), i);
            ENABLED[i] = module.enabledByDefault();
            BINDS.put(module.id(), 0);
            HUD.put(module.id(), new HudPlacement(module.hudXRatio(), module.hudYRatio(), module.hudScale()));
            for (LegacyModuleCatalog.SettingInfo setting : module.settings()) {
                SETTINGS.put(key(module.id(), setting.qualifiedName()), setting);
                SETTINGS_BY_ID.put(setting.id(), setting);
                for (LegacyModuleCatalog.SettingInfo child : setting.children()) {
                    SETTINGS.put(key(module.id(), child.qualifiedName()), child);
                    SETTINGS_BY_ID.put(child.id(), child);
                }
            }
        }
        boolean migrateLegacyConfig = !Files.isRegularFile(CONFIG) && Files.isRegularFile(LEGACY_CONFIG);
        load();
        loading = false;
        dirty = migrateLegacyConfig;
        if (migrateLegacyConfig) dirtySince = System.nanoTime();
    }

    private PhazeRuntime() {
    }

    static LegacyModuleCatalog.ModuleInfo[] modules() {
        return MODULES;
    }

    /** Stable module identifiers sent to the signed rules and HolyWorld services. */
    public static List<String> moduleIds() {
        return java.util.Arrays.stream(MODULES).map(LegacyModuleCatalog.ModuleInfo::id).toList();
    }

    static boolean[] enabledArray() {
        return ENABLED;
    }

    static Map<String, Object> settingValues() {
        return VALUES;
    }

    public static boolean enabled(String moduleId) {
        Integer index = MODULE_INDEX.get(moduleId);
        return index != null && ENABLED[index] && !RemoteRulesService.getInstance().isBlocked(moduleId);
    }

    public static void setEnabled(int index, boolean enabled) {
        if (index < 0 || index >= ENABLED.length || ENABLED[index] == enabled) return;
        if (enabled && RemoteRulesService.getInstance().isBlocked(MODULES[index].id())) return;
        ENABLED[index] = enabled;
        markDirty();
    }

    public static Object value(String moduleId, String settingName) {
        LegacyModuleCatalog.SettingInfo setting = SETTINGS.get(key(moduleId, settingName));
        return setting == null ? null : VALUES.getOrDefault(setting.id(), setting.defaultValue());
    }

    public static boolean bool(String moduleId, String settingName) {
        Object value = value(moduleId, settingName);
        return value instanceof Boolean bool ? bool : Boolean.parseBoolean(String.valueOf(value));
    }

    public static double number(String moduleId, String settingName) {
        Object value = value(moduleId, settingName);
        if (value instanceof Number number) return number.doubleValue();
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            return 0.0;
        }
    }

    public static int color(String moduleId, String settingName, int fallback) {
        Object value = value(moduleId, settingName);
        return value instanceof Number number ? number.intValue() : fallback;
    }

    public static String text(String moduleId, String settingName) {
        Object value = value(moduleId, settingName);
        return value == null ? "" : String.valueOf(value);
    }

    public static boolean multiContains(String moduleId, String settingName, String option) {
        String[] entries = text(moduleId, settingName).split(",");
        for (String entry : entries) if (entry.trim().equalsIgnoreCase(option)) return true;
        return false;
    }

    public static HudPlacement hud(String moduleId) {
        return HUD.getOrDefault(moduleId, new HudPlacement(0.03F, 0.05F, 1.0F));
    }

    public static double globalNumber(String name, double fallback) {
        Object value = GLOBAL.get(name);
        return value instanceof Number number ? number.doubleValue() : fallback;
    }

    public static boolean globalBoolean(String name, boolean fallback) {
        Object value = GLOBAL.get(name);
        return value instanceof Boolean bool ? bool : fallback;
    }

    public static int globalColor(String name, int fallback) {
        Object value = GLOBAL.get(name);
        return value instanceof Number number ? number.intValue() : fallback;
    }

    public static String globalText(String name, String fallback) {
        Object value = GLOBAL.get(name);
        return value instanceof String text ? text : fallback;
    }

    public static void setGlobal(String name, Object value) {
        if (Objects.equals(GLOBAL.get(name), value)) return;
        GLOBAL.put(name, value);
        markDirty();
    }

    /** Accent of the selected theme, as authored in {@link MenuPalettes}. */
    public static int themeAccent() {
        return MenuPalettes.byIndex(themeIndex()).chipActive();
    }

    public static int themeIndex() {
        return Math.max(0, Math.min(MenuPalettes.count() - 1, (int)Math.round(globalNumber("theme", 0))));
    }

    public static void setHud(String moduleId, float xRatio, float yRatio, float scale) {
        HUD.put(moduleId, new HudPlacement(clamp01(xRatio), clamp01(yRatio), Math.max(0.25F, Math.min(8.0F, scale))));
        markDirty();
    }

    public static void tick() {
        if (dirty && System.nanoTime() - dirtySince >= 500_000_000L) save();
        ConfigProfileService.tick();
    }

    public static int moduleKey(String moduleId) {
        return BINDS.getOrDefault(moduleId, 0);
    }

    public static void setModuleKey(String moduleId, int key) {
        if (!MODULE_INDEX.containsKey(moduleId)) return;
        if (Objects.equals(BINDS.put(moduleId, key), key)) return;
        markDirty();
    }

    public static void tickBinds(net.minecraft.client.Minecraft minecraft) {
        boolean inGame = minecraft.player != null && minecraft.gui.screen() == null;
        for (int index = 0; index < MODULES.length; index++) {
            int key = moduleKey(MODULES[index].id());
            boolean down = key > 0 && BindKeyUtil.down(minecraft, key);
            if (inGame && down && !BIND_DOWN[index]) setEnabled(index, !ENABLED[index]);
            BIND_DOWN[index] = down;
        }
    }

    public static void save() {
        if (!dirty && Files.exists(CONFIG)) return;
        try {
            Files.createDirectories(CONFIG.getParent());
            Path temporary = CONFIG.resolveSibling(CONFIG.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(temporary)) {
                GSON.toJson(snapshot(), writer);
            }
            Path backup = CONFIG.resolveSibling(CONFIG.getFileName() + ".bak");
            if (Files.isRegularFile(CONFIG)) {
                try {
                    Files.move(CONFIG, backup, StandardCopyOption.REPLACE_EXISTING);
                } catch (Exception ignored) {
                    // A locked backup must not prevent replacing the primary.
                }
            }
            try {
                Files.move(temporary, CONFIG, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, CONFIG, StandardCopyOption.REPLACE_EXISTING);
            }
            dirty = false;
        } catch (Exception ignored) {
            // Runtime rendering must not fail because a config directory is read-only.
        }
    }

    public static JsonObject snapshot() {
        JsonObject root = new JsonObject();
        JsonObject enabled = new JsonObject();
        for (int i = 0; i < MODULES.length; i++) enabled.addProperty(MODULES[i].id(), ENABLED[i]);
        root.add("enabled", enabled);
        JsonObject binds = new JsonObject();
        BINDS.forEach(binds::addProperty);
        root.add("binds", binds);
        JsonObject values = new JsonObject();
        VALUES.forEach((id, value) -> addPrimitive(values, id, value));
        root.add("values", values);
        JsonObject global = new JsonObject();
        GLOBAL.forEach((name, value) -> addPrimitive(global, name, value));
        root.add("global", global);
        JsonObject hud = new JsonObject();
        HUD.forEach((id, placement) -> {
            JsonObject entry = new JsonObject();
            entry.addProperty("x", placement.xRatio());
            entry.addProperty("y", placement.yRatio());
            entry.addProperty("scale", placement.scale());
            hud.add(id, entry);
        });
        root.add("hud", hud);
        return root;
    }

    public static void applySnapshot(JsonObject root) {
        if (root == null) return;
        loading = true;
        try {
            // A profile is a complete state, not a patch over the previously
            // selected one. Reset first exactly like 1.21.4 ConfigManager's
            // applyInCodeDefaults pass so omitted keys cannot leak between
            // configs.
            VALUES.clear();
            resetGlobals();
            for (int i = 0; i < MODULES.length; i++) {
                LegacyModuleCatalog.ModuleInfo module = MODULES[i];
                ENABLED[i] = module.enabledByDefault();
                BINDS.put(module.id(), 0);
                HUD.put(module.id(), new HudPlacement(module.hudXRatio(), module.hudYRatio(), module.hudScale()));
            }
            JsonObject enabled = object(root, "enabled");
            for (int i = 0; i < MODULES.length; i++) {
                String id = MODULES[i].id();
                if (enabled.has(id)) {
                    try { ENABLED[i] = enabled.get(id).getAsBoolean(); }
                    catch (RuntimeException ignored) { }
                }
            }
            JsonObject values = object(root, "values");
            JsonObject binds = object(root, "binds");
            for (var entry : binds.entrySet()) {
                if (MODULE_INDEX.containsKey(entry.getKey())) {
                    try { BINDS.put(entry.getKey(), entry.getValue().getAsInt()); }
                    catch (RuntimeException ignored) { }
                }
            }
            for (var entry : values.entrySet()) {
                LegacyModuleCatalog.SettingInfo setting = settingById(entry.getKey());
                if (setting != null) {
                    try { VALUES.put(entry.getKey(), decode(entry.getValue(), setting.defaultValue())); }
                    catch (RuntimeException ignored) { }
                }
            }
            JsonObject global = object(root, "global");
            for (var entry : global.entrySet()) {
                Object fallback = GLOBAL.get(entry.getKey());
                if (fallback != null) {
                    try { GLOBAL.put(entry.getKey(), decode(entry.getValue(), fallback)); }
                    catch (RuntimeException ignored) { }
                }
            }
            JsonObject hud = object(root, "hud");
            for (var entry : hud.entrySet()) {
                if (!HUD.containsKey(entry.getKey()) || !entry.getValue().isJsonObject()) continue;
                JsonObject value = entry.getValue().getAsJsonObject();
                HudPlacement old = HUD.get(entry.getKey());
                try { HUD.put(entry.getKey(), new HudPlacement(
                        value.has("x") ? clamp01(value.get("x").getAsFloat()) : old.xRatio(),
                        value.has("y") ? clamp01(value.get("y").getAsFloat()) : old.yRatio(),
                        value.has("scale") ? Math.max(.25F, Math.min(8F, value.get("scale").getAsFloat())) : old.scale()));
                } catch (RuntimeException ignored) { }
            }
        } finally {
            loading = false;
            markDirty();
        }
    }

    private static void load() {
        Path source = Files.isRegularFile(CONFIG) ? CONFIG : LEGACY_CONFIG;
        if (!Files.isRegularFile(source)) return;
        Path backup = source.resolveSibling(source.getFileName() + ".bak");
        for (Path candidate : List.of(source, backup)) {
            if (!Files.isRegularFile(candidate)) continue;
            try (Reader reader = Files.newBufferedReader(candidate)) {
                JsonObject root = GSON.fromJson(reader, JsonObject.class);
                if (root == null) continue;
                applySnapshot(root);
                return;
            } catch (Exception ignored) {
                // Try the last known-good atomic backup before defaults.
            }
        }
        VALUES.clear();
    }

    private static LegacyModuleCatalog.SettingInfo settingById(String id) {
        return SETTINGS_BY_ID.get(id);
    }

    private static Object decode(JsonElement value, Object fallback) {
        if (fallback instanceof Boolean) return value.getAsBoolean();
        if (fallback instanceof Number) {
            double result = value.getAsDouble();
            return Double.isFinite(result) ? result : fallback;
        }
        return value.getAsString();
    }

    private static JsonObject object(JsonObject parent, String name) {
        return parent.has(name) && parent.get(name).isJsonObject() ? parent.getAsJsonObject(name) : new JsonObject();
    }

    private static void addPrimitive(JsonObject object, String name, Object value) {
        if (value instanceof Boolean bool) object.addProperty(name, bool);
        else if (value instanceof Number number) object.addProperty(name, number);
        else object.addProperty(name, String.valueOf(value));
    }

    private static void resetGlobals() {
        GLOBAL.clear();
        GLOBAL.put("blur", .50D);
        GLOBAL.put("scale", 1.0D);
        GLOBAL.put("theme", 0.0D);
        GLOBAL.put("language", 0.0D);
        GLOBAL.put("hudTextColor", 0xFFDFF58A);
        GLOBAL.put("cosmetics", true);
        GLOBAL.put("animations", true);
        GLOBAL.put("sounds", true);
        GLOBAL.put("muteMusic", true);
        GLOBAL.put("customMainMenu", true);
        GLOBAL.put("menuPanoramaSpeed", 10.0D);
        GLOBAL.put("menuFps", 60.0D);
        GLOBAL.put("menuScale", 1.0D);
        GLOBAL.put("menuPanorama", 0.0D);
        GLOBAL.put("menuPanoramaName", "Vanilla");
    }

    private static String key(String moduleId, String settingName) {
        return moduleId + '|' + settingName.toLowerCase(Locale.ROOT);
    }

    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    /**
     * Bumped on every mutation, including the bulk ones made while a config
     * loads. Hot render paths cache derived values against this instead of
     * re-reading settings per vertex.
     */
    public static int revision() {
        return revision;
    }

    private static void markDirty() {
        revision++;
        if (loading) return;
        dirty = true;
        dirtySince = System.nanoTime();
    }

    public record HudPlacement(float xRatio, float yRatio, float scale) {
    }

    private static final class RuntimeValueMap extends HashMap<String, Object> {
        @Override
        public Object put(String key, Object value) {
            Object result = super.put(key, value);
            markDirty();
            return result;
        }

        @Override
        public Object remove(Object key) {
            Object result = super.remove(key);
            markDirty();
            return result;
        }

        @Override
        public void clear() {
            super.clear();
            markDirty();
        }
    }
}
