package vorga.phazeclient.gui26;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Typed 1.21.4/1.21.11 module catalogue used by the 26.2 runtime, GUI,
 * render hooks and bidirectional legacy config codec.
 */
final class LegacyModuleCatalog {
    private static final int[] CUSTOM_ITEM_COLORS = {
            0x63D2FF, 0xFFB347, 0x8AE99A, 0xFF8FAB,
            0xB59BFF, 0xFFD86B, 0x72E1D1, 0xFF6F61
    };
    private static final String SETTINGS_RESOURCE = "/assets/phaze/gui/legacy_settings.json";
    private static final String MODULES_RESOURCE = "/assets/phaze/gui/legacy_modules.json";
    private static final String SELECT_OPTIONS_RESOURCE = "/assets/phaze/gui/legacy_select_options.json";
    private static final JsonObject DETAILS = readDetails();

    private static final Set<String> TEXT_SETTINGS = Set.of(
            "auto_gg|Message", "auto_respawn|Command", "death_coords|Prefix", "discord_rpc|Details", "discord_rpc|State",
            "ft_helper|Trapka Name", "ft_helper|Dragon Trap Name", "ft_helper|Disorientation Name",
            "ft_helper|Revealing Dust Name", "ft_helper|Fire Vortex Name", "ft_helper|Plate Name",
            "ft_helper|Divine Aura Name", "ft_helper|Freeze Snowball Name", "holyworld_helper|Trap Name",
            "holyworld_helper|Jake's Lamp Name", "holyworld_helper|Stun Name", "holyworld_helper|Explosive Trap Name",
            "mention_highlight|Extra Triggers", "nick_hider|Replacement", "translator|Apify Token",
            "translator|Apify Actor", "trap_timer|Trap Name",
            "binds|Bind 1 Message", "binds|Bind 2 Message", "binds|Bind 3 Message", "binds|Bind 4 Message",
            "binds|Bind 5 Message", "binds|Bind 6 Message", "binds|Bind 7 Message", "binds|Bind 8 Message"
    );

    private static final Set<String> BIND_SETTINGS = Set.of(
            "auc_helper|Bind", "autoswap|Keybind", "changehand|Bind", "elytrautility|Keybind",
            "freelook|Keybind", "shulker_preview|Show Bind", "zoom|Keybind",
            "fast_swap|Chorus Key", "fast_swap|Enderpearl Key", "fast_swap|Healing Potion Key",
            "fast_swap|Trapka Key", "fast_swap|Disorientation Key", "fast_swap|Plate Key",
            "fast_swap|Revealing Dust Key", "fast_swap|Ball Lightning Key", "fast_swap|Slime Lump Key",
            "fast_swap|Turtle Grip Key", "fast_swap|Spider Fate Key", "fast_swap|Stun Key",
            "fast_swap|Magnetic Sphere Key", "fast_swap|Explosive Trapka Key",
            "fast_swap|Explosive Thing Key", "fast_swap|Star Stun Key", "fast_swap|Snow Lump Key",
            "binds|Bind 1 Key", "binds|Bind 2 Key", "binds|Bind 3 Key", "binds|Bind 4 Key",
            "binds|Bind 5 Key", "binds|Bind 6 Key", "binds|Bind 7 Key", "binds|Bind 8 Key"
    );

    private static final Set<String> MULTI_SETTINGS = Set.of(
            "consumable|Item Types", "coordinates_hud|Display Items", "waila_hud|Info Items",
            "better_f3|Sections", "ft_helper|Enabled Abilities", "holyworld_helper|Enabled Abilities",
            "lockslot|Locked Slots", "no_render|Particle Types", "translator|Translation Options"
    );

