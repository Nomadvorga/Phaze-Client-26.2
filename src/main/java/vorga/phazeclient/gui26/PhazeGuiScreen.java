package vorga.phazeclient.gui26;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import vorga.phazeclient.gui26.LegacyModuleCatalog.ModuleInfo;
import vorga.phazeclient.gui26.LegacyModuleCatalog.Kind;
import vorga.phazeclient.gui26.cosmetics.CosmeticsState;
import vorga.phazeclient.gui26.cosmetics.CosmeticsRenderer;
import vorga.phazeclient.gui26.cosmetics.CosmeticThumbnailRenderer;
import vorga.phazeclient.gui26.cosmetics.CosmeticsSyncService;
import vorga.phazeclient.gui26.cosmetics.PreviewMarker;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import vorga.phazeclient.gui26.remote.RemoteRulesService;
import vorga.phazeclient.gui26.remote.ServerPolicy;
import vorga.phazeclient.gui26.remote.CloudConfigService;
import vorga.phazeclient.gui26.LegacyModuleCatalog.SettingInfo;
import vorga.phazeclient.gui26.render.BlurSnapshot;
import vorga.phazeclient.gui26.render.PhazeCanvas;
import vorga.phazeclient.base.util.Lang;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 1.21.11 click GUI rebuilt on Phaze-owned MSDF/SDF/blur pipelines.
 * No vanilla widget, font, rectangle or world render path is used here.
 */
public final class PhazeGuiScreen extends Screen {
    private static final float PREFERRED_OVERLAY_SCALE = 2.0F;
    private static final float MIN_OVERLAY_SCALE = 1.0F;
    private static final int DESIGN_WIDTH = LegacyGuiMetrics.WIDTH;
    private static final int DESIGN_HEIGHT = LegacyGuiMetrics.HEIGHT;
    private static final int HEADER_HEIGHT = LegacyGuiMetrics.HEADER_HEIGHT;
    private static final int SIDEBAR_WIDTH = LegacyGuiMetrics.SIDEBAR_WIDTH;
    private static final int GRID_X = LegacyGuiMetrics.CONTENT_X;
    private static final int GRID_TOP = LegacyGuiMetrics.GRID_Y;
    private static final int CARD_GAP_X = LegacyGuiMetrics.CARD_GAP_X;
    private static final int CARD_GAP_Y = LegacyGuiMetrics.CARD_GAP_Y;
    private static final int CARD_HEIGHT = LegacyGuiMetrics.CARD_HEIGHT;
    private static final float PANEL_OPACITY = 0.70F;
    /** Neutral world dim; it must never inherit the selected GUI theme hue. */
    private static final int WORLD_DIM = 0x88020B0B;
    private static final float STRUCTURE_OPACITY = 0.20F;
    private static long arrowCursor;
    private static long pointerCursor;
    private static long textCursor;
    private static long horizontalResizeCursor;
    private static final String[] THEMES = {
            "Lunar Blue", "Mocha Gold", "Rose Quartz", "Emerald Frost", "Arctic Mint", "Crimson Silk",
            "Solar Ember", "Midnight Bloom", "Desert Mirage", "Sapphire Steel", "Velvet Plum", "Frosted Peach",
            "Moss Smoke", "Polar Night", "Snow", "Obsidian", "Nebula", "Coral", "Jade", "Sunset", "Violet", "Ocean"
    };

    private static final String[] TABS = {"MODS", "SETTINGS", "COSMETICS", "CONFIGS"};
    private static final String[] FILTERS = {"ALL", "HUD", "UTILITIES", "OTHER"};
    private static final ModuleInfo[] MODULES = PhazeRuntime.modules();

    private final @Nullable Screen parent;
    private final UiMotion motion = new UiMotion();
    private final boolean autotestMods = "1".equals(System.getenv("PHAZE_GUI_AUTOTEST_MODS"));
    private final boolean[] enabled = PhazeRuntime.enabledArray();
    private final boolean[] multi = {true, false, true};
    private final List<Hit> settingHits = new ArrayList<>();
    private final Set<String> seededResetAnimations = new HashSet<>();
    private final Set<String> seededSliderAnimations = new HashSet<>();
    private final Set<String> cosmeticWarmupRequested = new HashSet<>();
    private final Map<String, String> previousSelectValues = new HashMap<>();
    private final Map<String, Integer> selectDirections = new HashMap<>();
    private final Map<String, SettingInfo> catalogHitSettings = new HashMap<>();
    private final Map<String, Object> catalogSettingValues = PhazeRuntime.settingValues();
    private final Map<String, Float> catalogSliderProgress = new HashMap<>();
    private final Map<String, TextLayout> catalogTextLayouts = new HashMap<>();
    private final List<Integer> visibleModuleCache = new ArrayList<>();
    private String[] configs = ConfigProfileService.list().toArray(String[]::new);
    private int cachedModuleFilter = -1;
    private String cachedModuleSearch = "\u0000";

    private int selectedTab;
    private int selectedFilter;
    private int selectedConfig;
    private int lastMouseX;
    private int lastMouseY;
    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;
    private int detailModule = -1;
    private boolean detailOpen;
    private boolean checkbox = true;
    private boolean tabFade = true;
    private float slider = 0.68F;
    private float historySlider = 0.26F;
    private int selectIndex = 1;
    private int colorIndex;
    private int languageIndex;
    private boolean renderOtherPlayerCosmetics = true;
    private String cosmeticCategory = "ALL";
    private float cosmeticScroll;
    private float cosmeticScrollTarget;
    private float cosmeticMaxScroll;
    private String cosmeticPreviewSelection = CosmeticsState.WIMGS;
    private float cosmeticPreviewYaw = 18.0F;
    private boolean draggingCosmeticPreview;
    private boolean draggingCosmeticMotion;
    private boolean draggingCosmeticPetFollow;
    private boolean groupOpen;
    private boolean itemEnabled = true;
    private boolean bindListening;
    private int moduleBindListening = -1;
    private boolean textFocused;
    private String catalogInputId = "";
    private int catalogCaret;
    private int catalogAnchor;
    private float catalogTextOffset;
    private boolean draggingCatalogText;
    private boolean searchFocused;
    private boolean itemPickerOpen;
    private String itemPickerParentId = "";
    private String itemPickerSearch = "";
    private String itemPickerCachedSearch = "\u0000";
    private final List<ItemStack> itemPickerItems = new ArrayList<>();
    private float itemPickerScroll;
    private float itemPickerScrollTarget;
    private float itemPickerMaxScroll;
    private boolean colorPopup;
    private String colorPopupTitle = "Fog Color";
    private boolean draggingColorPopup;
    private boolean draggingColorSaturation;
    private boolean draggingColorHue;
    private String colorPopupSettingId = "color";
    private float colorHue = 0.22F;
    private float colorSaturation = 0.45F;
    private float colorValue = 0.96F;
    private int hudTextColor = 0xFFDFF58A;
    private int showcaseColor = 0xFF4FDCA3;
    private float colorPopupX = Float.NaN;
    private float colorPopupY = Float.NaN;
    private float detailScroll;
    private float detailScrollTarget;
    private float detailMaxScroll;
    private float moduleScroll;
    private float moduleScrollTarget;
    private float configScroll;
    private float configScrollTarget;
    private boolean draggingValue;
    private boolean draggingSearch;
    private boolean draggingPanel;
    private float panelOffsetX;
    private float panelOffsetY;
    private float dragValueX;
    private float dragValueWidth;
    private String dragValueId = "";
    private float overlayRenderScale = 1.0F;
    private int overlayViewportWidth = DESIGN_WIDTH;
    private int overlayViewportHeight = DESIGN_HEIGHT;
    private float guiSizeTarget = 1.0F;
    private float guiSizeVisual = 1.0F;
    private float guiSizeSetting = 1.0F;
    private float blurRadiusTarget = 0.50F;
    private float blurRadiusVisual = 0.50F;
    private boolean animationsEnabled = true;
    private boolean clickSounds = true;
    private boolean muteMusic = true;
    private int themeFrom;
    private int themeTarget;
    private float themeBlend = 1.0F;
    private String textValue = "Phaze Client";
    private String search = "";
    private int searchCaret;
    private int searchAnchor;
    private float searchOffset;
    private float[] searchPositions = {0};
    private String actionStatus = "RUN";
    private volatile String configCloudStatus = "";
    private boolean closing;

    public PhazeGuiScreen(@Nullable Screen parent) {
        super(Component.literal("Phaze Client"));
        this.parent = parent;
        blurRadiusTarget = blurRadiusVisual = (float)PhazeRuntime.globalNumber("blur", .50);
        guiSizeTarget = guiSizeVisual = guiSizeSetting = (float)PhazeRuntime.globalNumber("scale", 1.0);
        themeFrom = themeTarget = (int)Math.round(PhazeRuntime.globalNumber("theme", 0));
        languageIndex = (int)Math.round(PhazeRuntime.globalNumber("language", 0));
        Lang.setActive(languageIndex == 1 ? Lang.RU : Lang.EN);
        hudTextColor = PhazeRuntime.globalColor("hudTextColor", 0xFFDFF58A);
        renderOtherPlayerCosmetics = PhazeRuntime.globalBoolean("cosmetics", true);
        animationsEnabled = PhazeRuntime.globalBoolean("animations", true);
        clickSounds = PhazeRuntime.globalBoolean("sounds", true);
        muteMusic = PhazeRuntime.globalBoolean("muteMusic", true);
        if ("1".equals(System.getenv("PHAZE_GUI_AUTOTEST_DETAIL"))) {
            selectedFilter = 3;
            detailModule = 5;
            detailOpen = true;
            colorPopup = "1".equals(System.getenv("PHAZE_GUI_AUTOTEST_COLOR"));
        }
        // UiMotion.linear intentionally defaults a zero-target track to 1 so
        // reversing ordinary animations works. Closed overlays must never
        // inherit that behavior on the first GUI frame: the item picker would
        // otherwise submit the complete item registry for its 200 ms fade-out.
        motion.set("color.popup", colorPopup ? 1.0F : 0.0F);
        motion.set("item.picker", itemPickerOpen ? 1.0F : 0.0F);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (minecraft.level == null) extractPanorama(graphics, delta);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (autotestMods) selectedTab = 0;
        if ("1".equals(System.getenv("PHAZE_GUI_AUTOTEST_COSMETICS"))) selectedTab = 2;
        settingHits.clear();
        catalogHitSettings.clear();
        LegacyPalette.apply(themeTarget);
        Lang.setActive(languageIndex == 1 ? Lang.RU : Lang.EN);
        motion.beginFrame();
        // GUI Scale is a layout setting, not an animation track. Applying it
        // immediately after slider release avoids the whole menu growing in view.
        guiSizeVisual = guiSizeTarget;
        float themeProgress = animationsEnabled ? motion.linear("theme.blend", 1.0F, 0.30F) : 1.0F;
        themeBlend = easeOut(themeProgress);
        blurRadiusVisual = animationsEnabled ? motion.to("global.blur-radius", blurRadiusTarget, 10.0F) : blurRadiusTarget;
        BlurSnapshot.setRadiusPixels(blurRadiusVisual * 48.0F * 2.1F * 2.0F);
        updateOverlayMetrics();
        lastMouseX = Math.round(mouseX / overlayRenderScale);
        lastMouseY = Math.round(mouseY / overlayRenderScale);

        panelWidth = Math.min(DESIGN_WIDTH, Math.max(LegacyGuiMetrics.MIN_WIDTH, overlayViewportWidth - LegacyGuiMetrics.SCREEN_MARGIN));
        panelHeight = Math.min(DESIGN_HEIGHT, Math.max(LegacyGuiMetrics.MIN_HEIGHT, overlayViewportHeight - LegacyGuiMetrics.SCREEN_MARGIN));
        panelX = Math.round((overlayViewportWidth - panelWidth) / 2.0F + panelOffsetX);
        float targetOpen = closing ? 0.0F : 1.0F;
        float open = animationsEnabled ? motion.linear("screen.open", targetOpen, 0.20F) : targetOpen;
        float fade = open * open;
        // Exact 1.21.4 MenuScreen/MathUtil.scale curve: the animation itself
        // is linear for 200 ms and MathUtil maps it from 50% to 100%.
        float scale = 0.5F + open * 0.5F;
        panelY = Math.round((overlayViewportHeight - panelHeight) / 2.0F + panelOffsetY);

        PhazeCanvas canvas = new PhazeCanvas(graphics);
        graphics.pose().pushMatrix();
        graphics.pose().scale(overlayRenderScale, overlayRenderScale);
        canvas.roundedRect(0, 0, overlayViewportWidth, overlayViewportHeight, 0, 0.7F,
                rawAlpha(WORLD_DIM, fade));
        graphics.pose().pushMatrix();
        graphics.pose().translate(panelX + panelWidth / 2.0F, panelY + panelHeight / 2.0F);
        graphics.pose().scale(scale, scale);
        graphics.pose().translate(-(panelX + panelWidth / 2.0F), -(panelY + panelHeight / 2.0F));
        if (draggingPanel) {
            if (Math.abs(panelOffsetX) < 6) canvas.roundedRect(overlayViewportWidth / 2.0F, 0, .55F, overlayViewportHeight, 0, .5F, alpha(LegacyPalette.ACTIVE, fade * .55F));
            if (Math.abs(panelOffsetY) < 6) canvas.roundedRect(0, overlayViewportHeight / 2.0F, overlayViewportWidth, .55F, 0, .5F, alpha(LegacyPalette.ACTIVE, fade * .55F));
        }
        boolean blurEnabled = blurRadiusVisual > 0.001F;
        float blurStrength = blurStrength(blurRadiusVisual) * open;
        if (blurEnabled) {
            // Keep the captured world blur and the GUI color on independent
            // layers, exactly like the legacy framebuffer + panel rectangle.
            float dimOpacity = ((WORLD_DIM >>> 24) & 255) / 255.0F;
            canvas.blurTinted(panelX, panelY, panelWidth, panelHeight, 8, blurStrength,
                    dimOpacity, fade, opaque(WORLD_DIM));
        }
        // This non-blurred color rectangle is permanent. Blur fades underneath
        // it, so crossing radius zero can no longer replace the whole panel in
        // one frame or wash out the selected theme color.
        canvas.roundedRect(panelX, panelY, panelWidth, panelHeight, 8, 1.0F,
                alpha(opaque(LegacyPalette.PANEL), fade * PANEL_OPACITY));
        canvas.roundedOutline(panelX, panelY, panelWidth, panelHeight, 8, alpha(LegacyPalette.BORDER, fade));

        drawChrome(canvas, fade);
        float page = animationsEnabled ? motion.to("page.switch", 1.0F, 16.0F) : 1.0F;
        graphics.pose().pushMatrix();
        graphics.pose().translate((1.0F - easeOut(page)) * 14.0F, 0);
        if (selectedTab == 0) {
            // Detail replaces the module viewport. Submitting the hidden grid here
            // used to render all 88 cards underneath translucent setting rows.
            if (!detailOpen) drawMods(canvas, fade * page);
        }
        else drawSecondaryTab(canvas, fade * page);
        graphics.pose().popMatrix();

        if (detailOpen && detailModule >= 0) {
            graphics.nextStratum();
            drawDetail(canvas, fade, 1.0F);
        }
        float popup = animationsEnabled ? motion.linear("color.popup", colorPopup ? 1.0F : 0.0F, 0.20F)
                : (colorPopup ? 1.0F : 0.0F);
        if (popup > 0.01F) {
            graphics.nextStratum();
            float px = Float.isNaN(colorPopupX) ? panelX - 10 : colorPopupX;
            float py = Float.isNaN(colorPopupY) ? panelY + 108 : colorPopupY;
            float eased = easeOut(popup);
            graphics.pose().pushMatrix();
            graphics.pose().translate(px + 63, py + 61.5F);
            float popupScale = 0.88F + eased * 0.12F;
            graphics.pose().scale(popupScale, popupScale);
            graphics.pose().translate(-(px + 63), -(py + 61.5F));
            drawColorPopup(canvas, fade * popup);
            graphics.pose().popMatrix();
        }
        float picker = animationsEnabled ? motion.linear("item.picker", itemPickerOpen ? 1.0F : 0.0F, 0.20F)
                : (itemPickerOpen ? 1.0F : 0.0F);
        if (picker > 0.01F) {
            graphics.nextStratum();
            drawItemPicker(canvas, fade * picker);
        }
        graphics.pose().popMatrix();
        graphics.pose().popMatrix();
        updateMouseCursor();
    }

    private void updateMouseCursor() {
        if (minecraft == null || minecraft.getWindow() == null) return;
        if (arrowCursor == 0L) arrowCursor = GLFW.glfwCreateStandardCursor(GLFW.GLFW_ARROW_CURSOR);
        if (pointerCursor == 0L) pointerCursor = GLFW.glfwCreateStandardCursor(GLFW.GLFW_POINTING_HAND_CURSOR);
        if (textCursor == 0L) textCursor = GLFW.glfwCreateStandardCursor(GLFW.GLFW_IBEAM_CURSOR);
        if (horizontalResizeCursor == 0L) horizontalResizeCursor = GLFW.glfwCreateStandardCursor(GLFW.GLFW_HRESIZE_CURSOR);

        long cursor = arrowCursor;
        boolean dynamic = PhazeRuntime.enabled("animations")
                && PhazeRuntime.bool("animations", "Dynamic Cursor");
        if (dynamic && draggingValue) {
            cursor = horizontalResizeCursor;
        } else if (dynamic && cursorOverTextControl()) {
            cursor = textCursor;
        } else if (dynamic && cursorOverInteractiveControl()) {
            cursor = pointerCursor;
        }
        GLFW.glfwSetCursor(minecraft.getWindow().handle(), cursor);
    }

    private boolean cursorOverTextControl() {
        if (itemPickerOpen) {
            int x = itemPickerX() + 12;
            int y = itemPickerY() + 25;
            if (inside(lastMouseX, lastMouseY, x, y, 312, 18)) return true;
        }
        if (selectedTab == 0 && !detailOpen
                && inside(lastMouseX, lastMouseY, panelX + panelWidth - 92, panelY + 39, 82, 14)) {
            return true;
        }
        for (Hit hit : settingHits) {
            SettingInfo setting = catalogHitSettings.get(hit.id());
            if (setting != null && setting.kind() == Kind.TEXT
                    && inside(lastMouseX, lastMouseY, hit.x(), hit.y(), hit.w(), hit.h())
                    && catalogTextHit(hit, lastMouseX, lastMouseY)) {
                return true;
            }
        }
        return false;
    }

    private boolean cursorOverInteractiveControl() {
        if (itemPickerOpen && inside(lastMouseX, lastMouseY, itemPickerX(), itemPickerY(), 336, 238)) return true;
        if (selectedTab == 0 && !detailOpen) {
            int cardWidth = (panelWidth - 112 - CARD_GAP_X * 2) / 3;
            List<Integer> visible = visibleModules();
            for (int n = 0; n < visible.size(); n++) {
                int x = panelX + GRID_X + (n % 3) * (cardWidth + CARD_GAP_X);
                int y = Math.round(panelY + GRID_TOP + (n / 3) * (CARD_HEIGHT + CARD_GAP_Y) - moduleScroll);
                if (inside(lastMouseX, lastMouseY, x, y + 50, cardWidth, 36)) return true;
            }
        }
        for (Hit hit : settingHits) {
            if (!inside(lastMouseX, lastMouseY, hit.x(), hit.y(), hit.w(), hit.h())) continue;
            SettingInfo setting = catalogHitSettings.get(hit.id());
            if (setting == null) return true;
            return switch (setting.kind()) {
                case BOOLEAN, GROUP -> toggleHit(hit, lastMouseX, lastMouseY);
                case ITEM -> toggleHit(hit, lastMouseX, lastMouseY)
                        || itemColorHit(hit, lastMouseX, lastMouseY)
                        || itemIconHit(hit, lastMouseX, lastMouseY);
                case COLOR, MULTI, SELECT -> true;
                case VALUE -> lastMouseX >= hit.x() + hit.w() - 103;
                case TEXT -> catalogTextHit(hit, lastMouseX, lastMouseY);
                default -> false;
            };
        }
        return false;
    }

    private void drawChrome(PhazeCanvas c, float open) {
        int header = alpha(opaque(LegacyPalette.HEADER), open * STRUCTURE_OPACITY);
        int sidebar = alpha(opaque(LegacyPalette.SIDEBAR), open * STRUCTURE_OPACITY);
        int border = alpha(LegacyPalette.BORDER, open);

        c.roundedRect(panelX + 1, panelY + 1, panelWidth - 2, HEADER_HEIGHT, 7, 0.9F, header);
        if (selectedTab != 2) {
            c.roundedRect(panelX + 1, panelY + HEADER_HEIGHT, SIDEBAR_WIDTH, panelHeight - HEADER_HEIGHT - 1, 0, 0.7F, sidebar);
            c.roundedRect(panelX + SIDEBAR_WIDTH, panelY + HEADER_HEIGHT, 1, panelHeight - HEADER_HEIGHT - 1, 0, 0.5F, border);
        }
        c.roundedRect(panelX + 1, panelY + HEADER_HEIGHT, panelWidth - 2, 1, 0, 0.5F, border);

        float tabX = panelX + 120;
        for (int i = 0; i < TABS.length; i++) {
            float w = c.boldWidth(TABS[i], 6.7F) + 18;
            boolean hovered = inside(lastMouseX, lastMouseY, tabX, panelY + 8, w, 17);
            float hover = motion.to("tab.hover." + i, hovered ? 1 : 0, 16);
            float active = motion.to("tab.active." + i, selectedTab == i ? 1 : 0, 13);
            int fill = mix(LegacyPalette.HEADER, LegacyPalette.CHIP, Math.max(hover * .55F, active));
            c.roundedRect(tabX, panelY + 8, w, 17, 2.5F, .8F, alpha(fill, open));
            c.roundedOutline(tabX, panelY + 8, w, 17, 2.5F,
                    alpha(mix(LegacyPalette.BORDER, LegacyPalette.ACTIVE, active * .55F), open));
            int text = mix(LegacyPalette.MUTED, LegacyPalette.TEXT, Math.max(hover, active));
            c.bold(TABS[i], 6.7F, tabX + (w - c.boldWidth(TABS[i], 6.7F)) / 2, panelY + 13.4F, alpha(text, open));
            tabX += w + 8;
        }

        if (selectedTab != 2) drawConfigs(c, open);
    }

