package vorga.phazeclient.implement.features.modules.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import vorga.phazeclient.api.feature.module.Module;
import vorga.phazeclient.api.feature.module.ModuleCategory;
import vorga.phazeclient.api.feature.module.setting.implement.BooleanSetting;
import vorga.phazeclient.api.feature.module.setting.implement.ColorSetting;
import vorga.phazeclient.api.feature.module.setting.implement.SectionSetting;
import vorga.phazeclient.api.feature.module.setting.implement.SelectSetting;
import vorga.phazeclient.api.feature.module.setting.implement.ValueSetting;
import vorga.phazeclient.api.system.hud.HudBuffer;
import vorga.phazeclient.implement.menu.MenuPalettes;

public final class ArmorHud extends Module {
    private static final ArmorHud INSTANCE = new ArmorHud();
    private static final float DEFAULT_HUD_X = 22.0f;
    private static final float DEFAULT_HUD_Y = 60.0f;
    private static final float DEFAULT_HUD_SCALE = 1.0f;
    private static final float MIN_HUD_SCALE = 0.5f;
    private static final float MAX_HUD_SCALE = 5.0f;

    public final SectionSetting mainSection = new SectionSetting("General");
    public final BooleanSetting textShadow = new BooleanSetting("Text Shadow", "Draw text with vanilla shadow").setValue(true);
    public final BooleanSetting background = new BooleanSetting("Background", "Draw scoreboard-style background").setValue(false);
    public final SelectSetting backgroundPreset = new SelectSetting("Background Preset", "Choose preset background style")
            .value(
                    "Vanilla",
                    "Lunar Blue",
                    "Mocha Gold",
                    "Rose Quartz",
                    "Emerald Frost",
                    "Arctic Mint",
                    "Crimson Silk",
                    "Solar Ember",
                    "Midnight Bloom",
                    "Desert Mirage",
                    "Sapphire Steel",
                    "Velvet Plum",
                    "Frosted Peach",
                    "Moss Smoke",
                    "Polar Night",
                    "Snow",
                    "Obsidian",
                    "Nebula",
                    "Coral",
                    "Jade",
                    "Sunset",
                    "Violet",
                    "Ocean",
                    "Custom Color",
                    "Gradient"
            )
            .selected("Vanilla")
            .visible(() -> background.isValue());
    public final ValueSetting colorBrightness = new ValueSetting("Color Brightness", "Adjust main color brightness")
            .range(0, 200)
            .setValue(100)
            .visible(() -> background.isValue() && !isVanillaPreset() && !isCustomColorPreset() && !isGradientPreset());
    public final ValueSetting backgroundOpacity = new ValueSetting("Background Opacity", "Custom background opacity")
            .range(0, 100)
            .setValue(30)
            .visible(() -> background.isValue() && !isVanillaPreset());
    public final ColorSetting customBackgroundColor = new ColorSetting("Custom Background Color", "Color used by the custom HUD background")
            .value(0xFF203447).noAlpha().popupRow().visible(() -> background.isValue() && isCustomColorPreset());
    public final ColorSetting gradientStartColor = new ColorSetting("Gradient Start Color", "First color of the HUD gradient")
            .value(0xFF1B4965).noAlpha().popupRow().visible(() -> background.isValue() && isGradientPreset());
    public final ColorSetting gradientEndColor = new ColorSetting("Gradient End Color", "Second color of the HUD gradient")
            .value(0xFF5FA8D3).noAlpha().popupRow().visible(() -> background.isValue() && isGradientPreset());
    public final ValueSetting gradientSpeed = new ValueSetting("Gradient Speed", "How quickly the gradient flows between its colors")
            .range(0.0f, 4.0f).step(0.05f).setValue(0.75f).visible(() -> background.isValue() && isGradientPreset());
    public final SelectSetting gradientDirection = new SelectSetting("Gradient Direction", "Direction of the animated HUD gradient")
            .value("Left to Right", "Right to Left", "Top to Bottom", "Bottom to Top", "Diagonal Down", "Diagonal Up", "Pulse")
            .selected("Left to Right").visible(() -> background.isValue() && isGradientPreset());
    public final ValueSetting backgroundBlurRadius = new ValueSetting("Background Blur Radius", "Blur radius for HUD background")
            .range(0.0f, 32.0f)
            .step(0.25f)
            .setValue(0)
            .visible(() -> background.isValue());
    public final SectionSetting colorSection = new SectionSetting("Color Settings")
            .visible(() -> background.isValue());
    public final SectionSetting otherSection = new SectionSetting("Other");
    public final ValueSetting cornerRounding = new ValueSetting("Corner Rounding", "Round this HUD background's corners")
            .range(0.0F, 10.0F).step(0.5F).setValue(0.0F).visible(() -> background.isValue());
    public final SelectSetting durabilityMode = new SelectSetting("Durability Mode", "How to display armor durability")
            .value("Units", "Percent")
            .selected("Units");