    private static final Map<String, List<String>> MULTI_OPTIONS = Map.ofEntries(
            Map.entry("consumable|Item Types", List.of("Snowball", "Egg", "Wind Charge", "Golden Apple",
                    "Enchanted Golden Apple", "Arrow", "Spectral Arrow", "Tipped Arrow", "Totem",
                    "Chorus Fruit", "Ender Pearl", "Firework Rocket", "Experience Bottle")),
            Map.entry("coordinates_hud|Display Items", List.of("Show X", "Show Y", "Show Z", "Show Chunk",
                    "Show Biome", "Show Direction", "Show Axis Signs")),
            Map.entry("waila_hud|Info Items", List.of("Show Icon", "Show Correct Tool", "Show Coordinates",
                    "Show Break Time", "Always Show", "Show Entities")),
            Map.entry("better_f3|Sections", List.of("FPS", "Coordinates", "Facing", "Biome", "Light",
                    "Dimension", "Server", "Memory", "Time", "System")),
            Map.entry("no_render|Particle Types", List.of("Hit Particles", "Potion Particles",
                    "Break Block Particles", "Splash Potion Particles", "Food Particles", "Mace Particles",
                    "Scoreboard", "Boss Bar", "Rain")),
            Map.entry("translator|Translation Options", List.of("Auto-Detect Source", "Show Direction",
                    "Show Original On Hover", "Skip Nicknames", "Skip Same Language", "Replace Message",
                    "Only Players", "Expand Slang")),
            Map.entry("ft_helper|Enabled Abilities", List.of("Trapka", "Dragon Trap", "Disorientation",
                    "Revealing Dust", "Fire Vortex", "Plate", "Divine Aura", "Freeze Snowball")),
            Map.entry("holyworld_helper|Enabled Abilities", List.of("Trap", "Jake's Lamp", "Stun", "Explosive Trap")),
            Map.entry("lockslot|Locked Slots", List.of("Slot 1", "Slot 2", "Slot 3", "Slot 4", "Slot 5",
                    "Slot 6", "Slot 7", "Slot 8", "Slot 9", "Offhand"))
    );

    private static final Set<String> RECT_HUD_MODULES = Set.of(
            "armor_hud", "combo_counter_hud", "consumable", "coordinates_hud", "cps_hud",
            "day_counter_hud", "fps_hud", "inventory_hud", "keystrokes_hud", "memory_hud",
            "movement_speed_hud", "nametag_hud", "ping_hud", "player_model_hud", "potion_hud",
            "reach_hud", "scoreboard_hud", "server_address_hud", "session_time_hud", "sprint_hud",
            "time_hud", "tps_hud", "waila_hud", "health_indicator", "killstreak_hud", "pack_display_hud",
            "direction_hud"
    );

    private LegacyModuleCatalog() {
    }

    static ModuleInfo[] modules() {
        try (InputStream moduleStream = resource(MODULES_RESOURCE);
             InputStream settingsStream = resource(SETTINGS_RESOURCE);
             InputStream selectOptionsStream = resource(SELECT_OPTIONS_RESOURCE);
             InputStreamReader moduleReader = new InputStreamReader(moduleStream, StandardCharsets.UTF_8);
             InputStreamReader settingsReader = new InputStreamReader(settingsStream, StandardCharsets.UTF_8);
             InputStreamReader selectOptionsReader = new InputStreamReader(selectOptionsStream, StandardCharsets.UTF_8)) {
            JsonArray metadata = JsonParser.parseReader(moduleReader).getAsJsonArray();
            JsonObject serializedModules = JsonParser.parseReader(settingsReader).getAsJsonObject().getAsJsonObject("modules");
            JsonObject selectOptions = JsonParser.parseReader(selectOptionsReader).getAsJsonObject();
            // Explicit 26.2 exception requested by the user: keep the
            // alpha-only Chunk Animator Fade option out of this port.
            selectOptions.remove("chunk_animator|Fade Style");
            List<ModuleInfo> result = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (JsonElement element : metadata) {
                JsonObject meta = element.getAsJsonObject();
                String id = meta.get("id").getAsString();
                if (!seen.add(id) || !meta.get("visible").getAsBoolean()) continue;
                String name = meta.get("name").getAsString();
                String description = meta.get("description").getAsString();
                String category = meta.get("category").getAsString();
                String icon = meta.get("icon").getAsString();
                JsonObject serialized = serializedModules.has(id) ? serializedModules.getAsJsonObject(id) : null;
                JsonObject settings = serialized != null && serialized.has("settings")
                        ? serialized.getAsJsonObject("settings") : new JsonObject();
                float hudXRatio = number(serialized, "hud_x_ratio", 0.03F);
                float hudYRatio = number(serialized, "hud_y_ratio", 0.05F);
                float hudScale = number(serialized, "hud_scale", 1.0F);
                result.add(new ModuleInfo(id, name, description, category,
                        id.equals("hudoptimizer") || id.equals("armor_hud") || id.equals("pack_organizer"),
                        "phaze:textures/modules/" + icon, parseSettings(id, settings, selectOptions),
                        hudXRatio, hudYRatio, hudScale));
            }
            result.sort((left, right) -> left.name().compareToIgnoreCase(right.name()));
            return result.toArray(ModuleInfo[]::new);
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to load embedded legacy GUI catalogue", exception);
        }
    }