    private void drawConfigs(PhazeCanvas c, float open) {
        int footerY = panelY + panelHeight - 42;
        float listHeight = footerY - (panelY + 41) - 4;
        float contentHeight = configs.length * 18.5F - 1;
        float maxScroll = Math.max(0, contentHeight - listHeight);
        configScrollTarget = Math.min(configScrollTarget, maxScroll);
        configScroll = smoothScroll("config.scroll", configScrollTarget);
        float rowY = panelY + 41 - configScroll;
        float rowH = 17.5F;
        c.clip(panelX + 4, panelY + 41, 93, listHeight);
        for (int i = 0; i < configs.length; i++) {
            if (rowY + rowH < panelY + 41 || rowY > footerY - 4) {
                rowY += rowH + 1;
                continue;
            }
            boolean hovered = inside(lastMouseX, lastMouseY, panelX + 5, rowY, 91, rowH);
            float hover = motion.to("config.hover." + i, hovered ? 1 : 0, 16);
            float selected = motion.to("config.active." + i, selectedConfig == i ? 1 : 0, 13);
            int fill = mix(LegacyPalette.ROW, LegacyPalette.ROW_HOVER, hover * .7F);
            fill = mix(fill, LegacyPalette.ROW_ACTIVE, selected);
            c.roundedRect(panelX + 5, rowY, 91, rowH, 1.7F, .7F, alpha(fill, open));
            c.roundedOutline(panelX + 5, rowY, 91, rowH, 1.7F,
                    alpha(mix(LegacyPalette.BORDER, LegacyPalette.ACTIVE, selected * .6F), open));
            c.bold(clip(configs[i], 18), 5.9F, panelX + 10, rowY + 5.2F,
                    alpha(LegacyPalette.TEXT, open));
            c.icon("phaze:textures/menu/cross.png", panelX + 83, rowY + 6.2F, 6, 6,
                    alpha(LegacyPalette.MUTED, open));
            rowY += rowH + 1;
        }
        c.unclip();
        smallButton(c, panelX + 5, footerY, 91, 15, "NEW CONFIG", false, open, "footer.new");
        smallButton(c, panelX + 5, footerY + 19, 91, 15, "EDIT HUD LAYOUT", true, open, "footer.hud");
    }

    private void drawMods(PhazeCanvas c, float open) {
        drawFilters(c, open);
        drawSearch(c, open);

        List<Integer> visible = visibleModules();
        int gridWidth = panelWidth - 112;
        int cardWidth = (gridWidth - CARD_GAP_X * 2) / 3;
        int rows = (visible.size() + 2) / 3;
        int contentHeight = rows == 0 ? 0 : rows * CARD_HEIGHT + (rows - 1) * CARD_GAP_Y;
        int viewportHeight = panelHeight - GRID_TOP - LegacyGuiMetrics.GRID_BOTTOM;
        int viewportTop = panelY + GRID_TOP;
        int viewportBottom = viewportTop + viewportHeight;
        float maxScroll = Math.max(0, contentHeight - viewportHeight);
        moduleScrollTarget = Math.min(moduleScrollTarget, maxScroll);
        moduleScroll = smoothScroll("module.scroll", moduleScrollTarget);
        c.clip(panelX + SIDEBAR_WIDTH + 1, panelY + GRID_TOP,
                panelWidth - SIDEBAR_WIDTH - 2, viewportHeight);
        for (int n = 0; n < visible.size(); n++) {
            int index = visible.get(n);
            int col = n % 3;
            int row = n / 3;
            int x = panelX + GRID_X + col * (cardWidth + CARD_GAP_X);
            int y = Math.round(panelY + GRID_TOP + row * (CARD_HEIGHT + CARD_GAP_Y) - moduleScroll);
            if (y + CARD_HEIGHT <= viewportTop || y >= viewportBottom) continue;
            drawModuleCard(c, index, x, y, cardWidth, open);
        }
        c.unclip();
    }

    private void drawFilters(PhazeCanvas c, float open) {
        float x = panelX + GRID_X;
        for (int i = 0; i < FILTERS.length; i++) {
            float w = c.boldWidth(FILTERS[i], 6.25F) + 16;
            boolean hover = inside(lastMouseX, lastMouseY, x, panelY + 39, w, 14);
            float hp = motion.to("filter.hover." + i, hover ? 1 : 0, 16);
            float active = motion.to("filter.active." + i, selectedFilter == i ? 1 : 0, 13);
            int fill = mix(LegacyPalette.CHIP, LegacyPalette.ACTIVE, Math.max(active, hp * .2F));
            c.roundedRect(x, panelY + 39, w, 14, 2, .7F, alpha(fill, open));
            int text = mix(LegacyPalette.MUTED, LegacyPalette.TEXT, Math.max(active, hp));
            c.bold(FILTERS[i], 6.25F, x + (w - c.boldWidth(FILTERS[i], 6.25F)) / 2,
                    panelY + 43.2F, alpha(text, open));
            x += w + 4;
        }
    }

    private void drawSearch(PhazeCanvas c, float open) {
        int x = panelX + panelWidth - 92;
        int y = panelY + 39;
        boolean hover = inside(lastMouseX, lastMouseY, x, y, 82, 14);
        float focus = motion.to("search.focus", searchFocused ? 1 : 0, 14);
        c.roundedRect(x, y, 82, 14, 2, .7F, alpha(LegacyPalette.ROW, open));
        c.roundedOutline(x, y, 82, 14, 2, alpha(mix(LegacyPalette.BORDER, LegacyPalette.ACTIVE,
                Math.max(focus, hover ? .25F : 0)), open));
        drawMagnifier(c, x + 3, y + 3.5F, alpha(LegacyPalette.MUTED, open));
        float caretWidth = c.width(search.substring(0, Math.min(searchCaret, search.length())), 5.7F);
        searchPositions = new float[search.length() + 1];
        for (int i = 1; i <= search.length(); i++) searchPositions[i] = c.width(search.substring(0, i), 5.7F);
        float available = 64;
        searchOffset = Math.max(0, caretWidth - available);
        c.clip(x + 12, y + 2, 67, 10);
        if (searchFocused && searchCaret != searchAnchor) {
            int from = Math.min(searchCaret, searchAnchor);
            int to = Math.max(searchCaret, searchAnchor);
            float sx = x + 13 + c.width(search.substring(0, from), 5.7F) - searchOffset;
            float sw = c.width(search.substring(from, to), 5.7F);
            c.roundedRect(sx, y + 3, sw, 8, 1, .5F, alpha(0x6625B7A3, open));
        }
        c.text(search.isEmpty() ? Lang.translate("Search") : search, 5.7F, x + 13 - searchOffset, y + 4.2F,
                alpha(search.isEmpty() ? LegacyPalette.MUTED : LegacyPalette.TEXT, open));
        if (searchFocused && ((System.nanoTime() / 450_000_000L) & 1) == 0) {
            float tx = x + 13 + caretWidth - searchOffset;
            c.roundedRect(tx, y + 3, 1, 8, 0, .5F, alpha(LegacyPalette.ACTIVE, open));
        }
        c.unclip();
    }

    private void drawModuleCard(PhazeCanvas c, int index, int x, int y, int w, float open) {
        ModuleInfo module = MODULES[index];
        boolean hover = inside(lastMouseX, lastMouseY, x, y, w, CARD_HEIGHT);
        float hp = motion.to("module.hover." + index, hover ? 1 : 0, 14);
        float state = motion.to("module.state." + index, enabled[index] ? 1 : 0, 10);
        int border = mix(LegacyPalette.BORDER, enabled[index] ? LegacyPalette.ACTIVE : LegacyPalette.BORDER_HOVER,
                Math.max(hp * .35F, state));

        c.roundedRect(x, y, w, CARD_HEIGHT, 8, 1, alpha(mix(LegacyPalette.CARD, LegacyPalette.CARD_HOVER, hp * .45F), open));
        // Exact 1.21.4 card-hover wash: a decelerated 6% white layer over
        // the complete card, independent of the selected theme hue.
        if (hp > .001F) {
            c.roundedRect(x, y, w, CARD_HEIGHT, 8, 1,
                    rawAlpha(0xFFFFFFFF, open * hp * .06F));
        }
        c.roundedOutline(x, y, w, CARD_HEIGHT, 8, .8F, alpha(border, open));
        drawIcon(c, module.icon(), x + w / 2.0F, y + 14, alpha(mix(LegacyPalette.MUTED, LegacyPalette.TEXT, hp), open));

        float titleSize = c.width(module.name(), 7.7F) > w - 10 ? 6.35F : 7.7F;
        float titleWidth = c.width(module.name(), titleSize);
        c.text(module.name(), titleSize, x + (w - titleWidth) / 2, y + 35,
                alpha(mix(LegacyPalette.MUTED, LegacyPalette.TEXT, Math.max(hp, state * .45F)), open));

        int optionsY = y + 50;
        boolean optionsHover = inside(lastMouseX, lastMouseY, x, optionsY, w, 18);
        float oh = motion.to("module.options." + index, optionsHover ? 1 : 0, 16);
        c.roundedRect(x + 1, optionsY, w - 2, 18, 0, .6F,
                alpha(mix(LegacyPalette.OPTIONS, LegacyPalette.TEXT, oh * .055F), open));
        c.roundedRect(x + w - 27, optionsY, 1, 18, 0, .5F, alpha(LegacyPalette.BORDER, open));
        c.bold("OPTIONS", 6.25F, x + 11, optionsY + 5.7F,
                alpha(mix(LegacyPalette.TEXT, 0xFFFFFFFF, oh * .10F), open));
        drawGear(c, x + w - 14, optionsY + 9,
                alpha(mix(LegacyPalette.MUTED, 0xFFFFFFFF, oh * .10F), open));

        int stateY = y + 68;
        int stateColor = mix(LegacyPalette.DISABLED, LegacyPalette.ENABLED, state);
        c.bottomRoundedRect(x + 1, stateY, w - 2, 17, 7, .7F, rawAlpha(stateColor, open));
        String stateLabel = Lang.translate(enabled[index] ? "ENABLED" : "DISABLED");
        c.bold(stateLabel, 6.8F,
                x + (w - c.boldWidth(stateLabel, 6.8F)) / 2,
                stateY + 5.1F, alpha(0xFFFFFFFF, open));
    }

    private void drawSecondaryTab(PhazeCanvas c, float open) {
        switch (selectedTab) {
            case 1 -> drawClientSettings(c, open);
            case 2 -> drawCosmetics(c, open);
            case 3 -> drawConfigManager(c, open);
            default -> { }
        }
    }

    private void drawClientSettings(PhazeCanvas c, float a) {
        settingHits.clear();
        catalogHitSettings.clear();
        int x = panelX + SIDEBAR_WIDTH + 13;
        int w = panelWidth - SIDEBAR_WIDTH - 26;
        int y = panelY + 49;
        y = legacySection(c, x, y, w, "THEMES", a, panelY + 38, panelY + panelHeight - 6);
        y = legacySelect(c, x, y, w, "Theme", themeName(themeTarget), "global.theme", a, panelY + 38, panelY + panelHeight - 6);
        y = legacyValue(c, x, y, w, "Blur Radius", String.format(Locale.ROOT, "%.1f", blurRadiusTarget * 32.0F),
                blurRadiusTarget, "global.blur", a, panelY + 38, panelY + panelHeight - 6);
        y = legacySelect(c, x, y, w, "Language", languageIndex == 0 ? "EN" : "RU", "global.language", a,
                panelY + 38, panelY + panelHeight - 6);
        y = legacyColor(c, x, y, w, "Hud Text Color", "global.hud-color", a, panelY + 38, panelY + panelHeight - 6);
        float sizeProgress = clamp((guiSizeSetting - .9F) / 1.6F);
        y = legacyValue(c, x, y, w, "GUI Scale", String.format(Locale.ROOT, "%.1f", guiSizeSetting), sizeProgress,
                "global.scale", a, panelY + 38, panelY + panelHeight - 6);
        legacyBoolean(c, x, y, w, "Render Other Player Cosmetics", renderOtherPlayerCosmetics,
                "global.cosmetics", a, panelY + 38, panelY + panelHeight - 6);
    }

    private static final String[] COSMETIC_CATEGORIES = {"ALL", "WINGS", "CAPES", "HATS", "PETS"};

    /** Catalog entries currently laid out, so a click can resolve what was hit. */
    private final Map<String, float[]> cosmeticHits = new HashMap<>();

    private List<String> cosmeticsFor(String category) {
        List<String> result = new ArrayList<>();
        for (CosmeticsState.CosmeticEntry entry : CosmeticsState.getInstance().getCatalog()) {
            String name = entry.name();
            boolean matches = switch (category) {
                case "WINGS" -> CosmeticsState.isWing(name);
                case "CAPES" -> CosmeticsState.isCape(name);
                case "HATS" -> CosmeticsState.isHat(name);
                case "PETS" -> CosmeticsState.isPet(name);
                default -> true;
            };
            if (matches) result.add(name);
        }
        return result;
    }

