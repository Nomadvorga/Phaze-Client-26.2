package vorga.phazeclient.gui26.mainmenu;

import com.mojang.realmsclient.RealmsMainScreen;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.render.PhazeCanvas;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 26.2 extraction-render port of the 1.21.4 Phaze title screen. */
public final class PhazeMainMenuScreen extends Screen {
    private static final int VIRTUAL_WIDTH = 462;
    private static final int VIRTUAL_HEIGHT = 300;
    private static final float BASE_SCALE = 1.0F / 1.4F;
    private static final String FOOTER_LEFT = "Phaze Client 26.2 (1.1)";
    private static final String FOOTER_RIGHT = "Not affiliated with Mojang or Microsoft. Do not distribute!";
    private static final int ICON_TINT = 0xFF9EA7BB;
    private static final String[] PANORAMAS = {
            "Vanilla", "Chateau", "Castle", "Post-Soviet Night", "Legacy", "Classic",
            "1.13", "1.15", "1.16", "1.17", "1.18", "1.19", "1.19 Night",
            "1.20 Trails & Tales", "1.20 Night", "1.21", "1.21.5 Spring to Life",
            "1.21.6 Chase the Skies", "1.21.9", "1.21.11 Mounts of Mayhem"
    };

    private final List<MenuButton> buttons = new ArrayList<>();
    private final Map<String, Float> hover = new HashMap<>();
    private float overlayScale = 1.0F;
    private float virtualWidth = VIRTUAL_WIDTH;
    private float virtualHeight = VIRTUAL_HEIGHT;
    private long lastFrameNs = System.nanoTime();
    private float smoothing = 1.0F;
    private float modalSmoothing = 1.0F;
    private boolean themeOpen;
    private boolean settingsOpen;
    private float themeProgress;
    private float settingsProgress;
    private String search = "";
    private boolean searchFocused;
    private float cardScroll;
    private float cardScrollTarget;
    private float panoramaVisual = panoramaSpeed() / 100.0F;
    private float fpsVisual = (guiFps() - 10) / 250.0F;
    private float scaleVisual = (menuGuiScale() - .9F) / 1.6F;
    private DragSlider dragging = DragSlider.NONE;

    public PhazeMainMenuScreen() {
        super(Component.literal("PhazeClient"));
    }

    public static boolean isEnabled() {
        return PhazeRuntime.globalBoolean("customMainMenu", true);
    }

    public static void setEnabled(boolean enabled) {
        PhazeRuntime.setGlobal("customMainMenu", enabled);
        PhazeRuntime.save();
    }

    @Override
    protected void init() {
        MenuOnlineCounter.start();
        minecraft.options.panoramaSpeed().set((double)panoramaSpeed() / 200.0D);
        MenuPanoramaManager.applyStored(selectedPanorama());
        rebuildLayout();
    }

    @Override
    protected void repositionElements() {
        rebuildLayout();
    }