    /**
     * Color the durability number red/yellow/green based on remaining
     * percentage. Boundaries match the user spec exactly:
     * <ul>
     *   <li>&gt; 75% durability: green - "fresh"</li>
     *   <li>26-75% durability: yellow - "halfway"</li>
     *   <li>&le; 25% durability: red - "needs replacement"</li>
     * </ul>
     * Default OFF so users get the historical white-on-background
     * look unless they opt in. Note that the directionality is the
     * inverse of the Cooldowns module (high = good for armor, high
     * = bad for cooldown), so the colour stops are reversed.
     */
    public final BooleanSetting colorByDurability = new BooleanSetting(
            "Color By Durability",
            "Color the durability number red/yellow/green based on remaining armor percentage"
    ).setValue(false);

    private final HudBuffer hudBuffer = new HudBuffer();
    private long gradientLastUpdateNanos = -1L;
    private float gradientAnimationOffset;

    private float hudX = DEFAULT_HUD_X;
    private float hudY = DEFAULT_HUD_Y;
    private float hudScale = DEFAULT_HUD_SCALE;
    private int hudRefWidth = -1;
    private int hudRefHeight = -1;

    public static ArmorHud getInstance() {
        return INSTANCE;
    }

    private ArmorHud() {
        super("armor_hud", "Armor", ModuleCategory.HUD, true, false);
        mainSection.setFullWidth(true);
        textShadow.setFullWidth(true);
        background.setFullWidth(true);
        backgroundPreset.setFullWidth(true);
        colorBrightness.setFullWidth(true);
        backgroundOpacity.setFullWidth(true);
        customBackgroundColor.setFullWidth(true);
        gradientStartColor.setFullWidth(true);
        gradientEndColor.setFullWidth(true);
        gradientSpeed.setFullWidth(true);
        gradientDirection.setFullWidth(true);
        backgroundBlurRadius.setFullWidth(true);
        cornerRounding.setFullWidth(true);
        durabilityMode.setFullWidth(true);
        colorByDurability.setFullWidth(true);
        setup(mainSection, textShadow, background, colorSection, backgroundPreset, colorBrightness, backgroundOpacity,
                customBackgroundColor, gradientStartColor, gradientEndColor, gradientSpeed, gradientDirection, backgroundBlurRadius,
                otherSection, cornerRounding, durabilityMode, colorByDurability);
    }

    @Override
    public String getDescription() {
        return "Shows armor and durability on HUD";
    }

    @Override
    public String getIcon() {
        return "armor_hud.png";
    }

    @Override
    public float getIconSize() {
        return 21.0F;
    }

    public HudBuffer getHudBuffer() {
        return hudBuffer;
    }

    /**
     * Whether this HUD currently renders a live blur backdrop. Used by the
     * HUD batching to force unlimited refresh, since a throttled blur would
     * freeze the world behind it between refreshes.
     */
    public boolean hasActiveBackgroundBlur() {
        // Float comparison instead of getInt(): mirrors RectHudModule -
        // see that class's javadoc for why aligning with the renderer's
        // getValue() > 0.0f gate is required to avoid the imprinted-HUD
        // ghost.
        return background.isValue() && backgroundBlurRadius.getValue() > 0.0f;
    }

    public boolean hasActiveAnimatedBackground() {
        return background.isValue() && isGradientPreset() && gradientSpeed.getValue() > 0.0F;
    }

    public float getHudX() {
        resolveForCurrentScreen();
        return hudX;
    }

    public void setHudX(float hudX) {
        resolveForCurrentScreen();
        this.hudX = hudX;
        markResolvedForCurrentScreen();
    }

    public float getHudY() {
        resolveForCurrentScreen();
        return hudY;
    }

    public void setHudY(float hudY) {
        resolveForCurrentScreen();
        this.hudY = hudY;
        markResolvedForCurrentScreen();
    }

    public void resetHudTransform() {
        this.hudX = DEFAULT_HUD_X;
        this.hudY = DEFAULT_HUD_Y;
        this.hudScale = DEFAULT_HUD_SCALE;
        markResolvedForCurrentScreen();
    }