    private static List<SettingInfo> parseSettings(String moduleId, JsonObject object, JsonObject selectOptions) {
        List<SettingInfo> result = new ArrayList<>();
        int index = 0;
        for (var entry : object.entrySet()) {
            String name = entry.getKey();
            JsonElement value = entry.getValue();
            // The extraction snapshot predates selecting any custom item, so
            // Gson stored these eight ItemPickerSettings as plain false
            // primitives. Restore their actual picker shape; native 26.2
            // profiles can then preserve the selected id/name/color and the
            // legacy codec exports the object understood by 1.21.4.
            if (moduleId.equals("item_highlighter") && name.startsWith("Custom Item ")
                    && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) {
                if (result.stream().noneMatch(setting -> setting.kind() == Kind.BUTTON
                        && setting.name().equals("Add Item"))) {
                    result.add(new SettingInfo(moduleId, "item_highlighter.add-item", "Add Item",
                            "Add Item", Kind.BUTTON, false, List.of(), List.of()));
                }
                int slot;
                try { slot = Integer.parseInt(name.substring("Custom Item ".length())) - 1; }
                catch (NumberFormatException ignored) { slot = 0; }
                slot = Math.max(0, Math.min(CUSTOM_ITEM_COLORS.length - 1, slot));
                String id = moduleId + "." + name.toLowerCase(Locale.ROOT)
                        .replaceAll("[^a-z0-9]+", "-") + "." + index++;
                List<SettingInfo> children = List.of(
                        itemChild(moduleId, id, name, "highlightColor", Kind.COLOR, CUSTOM_ITEM_COLORS[slot], 0),
                        itemChild(moduleId, id, name, "itemId", Kind.TEXT, "", 1),
                        itemChild(moduleId, id, name, "displayName", Kind.TEXT, "", 2),
                        itemChild(moduleId, id, name, "matchName", Kind.TEXT, "", 3),
                        itemChild(moduleId, id, name, "active", Kind.BOOLEAN, false, 4)
                );
                result.add(new SettingInfo(moduleId, id, name, name, Kind.ITEM,
                        value.getAsBoolean(), List.of(), children));
                continue;
            }
            // FTHelper owns two authored pairs with identical visible labels:
            // one for circles and one for filled boxes. The legacy Gson map
            // can store only one value per label, so restore both controls
            // with distinct internal names while keeping the 1.21.4 labels.
            if (moduleId.equals("ft_helper") && name.equals("Theme Color")) {
                boolean themeDefault = value.getAsBoolean();
                String presetDefault = object.has("Color Preset")
                        ? object.get("Color Preset").getAsString() : "Lunar Blue";
                List<String> presets = selectOptions(moduleId, "Color Preset", Kind.SELECT,
                        presetDefault, selectOptions);
                result.add(new SettingInfo(moduleId, "ft_helper.circle-theme-color", "Theme Color",
                        "Circle Theme Color", Kind.BOOLEAN, themeDefault, List.of(), List.of()));
                result.add(new SettingInfo(moduleId, "ft_helper.circle-color-preset", "Color Preset",
                        "Circle Color Preset", Kind.SELECT, presetDefault, presets, List.of()));
                result.add(new SettingInfo(moduleId, "ft_helper.box-theme-color", "Theme Color",
                        "Box Theme Color", Kind.BOOLEAN, themeDefault, List.of(), List.of()));
                result.add(new SettingInfo(moduleId, "ft_helper.box-color-preset", "Color Preset",
                        "Box Color Preset", Kind.SELECT, presetDefault, presets, List.of()));
                index++;
                continue;
            }
            if (moduleId.equals("ft_helper") && name.equals("Color Preset")) {
                index++;
                continue;
            }
            // AutoRespawn intentionally has two controls with the same visible
            // label in 1.21.4: a Boolean "Command" followed by its TextSetting
            // "Command". Gson's object serializer can only retain the latter,
            // so restore the lost toggle here and give both stable internal
            // qualified names while keeping the authored labels unchanged.
            if (moduleId.equals("auto_respawn") && name.equals("Command")) {
                result.add(new SettingInfo(moduleId, "auto_respawn.command-toggle.synthetic", name,
                        "Command Toggle", Kind.BOOLEAN, false, List.of(), List.of()));
                String id = moduleId + ".command." + index++;
                result.add(new SettingInfo(moduleId, id, name, "Command Text", Kind.TEXT,
                        value.getAsString(), List.of(), List.of()));
                continue;
            }
            Kind kind = kind(moduleId, name, value);
            Object plain = plainValue(kind, value);
            List<String> options = selectOptions(moduleId, name, kind, plain, selectOptions);
            String id = moduleId + "." + name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-") + "." + index++;
            String qualifiedName = name;
            JsonObject authored = detail(moduleId, name);
            if (authored != null) {
                if (authored.has("legacyId")) id = authored.get("legacyId").getAsString();
                if (authored.has("qualifiedName")) qualifiedName = authored.get("qualifiedName").getAsString();
            }
            // A group's own value is its "state" toggle and an item's is
            // "enabled"; everything else in the object becomes a child control.
            List<SettingInfo> children = switch (kind) {
                case GROUP -> parseGroupChildren(moduleId, id, name, value.getAsJsonObject(), "state");
                case ITEM -> parseGroupChildren(moduleId, id, name, value.getAsJsonObject(), "enabled");
                default -> List.of();
            };
            result.add(new SettingInfo(moduleId, id, name, qualifiedName, kind, plain, options, children));
        }
        if (RECT_HUD_MODULES.contains(moduleId)) {
            index = addIfMissing(result, moduleId, index, "Custom Background Color", Kind.COLOR, 0xFF203447, List.of());
            index = addIfMissing(result, moduleId, index, "Gradient Start Color", Kind.COLOR, 0xFF1B4965, List.of());
            index = addIfMissing(result, moduleId, index, "Gradient End Color", Kind.COLOR, 0xFF5FA8D3, List.of());
            index = addIfMissing(result, moduleId, index, "Gradient Speed", Kind.VALUE, 0.75D, List.of());
            index = addIfMissing(result, moduleId, index, "Gradient Direction", Kind.SELECT, "Left to Right",
                    List.of("Left to Right", "Right to Left", "Top to Bottom", "Bottom to Top",
                            "Diagonal Down", "Diagonal Up", "Pulse"));
            addIfMissing(result, moduleId, index, "Corner Rounding", Kind.VALUE, 0.0D, List.of());
        }
        return List.copyOf(result);
    }

