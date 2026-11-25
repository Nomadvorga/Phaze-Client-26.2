package vorga.phazeclient.gui26;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import vorga.phazeclient.gui26.remote.ServerPolicy;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Shared color resolver for Healing Helper, Item Highlighter and Mace Indicator. */
public final class InventoryModuleOverlay {
    private static final HighlightDefinition[] BUILTIN_HIGHLIGHTS = {
            new HighlightDefinition("Totem of Undying", Items.TOTEM_OF_UNDYING, "", 0xFFCC00, Context.BASIC),
            new HighlightDefinition("Experience Bottle", Items.EXPERIENCE_BOTTLE, "", 0x66FFCC, Context.BASIC),
            new HighlightDefinition("Golden Apple", Items.GOLDEN_APPLE, "", 0xFFD700, Context.BASIC),
            new HighlightDefinition("Enchanted Golden Apple", Items.ENCHANTED_GOLDEN_APPLE, "", 0xFF66CC, Context.BASIC),
            new HighlightDefinition("Chorus Fruit", Items.CHORUS_FRUIT, "", 0x9400D3, Context.BASIC),
            new HighlightDefinition("Ender Pearl", Items.ENDER_PEARL, "", 0x66CC99, Context.BASIC),
            new HighlightDefinition("Disorientation", Items.ENDER_EYE, "дезориентация", 0x00FF00, Context.FUNTIME),
            new HighlightDefinition("Revealing Dust", Items.SUGAR, "явная пыль", 0xFFFFFF, Context.FUNTIME),
            new HighlightDefinition("Trapka", Items.NETHERITE_SCRAP, "трапка", 0xC2B28C, Context.FUNTIME),
            new HighlightDefinition("Plate", Items.DRIED_KELP, "пласт", 0x808080, Context.FUNTIME),
            new HighlightDefinition("Freeze Snowball", Items.SNOWBALL, "снежок заморозки", 0xADD8E5, Context.FUNTIME),
            new HighlightDefinition("Trapka 2", Items.POPPED_CHORUS_FRUIT,
                    "трапка 2|прожаренный плод хоруса", 0xFF8C5A, Context.HOLYWORLD),
            new HighlightDefinition("Stun", Items.NETHER_STAR, "стан|звезда визера", 0x7BA8FF, Context.HOLYWORLD),
            new HighlightDefinition("Jack O'Lantern", Items.JACK_O_LANTERN,
                    "светильник джека|jack o'lantern", 0xFFB11A, Context.HOLYWORLD),
            new HighlightDefinition("Explosive Trapka", Items.PRISMARINE_SHARD,
                    "взрывная трапка|осколок призмарина", 0x62E1C7, Context.HOLYWORLD)
    };
    private static final Map<Item, List<CompiledHighlight>> COMPILED_HIGHLIGHTS = new IdentityHashMap<>();
    private static int highlightRevision = Integer.MIN_VALUE;
    private static String highlightServerContext = "\u0000";
    private static int highlightAlpha;
    private static long lastEnchantedGapple;
    private static int previousEnchantedGappleUseTicks = -1;

    private InventoryModuleOverlay() { }

    public static void tick(Minecraft minecraft) {
        if (minecraft.player == null) {
            previousEnchantedGappleUseTicks = -1;
            return;
        }
        boolean using = minecraft.player.isUsingItem()
                && minecraft.player.getUseItem().is(Items.ENCHANTED_GOLDEN_APPLE);
        // Releasing use early is not consumption. Match the source's two-tick
        // tolerance around the normal 32-tick enchanted-apple use duration.
        if (previousEnchantedGappleUseTicks >= 30 && !using) {
            lastEnchantedGapple = System.currentTimeMillis();
        }
        previousEnchantedGappleUseTicks = using ? minecraft.player.getTicksUsingItem() : -1;
    }

    public static int color(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        // The source paints mace, item highlighter, then healing. Compose the
        // same layers so enabling one helper does not silently suppress another.
        return over(healingColor(stack), over(highlightColor(stack), maceColor(stack)));
    }

    private static int over(int foreground, int background) {
        float foregroundAlpha = (foreground >>> 24) / 255.0F;
        float backgroundAlpha = (background >>> 24) / 255.0F;
        float resultAlpha = foregroundAlpha + backgroundAlpha * (1 - foregroundAlpha);
        if (resultAlpha <= 0) return 0;
        int result = Math.round(resultAlpha * 255) << 24;
        for (int shift = 0; shift <= 16; shift += 8) {
            int channel = Math.round((((foreground >>> shift) & 255) * foregroundAlpha
                    + ((background >>> shift) & 255) * backgroundAlpha * (1 - foregroundAlpha)) / resultAlpha);
            result |= channel << shift;
        }
        return result;
    }