    public float getHudScale() {
        return hudScale;
    }

    public float getRenderHudScale() {
        return hudScale * 2.0F;
    }

    public void setHudScale(float hudScale) {
        this.hudScale = Mth.clamp(hudScale, MIN_HUD_SCALE, MAX_HUD_SCALE);
        markResolvedForCurrentScreen();
    }

    public float getMinHudScale() {
        return MIN_HUD_SCALE;
    }

    public float getMaxHudScale() {
        return MAX_HUD_SCALE;
    }

    public String formatDurability(int remaining, int max) {
        if ("Percent".equalsIgnoreCase(durabilityMode.getSelected())) {
            int percent = max <= 0 ? 0 : Mth.clamp(Math.round((remaining * 100.0f) / max), 0, 100);
            return percent + "%";
        }
        return String.valueOf(remaining);
    }

    /**
     * Returns the colour the durability number should render in for
     * the given (remaining, max) pair. Returns {@code 0xFFFFFFFF}
     * when {@link #colorByDurability} is off so the caller can use
     * the result unconditionally as the text colour. The thresholds
     * are read on a 0..100 scale to match the user-supplied spec
     * verbatim.
     */
    public int colorForDurability(int remaining, int max) {
        if (!colorByDurability.isValue()) {
            return 0xFFFFFFFF;
        }
        if (max <= 0) {
            return 0xFFFFFFFF;
        }
        float ratio = (float) remaining / (float) max;
        if (ratio > 0.75F) {
            return 0xFF55FF55; // green
        }
        if (ratio > 0.25F) {
            return 0xFFFFAA00; // yellow
        }
        return 0xFFFF5555; // red
    }

    public int getResolvedBackgroundColor(net.minecraft.client.Minecraft client) {
        if (isVanillaPreset()) {
            return client.options.getBackgroundColor(0.3F);
        }
        if (isCustomColorPreset()) return applyColorOptions(customBackgroundColor.getColor());
        if (isGradientPreset()) return getResolvedGradientStartColor();
        var palette = MenuPalettes.byName(backgroundPreset.getSelected());
        int presetColor = adjustBrightness(palette.chipActive(), colorBrightness.getValue() / 100.0f);
        int alpha = Mth.clamp(Math.round((backgroundOpacity.getValue() / 100.0f) * 255.0f), 0, 255);
        return (alpha << 24) | (presetColor & 0x00FFFFFF);
    }

    private boolean isVanillaPreset() {
        return "Vanilla".equalsIgnoreCase(backgroundPreset.getSelected());
    }

    public boolean isGradientPreset() {
        return "Gradient".equalsIgnoreCase(backgroundPreset.getSelected());
    }

    public boolean isCustomColorPreset() {
        return "Custom Color".equalsIgnoreCase(backgroundPreset.getSelected());
    }

    public int getResolvedGradientStartColor() {
        return applyColorOptions(gradientStartColor.getColor());
    }

    public int getResolvedGradientEndColor() {
        return applyColorOptions(gradientEndColor.getColor());
    }

    public String getGradientDirection() {
        return gradientDirection.getSelected();
    }

    public float getGradientAnimationOffset(long ignoredNowMs) {
        long nowNanos = System.nanoTime();
        if (gradientLastUpdateNanos < 0L) {
            gradientLastUpdateNanos = nowNanos;
            return gradientAnimationOffset;
        }
        float deltaSeconds = Mth.clamp((nowNanos - gradientLastUpdateNanos) / 1_000_000_000.0F, 0.0F, 0.10F);
        gradientLastUpdateNanos = nowNanos;
        gradientAnimationOffset = (gradientAnimationOffset + deltaSeconds * Math.max(0.0F, gradientSpeed.getValue()) * 0.5F) % 1.0F;
        return gradientAnimationOffset;
    }

    public void writeGradientColors(int[] colors, long ignoredNowMs) {
        if (colors == null || colors.length < 4) return;
        if (!isGradientPreset()) {
            int color = getResolvedBackgroundColor(Minecraft.getInstance());
            colors[0] = colors[1] = colors[2] = colors[3] = color;
            return;
        }
        int first = getResolvedGradientStartColor();
        int second = getResolvedGradientEndColor();
        int midpoint = blend(first, second, 0.5F);
        switch (gradientDirection.getSelected()) {
            case "Right to Left" -> setGradientCorners(colors, second, second, first, first);
            case "Top to Bottom" -> setGradientCorners(colors, first, second, first, second);
            case "Bottom to Top" -> setGradientCorners(colors, second, first, second, first);
            case "Diagonal Down" -> setGradientCorners(colors, first, midpoint, midpoint, second);
            case "Diagonal Up" -> setGradientCorners(colors, midpoint, second, first, midpoint);
            case "Pulse" -> setGradientCorners(colors, first, first, first, first);
            default -> setGradientCorners(colors, first, first, second, second);
        }
    }