    private static SettingInfo itemChild(String moduleId, String parentId, String parentName,
                                         String name, Kind kind, Object defaultValue, int index) {
        return new SettingInfo(moduleId, parentId + "." + name.toLowerCase(Locale.ROOT) + "." + index,
                name, parentName + "." + name, kind, defaultValue, List.of(), List.of());
    }

    /**
     * Expands a nested object into real controls. {@code ownValueKey} is the
     * field the parent control already represents, so it is the one key skipped.
     */
    private static List<SettingInfo> parseGroupChildren(String moduleId, String parentId, String parentName,
                                                        JsonObject group, String ownValueKey) {
        List<SettingInfo> children = new ArrayList<>();
        int index = 0;
        for (var entry : group.entrySet()) {
            String name = entry.getKey();
            if (name.equals(ownValueKey)) continue;
            JsonElement value = entry.getValue();
            Kind kind = kind(moduleId, name, value);
            if (kind == Kind.GROUP || kind == Kind.ITEM) continue;
            // A nested string is free text (an item id, a name filter), never
            // an enum, so it must not fall through to the SELECT default.
            if (kind == Kind.SELECT) kind = Kind.TEXT;
            String id = parentId + "." + name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-") + "." + index++;
            children.add(new SettingInfo(moduleId, id, name, parentName + "." + name, kind,
                    plainValue(kind, value), List.of(), List.of()));
        }
        return List.copyOf(children);
    }

    private static int addIfMissing(List<SettingInfo> result, String moduleId, int index, String name,
                                    Kind kind, Object defaultValue, List<String> options) {
        for (SettingInfo setting : result) if (setting.name().equalsIgnoreCase(name)) return index;
        String id = moduleId + "." + name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-") + "." + index;
        result.add(new SettingInfo(moduleId, id, name, kind, defaultValue, options));
        return index + 1;
    }