    private static int healingColor(ItemStack stack) {
        if (!PhazeRuntime.enabled("healing_helper")) return 0;
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null) return 0;
        boolean lowHealth = player.getHealth() <= PhazeRuntime.number("healing_helper", "Healing Potion HP");
        boolean lowSaturation = player.getFoodData().getSaturationLevel()
                <= PhazeRuntime.number("healing_helper", "Gapple Saturation");
        float pulse = (float)Math.sin(Math.PI * (System.currentTimeMillis() % 500L) / 500.0);
        float alpha = .55F * Math.max(0.0F, pulse);
        if (isHealingPotion(stack) && lowHealth) return argb(lowSaturation ? 0x33FF55 : 0xFFD840, alpha);
        if (stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
            long cooldown = Math.max(1L, Math.round(
                    PhazeRuntime.number("healing_helper", "Enchanted Gapple Cooldown"))) * 1000L;
            if (lastEnchantedGapple == 0L || System.currentTimeMillis() - lastEnchantedGapple >= cooldown)
                return argb(0xFF3030, alpha);
        }
        if (stack.is(Items.GOLDEN_APPLE) && lowSaturation) return argb(0xFF8A00, alpha);
        return 0;
    }

    private static int highlightColor(ItemStack stack) {
        if (!PhazeRuntime.enabled("item_highlighter")) return 0;
        refreshHighlights();
        if (highlightAlpha <= 0) return 0;
        List<CompiledHighlight> candidates = COMPILED_HIGHLIGHTS.get(stack.getItem());
        if (candidates == null) return 0;
        String normalizedName = null;
        for (CompiledHighlight candidate : candidates) {
            if (candidate.tokens().length == 0) return highlightAlpha << 24 | candidate.rgb();
            if (normalizedName == null) normalizedName = normalize(stack.getHoverName().getString());
            if (candidate.matches(normalizedName)) return highlightAlpha << 24 | candidate.rgb();
        }
        return 0;
    }

    /** Rebuilds only when a setting/profile changes; the item render hot path
     * is then an identity-map lookup and, for named server items, one name
     * normalization. Items disabled in their own picker row never render. */
    private static void refreshHighlights() {
        int revision = PhazeRuntime.revision();
        Minecraft minecraft = Minecraft.getInstance();
        String serverContext = minecraft != null && minecraft.isLocalServer()
                ? "singleplayer" : ServerPolicy.currentHost();
        if (revision == highlightRevision && serverContext.equals(highlightServerContext)) return;
        highlightRevision = revision;
        highlightServerContext = serverContext;
        COMPILED_HIGHLIGHTS.clear();
        highlightAlpha = Math.max(0, Math.min(255, Math.round((float)
                PhazeRuntime.number("item_highlighter", "Opacity") * 2.55F)));
        if (highlightAlpha <= 0) return;

        for (HighlightDefinition definition : BUILTIN_HIGHLIGHTS) {
            if (!definition.context().visible()) continue;
            if (!PhazeRuntime.bool("item_highlighter", definition.label())) continue;
            // Built-in picker objects also persist their authored active bit.
            Object active = PhazeRuntime.value("item_highlighter", definition.label() + ".active");
            if (active instanceof Boolean bool && !bool) continue;
            int rgb = PhazeRuntime.color("item_highlighter",
                    definition.label() + ".highlightColor", definition.rgb()) & 0xFFFFFF;
            addHighlight(definition.item(), rgb, definition.matchName(), true);
        }

        for (int slot = 1; slot <= 8; slot++) {
            String label = "Custom Item " + slot;
            Object active = PhazeRuntime.value("item_highlighter", label + ".active");
            if (!(active instanceof Boolean bool) || !bool) continue;
            if (!PhazeRuntime.bool("item_highlighter", label)) continue;
            Identifier id = Identifier.tryParse(PhazeRuntime.text("item_highlighter", label + ".itemId"));
            if (id == null) continue;
            Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
            if (item == Items.AIR) continue;
            int rgb = PhazeRuntime.color("item_highlighter", label + ".highlightColor", 0x63D2FF) & 0xFFFFFF;
            addHighlight(item, rgb, PhazeRuntime.text("item_highlighter", label + ".matchName"), false);
        }
    }

    private static void addHighlight(Item item, int rgb, String matchName, boolean partialMatch) {
        String normalized = normalize(matchName);
        String[] tokens = normalized.isBlank() ? new String[0]
                : partialMatch ? java.util.Arrays.stream(normalized.split("\\|"))
                        .filter(token -> !token.isBlank()).toArray(String[]::new)
                : new String[]{normalized};
        COMPILED_HIGHLIGHTS.computeIfAbsent(item, ignored -> new ArrayList<>(2))
                .add(new CompiledHighlight(rgb, tokens, partialMatch));
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static int maceColor(ItemStack stack) {
        if (!PhazeRuntime.enabled("mace_indicator") || !stack.is(Items.MACE)) return 0;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || !minecraft.player.getMainHandItem().is(Items.MACE)) return 0;
        float charge = minecraft.player.getAttackStrengthScale(0.0F);
        // Exact thresholds and RGB triplets from the 1.21.4 module.
        int rgb = charge <= .3F ? 0xFF3030 : charge <= .6F ? 0xFFD840 : 0x33FF55;
        float opacity = (float)Math.max(0.0, Math.min(1.0,
                PhazeRuntime.number("mace_indicator", "Opacity") / 100.0));
        return argb(rgb, opacity);
    }

    private static boolean isHealingPotion(ItemStack stack) {
        if (!stack.is(Items.POTION) && !stack.is(Items.SPLASH_POTION) && !stack.is(Items.LINGERING_POTION)) return false;
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) return false;
        for (var effect : contents.getAllEffects()) if (effect.is(MobEffects.INSTANT_HEALTH)) return true;
        return false;
    }

    private static int argb(int rgb, float opacity) {
        int alpha = Math.max(0, Math.min(255, Math.round(opacity * 255.0F)));
        return alpha << 24 | rgb & 0xFFFFFF;
    }

    private enum Context {
        BASIC, FUNTIME, HOLYWORLD;

        boolean visible() {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft != null && minecraft.isLocalServer()) return true;
            return this == BASIC || this == FUNTIME && ServerPolicy.isServerSegment("funtime")
                    || this == HOLYWORLD && ServerPolicy.isHolyWorld();
        }
    }

    private record HighlightDefinition(String label, Item item, String matchName, int rgb, Context context) { }

    private record CompiledHighlight(int rgb, String[] tokens, boolean partialMatch) {
        boolean matches(String name) {
            for (String token : tokens) {
                if (partialMatch ? name.contains(token) : name.equals(token)) return true;
            }
            return false;
        }
    }
}