    private int applyColorOptions(int color) {
        int alpha = Mth.clamp(Math.round(((color >>> 24) & 0xFF) * (backgroundOpacity.getValue() / 100.0F)), 0, 255);
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    private static void setGradientCorners(int[] colors, int topLeft, int bottomLeft, int topRight, int bottomRight) {
        colors[0] = topLeft;
        colors[1] = bottomLeft;
        colors[2] = topRight;
        colors[3] = bottomRight;
    }

    private static int blend(int first, int second, float progress) {
        float t = Mth.clamp(progress, 0.0F, 1.0F);
        int a = Math.round(((first >>> 24) & 0xFF) + (((second >>> 24) & 0xFF) - ((first >>> 24) & 0xFF)) * t);
        int r = Math.round(((first >>> 16) & 0xFF) + (((second >>> 16) & 0xFF) - ((first >>> 16) & 0xFF)) * t);
        int g = Math.round(((first >>> 8) & 0xFF) + (((second >>> 8) & 0xFF) - ((first >>> 8) & 0xFF)) * t);
        int b = Math.round((first & 0xFF) + ((second & 0xFF) - (first & 0xFF)) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int adjustBrightness(int color, float multiplier) {
        int r = Mth.clamp(Math.round(((color >>> 16) & 0xFF) * multiplier), 0, 255);
        int g = Mth.clamp(Math.round(((color >>> 8) & 0xFF) * multiplier), 0, 255);
        int b = Mth.clamp(Math.round((color & 0xFF) * multiplier), 0, 255);
        return (r << 16) | (g << 8) | b;
    }

    public float getHudXRatio() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return 0.0f;
        }
        resolveForCurrentScreen();
        return Mth.clamp(hudX / Math.max(1.0f, client.getWindow().getGuiScaledWidth()), 0.0f, 1.0f);
    }

    public float getHudYRatio() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return 0.0f;
        }
        resolveForCurrentScreen();
        return Mth.clamp(hudY / Math.max(1.0f, client.getWindow().getGuiScaledHeight()), 0.0f, 1.0f);
    }

    public void setHudXRatio(float ratio) {
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.getWindow() != null) {
            this.hudX = Mth.clamp(ratio, 0.0f, 1.0f) * Math.max(1, client.getWindow().getGuiScaledWidth());
            markResolvedForCurrentScreen();
        }
    }

    public void setHudYRatio(float ratio) {
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.getWindow() != null) {
            this.hudY = Mth.clamp(ratio, 0.0f, 1.0f) * Math.max(1, client.getWindow().getGuiScaledHeight());
            markResolvedForCurrentScreen();
        }
    }

    private void resolveForCurrentScreen() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return;
        }
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        if (screenWidth <= 0 || screenHeight <= 0) return;
        if (hudRefWidth <= 0 || hudRefHeight <= 0) {
            hudRefWidth = screenWidth;
            hudRefHeight = screenHeight;
            return;
        }
        if (screenWidth == hudRefWidth && screenHeight == hudRefHeight) return;
        hudX *= screenWidth / (float) hudRefWidth;
        hudY *= screenHeight / (float) hudRefHeight;
        hudRefWidth = screenWidth;
        hudRefHeight = screenHeight;
    }

    public void setHudPosition(float x, float y, int refWidth, int refHeight) {
        hudX = x;
        hudY = y;
        if (refWidth > 0 && refHeight > 0) {
            hudRefWidth = refWidth;
            hudRefHeight = refHeight;
        } else {
            markResolvedForCurrentScreen();
        }
    }

    private void markResolvedForCurrentScreen() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) return;
        hudRefWidth = client.getWindow().getGuiScaledWidth();
        hudRefHeight = client.getWindow().getGuiScaledHeight();
    }

    public int getHudRefWidth() {
        return hudRefWidth;
    }

    public int getHudRefHeight() {
        return hudRefHeight;
    }

    public void setHudReference(int width, int height) {
        hudRefWidth = width;
        hudRefHeight = height;
    }
}