    private static List<String> selectOptions(String moduleId, String name, Kind kind, Object fallback,
                                              JsonObject serializedOptions) {
        String key = moduleId + "|" + name;
        if (kind == Kind.MULTI) return MULTI_OPTIONS.getOrDefault(key, List.of());
        if (kind != Kind.SELECT) return List.of();
        if (key.equals("animations|Tab Animation")) return List.of("Slide", "Scale", "Slide+Scale");
        // RectHudModule owns this SelectSetting, so source extraction sees the
        // option list once even though every concrete HUD serializes a value.
        if (!serializedOptions.has(key) && name.equals("Background Preset")) {
            key = "armor_hud|Background Preset";
        }
        if (!serializedOptions.has(key) || !serializedOptions.get(key).isJsonArray()) {
            return List.of(String.valueOf(fallback));
        }
        List<String> options = new ArrayList<>();
        for (JsonElement option : serializedOptions.getAsJsonArray(key)) {
            if (option.isJsonPrimitive()) options.add(option.getAsString());
        }
        if (options.isEmpty()) options.add(String.valueOf(fallback));
        return List.copyOf(options);
    }

    private static Kind kind(String moduleId, String name, JsonElement value) {
        String key = moduleId + "|" + name;
        JsonObject detail = detail(moduleId, name);
        if (detail != null && detail.has("kind") && detail.get("kind").getAsString().equals("COLOR")) return Kind.COLOR;
        if (BIND_SETTINGS.contains(key)) return Kind.BIND;
        if (TEXT_SETTINGS.contains(key)) return Kind.TEXT;
        if (MULTI_SETTINGS.contains(key)) return Kind.MULTI;
        if (value.isJsonObject()) return value.getAsJsonObject().has("itemId") ? Kind.ITEM : Kind.GROUP;
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) return Kind.BOOLEAN;
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) return Kind.SELECT;
        if (name.toLowerCase(Locale.ROOT).contains("color")) return Kind.COLOR;
        return Kind.VALUE;
    }

    private static Object plainValue(Kind kind, JsonElement value) {
        return switch (kind) {
            case BOOLEAN -> value.getAsBoolean();
            case VALUE -> value.getAsDouble();
            case COLOR -> value.getAsInt();
            case GROUP -> value.getAsJsonObject().has("state") && value.getAsJsonObject().get("state").getAsBoolean();
            case ITEM -> value.getAsJsonObject().has("enabled") && value.getAsJsonObject().get("enabled").getAsBoolean();
            default -> value.isJsonPrimitive() ? value.getAsString() : value.toString();
        };
    }

    private static InputStream resource(String path) {
        InputStream stream = LegacyModuleCatalog.class.getResourceAsStream(path);
        if (stream == null) throw new IllegalStateException("Missing resource " + path);
        return stream;
    }

    static JsonObject detail(String moduleId, String name) {
        JsonElement value = DETAILS.get(moduleId + '|' + name);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : null;
    }

    private static JsonObject readDetails() {
        try (InputStream stream = resource("/assets/phaze/gui/port_setting_details.json");
             InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to load port setting metadata", exception);
        }
    }

    private static float number(JsonObject object, String key, float fallback) {
        return object != null && object.has(key) && object.get(key).isJsonPrimitive()
                ? object.get(key).getAsFloat() : fallback;
    }

    enum Kind { BOOLEAN, VALUE, SELECT, COLOR, MULTI, TEXT, BIND, GROUP, ITEM, BUTTON }

    /**
     * A single control. {@code qualifiedName} is what {@link PhazeRuntime}
     * keys lookups on: for a top-level control it equals {@code name}, for a
     * group child it is {@code "Parent.Child"} so that the six identically
     * named sliders under Blocks/Fluids/Sky/Clouds/Players/Entities stay
     * distinct.
     */
    record SettingInfo(String moduleId, String id, String name, String qualifiedName, Kind kind,
                       Object defaultValue, List<String> options, List<SettingInfo> children) {
        SettingInfo(String moduleId, String id, String name, Kind kind, Object defaultValue,
                    List<String> options) {
            this(moduleId, id, name, name, kind, defaultValue, options, List.of());
        }
    }

    record ModuleInfo(String id, String name, String description, String category, boolean enabledByDefault,
                      String icon, List<SettingInfo> settings, float hudXRatio, float hudYRatio, float hudScale) { }
}