    private void rebuildLayout() {
        updateMetrics();
        buttons.clear();
        float scale = menuScale();
        float sizeMul = 1.3F / 1.2F;
        float w = Math.max(96.0F, 320.0F * scale * sizeMul);
        float h = Math.max(12.0F, 36.0F * scale * sizeMul);
        float gap = Math.max(3.0F, 8.0F * scale);
        float x = virtualWidth * .5F - w * .5F;
        float y = virtualHeight * .5F - 72.0F * scale;
        add("single", "Singleplayer", "phaze:textures/menu/user.png", x, y, w, h, false,
                () -> minecraft.gui.setScreen(new SelectWorldScreen(this)));
        y += h + gap;
        add("multi", "Multiplayer", "phaze:textures/menu/users.png", x, y, w, h, false,
                () -> minecraft.gui.setScreen(new JoinMultiplayerScreen(this)));
        y += h + gap;
        add("quit", "Quit", "phaze:textures/menu/logout.png", x, y, w, h, true, minecraft::stop);

        boolean flashback = FabricLoader.getInstance().isModLoaded("flashback");
        boolean replay = FabricLoader.getInstance().isModLoaded("replaymod");
        boolean ias = FabricLoader.getInstance().isModLoaded("ias");
        boolean modMenu = FabricLoader.getInstance().isModLoaded("modmenu");
        int count = 2 + (flashback ? 1 : 0) + (replay ? 1 : 0) + (ias ? 1 : 0) + (modMenu ? 1 : 0);
        float size = Math.max(12.0F, 30.0F * scale * sizeMul);
        float dockGap = Math.max(6.0F, 8.0F * scale);
        float dockX = virtualWidth * .5F - (count * size + (count - 1) * dockGap) * .5F;
        float dockY = virtualHeight - 50.0F * scale;
        addIcon("settings", "phaze:textures/menu/settings.png", dockX, dockY, size,
                () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options, false)));
        dockX += size + dockGap;
        addIcon("realms", "phaze:textures/menu/gem_alt_filled.png", dockX, dockY, size,
                () -> minecraft.gui.setScreen(new RealmsMainScreen(this)));
        if (flashback) {
            dockX += size + dockGap;
            float finalDockX = dockX;
            addIcon("flashback", "phaze:textures/menu/flashback.png", finalDockX, dockY, size,
                    () -> openReflective("com.moulberry.flashback.screen.select_replay.SelectReplayScreen"));
        }
        if (replay) {
            dockX += size + dockGap;
            addIcon("replay", "phaze:textures/menu/replay_mod.png", dockX, dockY, size, this::openReplayMod);
        }
        if (ias) {
            dockX += size + dockGap;
            addIcon("ias", "phaze:textures/menu/account_switcher.png", dockX, dockY, size, this::openAccountSwitcher);
        }
        if (modMenu) {
            dockX += size + dockGap;
            addIcon("modmenu", "phaze:textures/menu/tab.png", dockX, dockY, size,
                    () -> openReflective("com.terraformersmc.modmenu.gui.ModsScreen"));
        }

        float inset = Math.max(8.0F, 10.0F * scale);
        addTopIcon("theme", "phaze:textures/menu/paintbrush.png", virtualWidth - inset - size * 2.0F - gap, inset, size,
                () -> setThemeOpen(!themeOpen));
        addTopIcon("vanilla", "phaze:textures/menu/vanilla_main_menu.png", virtualWidth - inset - size, inset, size,
                this::switchToVanilla);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        vorga.phazeclient.gui26.LegacyPalette.apply(PhazeRuntime.themeIndex());
        updateMetrics();
        updateTiming();
        extractPanorama(graphics, delta);
        graphics.blurBeforeThisStratum();
        graphics.fill(0, 0, width, height, 0x69000000);

        float mx = mouseX / overlayScale;
        float my = mouseY / overlayScale;
        graphics.pose().pushMatrix();
        graphics.pose().scale(overlayScale, overlayScale);
        PhazeCanvas canvas = new PhazeCanvas(graphics);

        canvas.text(MenuOnlineCounter.text(), 7.3F, 10.0F, 8.0F, 0xFF9EA7BB);
        if (themeOpen || themeProgress > .002F) {
            themeProgress = animate(themeProgress, themeOpen ? 1.0F : 0.0F, true);
            renderThemeSelector(graphics, canvas, mx, my, ease(themeProgress));
        } else {
            renderButtons(canvas, mx, my);
            renderAccount(canvas);
            renderFooter(canvas);
        }
        graphics.pose().popMatrix();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        // The panorama is submitted explicitly before Phaze's overlay.
    }

    private void renderButtons(PhazeCanvas canvas, float mx, float my) {
        for (MenuButton b : buttons) {
            boolean over = inside(mx, my, b.x, b.y, b.w, b.h);
            float a = animate(hover.getOrDefault(b.id, 0.0F), over ? 1.0F : 0.0F, false);
            hover.put(b.id, a);
            boolean top = b.style == Style.TOP;
            int outline = top ? mix(0xFF0A1020, 0xFF101828, a)
                    : b.danger ? mix(0xA86A2530, 0xB4772A36, a) : 0xA627324A;
            int fill = top ? mix(0xFF090F1C, 0xFF101827, a)
                    : b.danger ? mix(0xFF2A0C13, 0xFF351018, a) : 0xFF090F1C;
            canvas.roundedRect(b.x, b.y, b.w, b.h, 5.4F, 1.0F, fill);
            canvas.roundedOutline(b.x, b.y, b.w, b.h, 5.4F, top ? .5F : .65F, outline);
            if (a > .002F) {
                int overlay = ((int)(a * (b.danger ? 14 : top ? 10 : 26)) << 24) | (b.danger ? 0xC14A61 : 0xFFFFFF);
                canvas.roundedRect(b.x, b.y, b.w, b.h, 5.4F, 1.0F, overlay);
            }
            float contentScale = menuGuiScale();
            float textSize = (b.label.isEmpty() ? 8.6F : 10.6F) / 1.3F * contentScale;
            float iconH = (b.label.isEmpty() ? 8.0F : 10.0F) * b.iconScale * contentScale;
            float iconW = iconH * canvas.iconAspect(b.icon);
            float gap = b.label.isEmpty() ? 0.0F : 6.0F * contentScale;
            float textW = canvas.boldWidth(b.label, textSize);
            float contentW = iconW + gap + textW;
            float ix = b.x + (b.w - contentW) * .5F;
            float iy = b.y + (b.h - iconH) * .5F;
            if (b.label.isEmpty()) ix = b.x + (b.w - iconW) * .5F;
            int buttonIconColor = mix(0xFF8D94A6, 0xFFADB5C6, a);
            canvas.icon(b.icon, ix, iy, iconW, iconH, buttonIconColor);
            if (!b.label.isEmpty()) {
                canvas.bold(b.label, textSize, ix + iconW + gap,
                        b.y + (b.h - textSize) * .5F + .05F,
                        mix(0xFFA4A8B3, 0xFFBABFCA, a));
            }
            if (over && b.label.isEmpty()) renderTooltip(canvas, b, 1.0F);
        }
    }

    private void renderTooltip(PhazeCanvas canvas, MenuButton button, float hoverProgress) {
        switch (button.id) {
            case "settings" -> renderTwoLineTooltip(canvas, button, "Minecraft Settings",
                    "Minecraft", "phaze:textures/menu/cube.png", 140.0F, false, hoverProgress);
            case "realms" -> renderTwoLineTooltip(canvas, button, "Minecraft Realms",
                    "Minecraft", "phaze:textures/menu/cube.png", 136.0F, false, hoverProgress);
            case "flashback" -> renderTwoLineTooltip(canvas, button, "Flashback Mod",
                    "External", "phaze:textures/menu/arrow_external_bold.png", 116.0F, true, hoverProgress);
            case "replay" -> renderTwoLineTooltip(canvas, button, "Replay Mod",
                    "External", "phaze:textures/menu/arrow_external_bold.png", 116.0F, true, hoverProgress);
            case "ias" -> renderTwoLineTooltip(canvas, button, "In-Game Account Switcher",
                    "External", "phaze:textures/menu/arrow_external_bold.png", 116.0F, true, hoverProgress);
            case "modmenu" -> renderTwoLineTooltip(canvas, button, "Fabric Mod Menu",
                    "External", "phaze:textures/menu/arrow_external_bold.png", 116.0F, true, hoverProgress);
            case "theme" -> renderThemeTooltip(canvas, button, hoverProgress);
            // The 1.21.4 vanilla-return action intentionally has no tooltip.
            default -> { }
        }
    }

    private void renderTwoLineTooltip(PhazeCanvas canvas, MenuButton button, String title,
                                      String source, String sourceIcon, float minimumWidth,
                                      boolean external, float progress) {
        float scale = menuScale();
        float titleSize = 9.6F * scale;
        float sourceSize = 8.6F * scale;
        float sourceIconSize = (external ? 12.5F / (1.3F * 1.15F) : 9.0F) * scale;
        float contentWidth = Math.max(canvas.boldWidth(title, titleSize),
                canvas.width(source, sourceSize) + sourceIconSize + 4.0F * scale);
        float width = Math.max(minimumWidth * scale, contentWidth + 20.0F * scale);
        float height = 40.0F * scale;
        float x = button.x + (button.w - width) * 0.5F;
        float y = button.y - height - 6.0F * scale;

        canvas.roundedRect(x, y, width, height, 6.0F * scale, 1.1F,
                alpha(0xFF0A1020, progress));
        canvas.roundedOutline(x, y, width, height, 6.0F * scale, 0.55F,
                alpha(0x8F27324A, progress));
        canvas.bold(title, titleSize, x + 8.0F * scale, y + 8.0F * scale,
                alpha(ICON_TINT, progress));

        float lineX = x + 8.0F * scale;
        float lineY = y + 22.0F * scale;
        float iconY = lineY + (external ? -1.0F * scale : 0.0F);
        canvas.icon(sourceIcon, lineX, iconY, sourceIconSize, sourceIconSize,
                alpha(ICON_TINT, progress));
        canvas.text(source, sourceSize, lineX + sourceIconSize + 4.0F * scale, lineY,
                alpha(ICON_TINT, progress));
    }

    private void renderThemeTooltip(PhazeCanvas canvas, MenuButton button, float progress) {
        float scale = menuScale();
        String title = "Theme Selector";
        float textSize = 9.6F * scale;
        float height = 30.0F * scale;
        float width = Math.max(84.0F * scale, canvas.boldWidth(title, textSize) + 18.0F * scale);
        float x = Math.max(6.0F * scale, button.x - width - 6.0F * scale);
        float y = button.y + (button.h - height) * 0.5F;
        canvas.roundedRect(x, y, width, height, 6.0F * scale, 1.1F,
                alpha(0xFF0A1020, progress));
        canvas.roundedOutline(x, y, width, height, 6.0F * scale, 0.55F,
                alpha(0x8F27324A, progress));
        canvas.bold(title, textSize, x + 9.0F * scale,
                canvas.centeredTextY(title, textSize, y, height), alpha(ICON_TINT, progress));
    }

    private void renderAccount(PhazeCanvas canvas) {
        if (!FabricLoader.getInstance().isModLoaded("ias") || minecraft.getUser() == null) return;
        MenuButton quit = find("quit");
        if (quit == null) return;
        String value = "Current Account: " + minecraft.getUser().getName();
        float size = 7.15F * menuGuiScale();
        canvas.text(value, size, quit.x + (quit.w - canvas.width(value, size)) * .5F,
                quit.y + quit.h + 8.6F * menuScale(), 0xFFCC8888);
    }

    private void renderFooter(PhazeCanvas canvas) {
        float size = 12.0F * menuScale();
        float rowY = virtualHeight - size - 5.0F;
        float leftY = canvas.centeredTextY(FOOTER_LEFT, size, rowY, size);
        float rightY = canvas.centeredTextY(FOOTER_RIGHT, size, rowY, size);
        int color = alpha(0xFF9EA7BB, 0.5F);
        canvas.text(FOOTER_LEFT, size, 7.0F, leftY, color);
        canvas.text(FOOTER_RIGHT, size,
                Math.max(7.0F, virtualWidth - 7.0F - canvas.width(FOOTER_RIGHT, size)), rightY, color);
    }

    private void renderThemeSelector(GuiGraphicsExtractor graphics, PhazeCanvas canvas, float mx, float my, float progress) {
        canvas.roundedRect(0, 0, virtualWidth, virtualHeight, 0, 1, alpha(0x96000000, progress));
        ThemeLayout l = themeLayout();
        graphics.pose().pushMatrix();
        graphics.pose().translate(0, (1.0F - progress) * 20.0F * l.scale);
        canvas.roundedRect(l.x, l.y, l.w, l.h, 10, 1, alpha(0xFF11161F, progress));
        canvas.roundedOutline(l.x, l.y, l.w, l.h, 10, .55F, alpha(0xFF212838, progress));
        canvas.bold("Select Theme", 14.0F * l.scale, l.x + 12 * l.scale, l.y + 12 * l.scale, alpha(0xFFF6F8FE, progress));

        actionIcon(canvas, "theme.settings", "phaze:textures/menu/settings.png", l.settingsX, l.actionY, l.actionSize,
                inside(mx, my, l.settingsX, l.actionY, l.actionSize, l.actionSize), progress);
        actionIcon(canvas, "theme.close", "phaze:textures/menu/cross.png", l.closeX, l.actionY, l.actionSize,
                inside(mx, my, l.closeX, l.actionY, l.actionSize, l.actionSize), progress);

        boolean searchOver = inside(mx, my, l.searchX, l.searchY, l.searchW, l.searchH);
        float searchHover = animate(hover.getOrDefault("theme.search.hover", 0.0F), searchOver ? 1.0F : 0.0F, false);
        float searchFocus = animate(hover.getOrDefault("theme.search.focus", 0.0F), searchFocused ? 1.0F : 0.0F, false);
        hover.put("theme.search.hover", searchHover);
        hover.put("theme.search.focus", searchFocus);
        int searchFill = mix(mix(0xFF232734, 0xFF282D3B, searchHover), 0xFF292F3E, searchFocus);
        int searchOutline = mix(mix(0xFF2B3343, 0xFF364256, searchHover), 0xFF4D617F, searchFocus);
        canvas.roundedRect(l.searchX, l.searchY, l.searchW, l.searchH, 6, 1, alpha(searchFill, progress));
        canvas.roundedOutline(l.searchX, l.searchY, l.searchW, l.searchH, 6, .5F,
                alpha(searchOutline, progress));
        String shown = search.isEmpty() && !searchFocused ? "Search..." : search;
        canvas.text(shown, 8.7F * l.scale, l.searchX + 12 * l.scale, l.searchY + 7.0F * l.scale,
                alpha(search.isEmpty() && !searchFocused
                        ? mix(0xFF9099AD, 0xFFABB4C7, searchHover) : 0xFFE6ECFA, progress));

        List<String> names = visiblePanoramas();
        canvas.bold("Themes (" + names.size() + ")", 9.4F * l.scale, l.x + 12 * l.scale, l.sectionY, alpha(0xFFE5EAF7, progress));
        String hint = "Drop .zip or use Phaze/Panoramas";
        float hintSize = 7.0F * l.scale;
        canvas.text(hint, hintSize, l.x + l.w - 15 * l.scale - canvas.width(hint, hintSize), l.sectionY + .5F,
                alpha(0xFF7E8799, progress));
        renderCards(graphics, canvas, l, names, mx, my, progress);

        String active = selectedPanorama();
        float footerSize = 11.5F * l.scale;
        float footerTextY = l.y + l.h - 21 * l.scale;
        canvas.text("Active: " + active, footerSize, l.x + 12 * l.scale, footerTextY, alpha(0xFFE5EAF7, progress));
        String resetLabel = "Reset to default";
        float resetRowY = l.y + l.h - 24 * l.scale;
        float resetRowH = 20 * l.scale;
        float resetTextSize = 11.35F * l.scale;
        float resetIconSize = 18 * l.scale;
        float resetIconX = l.x + l.w - 113 * l.scale - resetIconSize * 0.5F;
        float resetTextY = footerTextY;
        float resetIconY = canvas.iconYForText(resetLabel, resetTextSize, resetTextY, resetIconSize);
        boolean resetOver = inside(mx, my, l.x + l.w - 121 * l.scale, resetRowY, 109 * l.scale, resetRowH);
        float resetHover = animate(hover.getOrDefault("theme.reset", 0.0F), resetOver ? 1.0F : 0.0F, false);
        hover.put("theme.reset", resetHover);
        canvas.icon("minecraft:textures/reset.png", resetIconX, resetIconY,
                resetIconSize, resetIconSize, alpha(mix(ICON_TINT, 0xFFFFFFFF, resetHover), progress));
        canvas.text(resetLabel, resetTextSize, l.x + l.w - 101 * l.scale, resetTextY,
                alpha(mix(0xFFCBD4E6, 0xFFFFFFFF, resetHover), progress));
        graphics.pose().popMatrix();

        if (settingsOpen || settingsProgress > .002F) {
            settingsProgress = animate(settingsProgress, settingsOpen ? 1.0F : 0.0F, true);
            renderThemeSettings(canvas, l, mx, my, ease(settingsProgress));
        }
    }

    private void renderCards(GuiGraphicsExtractor graphics, PhazeCanvas canvas, ThemeLayout l, List<String> names, float mx, float my, float alpha) {
        int rows = (names.size() + 3) / 4;
        float contentH = rows * l.cardH + Math.max(0, rows - 1) * l.gap;
        float max = Math.max(0, contentH - l.viewportH);
        cardScrollTarget = clamp(cardScrollTarget, 0, max);
        cardScroll = animate(cardScroll, cardScrollTarget, false);
        // Two scissors, because two renderers draw a card. Phaze elements carry
        // their own rectangle, while the thumbnail goes through the vanilla
        // pipeline and only honours the scissor stack. Without the second one
        // the images spilled past the panel and over the footer.
        float clipX = l.x + 8 * l.scale;
        float clipW = l.w - 16 * l.scale;
        canvas.clip(clipX, l.cardsY, clipW, l.viewportH);
        graphics.enableScissor(Math.round(clipX), Math.round(l.cardsY),
                Math.round(clipX + clipW), Math.round(l.cardsY + l.viewportH));
        String selected = selectedPanorama();
        for (int i = 0; i < names.size(); i++) {
            int row = i / 4;
            int col = i % 4;
            int inRow = Math.min(4, names.size() - row * 4);
            float rowW = inRow * l.cardW + Math.max(0, inRow - 1) * l.gap;
            float x = l.x + (l.w - rowW) * .5F + col * (l.cardW + l.gap);
            float y = l.cardsY + row * (l.cardH + l.gap) - cardScroll;
            if (y + l.cardH < l.cardsY || y > l.cardsY + l.viewportH) continue;
            String name = names.get(i);
            boolean over = inside(mx, my, x, y, l.cardW, l.cardH);
            float h = animate(hover.getOrDefault("card:" + name, 0.0F), over ? 1 : 0, false);
            hover.put("card:" + name, h);
            boolean active = name.equals(selected);
            canvas.roundedGradient(x, y, l.cardW, l.previewH, 7,
                    alpha(mix(0xFF344761, 0xFF4B6588, h), alpha),
                    alpha(mix(0xFF151D2B, 0xFF202A3B, h), alpha),
                    alpha(mix(0xFF1A2435, 0xFF29354A, h), alpha),
                    alpha(mix(0xFF526C8F, 0xFF6787B2, h), alpha));
            MenuPanoramaManager.Preview preview = MenuPanoramaManager.preview(name);
            if (preview != null) {
                // The Phaze state samples the complete panorama face, applies
                // modal alpha and clips the pixels analytically at the same
                // radius as the card instead of leaving square blit corners.
                canvas.roundedTexture(preview.id(), x + 1, y + 1,
                        l.cardW - 2, l.previewH - 2, 6.0F, alpha);
            }
            canvas.roundedOutline(x, y, l.cardW, l.previewH, 7, active ? 1.15F : .55F,
                    alpha(active ? 0xFF1F7E5A : 0xFF343C4F, alpha));
            if (MenuPanoramaManager.needsDownload(name)) {
                canvas.roundedRect(x + 1, y + 1, l.cardW - 2, l.previewH - 2, 6, 1,
                        alpha(0x4D000000, alpha));
                boolean downloading = MenuPanoramaManager.isDownloading(name);
                float download = animate(hover.getOrDefault("download:" + name, 0.0F),
                        downloading ? MenuPanoramaManager.downloadProgress(name) : 0.0F, false);
                hover.put("download:" + name, download);
                if (downloading) {
                    float barX = x + 8 * l.scale;
                    float barY = y + l.previewH - 12 * l.scale;
                    float barW = l.cardW - 16 * l.scale;
                    float barH = 3 * l.scale;
                    canvas.roundedRect(barX, barY, barW, barH, barH * .5F, 1,
                            alpha(0x7A071017, alpha));
                    if (download > 0.0001F) {
                        canvas.roundedRect(barX, barY, Math.max(1.0F, barW * download), barH,
                                barH * .5F, 1, alpha(0xFF28D778, alpha));
                    }
                    String percent = Math.round(download * 100.0F) + "%";
                    float percentSize = 7 * l.scale;
                    canvas.bold(percent, percentSize,
                            x + l.cardW - canvas.boldWidth(percent, percentSize) - 7 * l.scale,
                            y + 7 * l.scale, alpha(0xFFFFFFFF, alpha));
                } else {
                    float downloadIconSize = 32.0F * l.scale;
                    canvas.icon("phaze:textures/menu/arrow_download.png",
                            x + (l.cardW - downloadIconSize) * .5F,
                            y + (l.previewH - downloadIconSize) * .5F,
                            downloadIconSize, downloadIconSize,
                            alpha(0xFFE5EAF7, alpha));
                }
            }
            int previewHoverAlpha = Math.round(h * 28.0F * alpha);
            if (previewHoverAlpha > 0) {
                canvas.roundedRect(x + 1, y + 1, l.cardW - 2, l.previewH - 2,
                        6.0F, 1.0F, (previewHoverAlpha << 24) | 0x00FFFFFF);
            }
            if (MenuPanoramaManager.isCustom(name)) {
                canvas.roundedRect(x + l.cardW - 13*l.scale, y + 2*l.scale, 11*l.scale, 11*l.scale,
                        4*l.scale, 1, alpha(0xB411161F, alpha));
                canvas.icon("phaze:textures/menu/cross.png", x + l.cardW - 10.5F*l.scale, y + 4.5F*l.scale,
                        6*l.scale, 6*l.scale, alpha(0xFFE5EAF7, alpha));
            }
            float ts = 7.2F * l.scale;
            String shortName = fit(canvas, name, ts, l.cardW - 4 * l.scale);
            canvas.text(shortName, ts, x + (l.cardW - canvas.width(shortName, ts)) * .5F,
                    y + l.previewH + 6 * l.scale,
                    alpha(active ? 0xFFFFFFFF : mix(0xFFB6BED0, 0xFFF2F5FC, h), alpha));
        }
        graphics.disableScissor();
        canvas.unclip();
    }

    private void renderThemeSettings(PhazeCanvas canvas, ThemeLayout parent, float mx, float my, float progress) {
        canvas.roundedRect(parent.x, parent.y, parent.w, parent.h, 10, 1, alpha(0x42000000, progress));
        SettingsLayout l = settingsLayout(parent);
        canvas.roundedRect(l.x, l.y, l.w, l.h, 10, 1, alpha(0xFF11161F, progress));
        canvas.roundedOutline(l.x, l.y, l.w, l.h, 10, .55F, alpha(0xFF2A3345, progress));
        canvas.bold("Theme Settings", 12 * l.scale, l.x + 14 * l.scale, l.y + 12 * l.scale, alpha(0xFFF6F8FE, progress));
        actionIcon(canvas, "settings.close", "phaze:textures/menu/cross.png", l.closeX, l.closeY, l.closeSize,
                inside(mx, my, l.closeX, l.closeY, l.closeSize, l.closeSize), progress);
        panoramaVisual = animate(panoramaVisual, panoramaSpeed() / 100.0F, false);
        fpsVisual = animate(fpsVisual, (guiFps() - 10) / 250.0F, false);
        scaleVisual = animate(scaleVisual, (menuGuiScale() - .9F) / 1.6F, false);
        slider(canvas, l, "Rotating Panorama Speed", "Default: 10%", Math.round(panoramaSpeed()) + "%", l.panoY,
                panoramaVisual, progress);
        slider(canvas, l, "GUI Scale", "Scales the entire Phaze GUI", String.format(Locale.ROOT, "%.1fx", menuGuiScale()), l.fpsY,
                scaleVisual, progress);
        slider(canvas, l, "Menu FPS Limit", "Applies to Main Menu, Mod Menu, Sodium and other screens", guiFps() + " FPS", l.scaleY,
                fpsVisual, progress);
    }

    private void slider(PhazeCanvas canvas, SettingsLayout l, String label, String subtitle, String value, float y, float p, float alpha) {
        canvas.text(label, 9.2F * l.scale, l.x + 14 * l.scale, y, alpha(0xFFE5EAF7, alpha));
        float vs = 9.2F * l.scale;
        canvas.text(value, vs, l.x + l.w - 14 * l.scale - canvas.width(value, vs), y, alpha(0xFFB6BED0, alpha));
        float trackY = y + 16 * l.scale;
        canvas.roundedRect(l.trackX, trackY, l.trackW, 7 * l.scale, 3.5F * l.scale, 1, alpha(0xFF242B39, alpha));
        canvas.roundedRect(l.trackX, trackY, l.trackW * clamp(p, 0, 1), 7 * l.scale, 3.5F * l.scale, 1, alpha(0xFF2D9A76, alpha));
        canvas.circle(l.trackX + l.trackW * clamp(p, 0, 1) - 4.5F * l.scale, trackY - 1 * l.scale,
                9 * l.scale, alpha(0xFFE8F6F1, alpha));
        canvas.text(subtitle, 7.9F * l.scale, l.trackX, trackY + 13 * l.scale, alpha(0xFF8E99AF, alpha));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return true;
        updateMetrics();
        float mx = (float) event.x() / overlayScale;
        float my = (float) event.y() / overlayScale;
        if (themeOpen) return clickTheme(mx, my);
        for (MenuButton button : buttons) {
            if (inside(mx, my, button.x, button.y, button.w, button.h)) {
                clickSound();
                button.action.run();
                return true;
            }
        }
        return true;
    }

    private boolean clickTheme(float mx, float my) {
        ThemeLayout l = themeLayout();
        if (settingsOpen) {
            SettingsLayout s = settingsLayout(l);
            if (inside(mx, my, s.closeX, s.closeY, s.closeSize, s.closeSize)
                    || !inside(mx, my, s.x, s.y, s.w, s.h)) {
                settingsOpen = false;
                clickSound();
                return true;
            }
            DragSlider hit = sliderAt(s, mx, my);
            if (hit != DragSlider.NONE) {
                dragging = hit;
                updateSlider(s, hit, mx);
                clickSound();
            }
            return true;
        }
        if (inside(mx, my, l.settingsX, l.actionY, l.actionSize, l.actionSize)) {
            settingsOpen = true;
            clickSound();
            return true;
        }
        if (inside(mx, my, l.closeX, l.actionY, l.actionSize, l.actionSize)
                || !inside(mx, my, l.x, l.y, l.w, l.h)) {
            setThemeOpen(false);
            clickSound();
            return true;
        }
        searchFocused = inside(mx, my, l.searchX, l.searchY, l.searchW, l.searchH);
        if (searchFocused) return true;
        if (inside(mx, my, l.x + l.w - 121 * l.scale, l.y + l.h - 24 * l.scale, 109 * l.scale, 20 * l.scale)) {
            selectPanorama("Vanilla");
            clickSound();
            return true;
        }
        List<String> names = visiblePanoramas();
        for (int i = 0; i < names.size(); i++) {
            int row = i / 4, col = i % 4;
            int inRow = Math.min(4, names.size() - row * 4);
            float rowW = inRow * l.cardW + Math.max(0, inRow - 1) * l.gap;
            float x = l.x + (l.w - rowW) * .5F + col * (l.cardW + l.gap);
            float y = l.cardsY + row * (l.cardH + l.gap) - cardScroll;
            if (MenuPanoramaManager.isCustom(names.get(i))
                    && inside(mx, my, x + l.cardW - 15*l.scale, y, 15*l.scale, 15*l.scale)) {
                String name = names.get(i);
                if (MenuPanoramaManager.deleteCustom(name) && name.equals(selectedPanorama())) selectPanorama("Vanilla");
                clickSound();
                return true;
            }
            if (inside(mx, my, x, y, l.cardW, l.cardH) && inside(mx, my, l.x, l.cardsY, l.w, l.viewportH)) {
                selectPanorama(names.get(i));
                clickSound();
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = DragSlider.NONE;
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (settingsOpen && dragging != DragSlider.NONE) {
            updateMetrics();
            updateSlider(settingsLayout(themeLayout()), dragging, (float) event.x() / overlayScale);
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (themeOpen && !settingsOpen) {
            ThemeLayout l = themeLayout();
            float mx = (float) mouseX / overlayScale;
            float my = (float) mouseY / overlayScale;
            if (inside(mx, my, l.x, l.cardsY, l.w, l.viewportH)) cardScrollTarget -= (float) scrollY * 28 * l.scale;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!themeOpen) return super.keyPressed(event);
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            if (settingsOpen) settingsOpen = false; else setThemeOpen(false);
            clickSound();
            return true;
        }
        if (searchFocused && !settingsOpen) {
            if ((event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0 && event.key() == GLFW.GLFW_KEY_A) {
                search = "";
                return true;
            }
            if ((event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0 && event.key() == GLFW.GLFW_KEY_V) {
                search = sanitize(search + minecraft.keyboardHandler.getClipboard());
                cardScrollTarget = 0;
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) search = search.substring(0, search.length() - 1);
            if (event.key() == GLFW.GLFW_KEY_DELETE) search = "";
            return true;
        }
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (themeOpen && searchFocused && !settingsOpen && event.isAllowedChatCharacter()) {
            search = sanitize(search + event.codepointAsString());
            cardScrollTarget = 0;
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public void onFilesDrop(List<java.nio.file.Path> paths) {
        if (!themeOpen || settingsOpen || paths == null) {
            super.onFilesDrop(paths);
            return;
        }
        for (java.nio.file.Path path : paths) {
            MenuPanoramaManager.importArchive(path, name -> {
                PhazeRuntime.setGlobal("menuPanoramaName", name);
                search = "";
                cardScroll = cardScrollTarget = 0;
            });
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    private void updateMetrics() {
        if (minecraft == null || minecraft.getWindow() == null) return;
        var window = minecraft.getWindow();
        float physical = Math.max(1.0F, Math.min(2.0F,
                Math.min(window.getWidth() / (float) VIRTUAL_WIDTH, window.getHeight() / (float) VIRTUAL_HEIGHT)));
        overlayScale = physical / Math.max(1, window.getGuiScale());
        virtualWidth = window.getWidth() / physical;
        virtualHeight = window.getHeight() / physical;
    }

    private void updateTiming() {
        long now = System.nanoTime();
        float dt = Math.min(.05F, Math.max(0, (now - lastFrameNs) / 1_000_000_000.0F));
        lastFrameNs = now;
        smoothing = 1.0F - (float)Math.exp(-dt * 14.0F);
        modalSmoothing = 1.0F - (float)Math.exp(-dt * 18.0F);
    }

    private float animate(float value, float target, boolean modal) {
        float next = value + (target - value) * (modal ? modalSmoothing : smoothing);
        return Math.abs(target - next) < .001F ? target : next;
    }

    private void setThemeOpen(boolean open) {
        themeOpen = open;
        if (open) {
            themeProgress = 0;
            cardScroll = cardScrollTarget = 0;
        } else {
            themeProgress = 0;
            settingsOpen = false;
            settingsProgress = 0;
            searchFocused = false;
            dragging = DragSlider.NONE;
        }
    }

    private void switchToVanilla() {
        // A custom archive is registered at the title-screen cubemap location.
        // Restore Minecraft's resource-backed cubemap before constructing the
        // vanilla screen so its panorama never inherits the selected theme.
        MenuPanoramaManager.applyVanilla();
        setEnabled(false);
        minecraft.gui.setScreen(new TitleScreen(false));
    }

    private void add(String id, String label, String icon, float x, float y, float w, float h, boolean danger, Runnable action) {
        buttons.add(new MenuButton(id, label, icon, x, y, w, h, danger, Style.DEFAULT, 1.0F, action));
    }

    private void addIcon(String id, String icon, float x, float y, float size, Runnable action) {
        buttons.add(new MenuButton(id, "", icon, x, y, size, size, false, Style.DEFAULT,
                id.equals("ias") ? 2.84F : 1.7F, action));
    }

    private void addTopIcon(String id, String icon, float x, float y, float size, Runnable action) {
        buttons.add(new MenuButton(id, "", icon, x, y, size, size, false, Style.TOP,
                id.equals("vanilla") ? 2.96F : 1.7F, action));
    }

    private void actionIcon(PhazeCanvas canvas, String key, String icon, float x, float y, float size, boolean over, float alpha) {
        float h = animate(hover.getOrDefault("action." + key, 0.0F), over ? 1.0F : 0.0F, false);
        hover.put("action." + key, h);
        float iconSize = size * (key.endsWith("close") ? 1.2F : 1.0F);
        float iconX = x + (size - iconSize) * 0.5F;
        float iconY = y + (size - iconSize) * 0.5F;
        canvas.icon(icon, iconX, iconY, iconSize, iconSize,
                alpha(mix(ICON_TINT, 0xFFFFFFFF, h), alpha));
    }

    private boolean openReflective(String className) {
        try {
            Class<?> type = Class.forName(className);
            Constructor<?> ctor = type.getConstructor(Screen.class);
            minecraft.gui.setScreen((Screen)ctor.newInstance(this));
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void openReplayMod() {
        try {
            Class<?> replay = Class.forName("com.replaymod.replay.ReplayModReplay");
            Object instance = replay.getField("instance").get(null);
            if (instance == null) return;
            Class<?> viewer = Class.forName("com.replaymod.replay.gui.screen.GuiReplayViewer");
            Object screen = viewer.getConstructor(replay).newInstance(instance);
            try {
                viewer.getMethod("display").invoke(screen);
            } catch (Throwable ignored) {
                minecraft.gui.setScreen((Screen)viewer.getMethod("toMinecraft").invoke(screen));
            }
        } catch (Throwable ignored) {
        }
    }

    private void openAccountSwitcher() {
        for (String name : new String[]{"ru.vidtu.ias.screen.AccountScreen", "ru.vidtu.ias.screen.AccountManagerScreen"}) {
            if (openReflective(name)) return;
        }
    }

    private void updateSlider(SettingsLayout l, DragSlider slider, float mouseX) {
        float p = clamp((mouseX - l.trackX) / l.trackW, 0, 1);
        switch (slider) {
            case PANORAMA -> {
                double speed = Math.round(p * 100);
                PhazeRuntime.setGlobal("menuPanoramaSpeed", speed);
                minecraft.options.panoramaSpeed().set(speed / 200.0D);
            }
            case FPS -> PhazeRuntime.setGlobal("menuFps", (double)(10 + Math.round(p * 250)));
            case SCALE -> {
                float scale = Math.round((.9F + p * 1.6F) * 10) / 10.0F;
                PhazeRuntime.setGlobal("menuScale", (double)scale);
                rebuildLayout();
            }
            default -> { }
        }
    }

    private DragSlider sliderAt(SettingsLayout l, float mx, float my) {
        if (inside(mx, my, l.trackX, l.panoY + 12*l.scale, l.trackW, 16*l.scale)) return DragSlider.PANORAMA;
        if (inside(mx, my, l.trackX, l.fpsY + 12*l.scale, l.trackW, 16*l.scale)) return DragSlider.SCALE;
        if (inside(mx, my, l.trackX, l.scaleY + 12*l.scale, l.trackW, 16*l.scale)) return DragSlider.FPS;
        return DragSlider.NONE;
    }

    private ThemeLayout themeLayout() {
        float s = menuScale();
        float w = Math.min(virtualWidth - 26*s, 418*s);
        float h = Math.min(virtualHeight - 28*s, 280*s);
        w = Math.min(Math.max(320*s, w), virtualWidth - 12*s);
        h = Math.min(Math.max(210*s, h), virtualHeight - 12*s);
        float x = (virtualWidth - w) * .5F, y = (virtualHeight - h) * .5F;
        float action = 18*s, actionY = y + 9*s, closeX = x + w - action - 10*s;
        float settingsX = closeX - action - 6*s;
        float searchX = x + 12*s, searchY = y + 34*s, searchW = w - 24*s, searchH = 22*s;
        float section = searchY + searchH + 12*s;
        float gap = 9*s, cardW = (w - 24*s - 3*gap) / 4, previewH = cardW;
        float cardH = previewH + 18*s, cardsY = section + 13*s;
        // The footer block starts at the reset button, not at the panel edge,
        // and the list has to stop above it. The old floor of one full card
        // could push the viewport straight through the footer on a short panel.
        float footerTop = y + h - 33*s;
        float viewport = Math.max(0, footerTop - cardsY);
        return new ThemeLayout(s,x,y,w,h,settingsX,closeX,actionY,action,searchX,searchY,searchW,searchH,
                section,cardsY,gap,cardW,previewH,cardH,viewport);
    }

    private SettingsLayout settingsLayout(ThemeLayout p) {
        float s=p.scale,w=Math.min(p.w-28*s,282*s),h=Math.min(p.h-18*s,190*s);
        float x=p.x+(p.w-w)*.5F,y=p.y+(p.h-h)*.5F;
        float close=18*s;
        return new SettingsLayout(s,x,y,w,h,x+w-close-10*s,y+10*s,close,x+14*s,w-28*s,
                y+36*s,y+87*s,y+138*s);
    }

    private List<String> visiblePanoramas() {
        String query = search.toLowerCase(Locale.ROOT).trim();
        List<String> result = new ArrayList<>();
        for (String name : PANORAMAS) if (query.isEmpty() || name.toLowerCase(Locale.ROOT).contains(query)) result.add(name);
        for (String name : MenuPanoramaManager.customNames())
            if (query.isEmpty() || name.toLowerCase(Locale.ROOT).contains(query)) result.add(name);
        return result;
    }

    private String selectedPanorama() {
        String stored = PhazeRuntime.globalText("menuPanoramaName", "");
        if (!stored.isBlank()) return stored;
        int i = (int)Math.round(PhazeRuntime.globalNumber("menuPanorama", 0));
        return PANORAMAS[Math.max(0, Math.min(PANORAMAS.length - 1, i))];
    }

    private void selectPanorama(String name) {
        for (int i=0;i<PANORAMAS.length;i++) if (PANORAMAS[i].equals(name)) {
            int index = i;
            MenuPanoramaManager.activate(name, () -> {
                PhazeRuntime.setGlobal("menuPanorama", (double)index);
                PhazeRuntime.setGlobal("menuPanoramaName", name);
            });
            return;
        }
        MenuPanoramaManager.activate(name, () -> PhazeRuntime.setGlobal("menuPanoramaName", name));
    }

    private float panoramaSpeed() { return (float)PhazeRuntime.globalNumber("menuPanoramaSpeed", 10); }
    private int guiFps() { return (int)Math.round(PhazeRuntime.globalNumber("menuFps", 60)); }
    private float menuGuiScale() { return (float)PhazeRuntime.globalNumber("menuScale", 1.0); }
    private float menuScale() { return BASE_SCALE * menuGuiScale(); }

    private MenuButton find(String id) { for (MenuButton b:buttons) if (b.id.equals(id)) return b; return null; }
    private void clickSound() { if (PhazeRuntime.globalBoolean("sounds", true)) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1)); }
    private static boolean inside(float mx,float my,float x,float y,float w,float h){return mx>=x&&mx<=x+w&&my>=y&&my<=y+h;}
    private static float clamp(float v,float a,float b){return Math.max(a,Math.min(b,v));}
    private static float ease(float v){float t=clamp(v,0,1);return 1-(1-t)*(1-t)*(1-t);}
    private static int alpha(int c,float a){return (c&0x00FFFFFF)|((int)(((c>>>24)&255)*clamp(a,0,1))<<24);}
    private static int mix(int a,int b,float t){t=clamp(t,0,1);int aa=(a>>>24)&255,ar=(a>>>16)&255,ag=(a>>>8)&255,ab=a&255;int ba=(b>>>24)&255,br=(b>>>16)&255,bg=(b>>>8)&255,bb=b&255;return((int)(aa+(ba-aa)*t)<<24)|((int)(ar+(br-ar)*t)<<16)|((int)(ag+(bg-ag)*t)<<8)|(int)(ab+(bb-ab)*t);}
    private static String sanitize(String s){return s.replaceAll("[\\p{Cntrl}]","").substring(0,Math.min(64,s.replaceAll("[\\p{Cntrl}]","").length()));}
    private static String fit(PhazeCanvas c,String s,float size,float max){if(c.width(s,size)<=max)return s;String v=s;while(v.length()>1&&c.width(v+"...",size)>max)v=v.substring(0,v.length()-1);return v+"...";}

    private enum Style { DEFAULT, TOP }
    private enum DragSlider { NONE, PANORAMA, FPS, SCALE }
    private record MenuButton(String id,String label,String icon,float x,float y,float w,float h,boolean danger,Style style,float iconScale,Runnable action){}
    private record ThemeLayout(float scale,float x,float y,float w,float h,float settingsX,float closeX,float actionY,float actionSize,
                               float searchX,float searchY,float searchW,float searchH,float sectionY,float cardsY,float gap,float cardW,
                               float previewH,float cardH,float viewportH){}
    private record SettingsLayout(float scale,float x,float y,float w,float h,float closeX,float closeY,float closeSize,
                                  float trackX,float trackW,float panoY,float fpsY,float scaleY){}
}