    private void drawCosmetics(PhazeCanvas c, float a) {
        cosmeticHits.clear();
        CosmeticsState state = CosmeticsState.getInstance();
        int left = panelX + 9;
        int top = panelY + 41;
        int contentHeight = panelHeight - 50;
        int categoryW = 61;
        int previewW = 142;
        int previewX = panelX + panelWidth - 9 - previewW;
        int gridX = left + categoryW + 7;
        int gridW = previewX - 7 - gridX;
        int cardsTop = top + 25;

        if (cosmeticPreviewSelection == null || !state.isAvailable(cosmeticPreviewSelection)) {
            cosmeticPreviewSelection = state.getSelectedWing();
            if (CosmeticsState.NONE.equalsIgnoreCase(cosmeticPreviewSelection)
                    || !state.isAvailable(cosmeticPreviewSelection)) {
                List<String> available = cosmeticsFor("ALL");
                cosmeticPreviewSelection = available.isEmpty() ? CosmeticsState.WIMGS : available.getFirst();
            }
        }

        c.bold(Lang.t("cosmetics.title"), 8.4F, gridX, top, alpha(LegacyPalette.TEXT, a));
        c.text(Lang.t("cosmetics.subtitle"), 5.3F, gridX, top + 10.5F,
                alpha(LegacyPalette.MUTED, a));

        for (int i = 0; i < COSMETIC_CATEGORIES.length; i++) {
            String label = COSMETIC_CATEGORIES[i];
            float y = cardsTop + i * 28;
            boolean selected = label.equals(cosmeticCategory);
            boolean hover = inside(lastMouseX, lastMouseY, left, y, categoryW, 24);
            float hp = motion.to("cosmetic.cat." + label, hover ? 1 : 0, 16);
            c.roundedRect(left, y, categoryW, 24, 5, .8F, alpha(selected
                    ? LegacyPalette.ROW_ACTIVE
                    : mix(LegacyPalette.CHIP, LegacyPalette.ROW_HOVER, hp * .5F), a));
            c.roundedOutline(left, y, categoryW, 24, 5,
                    alpha(selected ? LegacyPalette.ACTIVE : LegacyPalette.BORDER, a));
            String categoryLabel = cosmeticCategoryLabel(label);
            c.icon("phaze:textures/cosmetics/category_" + label.toLowerCase(Locale.ROOT) + ".png",
                    left + 7.5F, y + 6.5F, 11, 11,
                    alpha(selected ? LegacyPalette.ACTIVE : LegacyPalette.MUTED, a));
            c.bold(categoryLabel, 5.8F, left + 21, y + 8.7F,
                    alpha(selected ? LegacyPalette.TEXT : LegacyPalette.MUTED, a));
            cosmeticHits.put("cat:" + label, new float[]{left, y, categoryW, 24});
        }

        float cardGap = 6.0F;
        float cardW = (gridW - cardGap) / 2.0F;
        float cardH = 61.0F;
        List<String> names = cosmeticsFor(cosmeticCategory);
        int viewportTop = cardsTop;
        int viewportBottom = panelY + panelHeight - 9;
        int rows = (names.size() + 1) / 2;
        cosmeticMaxScroll = Math.max(0.0F,
                rows * (cardH + cardGap) - cardGap - (viewportBottom - viewportTop));
        cosmeticScrollTarget = Math.max(0.0F, Math.min(cosmeticScrollTarget, cosmeticMaxScroll));
        cosmeticScroll = smoothScroll("cosmetic.scroll", cosmeticScrollTarget);
        c.clip(gridX, viewportTop, gridW, viewportBottom - viewportTop);
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            float cx = gridX + (i % 2) * (cardW + cardGap);
            float cy = cardsTop + (i / 2) * (cardH + cardGap) - cosmeticScroll;
            if (cy + cardH < viewportTop || cy > viewportBottom) continue;
            boolean equipped = state.isEquipped(name);
            boolean available = state.isAvailable(name);
            boolean selected = name.equalsIgnoreCase(cosmeticPreviewSelection);
            boolean hover = inside(lastMouseX, lastMouseY, cx, cy, cardW, cardH);
            float hp = motion.to("cosmetic.card." + name, hover ? 1 : 0, 16);
            float sp = motion.to("cosmetic.selected." + name, selected ? 1 : 0, 14);
            c.roundedRect(cx, cy, cardW, cardH, 4, .8F,
                    alpha(mix(available ? LegacyPalette.CARD : LegacyPalette.DIM, LegacyPalette.CARD_HOVER, hp * .5F), a));
            c.roundedOutline(cx, cy, cardW, cardH, 4, .55F + sp * .7F,
                    alpha(mix(LegacyPalette.BORDER, LegacyPalette.ACTIVE, Math.max(sp, hp * .25F)), a));
            drawCosmeticThumbnail(c, name, cx + 4, cy + 3, cardW - 8, cardH - 21, a);
            String label = clip(CosmeticsState.displayNameFor(name), Math.max(4, (int)((cardW - 8) / 3.4F)));
            c.text(label, 5.9F, cx + (cardW - c.width(label, 5.9F)) / 2, cy + cardH - 14,
                    alpha(available ? LegacyPalette.TEXT : LegacyPalette.MUTED, a));
            if (equipped) {
                String badge = Lang.t("cosmetics.equipped");
                float badgeW = c.boldWidth(badge, 3.9F) + 8;
                c.roundedRect(cx + cardW - badgeW - 4, cy + 4, badgeW, 8, 4, .7F,
                        alpha(mix(LegacyPalette.ACTIVE, LegacyPalette.ENABLED, .28F), a));
                c.bold(badge, 3.9F, cx + cardW - badgeW, cy + 5.8F, alpha(LegacyPalette.TEXT, a));
            } else if (selected) {
                c.circle(cx + cardW - 10, cy + 4, 6, alpha(LegacyPalette.ACTIVE, a));
            }
            cosmeticHits.put("card:" + name, new float[]{cx, cy, cardW, cardH});
        }
        // Queue invisible model snapshots as well. The PIP renderer warms one
        // new entry per frame, so by the time the user reaches lower rows the
        // scroll only moves cached textures instead of parsing models and
        // allocating render targets under the mouse wheel.
        for (String name : names) {
            if (cosmeticWarmupRequested.add(name)) {
                if (CosmeticsState.isCape(name)) {
                    CosmeticsRenderer.requestCapeWarmup(name);
                } else {
                    CosmeticsRenderer.requestModelWarmup(name);
                }
            }
            if (!CosmeticsState.isCape(name)
                    && !CosmeticThumbnailRenderer.hasCachedThumbnail(name)) {
                c.cosmeticModel(name, gridX + 4, cardsTop + 3,
                        cardW - 8, cardH - 21, 0.0F);
            }
        }
        c.unclip();
        // All preview cards share the wings height. Their bottom remains on
        // the lower scissor, so cape/hat/pet cards grow upward rather than
        // being moved as a compact block.
        float previewHeight = Math.min(contentHeight, 228.0F);
        // Every compact preview is anchored by its bottom edge to the lower
        // catalog scissor, regardless of cosmetic type.
        float previewY = top + contentHeight - previewHeight;
        drawCosmeticPreview(c, state, previewX, previewY, previewW, previewHeight, a);
    }

    private void drawCosmeticThumbnail(PhazeCanvas c, String name, float x, float y,
                                       float w, float h, float a) {
        if (CosmeticsState.isCape(name)) {
            Identifier texture = CosmeticsRenderer.capePreviewTextureIfReady(name);
            if (texture == null) return;
            float drawH = h * .88F;
            float drawW = drawH * (10.0F / 16.0F);
            c.texture(texture, x + (w - drawW) / 2, y + (h - drawH) / 2, drawW, drawH,
                    256, 128, 4, 4, 40, 64, a);
        } else {
            c.cosmeticModel(name, x, y, w, h, a);
        }
    }

    private void drawCosmeticPreview(PhazeCanvas c, CosmeticsState state, float x, float y,
                                     float w, float h, float a) {
        c.roundedRect(x, y, w, h, 5, .8F, alpha(mix(LegacyPalette.PANEL, LegacyPalette.CARD, .42F), a));
        c.roundedOutline(x, y, w, h, 5, .8F, alpha(LegacyPalette.BORDER, a));
        c.bold(Lang.t("cosmetics.preview"), 5.8F, x + 9, y + 8, alpha(LegacyPalette.MUTED, a));

        if (minecraft.player == null || !state.isAvailable(cosmeticPreviewSelection)) {
            String unavailable = minecraft.player == null ? Lang.t("cosmetics.enter_world")
                    : Lang.t("cosmetics.model_missing");
            c.text(unavailable, 4.8F, x + (w - c.width(unavailable, 4.8F)) / 2,
                    y + 65, alpha(LegacyPalette.MUTED, a));
        } else {
            AvatarRenderState renderState = (AvatarRenderState)minecraft.getEntityRenderDispatcher()
                    .extractEntity(minecraft.player,
                            minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false));
            PreviewMarker marker = (PreviewMarker)(Object)renderState;
            marker.phaze$previewSelection(cosmeticPreviewSelection);
            marker.phaze$previewYaw(cosmeticPreviewYaw);
            marker.phaze$previewAlpha(a);
            Quaternionf body = new Quaternionf()
                    .rotateZ((float)Math.PI)
                    .rotateY((float)Math.toRadians(cosmeticPreviewYaw));
            // GuiEntityRenderer centers the model around its entity origin,
            // while 1.21.4's InventoryScreen preview used a feet/bottom
            // baseline. Move the deferred 26.2 preview down by the missing
            // baseline so the head remains inside its PIP texture.
            // Capes reveal the legs more clearly than broad wings. Keep their
            // avatar slightly higher so the feet never meet the PIP crop.
            float previewY = CosmeticsState.isCape(cosmeticPreviewSelection) ? 1.05F : 1.15F;
            c.entity(renderState, 43.0F, new Vector3f(0.0F, previewY, 0.0F), body, new Quaternionf(),
                    x + 5, y + 20, w - 10, 101);
        }
        cosmeticHits.put("preview.rotate", new float[]{x + 5, y + 20, w - 10, 112});
        String rotate = draggingCosmeticPreview ? Lang.t("cosmetics.rotate") : Lang.t("cosmetics.drag_to_rotate");
        c.text(rotate, 4.7F, x + (w - c.width(rotate, 4.7F)) / 2, y + 124,
                alpha(LegacyPalette.MUTED, a));

        String name = CosmeticsState.displayNameFor(cosmeticPreviewSelection).toUpperCase(Locale.ROOT);
        c.bold(clip(name, 24), 7.4F, x + 9, y + 138, alpha(LegacyPalette.TEXT, a));
        String[] description = wrapCosmeticDescription(c,
                CosmeticsState.longDescriptionFor(cosmeticPreviewSelection), w - 18);
        c.text(description[0], 4.2F, x + 9, y + 148.5F,
                alpha(LegacyPalette.MUTED, a));
        c.text(description[1], 4.2F, x + 9, y + 154.5F,
                alpha(LegacyPalette.MUTED, a));
        if (CosmeticsState.isWing(cosmeticPreviewSelection)) {
            float rowY = y + 163;
            c.text(Lang.t("cosmetics.hide_elytra"), 5.1F, x + 9, rowY + 4,
                    alpha(LegacyPalette.MUTED, a));
            drawToggle(c, x + w - 27, rowY + 1.5F, state.isHideElytra(), a, "cosmetic.hideElytra");
            cosmeticHits.put("cosmetic.hideElytra", new float[]{x + w - 29, rowY, 24, 14});
            drawCosmeticSlider(c, x + 9, y + 185, w - 18,
                    state.getWingMotion() / 16.0F,
                    String.format(Locale.ROOT, "%.1f°", state.getWingMotion()), a);
            c.text(Lang.t("cosmetics.wing_motion"), 4.8F, x + 9, y + 176,
                    alpha(LegacyPalette.MUTED, a));
            cosmeticHits.put("cosmetic.motion", new float[]{x + 6, y + 180, w - 12, 14});
        } else if (CosmeticsState.isPet(cosmeticPreviewSelection)) {
            c.text(Lang.t("cosmetics.pet_follow"), 4.8F, x + 9, y + 163,
                    alpha(LegacyPalette.MUTED, a));
            drawCosmeticSlider(c, x + 9, y + 172, w - 18, state.getPetFollowIntensity(),
                    Math.round(state.getPetFollowIntensity() * 100) + "%", a);
            cosmeticHits.put("cosmetic.petFollow", new float[]{x + 6, y + 167, w - 12, 14});
        }

        boolean equipped = state.isEquipped(cosmeticPreviewSelection);
        float buttonY = y + h - 29;
        c.roundedRect(x + 9, buttonY, w - 18, 20, 3, .8F,
                alpha(equipped ? mix(LegacyPalette.CHIP, LegacyPalette.ACTIVE, .18F)
                        : mix(LegacyPalette.ACTIVE, LegacyPalette.ENABLED, .28F), a));
        c.roundedOutline(x + 9, buttonY, w - 18, 20, 3,
                alpha(mix(LegacyPalette.BORDER_HOVER, LegacyPalette.ACTIVE, .5F), a));
        String action = Lang.t(equipped ? "cosmetics.remove" : "cosmetics.equip");
        c.bold(action, 6.2F, x + (w - c.boldWidth(action, 6.2F)) / 2, buttonY + 6.3F,
                alpha(LegacyPalette.TEXT, a));
        cosmeticHits.put("cosmetic.equip", new float[]{x + 9, buttonY, w - 18, 20});
    }

    private void drawCosmeticSlider(PhazeCanvas c, float x, float y, float w, float progress,
                                    String value, float a) {
        float clamped = clamp(progress);
        c.roundedRect(x, y - 1, w, 2, 1, .5F, alpha(LegacyPalette.CHIP, a));
        c.roundedRect(x, y - 1, w * clamped, 2, 1, .5F, alpha(LegacyPalette.ACTIVE, a));
        c.circle(x + w * clamped - 4, y - 4, 8, alpha(LegacyPalette.ACTIVE, a));
        c.text(value, 4.5F, x + w - c.width(value, 4.5F), y + 6, alpha(LegacyPalette.MUTED, a));
    }

    private static String[] wrapCosmeticDescription(PhazeCanvas c, String text, float maxWidth) {
        if (text == null || text.isBlank()) return new String[]{"", ""};
        String[] words = text.trim().split("\\s+");
        StringBuilder first = new StringBuilder();
        int index = 0;
        while (index < words.length) {
            String candidate = first.isEmpty() ? words[index] : first + " " + words[index];
            if (!first.isEmpty() && c.width(candidate, 4.2F) > maxWidth) break;
            first.setLength(0);
            first.append(candidate);
            index++;
        }
        StringBuilder second = new StringBuilder();
        while (index < words.length) {
            String candidate = second.isEmpty() ? words[index] : second + " " + words[index];
            if (!second.isEmpty() && c.width(candidate + "…", 4.2F) > maxWidth) {
                second.append('…');
                break;
            }
            second.setLength(0);
            second.append(candidate);
            index++;
        }
        return new String[]{first.toString(), second.toString()};
    }

    private static String cosmeticCategoryLabel(String category) {
        return Lang.t(switch (category) {
            case "WINGS" -> "cosmetics.category.wings";
            case "CAPES" -> "cosmetics.category.capes";
            case "HATS" -> "cosmetics.category.hats";
            case "PETS" -> "cosmetics.category.pets";
            default -> "cosmetics.category.all";
        });
    }

    private boolean handleCosmeticsClick(int mx, int my) {
        CosmeticsState state = CosmeticsState.getInstance();
        for (Map.Entry<String, float[]> entry : cosmeticHits.entrySet()) {
            float[] r = entry.getValue();
            if (!inside(mx, my, r[0], r[1], r[2], r[3])) continue;
            String key = entry.getKey();
            if (key.startsWith("cat:")) {
                cosmeticCategory = key.substring(4);
                cosmeticScroll = cosmeticScrollTarget = 0;
                motion.set("cosmetic.scroll", 0);
                playClick();
                return true;
            }
            if (key.startsWith("card:")) {
                String name = key.substring(5);
                if (!state.isAvailable(name)) return true;
                cosmeticPreviewSelection = name;
                playClick();
                return true;
            }
            if (key.equals("preview.rotate")) {
                draggingCosmeticPreview = true;
                return true;
            }
            if (key.equals("cosmetic.hideElytra")) {
                state.setHideElytra(!state.isHideElytra());
                playClick();
                return true;
            }
            if (key.equals("cosmetic.motion")) {
                draggingCosmeticMotion = true;
                updateCosmeticSlider(mx, r, true);
                return true;
            }
            if (key.equals("cosmetic.petFollow")) {
                draggingCosmeticPetFollow = true;
                updateCosmeticSlider(mx, r, false);
                return true;
            }
            if (key.equals("cosmetic.equip")) {
                boolean equipped = state.isEquipped(cosmeticPreviewSelection);
                if (!equipped) state.setSelected(cosmeticPreviewSelection);
                state.setEquipped(cosmeticPreviewSelection, !equipped);
                CosmeticsSyncService.getInstance().publishLocalState();
                playClick();
                return true;
            }
        }
        return false;
    }

    private void updateCosmeticSlider(float mouseX, float[] hit, boolean wing) {
        float progress = clamp((mouseX - (hit[0] + 3)) / Math.max(1.0F, hit[2] - 6));
        CosmeticsState state = CosmeticsState.getInstance();
        if (wing) state.setWingMotion(Math.round(progress * 32.0F) / 2.0F);
        else state.setPetFollowIntensity(Math.round(progress * 20.0F) / 20.0F);
    }

    /** Row geometry from the 1.21.4 configs view. */
    private static final float CONFIG_ROW_H = 40.0F;
    private static final float CONFIG_ROW_GAP = 6.0F;

    private final Map<String, float[]> configHits = new HashMap<>();
    private float configViewScroll;
    private float configViewMaxScroll;

    private void drawConfigManager(PhazeCanvas c, float a) {
        configHits.clear();
        int x = panelX + SIDEBAR_WIDTH + 12;
        int w = panelWidth - SIDEBAR_WIDTH - 24;
        int y = panelY + 43;
        c.bold("CONFIGS", 8, x, y, alpha(LegacyPalette.TEXT, a));
        if (!configCloudStatus.isEmpty()) {
            c.text(configCloudStatus, 5.2F, x + 42, y + 1,
                    alpha(LegacyPalette.MUTED, a));
        }
        smallButton(c, x + w - 110, y - 2, 34, 15, "NEW", false, a, "configs.new");
        smallButton(c, x + w - 72, y - 2, 34, 15, "IMPORT", false, a, "configs.import");
        smallButton(c, x + w - 34, y - 2, 34, 15, "SHARE", true, a, "configs.share");
        configHits.put("configs.new", new float[]{x + w - 110, y - 2, 34, 15});
        configHits.put("configs.import", new float[]{x + w - 72, y - 2, 34, 15});
        configHits.put("configs.share", new float[]{x + w - 34, y - 2, 34, 15});

        int viewportTop = panelY + 62;
        int viewportBottom = panelY + panelHeight - 10;
        String activeName = ConfigProfileService.active();
        c.clip(x, viewportTop, w, viewportBottom - viewportTop);
        float rowY = viewportTop - configViewScroll;
        for (String name : configs) {
            if (rowY + CONFIG_ROW_H >= viewportTop && rowY <= viewportBottom) {
                boolean active = name.equalsIgnoreCase(activeName);
                boolean hover = inside(lastMouseX, lastMouseY, x, rowY, w, CONFIG_ROW_H);
                float hp = motion.to("configs.row." + name, hover ? 1 : 0, 16);
                c.roundedRect(x, rowY, w, CONFIG_ROW_H, 5, .8F,
                        alpha(mix(LegacyPalette.ROW, LegacyPalette.ROW_HOVER, hp * .45F), a));
                c.roundedOutline(x, rowY, w, CONFIG_ROW_H, 5, active ? 1.15F : .55F,
                        alpha(active ? LegacyPalette.ACTIVE : LegacyPalette.BORDER, a));
                c.icon("minecraft:textures/file.png", x + 9, rowY + 10, 20, 20, alpha(LegacyPalette.MUTED, a));
                c.bold(name, 7, x + 37, rowY + 9, alpha(LegacyPalette.TEXT, a));
                c.text(active ? "ACTIVE  -  local" : "local", 5.6F, x + 37, rowY + 23,
                        alpha(active ? LegacyPalette.ENABLED : LegacyPalette.MUTED, a));
                configIcon(c, "minecraft:textures/share.png", x + w - 59, rowY + 14, a, "share:" + name);
                configIcon(c, "minecraft:textures/edit.png", x + w - 37, rowY + 14, a, "load:" + name);
                configIcon(c, "minecraft:textures/trash.png", x + w - 15, rowY + 14, a, "delete:" + name);
                configHits.put("row:" + name, new float[]{x, rowY, w, CONFIG_ROW_H});
            }
            rowY += CONFIG_ROW_H + CONFIG_ROW_GAP;
        }
        c.unclip();
        float content = configs.length * (CONFIG_ROW_H + CONFIG_ROW_GAP) - CONFIG_ROW_GAP;
        configViewMaxScroll = Math.max(0.0F, content - (viewportBottom - viewportTop));
        configViewScroll = Math.min(configViewScroll, configViewMaxScroll);
    }

    private void configIcon(PhazeCanvas c, String icon, float x, float y, float a, String id) {
        boolean hover = inside(lastMouseX, lastMouseY, x - 3, y - 3, 17, 17);
        c.icon(icon, x, y, 11, 11, alpha(hover ? LegacyPalette.TEXT : LegacyPalette.MUTED, a));
        configHits.put(id, new float[]{x - 3, y - 3, 17, 17});
    }

    private boolean handleConfigsClick(int mx, int my) {
        for (Map.Entry<String, float[]> entry : configHits.entrySet()) {
            float[] r = entry.getValue();
            if (!inside(mx, my, r[0], r[1], r[2], r[3])) continue;
            String key = entry.getKey();
            // Icons are checked before the row they sit on, because the row
            // rectangle covers them and would otherwise swallow the click.
            if (key.startsWith("delete:")) {
                String name = key.substring(7);
                if (!name.equalsIgnoreCase(ConfigProfileService.active())) {
                    ConfigProfileService.delete(name);
                    refreshConfigs();
                }
                playClick();
                return true;
            }
            if (key.startsWith("share:")) {
                String name = key.substring(6);
                uploadCloudConfig(ConfigProfileService.exportShare(name), name);
                playClick();
                return true;
            }
            if (key.startsWith("load:") || key.startsWith("row:")) {
                String name = key.substring(key.indexOf(':') + 1);
                if (!name.equalsIgnoreCase(ConfigProfileService.active())) {
                    ConfigProfileService.saveActive();
                    if (ConfigProfileService.load(name)) refreshConfigs();
                }
                playClick();
                return true;
            }
            if (key.equals("configs.new")) {
                ConfigProfileService.save(nextConfigName());
                refreshConfigs();
                playClick();
                return true;
            }
            if (key.equals("configs.import")) {
                String clipboard = minecraft.keyboardHandler.getClipboard();
                if (clipboard != null && !clipboard.isBlank()) {
                    if (clipboard.trim().startsWith("PHAZE1:")) {
                        String imported = ConfigProfileService.importShare(clipboard, "imported");
                        configCloudStatus = imported == null ? Lang.t("status.import_failed")
                                : Lang.t("status.imported_prefix") + " " + imported;
                        refreshConfigs();
                    } else {
                        importCloudConfig(clipboard);
                    }
                }
                playClick();
                return true;
            }
            if (key.equals("configs.share")) {
                uploadCloudConfig(ConfigProfileService.exportShare(), ConfigProfileService.active());
                playClick();
                return true;
            }
        }
        return false;
    }

    private void uploadCloudConfig(String share, String name) {
        if (share == null) {
            configCloudStatus = Lang.t("status.copy_failed");
            return;
        }
        configCloudStatus = Lang.t("status.loading");
        String author = minecraft.getUser() == null ? null : minecraft.getUser().getName();
        CloudConfigService.uploadAsync(share, author, null, name).whenComplete((code, error) ->
                minecraft.execute(() -> {
                    if (code == null) {
                        configCloudStatus = CloudConfigService.lastError();
                    } else {
                        minecraft.keyboardHandler.setClipboard(code);
                        configCloudStatus = Lang.t("status.copied_prefix") + " " + code + " "
                                + Lang.t("status.copied_suffix");
                    }
                }));
    }

    private void importCloudConfig(String code) {
        configCloudStatus = Lang.t("status.loading");
        CloudConfigService.downloadAndImportAsync(code).whenComplete((imported, error) ->
                minecraft.execute(() -> {
                    if (imported == null) {
                        configCloudStatus = CloudConfigService.lastError();
                    } else {
                        configCloudStatus = Lang.t("status.imported_prefix") + " " + imported;
                        refreshConfigs();
                    }
                }));
    }

    private String nextConfigName() {
        Set<String> existing = new HashSet<>(Arrays.asList(configs));
        int suffix = 1;
        String name;
        do name = "new-config" + suffix++; while (existing.contains(name));
        return name;
    }

    private void drawDetail(PhazeCanvas c, float alpha, float slide) {
        int baseX = panelX + SIDEBAR_WIDTH + Math.round((1 - easeOut(slide)) * 72);
        int baseY = panelY + HEADER_HEIGHT + 1;
        int w = panelWidth - SIDEBAR_WIDTH - 1;
        int h = panelHeight - HEADER_HEIGHT - 2;
        c.roundedRect(baseX, baseY, w, h, 0, .7F,
                alpha(opaque(LegacyPalette.CONTENT), alpha * STRUCTURE_OPACITY));

        int x = baseX + 14;
        int y = baseY + 5;
        c.bold("<", 8.0F, x + 2.0F, y + 2.0F, alpha(LegacyPalette.TEXT, alpha));
        String name = MODULES[detailModule].name();
        c.bold(name.toUpperCase(Locale.ROOT), 8.4F, x + 20, y, alpha(LegacyPalette.TEXT, alpha));
        c.text(MODULES[detailModule].description(), 4.7F, x + 20, y + 9,
                alpha(LegacyPalette.MUTED, alpha));
        String bindLabel = moduleBindListening == detailModule ? "PRESS KEY..."
                : "Bind: " + (PhazeRuntime.moduleKey(MODULES[detailModule].id()) == 0 ? "N/A"
                : BindKeyUtil.name(PhazeRuntime.moduleKey(MODULES[detailModule].id())));
        c.text(bindLabel, 5.7F, baseX + w - 80, y + 23, alpha(LegacyPalette.TEXT, alpha));

        settingHits.clear();
        catalogHitSettings.clear();
        int rowX = baseX + 14;
        int rowW = w - 28;
        int viewportTop = baseY + 43;
        int viewportBottom = baseY + h - 5;
        detailScroll = smoothScroll("detail.scroll", detailScrollTarget);
        int rowY = viewportTop - Math.round(detailScroll);

        c.clip(baseX + 1, viewportTop, w - 3, viewportBottom - viewportTop);
        List<SettingInfo> settings = MODULES[detailModule].settings();
        if (settings.isEmpty()) {
            rowY = legacySection(c, rowX, rowY, rowW, "NO SETTINGS", alpha, viewportTop, viewportBottom);
        } else {
            String section = "";
            for (SettingInfo setting : settings) {
                if (!isCatalogSettingVisible(setting)) continue;
                var detail = LegacyModuleCatalog.detail(setting.moduleId(), setting.qualifiedName());
                if (detail != null && detail.has("section")) {
                    String nextSection = detail.get("section").getAsString();
                    if (!nextSection.isEmpty() && !nextSection.equals(section)) {
                        section = nextSection;
                        rowY = legacySection(c, rowX, rowY, rowW, section, alpha, viewportTop, viewportBottom);
                    }
                }
                catalogHitSettings.put(setting.id(), setting);
                rowY = drawCatalogSetting(c, setting, rowX, rowY, rowW, alpha, viewportTop, viewportBottom);
                // ItemPickerSetting is authored as one compact row in
                // 1.21.4. Its serialized children are internal picker state,
                // not a collapsible list of technical text fields.
                if (setting.kind() == LegacyModuleCatalog.Kind.ITEM) {
                    for (SettingInfo child : setting.children()) catalogHitSettings.put(child.id(), child);
                }
                boolean expandable = setting.kind() == LegacyModuleCatalog.Kind.GROUP;
                if (!expandable || !Boolean.TRUE.equals(catalogValue(setting))) continue;
                for (SettingInfo child : setting.children()) {
                    catalogHitSettings.put(child.id(), child);
                    rowY = drawCatalogSetting(c, child, rowX + 12, rowY, rowW - 12, alpha, viewportTop, viewportBottom);
                }
            }
        }
        detailMaxScroll = Math.max(0.0F, rowY + Math.round(detailScroll) - viewportBottom + 5.0F);
        detailScrollTarget = Math.min(detailScrollTarget, detailMaxScroll);
        c.unclip();

    }

    private int legacySection(PhazeCanvas c, int x, int y, int w, String title, float a, int top, int bottom) {
        if (y >= top && y + 14 <= bottom) {
            title = Lang.translate(title);
            float tw = c.boldWidth(title, 5.5F);
            c.bold(title, 5.5F, x + (w - tw) / 2, y + 2, alpha(LegacyPalette.MUTED, a));
        }
        return y + 18;
    }

    private int drawCatalogSetting(PhazeCanvas c, SettingInfo setting, int x, int y, int w,
                                   float a, int top, int bottom) {
        Object value = catalogValue(setting);
        return switch (setting.kind()) {
            case BOOLEAN -> legacyBoolean(c, x, y, w, setting.name(), (Boolean) value, setting.id(), a, top, bottom);
            case VALUE -> {
                float progress = catalogSliderProgress.computeIfAbsent(setting.id(), ignored ->
                        catalogProgress(setting, ((Number)value).doubleValue()));
                yield legacyValue(c, x, y, w, setting.name(), formatNumber(((Number) value).doubleValue()), progress,
                        setting.id(), a, top, bottom);
            }
            case SELECT -> legacySelect(c, x, y, w, setting.name(), clip(String.valueOf(value), 24), setting.id(), a, top, bottom);
            case COLOR -> legacyCatalogColor(c, x, y, w, setting, ((Number) value).intValue(), a, top, bottom);
            case MULTI -> legacyCatalogMulti(c, x, y, w, setting, String.valueOf(value), a, top, bottom);
            case TEXT -> legacyCatalogText(c, x, y, w, setting, String.valueOf(value), a, top, bottom);
            case BIND -> legacyCatalogBind(c, x, y, w, setting, String.valueOf(value), a, top, bottom);
            case GROUP -> legacyBoolean(c, x, y, w, setting.name(), (Boolean) value, setting.id(), a, top, bottom);
            case ITEM -> legacyCatalogItem(c, x, y, w, setting, (Boolean) value, a, top, bottom);
            case BUTTON -> legacyCatalogButton(c, x, y, w, setting, a, top, bottom);
        };
    }

    private int legacyCatalogButton(PhazeCanvas c, int x, int y, int w, SettingInfo setting,
                                    float a, int top, int bottom) {
        if (visibleRow(y, 22, top, bottom)) {
            boolean hover = inside(lastMouseX, lastMouseY, x, y, w, 22);
            float hp = motion.to("setting.button.hover." + setting.id(), hover ? 1.0F : 0.0F, 18.0F);
            c.roundedRect(x, y, w, 22, 3, .7F,
                    alpha(mix(LegacyPalette.ROW, LegacyPalette.ROW_HOVER, hp), a));
            c.roundedOutline(x, y, w, 22, 3, alpha(LegacyPalette.BORDER, a));
            String label = Lang.translate(setting.name()).toUpperCase(Locale.ROOT);
            c.bold(label, 5.7F, x + (w - c.boldWidth(label, 5.7F)) * .5F, y + 8,
                    alpha(LegacyPalette.TEXT, a));
            settingHits.add(new Hit(setting.id(), x, y, w, 22));
        }
        return y + 31;
    }

    private boolean hasInactiveCustomItem() {
        if (detailModule < 0 || detailModule >= MODULES.length) return false;
        for (SettingInfo setting : MODULES[detailModule].settings()) {
            if (setting.moduleId().equals("item_highlighter") && setting.kind() == Kind.ITEM
                    && setting.name().startsWith("Custom Item ")
                    && !Boolean.TRUE.equals(catalogChildValue(setting, "active", false))) return true;
        }
        return false;
    }

    private void activateNextCustomItem() {
        if (detailModule < 0 || detailModule >= MODULES.length) return;
        for (SettingInfo setting : MODULES[detailModule].settings()) {
            if (!setting.moduleId().equals("item_highlighter") || setting.kind() != Kind.ITEM
                    || !setting.name().startsWith("Custom Item ")
                    || Boolean.TRUE.equals(catalogChildValue(setting, "active", false))) continue;
            setItemChild(setting, "active", true);
            return;
        }
    }

    /**
     * One Item Picker row: the item's own icon, its name, the highlight colour
     * it will be drawn with, and the enable toggle.
     */
    private int legacyCatalogItem(PhazeCanvas c, int x, int y, int w, SettingInfo setting, boolean value,
                                  float a, int top, int bottom) {
        if (visibleRow(y, 24, top, bottom)) {
            legacyRow(c, x, y, w, 24, setting.name(), setting.id(), a);
            ItemStack stack = catalogItemStack(setting);
            if (!stack.isEmpty()) c.item(stack, x + w - 66, y + 4);
            int highlight = catalogChildColor(setting, "highlightColor", 0xFFFFCC00);
            c.roundedRect(x + w - 44, y + 6, 12, 12, 3, .7F, rawAlpha(opaque(highlight), a));
            drawToggle(c, x + w - 29, y + 7, value, a, setting.id());
        }
        return y + 33;
    }

    /** Resolves the stack an Item Picker row points at, empty when the id is unknown. */
    private ItemStack catalogItemStack(SettingInfo setting) {
        String id = String.valueOf(catalogChildValue(setting, "itemId", ""));
        if (id.isBlank()) return ItemStack.EMPTY;
        Identifier parsed = Identifier.tryParse(id);
        if (parsed == null) return ItemStack.EMPTY;
        // Item components are bound only after game data loads; the menu can render on the title screen before that.
        return BuiltInRegistries.ITEM.getOptional(parsed)
                .filter(item -> item.builtInRegistryHolder().areComponentsBound())
                .map(ItemStack::new)
                .orElse(ItemStack.EMPTY);
    }

    private Object catalogChildValue(SettingInfo parent, String childName, Object fallback) {
        for (SettingInfo child : parent.children()) {
            if (!child.name().equals(childName)) continue;
            return catalogSettingValues.getOrDefault(child.id(), child.defaultValue());
        }
        return fallback;
    }

    private int catalogChildColor(SettingInfo parent, String childName, int fallback) {
        Object value = catalogChildValue(parent, childName, fallback);
        return value instanceof Number number ? number.intValue() : fallback;
    }

    private int legacyCatalogColor(PhazeCanvas c, int x, int y, int w, SettingInfo setting, int color,
                                   float a, int top, int bottom) {
        if (visibleRow(y, 22, top, bottom)) {
            legacyRow(c, x, y, w, 22, setting.name(), setting.id(), a);
            c.roundedRect(x + w - 22, y + 5, 12, 12, 3, .7F, rawAlpha(opaque(color), a));
        }
        return y + 31;
    }

    private int legacyCatalogMulti(PhazeCanvas c, int x, int y, int w, SettingInfo setting, String value,
                                   float a, int top, int bottom) {
        List<String> options = setting.options();
        int rows = Math.max(1, (options.size() + 2) / 3);
        int height = 17 + rows * 14 + 3;
        if (visibleRow(y, height, top, bottom)) {
            legacyRow(c, x, y, w, height, setting.name(), setting.id(), a);
            java.util.Set<String> selectedValues = new java.util.HashSet<>();
            for (String raw : value.split(",")) selectedValues.add(raw.trim().toLowerCase(Locale.ROOT));
            float left = x + Math.max(118, w - 190);
            float available = x + w - 8 - left;
            float chipWidth = (available - 6.0F) / 3.0F;
            for (int i = 0; i < options.size(); i++) {
                String option = options.get(i);
                boolean enabled = selectedValues.contains(option.toLowerCase(Locale.ROOT));
                float selected = animationsEnabled
                        ? motion.to("catalog.multi." + setting.id() + "." + i, enabled ? 1.0F : 0.0F, 13.0F)
                        : (enabled ? 1.0F : 0.0F);
                float cx = left + (i % 3) * (chipWidth + 3.0F);
                float cy = y + 17 + (i / 3) * 14.0F;
                c.roundedRect(cx, cy, chipWidth, 11, 3, .8F,
                        alpha(mix(LegacyPalette.CHIP, LegacyPalette.ACTIVE, selected), a));
                String label = clip(option.toUpperCase(Locale.ROOT), 10);
                c.bold(label, 4.7F, cx + (chipWidth - c.boldWidth(label, 4.7F)) * .5F, cy + 3.0F,
                        alpha(mix(LegacyPalette.MUTED, LegacyPalette.TEXT, selected), a));
            }
        }
        return y + height + 9;
    }

    private int legacyCatalogText(PhazeCanvas c, int x, int y, int w, SettingInfo setting, String value,
                                  float a, int top, int bottom) {
        if (visibleRow(y, 26, top, bottom)) {
            legacyRow(c, x, y, w, 26, setting.name(), setting.id(), a);
            int bx = x + w - 142;
            boolean focused = setting.id().equals(catalogInputId) && textFocused;
            c.roundedRect(bx, y + 5, 132, 16, 2, .7F, alpha(LegacyPalette.BLACK, a * .45F));
            c.roundedOutline(bx, y + 5, 132, 16, 2,
                    alpha(focused ? LegacyPalette.ACTIVE : LegacyPalette.BORDER, a));
            float fontSize = 5.5F;
            TextLayout layout = catalogTextLayout(c, setting.id(), value, fontSize);
            if (focused) {
                catalogCaret = Math.max(0, Math.min(value.length(), catalogCaret));
                catalogAnchor = Math.max(0, Math.min(value.length(), catalogAnchor));
                float caretX = c.width(value.substring(0, catalogCaret), fontSize);
                float viewWidth = 120.0F;
                if (caretX - catalogTextOffset > viewWidth) catalogTextOffset = caretX - viewWidth;
                if (caretX - catalogTextOffset < 0) catalogTextOffset = caretX;
                float total = c.width(value, fontSize);
                catalogTextOffset = Math.max(0.0F, Math.min(Math.max(0.0F, total - viewWidth), catalogTextOffset));
            }
            c.clip(bx + 5, y + 6, 122, 14);
            if (focused && catalogCaret != catalogAnchor) {
                int from = Math.min(catalogCaret, catalogAnchor);
                int to = Math.max(catalogCaret, catalogAnchor);
                float sx = bx + 6 + c.width(value.substring(0, from), fontSize) - catalogTextOffset;
                float ex = bx + 6 + c.width(value.substring(0, to), fontSize) - catalogTextOffset;
                c.roundedRect(sx, y + 8, Math.max(.7F, ex - sx), 9, 1, .5F,
                        alpha(LegacyPalette.ACTIVE, a * .55F));
            }
            c.text(value, fontSize, bx + 6 - (focused ? catalogTextOffset : 0.0F), y + 10,
                    alpha(LegacyPalette.TEXT, a));
            if (focused && (System.nanoTime() / 500_000_000L & 1L) == 0L) {
                float cx = bx + 6 + c.width(value.substring(0, catalogCaret), fontSize) - catalogTextOffset;
                c.roundedRect(cx, y + 8, .7F, 9, .3F, .5F, alpha(LegacyPalette.TEXT, a));
            }
            c.unclip();
        }
        return y + 35;
    }

    private int legacyCatalogBind(PhazeCanvas c, int x, int y, int w, SettingInfo setting, String value,
                                  float a, int top, int bottom) {
        if (visibleRow(y, 22, top, bottom)) {
            legacyRow(c, x, y, w, 22, setting.name(), setting.id(), a);
            int bindCode;
            try { bindCode = (int)Math.round(Double.parseDouble(value)); }
            catch (NumberFormatException ignored) { bindCode = -1; }
            String bind = setting.id().equals(catalogInputId) && bindListening ? "PRESS KEY..."
                    : BindKeyUtil.name(bindCode);
            c.bold(bind, 5.8F, x + w - c.boldWidth(bind, 5.8F) - 11, y + 7.8F, alpha(LegacyPalette.TEXT, a));
        }
        return y + 31;
    }

    private TextLayout catalogTextLayout(PhazeCanvas c, String id, String value, float size) {
        TextLayout cached = catalogTextLayouts.get(id);
        if (cached != null && cached.value().equals(value)) return cached;
        float[] positions = new float[value.length() + 1];
        for (int i = 0; i < value.length(); i++) {
            positions[i + 1] = positions[i] + c.width(value.substring(i, i + 1), size);
        }
        TextLayout layout = new TextLayout(value, positions);
        catalogTextLayouts.put(id, layout);
        return layout;
    }

    private Object catalogValue(SettingInfo setting) {
        return catalogSettingValues.getOrDefault(setting.id(), setting.defaultValue());
    }

    /**
     * Mirrors the declarative visibility predicates from the 1.21.4 settings.
     * The 26.2 screen keeps only presentation state; no legacy module or world
     * renderer is instantiated to evaluate these predicates.
     */
    private boolean isCatalogSettingVisible(SettingInfo setting) {
        String module = setting.moduleId();
        String name = setting.name();

        if (module.equals("auto_respawn") && setting.qualifiedName().equals("Command Text")) {
            return catalogBooleanQualified(module, "Command Toggle");
        }

        // RectHudModule supplies these predicates to every HUD inheritor.
        if (catalogSettingByName(module, "Background") != null) {
            boolean background = catalogBoolean(module, "Background");
            String preset = catalogText(module, "Background Preset");
            if (name.equals("Show Brackets")) return !background;
            if (name.equals("Background Preset") || name.equals("Background Blur Radius")
                    || name.equals("Color Settings") || name.equals("Corner Rounding")) return background;
            if (name.equals("Background Opacity")) return background && !preset.equalsIgnoreCase("Vanilla");
            if (name.equals("Color Brightness")) {
                return background && !preset.equalsIgnoreCase("Vanilla")
                        && !preset.equalsIgnoreCase("Custom Color") && !preset.equalsIgnoreCase("Gradient");
            }
            if (name.equals("Custom Background Color")) {
                return background && preset.equalsIgnoreCase("Custom Color");
            }
            if (name.equals("Gradient Start Color") || name.equals("Gradient End Color")
                    || name.equals("Gradient Speed") || name.equals("Gradient Direction")) {
                return background && preset.equalsIgnoreCase("Gradient");
            }
        }

        String key = module + "|" + name;
        if ((module.equals("inventory_hud") || module.equals("player_model_hud"))
                && (name.equals("Text Shadow") || name.equals("Background") || name.equals("Show Brackets")
                || name.equals("Background Preset") || name.equals("Color Brightness")
                || name.equals("Background Opacity") || name.equals("Background Blur Radius")
                || name.equals("Custom Background Color") || name.equals("Gradient Start Color")
                || name.equals("Gradient End Color") || name.equals("Gradient Speed")
                || name.equals("Gradient Direction") || name.equals("Corner Rounding"))) return false;
        if (module.equals("item_highlighter")) {
            if (name.equals("Add Item")) return hasInactiveCustomItem();
            if (name.startsWith("Custom Item ")) {
                return Boolean.TRUE.equals(catalogChildValue(setting, "active", false));
            }
            boolean funTimeItem = name.equals("Disorientation") || name.equals("Revealing Dust")
                    || name.equals("Trapka") || name.equals("Plate") || name.equals("Freeze Snowball");
            boolean holyWorldItem = name.equals("Trapka 2") || name.equals("Stun")
                    || name.equals("Jack O'Lantern") || name.equals("Explosive Trapka");
            Minecraft minecraft = Minecraft.getInstance();
            boolean singleplayer = minecraft != null && minecraft.isLocalServer();
            if (funTimeItem) return singleplayer || ServerPolicy.isServerSegment("funtime");
            if (holyWorldItem) return singleplayer || ServerPolicy.isServerSegment("holyworld");
        }
        if ((module.equals("coordinates_hud") || module.equals("sprint_hud"))
                && name.equals("Show Brackets")) return false;
        if (module.equals("nametag_hud") && name.equals("Text Shadow")) return false;
        if (module.equals("fast_swap")) {
            boolean fillCubeOnly = name.equals("FillCube") || name.equals("Ball Lightning Key") || name.equals("Slime Lump Key")
                    || name.equals("Turtle Grip Key") || name.equals("Spider Fate Key")
                    || name.equals("Stun Key") || name.equals("Magnetic Sphere Key")
                    || name.equals("Explosive Trapka Key") || name.equals("Explosive Thing Key")
                    || name.equals("Star Stun Key") || name.equals("Snow Lump Key");
            boolean funTimeOnly = name.equals("FunTime") || name.equals("Trapka Key") || name.equals("Disorientation Key")
                    || name.equals("Plate Key") || name.equals("Revealing Dust Key");
            if (fillCubeOnly && ServerPolicy.isServerSegment("funtime")) return false;
            if (funTimeOnly && ServerPolicy.isServerSegment("fillcube")) return false;
        }
        return switch (key) {
            case "changehand|Bind" -> !catalogBoolean(module, "Upon Impact");
            case "aspect_ratio|Aspect Preset" -> catalogBoolean(module, "Use Preset");
            case "aspect_ratio|Aspect Factor" -> !catalogBoolean(module, "Use Preset");

            case "animations|Tab Animation", "animations|Tab Animation Speed" ->
                    catalogBoolean(module, "Tab Slide");
            case "animations|Tab Fade", "animations|Tab Open Interpolation",
                    "animations|Tab Close Interpolation" ->
                    catalogBoolean(module, "Tab Slide") && !catalogText(module, "Tab Animation").equalsIgnoreCase("Slide");
            case "animations|Message Animation Type", "animations|Message Animation Speed" ->
                    catalogBoolean(module, "Message Animation");
            case "animations|Left Slide Interpolation" -> catalogBoolean(module, "Message Animation")
                    && catalogText(module, "Message Animation Type").equalsIgnoreCase("Left");
            case "animations|Hotbar Rollover", "animations|Hotbar Slide Speed" ->
                    catalogBoolean(module, "Hotbar Slide");
            case "animations|F5 Animation Speed", "animations|F5 Interpolation" ->
                    catalogBoolean(module, "Smooth F5");
            case "animations|List Scroll Speed", "animations|List Lines Per Scroll" ->
                    catalogBoolean(module, "List Smooth Scroll");

            case "zoom|Max Zoom" -> catalogBoolean(module, "Enable Limits");
            case "weather_changer|Rain Density" -> catalogText(module, "Weather Type").equalsIgnoreCase("Rain");
            case "weather_changer|Thunder Strength" -> catalogText(module, "Weather Type").equalsIgnoreCase("Thunder");
            case "weather_changer|Snow Density" -> catalogText(module, "Weather Type").equalsIgnoreCase("Snow");
            case "translator|Source Language" -> !catalogMultiContains(module, "Translation Options", "Auto-Detect Source");
            case "translator|Apify Token", "translator|Apify Actor" ->
                    catalogText(module, "Provider").equalsIgnoreCase("Apify");
            case "sky_customizer|Night Color" -> catalogText(module, "Mode").equalsIgnoreCase("Gradient");
            case "sky_customizer|Intensity" -> !catalogText(module, "Mode").equalsIgnoreCase("Replace");
            case "shulker_preview|Show Bind" -> !catalogBoolean(module, "Always Show");

            case "predictions|Fade Distance" -> catalogBoolean(module, "Smooth Fade");
            case "predictions|Marker Style", "predictions|Marker Size", "predictions|Glow" ->
                    catalogBoolean(module, "Show Marker");
            case "predictions|Sphere Opacity", "predictions|Sphere Y Offset" ->
                    catalogBoolean(module, "Show Marker")
                            && !catalogText(module, "Marker Style").equalsIgnoreCase("Circle");
            case "predictions|Circle Thickness" -> catalogBoolean(module, "Show Marker")
                    && catalogText(module, "Marker Style").equalsIgnoreCase("Circle");
            case "predictions|Glow Strength", "predictions|Glow Pulsate" ->
                    catalogBoolean(module, "Show Marker") && catalogBoolean(module, "Glow");
            case "predictions|Pulsate Speed" -> catalogBoolean(module, "Show Marker")
                    && catalogBoolean(module, "Glow") && catalogBoolean(module, "Glow Pulsate");
            case "predictions|Color Preset" -> !catalogBoolean(module, "Theme Color");
            case "predictions|Entity Theme Color" -> catalogBoolean(module, "Entity Hit Color");
            case "predictions|Entity Color Preset" -> catalogBoolean(module, "Entity Hit Color")
                    && !catalogBoolean(module, "Entity Theme Color");

            case "pickaxe_notifier|Swap Slot" -> catalogBoolean(module, "Auto Switch");
            case "no_render|Particle Types" -> !catalogBoolean(module, "Particles");
            case "ft_helper|Glow Strength" -> catalogBoolean(module, "Circle Glow");
            case "ft_helper|Color Preset" -> setting.qualifiedName().startsWith("Circle ")
                    ? !catalogBooleanQualified(module, "Circle Theme Color")
                    : !catalogBooleanQualified(module, "Box Theme Color");
            case "ft_helper|Trapka Name" -> catalogMultiContains(module, "Enabled Abilities", "Trapka");
            case "ft_helper|Dragon Trap Name" -> catalogMultiContains(module, "Enabled Abilities", "Trapka")
                    && catalogMultiContains(module, "Enabled Abilities", "Dragon Trap");
            case "holyworld_helper|Color Preset" -> !catalogBoolean(module, "Theme Color");

            case "hit_range|Thickness" -> catalogText(module, "Render Mode").equalsIgnoreCase("Thick");
            case "hit_range|Max Search Distance" -> catalogBoolean(module, "Nearest Only");
            case "hit_range|Color", "hit_range|Color When In Range" -> !catalogBoolean(module, "Random Colors");
            case "hit_range|In Range Color" -> !catalogBoolean(module, "Random Colors")
                    && catalogBoolean(module, "Color When In Range");
            case "hit_range|Outline Opacity" -> catalogText(module, "Render Mode").equalsIgnoreCase("Filled");
            case "custom_fog|Fog Color" -> catalogText(module, "Color Mode").equalsIgnoreCase("Custom");
            case "chunk_animator|Distance", "chunk_animator|Easing" ->
                    !catalogText(module, "Animation Type").equalsIgnoreCase("Scale");
            case "chunk_animator|Side" -> catalogText(module, "Animation Type").equalsIgnoreCase("Side");
            case "chunk_animator|Fade Style" -> false;
            case "chat_helper|History Limit" -> catalogBoolean(module, "Longer Chat History");
            case "block_overlay|Fill Color" -> catalogText(module, "Style").equalsIgnoreCase("Filled");
            case "hitboxcustomizer|Opacity" -> catalogBoolean(module, "Fill");
            case "armor_notifier|Number of Repetitions", "armor_notifier|Repeat Delay" ->
                    catalogBoolean(module, "Repeat");
            case "time_hud|Show AM/PM" -> !catalogBoolean(module, "24 Hour Format");
            case "time_hud|Color Phase" -> catalogBoolean(module, "Show Day Phase");
            case "tab_hud|Ping Number Shadow", "tab_hud|Dynamic Ping Color" ->
                    catalogBoolean(module, "Display Ping Number");
            case "player_model_hud|Model Size" -> false;
            case "player_model_hud|Rotation Speed" -> catalogText(module, "Mode").equalsIgnoreCase("Auto Rotate");
            default -> true;
        };
    }

    private SettingInfo catalogSettingByName(String moduleId, String name) {
        if (detailModule < 0 || detailModule >= MODULES.length) return null;
        for (SettingInfo candidate : MODULES[detailModule].settings()) {
            if (candidate.moduleId().equals(moduleId) && candidate.name().equalsIgnoreCase(name)) return candidate;
        }
        return null;
    }

    private boolean catalogBoolean(String moduleId, String name) {
        SettingInfo setting = catalogSettingByName(moduleId, name);
        return setting != null && catalogValue(setting) instanceof Boolean value && value;
    }

    private boolean catalogBooleanQualified(String moduleId, String qualifiedName) {
        if (detailModule < 0 || detailModule >= MODULES.length) return false;
        for (SettingInfo setting : MODULES[detailModule].settings()) {
            if (setting.moduleId().equals(moduleId)
                    && setting.qualifiedName().equalsIgnoreCase(qualifiedName)) {
                return catalogValue(setting) instanceof Boolean value && value;
            }
        }
        return false;
    }

    private String catalogText(String moduleId, String name) {
        SettingInfo setting = catalogSettingByName(moduleId, name);
        return setting == null ? "" : String.valueOf(catalogValue(setting));
    }

    private boolean catalogMultiContains(String moduleId, String name, String option) {
        String value = catalogText(moduleId, name);
        for (String selected : value.split(",")) {
            if (selected.trim().equalsIgnoreCase(option)) return true;
        }
        return false;
    }

    private static float catalogDefaultProgress(SettingInfo setting) {
        double value = ((Number) setting.defaultValue()).doubleValue();
        return catalogProgress(setting, value);
    }

    private static float catalogProgress(SettingInfo setting, double value) {
        ValueRange range = catalogRange(setting);
        return clamp((float)((value - range.min()) / Math.max(.000001, range.max() - range.min())));
    }

    private static String formatNumber(double value) {
        if (Math.abs(value - Math.rint(value)) < .0001) return String.format(Locale.ROOT, "%.1f", value);
        return String.format(Locale.ROOT, Math.abs(value) < 10.0 ? "%.2f" : "%.1f", value);
    }

    private int legacyBoolean(PhazeCanvas c, int x, int y, int w, String label, boolean value, String id,
                              float a, int top, int bottom) {
        if (visibleRow(y, 22, top, bottom)) {
            legacyRow(c, x, y, w, 22, label, id, a);
            drawToggle(c, x + w - 29, y + 6, value, a, id);
        }
        return y + 31;
    }

    private int legacyValue(PhazeCanvas c, int x, int y, int w, String label, String value, float progress, String id,
                            float a, int top, int bottom) {
        if (visibleRow(y, 22, top, bottom)) {
            legacyRow(c, x, y, w, 22, label, id, a);
            float sx = x + w - 90, sy = y + 10, sw = 70;
            c.bold(value, 6.1F, sx - c.boldWidth(value, 6.1F) - 7, y + 7.7F, alpha(LegacyPalette.TEXT, a));
            c.roundedRect(sx, sy, sw, 2, 1, .5F, alpha(LegacyPalette.CHIP, a));
            String sliderKey = "slider.visual." + id;
            if (seededSliderAnimations.add(id)) motion.set(sliderKey, progress);
            float visual = animationsEnabled
                    ? motion.to(sliderKey, progress, draggingValue && id.equals(dragValueId) ? 18.0F : 12.0F)
                    : progress;
            c.roundedRect(sx, sy, sw * visual, 2, 1, .5F, alpha(LegacyPalette.ACTIVE, a));
            float thumbX = sx + sw * visual;
            c.circle(thumbX - 3.7F, sy - 2.7F, 7.4F, alpha(LegacyPalette.ACTIVE, a));
        }
        return y + 31;
    }

    private int legacySelect(PhazeCanvas c, int x, int y, int w, String label, String value, String id,
                             float a, int top, int bottom) {
        value = Lang.translate(value);
        if (visibleRow(y, 22, top, bottom)) {
            legacyRow(c, x, y, w, 22, label, id, a);
            int bx = x + w - 126;
            c.roundedRect(bx, y + 4, 118, 14, 2, .7F, alpha(LegacyPalette.ROW, a));
            boolean leftHover = inside(lastMouseX, lastMouseY, bx, y + 4, 14, 14);
            boolean rightHover = inside(lastMouseX, lastMouseY, bx + 104, y + 4, 14, 14);
            float left = animationsEnabled ? motion.to("select.left." + id, leftHover ? 1.0F : 0.0F, 18.0F) : (leftHover ? 1.0F : 0.0F);
            float right = animationsEnabled ? motion.to("select.right." + id, rightHover ? 1.0F : 0.0F, 18.0F) : (rightHover ? 1.0F : 0.0F);
            c.bold("<", 6.5F, bx + 6, y + 7.5F,
                    alpha(mix(LegacyPalette.ACTIVE, LegacyPalette.TEXT, left * .30F), a * (.70F + .30F * left)));
            c.bold(">", 6.5F, bx + 108, y + 7.5F,
                    alpha(mix(LegacyPalette.ACTIVE, LegacyPalette.TEXT, right * .30F), a * (.70F + .30F * right)));

            String previous = previousSelectValues.get(id);
            if (previous == null || !animationsEnabled) {
                c.bold(value, 6.1F, bx + (118 - c.boldWidth(value, 6.1F)) / 2, y + 7.7F,
                        alpha(LegacyPalette.TEXT, a));
            } else {
                float raw = motion.linear("select.transition." + id, 1.0F, 0.15F);
                float progress = easeOut(raw);
                int direction = selectDirections.getOrDefault(id, 1);
            float oldX = bx + (118 - c.boldWidth(previous, 6.1F)) / 2 + progress * 6.0F * direction;
            float newX = bx + (118 - c.boldWidth(value, 6.1F)) / 2 + (1.0F - progress) * -6.0F * direction;
            c.bold(previous, 6.1F, oldX, y + 7.7F, alpha(LegacyPalette.TEXT, a * (1.0F - progress)));
            c.bold(value, 6.1F, newX, y + 7.7F, alpha(LegacyPalette.TEXT, a * progress));
            if (raw >= 1.0F) previousSelectValues.remove(id);
            }
        }
        return y + 31;
    }

    private int legacyColor(PhazeCanvas c, int x, int y, int w, String label, String id,
                            float a, int top, int bottom) {
        if (visibleRow(y, 22, top, bottom)) {
            legacyRow(c, x, y, w, 22, label, id, a);
            c.roundedRect(x + w - 22, y + 5, 12, 12, 3, .7F, rawAlpha(hudTextColor, a));
        }
        return y + 31;
    }

    private int legacyMultiColor(PhazeCanvas c, int x, int y, int w, String label, String id,
                                 float a, int top, int bottom) {
        if (visibleRow(y, 22, top, bottom)) {
            legacyRow(c, x, y, w, 22, label, id, a);
            c.roundedRect(x + w - 39, y + 5, 12, 12, 3, .7F, alpha(LegacyPalette.ACTIVE, a));
            c.roundedRect(x + w - 22, y + 5, 12, 12, 3, .7F, alpha(LegacyPalette.DISABLED, a));
        }
        return y + 31;
    }

    private int legacyBind(PhazeCanvas c, int x, int y, int w, float a, int top, int bottom) {
        if (visibleRow(y, 22, top, bottom)) {
            legacyRow(c, x, y, w, 22, "Bind", "bind", a);
            String bind = bindListening ? "PRESS KEY..." : "RSHIFT";
            c.bold(bind, 5.8F, x + w - c.boldWidth(bind, 5.8F) - 11, y + 7.8F,
                    alpha(bindListening ? LegacyPalette.ENABLED : LegacyPalette.TEXT, a));
        }
        return y + 31;
    }

    private int legacyText(PhazeCanvas c, int x, int y, int w, float a, int top, int bottom) {
        if (visibleRow(y, 26, top, bottom)) {
            legacyRow(c, x, y, w, 26, "Text", "text", a);
            int bx = x + w - 142;
            c.roundedRect(bx, y + 5, 132, 16, 2, .7F, alpha(LegacyPalette.BLACK, a * .45F));
            c.roundedOutline(bx, y + 5, 132, 16, 2, alpha(textFocused ? LegacyPalette.ACTIVE : LegacyPalette.BORDER, a));
            c.text(clip(textValue, 22), 5.5F, bx + 6, y + 10, alpha(LegacyPalette.TEXT, a));
        }
        return y + 35;
    }

    private int legacyButton(PhazeCanvas c, int x, int y, int w, float a, int top, int bottom) {
        if (visibleRow(y, 24, top, bottom)) {
            legacyRow(c, x, y, w, 24, "Button", "button", a);
            c.roundedRect(x + w - 60, y + 5, 50, 14, 3, .7F, alpha(LegacyPalette.ACTIVE, a));
            c.bold(actionStatus, 5.7F, x + w - 35 - c.boldWidth(actionStatus, 5.7F) / 2, y + 8.9F, alpha(LegacyPalette.TEXT, a));
        }
        return y + 33;
    }

    private int legacyItem(PhazeCanvas c, int x, int y, int w, float a, int top, int bottom) {
        if (visibleRow(y, 24, top, bottom)) {
            legacyRow(c, x, y, w, 24, "Item Picker", "item", a);
            c.roundedRect(x + w - 43, y + 5, 14, 14, 3, .7F, alpha(0xFF8B6B43, a));
            c.bold(itemEnabled ? "ON" : "OFF", 5.4F, x + w - 23, y + 9, alpha(itemEnabled ? LegacyPalette.ENABLED : LegacyPalette.MUTED, a));
        }
        return y + 33;
    }

    private int legacyMulti(PhazeCanvas c, int x, int y, int w, float a, int top, int bottom) {
        if (visibleRow(y, 34, top, bottom)) {
            legacyRow(c, x, y, w, 34, "Multi Select", "multi", a);
            String[] labels = {"HUD", "GLOW", "BLUR"};
            float cx = x + w - 128;
            for (int i = 0; i < labels.length; i++) {
                float cw = c.boldWidth(labels[i], 5.3F) + 11;
                float selected = animationsEnabled ? motion.to("multi.selected." + i, multi[i] ? 1.0F : 0.0F, 13.0F) : (multi[i] ? 1.0F : 0.0F);
                boolean hovered = inside(lastMouseX, lastMouseY, cx, y + 17, cw, 11);
                float hover = animationsEnabled ? motion.to("multi.hover." + i, hovered ? 1.0F : 0.0F, 16.0F) : (hovered ? 1.0F : 0.0F);
                int fill = mix(LegacyPalette.CHIP, LegacyPalette.ACTIVE, selected);
                fill = mix(fill, LegacyPalette.TEXT, hover * 0.05F);
                c.roundedRect(cx, y + 17, cw, 11, 3, .85F, alpha(fill, a));
                c.bold(labels[i], 5.3F, cx + 5.5F, y + 20, alpha(mix(LegacyPalette.MUTED, LegacyPalette.TEXT, Math.max(selected, hover * .35F)), a));
                cx += cw + 3;
            }
        }
        return y + 43;
    }

    private int legacyGroup(PhazeCanvas c, int x, int y, int w, float a, int top, int bottom) {
        int h = groupOpen ? 40 : 22;
        if (visibleRow(y, h, top, bottom)) {
            legacyRow(c, x, y, w, h, "Group", "group", a);
            c.bold(groupOpen ? "^" : "v", 6.5F, x + w - 18, y + 7, alpha(LegacyPalette.TEXT, a));
            if (groupOpen) c.text("Nested component", 5.4F, x + 20, y + 27, alpha(LegacyPalette.MUTED, a));
        }
        return y + h + 9;
    }

    private void legacyRow(PhazeCanvas c, int x, int y, int w, int h, String label, String id, float a) {
        label = Lang.translate(label);
        boolean hover = inside(lastMouseX, lastMouseY, x, y, w, h);
        float hp = motion.to("legacy.row." + id, hover ? 1 : 0, 16);
        c.roundedRect(x, y, w, h, 5, .8F, alpha(mix(LegacyPalette.ROW, LegacyPalette.ROW_HOVER, hp * .42F), a));
        c.roundedOutline(x, y, w, h, 5, alpha(mix(LegacyPalette.BORDER, LegacyPalette.BORDER_HOVER, hp * .20F), a * .72F));
        boolean modified = isSettingModified(id);
        String visibilityKey = "reset.visible." + id;
        if (seededResetAnimations.add(id)) motion.set(visibilityKey, modified ? 1.0F : 0.0F);
        float rawVisibility = animationsEnabled ? motion.linear(visibilityKey, modified ? 1.0F : 0.0F, 0.14F) : (modified ? 1.0F : 0.0F);
        float visibility = modified ? easeOut(rawVisibility) : rawVisibility * rawVisibility;
        float textVisibility = visibility;
        if (isValueOrSelect(id)) {
            String textKey = "reset.text." + id;
            if (seededResetAnimations.add("text:" + id)) motion.set(textKey, modified ? 1.0F : 0.0F);
            float textRaw = animationsEnabled ? motion.linear(textKey, modified ? 1.0F : 0.0F, 0.12F) : (modified ? 1.0F : 0.0F);
            textVisibility = modified ? easeOut(textRaw) : textRaw * textRaw;
        }
        boolean resetHover = modified && inside(lastMouseX, lastMouseY, x + 5, y, 15, h);
        float rh = animationsEnabled ? motion.to("reset.hover." + id, resetHover ? 1.0F : 0.0F, 17.0F) : (resetHover ? 1.0F : 0.0F);
        if (!id.equals("global.reset") && visibility > 0.001F) {
            c.icon("minecraft:textures/reset.png", x + 8, y + (h - 8) / 2.0F, 8, 8,
                    alpha(mix(LegacyPalette.MUTED, LegacyPalette.TEXT, rh), a * visibility * textVisibility));
        }
        c.text(label, 6.45F, x + 10 + 10.0F * textVisibility, y + (h - 6.45F) / 2.0F,
                alpha(LegacyPalette.TEXT, a));
        settingHits.add(new Hit(id, x, y, w, h));
    }

    private void drawColorPopup(PhazeCanvas c, float a) {
        int x = Math.round(Float.isNaN(colorPopupX) ? panelX - 10 : colorPopupX);
        int y = Math.round(Float.isNaN(colorPopupY) ? panelY + 108 : colorPopupY);
        int w = 126;
        int h = 123;
        if (blurRadiusVisual > 0.001F) {
            c.blur(x, y, w, h, 9, blurStrength(blurRadiusVisual), a);
        }
        c.roundedRect(x, y, w, h, 9, 1, alpha(opaque(LegacyPalette.PANEL), a * PANEL_OPACITY));
        c.roundedOutline(x, y, w, h, 9, alpha(LegacyPalette.BORDER, a));
        String title = colorPopupTitle;
        c.bold(title, 6.8F, x + (w - c.boldWidth(title, 6.8F)) / 2, y + 10, alpha(LegacyPalette.TEXT, a));
        int hueColor = hsvToArgb(colorHue, 1.0F, 1.0F);
        c.roundedGradient(x + 13, y + 28, 100, 66, 8,
                rawAlpha(0xFFFFFFFF, a), rawAlpha(0xFF000000, a), rawAlpha(0xFF000000, a), rawAlpha(hueColor, a));
        c.roundedOutline(x + 13, y + 28, 100, 66, 8, alpha(LegacyPalette.BORDER, a));
        float markerX = x + 13 + colorSaturation * 100.0F;
        float markerY = y + 28 + (1.0F - colorValue) * 66.0F;
        c.circle(markerX - 4.5F, markerY - 4.5F, 9, rawAlpha(0xFFFFFFFF, a));
        c.circle(markerX - 3.6F, markerY - 3.6F, 7.2F,
                rawAlpha(hsvToArgb(colorHue, colorSaturation, colorValue), a));
        float hx = x + 9;
        c.hueBar(hx, y + 100, 108, 7, 3.5F, rawAlpha(0xFFFFFFFF, a));
        float hueMarker = hx + colorHue * 108.0F;
        c.roundedRect(hueMarker - 1.5F, y + 98, 3, 11, 1.5F, .7F, rawAlpha(0xFFFFFFFF, a));
    }

    private void drawItemPicker(PhazeCanvas c, float a) {
        refreshItemPickerItems();
        int x = itemPickerX();
        int y = itemPickerY();
        int w = 336;
        int h = 238;
        if (blurRadiusVisual > 0.001F) c.blur(x, y, w, h, 9, blurStrength(blurRadiusVisual), a);
        c.roundedRect(x, y, w, h, 9, 1.0F, alpha(opaque(LegacyPalette.PANEL), a * PANEL_OPACITY));
        c.roundedOutline(x, y, w, h, 9, alpha(LegacyPalette.BORDER, a));
        String title = Lang.translate("SELECT ITEM");
        c.bold(title, 6.7F, x + (w - c.boldWidth(title, 6.7F)) / 2.0F, y + 9,
                alpha(LegacyPalette.TEXT, a));

        int searchX = x + 12;
        int searchY = y + 25;
        c.roundedRect(searchX, searchY, w - 24, 18, 3, .7F, alpha(LegacyPalette.ROW, a));
        c.roundedOutline(searchX, searchY, w - 24, 18, 3, alpha(LegacyPalette.BORDER, a));
        String query = itemPickerSearch.isBlank() ? Lang.translate("Search") : itemPickerSearch;
        c.text(query, 5.8F, searchX + 8, searchY + 6,
                alpha(itemPickerSearch.isBlank() ? LegacyPalette.MUTED : LegacyPalette.TEXT, a));

        int gridX = x + 12;
        int gridY = y + 50;
        int gridW = w - 24;
        int gridH = h - 61;
        int columns = 12;
        int cell = 26;
        int rows = (itemPickerItems.size() + columns - 1) / columns;
        itemPickerMaxScroll = Math.max(0.0F, rows * cell - gridH);
        itemPickerScrollTarget = Math.max(0.0F, Math.min(itemPickerMaxScroll, itemPickerScrollTarget));
        itemPickerScroll = animationsEnabled
                ? motion.to("item.picker.scroll", itemPickerScrollTarget, 22.0F) : itemPickerScrollTarget;
        c.clip(gridX, gridY, gridW, gridH);
        int firstRow = Math.max(0, (int)(itemPickerScroll / cell));
        int lastRow = Math.min(rows, firstRow + gridH / cell + 2);
        for (int row = firstRow; row < lastRow; row++) {
            for (int column = 0; column < columns; column++) {
                int index = row * columns + column;
                if (index >= itemPickerItems.size()) break;
                int cellX = gridX + column * cell;
                int cellY = Math.round(gridY + row * cell - itemPickerScroll);
                boolean hover = inside(lastMouseX, lastMouseY, cellX, cellY, 24, 24);
                float hp = motion.to("item.picker.hover." + index, hover ? 1.0F : 0.0F, 18.0F);
                c.roundedRect(cellX, cellY, 24, 24, 3, .7F,
                        alpha(mix(LegacyPalette.ROW, LegacyPalette.ROW_HOVER, hp), a));
                c.item(itemPickerItems.get(index), cellX + 4, cellY + 4);
            }
        }
        c.unclip();
        if (itemPickerItems.isEmpty()) {
            String empty = Lang.translate("NO ITEMS");
            c.text(empty, 5.8F, x + (w - c.width(empty, 5.8F)) / 2.0F, gridY + 16,
                    alpha(LegacyPalette.MUTED, a));
        }
    }

    private int itemPickerX() {
        return panelX + SIDEBAR_WIDTH + Math.max(12, (panelWidth - SIDEBAR_WIDTH - 336) / 2);
    }

    private int itemPickerY() {
        return panelY + HEADER_HEIGHT + Math.max(8, (panelHeight - HEADER_HEIGHT - 238) / 2);
    }

    private void refreshItemPickerItems() {
        String normalized = itemPickerSearch.trim().toLowerCase(Locale.ROOT);
        if (normalized.equals(itemPickerCachedSearch)) return;
        itemPickerCachedSearch = normalized;
        itemPickerItems.clear();
        BuiltInRegistries.ITEM.stream().forEach(item -> {
            ItemStack stack = new ItemStack(item);
            if (stack.isEmpty()) return;
            String id = BuiltInRegistries.ITEM.getKey(item).toString().toLowerCase(Locale.ROOT);
            String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
            if (normalized.isBlank() || id.contains(normalized) || name.contains(normalized)) itemPickerItems.add(stack);
        });
        itemPickerItems.sort(java.util.Comparator.comparing(stack ->
                BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()));
        itemPickerScroll = itemPickerScrollTarget = 0.0F;
        motion.set("item.picker.scroll", 0.0F);
    }

    private void openItemPicker(SettingInfo parentSetting) {
        itemPickerParentId = parentSetting.id();
        itemPickerSearch = "";
        itemPickerCachedSearch = "\u0000";
        itemPickerScroll = itemPickerScrollTarget = 0.0F;
        itemPickerOpen = true;
        colorPopup = false;
        textFocused = searchFocused = bindListening = false;
        motion.set("item.picker", 0.0F);
        motion.set("item.picker.scroll", 0.0F);
    }

    private boolean handleItemPickerClick(int mouseX, int mouseY) {
        int x = itemPickerX();
        int y = itemPickerY();
        if (!inside(mouseX, mouseY, x, y, 336, 238)) {
            itemPickerOpen = false;
            playClick();
            return true;
        }
        int gridX = x + 12;
        int gridY = y + 50;
        int gridH = 177;
        if (inside(mouseX, mouseY, gridX, gridY, 312, gridH)) {
            int column = (mouseX - gridX) / 26;
            int row = (int)((mouseY - gridY + itemPickerScroll) / 26.0F);
            int index = row * 12 + column;
            if (column >= 0 && column < 12 && index >= 0 && index < itemPickerItems.size()) {
                applyItemPickerSelection(itemPickerItems.get(index));
                itemPickerOpen = false;
                playClick();
            }
            return true;
        }
        return true;
    }

    private void applyItemPickerSelection(ItemStack stack) {
        SettingInfo parentSetting = catalogHitSettings.get(itemPickerParentId);
        if (parentSetting == null || stack == null || stack.isEmpty()) return;
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        setItemChild(parentSetting, "itemId", id.toString());
        setItemChild(parentSetting, "displayName", stack.getHoverName().getString());
        setItemChild(parentSetting, "matchName", "");
        setItemChild(parentSetting, "active", true);
    }

    private void setItemChild(SettingInfo parentSetting, String childName, Object value) {
        for (SettingInfo child : parentSetting.children()) {
            if (child.name().equals(childName)) {
                catalogSettingValues.put(child.id(), value);
                return;
            }
        }
    }

    private void openColorPopup(String settingId, String title, int color) {
        colorPopupSettingId = settingId;
        colorPopupTitle = title;
        colorPopupX = panelX - 10;
        colorPopupY = panelY + 108;
        setPickerFromColor(color);
        colorPopup = true;
        motion.set("color.popup", 0.0F);
    }

    private boolean handleColorPopupClick(int mouseX, int mouseY) {
        int x = Math.round(Float.isNaN(colorPopupX) ? panelX - 10 : colorPopupX);
        int y = Math.round(Float.isNaN(colorPopupY) ? panelY + 108 : colorPopupY);
        if (inside(mouseX, mouseY, x + 13, y + 28, 100, 66)) {
            draggingColorSaturation = true;
            updateColorSaturation(mouseX, mouseY);
            playClick();
            return true;
        }
        if (inside(mouseX, mouseY, x + 9, y + 97, 108, 13)) {
            draggingColorHue = true;
            updateColorHue(mouseX);
            playClick();
            return true;
        }
        if (inside(mouseX, mouseY, x, y, 126, 24)) {
            draggingColorPopup = true;
            playClick();
            return true;
        }
        if (inside(mouseX, mouseY, x, y, 126, 123)) return true;
        colorPopup = false;
        playClick();
        return true;
    }

    private void updateColorSaturation(float mouseX, float mouseY) {
        float x = Float.isNaN(colorPopupX) ? panelX - 10 : colorPopupX;
        float y = Float.isNaN(colorPopupY) ? panelY + 108 : colorPopupY;
        colorSaturation = clamp((mouseX - (x + 13.0F)) / 100.0F);
        colorValue = 1.0F - clamp((mouseY - (y + 28.0F)) / 66.0F);
        applyPickerColor();
    }

    private void updateColorHue(float mouseX) {
        float x = Float.isNaN(colorPopupX) ? panelX - 10 : colorPopupX;
        colorHue = clamp((mouseX - (x + 9.0F)) / 108.0F);
        applyPickerColor();
    }

    private void applyPickerColor() {
        int color = hsvToArgb(colorHue, colorSaturation, colorValue);
        if (colorPopupSettingId.equals("global.hud-color")) {
            hudTextColor = color;
        } else if (colorPopupSettingId.equals("color")) {
            showcaseColor = color;
        } else {
            SettingInfo setting = catalogHitSettings.get(colorPopupSettingId);
            if (setting != null && setting.kind() == LegacyModuleCatalog.Kind.COLOR) {
                catalogSettingValues.put(setting.id(), color);
            }
        }
    }

    private void setPickerFromColor(int color) {
        float red = ((color >>> 16) & 255) / 255.0F;
        float green = ((color >>> 8) & 255) / 255.0F;
        float blue = (color & 255) / 255.0F;
        float max = Math.max(red, Math.max(green, blue));
        float min = Math.min(red, Math.min(green, blue));
        float delta = max - min;
        colorValue = max;
        colorSaturation = max <= 0.00001F ? 0.0F : delta / max;
        if (delta <= 0.00001F) return;
        if (max == red) colorHue = ((green - blue) / delta) / 6.0F;
        else if (max == green) colorHue = (2.0F + (blue - red) / delta) / 6.0F;
        else colorHue = (4.0F + (red - green) / delta) / 6.0F;
        if (colorHue < 0.0F) colorHue += 1.0F;
    }

    private static int hsvToArgb(float hue, float saturation, float value) {
        hue = hue - (float) Math.floor(hue);
        saturation = clamp(saturation);
        value = clamp(value);
        float scaled = hue * 6.0F;
        int sector = (int) Math.floor(scaled);
        float fraction = scaled - sector;
        float p = value * (1.0F - saturation);
        float q = value * (1.0F - saturation * fraction);
        float t = value * (1.0F - saturation * (1.0F - fraction));
        float red, green, blue;
        switch (sector % 6) {
            case 0 -> { red = value; green = t; blue = p; }
            case 1 -> { red = q; green = value; blue = p; }
            case 2 -> { red = p; green = value; blue = t; }
            case 3 -> { red = p; green = q; blue = value; }
            case 4 -> { red = t; green = p; blue = value; }
            default -> { red = value; green = p; blue = q; }
        }
        return 0xFF000000 | (Math.round(red * 255.0F) << 16)
                | (Math.round(green * 255.0F) << 8) | Math.round(blue * 255.0F);
    }

    private static boolean visibleRow(int y, int h, int top, int bottom) {
        return y + h > top && y < bottom;
    }

    private void section(PhazeCanvas c, int x, int y, int w, String label, float a) {
        c.bold(label, 5.8F, x + 2, y + 2, alpha(LegacyPalette.MUTED, a));
        c.roundedRect(x + 47, y + 5, w - 49, 1, 0, .5F, alpha(LegacyPalette.BORDER, a));
    }

    private void settingBoolean(PhazeCanvas c, int x, int y, int w, float a) {
        settingCard(c, x, y, w, 23, "Checkbox", checkbox, a, "boolean");
        drawToggle(c, x + w - 29, y + 7, checkbox, a, "showcase.checkbox");
    }

    private void settingValue(PhazeCanvas c, int x, int y, int w, float a) {
        settingCard(c, x, y, w, 33, "Value slider", false, a, "value");
        c.text(Math.round(slider * 100) + "%", 5.7F, x + w - 28, y + 7, alpha(LegacyPalette.MUTED, a));
        float sx = x + 10, sy = y + 23, sw = w - 20;
        c.roundedRect(sx, sy, sw, 2, 1, .5F, alpha(LegacyPalette.BORDER, a));
        c.roundedRect(sx, sy, sw * slider, 2, 1, .5F, alpha(LegacyPalette.ACTIVE, a));
        c.roundedRect(sx + sw * slider - 3, sy - 2, 6, 6, 3, .7F, alpha(LegacyPalette.TEXT, a));
    }

    private void settingSelect(PhazeCanvas c, int x, int y, int w, float a) {
        settingCard(c, x, y, w, 31, "Select", false, a, "select");
        String value = new String[]{"LOW", "MEDIUM", "HIGH"}[selectIndex];
        int bx = x + w - 75;
        c.roundedRect(bx, y + 8, 65, 15, 2, .7F, alpha(LegacyPalette.CHIP, a));
        c.text(value, 5.7F, bx + 7, y + 12.4F, alpha(LegacyPalette.TEXT, a));
        c.text("›", 7, bx + 54, y + 11.1F, alpha(LegacyPalette.MUTED, a));
    }

    private void settingMulti(PhazeCanvas c, int x, int y, int w, float a) {
        settingCard(c, x, y, w, 43, "Multi select", false, a, "multi");
        String[] labels = {"HUD", "GLOW", "BLUR"};
        float cx = x + 10;
        for (int i = 0; i < labels.length; i++) {
            float cw = c.boldWidth(labels[i], 5.4F) + 11;
            c.roundedRect(cx, y + 23, cw, 12, 3, .7F, alpha(multi[i] ? LegacyPalette.ACTIVE : LegacyPalette.CHIP, a));
            c.bold(labels[i], 5.4F, cx + 5.5F, y + 26.4F, alpha(multi[i] ? LegacyPalette.TEXT : LegacyPalette.MUTED, a));
            cx += cw + 4;
        }
    }

    private void settingGroup(PhazeCanvas c, int x, int y, int w, float a) {
        int h = groupOpen ? 42 : 23;
        settingCard(c, x, y, w, h, "Group", groupOpen, a, "group");
        c.text(groupOpen ? "^" : "v", 7, x + w - 20, y + 7, alpha(LegacyPalette.TEXT, a));
        if (groupOpen) {
            c.text("Nested checkbox", 5.5F, x + 20, y + 29, alpha(LegacyPalette.MUTED, a));
            drawToggle(c, x + w - 36, y + 25, true, a, "showcase.group.nested");
        }
    }

    private void settingColor(PhazeCanvas c, int x, int y, int w, float a) {
        settingCard(c, x, y, w, 25, "Color picker", false, a, "color");
        c.roundedRect(x + w - 27, y + 6, 16, 13, 3, .7F, rawAlpha(showcaseColor, a));
        c.roundedOutline(x + w - 27, y + 6, 16, 13, 3, alpha(LegacyPalette.TEXT, a));
    }

    private void settingMultiColor(PhazeCanvas c, int x, int y, int w, float a) {
        settingCard(c, x, y, w, 25, "Multi color", false, a, "multicolor");
        c.roundedRect(x + w - 43, y + 6, 14, 13, 3, .7F, alpha(LegacyPalette.ACTIVE, a));
        c.roundedRect(x + w - 25, y + 6, 14, 13, 3, .7F, alpha(LegacyPalette.DISABLED, a));
    }

    private void settingBind(PhazeCanvas c, int x, int y, int w, float a) {
        settingCard(c, x, y, w, 25, "Bind", bindListening, a, "bind");
        String bind = bindListening ? "PRESS KEY..." : "RSHIFT";
        c.bold(bind, 5.5F, x + w - c.boldWidth(bind, 5.5F) - 11, y + 8, alpha(bindListening ? LegacyPalette.ENABLED : LegacyPalette.TEXT, a));
    }

    private void settingText(PhazeCanvas c, int x, int y, int w, float a) {
        settingCard(c, x, y, w, 31, "Text", textFocused, a, "text");
        int bx = x + 42;
        c.roundedRect(bx, y + 7, w - 52, 17, 2, .7F, alpha(LegacyPalette.BLACK, a * .55F));
        c.roundedOutline(bx, y + 7, w - 52, 17, 2, alpha(textFocused ? LegacyPalette.ACTIVE : LegacyPalette.BORDER, a));
        c.text(clip(textValue, 18), 5.5F, bx + 6, y + 12, alpha(LegacyPalette.TEXT, a));
    }

    private void settingButton(PhazeCanvas c, int x, int y, int w, float a) {
        settingCard(c, x, y, w, 27, "Button", false, a, "button");
        c.roundedRect(x + w - 57, y + 6, 46, 15, 3, .7F, alpha(LegacyPalette.ACTIVE, a));
        c.bold(actionStatus, 5.7F, x + w - 34 - c.boldWidth(actionStatus, 5.7F) / 2, y + 10.5F, alpha(LegacyPalette.TEXT, a));
    }

    private void settingItem(PhazeCanvas c, int x, int y, int w, float a) {
        settingCard(c, x, y, w, 25, "Item picker", itemEnabled, a, "item");
        c.roundedRect(x + w - 47, y + 5, 15, 15, 3, .7F, alpha(0xFF8B6B43, a));
        c.bold(itemEnabled ? "ON" : "OFF", 5.4F, x + w - 25, y + 9.3F,
                alpha(itemEnabled ? LegacyPalette.ENABLED : LegacyPalette.MUTED, a));
    }

    private void settingCard(PhazeCanvas c, int x, int y, int w, int h, String label, boolean active, float a, String id) {
        boolean hover = inside(lastMouseX, lastMouseY, x, y, w, h);
        float hp = motion.to("setting.hover." + id, hover ? 1 : 0, 16);
        float ap = motion.to("setting.active." + id, active ? 1 : 0, 13);
        c.roundedRect(x, y, w, h, 4, .8F, alpha(mix(LegacyPalette.ROW, LegacyPalette.ROW_HOVER, hp * .7F), a));
        c.roundedOutline(x, y, w, h, 4, alpha(mix(LegacyPalette.BORDER, LegacyPalette.ACTIVE, ap * .7F), a));
        c.icon("minecraft:textures/reset.png", x + 8, y + (h - 7) / 2.0F, 7, 7, alpha(LegacyPalette.MUTED, a));
        c.bold(label, 6.25F, x + 20, y + (h - 6.25F) / 2.0F, alpha(LegacyPalette.TEXT, a));
        settingHits.add(new Hit(id, x, y, w, h));
    }

    private void drawToggle(PhazeCanvas c, float x, float y, boolean on, float a, String id) {
        // Component identity must not depend on screen coordinates: y changes while scrolling.
        String stateKey = "toggle." + id;
        if (seededResetAnimations.add("toggle:" + id)) motion.set(stateKey, on ? 1.0F : 0.0F);
        float rawState = animationsEnabled ? motion.linear(stateKey, on ? 1.0F : 0.0F, 0.20F) : (on ? 1.0F : 0.0F);
        float state = on ? easeOut(rawState) : rawState * rawState;
        boolean hovered = inside(lastMouseX, lastMouseY, x, y, 18, 10);
        float hover = animationsEnabled ? motion.to("toggle.hover." + id, hovered ? 1.0F : 0.0F, 16.0F) : (hovered ? 1.0F : 0.0F);
        int background = mix(LegacyPalette.CHIP, LegacyPalette.ENABLED, state);
        background = mix(background, LegacyPalette.TEXT, hover * .035F);
        c.roundedRect(x, y, 18, 10, 5, 1.0F, alpha(background, a));
        c.roundedOutline(x, y, 18, 10, 5, .35F,
                alpha(mix(LegacyPalette.BORDER, LegacyPalette.BORDER_HOVER, hover * .30F), a * .35F));
        c.circle(x + 1.2F + state * 7.0F, y + 1.45F, 7, alpha(LegacyPalette.TEXT, a));
    }

    private void smallButton(PhazeCanvas c, float x, float y, float w, float h, String label,
                             boolean accent, float a, String key) {
        boolean hover = inside(lastMouseX, lastMouseY, x, y, w, h);
        float hp = motion.to(key, hover ? 1 : 0, 16);
        int base = accent ? LegacyPalette.ACTIVE : LegacyPalette.ROW;
        c.roundedRect(x, y, w, h, 2, .7F, alpha(mix(base, accent ? LegacyPalette.ENABLED : LegacyPalette.ROW_HOVER, hp * .35F), a));
        c.roundedOutline(x, y, w, h, 2, alpha(accent ? LegacyPalette.BORDER : mix(LegacyPalette.BORDER, LegacyPalette.BORDER_HOVER, hp), a));
        float size = 5.5F;
        c.bold(label, size, x + (w - c.boldWidth(label, size)) / 2, y + 4.6F, alpha(LegacyPalette.TEXT, a));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (moduleBindListening >= 0) {
            PhazeRuntime.setModuleKey(MODULES[moduleBindListening].id(), event.button());
            moduleBindListening = -1;
            return true;
        }
        if (bindListening && event.button() > GLFW.GLFW_MOUSE_BUTTON_RIGHT
                && !catalogInputId.isBlank()) {
            catalogSettingValues.put(catalogInputId, event.button());
            catalogInputId = "";
            bindListening = false;
            return true;
        }
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        int mx = Math.round((float) event.x() / overlayRenderScale);
        int my = Math.round((float) event.y() / overlayRenderScale);

        if (itemPickerOpen) return handleItemPickerClick(mx, my);

        if (detailOpen) {
            if (handleDetailClick(mx, my)) return true;
            if (inside(mx, my, panelX + SIDEBAR_WIDTH, panelY + HEADER_HEIGHT,
                    panelWidth - SIDEBAR_WIDTH, panelHeight - HEADER_HEIGHT)) return true;
        }
        if (colorPopup && !detailOpen) return handleColorPopupClick(mx, my);

        float tabX = panelX + 120;
        // Tab widths mirror drawChrome; hard values avoid invoking a renderer outside extraction.
        int[] tabWidths = {39, 51, 59, 48};
        for (int i = 0; i < TABS.length; i++) {
            if (inside(mx, my, tabX, panelY + 8, tabWidths[i], 17)) {
                if (selectedTab != i) {
                    selectedTab = i;
                    motion.set("page.switch", 0);
                    if (i == 2) {
                        CosmeticsState cosmetics = CosmeticsState.getInstance();
                        cosmetics.refreshCatalog();
                        cosmeticScroll = cosmeticScrollTarget = 0;
                        motion.set("cosmetic.scroll", 0);
                        String selected = cosmetics.getSelectedWing();
                        if (!CosmeticsState.NONE.equalsIgnoreCase(selected)
                                && cosmetics.isAvailable(selected)) cosmeticPreviewSelection = selected;
                    }
                }
                playClick();
                detailOpen = false;
                textFocused = searchFocused = false;
                return true;
            }
            tabX += tabWidths[i] + 8;
        }

        if (inside(mx, my, panelX, panelY, panelWidth, HEADER_HEIGHT)) {
            draggingPanel = true;
            return true;
        }

        float rowY = panelY + 41 - configScroll;
        int configBottom = panelY + panelHeight - 46;
        for (int i = 0; i < configs.length; i++) {
            if (rowY + 17.5F < panelY + 41 || rowY > configBottom) {
                rowY += 18.5F;
                continue;
            }
            if (inside(mx, my, panelX + 5, rowY, 91, 17.5F)) {
                if (inside(mx, my, panelX + 82, rowY, 12, 17.5F) && i > 0) {
                    ConfigProfileService.delete(configs[i]);
                    refreshConfigs();
                    playClick();
                    return true;
                }
                if (!configs[i].equalsIgnoreCase(ConfigProfileService.active())) {
                    ConfigProfileService.saveActive();
                    if (ConfigProfileService.load(configs[i])) {
                        refreshConfigs();
                        playClick();
                    }
                }
                return true;
            }
            rowY += 18.5F;
        }

        int footerY = panelY + panelHeight - 42;
        if (inside(mx, my, panelX + 5, footerY, 91, 15)) {
            int suffix = 1;
            String name;
            java.util.Set<String> existing = new java.util.HashSet<>(java.util.Arrays.asList(configs));
            do name = "new-config" + suffix++; while (existing.contains(name));
            ConfigProfileService.save(name);
            refreshConfigs();
            playClick();
            return true;
        }

        if (selectedTab == 1 && handleGlobalSettingsClick(mx, my)) return true;
        if (selectedTab == 2 && handleCosmeticsClick(mx, my)) return true;
        if (selectedTab == 3 && handleConfigsClick(mx, my)) return true;
        if (selectedTab != 0) return super.mouseClicked(event, doubleClick);

        int searchX = panelX + panelWidth - 92;
        if (inside(mx, my, searchX, panelY + 39, 82, 14)) {
            searchFocused = true;
            playClick();
            textFocused = false;
            if (doubleClick) {
                searchAnchor = 0;
                searchCaret = search.length();
                draggingSearch = false;
            } else {
                float local = mx - (searchX + 13) + searchOffset;
                int closest = closestSearchIndex(local);
                searchCaret = searchAnchor = closest;
                draggingSearch = true;
            }
            return true;
        }
        searchFocused = false;

        int filterX = panelX + GRID_X;
        int[] filterWidths = {30, 32, 50, 42};
        for (int i = 0; i < FILTERS.length; i++) {
            if (inside(mx, my, filterX, panelY + 39, filterWidths[i], 14)) {
                selectedFilter = i;
                moduleScrollTarget = 0;
                playClick();
                return true;
            }
            filterX += filterWidths[i] + 4;
        }

        List<Integer> visible = visibleModules();
        int cardWidth = (panelWidth - 112 - CARD_GAP_X * 2) / 3;
        for (int n = 0; n < visible.size(); n++) {
            int index = visible.get(n);
            int x = panelX + GRID_X + (n % 3) * (cardWidth + CARD_GAP_X);
            int y = Math.round(panelY + GRID_TOP + (n / 3) * (CARD_HEIGHT + CARD_GAP_Y) - moduleScroll);
            if (inside(mx, my, x, y + 50, cardWidth, 18)) {
                detailModule = index;
                detailOpen = true;
                detailScroll = 0;
                detailScrollTarget = 0;
                colorPopup = false;
                textFocused = searchFocused = false;
                playClick();
                return true;
            }
            if (inside(mx, my, x, y + 68, cardWidth, 18)) {
                PhazeRuntime.setEnabled(index, !enabled[index]);
                playClick();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private boolean handleDetailClick(int mx, int my) {
        int baseX = panelX + SIDEBAR_WIDTH;
        int baseY = panelY + HEADER_HEIGHT + 1;
        int detailW = panelWidth - SIDEBAR_WIDTH - 1;
        int viewportTop = baseY + 43;
        int viewportBottom = panelY + panelHeight - 7;
        if (colorPopup) {
            return handleColorPopupClick(mx, my);
        }
        if (inside(mx, my, baseX + detailW - 84, baseY + 24, 80, 14)) {
            moduleBindListening = detailModule;
            return true;
        }
        if (inside(mx, my, baseX + 14, baseY + 5, 14, 14)) {
            detailOpen = false;
            textFocused = bindListening = colorPopup = false;
            playClick();
            return true;
        }
        if (my < viewportTop || my >= viewportBottom) return false;
        for (Hit hit : settingHits) {
            if (!inside(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) continue;
            if (isSettingModified(hit.id()) && inside(mx, my, hit.x() + 4, hit.y(), 17, hit.h())) {
                resetSetting(hit.id());
                playClick();
                return true;
            }
            SettingInfo catalogSetting = catalogHitSettings.get(hit.id());
            if (catalogSetting != null) {
                if ((catalogSetting.kind() == Kind.BOOLEAN || catalogSetting.kind() == Kind.GROUP)
                        && !toggleHit(hit, mx, my)) continue;
                if (catalogSetting.kind() == Kind.ITEM
                        && !toggleHit(hit, mx, my) && !itemColorHit(hit, mx, my)
                        && !itemIconHit(hit, mx, my)) continue;
                if (catalogSetting.kind() == Kind.TEXT && !catalogTextHit(hit, mx, my)) continue;
                handleCatalogSettingClick(catalogSetting, hit, mx, my);
                if (catalogSetting.kind() != Kind.TEXT) {
                    textFocused = false;
                    draggingCatalogText = false;
                    if (catalogSetting.kind() != Kind.BIND) catalogInputId = "";
                }
                playClick();
                return true;
            }
            switch (hit.id()) {
                case "tabSlide", "boolean" -> {
                    if (!toggleHit(hit, mx, my)) continue;
                    checkbox = !checkbox;
                }
                case "tabFade" -> {
                    if (!toggleHit(hit, mx, my)) continue;
                    tabFade = !tabFade;
                }
                case "speed", "value" -> {
                    if (mx >= hit.x() + hit.w() - 103) startValueDrag(hit.id(), hit, mx);
                }
                case "history" -> {
                    if (mx >= hit.x() + hit.w() - 103) startValueDrag(hit.id(), hit, mx);
                }
                case "tabAnimation", "openSelect", "closeSelect", "select" -> {
                    int direction = selectDirection(hit, mx);
                    String oldValue = detailSelectValue(hit.id());
                    selectIndex = Math.floorMod(selectIndex + direction, 3);
                    beginSelectTransition(hit.id(), oldValue, direction);
                }
                case "multi" -> {
                    int index = Math.min(2, Math.max(0, (mx - hit.x() - 10) / 38));
                    multi[index] = !multi[index];
                }
                case "group" -> {
                    if (!toggleHit(hit, mx, my)) continue;
                    groupOpen = !groupOpen;
                }
                case "color" -> {
                    openColorPopup("color", "Fog Color", showcaseColor);
                }
                case "multicolor" -> colorIndex = (colorIndex + 1) % 4;
                case "bind" -> bindListening = !bindListening;
                case "text" -> textFocused = true;
                case "button" -> actionStatus = actionStatus.equals("RUN") ? "DONE" : "RUN";
                case "item" -> {
                    if (!toggleHit(hit, mx, my)) continue;
                    itemEnabled = !itemEnabled;
                }
                default -> { }
            }
            playClick();
            if (!hit.id().equals("text")) textFocused = false;
            return true;
        }
        return false;
    }

    private boolean handleGlobalSettingsClick(int mx, int my) {
        for (Hit hit : settingHits) {
            if (!inside(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) continue;
            if (isSettingModified(hit.id()) && inside(mx, my, hit.x() + 4, hit.y(), 17, hit.h())) {
                resetSetting(hit.id());
                playClick();
                return true;
            }
            switch (hit.id()) {
                case "global.blur" -> {
                    if (mx >= hit.x() + hit.w() - 103) startValueDrag(hit.id(), hit, mx);
                }
                case "global.scale" -> {
                    if (mx >= hit.x() + hit.w() - 103) startValueDrag(hit.id(), hit, mx);
                }
                case "global.theme" -> {
                    int direction = selectDirection(hit, mx);
                    String previous = themeName(themeTarget);
                    themeFrom = themeTarget;
                    themeTarget = Math.floorMod(themeTarget + direction, THEMES.length);
                    themeBlend = 0.0F;
                    motion.set("theme.blend", 0.0F);
                    beginSelectTransition(hit.id(), previous, direction);
                }
                case "global.language" -> {
                    int direction = selectDirection(hit, mx);
                    String previous = languageIndex == 0 ? "EN" : "RU";
                    languageIndex = Math.floorMod(languageIndex + direction, 2);
                    Lang.setActive(languageIndex == 1 ? Lang.RU : Lang.EN);
                    beginSelectTransition(hit.id(), previous, direction);
                }
                case "global.hud-color" -> {
                    openColorPopup("global.hud-color", "Hud Text Color", hudTextColor);
                }
                case "global.cosmetics" -> {
                    if (!toggleHit(hit, mx, my)) continue;
                    renderOtherPlayerCosmetics = !renderOtherPlayerCosmetics;
                }
                default -> { return false; }
            }
            playClick();
            return true;
        }
        return false;
    }

    /** Toggle interaction is limited to the control plus a 20% comfort margin. */
    private static boolean toggleHit(Hit hit, float mouseX, float mouseY) {
        float toggleX = hit.x() + hit.w() - 29.0F;
        float toggleY = hit.y() + (hit.h() - 10.0F) * 0.5F;
        float width = 18.0F * 1.2F;
        float height = 10.0F * 1.2F;
        return inside(mouseX, mouseY,
                toggleX - (width - 18.0F) * 0.5F,
                toggleY - (height - 10.0F) * 0.5F,
                width, height);
    }

    private static boolean itemColorHit(Hit hit, float mouseX, float mouseY) {
        return inside(mouseX, mouseY, hit.x() + hit.w() - 46.0F, hit.y() + 4.0F, 16.0F, 16.0F);
    }

    private static boolean itemIconHit(Hit hit, float mouseX, float mouseY) {
        return inside(mouseX, mouseY, hit.x() + hit.w() - 69.0F, hit.y() + 2.0F, 20.0F, 20.0F);
    }

    private static boolean catalogTextHit(Hit hit, float mouseX, float mouseY) {
        return inside(mouseX, mouseY, hit.x() + hit.w() - 142.0F, hit.y() + 5.0F, 132.0F, 16.0F);
    }

    private static SettingInfo itemColorSetting(SettingInfo item) {
        for (SettingInfo child : item.children()) {
            if (child.name().equals("highlightColor") && child.kind() == Kind.COLOR) return child;
        }
        return null;
    }

    private void startValueDrag(String id, Hit hit, float mouseX) {
        dragValueId = id;
        dragValueX = hit.x() + hit.w() - 90.0F;
        dragValueWidth = 70.0F;
        draggingValue = true;
        updateDraggedValue(mouseX);
    }

    private void handleCatalogSettingClick(SettingInfo setting, Hit hit, int mouseX, int mouseY) {
        switch (setting.kind()) {
            case BOOLEAN, GROUP -> catalogSettingValues.put(setting.id(), !((Boolean) catalogValue(setting)));
            case ITEM -> {
                if (itemColorHit(hit, mouseX, mouseY)) {
                    SettingInfo color = itemColorSetting(setting);
                    if (color != null) openColorPopup(color.id(), setting.name(),
                            ((Number)catalogValue(color)).intValue());
                } else if (itemIconHit(hit, mouseX, mouseY) && setting.name().startsWith("Custom Item ")) {
                    openItemPicker(setting);
                } else {
                    catalogSettingValues.put(setting.id(), !((Boolean) catalogValue(setting)));
                }
            }
            case BUTTON -> {
                if (setting.moduleId().equals("item_highlighter") && setting.name().equals("Add Item")) {
                    activateNextCustomItem();
                }
            }
            case VALUE -> {
                if (mouseX >= hit.x() + hit.w() - 103) startValueDrag(setting.id(), hit, mouseX);
            }
            case COLOR -> {
                openColorPopup(setting.id(), setting.name(), ((Number) catalogValue(setting)).intValue());
            }
            case MULTI -> {
                if (setting.options().isEmpty()) return;
                int left = hit.x() + Math.max(118, hit.w() - 190);
                float available = hit.x() + hit.w() - 8 - left;
                float chipWidth = (available - 6.0F) / 3.0F;
                int column = Math.max(0, Math.min(2, (int)((mouseX - left) / (chipWidth + 3.0F))));
                int row = Math.max(0, (mouseY - (hit.y() + 17)) / 14);
                int index = row * 3 + column;
                if (index < 0 || index >= setting.options().size()) return;
                String option = setting.options().get(index);
                java.util.LinkedHashSet<String> selected = new java.util.LinkedHashSet<>();
                for (String raw : String.valueOf(catalogValue(setting)).split(",")) if (!raw.isBlank()) selected.add(raw.trim());
                boolean removed = selected.removeIf(value -> value.equalsIgnoreCase(option));
                if (!removed) selected.add(option);
                catalogSettingValues.put(setting.id(), String.join(",", selected));
            }
            case SELECT -> {
                List<String> options = setting.options();
                if (options.isEmpty()) return;
                int direction = selectDirection(hit, mouseX);
                String previous = String.valueOf(catalogValue(setting));
                int current = indexOfIgnoreCase(options, previous);
                if (current < 0) current = 0;
                String next = options.get(Math.floorMod(current + direction, options.size()));
                if (!next.equals(previous)) {
                    catalogSettingValues.put(setting.id(), next);
                    beginSelectTransition(setting.id(), previous, direction);
                }
            }
            case TEXT -> {
                boolean changedField = !setting.id().equals(catalogInputId);
                catalogInputId = setting.id();
                textFocused = true;
                bindListening = false;
                if (changedField) catalogTextOffset = 0.0F;
                String value = String.valueOf(catalogValue(setting));
                TextLayout layout = catalogTextLayouts.get(setting.id());
                int caret = closestTextIndex(layout, mouseX - (hit.x() + hit.w() - 136.0F) + catalogTextOffset);
                catalogCaret = Math.max(0, Math.min(value.length(), caret));
                catalogAnchor = catalogCaret;
                draggingCatalogText = true;
            }
            case BIND -> {
                catalogInputId = setting.id();
                bindListening = true;
                textFocused = false;
            }
        }
    }

    private void updateDraggedValue(float mouseX) {
        float progress = clamp((mouseX - dragValueX) / dragValueWidth);
        SettingInfo catalogSetting = catalogHitSettings.get(dragValueId);
        if (catalogSetting != null && catalogSetting.kind() == LegacyModuleCatalog.Kind.VALUE) {
            catalogSliderProgress.put(dragValueId, progress);
            catalogSettingValues.put(dragValueId, catalogNumberAtProgress(catalogSetting, progress));
            return;
        }
        switch (dragValueId) {
            case "global.blur" -> blurRadiusTarget = progress;
            case "global.scale" -> guiSizeSetting = .9F + progress * 1.6F;
            case "history" -> historySlider = progress;
            default -> slider = progress;
        }
    }

    private static double catalogNumberAtProgress(SettingInfo setting, float progress) {
        ValueRange range = catalogRange(setting);
        double raw = range.min() + progress * (range.max() - range.min());
        return Math.round(raw / range.step()) * range.step();
    }

    private static ValueRange catalogRange(SettingInfo setting) {
        String key = setting.moduleId() + '|' + setting.qualifiedName();
        var detail = LegacyModuleCatalog.detail(setting.moduleId(), setting.qualifiedName());
        if (detail != null && detail.has("min")) {
            return new ValueRange(detail.get("min").getAsDouble(), detail.get("max").getAsDouble(),
                    detail.get("step").getAsDouble());
        }
        // World colour groups repeat Brightness and Saturation under each
        // target with their own ranges, so they are matched on the qualified
        // name before the flat table below can claim them.
        if (setting.qualifiedName().indexOf('.') >= 0) {
            return switch (setting.name()) {
                case "Alpha" -> new ValueRange(0, 1, .01);
                case "Brightness" -> new ValueRange(-1, 1, .01);
                default -> new ValueRange(0, 2, .01);
            };
        }
        if (setting.name().equals("Color Brightness")) return new ValueRange(0, 200, 1);
        if (setting.name().equals("Background Opacity")) return new ValueRange(0, 100, 1);
        if (setting.name().equals("Background Blur Radius")) return new ValueRange(0, 32, .25);
        if (setting.name().equals("Corner Rounding")) return new ValueRange(0, 10, .5);
        if (setting.name().equals("Gradient Speed")) return new ValueRange(0, 4, .05);
        return switch (key) {
            case "animations|Tab Animation Speed", "animations|Message Animation Speed",
                 "animations|Hotbar Slide Speed", "animations|F5 Animation Speed",
                 "animations|List Scroll Speed" -> new ValueRange(1, 30, .5);
            case "animations|List Lines Per Scroll" -> new ValueRange(1, 10, 1);
            case "aspect_ratio|Aspect Factor" -> new ValueRange(.5, 4, .01);
            case "armor_notifier|Threshold (%)" -> new ValueRange(1, 50, 1);
            case "armor_notifier|Number of Repetitions" -> new ValueRange(2, 10, 1);
            case "armor_notifier|Repeat Delay" -> new ValueRange(3, 30, 1);
            case "auto_eat|Hunger Threshold" -> new ValueRange(1, 19, 1);
            case "autonear|Delay" -> new ValueRange(10, 300, 1);
            case "autoreissue|Interval" -> new ValueRange(60, 600, 1);
            case "auto_gg|Delay (ms)" -> new ValueRange(0, 3000, 50);
            case "chat_helper|History Limit" -> new ValueRange(200, 32767, 1);
            case "chunk_animator|Duration" -> new ValueRange(100, 5000, 50);
            case "chunk_animator|Distance" -> new ValueRange(8, 256, 1);
            case "fake_fps|Min FPS", "fake_fps|Max FPS" -> new ValueRange(1, 9999, 1);
            case "custom_fog|Distance" -> new ValueRange(2, 512, 1);
            case "custom_fog|Density" -> new ValueRange(0, 1, .01);
            case "full_bright|Brightness" -> new ValueRange(0, 1, .01);
            case "fast_exp|Delay" -> new ValueRange(50, 200, 10);
            case "ft_helper|Circle Thickness" -> new ValueRange(.05, .5, .05);
            case "ft_helper|Glow Strength" -> new ValueRange(.2, 4, .05);
            case "healing_helper|Healing Potion HP", "healing_helper|Gapple Saturation" -> new ValueRange(1, 20, 1);
            case "healing_helper|Enchanted Gapple Cooldown" -> new ValueRange(1, 120, 1);
            case "holyworld_helper|Fill Opacity" -> new ValueRange(0, 100, 1);
            case "hudoptimizer|Refresh Rate" -> new ValueRange(10, 120, 1);
            case "hudoptimizer|Blur Background FPS" -> new ValueRange(10, 360, 1);
            case "health_indicator|Target Delay" -> new ValueRange(1, 30, 1);
            case "hit_range|Radius" -> new ValueRange(.05, 5, .05);
            case "hit_range|Thickness" -> new ValueRange(.01, 2, .01);
            case "hit_range|Height" -> new ValueRange(0, 5, .01);
            case "hit_range|Max Search Distance" -> new ValueRange(1, 100, 1);
            case "hit_range|Max Render Distance" -> new ValueRange(1, 200, 1);
            case "hit_range|Outline Opacity" -> new ValueRange(0, 1, .01);
            case "hit_range|Circle Segments" -> new ValueRange(3, 180, 1);
            case "item_physics|Rotation Speed" -> new ValueRange(.1, 5, .1);
            case "item_highlighter|Opacity", "mace_indicator|Opacity" -> new ValueRange(0, 100, 1);
            case "item_scroller|Delay (ms)" -> new ValueRange(5, 50, 1);
            case "mention_highlight|Volume" -> new ValueRange(0, 1, .05);
            case "mention_highlight|Pitch" -> new ValueRange(.5, 2, .05);
            case "mouseclicker|Click Delay" -> new ValueRange(1, 100, 1);
            case "motion_blur|Strength" -> new ValueRange(-2, 2, .01);
            case "motion_blur|Quality" -> new ValueRange(0, 3, 1);
            case "motion_blur|Hand Depth Threshold" -> new ValueRange(0, 1, .01);
            case "pickaxe_notifier|Durability Threshold" -> new ValueRange(1, 2031, 1);
            case "pickaxe_notifier|Swap Slot" -> new ValueRange(1, 9, 1);
            case "player_model_hud|Model Size" -> new ValueRange(20, 80, 1);
            case "player_model_hud|Rotation Speed" -> new ValueRange(10, 360, 5);
            case "predictions|Line Width" -> new ValueRange(1, 6, 1);
            case "predictions|Fade Distance" -> new ValueRange(.5, 8, .1);
            case "predictions|Marker Size" -> new ValueRange(.1, 1.5, .05);
            case "predictions|Sphere Opacity" -> new ValueRange(0, 100, 1);
            case "predictions|Sphere Y Offset" -> new ValueRange(-.5, .5, .05);
            case "predictions|Circle Thickness" -> new ValueRange(.02, .4, .01);
            case "predictions|Glow Strength" -> new ValueRange(.2, 4, .05);
            case "predictions|Pulsate Speed" -> new ValueRange(.1, 4, .05);
            case "sky_customizer|Intensity" -> new ValueRange(0, 1, .05);
            case "sky_customizer|Sunrise/Sunset Boost" -> new ValueRange(1, 4, .05);
            case "smooth_camera|Smoothness" -> new ValueRange(.05, .95, .01);
            case "time_changer|Time" -> new ValueRange(0, 24000, 1);
            case "translator|Min Length" -> new ValueRange(1, 64, 1);
            case "totem_tracker|Radius" -> new ValueRange(8, 256, 1);
            case "totem_tracker|Reset Cooldown" -> new ValueRange(0, 600, 1);
            case "shifttap|Sneak Duration" -> new ValueRange(10, 200, 1);
            case "hitboxcustomizer|Opacity" -> new ValueRange(0, 1, .01);
            case "hitboxcustomizer|Outline Thickness" -> new ValueRange(1, 6, .5);
            case "color_correction|Brightness", "color_correction|Hue", "color_correction|Temperature" ->
                    new ValueRange(-1, 1, .01);
            case "color_correction|Contrast", "color_correction|Saturation" -> new ValueRange(0, 3, .01);
            case "color_correction|Gamma" -> new ValueRange(.2, 3, .01);
            case "color_correction|Vibrance" -> new ValueRange(0, 2, .01);
            case "weather_changer|Rain Density", "weather_changer|Thunder Strength", "weather_changer|Snow Density" ->
                    new ValueRange(0, 100, 1);
            case "zoom|Default Zoom" -> new ValueRange(2, 15, 1);
            case "zoom|Zoom In Duration", "zoom|Zoom Out Duration" -> new ValueRange(.1, 2, .1);
            case "zoom|Scroll Multiplier" -> new ValueRange(1, 5, .1);
            case "zoom|Scroll Sensitivity" -> new ValueRange(.1, 5, .1);
            case "zoom|Max Zoom" -> new ValueRange(10, 5000, 1);
            case "changehand|Main X", "changehand|Main Y", "changehand|Off X", "changehand|Off Y" ->
                    new ValueRange(-1, 1, .01);
            case "changehand|Main Z", "changehand|Off Z" -> new ValueRange(-2.5, 2.5, .01);
            case "changehand|Main Scale", "changehand|Off Scale" -> new ValueRange(.1, 2, .01);
            default -> {
                double value = ((Number)setting.defaultValue()).doubleValue();
                String name = setting.name().toLowerCase(Locale.ROOT);
                if (name.contains("opacity") || name.contains("brightness") || name.contains("strength")
                        || name.contains("density") || name.contains("percent")) yield new ValueRange(0, 100, 1);
                double max = Math.max(1, Math.abs(value) * 2);
                yield new ValueRange(value < 0 ? -max : 0, max, Math.abs(max) >= 20 ? 1 : .01);
            }
        };
    }

    private record ValueRange(double min, double max, double step) { }

    private void resetSetting(String id) {
        SettingInfo catalogSetting = catalogHitSettings.get(id);
        if (catalogSetting != null) {
            String previous = String.valueOf(catalogValue(catalogSetting));
            catalogSettingValues.remove(id);
            catalogSliderProgress.remove(id);
            seededSliderAnimations.remove(id);
            if (catalogSetting.kind() == LegacyModuleCatalog.Kind.SELECT
                    && !previous.equals(String.valueOf(catalogSetting.defaultValue()))) {
                int previousIndex = indexOfIgnoreCase(catalogSetting.options(), previous);
                int defaultIndex = indexOfIgnoreCase(catalogSetting.options(), String.valueOf(catalogSetting.defaultValue()));
                beginSelectTransition(id, previous, defaultIndex < previousIndex ? -1 : 1);
            }
            return;
        }
        switch (id) {
            case "tabSlide", "boolean" -> checkbox = true;
            case "tabFade" -> tabFade = true;
            case "speed", "value" -> slider = .68F;
            case "history" -> historySlider = .26F;
            case "tabAnimation", "openSelect", "closeSelect", "select" -> {
                String previous = detailSelectValue(id);
                int direction = selectIndex > 1 ? -1 : 1;
                selectIndex = 1;
                beginSelectTransition(id, previous, direction);
            }
            case "multi" -> {
                multi[0] = true;
                multi[1] = false;
                multi[2] = true;
            }
            case "color" -> showcaseColor = 0xFF4FDCA3;
            case "multicolor" -> colorIndex = 0;
            case "bind" -> bindListening = false;
            case "text" -> textValue = "Phaze Client";
            case "button" -> actionStatus = "RUN";
            case "item" -> itemEnabled = true;
            case "group" -> groupOpen = false;
            case "global.blur" -> blurRadiusTarget = .50F;
            case "global.scale" -> {
                guiSizeSetting = 1.0F;
                guiSizeTarget = 1.0F;
            }
            case "global.theme" -> {
                String previous = themeName(themeTarget);
                int direction = themeTarget > 0 ? -1 : 1;
                setThemeImmediate(0);
                beginSelectTransition(id, previous, direction);
            }
            case "global.language" -> {
                String previous = languageIndex == 0 ? "EN" : "RU";
                languageIndex = 0;
                beginSelectTransition(id, previous, -1);
            }
            case "global.hud-color" -> hudTextColor = 0xFFDFF58A;
            case "global.cosmetics" -> renderOtherPlayerCosmetics = true;
            case "global.animations" -> animationsEnabled = true;
            case "global.sounds" -> clickSounds = true;
            case "global.reset" -> resetInterface();
            default -> { }
        }
    }

    private void resetInterface() {
        blurRadiusTarget = .50F;
        animationsEnabled = true;
        clickSounds = true;
        guiSizeTarget = 1.0F;
        guiSizeSetting = 1.0F;
        languageIndex = 0;
        colorIndex = 0;
        hudTextColor = 0xFFDFF58A;
        showcaseColor = 0xFF4FDCA3;
        renderOtherPlayerCosmetics = true;
        panelOffsetX = panelOffsetY = 0.0F;
        setThemeImmediate(0);
    }

    private void setThemeImmediate(int theme) {
        themeFrom = themeTarget;
        themeTarget = Math.max(0, Math.min(THEMES.length - 1, theme));
        themeBlend = 0.0F;
        motion.set("theme.blend", 0.0F);
    }

    private void beginSelectTransition(String id, String previousValue, int direction) {
        previousSelectValues.put(id, previousValue);
        selectDirections.put(id, direction < 0 ? -1 : 1);
        motion.set("select.transition." + id, 0.0F);
    }

    private static int selectDirection(Hit hit, int mouseX) {
        int boxX = hit.x() + hit.w() - 126;
        return mouseX < boxX + 59 ? -1 : 1;
    }

    private static int indexOfIgnoreCase(List<String> values, String value) {
        for (int i = 0; i < values.size(); i++) {
            if (values.get(i).equalsIgnoreCase(value)) return i;
        }
        return -1;
    }

    private String detailSelectValue(String id) {
        return switch (id) {
            case "tabAnimation" -> new String[]{"Slide", "Slide+Scale", "Scale"}[selectIndex];
            case "openSelect", "closeSelect", "select" -> new String[]{"Linear", "Default", "Decelerate"}[selectIndex];
            default -> "Default";
        };
    }

    private boolean isSettingModified(String id) {
        SettingInfo catalogSetting = catalogHitSettings.get(id);
        if (catalogSetting != null) {
            return !java.util.Objects.equals(catalogValue(catalogSetting), catalogSetting.defaultValue());
        }
        return switch (id) {
            case "tabSlide", "boolean" -> !checkbox;
            case "tabFade" -> !tabFade;
            case "speed", "value" -> Math.abs(slider - .68F) > .0005F;
            case "history" -> Math.abs(historySlider - .26F) > .0005F;
            case "tabAnimation", "openSelect", "closeSelect", "select" -> selectIndex != 1;
            case "multi" -> !multi[0] || multi[1] || !multi[2];
            case "color" -> showcaseColor != 0xFF4FDCA3;
            case "multicolor" -> colorIndex != 0;
            case "global.hud-color" -> hudTextColor != 0xFFDFF58A;
            case "bind" -> bindListening;
            case "text" -> !"Phaze Client".equals(textValue);
            case "button" -> !"RUN".equals(actionStatus);
            case "item" -> !itemEnabled;
            case "group" -> groupOpen;
            case "global.blur" -> Math.abs(blurRadiusTarget - .50F) > .0005F;
            case "global.scale" -> Math.abs(guiSizeSetting - 1.0F) > .0005F;
            case "global.theme" -> themeTarget != 0;
            case "global.language" -> languageIndex != 0;
            case "global.cosmetics" -> !renderOtherPlayerCosmetics;
            case "global.animations" -> !animationsEnabled;
            case "global.sounds" -> !clickSounds;
            default -> false;
        };
    }

    private boolean isValueOrSelect(String id) {
        SettingInfo catalogSetting = catalogHitSettings.get(id);
        if (catalogSetting != null) {
            return catalogSetting.kind() == LegacyModuleCatalog.Kind.VALUE
                    || catalogSetting.kind() == LegacyModuleCatalog.Kind.SELECT;
        }
        return id.equals("speed") || id.equals("value") || id.equals("history")
                || id.equals("tabAnimation") || id.equals("openSelect") || id.equals("closeSelect") || id.equals("select")
                || id.equals("global.blur") || id.equals("global.scale") || id.equals("global.theme") || id.equals("global.language");
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double mx = mouseX / overlayRenderScale;
        double my = mouseY / overlayRenderScale;
        if (itemPickerOpen) {
            if (inside(mx, my, itemPickerX(), itemPickerY(), 336, 238)) {
                itemPickerScrollTarget = Math.max(0.0F, Math.min(itemPickerMaxScroll,
                        itemPickerScrollTarget - (float)scrollY * 52.0F));
            }
            return true;
        }
        // Click GUI owns its scrolling and is always smooth. The similarly
        // named Animations settings belong to vanilla Minecraft entry lists.
        float lines = 1.0F;
        if (detailOpen && inside(mx, my, panelX + SIDEBAR_WIDTH, panelY + HEADER_HEIGHT,
                panelWidth - SIDEBAR_WIDTH, panelHeight - HEADER_HEIGHT)) {
            detailScrollTarget = Math.max(0, Math.min(detailMaxScroll,
                    detailScrollTarget - (float) scrollY * LegacyGuiMetrics.WHEEL_STEP * lines));
            return true;
        }
        if (selectedTab != 2 && inside(mx, my, panelX, panelY + HEADER_HEIGHT, SIDEBAR_WIDTH, panelHeight - HEADER_HEIGHT)) {
            int footerY = panelY + panelHeight - 42;
            float listHeight = footerY - (panelY + 41) - 4;
            float max = Math.max(0, configs.length * 18.5F - 1 - listHeight);
            configScrollTarget = Math.max(0, Math.min(max, configScrollTarget - (float) scrollY * 18.5F * lines));
            return true;
        }
        if (selectedTab == 2 && inside(mx, my, panelX + 77, panelY + HEADER_HEIGHT,
                panelWidth - 235, panelHeight - HEADER_HEIGHT)) {
            cosmeticScrollTarget = Math.max(0, Math.min(cosmeticMaxScroll,
                    cosmeticScrollTarget - (float) scrollY * LegacyGuiMetrics.WHEEL_STEP * lines));
            return true;
        }
        if (selectedTab == 3 && inside(mx, my, panelX + SIDEBAR_WIDTH, panelY + HEADER_HEIGHT,
                panelWidth - SIDEBAR_WIDTH, panelHeight - HEADER_HEIGHT)) {
            configViewScroll = Math.max(0, Math.min(configViewMaxScroll,
                    configViewScroll - (float) scrollY * LegacyGuiMetrics.WHEEL_STEP * lines));
            return true;
        }
        if (!detailOpen && selectedTab == 0 && inside(mx, my, panelX + SIDEBAR_WIDTH,
                panelY + GRID_TOP, panelWidth - SIDEBAR_WIDTH, panelHeight - GRID_TOP)) {
            int rows = (visibleModules().size() + 2) / 3;
            int content = rows == 0 ? 0 : rows * CARD_HEIGHT + (rows - 1) * CARD_GAP_Y;
            int viewport = panelHeight - GRID_TOP - LegacyGuiMetrics.GRID_BOTTOM;
            float max = Math.max(0, content - viewport);
            moduleScrollTarget = Math.max(0, Math.min(max,
                    moduleScrollTarget - (float) scrollY * LegacyGuiMetrics.WHEEL_STEP * lines));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        float mx = (float) event.x() / overlayRenderScale;
        float my = (float) event.y() / overlayRenderScale;
        float dx = (float) deltaX / overlayRenderScale;
        float dy = (float) deltaY / overlayRenderScale;
        if (event.button() == 0 && draggingCosmeticPreview) {
            cosmeticPreviewYaw += dx * 2.2F;
            return true;
        }
        if (event.button() == 0 && (draggingCosmeticMotion || draggingCosmeticPetFollow)) {
            float[] hit = cosmeticHits.get(draggingCosmeticMotion ? "cosmetic.motion" : "cosmetic.petFollow");
            if (hit != null) updateCosmeticSlider(mx, hit, draggingCosmeticMotion);
            return true;
        }
        if (event.button() == 0 && draggingColorSaturation) {
            updateColorSaturation(mx, my);
            return true;
        }
        if (event.button() == 0 && draggingColorHue) {
            updateColorHue(mx);
            return true;
        }
        if (event.button() == 0 && draggingColorPopup) {
            colorPopupX += dx;
            colorPopupY += dy;
            colorPopupX = Math.max(4, Math.min(overlayViewportWidth - 130, colorPopupX));
            colorPopupY = Math.max(4, Math.min(overlayViewportHeight - 127, colorPopupY));
            return true;
        }
        if (event.button() == 0 && draggingPanel) {
            panelOffsetX += dx;
            panelOffsetY += dy;
            float maxX = Math.max(0, (overlayViewportWidth - panelWidth) / 2.0F - 8);
            float maxY = Math.max(0, (overlayViewportHeight - panelHeight) / 2.0F - 8);
            panelOffsetX = Math.max(-maxX, Math.min(maxX, panelOffsetX));
            panelOffsetY = Math.max(-maxY, Math.min(maxY, panelOffsetY));
            if (Math.abs(panelOffsetX) < 6) panelOffsetX = 0;
            if (Math.abs(panelOffsetY) < 6) panelOffsetY = 0;
            return true;
        }
        if (event.button() == 0 && draggingSearch) {
            int searchX = panelX + panelWidth - 92;
            searchCaret = closestSearchIndex(mx - (searchX + 13) + searchOffset);
            return true;
        }
        if (event.button() == 0 && draggingCatalogText && textFocused && !catalogInputId.isBlank()) {
            for (Hit hit : settingHits) {
                if (!hit.id().equals(catalogInputId)) continue;
                TextLayout layout = catalogTextLayouts.get(catalogInputId);
                catalogCaret = closestTextIndex(layout,
                        mx - (hit.x() + hit.w() - 136.0F) + catalogTextOffset);
                return true;
            }
        }
        if (event.button() == 0 && draggingValue) {
            updateDraggedValue(mx);
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == 0 && (draggingValue || draggingSearch || draggingCatalogText || draggingPanel || draggingColorPopup
                || draggingColorSaturation || draggingColorHue || draggingCosmeticPreview
                || draggingCosmeticMotion || draggingCosmeticPetFollow)) {
            if (draggingValue && dragValueId.equals("global.scale")) guiSizeTarget = guiSizeSetting;
            draggingValue = false;
            dragValueId = "";
            draggingSearch = false;
            draggingCatalogText = false;
            draggingPanel = false;
            draggingColorPopup = false;
            draggingColorSaturation = false;
            draggingColorHue = false;
            draggingCosmeticPreview = false;
            draggingCosmeticMotion = false;
            draggingCosmeticPetFollow = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    private int closestSearchIndex(float local) {
        int closest = 0;
        float distance = Float.MAX_VALUE;
        for (int i = 0; i < searchPositions.length; i++) {
            float current = Math.abs(searchPositions[i] - local);
            if (current < distance) {
                distance = current;
                closest = i;
            }
        }
        return closest;
    }

    private static int closestTextIndex(TextLayout layout, float local) {
        if (layout == null || layout.positions().length == 0) return 0;
        int closest = 0;
        float distance = Float.MAX_VALUE;
        for (int i = 0; i < layout.positions().length; i++) {
            float current = Math.abs(layout.positions()[i] - local);
            if (current < distance) {
                distance = current;
                closest = i;
            }
        }
        return closest;
    }

    private String selectedCatalogText() {
        SettingInfo setting = catalogHitSettings.get(catalogInputId);
        if (setting == null) return "";
        String value = String.valueOf(catalogValue(setting));
        int from = Math.max(0, Math.min(value.length(), Math.min(catalogCaret, catalogAnchor)));
        int to = Math.max(0, Math.min(value.length(), Math.max(catalogCaret, catalogAnchor)));
        return value.substring(from, to);
    }

    private void replaceCatalogText(String replacement) {
        SettingInfo setting = catalogHitSettings.get(catalogInputId);
        if (setting == null) return;
        String value = String.valueOf(catalogValue(setting));
        int from = Math.max(0, Math.min(value.length(), Math.min(catalogCaret, catalogAnchor)));
        int to = Math.max(0, Math.min(value.length(), Math.max(catalogCaret, catalogAnchor)));
        String safe = replacement == null ? "" : replacement.replaceAll("[\\r\\n\\t]", " ");
        int remaining = 96 - (value.length() - (to - from));
        if (safe.length() > remaining) safe = safe.substring(0, Math.max(0, remaining));
        String next = value.substring(0, from) + safe + value.substring(to);
        catalogSettingValues.put(catalogInputId, next);
        catalogCaret = catalogAnchor = from + safe.length();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (moduleBindListening >= 0) {
            if (event.key() != GLFW.GLFW_KEY_ESCAPE) {
                PhazeRuntime.setModuleKey(MODULES[moduleBindListening].id(),
                        event.key() == GLFW.GLFW_KEY_DELETE || event.key() == GLFW.GLFW_KEY_BACKSPACE ? 0 : event.key());
            }
            moduleBindListening = -1;
            return true;
        }
        if (itemPickerOpen) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
                itemPickerOpen = false;
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_BACKSPACE && !itemPickerSearch.isEmpty()) {
                itemPickerSearch = itemPickerSearch.substring(0, itemPickerSearch.length() - 1);
                return true;
            }
            if (event.isPaste()) {
                String pasted = minecraft.keyboardHandler.getClipboard().replaceAll("[\\r\\n\\t]", " ");
                int room = Math.max(0, 48 - itemPickerSearch.length());
                itemPickerSearch += pasted.substring(0, Math.min(room, pasted.length()));
                return true;
            }
            return true;
        }
        if (bindListening) {
            if (!catalogInputId.isBlank()) {
                // 1.21.4 clears a bind with Delete; Escape remains a valid
                // bind key while the bind component owns keyboard focus.
                catalogSettingValues.put(catalogInputId,
                        event.key() == GLFW.GLFW_KEY_DELETE ? -1 : event.key());
                catalogInputId = "";
            }
            bindListening = false;
            return true;
        }
        if (textFocused && !catalogInputId.isBlank()) {
            SettingInfo setting = catalogHitSettings.get(catalogInputId);
            String value = setting == null ? "" : String.valueOf(catalogValue(setting));
            if (event.isSelectAll()) {
                catalogAnchor = 0;
                catalogCaret = value.length();
                return true;
            }
            if (event.isCopy()) {
                minecraft.keyboardHandler.setClipboard(selectedCatalogText());
                return true;
            }
            if (event.isCut()) {
                minecraft.keyboardHandler.setClipboard(selectedCatalogText());
                replaceCatalogText("");
                return true;
            }
            if (event.isPaste()) {
                replaceCatalogText(minecraft.keyboardHandler.getClipboard());
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_LEFT || event.key() == GLFW.GLFW_KEY_RIGHT) {
                boolean left = event.key() == GLFW.GLFW_KEY_LEFT;
                int next;
                if (!event.hasShiftDown() && catalogCaret != catalogAnchor) {
                    next = left ? Math.min(catalogCaret, catalogAnchor) : Math.max(catalogCaret, catalogAnchor);
                } else {
                    next = left ? Math.max(0, catalogCaret - 1) : Math.min(value.length(), catalogCaret + 1);
                }
                catalogCaret = next;
                if (!event.hasShiftDown()) catalogAnchor = next;
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_HOME || event.key() == GLFW.GLFW_KEY_END) {
                catalogCaret = event.key() == GLFW.GLFW_KEY_HOME ? 0 : value.length();
                if (!event.hasShiftDown()) catalogAnchor = catalogCaret;
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_BACKSPACE) {
                if (catalogCaret != catalogAnchor) replaceCatalogText("");
                else if (catalogCaret > 0) {
                    catalogAnchor = catalogCaret - 1;
                    replaceCatalogText("");
                }
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_DELETE) {
                if (catalogCaret != catalogAnchor) replaceCatalogText("");
                else if (catalogCaret < value.length()) {
                    catalogAnchor = catalogCaret + 1;
                    replaceCatalogText("");
                }
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_ESCAPE) {
                textFocused = false;
                catalogInputId = "";
                draggingCatalogText = false;
                return true;
            }
        }
        if (searchFocused) {
            if (event.isSelectAll()) {
                searchAnchor = 0;
                searchCaret = search.length();
                return true;
            }
            if (event.isCopy()) {
                minecraft.keyboardHandler.setClipboard(selectedSearch());
                return true;
            }
            if (event.isCut()) {
                minecraft.keyboardHandler.setClipboard(selectedSearch());
                replaceSearch("");
                return true;
            }
            if (event.isPaste()) {
                replaceSearch(minecraft.keyboardHandler.getClipboard());
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_LEFT || event.key() == GLFW.GLFW_KEY_RIGHT) {
                int next = event.key() == GLFW.GLFW_KEY_LEFT ? Math.max(0, searchCaret - 1) : Math.min(search.length(), searchCaret + 1);
                searchCaret = next;
                if (!event.hasShiftDown()) searchAnchor = next;
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_HOME || event.key() == GLFW.GLFW_KEY_END) {
                searchCaret = event.key() == GLFW.GLFW_KEY_HOME ? 0 : search.length();
                if (!event.hasShiftDown()) searchAnchor = searchCaret;
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_BACKSPACE) {
                if (searchCaret != searchAnchor) replaceSearch("");
                else if (searchCaret > 0) {
                    searchAnchor = searchCaret - 1;
                    replaceSearch("");
                }
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_DELETE) {
                if (searchCaret != searchAnchor) replaceSearch("");
                else if (searchCaret < search.length()) {
                    searchAnchor = searchCaret + 1;
                    replaceSearch("");
                }
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_ESCAPE) {
                searchFocused = false;
                return true;
            }
        }
        if (textFocused || searchFocused) {
            if (event.key() == GLFW.GLFW_KEY_BACKSPACE) {
                if (textFocused && !catalogInputId.isBlank()) {
                    SettingInfo setting = catalogHitSettings.get(catalogInputId);
                    if (setting != null) {
                        String current = String.valueOf(catalogValue(setting));
                        if (!current.isEmpty()) catalogSettingValues.put(catalogInputId, current.substring(0, current.length() - 1));
                    }
                } else if (textFocused && !textValue.isEmpty()) textValue = textValue.substring(0, textValue.length() - 1);
                if (searchFocused && !search.isEmpty()) search = search.substring(0, search.length() - 1);
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_ESCAPE) {
                textFocused = searchFocused = false;
                catalogInputId = "";
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!event.isAllowedChatCharacter()) return false;
        String value = event.codepointAsString();
        if (itemPickerOpen) {
            if (itemPickerSearch.length() < 48) itemPickerSearch += value;
            return true;
        }
        if (textFocused && !catalogInputId.isBlank()) {
            replaceCatalogText(value);
            return true;
        }
        if (textFocused && textValue.length() < 24) {
            textValue += value;
            return true;
        }
        if (searchFocused) {
            replaceSearch(value);
            return true;
        }
        return super.charTyped(event);
    }

    private String selectedSearch() {
        int from = Math.min(searchCaret, searchAnchor);
        int to = Math.max(searchCaret, searchAnchor);
        return search.substring(from, to);
    }

    private void replaceSearch(String replacement) {
        String safe = replacement == null ? "" : replacement.replaceAll("[\\r\\n\\t]", " ");
        int from = Math.min(searchCaret, searchAnchor);
        int to = Math.max(searchCaret, searchAnchor);
        int remaining = 48 - (search.length() - (to - from));
        if (safe.length() > remaining) safe = safe.substring(0, Math.max(0, remaining));
        search = search.substring(0, from) + safe + search.substring(to);
        searchCaret = searchAnchor = from + safe.length();
        moduleScrollTarget = 0;
    }

    @Override
    public void onClose() {
        syncGlobalSettings();
        if (minecraft != null && minecraft.getWindow() != null && arrowCursor != 0L) {
            GLFW.glfwSetCursor(minecraft.getWindow().handle(), arrowCursor);
        }
        closing = true;
    }

    @Override
    public void tick() {
        syncGlobalSettings();
        if (muteMusic && minecraft != null && minecraft.getMusicManager() != null) {
            minecraft.getMusicManager().stopPlaying();
        }
        if (closing && (!animationsEnabled || motion.get("screen.open") <= 0.01F)) minecraft.gui.setScreen(parent);
    }

    private void syncGlobalSettings() {
        Lang.setActive(languageIndex == 1 ? Lang.RU : Lang.EN);
        PhazeRuntime.setGlobal("blur", (double)blurRadiusTarget);
        PhazeRuntime.setGlobal("scale", (double)guiSizeSetting);
        PhazeRuntime.setGlobal("theme", (double)themeTarget);
        PhazeRuntime.setGlobal("language", (double)languageIndex);
        PhazeRuntime.setGlobal("hudTextColor", hudTextColor);
        PhazeRuntime.setGlobal("cosmetics", renderOtherPlayerCosmetics);
        PhazeRuntime.setGlobal("animations", animationsEnabled);
        PhazeRuntime.setGlobal("sounds", clickSounds);
        PhazeRuntime.setGlobal("muteMusic", muteMusic);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private List<Integer> visibleModules() {
        String needle = search.toLowerCase(Locale.ROOT);
        if (cachedModuleFilter == selectedFilter && cachedModuleSearch.equals(needle)) return visibleModuleCache;
        visibleModuleCache.clear();
        for (int i = 0; i < MODULES.length; i++) {
            ModuleInfo module = MODULES[i];
            if (RemoteRulesService.getInstance().shouldHide(module.id())) continue;
            if (selectedFilter != 0 && !module.category().equals(FILTERS[selectedFilter])) continue;
            if (!needle.isEmpty() && !module.name().toLowerCase(Locale.ROOT).contains(needle)) continue;
            visibleModuleCache.add(i);
        }
        cachedModuleFilter = selectedFilter;
        cachedModuleSearch = needle;
        return visibleModuleCache;
    }

    private void refreshConfigs() {
        configs = ConfigProfileService.list().toArray(String[]::new);
        selectedConfig = 0;
        for (int i = 0; i < configs.length; i++) {
            if (configs[i].equalsIgnoreCase(ConfigProfileService.active())) {
                selectedConfig = i;
                break;
            }
        }
        configScrollTarget = Math.min(configScrollTarget,
                Math.max(0.0F, configs.length * 18.5F - 1.0F - (panelHeight - 91.0F)));
    }

    private static void drawIcon(PhazeCanvas c, String icon, float cx, float y, int color) {
        c.icon(icon, cx - 8, y, 16, 16, color);
    }

    private static void drawMagnifier(PhazeCanvas c, float x, float y, int color) {
        float size = 9.0F / 1.15F;
        c.iconMirroredX("minecraft:textures/search_lunar.png", x, y + (9.0F - size) * .5F, size, size, color);
    }

    private static void drawGear(PhazeCanvas c, float cx, float cy, int color) {
        c.icon("minecraft:textures/settings.png", cx - 4.5F, cy - 4.5F, 9, 9, color);
    }

    private static float easeOut(float t) {
        float inv = 1 - clamp(t);
        return 1 - inv * inv * inv;
    }

    private int alpha(int color, float factor) {
        int themed = mix(themeColor(color, themeFrom), themeColor(color, themeTarget), themeBlend);
        int a = (themed >>> 24) & 255;
        return (Math.max(0, Math.min(255, Math.round(a * clamp(factor)))) << 24) | (themed & 0x00FFFFFF);
    }

    private static int rawAlpha(int color, float factor) {
        int sourceAlpha = (color >>> 24) & 255;
        int resultAlpha = Math.max(0, Math.min(255, Math.round(sourceAlpha * clamp(factor))));
        return (resultAlpha << 24) | (color & 0x00FFFFFF);
    }

    private static int themeColor(int color, int theme) {
        if (theme == 0) return color;
        int a = color & 0xFF000000;
        int r = (color >>> 16) & 255;
        int g = (color >>> 8) & 255;
        int b = color & 255;
        float[] hsb = java.awt.Color.RGBtoHSB(r, g, b, null);
        if (hsb[1] < .055F) return color;
        float[] hues = {.48F, .10F, .95F, .40F, .47F, .98F, .07F, .72F, .11F, .58F, .80F,
                .04F, .32F, .60F, .50F, .60F, .76F, .02F, .43F, .07F, .78F, .53F};
        int index = Math.max(0, Math.min(hues.length - 1, theme));
        float hue = (hues[index] + (hsb[0] - .46F) * .18F + 1.0F) % 1.0F;
        float saturation = hsb[1];
        float brightness = hsb[2];
        if (index == 14) saturation *= .18F;
        if (index == 15) {
            saturation *= .45F;
            brightness *= .58F;
        }
        int rgb = java.awt.Color.HSBtoRGB(hue, clamp(saturation), clamp(brightness));
        return a | (rgb & 0x00FFFFFF);
    }

    private void updateOverlayMetrics() {
        if (minecraft == null || minecraft.getWindow() == null) {
            overlayRenderScale = 1.0F;
            overlayViewportWidth = DESIGN_WIDTH;
            overlayViewportHeight = DESIGN_HEIGHT;
            return;
        }
        int framebufferWidth = Math.max(1, minecraft.getWindow().getWidth());
        int framebufferHeight = Math.max(1, minecraft.getWindow().getHeight());
        float preferred = PREFERRED_OVERLAY_SCALE * guiSizeVisual;
        float maxByWidth = framebufferWidth / (float) (LegacyGuiMetrics.MIN_WIDTH + LegacyGuiMetrics.SCREEN_MARGIN);
        float maxByHeight = framebufferHeight / (float) (LegacyGuiMetrics.MIN_HEIGHT + LegacyGuiMetrics.SCREEN_MARGIN);
        float overlayScale = Math.max(MIN_OVERLAY_SCALE, Math.min(preferred, Math.min(maxByWidth, maxByHeight)));
        overlayRenderScale = overlayScale / Math.max(1, minecraft.getWindow().getGuiScale());
        overlayViewportWidth = Math.max(1, (int) Math.floor(framebufferWidth / overlayScale));
        overlayViewportHeight = Math.max(1, (int) Math.floor(framebufferHeight / overlayScale));
    }

    private static String themeName(int theme) {
        return THEMES[Math.max(0, Math.min(THEMES.length - 1, theme))];
    }

    private static int opaque(int color) {
        return 0xFF000000 | (color & 0x00FFFFFF);
    }

    private float smoothScroll(String key, float target) {
        return motion.to(key, target, 14.0F);
    }

    private static float blurStrength(float normalizedRadius) {
        float raw = clamp(normalizedRadius) * 32.0F;
        if (raw <= 0.0F) return 0.0F;
        return clamp((float) (Math.log1p(raw) / Math.log1p(32.0F)));
    }

    private void playClick() {
        if (!clickSounds || minecraft == null || minecraft.getSoundManager() == null) return;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private static int mix(int a, int b, float t) {
        t = clamp(t);
        int aa = (a >>> 24) & 255, ar = (a >>> 16) & 255, ag = (a >>> 8) & 255, ab = a & 255;
        int ba = (b >>> 24) & 255, br = (b >>> 16) & 255, bg = (b >>> 8) & 255, bb = b & 255;
        return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16)
                | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
    }

    private static float clamp(float value) {
        return Math.max(0, Math.min(1, value));
    }

    private static String clip(String value, int max) {
        return value.length() <= max ? value : value.substring(0, Math.max(0, max - 3)) + "...";
    }

    private static boolean inside(double mouseX, double mouseY, double x, double y, double w, double h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private record Hit(String id, int x, int y, int w, int h) { }

    private record TextLayout(String value, float[] positions) { }
}
