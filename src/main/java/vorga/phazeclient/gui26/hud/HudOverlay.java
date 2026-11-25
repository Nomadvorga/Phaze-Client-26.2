package vorga.phazeclient.gui26.hud;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import org.lwjgl.glfw.GLFW;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.CooldownTracker;
import vorga.phazeclient.gui26.ClientModuleHooks;
import vorga.phazeclient.gui26.render.BlurSnapshot;
import vorga.phazeclient.gui26.render.PhazeCanvas;
import vorga.phazeclient.gui26.remote.PhazeAnnouncements;
import vorga.phazeclient.gui26.InventoryModuleOverlay;
import vorga.phazeclient.gui26.UtilityModuleRuntime;
import vorga.phazeclient.gui26.AnimationEasing;
import vorga.phazeclient.gui26.CombatFeedbackRuntime;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One extraction point for every Phaze HUD module. Custom primitives are
 * sorted/batched by the 26.2 GUI renderer, while all blurred cards share one
 * half-resolution Gaussian snapshot.
 */
public final class HudOverlay {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("phaze", "hud");
    private static final int TEXT = 0xFFE1EFEB;
    private static final int SHADOW = 0x88000000;
    private static final long[] LEFT_CLICKS = new long[64];
    private static final long[] RIGHT_CLICKS = new long[64];
    private static int leftWrite;
    private static int rightWrite;
    private static boolean leftDown;
    private static boolean rightDown;
    private static long sessionStarted = System.nanoTime();
    private static long lastMovementNanos;
    private static double lastX;
    private static double lastY;
    private static double lastZ;
    private static double movementSpeed;
    private static double lastReach;
    private static long lastReachAt;
    private static long lastTpsNanos;
    private static long lastGameTime;
    private static double tps = 20.0;
    private static final double[] TPS_SAMPLES = new double[60];
    private static int tpsSampleCount;
    private static int tpsSampleWrite;
    private static double tpsSampleSum;
    private static float lastHealth = Float.NaN;
    private static int combo;
    private static int comboTargetId = Integer.MIN_VALUE;
    private static boolean comboWasHit;
    private static Object comboLevel;
    private static volatile boolean blurRequired;
    private static volatile float maximumBlur;
    private static float tabProgress;
    private static float tabScaleProgress;
    private static float tabArcStartProgress;
    private static long tabArcStarted;
    private static boolean tabArcTargetOpen;
    private static long lastTabFrame;
    private static boolean tabClosingRender;
    private static float hotbarVisualSlot;
    private static int hotbarLastSlot = -1;
    private static long hotbarLastFrame;
    private static long hotbarRolloverStarted;
    private static final double[] CURSOR_X = new double[1];
    private static final double[] CURSOR_Y = new double[1];
    private static final float[] KEY_PROGRESS = new float[7];
    private static long lastKeyFrame;
    private static final Map<String, Integer> ANIMATED_BACKGROUND_COLORS = new HashMap<>();
    private static final Map<String, Long> BACKGROUND_COLOR_TIMES = new HashMap<>();
    private static final Map<String, Float> EDITOR_OUTLINE_ALPHA = new HashMap<>();
    private static final Map<String, Float> EDITOR_DRAG_ALPHA = new HashMap<>();
    private static long editorOutlineFrame;
    private static final List<HudBounds> LAST_HUD_BOUNDS = new ArrayList<>();
    private static final List<HudBounds> CURRENT_HUD_BOUNDS = new ArrayList<>();
    private static String editedHud;
    private static boolean resizingHud;
    private static boolean editorMouseWasDown;
    private static float editorMouseX;
    private static float editorMouseY;
    private static float editorOffsetX;
    private static float editorOffsetY;
    private static float editorStartMouseX;
    private static float editorStartMouseY;
    private static float editorStartScale;
    private static GuiRenderState cachedHudState;
    private static Object cachedHudWorld;
    private static int cachedHudWidth = -1;
    private static int cachedHudHeight = -1;
    private static long cachedHudAt;
    private static int cachedHudRevision = -1;
    private static int cachedPackRevision = -1;
    private static HudBounds bossBarBounds;
    private static float bossRainbowHue;
    private static long bossRainbowAt;
    private static float directionYaw = Float.NaN;
    private static long directionFrame;
    private static boolean tabToggledOpen;
    private static boolean tabToggleArmed;

    private HudOverlay() {
    }

    public static void register() {
        HudElementRegistry.replaceElement(VanillaHudElements.PLAYER_LIST, vanilla ->
                (graphics, delta) -> extractAnimatedVanillaTab(vanilla, graphics, delta));
        HudElementRegistry.replaceElement(VanillaHudElements.CHAT, vanilla ->
                (graphics, delta) -> extractAnimatedVanillaChat(vanilla, graphics, delta));
        HudElementRegistry.replaceElement(VanillaHudElements.SCOREBOARD, vanilla ->
                (graphics, delta) -> {
                    boolean hidden = PhazeRuntime.enabled("no_render")
                            && PhazeRuntime.multiContains("no_render", "Particle Types", "Scoreboard");
                    // Scoreboard HUD is the old draggable/scaleable renderer.
                    // Keep vanilla untouched while that module is disabled,
                    // and never draw both versions in the same frame.
                    if (!hidden && !PhazeRuntime.enabled("scoreboard_hud")) {
                        vanilla.extractRenderState(graphics, delta);
                    }
                });
        HudElementRegistry.replaceElement(VanillaHudElements.BOSS_BAR, vanilla ->
                (graphics, delta) -> {
                    boolean hidden = PhazeRuntime.enabled("no_render")
                            && PhazeRuntime.multiContains("no_render", "Particle Types", "Boss Bar");
                    if (!hidden) vanilla.extractRenderState(graphics, delta);
                });
        HudElementRegistry.addLast(ID, HudOverlay::extract);
    }

    private static void extractAnimatedVanillaTab(
            net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement vanilla,
            GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        pollTabToggle(minecraft);
        boolean pressed = tabRequestedOpen();
        long now = System.nanoTime();
        float dt = lastTabFrame == 0L ? 1.0F / 60.0F
                : Mth.clamp((now - lastTabFrame) / 1_000_000_000.0F, 0.0F, .25F);
        lastTabFrame = now;
        boolean enabled = PhazeRuntime.enabled("animations")
                && PhazeRuntime.bool("animations", "Tab Slide");
        String style = PhazeRuntime.text("animations", "Tab Animation");
        boolean scaleStyle = style.equalsIgnoreCase("Scale") || style.equalsIgnoreCase("Slide+Scale");
        if (!enabled) {
            tabProgress = pressed ? 1.0F : 0.0F;
            tabScaleProgress = tabProgress;
            tabArcStarted = 0L;
        } else {
            float speed = (float)Math.max(1.0, PhazeRuntime.number("animations", "Tab Animation Speed"));
            float smoothness = (float)Math.pow(.0015, speed / 5.0F);
            float target = pressed ? 1.0F : 0.0F;
            float decay = (float)Math.pow(smoothness, dt);
            tabProgress = (tabProgress - target) * decay + target;
            if (Math.abs(tabProgress - target) < .008F) tabProgress = target;

            if (scaleStyle) {
                String interpolation = PhazeRuntime.text("animations",
                        pressed ? "Tab Open Interpolation" : "Tab Close Interpolation");
                if (interpolation.isBlank() || interpolation.equalsIgnoreCase("Default")) {
                    // The old Default option reuses the exponential slide
                    // progress verbatim; it is not an extra smoothstep pass.
                    tabScaleProgress = tabProgress;
                    tabArcStarted = 0L;
                    tabArcTargetOpen = pressed;
                } else {
                    if (tabArcStarted == 0L || tabArcTargetOpen != pressed) {
                        tabArcStartProgress = tabScaleProgress;
                        tabArcStarted = now;
                        tabArcTargetOpen = pressed;
                    }
                    float durationMs = 3500.0F / speed;
                    float linear = Mth.clamp((now - tabArcStarted) / 1_000_000.0F / durationMs, 0.0F, 1.0F);
                    float shaped = AnimationEasing.apply(linear, interpolation);
                    float end = pressed ? 1.0F : 0.0F;
                    tabScaleProgress = Mth.clamp(tabArcStartProgress
                            + (end - tabArcStartProgress) * shaped, 0.0F, 1.0F);
                    if (linear >= 1.0F) tabScaleProgress = end;
                }
            } else {
                tabScaleProgress = tabProgress;
                tabArcStarted = 0L;
            }
        }
        float visibleProgress = scaleStyle ? tabScaleProgress : tabProgress;
        tabClosingRender = enabled && !pressed && visibleProgress > .008F;

        graphics.pose().pushMatrix();
        if (enabled) {
            // 1.21.4 keeps plain Slide on the decay-driven timeline. Easing
            // belongs only to the two scale styles.
            if (style.equalsIgnoreCase("Slide") || style.isBlank()) {
                graphics.pose().translate(0.0F, -18.0F * (1.0F - tabProgress));
            } else if (style.contains("Scale")) {
                float progress = tabScaleProgress;
                float scale = Math.max(.01F, progress);
                float pivotX = graphics.guiWidth() * .5F;
                int slots = minecraft.getConnection() == null ? 0
                        : Math.min(80, minecraft.getConnection().getListedOnlinePlayers().size());
                int rows = slots;
                for (int columns = 1; rows > 20; rows = (slots + columns - 1) / columns) columns++;
                float pivotY = style.equalsIgnoreCase("Slide+Scale")
                        ? 10.0F
                        : 10.0F + rows * 4.5F;
                graphics.pose().translate(pivotX, pivotY);
                graphics.pose().scale(scale, scale);
                graphics.pose().translate(-pivotX, -pivotY);
            }
        }
        // The replacement wraps, rather than redraws, the 26.2 element. All
        // player rows, skins, ping icons, headers and server formatting remain
        // exactly vanilla.
        vanilla.extractRenderState(graphics, delta);
        graphics.pose().popMatrix();
    }

    private static void extractAnimatedVanillaChat(
            net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement vanilla,
            GuiGraphicsExtractor graphics, DeltaTracker delta) {
        vanilla.extractRenderState(graphics, delta);
    }

    /** Used by HudAnimationsMixin to keep vanilla TAB alive while it closes. */
    public static boolean tabShouldKeepRendering() {
        return tabClosingRender;
    }

    public static boolean tabRequestedOpen() {
        Minecraft minecraft = Minecraft.getInstance();
        return PhazeRuntime.enabled("tab_hud") && TabSettings.option("Toggle Tab", null, false)
                ? tabToggledOpen : minecraft.options.keyPlayerList.isDown();
    }

    private static void pollTabToggle(Minecraft minecraft) {
        if (!PhazeRuntime.enabled("tab_hud") || !TabSettings.option("Toggle Tab", null, false)
                || minecraft.player == null) {
            tabToggledOpen = tabToggleArmed = false;
            return;
        }
        int presses = 0;
        while (minecraft.options.keyPlayerList.consumeClick()) presses++;
        if (!tabToggleArmed) {
            tabToggleArmed = true;
            return;
        }
        if ((presses & 1) == 1) tabToggledOpen = !tabToggledOpen;
    }

    public static int tabColor(int color) {
        if (!PhazeRuntime.enabled("animations") || !PhazeRuntime.bool("animations", "Tab Fade")
                || !PhazeRuntime.bool("animations", "Tab Slide")) return color;
        String style = PhazeRuntime.text("animations", "Tab Animation");
        float progress = style.equalsIgnoreCase("Scale") || style.equalsIgnoreCase("Slide+Scale")
                ? tabScaleProgress : tabProgress;
        return alpha(color, Math.round((color >>> 24) * Mth.clamp(progress, 0, 1)));
    }

    /** Returns the animated X while the mixin leaves every other hotbar pixel vanilla. */
    public static int animatedHotbarSelectionX(int vanillaX) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || !PhazeRuntime.enabled("animations")
                || !PhazeRuntime.bool("animations", "Hotbar Slide")) {
            hotbarLastSlot = -1;
            hotbarLastFrame = 0L;
            return vanillaX;
        }
        int selected = minecraft.player.getInventory().getSelectedSlot();
        if (hotbarLastSlot < 0) hotbarVisualSlot = selected;
        if (hotbarLastSlot >= 0 && selected != hotbarLastSlot
                && PhazeRuntime.bool("animations", "Hotbar Rollover")) {
            int delta = selected - hotbarLastSlot;
            if (delta >= 5) hotbarVisualSlot += 9.0F;
            else if (delta <= -5) hotbarVisualSlot -= 9.0F;
        }
        hotbarLastSlot = selected;
        long now = System.nanoTime();
        float dt = hotbarLastFrame == 0L ? 1.0F / 60.0F
                : Mth.clamp((now - hotbarLastFrame) / 1_000_000_000.0F, 0.0F, .25F);
        hotbarLastFrame = now;
        float speed = (float)Math.max(1.0, PhazeRuntime.number("animations", "Hotbar Slide Speed"));
        float decay = (float)Math.pow(Math.pow(.0015, speed / 5.0F), dt);
        hotbarVisualSlot = (hotbarVisualSlot - selected) * decay + selected;
        if (Math.abs(hotbarVisualSlot - selected) < .02F) hotbarVisualSlot = selected;
        return vanillaX - selected * 20 + Math.round(hotbarVisualSlot * 20.0F);
    }

    public static int hotbarMirrorOffset() {
        if (!PhazeRuntime.enabled("animations") || !PhazeRuntime.bool("animations", "Hotbar Slide")
                || !PhazeRuntime.bool("animations", "Hotbar Rollover")) return 0;
        return hotbarVisualSlot < 0 ? 180 : hotbarVisualSlot > 8 ? -180 : 0;
    }

    public static boolean requiresBlur() {
        return blurRequired;
    }

    public static void tick(Minecraft minecraft) {
        if (minecraft.player == null || minecraft.level == null) {
            lastMovementNanos = 0L;
            lastTpsNanos = 0L;
            tpsSampleCount = tpsSampleWrite = 0;
            tpsSampleSum = 0;
            tps = 20;
            movementSpeed = 0.0;
            lastHealth = Float.NaN;
            lastReach = 0.0;
            lastReachAt = 0L;
            directionYaw = Float.NaN;
            directionFrame = 0L;
            bossBarBounds = null;
            tabToggledOpen = tabToggleArmed = false;
            combo = 0;
            comboTargetId = Integer.MIN_VALUE;
            comboWasHit = false;
            comboLevel = null;
            blurRequired = false;
            maximumBlur = 0.0F;
            return;
        }
        // Compute the request on the tick before world rendering so the
        // renderLevel RETURN capture is ready for this frame's GUI batch.
        // F1 suppresses the complete custom HUD, therefore it must suppress
        // its expensive world snapshot as well instead of capturing an image
        // no panel will consume.
        maximumBlur = minecraft.gui.hud.isHidden() ? 0.0F : findMaximumBlur();
        blurRequired = maximumBlur > 0.001F;
        if (blurRequired) BlurSnapshot.setRadiusPixels(maximumBlur * 1.5F);
        long now = System.nanoTime();
        if (comboLevel != minecraft.level) {
            combo = 0;
            comboTargetId = Integer.MIN_VALUE;
            comboWasHit = false;
            comboLevel = minecraft.level;
            lastMovementNanos = 0L;
            lastTpsNanos = 0L;
            tpsSampleCount = tpsSampleWrite = 0;
            tpsSampleSum = 0;
            tps = 20;
            lastHealth = Float.NaN;
            directionYaw = Float.NaN;
        }
        long handle = minecraft.getWindow().handle();
        boolean newLeft = GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean newRight = GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        if (newLeft && !leftDown) {
            LEFT_CLICKS[leftWrite++ & 63] = now;
            if (minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity) {
                int targetId = hit.getEntity().getId();
                if (targetId != comboTargetId) combo = 0;
                comboTargetId = targetId;
                combo++;
                comboWasHit = false;
                var eye = minecraft.player.getEyePosition();
                var box = hit.getEntity().getBoundingBox();
                double closestX = Mth.clamp(eye.x, box.minX, box.maxX);
                double closestY = Mth.clamp(eye.y, box.minY, box.maxY);
                double closestZ = Mth.clamp(eye.z, box.minZ, box.maxZ);
                double dx = eye.x - closestX;
                double dy = eye.y - closestY;
                double dz = eye.z - closestZ;
                lastReach = Math.sqrt(dx * dx + dy * dy + dz * dz);
                lastReachAt = System.currentTimeMillis();
            } else {
                lastReach = 0.0;
                lastReachAt = 0L;
            }
        }
        if (newRight && !rightDown) RIGHT_CLICKS[rightWrite++ & 63] = now;
        leftDown = newLeft;
        rightDown = newRight;

        if (lastMovementNanos != 0L) {
            double seconds = Math.max(0.001, (now - lastMovementNanos) / 1_000_000_000.0);
            double dx = minecraft.player.getX() - lastX;
            double dy = minecraft.player.getY() - lastY;
            double dz = minecraft.player.getZ() - lastZ;
            boolean horizontal = PhazeRuntime.enabled("movement_speed_hud")
                    && PhazeRuntime.bool("movement_speed_hud", "Only Use Ground Speed");
            double current = Math.sqrt(dx * dx + dz * dz + (horizontal ? 0.0 : dy * dy)) / seconds;
            movementSpeed = current < .01 ? 0.0 : current;
        }
        lastMovementNanos = now;
        lastX = minecraft.player.getX();
        lastY = minecraft.player.getY();
        lastZ = minecraft.player.getZ();

        if (lastTpsNanos != 0L && now - lastTpsNanos >= 200_000_000L) {
            double seconds = (now - lastTpsNanos) / 1_000_000_000.0;
            long gameTime = minecraft.level.getGameTime();
            if (gameTime >= lastGameTime) {
                double sample = (gameTime - lastGameTime) / seconds;
                if (sample > 20.5) sample = 20;
                if (tpsSampleCount == TPS_SAMPLES.length) tpsSampleSum -= TPS_SAMPLES[tpsSampleWrite];
                else tpsSampleCount++;
                TPS_SAMPLES[tpsSampleWrite] = sample;
                tpsSampleSum += sample;
                tpsSampleWrite = (tpsSampleWrite + 1) % TPS_SAMPLES.length;
                tps = tpsSampleSum / tpsSampleCount;
            }
            lastGameTime = gameTime;
            lastTpsNanos = now;
        } else if (lastTpsNanos == 0L) {
            lastTpsNanos = now;
            lastGameTime = minecraft.level.getGameTime();
        }

        float health = minecraft.player.getHealth();
        if (!Float.isNaN(lastHealth) && health < lastHealth) {
            combo = 0;
            comboTargetId = Integer.MIN_VALUE;
            comboWasHit = true;
        }
        lastHealth = health;
    }

    private static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            invalidateHudCache();
            blurRequired = false;
            maximumBlur = 0.0F;
            return;
        }
        if (minecraft.gui.hud.isHidden()) {
            invalidateHudCache();
            blurRequired = false;
            maximumBlur = 0.0F;
            CURRENT_HUD_BOUNDS.clear();
            LAST_HUD_BOUNDS.clear();
            return;
        }

        if (PhazeRuntime.enabled("pack_display_hud")) PackDisplayCache.update(minecraft);

        boolean cache = PhazeRuntime.enabled("hudoptimizer")
                && !(minecraft.gui.screen() instanceof ChatScreen);
        if (cache) {
            long now = System.nanoTime();
            int width = graphics.guiWidth();
            int height = graphics.guiHeight();
            int refreshRate = Mth.clamp((int)Math.round(
                    PhazeRuntime.number("hudoptimizer", "Refresh Rate")), 10, 120);
            long interval = 1_000_000_000L / refreshRate;
            boolean invalid = cachedHudState == null || cachedHudWorld != minecraft.level
                    || cachedHudWidth != width || cachedHudHeight != height
                    || cachedHudRevision != PhazeRuntime.revision()
                    || cachedPackRevision != PackDisplayCache.revision()
                    || now - cachedHudAt >= interval;
            if (invalid) {
                GuiRenderState state = new GuiRenderState();
                GuiGraphicsExtractor cachedGraphics = new GuiGraphicsExtractor(minecraft, state, 0, 0);
                extractUncached(cachedGraphics, deltaTracker, minecraft);
                cachedHudState = state;
                cachedHudWorld = minecraft.level;
                cachedHudWidth = width;
                cachedHudHeight = height;
                cachedHudAt = now;
                cachedHudRevision = PhazeRuntime.revision();
                cachedPackRevision = PackDisplayCache.revision();
            }
            replayHudCache(graphics);
            extractLiveHud(graphics, deltaTracker, minecraft);
            return;
        }

        invalidateHudCache();
        extractUncached(graphics, deltaTracker, minecraft);
        if (!(minecraft.gui.screen() instanceof ChatScreen)) extractLiveHud(graphics, deltaTracker, minecraft);
    }

    private static void extractUncached(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker,
                                        Minecraft minecraft) {

        maximumBlur = findMaximumBlur();
        blurRequired = maximumBlur > 0.001F;
        if (blurRequired) BlurSnapshot.setRadiusPixels(maximumBlur * 1.5F);
        PhazeCanvas canvas = new PhazeCanvas(graphics);
        beginHudEditor(graphics, minecraft);
        if (PhazeRuntime.enabled("bossbar_tweaker") && bossBarBounds != null) {
            CURRENT_HUD_BOUNDS.add(bossBarBounds);
        }

        textHud(canvas, graphics, "fps_hud", fpsText(minecraft));
        textHud(canvas, graphics, "cps_hud", cpsText());
        textHud(canvas, graphics, "reach_hud", reachText(minecraft));
        textHud(canvas, graphics, "sprint_hud", sprintText(minecraft));
        textHud(canvas, graphics, "day_counter_hud", dayText(minecraft));
        textHud(canvas, graphics, "memory_hud", memoryText());
        textHud(canvas, graphics, "movement_speed_hud", speedText());
        textHud(canvas, graphics, "ping_hud", pingText(minecraft));
        textHud(canvas, graphics, "session_time_hud", sessionText());
        timeHud(canvas, graphics);
        killstreak(canvas, graphics, minecraft);
        packDisplay(canvas, graphics, minecraft);
        textHud(canvas, graphics, "tps_hud", String.format(Locale.ROOT, "TPS: %.1f", tps));
        textHud(canvas, graphics, "combo_counter_hud", comboText());
        serverAddressHud(canvas, graphics, minecraft);
        componentTextHud(canvas, graphics, "trap_timer", UtilityModuleRuntime.trapTimerText());
        // NametagHud is a world nametag replacement (NametagSubmitMixin),
        // not a made-up draggable player-name card.

        coordinates(canvas, graphics, minecraft);
        waila(canvas, graphics, minecraft);
        health(canvas, graphics, minecraft);
        potions(canvas, graphics, minecraft);
        armor(canvas, graphics, minecraft);
        inventory(canvas, graphics, minecraft);
        consumables(canvas, graphics, minecraft);
        scoreboard(canvas, graphics, minecraft);
        if (ClientModuleHooks.zoomActive() && PhazeRuntime.bool("zoom", "Show Current Zoom")) {
            String zoom = ClientModuleHooks.formattedZoomLevel();
            float width = canvas.boldWidth(zoom, 6.0F);
            canvas.bold(zoom, 6.0F, (graphics.guiWidth() - width) * .5F, graphics.guiHeight() - 46.0F, TEXT);
        }
        if (minecraft.gui.screen() instanceof ChatScreen) extractLiveHud(graphics, deltaTracker, minecraft);
        finishHudEditor(graphics, minecraft);
    }

    /** Continuous animations and vanilla-slot overlays must not inherit the text refresh cap. */
    private static void extractLiveHud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, Minecraft minecraft) {
        PhazeCanvas canvas = new PhazeCanvas(graphics);
        int staticBounds = CURRENT_HUD_BOUNDS.size();
        direction(canvas, graphics, minecraft);
        keystrokes(canvas, graphics, minecraft);
        saturation(canvas, graphics, minecraft);
        playerModel(canvas, graphics, minecraft);
        paperDoll(graphics, minecraft);
        cooldowns(canvas, graphics, minecraft, deltaTracker);
        hotbarUtilityHighlights(canvas, graphics, minecraft);
        announcements(canvas, graphics);
        if (minecraft.gui.screen() instanceof ChatScreen) return;
        for (int index = staticBounds; index < CURRENT_HUD_BOUNDS.size(); index++) {
            HudBounds bounds = CURRENT_HUD_BOUNDS.get(index);
            LAST_HUD_BOUNDS.removeIf(previous -> previous.moduleId().equals(bounds.moduleId()));
            LAST_HUD_BOUNDS.add(bounds);
        }
        CURRENT_HUD_BOUNDS.subList(staticBounds, CURRENT_HUD_BOUNDS.size()).clear();
    }

    private static void replayHudCache(GuiGraphicsExtractor graphics) {
        GuiRenderState state = cachedHudState;
        if (state == null) return;
        state.forEachElement(graphics.guiRenderState::addGuiElement, GuiRenderState.TraverseRange.ALL);
        state.forEachItem(graphics.guiRenderState::addItem);
        state.forEachText(graphics.guiRenderState::addText);
        state.forEachPictureInPicture(graphics.guiRenderState::addPicturesInPictureState);
    }

    private static void invalidateHudCache() {
        cachedHudState = null;
        cachedHudWorld = null;
        cachedHudWidth = cachedHudHeight = -1;
        cachedHudAt = 0L;
        cachedHudRevision = cachedPackRevision = -1;
    }

    @FunctionalInterface
    public interface BossBarDrawer {
        void extract(GuiGraphicsExtractor graphics, int x, int y, BossEvent event);
    }

    /** Uses the vanilla bar extractor so resource-pack sprites and notches are preserved. */
    public static void extractBossBars(GuiGraphicsExtractor graphics, Collection<LerpingBossEvent> events,
                                       BossBarDrawer drawer) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean editing = minecraft.gui.screen() instanceof ChatScreen;
        if (events.isEmpty() && !editing) {
            bossBarBounds = null;
            return;
        }
        boolean health = PhazeRuntime.bool("bossbar_tweaker", "Render Health");
        boolean text = PhazeRuntime.bool("bossbar_tweaker", "Render Text");
        int maxRows = Math.max(1, (graphics.guiHeight() / 3 - 12 + 18) / 19);
        int rows = Math.min(Math.max(1, events.size()), maxRows);
        float width = 182.0F;
        if (text) {
            for (LerpingBossEvent event : events) {
                width = Math.max(width, (minecraft.font.width(event.getName()) + 3) & ~1);
            }
        }
        float height = (rows - 1) * 19.0F + (text ? health ? 14 : 9 : 5);
        PhazeRuntime.HudPlacement placement = PhazeRuntime.hud("bossbar_tweaker");
        float scale = hudScale(placement.scale());
        boolean automatic = placement.xRatio() <= .001F && placement.yRatio() <= .001F;
        float x = automatic ? (graphics.guiWidth() - width * scale) * .5F
                : position(placement.xRatio(), graphics.guiWidth(), width * scale);
        float y = automatic ? text ? 3.0F : 12.0F
                : position(placement.yRatio(), graphics.guiHeight(), height * scale);
        bossBarBounds = new HudBounds("bossbar_tweaker", x, y, width * scale, height * scale, width);
        graphics.nextStratum();
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(x, y);
            graphics.pose().scale(scale, scale);
            if (events.isEmpty()) {
                LerpingBossEvent preview = new LerpingBossEvent(new java.util.UUID(0, 0),
                        Component.literal("Boss Bar"), .75F, BossEvent.BossBarColor.PURPLE,
                        BossEvent.BossBarOverlay.PROGRESS, false, false, false);
                extractBossRow(graphics, minecraft, drawer, preview, width, 0, health, text);
            } else {
                int index = 0;
                for (LerpingBossEvent event : events) {
                    extractBossRow(graphics, minecraft, drawer, event, width, index * 19, health, text);
                    if (++index == rows) break;
                }
            }
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private static void extractBossRow(GuiGraphicsExtractor graphics, Minecraft minecraft,
                                       BossBarDrawer drawer, BossEvent event, float width, int y,
                                       boolean health, boolean text) {
        if (health) drawer.extract(graphics, Math.round((width - 182.0F) * .5F), y + (text ? 9 : 0), event);
        if (text) graphics.text(minecraft.font, event.getName(),
                Math.round((width - minecraft.font.width(event.getName())) * .5F), y, -1, true);
    }

    public static int bossBarFillColor() {
        if (!PhazeRuntime.text("bossbar_tweaker", "Mode").equalsIgnoreCase("Rainbow")) {
            bossRainbowAt = 0L;
            return PhazeRuntime.color("bossbar_tweaker", "Fill Color", 0xFFAA55FF) | 0xFF000000;
        }
        long now = System.nanoTime();
        float speed = Mth.clamp((float)PhazeRuntime.number("bossbar_tweaker", "Rainbow Speed"), .1F, 1.0F);
        float cycle = speed <= .5F ? Mth.lerp((speed - .1F) / .4F, 20.0F, 5.0F)
                : Mth.lerp((speed - .5F) / .5F, 5.0F, 1.0F);
        if (bossRainbowAt != 0L) bossRainbowHue = (float)((bossRainbowHue
                + Math.max(0L, now - bossRainbowAt) / (1_000_000_000.0 * cycle)) % 1.0);
        bossRainbowAt = now;
        return 0xFF000000 | Mth.hsvToRgb(bossRainbowHue, 1.0F, 1.0F);
    }

    private static void killstreak(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("killstreak_hud")) return;
        String text = "Streak: " + CombatFeedbackRuntime.killStreak();
        int width = minecraft.font.width(text) + 8;
        int x = (int)PhazeRuntime.number("killstreak_hud", "X Offset");
        int y = (int)PhazeRuntime.number("killstreak_hud", "Y Offset");
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        background(canvas, "killstreak_hud", width, 14);
        graphics.text(minecraft.font, text, 4, 3, -1, PhazeRuntime.bool("killstreak_hud", "Text Shadow"));
        graphics.pose().popMatrix();
    }

    private static void packDisplay(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("pack_display_hud")) return;
        boolean icon = PhazeRuntime.bool("pack_display_hud", "Показывать иконку пака");
        List<Component> description = PhazeRuntime.bool("pack_display_hud", "Показывать описание")
                ? PackDisplayCache.description() : List.of();
        int textWidth = minecraft.font.width(PackDisplayCache.title());
        for (Component line : description) textWidth = Math.max(textWidth, minecraft.font.width(line));
        float textX = (icon ? 28 : 0) + 4.0F;
        float width = textX + textWidth + 4.0F;
        float height = Math.max(icon ? 28.0F : 20.0F, description.isEmpty() ? 20.0F : 14 + description.size() * 8 + 3);
        PhazeRuntime.HudPlacement placement = PhazeRuntime.hud("pack_display_hud");
        float scale = hudScale(placement.scale());
        float x = position(placement.xRatio(), graphics.guiWidth(), width * scale);
        float y = position(placement.yRatio(), graphics.guiHeight(), height * scale);
        registerHudBounds("pack_display_hud", x, y, width * scale, height * scale, width);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        background(canvas, "pack_display_hud", width, height);
        if (icon) canvas.texture(PackDisplayCache.icon(), (28 - PackDisplayCache.iconWidth()) * .5F,
                (28 - PackDisplayCache.iconHeight()) * .5F, PackDisplayCache.iconWidth(), PackDisplayCache.iconHeight(),
                0, 0, 1, 1);
        boolean shadow = PhazeRuntime.bool("pack_display_hud", "Text Shadow");
        int color = textColor("pack_display_hud");
        graphics.text(minecraft.font, PackDisplayCache.title(), Math.round(textX),
                description.isEmpty() ? Math.round((height - 8) * .5F) : 3, color, shadow);
        for (int index = 0; index < description.size(); index++) {
            graphics.text(minecraft.font, description.get(index), Math.round(textX), 14 + index * 8, color, shadow);
        }
        graphics.pose().popMatrix();
    }

    private static void direction(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("direction_hud")) return;
        long now = System.nanoTime();
        float dt = directionFrame == 0L ? 1.0F / 60.0F
                : Mth.clamp((now - directionFrame) / 1_000_000_000.0F, 0.0F, .1F);
        directionFrame = now;
        float target = (minecraft.player.getYRot() % 360.0F + 360.0F) % 360.0F;
        if (Float.isNaN(directionYaw)) directionYaw = target;
        float smoothness = Mth.clamp((float)PhazeRuntime.number("direction_hud", "Smoothness"), 1, 20);
        directionYaw = (directionYaw + Mth.wrapDegrees(target - directionYaw)
                * Mth.clamp(dt * smoothness * 6.0F, 0, 1) + 360.0F) % 360.0F;
        float width = Mth.clamp((float)PhazeRuntime.number("direction_hud", "HUD Length"), 180, 420);
        float height = 52.0F;
        PhazeRuntime.HudPlacement placement = PhazeRuntime.hud("direction_hud");
        float scale = hudScale(placement.scale());
        float x = position(placement.xRatio(), graphics.guiWidth(), width * scale);
        float y = position(placement.yRatio(), graphics.guiHeight(), height * scale);
        registerHudBounds("direction_hud", x, y, width * scale, height * scale, width);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        background(canvas, "direction_hud", width, height);
        graphics.fill(8, 28, Math.round(width - 8), 29, 0x1EFFFFFF);
        float degreesPerPixel = 90.0F / Math.max(64.0F, width - 16.0F);
        boolean intermediate = PhazeRuntime.bool("direction_hud", "Show Intermediate");
        boolean shadow = PhazeRuntime.bool("direction_hud", "Text Shadow");
        for (int degrees = 0; degrees < 360; degrees += 15) {
            float markX = width * .5F + Mth.wrapDegrees(degrees - directionYaw) / degreesPerPixel;
            if (markX < 8 || markX > width - 8) continue;
            int centerAlpha = Math.round(255 * directionEdgeFade(markX, width));
            if (centerAlpha <= 4) continue;
            String label = switch (degrees) {
                case 0 -> "S";
                case 45 -> intermediate ? "SE" : "";
                case 90 -> "W";
                case 135 -> intermediate ? "SW" : "";
                case 180 -> "N";
                case 225 -> intermediate ? "NW" : "";
                case 270 -> "E";
                case 315 -> intermediate ? "NE" : "";
                default -> Integer.toString(degrees);
            };
            int tickAlpha = Math.round((label.isEmpty() ? 130 : 210) * centerAlpha / 255.0F);
            graphics.fill(Math.round(markX), label.isEmpty() ? 17 : 14,
                    Math.round(markX) + 1, label.isEmpty() ? 26 : 28, alpha(-1, tickAlpha));
            if (label.isEmpty()) continue;
            int textWidth = minecraft.font.width(label);
            float left = markX - textWidth * .5F;
            int labelAlpha = Math.min(centerAlpha, Math.round(255 * Math.min(
                    directionEdgeFade(left + 1, width), directionEdgeFade(left + textWidth - 1, width))));
            if (labelAlpha > 4) graphics.text(minecraft.font, label, Math.round(left), 30,
                    alpha(hudTextColor(), labelAlpha), shadow);
        }
        if (PhazeRuntime.bool("direction_hud", "Show Degree Number")) {
            String degree = Integer.toString(Math.round(directionYaw));
            graphics.text(minecraft.font, degree, Math.round((width - minecraft.font.width(degree)) * .5F),
                    1, hudTextColor(), shadow);
            canvas.texture(Identifier.fromNamespaceAndPath("phaze", "textures/down_triangle.png"),
                    width * .5F - 9, 11, 18, 18, 0, 0, 1, 1);
        }
        graphics.pose().popMatrix();
    }

    private static float directionEdgeFade(float x, float width) {
        float fadeWidth = Math.max(18, width * .16F);
        float left = Mth.clamp((x - 4) / fadeWidth, 0, 1);
        float right = Mth.clamp((width - 4 - x) / fadeWidth, 0, 1);
        return left * left * (3 - 2 * left) * right * right * (3 - 2 * right);
    }

    private static void hotbarUtilityHighlights(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (minecraft.player.isSpectator()) return;
        float startX = graphics.guiWidth() / 2 - 88.0F;
        float y = graphics.guiHeight() - 19.0F;
        for (int slot = 0; slot < 9; slot++) {
            int color = InventoryModuleOverlay.color(minecraft.player.getInventory().getItem(slot));
            if ((color >>> 24) != 0) canvas.roundedRect(startX + slot * 20.0F, y, 16.0F, 16.0F, 1.0F, .5F, color);
        }
    }

    private static void announcements(PhazeCanvas canvas, GuiGraphicsExtractor graphics) {
        List<PhazeAnnouncements.Banner> banners = PhazeAnnouncements.activeBanners();
        if (banners.isEmpty()) return;
        long now = System.currentTimeMillis();
        float y = 12.0F;
        for (PhazeAnnouncements.Banner banner : banners) {
            float progress = animationEase(banner.progress(now), "Ease Out");
            float textWidth = canvas.boldWidth(banner.text(), 7.0F);
            float width = Math.min(graphics.guiWidth() - 16.0F, textWidth + 20.0F);
            float x = (graphics.guiWidth() - width) * .5F;
            float drawY = y - 10.0F * (1.0F - progress);
            int a = Math.round(230.0F * progress);
            canvas.roundedRect(x, drawY, width, 22.0F, 5.0F, .7F, alpha(0xE5182928, a));
            canvas.roundedOutline(x, drawY, width, 22.0F, 5.0F, alpha(banner.color(), a));
            float visibleWidth = Math.min(textWidth, width - 12.0F);
            canvas.clip(x + 6.0F, drawY + 3.0F, width - 12.0F, 16.0F);
            canvas.bold(banner.text(), 7.0F, x + (width - visibleWidth) * .5F, drawY + 7.0F,
                    alpha(banner.color(), a));
            canvas.unclip();
            y += 27.0F * progress;
        }
    }

    private static void scoreboard(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("scoreboard_hud")) return;
        if (PhazeRuntime.enabled("no_render")
                && PhazeRuntime.multiContains("no_render", "Particle Types", "Scoreboard")) return;
        var scoreboard = minecraft.level.getScoreboard();
        Objective objective = null;
        PlayerTeam ownTeam = scoreboard.getPlayersTeam(minecraft.player.getScoreboardName());
        if (ownTeam != null && ownTeam.getColor().isPresent()) {
            objective = scoreboard.getDisplayObjective(ownTeam.getColor().get().displaySlot());
        }
        if (objective == null) objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (objective == null) return;
        final Objective displayedObjective = objective;
        List<PlayerScoreEntry> entries = scoreboard.listPlayerScores(displayedObjective).stream()
                .filter(entry -> !entry.isHidden())
                .sorted(Comparator.comparingInt(PlayerScoreEntry::value).reversed()
                        .thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER))
                .limit(15).toList();
        if (entries.isEmpty()) return;

        record ScoreLine(net.minecraft.network.chat.Component name,
                         net.minecraft.network.chat.Component score, int scoreWidth) { }
        List<ScoreLine> lines = new ArrayList<>(entries.size());
        int contentWidth = minecraft.font.width(displayedObjective.getDisplayName());
        for (PlayerScoreEntry entry : entries) {
            PlayerTeam team = scoreboard.getPlayersTeam(entry.owner());
            var name = PlayerTeam.formatNameForTeam(team, entry.ownerName());
            var score = entry.formatValue(displayedObjective.numberFormat());
            int scoreWidth = minecraft.font.width(score);
            contentWidth = Math.max(contentWidth,
                    minecraft.font.width(name) + (scoreWidth > 0 ? 2 + scoreWidth : 0));
            lines.add(new ScoreLine(name, score, scoreWidth));
        }

        boolean showTitle = PhazeRuntime.bool("scoreboard_hud", "Show Title");
        float baseWidth = contentWidth + 5.0F;
        float topInset = showTitle ? 10.0F : 1.0F;
        float baseHeight = lines.size() * 9.0F + topInset;
        PhazeRuntime.HudPlacement placement = PhazeRuntime.hud("scoreboard_hud");
        float scale = hudScale(placement.scale());
        float scaledWidth = baseWidth * scale;
        float scaledHeight = baseHeight * scale;
        float x = placement.xRatio() <= .001F && placement.yRatio() <= .001F
                ? Math.max(0.0F, graphics.guiWidth() - scaledWidth - 2.0F)
                : position(placement.xRatio(), graphics.guiWidth(), scaledWidth);
        float y = placement.xRatio() <= .001F && placement.yRatio() <= .001F
                ? Math.max(0.0F, (graphics.guiHeight() - scaledHeight) * .5F)
                : position(placement.yRatio(), graphics.guiHeight(), scaledHeight);
        registerHudBounds("scoreboard_hud", x, y, scaledWidth, scaledHeight, baseWidth);

        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        if (PhazeRuntime.bool("scoreboard_hud", "Background")) {
            String preset = PhazeRuntime.text("scoreboard_hud", "Background Preset");
            if (preset.equalsIgnoreCase("Vanilla")) {
                float rounding = (float)Math.max(0.0, Math.min(Math.min(baseWidth, baseHeight) * .5,
                        PhazeRuntime.number("scoreboard_hud", "Corner Rounding")));
                drawHudBlur(canvas, "scoreboard_hud", baseWidth, baseHeight, rounding);
                canvas.roundedRect(0.0F, 0.0F, baseWidth, baseHeight, rounding, .7F,
                        animatedBackgroundColor("scoreboard_hud#rows",
                                minecraft.options.getBackgroundColor(.3F)));
                if (showTitle) {
                    canvas.roundedRect(0.0F, 0.0F, baseWidth, 9.0F,
                            Math.min(rounding, 4.5F), .7F,
                            animatedBackgroundColor("scoreboard_hud#title",
                                    minecraft.options.getBackgroundColor(.4F)));
                }
            } else {
                background(canvas, "scoreboard_hud", baseWidth, baseHeight);
            }
        }

        boolean textShadow = PhazeRuntime.bool("scoreboard_hud", "Text Shadow");
        if (showTitle) {
            var title = displayedObjective.getDisplayName();
            graphics.text(minecraft.font, title,
                    Math.round((baseWidth - minecraft.font.width(title)) * .5F), 1, -1, textShadow);
        }
        for (int i = 0; i < lines.size(); i++) {
            ScoreLine line = lines.get(i);
            int rowY = Math.round(topInset + i * 9.0F);
            graphics.text(minecraft.font, line.name(), 2, rowY, -1, textShadow);
            if (line.scoreWidth() > 0) {
                graphics.text(minecraft.font, line.score(),
                        Math.round(baseWidth - 2.0F - line.scoreWidth()), rowY, -1, textShadow);
            }
        }
        graphics.pose().popMatrix();
    }

    private static void tab(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("tab_hud") || minecraft.getConnection() == null) return;
        boolean open = minecraft.options.keyPlayerList.isDown();
        long now = System.nanoTime();
        float dt = lastTabFrame == 0L ? 1.0F / 60.0F : Math.min(.1F, (now - lastTabFrame) / 1_000_000_000.0F);
        lastTabFrame = now;
        boolean animate = PhazeRuntime.enabled("animations") && PhazeRuntime.bool("animations", "Tab Slide");
        if (!animate) tabProgress = open ? 1.0F : 0.0F;
        else {
            float speed = (float)Math.max(1.0, PhazeRuntime.number("animations", "Tab Animation Speed"));
            float target = open ? 1.0F : 0.0F;
            tabProgress += (target - tabProgress) * (1.0F - (float)Math.exp(-dt * speed));
            if (Math.abs(target - tabProgress) < .002F) tabProgress = target;
        }
        if (tabProgress <= .002F) return;
        List<PlayerInfo> players = new ArrayList<>(minecraft.getConnection().getOnlinePlayers());
        Comparator<PlayerInfo> alphabetical = Comparator.comparing(info -> info.getProfile().name(), String.CASE_INSENSITIVE_ORDER);
        if (PhazeRuntime.bool("tab_hud", "Show Self On Top")) {
            players.sort(Comparator.comparing((PlayerInfo info) ->
                    !info.getProfile().id().equals(minecraft.player.getUUID())).thenComparing(alphabetical));
        } else players.sort(alphabetical);
        int columns = Math.max(1, (players.size() + 19) / 20);
        int rows = Math.min(20, players.size());
        float columnWidth = 112.0F;
        float width = columns * columnWidth + 8.0F;
        float height = rows * 9.0F + 10.0F;
        float x = (graphics.guiWidth() - width) * .5F;
        float y = 10.0F;
        String interpolation = PhazeRuntime.text("animations",
                open ? "Tab Open Interpolation" : "Tab Close Interpolation");
        float eased = animationEase(tabProgress, interpolation);
        String animationType = PhazeRuntime.text("animations", "Tab Animation");
        boolean scaleAnimation = animationType.contains("Scale");
        boolean slideAnimation = animationType.contains("Slide") || animationType.isBlank();
        float scale = scaleAnimation ? .75F + .25F * eased : 1.0F;
        float translateY = slideAnimation ? -height * (1.0F - eased) : 0.0F;
        int alpha = PhazeRuntime.bool("animations", "Tab Fade") ? Math.round(255.0F * eased) : 255;
        graphics.pose().pushMatrix();
        graphics.pose().translate(graphics.guiWidth() * .5F, y + height * .5F + translateY);
        graphics.pose().scale(scale, scale);
        graphics.pose().translate(-graphics.guiWidth() * .5F, -(y + height * .5F));
        canvas.roundedRect(x, y, width, height, 4.0F, .7F, alpha(0xD81A3432, Math.round(216.0F * alpha / 255.0F)));
        for (int i = 0; i < players.size(); i++) {
            int column = i / 20;
            int row = i % 20;
            PlayerInfo info = players.get(i);
            float rowX = x + 4.0F + column * columnWidth;
            float rowY = y + 5.0F + row * 9.0F;
            boolean self = info.getProfile().id().equals(minecraft.player.getUUID());
            if (self && PhazeRuntime.bool("tab_hud", "Highlight Own Name"))
                canvas.roundedRect(rowX - 1.0F, rowY - 1.0F, columnWidth - 4.0F, 8.0F, 1.5F, .7F, 0x6633C7AA);
            canvas.bold(info.getProfile().name(), 6.0F, rowX, rowY, alpha(TEXT, alpha));
            if (PhazeRuntime.bool("tab_hud", "Display Ping Number")) {
                String ping = Integer.toString(info.getLatency());
                int pingColor = !PhazeRuntime.bool("tab_hud", "Dynamic Ping Color") ? TEXT
                        : info.getLatency() < 80 ? 0xFF50DCA4 : info.getLatency() < 160 ? 0xFFFFD166 : 0xFFFF5B6E;
                float pingX = rowX + columnWidth - 8.0F - canvas.boldWidth(ping, 5.5F);
                if (PhazeRuntime.bool("tab_hud", "Ping Number Shadow")) {
                    canvas.bold(ping, 5.5F, pingX + .65F, rowY + .65F, alpha(SHADOW, alpha));
                }
                canvas.bold(ping, 5.5F, pingX, rowY, alpha(pingColor, alpha));
            }
        }
        graphics.pose().popMatrix();
    }

    private static void animatedHotbar(GuiGraphicsExtractor graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.player.isSpectator()) return;
        int selected = minecraft.player.getInventory().getSelectedSlot();
        long now = System.nanoTime();
        if (hotbarLastSlot < 0) hotbarVisualSlot = selected;
        if (selected != hotbarLastSlot) hotbarRolloverStarted = now;
        hotbarLastSlot = selected;
        float dt = hotbarLastFrame == 0L ? 1.0F / 60.0F
                : Math.min(.1F, (now - hotbarLastFrame) / 1_000_000_000.0F);
        hotbarLastFrame = now;
        float speed = (float)Math.max(1.0, PhazeRuntime.number("animations", "Hotbar Slide Speed"));
        hotbarVisualSlot += (selected - hotbarVisualSlot) * (1.0F - (float)Math.exp(-dt * speed * 2.0F));
        if (Math.abs(selected - hotbarVisualSlot) < .001F) hotbarVisualSlot = selected;

        PhazeCanvas canvas = new PhazeCanvas(graphics);
        float width = 182.0F;
        float x = (graphics.guiWidth() - width) * .5F;
        float y = graphics.guiHeight() - 23.0F;
        canvas.roundedRect(x, y, width, 22.0F, 3.0F, .7F, 0xB8182729);
        canvas.roundedRect(x + 1.0F + hotbarVisualSlot * 20.0F, y + 1.0F, 20.0F, 20.0F,
                3.0F, .7F, 0xB848D7B1);
        float rollover = 0.0F;
        if (PhazeRuntime.bool("animations", "Hotbar Rollover")) {
            float elapsed = (now - hotbarRolloverStarted) / 1_000_000_000.0F;
            if (elapsed < .22F) rollover = (float)Math.sin(elapsed / .22F * Math.PI) * .12F;
        }
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = minecraft.player.getInventory().getItem(slot);
            if (stack.isEmpty()) continue;
            float itemX = x + 3.0F + slot * 20.0F;
            float itemY = y + 3.0F;
            if (slot == selected && rollover > 0.0F) {
                graphics.pose().pushMatrix();
                graphics.pose().translate(itemX + 8.0F, itemY + 8.0F);
                graphics.pose().scale(1.0F + rollover, 1.0F + rollover);
                graphics.pose().translate(-(itemX + 8.0F), -(itemY + 8.0F));
                graphics.item(stack, Math.round(itemX), Math.round(itemY));
                graphics.pose().popMatrix();
            } else graphics.item(stack, Math.round(itemX), Math.round(itemY));
            if (stack.getCount() > 1) {
                String count = Integer.toString(stack.getCount());
                canvas.bold(count, 4.5F, itemX + 16.0F - canvas.boldWidth(count, 4.5F), itemY + 11.0F, TEXT);
            }
        }
    }

    private static float animationEase(float value, String interpolation) {
        return AnimationEasing.apply(value, interpolation);
    }

    private static void cooldowns(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft,
                                   DeltaTracker deltaTracker) {
        if (!PhazeRuntime.enabled("cooldowns") || minecraft.player.isSpectator()) return;
        Inventory inventory = minecraft.player.getInventory();
        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inventory.getItem(slot);
            cooldownNumber(graphics, minecraft, stack, partial, graphics.guiWidth() / 2 - 80 + slot * 20);
        }
        ItemStack offhand = minecraft.player.getOffhandItem();
        boolean left = minecraft.player.getMainArm().getOpposite() == net.minecraft.world.entity.HumanoidArm.LEFT;
        cooldownNumber(graphics, minecraft, offhand, partial, graphics.guiWidth() / 2 + (left ? -109 : 109));
    }

    private static void cooldownNumber(GuiGraphicsExtractor graphics, Minecraft minecraft,
                                        ItemStack stack, float partial, int center) {
        if (stack.isEmpty()) return;
        var cooldowns = minecraft.player.getCooldowns();
        float remainingTicks = CooldownTracker.remainingTicks(cooldowns, stack, partial);
        if (remainingTicks <= 0) return;
        float progress = cooldowns.getCooldownPercent(stack, partial);
        String value = PhazeRuntime.bool("cooldowns", "Show Decimals")
                ? String.format(Locale.ROOT, "%.1f", remainingTicks / 20)
                : Integer.toString(Math.max(1, Math.round(remainingTicks / 20)));
        int color = !PhazeRuntime.bool("cooldowns", "Color By Cooldown") ? -1
                : progress > .75F ? 0xFFFF5555 : progress > .25F ? 0xFFFFAA00 : 0xFF55FF55;
        graphics.text(minecraft.font, value, center - minecraft.font.width(value) / 2,
                graphics.guiHeight() - 18, color, PhazeRuntime.bool("cooldowns", "Text Shadow"));
    }

    private static void betterF3(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("better_f3") || !minecraft.getDebugOverlay().showDebugScreen()) return;
        List<String> lines = new ArrayList<>(12);
        BlockPos pos = minecraft.player.blockPosition();
        if (PhazeRuntime.multiContains("better_f3", "Sections", "FPS")) lines.add("FPS: " + minecraft.getFps());
        boolean hideCoordinates = PhazeRuntime.enabled("streamer_mode")
                && PhazeRuntime.bool("streamer_mode", "Hide Coordinates");
        if (!hideCoordinates && PhazeRuntime.multiContains("better_f3", "Sections", "Coordinates"))
            lines.add("XYZ: " + pos.getX() + " / " + pos.getY() + " / " + pos.getZ());
        if (PhazeRuntime.multiContains("better_f3", "Sections", "Facing"))
            lines.add("Facing: " + minecraft.player.getDirection().getName());
        if (PhazeRuntime.multiContains("better_f3", "Sections", "Biome"))
            lines.add("Biome: " + minecraft.level.getBiome(pos).unwrapKey().map(k -> k.identifier().toString()).orElse("unknown"));
        if (PhazeRuntime.multiContains("better_f3", "Sections", "Light"))
            lines.add("Light: " + minecraft.level.getMaxLocalRawBrightness(pos));
        if (PhazeRuntime.multiContains("better_f3", "Sections", "Dimension"))
            lines.add("Dimension: " + minecraft.level.dimension().identifier());
        if (PhazeRuntime.multiContains("better_f3", "Sections", "Server")) lines.add("Server: " + serverText(minecraft));
        if (PhazeRuntime.multiContains("better_f3", "Sections", "Memory")) lines.add("Memory: " + memoryText());
        if (PhazeRuntime.multiContains("better_f3", "Sections", "Time")) lines.add("Time: " + minecraft.level.getGameTime());
        if (PhazeRuntime.multiContains("better_f3", "Sections", "System"))
            lines.add(System.getProperty("os.name") + " / Java " + Runtime.version().feature());
        float y = 3.0F;
        float spacing = PhazeRuntime.bool("better_f3", "Compact Mode") ? 7.0F : 8.0F;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            float width = canvas.boldWidth(line, 6.0F) + 6.0F;
            canvas.roundedRect(3.0F, y, width, spacing, 1.0F, .7F, 0xA0101718);
            int color = !PhazeRuntime.bool("better_f3", "Color Coding") ? TEXT
                    : switch (i % 5) {
                        case 0 -> 0xFF73E6C1;
                        case 1 -> 0xFF9BC7FF;
                        case 2 -> 0xFFFFD384;
                        case 3 -> 0xFFD6B2FF;
                        default -> 0xFFFFA8A8;
                    };
            if (PhazeRuntime.bool("better_f3", "Text Shadow")) {
                canvas.bold(line, 6.0F, 6.65F, y + 1.65F, SHADOW);
            }
            canvas.bold(line, 6.0F, 6.0F, y + 1.0F, color);
            y += spacing;
        }
    }

    private static String fpsText(Minecraft minecraft) {
        int fps = minecraft.getFps();
        if (PhazeRuntime.enabled("fake_fps")) {
            int min = (int)Math.round(PhazeRuntime.number("fake_fps", "Min FPS"));
            int max = (int)Math.round(PhazeRuntime.number("fake_fps", "Max FPS"));
            if (max < min) { int swap = min; min = max; max = swap; }
            int range = Math.max(1, max - min + 1);
            fps = min + Math.floorMod((int)(System.nanoTime() / 250_000_000L), range);
        }
        return PhazeRuntime.bool("fps_hud", "Reverse Order") ? fps + " FPS" : "FPS: " + fps;
    }

    private static String cpsText() {
        long cutoff = System.nanoTime() - 1_000_000_000L;
        int left = recent(LEFT_CLICKS, cutoff);
        int right = recent(RIGHT_CLICKS, cutoff);
        String value = PhazeRuntime.bool("cps_hud", "Right Click CPS") ? left + " | " + right : Integer.toString(left);
        if (PhazeRuntime.bool("cps_hud", "Show CPS Text")) {
            return PhazeRuntime.bool("cps_hud", "Reverse Order") ? value + " CPS" : "CPS: " + value;
        }
        return value;
    }

    private static int recent(long[] clicks, long cutoff) {
        int count = 0;
        for (long click : clicks) if (click >= cutoff) count++;
        return count;
    }

    private static String reachText(Minecraft minecraft) {
        if (lastReachAt > 0L && System.currentTimeMillis() - lastReachAt > 5_000L) {
            lastReach = 0.0;
            lastReachAt = 0L;
        }
        long rounded = Math.round(lastReach);
        String value = (Math.abs(lastReach - rounded) < .005
                ? Long.toString(rounded) : String.format(Locale.ROOT, "%.2f", lastReach)) + " blocks";
        return PhazeRuntime.bool("reach_hud", "Reverse Order") ? "Reach: " + value : value;
    }

    private static String sprintText(Minecraft minecraft) {
        if (minecraft.player.getAbilities().flying && minecraft.options.keyShift.isDown()) {
            return "Flying Descending";
        }
        if (minecraft.player.getAbilities().flying) return "Flying";
        if (minecraft.options.keyShift.isDown() || minecraft.player.isCrouching()) {
            return "Sneaking (Key Held)";
        }
        boolean autoSprint = PhazeRuntime.enabled("auto_sprint")
                && PhazeRuntime.bool("auto_sprint", "Show in sprint hud");
        if (minecraft.options.keySprint.isDown()) {
            return autoSprint ? "Sprinting (AutoSprint)" : "Sprinting (Key Held)";
        }
        if (minecraft.player.isSprinting()) {
            return autoSprint ? "Sprinting (AutoSprint)" : "Sprinting (Vanilla)";
        }
        return "Not Sprinting";
    }

    private static String memoryText() {
        Runtime runtime = Runtime.getRuntime();
        long used = runtime.totalMemory() - runtime.freeMemory();
        long max = runtime.maxMemory();
        String mode = PhazeRuntime.text("memory_hud", "Display Mode");
        String value = switch (mode) {
            case "Megabytes" -> (used / 1_048_576L) + "/" + (max / 1_048_576L) + " MB";
            case "Gigabytes" -> String.format(Locale.ROOT, "%.2f/%.2f GB",
                    used / 1_073_741_824.0, max / 1_073_741_824.0);
            default -> String.format(Locale.ROOT, "%.1f%%", used * 100.0 / Math.max(1L, max));
        };
        return PhazeRuntime.bool("memory_hud", "Reverse Order") ? value + " Mem" : "Mem: " + value;
    }

    private static String speedText() {
        String format = switch (PhazeRuntime.text("movement_speed_hud", "Round To")) {
            case "Nearest" -> "%.0f";
            case "1 Decimal" -> "%.1f";
            case "3 Decimals" -> "%.3f";
            default -> "%.2f";
        };
        String value = String.format(Locale.ROOT, format, movementSpeed) + " m/s";
        return PhazeRuntime.bool("movement_speed_hud", "Reverse Order") ? "Speed: " + value : value;
    }

    private static String dayText(Minecraft minecraft) {
        long day = Math.max(0L, minecraft.level.getGameTime() / 24000L) + 1L;
        return PhazeRuntime.bool("day_counter_hud", "Reverse Order")
                ? "Day: " + day : day + (day == 1L ? " Day" : " Days");
    }

    private static String comboText() {
        if (combo == 0 && !comboWasHit) return "No Combo";
        return PhazeRuntime.bool("combo_counter_hud", "Reverse Order")
                ? combo + " Combo" : "Combo " + combo;
    }

    private static String pingText(Minecraft minecraft) {
        if (minecraft.getCurrentServer() == null) return PhazeRuntime.bool("ping_hud", "Reverse Order")
                ? "... ms Ping" : "Ping: ... ms";
        int ping = 0;
        if (minecraft.getConnection() != null) {
            PlayerInfo info = minecraft.getConnection().getPlayerInfo(minecraft.player.getUUID());
            if (info != null) ping = info.getLatency();
        }
        return PhazeRuntime.bool("ping_hud", "Reverse Order") ? ping + " ms Ping" : "Ping: " + ping + " ms";
    }

    private static String sessionText() {
        long seconds = (System.nanoTime() - sessionStarted) / 1_000_000_000L;
        String option = PhazeRuntime.text("session_time_hud", "Display Option");
        return switch (option) {
            case "12h 34m 56s" -> String.format(Locale.ROOT, "%dh %dm %ds",
                    seconds / 3600L, seconds / 60L % 60L, seconds % 60L);
            case "123.456s" -> String.format(Locale.ROOT, "%.3fs",
                    (System.nanoTime() - sessionStarted) / 1_000_000_000.0);
            case "12:34" -> String.format(Locale.ROOT, "%02d:%02d", seconds / 3600L, seconds / 60L % 60L);
            case "12:34:56.789" -> {
                long millis = (System.nanoTime() - sessionStarted) / 1_000_000L;
                yield String.format(Locale.ROOT, "%02d:%02d:%02d.%03d", millis / 3_600_000L,
                        millis / 60_000L % 60L, millis / 1000L % 60L, millis % 1000L);
            }
            default -> String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600L, seconds / 60L % 60L, seconds % 60L);
        };
    }

    private static String timeText() {
        boolean hours24 = PhazeRuntime.bool("time_hud", "24 Hour Format");
        boolean seconds = PhazeRuntime.bool("time_hud", "Show Seconds");
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(
                hours24 ? (seconds ? "H:mm:ss" : "H:mm")
                        : PhazeRuntime.bool("time_hud", "Show AM/PM")
                        ? (seconds ? "h:mm:ss a" : "h:mm a")
                        : (seconds ? "h:mm:ss" : "h:mm"), Locale.US);
        return LocalTime.now().format(formatter);
    }

    private static void timeHud(PhazeCanvas canvas, GuiGraphicsExtractor graphics) {
        if (!PhazeRuntime.enabled("time_hud")) return;
        String value = timeText();
        if (PhazeRuntime.bool("time_hud", "Show Day Phase")) {
            long time = Math.floorMod(Minecraft.getInstance().level.getOverworldClockTime(), 24_000L);
            String phase;
            String code;
            if (time < 6_000L) { phase = "Morning"; code = "§e"; }
            else if (time < 12_000L) { phase = "Day"; code = "§f"; }
            else if (time < 13_800L) { phase = "Dusk"; code = "§6"; }
            else { phase = "Night"; code = "§9"; }
            value += " " + (PhazeRuntime.bool("time_hud", "Color Phase") ? code + phase + "§r" : phase);
        }
        drawCard(canvas, graphics, "time_hud", List.of(value), textColor("time_hud"));
    }

    private static String serverText(Minecraft minecraft) {
        if (minecraft.getCurrentServer() != null) {
            String address = minecraft.getCurrentServer().ip;
            if (address != null && !address.isBlank()) {
                if (address.startsWith("/")) address = address.substring(1);
                int colon = address.lastIndexOf(':');
                if (colon > 0 && address.indexOf(':') == colon) address = address.substring(0, colon);
                if (!address.matches("\\d{1,3}(\\.\\d{1,3}){3}")) return address;
                String name = minecraft.getCurrentServer().name;
                if (name != null && !name.isBlank() && !name.matches("\\d{1,3}(\\.\\d{1,3}){3}")) return name;
                return "Unknown";
            }
        }
        return minecraft.hasSingleplayerServer() ? "Local" : "Unknown";
    }

    private static void serverAddressHud(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("server_address_hud")) {
            ServerIconCache.release();
            return;
        }
        CardGeometry card = drawCard(canvas, graphics, "server_address_hud",
                List.of(serverText(minecraft)), textColor("server_address_hud"));
        if (card == null || !PhazeRuntime.bool("server_address_hud", "Display Server Icon")) {
            ServerIconCache.release();
            return;
        }
        Identifier texture = ServerIconCache.texture(minecraft);
        if (texture != null) {
            canvas.texture(texture, card.x() - card.height(), card.y(), card.height(), card.height(),
                    0.0F, 0.0F, 1.0F, 1.0F);
        }
    }

    private static void coordinates(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("coordinates_hud")) return;
        boolean hideCoordinates = PhazeRuntime.enabled("streamer_mode")
                && PhazeRuntime.bool("streamer_mode", "Hide Coordinates");
        List<String> lines = new ArrayList<>(7);
        BlockPos pos = minecraft.player.blockPosition();
        if (!hideCoordinates && PhazeRuntime.multiContains("coordinates_hud", "Display Items", "Show X")) lines.add("X: " + pos.getX());
        if (!hideCoordinates && PhazeRuntime.multiContains("coordinates_hud", "Display Items", "Show Y")) lines.add("Y: " + pos.getY());
        if (!hideCoordinates && PhazeRuntime.multiContains("coordinates_hud", "Display Items", "Show Z")) lines.add("Z: " + pos.getZ());
        if (!hideCoordinates && PhazeRuntime.multiContains("coordinates_hud", "Display Items", "Show Chunk")) {
            lines.add("C: " + Math.floorMod(pos.getX(), 16) + "/" + Math.floorMod(pos.getZ(), 16));
        }
        String biome = "";
        int biomeColor = 0xFFFFFF55;
        if (PhazeRuntime.multiContains("coordinates_hud", "Display Items", "Show Biome")) {
            String biomeId = minecraft.level.getBiome(pos).unwrapKey()
                    .map(key -> key.identifier().getPath()).orElse("unknown");
            biome = titleCase(biomeId);
            biomeColor = biomeColor(biomeId);
            lines.add("Biome: " + biome);
        }
        boolean chatEditing = minecraft.gui.screen() instanceof ChatScreen;
        if (lines.isEmpty() && !chatEditing) return;
        if (lines.isEmpty()) lines.add("Coordinates");

        boolean showDirection = PhazeRuntime.multiContains("coordinates_hud", "Display Items", "Show Direction");
        boolean showSigns = PhazeRuntime.multiContains("coordinates_hud", "Display Items", "Show Axis Signs");
        String facing = facing8(minecraft.player.getYRot());
        Minecraft client = Minecraft.getInstance();
        float width = 0.0F;
        for (String line : lines) width = Math.max(width, client.font.width(line));
        width = Math.max(74.0F, 10.0F + width + (showDirection ? 26.0F : 0.0F));
        float height = Math.max(20.0F, 8.0F + lines.size() * 10.0F);
        PhazeRuntime.HudPlacement placement = PhazeRuntime.hud("coordinates_hud");
        float scale = hudScale(placement.scale());
        float x = position(placement.xRatio(), graphics.guiWidth(), width * scale);
        float y = position(placement.yRatio(), graphics.guiHeight(), height * scale);
        registerHudBounds("coordinates_hud", x, y, width * scale, height * scale, width);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        background(canvas, "coordinates_hud", width, height);
        boolean shadow = PhazeRuntime.bool("coordinates_hud", "Text Shadow");
        float textY = Math.max(4.0F, (height - lines.size() * 10.0F) * .5F);
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            int yi = Math.round(textY + i * 10.0F);
            if (!biome.isEmpty() && line.startsWith("Biome: ")) {
                graphics.text(client.font, "Biome: ", 5, yi, textColor("coordinates_hud"), shadow);
                graphics.text(client.font, biome, 5 + client.font.width("Biome: "), yi, biomeColor, shadow);
            } else {
                graphics.text(client.font, line, 5, yi, textColor("coordinates_hud"), shadow);
            }
        }
        if (showDirection) {
            float centerX = width - 13.0F;
            float facingY = height * .5F - 4.0F;
            drawCenteredVanilla(graphics, client, facing, centerX, facingY, 1.0F,
                    textColor("coordinates_hud"), shadow);
            if (showSigns) {
                float signOffset = Math.min(10.0F, Math.max(0.0F, height * .5F - 5.0F));
                float signScale = hideCoordinates ? .625F : 1.0F;
                String xSign = directionXSign(facing);
                String zSign = directionZSign(facing);
                if (!xSign.isEmpty()) drawCenteredVanilla(graphics, client, xSign, centerX,
                        facingY - signOffset, signScale, textColor("coordinates_hud"), shadow);
                if (!zSign.isEmpty()) drawCenteredVanilla(graphics, client, zSign, centerX,
                        facingY + signOffset, signScale, textColor("coordinates_hud"), shadow);
            }
        }
        graphics.pose().popMatrix();
    }

    private static void drawCenteredVanilla(GuiGraphicsExtractor graphics, Minecraft minecraft, String text,
                                             float centerX, float y, float scale, int color, boolean shadow) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(centerX, y);
        graphics.pose().scale(scale, scale);
        graphics.text(minecraft.font, text, -minecraft.font.width(text) / 2, 0, color, shadow);
        graphics.pose().popMatrix();
    }

    private static String facing8(float yaw) {
        float angle = Mth.wrapDegrees(yaw);
        if (angle < 0.0F) angle += 360.0F;
        if (angle >= 337.5F || angle < 22.5F) return "S";
        if (angle < 67.5F) return "SW";
        if (angle < 112.5F) return "W";
        if (angle < 157.5F) return "NW";
        if (angle < 202.5F) return "N";
        if (angle < 247.5F) return "NE";
        if (angle < 292.5F) return "E";
        return "SE";
    }

    private static String directionXSign(String facing) {
        return switch (facing) {
            case "E", "NE", "SE" -> "+";
            case "W", "NW", "SW" -> "-";
            default -> "";
        };
    }

    private static String directionZSign(String facing) {
        return switch (facing) {
            case "S", "SE", "SW" -> "+";
            case "N", "NE", "NW" -> "-";
            default -> "";
        };
    }

    private static String titleCase(String value) {
        StringBuilder result = new StringBuilder();
        for (String part : value.replace('_', ' ').split(" ")) {
            if (part.isEmpty()) continue;
            if (!result.isEmpty()) result.append(' ');
            result.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return result.isEmpty() ? value : result.toString();
    }

    private static int biomeColor(String biome) {
        return switch (biome) {
            case "river", "frozen_river", "ocean", "deep_ocean", "cold_ocean", "deep_cold_ocean",
                    "lukewarm_ocean", "deep_lukewarm_ocean" -> 0xFF55AAFF;
            case "desert", "beach" -> 0xFFFFDD55;
            case "plains", "sunflower_plains", "meadow" -> 0xFF88DD44;
            case "forest", "flower_forest", "birch_forest", "old_growth_birch_forest" -> 0xFF44BB33;
            case "snowy_taiga", "snowy_plains", "ice_spikes", "snowy_slopes", "frozen_peaks" -> 0xFFFFFFFF;
            case "the_nether", "nether_wastes", "crimson_forest" -> 0xFFFF5533;
            case "warped_forest" -> 0xFF22BBAA;
            case "the_end", "end_highlands", "end_midlands", "end_barrens", "small_end_islands" -> 0xFFDDDD88;
            default -> 0xFFFFFF55;
        };
    }

    private static void waila(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("waila_hud")) return;
        HitResult hit = minecraft.hitResult;
        List<String> lines = new ArrayList<>(5);
        ItemStack icon = ItemStack.EMPTY;
        boolean showIcon = PhazeRuntime.multiContains("waila_hud", "Info Items", "Show Icon");
        boolean always = PhazeRuntime.multiContains("waila_hud", "Info Items", "Always Show");
        if (hit == null || hit.getType() == HitResult.Type.MISS) {
            if (!always) return;
            lines.add("No target");
            if (showIcon) icon = new ItemStack(Items.BARRIER);
        } else if (hit instanceof BlockHitResult blockHit) {
            BlockPos pos = blockHit.getBlockPos();
            BlockState state = minecraft.level.getBlockState(pos);
            lines.add(state.getBlock().getName().getString());
            if (PhazeRuntime.multiContains("waila_hud", "Info Items", "Show Coordinates")
                    && !(PhazeRuntime.enabled("streamer_mode") && PhazeRuntime.bool("streamer_mode", "Hide Coordinates"))) {
                lines.add("(" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")");
            }
            if (PhazeRuntime.multiContains("waila_hud", "Info Items", "Show Correct Tool")) {
                lines.add("Correct Tool: " + correctTool(state));
            }
            if (PhazeRuntime.multiContains("waila_hud", "Info Items", "Show Break Time")) {
                lines.add("Break Time: " + breakTime(minecraft, state, pos));
            }
            if (showIcon && state.getBlock().asItem() != Items.AIR) icon = new ItemStack(state.getBlock().asItem());
        } else if (minecraft.hitResult instanceof EntityHitResult entityHit) {
            if (!PhazeRuntime.multiContains("waila_hud", "Info Items", "Show Entities")) return;
            lines.add(entityHit.getEntity().getName().getString());
            lines.add("Type: " + entityHit.getEntity().getType().getDescription().getString());
            if (showIcon && entityHit.getEntity() instanceof ItemFrame frame && !frame.getItem().isEmpty()) {
                icon = frame.getItem();
            } else if (showIcon) {
                icon = SpawnEggItem.byId(entityHit.getEntity().getType())
                        .map(holder -> new ItemStack(holder.value())).orElseGet(() -> new ItemStack(Items.BARRIER));
            }
        }
        if (lines.isEmpty()) return;
        renderWaila(canvas, graphics, lines, icon);
    }

    private static String correctTool(BlockState state) {
        String tier = state.is(BlockTags.NEEDS_DIAMOND_TOOL) ? "Diamond "
                : state.is(BlockTags.NEEDS_IRON_TOOL) ? "Iron "
                : state.is(BlockTags.NEEDS_STONE_TOOL) ? "Stone " : "";
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) return tier + "Pickaxe";
        if (state.is(BlockTags.MINEABLE_WITH_AXE)) return tier + "Axe";
        if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) return tier + "Shovel";
        if (state.is(BlockTags.MINEABLE_WITH_HOE)) return tier + "Hoe";
        if (state.is(BlockTags.SWORD_EFFICIENT)) return "Sword";
        return "Hand";
    }

    private static String breakTime(Minecraft minecraft, BlockState state, BlockPos pos) {
        if (minecraft.player.isCreative()) return "Instant";
        float hardness = state.getDestroySpeed(minecraft.level, pos);
        if (hardness < 0.0F) return "Never";
        if (hardness == 0.0F) return "Instant";
        float speed = minecraft.player.getDestroySpeed(state);
        if (speed <= 0.0F) return "Never";
        int divider = minecraft.player.hasCorrectToolForDrops(state) ? 30 : 100;
        float seconds = hardness / speed * divider / 20.0F;
        return seconds < .05F ? "Instant" : String.format(Locale.ROOT, "%.2fs", seconds);
    }

    private static void renderWaila(PhazeCanvas canvas, GuiGraphicsExtractor graphics,
                                    List<String> sourceLines, ItemStack icon) {
        Minecraft minecraft = Minecraft.getInstance();
        List<String> lines = new ArrayList<>(sourceLines);
        if (!PhazeRuntime.bool("waila_hud", "Background") && PhazeRuntime.bool("waila_hud", "Show Brackets")) {
            lines.set(0, '[' + lines.getFirst());
            int last = lines.size() - 1;
            lines.set(last, lines.get(last) + ']');
        }
        boolean noTarget = sourceLines.size() == 1 && sourceLines.getFirst().equals("No target");
        float lineHeight = 10.0F;
        float height = noTarget ? 20.0F : lines.size() * lineHeight + 2.0F;
        float iconSize = icon.isEmpty() ? 0.0F : Math.max(8.0F, Math.min(lineHeight * 2.0F / 1.1F, height - 4.0F));
        float iconOffset = icon.isEmpty() ? 0.0F : iconSize + 3.0F;
        float maxText = 0.0F;
        for (String line : lines) maxText = Math.max(maxText, minecraft.font.width(line));
        float width = iconOffset + maxText + 10.0F;
        PhazeRuntime.HudPlacement placement = PhazeRuntime.hud("waila_hud");
        float scale = hudScale(placement.scale());
        float x = position(placement.xRatio(), graphics.guiWidth(), width * scale);
        float y = position(placement.yRatio(), graphics.guiHeight(), height * scale);
        registerHudBounds("waila_hud", x, y, width * scale, height * scale, width);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y - (noTarget ? 0.0F : 4.0F * scale));
        graphics.pose().scale(scale, scale);
        background(canvas, "waila_hud", width, height);
        if (!icon.isEmpty()) {
            graphics.pose().pushMatrix();
            graphics.pose().translate(5.0F, (height - iconSize) * .5F);
            float itemScale = iconSize / 16.0F;
            graphics.pose().scale(itemScale, itemScale);
            graphics.item(icon, 0, 0);
            graphics.pose().popMatrix();
        }
        float textX = iconOffset + 8.0F;
        float textY = (height - lines.size() * lineHeight) * .5F + 1.0F;
        for (int i = 0; i < lines.size(); i++) {
            graphics.text(minecraft.font, lines.get(i), Math.round(textX), Math.round(textY + i * lineHeight),
                    textColor("waila_hud"), PhazeRuntime.bool("waila_hud", "Text Shadow"));
        }
        graphics.pose().popMatrix();
    }

    private static void health(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("health_indicator")) return;
        LivingEntity living = ClientModuleHooks.healthTarget();
        boolean editorPreview = living == null && minecraft.gui.screen() instanceof ChatScreen;
        if (living == null && !editorPreview) return;
        float hp = living == null ? 20.0F : living.getHealth();
        int wholeHp = (int)hp;
        String text = PhazeRuntime.bool("health_indicator", "HP Prefix")
                ? "HP " + wholeHp
                : Integer.toString(wholeHp);
        int color = TEXT;
        if (!editorPreview && PhazeRuntime.bool("health_indicator", "Color By HP")) {
            color = hp <= 5.0F ? 0xFFFF5555
                    : hp <= 10.0F ? 0xFFFFAA00
                    : hp <= 15.0F ? 0xFFFFFF55
                    : hp <= 20.0F ? 0xFF55FF55
                    : 0xFF00AA00;
        }
        drawCard(canvas, graphics, "health_indicator", List.of(text), color);
    }

    private static void potions(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("potion_hud")) return;
        List<MobEffectInstance> effects = new ArrayList<>(minecraft.player.getActiveEffects());
        effects.sort(Comparator.comparing(effect -> effect.getEffect().value().getDisplayName().getString()));
        boolean sample = effects.isEmpty() && minecraft.gui.screen() instanceof ChatScreen;
        if (effects.isEmpty() && !sample) return;

        int rows = sample ? 1 : effects.size();
        List<String> names = new ArrayList<>(rows);
        List<String> durations = new ArrayList<>(rows);
        if (sample) {
            names.add("Speed II");
            durations.add("01:30");
        } else {
            for (MobEffectInstance effect : effects) {
                String name = effect.getEffect().value().getDisplayName().getString();
                if (effect.getAmplifier() >= 1) name += " " + roman(effect.getAmplifier() + 1);
                names.add(name);
                durations.add(effect.isInfiniteDuration() ? "∞" : effectDuration(effect));
            }
        }

        float textX = 27.0F;
        float width = 91.0F;
        for (int index = 0; index < rows; index++) {
            width = Math.max(width, textX + Math.max(minecraft.font.width(names.get(index)),
                    minecraft.font.width(durations.get(index))) + 3.0F);
        }
        float height = rows * 24.0F + 4.0F;
        PhazeRuntime.HudPlacement placement = PhazeRuntime.hud("potion_hud");
        float scale = hudScale(placement.scale());
        float x = position(placement.xRatio(), graphics.guiWidth(), width * scale);
        float y = position(placement.yRatio(), graphics.guiHeight(), height * scale);
        registerHudBounds("potion_hud", x, y, width * scale, height * scale, width);

        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        background(canvas, "potion_hud", width, height);
        boolean shadow = PhazeRuntime.bool("potion_hud", "Text Shadow");
        for (int index = 0; index < rows; index++) {
            int rowY = 4 + index * 24;
            if (sample) {
                graphics.item(new ItemStack(Items.POTION), 6, rowY + 2);
            } else {
                canvas.texture(effectTexture(effects.get(index)), 6.0F, rowY + 2.0F,
                        18.0F, 18.0F, 0.0F, 0.0F, 1.0F, 1.0F);
            }
            int nameColor = textColor("potion_hud");
            if (!sample && PhazeRuntime.bool("potion_hud", "Color By Type")) {
                MobEffectCategory category = effects.get(index).getEffect().value().getCategory();
                if (category == MobEffectCategory.BENEFICIAL) nameColor = 0xFF55FF55;
                else if (category == MobEffectCategory.HARMFUL) nameColor = 0xFFFF5555;
            }
            if (!sample && PhazeRuntime.bool("potion_hud", "Flash On Expiry")
                    && !effects.get(index).isInfiniteDuration() && effects.get(index).getDuration() < 200) {
                float pulse = .5F + .5F * (float)Math.sin(System.nanoTime() / 200_000_000.0);
                nameColor = alpha(nameColor, Math.round(255.0F * (.45F + .55F * pulse)));
            }
            graphics.text(minecraft.font, names.get(index), Math.round(textX), rowY + 2, nameColor, shadow);
            graphics.text(minecraft.font, durations.get(index), Math.round(textX), rowY + 12,
                    textColor("potion_hud"), shadow);
        }
        graphics.pose().popMatrix();
    }

    private static void armor(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("armor_hud")) return;
        List<ItemStack> stacks = new ArrayList<>(5);
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = minecraft.player.getItemBySlot(slot);
            if (!stack.isEmpty()) stacks.add(stack);
        }
        ItemStack offhand = minecraft.player.getItemBySlot(EquipmentSlot.OFFHAND);
        if (offhand.is(Items.SHIELD)) stacks.add(offhand);
        if (stacks.isEmpty() && minecraft.gui.screen() instanceof ChatScreen) {
            stacks.add(new ItemStack(Items.DIAMOND_HELMET));
            stacks.add(new ItemStack(Items.DIAMOND_CHESTPLATE));
            stacks.add(new ItemStack(Items.DIAMOND_LEGGINGS));
            stacks.add(new ItemStack(Items.DIAMOND_BOOTS));
        }
        if (stacks.isEmpty()) return;

        List<String> durability = new ArrayList<>(stacks.size());
        int maxTextWidth = 0;
        boolean percent = PhazeRuntime.text("armor_hud", "Durability Mode").equalsIgnoreCase("Percent");
        for (ItemStack stack : stacks) {
            int maximum = Math.max(1, stack.getMaxDamage());
            int remaining = stack.isDamageableItem() ? Math.max(0, maximum - stack.getDamageValue()) : maximum;
            String value = percent ? Math.round(remaining * 100.0F / maximum) + "%" : Integer.toString(remaining);
            durability.add(value);
            maxTextWidth = Math.max(maxTextWidth, minecraft.font.width(value));
        }

        float width = 16.0F + 3.0F + maxTextWidth + 2.0F;
        float height = stacks.size() * 18.0F;
        PhazeRuntime.HudPlacement placement = PhazeRuntime.hud("armor_hud");
        float scale = hudScale(placement.scale());
        float x = position(placement.xRatio(), graphics.guiWidth(), width * scale);
        float y = position(placement.yRatio(), graphics.guiHeight(), height * scale);
        registerHudBounds("armor_hud", x, y, width * scale, height * scale, width);
        boolean textOnLeft = x > graphics.guiWidth() * .5F;

        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        background(canvas, "armor_hud", width, height);
        boolean shadow = PhazeRuntime.bool("armor_hud", "Text Shadow");
        for (int i = 0; i < stacks.size(); i++) {
            ItemStack stack = stacks.get(i);
            String value = durability.get(i);
            int textWidth = minecraft.font.width(value);
            int iconX = textOnLeft ? 2 + maxTextWidth + 3 : 0;
            int textX = textOnLeft ? 2 + maxTextWidth - textWidth : 19;
            int rowY = i * 18;
            graphics.item(stack, iconX, rowY + 1);
            float ratio = (stack.getMaxDamage() - stack.getDamageValue()) / (float)Math.max(1, stack.getMaxDamage());
            int color = !PhazeRuntime.bool("armor_hud", "Color By Durability") ? hudTextColor()
                    : durabilityColor(ratio);
            graphics.text(minecraft.font, value, textX, rowY + 4, color, shadow);
        }
        graphics.pose().popMatrix();
    }

    private static void inventory(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("inventory_hud")) return;
        List<ItemStack> stacks = minecraft.player.getInventory().getNonEquipmentItems();
        List<ItemStack> storage = stacks.subList(Math.min(9, stacks.size()), Math.min(36, stacks.size()));
        PhazeRuntime.HudPlacement placement = PhazeRuntime.hud("inventory_hud");
        float scale = hudScale(placement.scale());
        float width = 176.0F;
        float height = 68.0F;
        float x = position(placement.xRatio(), graphics.guiWidth(), width * scale);
        float y = position(placement.yRatio(), graphics.guiHeight(), height * scale);
        registerHudBounds("inventory_hud", x, y, width * scale, height * scale, width);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED,
                Identifier.fromNamespaceAndPath("phaze", "shulker_box_tooltip"), 0, 0, 176, 68);
        boolean counts = PhazeRuntime.bool("inventory_hud", "Item Counts");
        for (int index = 0; index < storage.size() && index < 27; index++) {
            ItemStack stack = storage.get(index);
            if (stack.isEmpty()) continue;
            int itemX = 8 + index % 9 * 18;
            int itemY = 8 + index / 9 * 18;
            graphics.item(stack, itemX, itemY);
            if (counts) {
                graphics.itemDecorations(minecraft.font, stack, itemX, itemY);
            }
        }
        graphics.pose().popMatrix();
    }

    private static void consumables(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("consumable")) return;
        ConsumableType[] types = {
                new ConsumableType("Snowball", Items.SNOWBALL),
                new ConsumableType("Egg", Items.EGG),
                new ConsumableType("Wind Charge", Items.WIND_CHARGE),
                new ConsumableType("Golden Apple", Items.GOLDEN_APPLE),
                new ConsumableType("Enchanted Golden Apple", Items.ENCHANTED_GOLDEN_APPLE),
                new ConsumableType("Arrow", Items.ARROW),
                new ConsumableType("Spectral Arrow", Items.SPECTRAL_ARROW),
                new ConsumableType("Tipped Arrow", Items.TIPPED_ARROW),
                new ConsumableType("Totem", Items.TOTEM_OF_UNDYING),
                new ConsumableType("Chorus Fruit", Items.CHORUS_FRUIT),
                new ConsumableType("Ender Pearl", Items.ENDER_PEARL),
                new ConsumableType("Firework Rocket", Items.FIREWORK_ROCKET),
                new ConsumableType("Experience Bottle", Items.EXPERIENCE_BOTTLE)
        };
        List<ItemStack> present = new ArrayList<>(types.length);
        List<ItemStack> preview = new ArrayList<>(types.length);
        Inventory inventory = minecraft.player.getInventory();
        for (ConsumableType type : types) {
            if (!PhazeRuntime.multiContains("consumable", "Item Types", type.settingName())) continue;
            int count = 0;
            for (ItemStack stack : inventory) if (stack.is(type.item())) count += stack.getCount();
            if (count > 0) {
                ItemStack stack = new ItemStack(type.item());
                stack.setCount(count);
                present.add(stack);
            }
            preview.add(new ItemStack(type.item()));
        }
        boolean editing = minecraft.gui.screen() instanceof ChatScreen;
        List<ItemStack> visible = !present.isEmpty() ? present : editing ? preview : List.of();
        if (visible.isEmpty() && editing) visible = List.of(new ItemStack(Items.GOLDEN_APPLE));
        if (visible.isEmpty()) return;
        drawConsumables(canvas, graphics, visible, PhazeRuntime.text("consumable", "Layout"),
                PhazeRuntime.bool("consumable", "Show Count"));
    }

    private static void drawConsumables(PhazeCanvas canvas, GuiGraphicsExtractor graphics,
                                        List<ItemStack> stacks, String layout, boolean counts) {
        int size = stacks.size();
        int columns;
        int rows;
        if (layout.equalsIgnoreCase("Column")) {
            columns = 1;
            rows = size;
        } else if (layout.equalsIgnoreCase("Table")) {
            columns = (int)Math.ceil(Math.sqrt(size));
            rows = (int)Math.ceil(size / (double)columns);
        } else {
            columns = size;
            rows = 1;
        }

        PhazeRuntime.HudPlacement placement = PhazeRuntime.hud("consumable");
        float scale = hudScale(placement.scale());
        float width = columns * 18.0F + 6.0F;
        float height = rows * 18.0F + 6.0F;
        float x = position(placement.xRatio(), graphics.guiWidth(), width * scale);
        float y = position(placement.yRatio(), graphics.guiHeight(), height * scale);
        registerHudBounds("consumable", x, y, width * scale, height * scale, width);

        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        background(canvas, "consumable", width, height);
        for (int index = 0; index < size; index++) {
            int row = layout.equalsIgnoreCase("Column") ? index
                    : layout.equalsIgnoreCase("Table") ? index / columns : 0;
            float column = layout.equalsIgnoreCase("Column") ? 0.0F
                    : layout.equalsIgnoreCase("Table") ? index % columns : index;
            if (layout.equalsIgnoreCase("Table")) {
                int itemsInRow = Math.min(columns, size - row * columns);
                column += (columns - itemsInRow) * .5F;
            }
            int itemX = Math.round(4.0F + column * 18.0F);
            int itemY = Math.round(3.0F + row * 18.0F);
            ItemStack stack = stacks.get(index);
            graphics.item(stack, itemX, itemY);
            if (counts && stack.getCount() > 1) {
                graphics.itemDecorations(Minecraft.getInstance().font, stack, itemX, itemY);
            }
        }
        graphics.pose().popMatrix();
    }

    private static Identifier effectTexture(MobEffectInstance effect) {
        Identifier id = effect.getEffect().unwrapKey()
                .map(key -> key.identifier())
                .orElse(Identifier.fromNamespaceAndPath("minecraft", "speed"));
        return Identifier.fromNamespaceAndPath(id.getNamespace(), "textures/mob_effect/" + id.getPath() + ".png");
    }

    private static String effectDuration(MobEffectInstance effect) {
        int seconds = Math.max(0, effect.getDuration() / 20);
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    private static String roman(int value) {
        return switch (value) {
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            case 6 -> "VI";
            case 7 -> "VII";
            case 8 -> "VIII";
            case 9 -> "IX";
            case 10 -> "X";
            default -> Integer.toString(value);
        };
    }

    private static void keystrokes(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("keystrokes_hud")) return;
        PhazeRuntime.HudPlacement placement = PhazeRuntime.hud("keystrokes_hud");
        float scale = hudScale(placement.scale());
        float width = 54, height = 63;
        float x = position(placement.xRatio(), graphics.guiWidth(), width * scale);
        float y = position(placement.yRatio(), graphics.guiHeight(), height * scale);
        registerHudBounds("keystrokes_hud", x, y, width * scale, height * scale, width);
        updateKeyProgress(minecraft);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        key(canvas, graphics, 20, 0, 16, 18, "W", KEY_PROGRESS[0], 4);
        key(canvas, graphics, 0, 19, 18, 18, "A", KEY_PROGRESS[1], 4);
        key(canvas, graphics, 19, 19, 16, 18, "S", KEY_PROGRESS[2], 4);
        key(canvas, graphics, 36, 19, 18, 18, "D", KEY_PROGRESS[3], 4);
        key(canvas, graphics, 0, 38, 54, 8, null, KEY_PROGRESS[6], 0);
        key(canvas, graphics, 0, 47, 26, 16, "LMB", KEY_PROGRESS[4], 3);
        key(canvas, graphics, 28, 47, 26, 16, "RMB", KEY_PROGRESS[5], 3);
        graphics.pose().popMatrix();
    }

    private static void updateKeyProgress(Minecraft minecraft) {
        long now = System.nanoTime();
        float dt = lastKeyFrame == 0L ? 1.0F / 60.0F
                : Mth.clamp((now - lastKeyFrame) / 1_000_000_000.0F, 0.0F, .1F);
        lastKeyFrame = now;
        long handle = minecraft.getWindow().handle();
        boolean rawLeft = GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean rawRight = GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        boolean[] down = {minecraft.options.keyUp.isDown(), minecraft.options.keyLeft.isDown(),
                minecraft.options.keyDown.isDown(), minecraft.options.keyRight.isDown(), rawLeft, rawRight,
                minecraft.options.keyJump.isDown()};
        float factor = 1.0F - (float)Math.exp(-16.0F * dt);
        for (int i = 0; i < KEY_PROGRESS.length; i++) {
            KEY_PROGRESS[i] += ((down[i] ? 1.0F : 0.0F) - KEY_PROGRESS[i]) * factor;
        }
    }

    private static void key(PhazeCanvas canvas, GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                            String label, float progress, float labelY) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        background(canvas, "keystrokes_hud", w, h);
        int activeAlpha = Math.round(185.0F * Mth.clamp(progress, 0.0F, 1.0F));
        if (activeAlpha > 0) {
            float rounding = (float)Math.max(0.0, Math.min(Math.min(w, h) * .5,
                    PhazeRuntime.number("keystrokes_hud", "Corner Rounding")));
            canvas.roundedRect(0, 0, w, h, rounding, 0.0F, alpha(0xFFFFFFFF, activeAlpha));
        }
        int color = progress > .45F ? 0xFF111111 : hudTextColor();
        if (label != null) {
            int textWidth = Minecraft.getInstance().font.width(label);
            float labelX = (w - textWidth) * .5F + 1.0F;
            if (label.equals("W")) labelX -= 1.0F;
            // GuiGraphics text coordinates are integers; carry the half-pixel
            // correction in the pose so it is not destroyed by Math.round.
            graphics.pose().pushMatrix();
            graphics.pose().translate(label.equals("W") ? -1.0F : -0.5F, 0.0F);
            graphics.text(Minecraft.getInstance().font, label, Math.round(labelX),
                    Math.round(labelY + 1.0F), color, PhazeRuntime.bool("keystrokes_hud", "Text Shadow"));
            graphics.pose().popMatrix();
        } else {
            graphics.fill(20, 2, 34, 3, alpha(color, 200));
        }
        graphics.pose().popMatrix();
    }

    private static void saturation(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("saturation")) return;
        if (minecraft.gameMode == null || !minecraft.gameMode.canHurtPlayer()) return;
        float level = Mth.clamp(minecraft.player.getFoodData().getSaturationLevel(), 0.0F, 20.0F);
        if (level <= 0.0F || minecraft.player.isSpectator()) return;
        int right = graphics.guiWidth() / 2 + 91;
        int top = graphics.guiHeight() - 39;
        boolean yellow = PhazeRuntime.text("saturation", "Style").equalsIgnoreCase("Yellow Bar");
        Identifier icons = Identifier.fromNamespaceAndPath("phaze", "textures/icons.png");
        Identifier empty = Identifier.fromNamespaceAndPath("minecraft", "hud/food_empty");
        Identifier half = Identifier.fromNamespaceAndPath("minecraft", "hud/food_half");
        Identifier full = Identifier.fromNamespaceAndPath("minecraft", "hud/food_full");
        int bars = (int)Math.ceil(level / 2.0F);
        for (int i = 0; i < bars; i++) {
            int x = right - i * 8 - 9;
            float amount = level / 2.0F - i;
            if (yellow) {
                int u = amount >= 1.0F ? 27 : amount > .5F ? 18 : amount > .25F ? 9 : 0;
                graphics.blit(RenderPipelines.GUI_TEXTURED, icons, x, top, (float)u, 0.0F,
                        9, 9, 256, 256);
            } else {
                int y = top - 10;
                if (amount < .5F) continue;
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, empty, x, y, 9, 9);
                if (amount >= 1.0F) graphics.blitSprite(RenderPipelines.GUI_TEXTURED, full, x, y, 9, 9);
                else if (amount >= .5F) graphics.blitSprite(RenderPipelines.GUI_TEXTURED, half, x, y, 9, 9);
            }
        }
    }

    private static void playerModel(PhazeCanvas canvas, GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PhazeRuntime.enabled("player_model_hud")) return;
        PhazeRuntime.HudPlacement placement = PhazeRuntime.hud("player_model_hud");
        float scale = hudScale(placement.scale());
        int width = Math.round(60.0F * scale);
        int height = Math.round(60.0F * scale);
        int x = Math.round(position(placement.xRatio(), graphics.guiWidth(), width));
        int y = Math.round(position(placement.yRatio(), graphics.guiHeight(), height));
        registerHudBounds("player_model_hud", x, y, width, height, 60.0F);
        float size = (float)Math.max(1, PhazeRuntime.number("player_model_hud", "Model Size")) * scale;
        float centerX = x + width * .5F;
        String mode = PhazeRuntime.text("player_model_hud", "Mode");
        Quaternionf body = new Quaternionf().rotateZ((float)Math.PI);
        Quaternionf head = new Quaternionf();
        float bodyYaw = 180.0F;
        float lookYaw = 0.0F;
        float lookPitch = 0.0F;
        if (mode.equalsIgnoreCase("Auto Rotate")) {
            float degrees = (float)(System.nanoTime() / 1_000_000_000.0
                    * Math.max(10.0, PhazeRuntime.number("player_model_hud", "Rotation Speed")));
            body.rotateY((float)Math.toRadians(degrees % 360.0F));
        } else if (mode.equalsIgnoreCase("Follow Mouse")
                && !(minecraft.gui.screen() instanceof ChatScreen)) {
            GLFW.glfwGetCursorPos(minecraft.getWindow().handle(), CURSOR_X, CURSOR_Y);
            float mouseX = (float)(CURSOR_X[0] * graphics.guiWidth() / minecraft.getWindow().getScreenWidth());
            float mouseY = (float)(CURSOR_Y[0] * graphics.guiHeight() / minecraft.getWindow().getScreenHeight());
            float dx = (centerX - mouseX) / 45.0F;
            float dy = ((y + height * .58F) - mouseY) / 45.0F;
            lookYaw = dx * 20.0F;
            lookPitch = -dy * 20.0F;
            bodyYaw += lookYaw;
            body.mul(new Quaternionf().rotateY((float)Math.toRadians(lookYaw)));
            head.rotateX((float)Math.toRadians(dy * 20.0F));
        }

        Pose previousPose = minecraft.player.getPose();
        AvatarRenderState state;
        try {
            minecraft.player.setPose(Pose.STANDING);
            state = (AvatarRenderState)minecraft.getEntityRenderDispatcher().extractEntity(
                    minecraft.player, minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        } finally {
            minecraft.player.setPose(previousPose);
        }
        state.bodyRot = bodyYaw;
        state.yRot = lookYaw;
        state.xRot = lookPitch;
        float renderScale = Math.max(.0001F, state.scale);
        state.boundingBoxWidth /= renderScale;
        state.boundingBoxHeight /= renderScale;
        state.scale = 1.0F;
        canvas.entity(state, size,
                new Vector3f(0.0F, state.boundingBoxHeight * .5F + .0625F, 0.0F),
                body, head, x, y, width, height);
    }

    private static void paperDoll(GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (!PaperDollRenderer.visible(minecraft)) return;
        PhazeRuntime.HudPlacement placement = PhazeRuntime.hud("paper_doll");
        float scale = Mth.clamp(placement.scale(), .25F, 8.0F);
        float width = 50 * scale, height = 60 * scale;
        float x = position(placement.xRatio(), graphics.guiWidth(), width);
        float y = position(placement.yRatio(), graphics.guiHeight(), height);
        registerHudBounds("paper_doll", x, y, width, height, 50);
        PaperDollRenderer.extract(graphics, minecraft, x, y, width, height, scale);
    }

    private static void drawItems(PhazeCanvas canvas, GuiGraphicsExtractor graphics, String moduleId,
                                  List<ItemStack> stacks, int columns, int rows, boolean counts) {
        if (stacks.isEmpty()) return;
        PhazeRuntime.HudPlacement placement = PhazeRuntime.hud(moduleId);
        float scale = hudScale(placement.scale());
        float width = columns * 18 + 4;
        float height = rows * 18 + 4;
        float x = position(placement.xRatio(), graphics.guiWidth(), width * scale);
        float y = position(placement.yRatio(), graphics.guiHeight(), height * scale);
        registerHudBounds(moduleId, x, y, width * scale, height * scale, width);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        background(canvas, moduleId, width, height);
        for (int i = 0; i < stacks.size() && i < columns * rows; i++) {
            ItemStack stack = stacks.get(i);
            if (stack.isEmpty()) continue;
            int itemX = 2 + i % columns * 18;
            int itemY = 2 + i / columns * 18;
            graphics.item(stack, itemX, itemY);
            if (counts && stack.getCount() > 1) {
                String count = Integer.toString(stack.getCount());
                canvas.bold(count, 4.5F, itemX + 16 - canvas.boldWidth(count, 4.5F), itemY + 11, TEXT);
            } else if (moduleId.equals("armor_hud") && stack.isDamageableItem()) {
                int remaining = stack.getMaxDamage() - stack.getDamageValue();
                float ratio = remaining / (float)Math.max(1, stack.getMaxDamage());
                String durability = PhazeRuntime.text("armor_hud", "Durability Mode").equalsIgnoreCase("Percent")
                        ? Math.round(ratio * 100.0F) + "%" : Integer.toString(remaining);
                int durabilityColor = !PhazeRuntime.bool("armor_hud", "Color By Durability") ? TEXT
                        : durabilityColor(ratio);
                canvas.bold(durability, 4.0F, itemX + 8.0F - canvas.boldWidth(durability, 4.0F) * .5F,
                        itemY + 12.0F, durabilityColor);
            }
        }
        graphics.pose().popMatrix();
    }

    private static void textHud(PhazeCanvas canvas, GuiGraphicsExtractor graphics, String moduleId, String text) {
        if (!PhazeRuntime.enabled(moduleId) || text == null || text.isBlank()) return;
        drawCard(canvas, graphics, moduleId, List.of(text), textColor(moduleId));
    }

    private static void componentTextHud(PhazeCanvas canvas, GuiGraphicsExtractor graphics,
                                         String moduleId, Component text) {
        if (!PhazeRuntime.enabled(moduleId) || text == null || text.getString().isBlank()) return;
        Minecraft minecraft = Minecraft.getInstance();
        PhazeRuntime.HudPlacement placement = PhazeRuntime.hud(moduleId);
        float scale = hudScale(placement.scale());
        float width = cardWidth(moduleId, List.of(text.getString()), minecraft.font.width(text));
        float height = 20.0F;
        float x = position(placement.xRatio(), graphics.guiWidth(), width * scale);
        float y = position(placement.yRatio(), graphics.guiHeight(), height * scale);
        registerHudBounds(moduleId, x, y, width * scale, height * scale, width);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        background(canvas, moduleId, width, height);
        int textX = Math.round((width - minecraft.font.width(text)) * .5F);
        graphics.text(minecraft.font, text, textX, 6, textColor(moduleId),
                PhazeRuntime.bool(moduleId, "Text Shadow"));
        graphics.pose().popMatrix();
    }

    private static CardGeometry drawCard(PhazeCanvas canvas, GuiGraphicsExtractor graphics, String moduleId,
                                          List<String> lines, int color) {
        if (lines.isEmpty()) return null;
        if (lines.size() == 1 && !PhazeRuntime.bool(moduleId, "Background")
                && PhazeRuntime.bool(moduleId, "Show Brackets")) lines = List.of('[' + lines.getFirst() + ']');
        Minecraft minecraft = Minecraft.getInstance();
        PhazeRuntime.HudPlacement placement = PhazeRuntime.hud(moduleId);
        float scale = hudScale(placement.scale());
        float width = 0.0F;
        for (String line : lines) width = Math.max(width, minecraft.font.width(line));
        width = cardWidth(moduleId, lines, width);
        float height = lines.size() == 1 ? 20.0F : Math.max(20.0F, 8.0F + lines.size() * 10.0F);
        float x = position(placement.xRatio(), graphics.guiWidth(), width * scale);
        float y = position(placement.yRatio(), graphics.guiHeight(), height * scale);
        registerHudBounds(moduleId, x, y, width * scale, height * scale, width);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        background(canvas, moduleId, width, height);
        boolean shadow = PhazeRuntime.bool(moduleId, "Text Shadow");
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            int textWidth = minecraft.font.width(line);
            float textX = lines.size() == 1 ? (width - textWidth) * .5F : 6.0F;
            float textY = lines.size() == 1 ? 6.0F : 4.0F + i * 10.0F;
            graphics.text(minecraft.font, line, Math.round(textX), Math.round(textY), color, shadow);
        }
        graphics.pose().popMatrix();
        return new CardGeometry(x, y, width * scale, height * scale);
    }

    private record CardGeometry(float x, float y, float width, float height) {
    }

    public static void close() {
        invalidateHudCache();
        ServerIconCache.release();
        PackDisplayCache.release();
    }

    private static float cardWidth(String moduleId, List<String> lines, float textWidth) {
        if (lines.size() != 1) return Math.max(60.0F, textWidth + 12.0F);
        if (moduleId.equals("fps_hud") || moduleId.equals("cps_hud")) return 60.0F;
        if (moduleId.equals("reach_hud")) return 66.0F;
        if (moduleId.equals("ping_hud")) return Math.max(48.0F, textWidth + 12.0F);
        float width = Math.max(44.0F, textWidth + 14.0F);
        String line = lines.getFirst();
        if (line.indexOf('A') >= 0 || line.indexOf('a') >= 0) width += 2.0F;
        return width;
    }

    private static void background(PhazeCanvas canvas, String moduleId, float width, float height) {
        if (!PhazeRuntime.bool(moduleId, "Background")) return;
        float rounding = (float)Math.max(0.0, Math.min(Math.min(width, height) * .5, PhazeRuntime.number(moduleId, "Corner Rounding")));
        drawHudBlur(canvas, moduleId, width, height, rounding);

        String preset = PhazeRuntime.text(moduleId, "Background Preset");
        int opacity = (int)Math.round(Mth.clamp(PhazeRuntime.number(moduleId, "Background Opacity"), 0.0, 100.0) * 2.55);
        if (preset.equalsIgnoreCase("Gradient")) {
            int first = animatedBackgroundColor(moduleId + "#gradient-start",
                    alpha(PhazeRuntime.color(moduleId, "Gradient Start Color", 0xFF1B4965), opacity));
            int second = animatedBackgroundColor(moduleId + "#gradient-end",
                    alpha(PhazeRuntime.color(moduleId, "Gradient End Color", 0xFF5FA8D3), opacity));
            float phase = gradientPhase(moduleId);
            String direction = PhazeRuntime.text(moduleId, "Gradient Direction");
            int[] corners = gradientCorners(first, second, direction, phase,
                    PhazeRuntime.number(moduleId, "Gradient Speed") > 0.0);
            canvas.roundedGradient(0, 0, width, height, rounding,
                    corners[0], corners[1], corners[2], corners[3]);
        } else {
            int color = preset.equalsIgnoreCase("Vanilla")
                    ? Minecraft.getInstance().options.getBackgroundColor(moduleId.equals("armor_hud") ? .3F : .5F)
                    : preset.equalsIgnoreCase("Custom Color")
                    ? alpha(PhazeRuntime.color(moduleId, "Custom Background Color", 0xFF203447), opacity)
                    : alpha(adjustBrightness(presetColor(preset),
                            (float)(PhazeRuntime.number(moduleId, "Color Brightness") / 100.0)), opacity);
            canvas.roundedRect(0, 0, width, height, rounding, .7F,
                    animatedBackgroundColor(moduleId + "#solid", color));
        }
    }

    private static void drawHudBlur(PhazeCanvas canvas, String moduleId,
                                    float width, float height, float rounding) {
        float blur = (float)Math.max(0.0, Math.min(32.0,
                PhazeRuntime.number(moduleId, "Background Blur Radius")));
        if (blur > 0.001F) {
            canvas.blur(0, 0, width, height, rounding,
                    maximumBlur <= 0.0F ? 1.0F : blur / maximumBlur, 1.0F);
        }
    }

    private static int animatedBackgroundColor(String key, int target) {
        long now = System.nanoTime();
        Integer current = ANIMATED_BACKGROUND_COLORS.get(key);
        Long previousTime = BACKGROUND_COLOR_TIMES.put(key, now);
        if (current == null || previousTime == null) {
            ANIMATED_BACKGROUND_COLORS.put(key, target);
            return target;
        }
        float dt = Mth.clamp((now - previousTime) / 1_000_000_000.0F, 0.0F, .1F);
        float progress = 1.0F - (float)Math.exp(-12.0F * dt);
        int value = mix(current, target, progress);
        if (value == target || colorDistance(value, target) <= 2) value = target;
        ANIMATED_BACKGROUND_COLORS.put(key, value);
        return value;
    }

    private static int colorDistance(int first, int second) {
        return Math.abs((first >>> 24) - (second >>> 24))
                + Math.abs(((first >>> 16) & 255) - ((second >>> 16) & 255))
                + Math.abs(((first >>> 8) & 255) - ((second >>> 8) & 255))
                + Math.abs((first & 255) - (second & 255));
    }

    private static float findMaximumBlur() {
        float maximum = 0.0F;
        String[] modules = {"armor_hud", "combo_counter_hud", "consumable", "coordinates_hud", "cps_hud",
                "day_counter_hud", "fps_hud", "inventory_hud", "keystrokes_hud", "memory_hud", "movement_speed_hud",
                "ping_hud", "potion_hud", "reach_hud", "server_address_hud",
                "session_time_hud", "sprint_hud", "time_hud", "tps_hud", "waila_hud", "health_indicator",
                "scoreboard_hud", "direction_hud", "pack_display_hud", "killstreak_hud"};
        for (String id : modules) {
            if (PhazeRuntime.enabled(id) && PhazeRuntime.bool(id, "Background")) {
                maximum = Math.max(maximum, (float)PhazeRuntime.number(id, "Background Blur Radius"));
            }
        }
        return Math.min(32.0F, maximum);
    }

    private static int textColor(String moduleId) {
        if (moduleId.equals("memory_hud") && PhazeRuntime.bool(moduleId, "Color Based On Usage")) {
            Runtime runtime = Runtime.getRuntime();
            double ratio = (runtime.totalMemory() - runtime.freeMemory()) / (double)Math.max(1L, runtime.maxMemory());
            return ratio >= .75 ? 0xFFFF0000 : ratio >= .50 ? 0xFFFFFF00 : 0xFF00FF00;
        }
        if (moduleId.equals("tps_hud") && PhazeRuntime.bool(moduleId, "Color By TPS")) {
            return tps >= 18.0 ? 0xFF55FF55 : tps >= 15.0 ? 0xFFFFFF55 : 0xFFFF5555;
        }
        if (moduleId.equals("ping_hud") && PhazeRuntime.bool(moduleId, "Dynamic Ping Color")) {
            int ping = 0;
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.getCurrentServer() == null) return 0xFFFFFF55;
            if (minecraft.player != null && minecraft.getConnection() != null) {
                PlayerInfo info = minecraft.getConnection().getPlayerInfo(minecraft.player.getUUID());
                if (info != null) ping = info.getLatency();
            }
            return ping < 60 ? 0xFF55FF55 : ping < 150 ? 0xFFFFFF55
                    : ping < 300 ? 0xFFFFAA00 : 0xFFFF5555;
        }
        return hudTextColor();
    }

    private static int hudTextColor() {
        return PhazeRuntime.globalColor("hudTextColor", 0xFFDFF58A);
    }

    private static float gradientPhase(String moduleId) {
        double speed = Math.max(0.0, PhazeRuntime.number(moduleId, "Gradient Speed"));
        return (float)((System.nanoTime() / 1_000_000_000.0 * speed * .5) % 1.0);
    }

    /** Corner samples of the exact 1.21.4 cosine gradient wave. */
    private static int[] gradientCorners(int first, int second, String direction,
                                         float phase, boolean animated) {
        return new int[]{
                gradientSample(first, second, direction, 0.0F, 0.0F, phase, animated),
                gradientSample(first, second, direction, 0.0F, 1.0F, phase, animated),
                gradientSample(first, second, direction, 1.0F, 1.0F, phase, animated),
                gradientSample(first, second, direction, 1.0F, 0.0F, phase, animated)
        };
    }

    private static int gradientSample(int first, int second, String direction,
                                      float x, float y, float phase, boolean animated) {
        if ("Pulse".equals(direction)) {
            return animated ? movingGradientColor(first, second, phase) : first;
        }
        float coordinate;
        float offset;
        switch (direction) {
            case "Right to Left" -> { coordinate = 1.0F - x; offset = phase; }
            case "Top to Bottom" -> { coordinate = y; offset = -phase; }
            case "Bottom to Top" -> { coordinate = 1.0F - y; offset = phase; }
            case "Diagonal Down" -> { coordinate = (x + y) * .5F; offset = -phase; }
            case "Diagonal Up" -> { coordinate = (x + 1.0F - y) * .5F; offset = -phase; }
            default -> { coordinate = x; offset = -phase; }
        }
        return animated
                ? movingGradientColor(first, second, coordinate + offset)
                : mix(first, second, Mth.clamp(coordinate, 0.0F, 1.0F));
    }

    private static int movingGradientColor(int first, int second, float coordinate) {
        float wrapped = coordinate - (float)Math.floor(coordinate);
        float progress = .5F - .5F * (float)Math.cos(wrapped * Math.PI * 2.0);
        return mix(first, second, progress);
    }

    private static int adjustBrightness(int color, float multiplier) {
        int r = Mth.clamp(Math.round(((color >>> 16) & 255) * multiplier), 0, 255);
        int g = Mth.clamp(Math.round(((color >>> 8) & 255) * multiplier), 0, 255);
        int b = Mth.clamp(Math.round((color & 255) * multiplier), 0, 255);
        return (color & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    private static int presetColor(String preset) {
        return switch (preset.toLowerCase(Locale.ROOT)) {
            case "lunar blue" -> 0xFF276A87;
            case "mocha gold" -> 0xFF8B6A3E;
            case "rose quartz" -> 0xFF9C596B;
            case "emerald frost" -> 0xFF237A66;
            case "arctic mint" -> 0xFF2A8B83;
            case "crimson silk" -> 0xFF8A3049;
            case "solar ember" -> 0xFFA3532D;
            case "midnight bloom" -> 0xFF4B426F;
            case "desert mirage" -> 0xFF8D7652;
            case "sapphire steel" -> 0xFF3B668A;
            case "velvet plum" -> 0xFF633B62;
            case "frosted peach" -> 0xFFA96F64;
            case "moss smoke" -> 0xFF536B55;
            case "polar night" -> 0xFF263B55;
            case "snow" -> 0xFFD8E2E0;
            case "obsidian" -> 0xFF25282D;
            case "nebula" -> 0xFF5A4380;
            case "coral" -> 0xFF9C4F4A;
            case "jade" -> 0xFF108B7D;
            case "sunset" -> 0xFFAC5A3D;
            case "violet" -> 0xFF684B91;
            case "ocean" -> 0xFF246C85;
            default -> 0xFF203D39;
        };
    }

    /** The nametag slider is linearly mapped onto the source's 30% alpha cap. */
    public static int nametagBackgroundColor() {
        String module = "nametag_hud";
        if (!PhazeRuntime.bool(module, "Background")) return 0;
        String preset = PhazeRuntime.text(module, "Background Preset");
        if (preset.equalsIgnoreCase("Vanilla")) return 0x4D000000;
        int opacity = (int)Math.round(Mth.clamp(PhazeRuntime.number(module, "Background Opacity"), 0, 100) * 2.55);
        int color;
        if (preset.equalsIgnoreCase("Gradient")) {
            int first = PhazeRuntime.color(module, "Gradient Start Color", 0xFF1B4965);
            int second = PhazeRuntime.color(module, "Gradient End Color", 0xFF5FA8D3);
            color = gradientSample(first, second, PhazeRuntime.text(module, "Gradient Direction"),
                    .5F, .5F, gradientPhase(module), PhazeRuntime.number(module, "Gradient Speed") > 0);
        } else if (preset.equalsIgnoreCase("Custom Color")) {
            color = PhazeRuntime.color(module, "Custom Background Color", 0xFF203447);
        } else {
            color = adjustBrightness(presetColor(preset),
                    (float)PhazeRuntime.number(module, "Color Brightness") / 100.0F);
        }
        return alpha(color, Math.round(opacity * .30F));
    }

    private static void beginHudEditor(GuiGraphicsExtractor graphics, Minecraft minecraft) {
        CURRENT_HUD_BOUNDS.clear();
        boolean editing = minecraft.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen;
        if (!editing) {
            editedHud = null;
            resizingHud = false;
            editorMouseWasDown = false;
            return;
        }

        GLFW.glfwGetCursorPos(minecraft.getWindow().handle(), CURSOR_X, CURSOR_Y);
        editorMouseX = (float)(CURSOR_X[0] * graphics.guiWidth()
                / Math.max(1, minecraft.getWindow().getScreenWidth()));
        editorMouseY = (float)(CURSOR_Y[0] * graphics.guiHeight()
                / Math.max(1, minecraft.getWindow().getScreenHeight()));
        boolean mouseDown = GLFW.glfwGetMouseButton(minecraft.getWindow().handle(), GLFW.GLFW_MOUSE_BUTTON_LEFT)
                == GLFW.GLFW_PRESS;

        if (editedHud != null) {
            HudBounds bounds = findHudBounds(LAST_HUD_BOUNDS, editedHud);
            if (!mouseDown || bounds == null) {
                editedHud = null;
                resizingHud = false;
            } else if (resizingHud) {
                float delta = ((editorMouseX - editorStartMouseX) + (editorMouseY - editorStartMouseY)) * .5F;
                float basis = Math.max(60.0F, bounds.baseWidth());
                float newScale = Mth.clamp(editorStartScale + delta * .9F / (basis * 2.0F),
                        editedHud.equals("paper_doll") ? .25F : .5F, 8.0F);
                PhazeRuntime.HudPlacement old = PhazeRuntime.hud(editedHud);
                PhazeRuntime.setHud(editedHud, old.xRatio(), old.yRatio(), newScale);
            } else {
                float newX = Mth.clamp(editorMouseX - editorOffsetX, 0.0F,
                        Math.max(0.0F, graphics.guiWidth() - bounds.width()));
                float newY = Mth.clamp(editorMouseY - editorOffsetY, 0.0F,
                        Math.max(0.0F, graphics.guiHeight() - bounds.height()));
                PhazeRuntime.HudPlacement old = PhazeRuntime.hud(editedHud);
                PhazeRuntime.setHud(editedHud, newX / Math.max(1.0F, graphics.guiWidth()),
                        newY / Math.max(1.0F, graphics.guiHeight()), old.scale());
            }
        }

        if (mouseDown && !editorMouseWasDown && editedHud == null) {
            for (int i = LAST_HUD_BOUNDS.size() - 1; i >= 0; i--) {
                HudBounds bounds = LAST_HUD_BOUNDS.get(i);
                float handle = handleSize(bounds);
                float handleX = bounds.x() + bounds.width() - handle * .5F;
                float handleY = bounds.y() + bounds.height() - handle * .5F;
                if (inside(editorMouseX, editorMouseY, handleX, handleY, handle, handle)) {
                    editedHud = bounds.moduleId();
                    resizingHud = true;
                    editorStartMouseX = editorMouseX;
                    editorStartMouseY = editorMouseY;
                    editorStartScale = PhazeRuntime.hud(editedHud).scale();
                    break;
                }
                if (inside(editorMouseX, editorMouseY, bounds.x(), bounds.y(), bounds.width(), bounds.height())) {
                    editedHud = bounds.moduleId();
                    resizingHud = false;
                    editorOffsetX = editorMouseX - bounds.x();
                    editorOffsetY = editorMouseY - bounds.y();
                    break;
                }
            }
        }
        editorMouseWasDown = mouseDown;
    }

    private static void finishHudEditor(GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (minecraft.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen) {
            long now = System.nanoTime();
            float dt = editorOutlineFrame == 0L ? 1.0F / 60.0F
                    : Mth.clamp((now - editorOutlineFrame) / 1_000_000_000.0F, 0.0F, .1F);
            editorOutlineFrame = now;
            float blend = 1.0F - (float)Math.exp(-14.0F * dt);
            for (HudBounds bounds : CURRENT_HUD_BOUNDS) {
                boolean active = bounds.moduleId().equals(editedHud);
                boolean near = inside(editorMouseX, editorMouseY, bounds.x() - 12.0F, bounds.y() - 12.0F,
                        bounds.width() + 24.0F, bounds.height() + 24.0F);
                float visibility = EDITOR_OUTLINE_ALPHA.getOrDefault(bounds.moduleId(), 0.0F);
                visibility += ((active || near ? 1.0F : 0.0F) - visibility) * blend;
                EDITOR_OUTLINE_ALPHA.put(bounds.moduleId(), visibility);
                float drag = EDITOR_DRAG_ALPHA.getOrDefault(bounds.moduleId(), 0.0F);
                drag += ((active ? 1.0F : 0.0F) - drag) * blend;
                EDITOR_DRAG_ALPHA.put(bounds.moduleId(), drag);
                if (visibility < .01F) continue;
                int left = Math.round(bounds.x());
                int top = Math.round(bounds.y());
                int right = Math.round(bounds.x() + bounds.width());
                int bottom = Math.round(bounds.y() + bounds.height());
                int outlineRgb = mixColor(0xFF72F7D4, 0xFFFFFFFF, drag);
                int outline = alpha(outlineRgb, Math.round(230.0F * visibility));
                graphics.fill(left, top, right, top + 1, outline);
                graphics.fill(left, bottom - 1, right, bottom, outline);
                // Vertical strokes stop before the horizontal ones, avoiding
                // the two-times-brighter corner pixels (the old "double line").
                graphics.fill(left, top + 1, left + 1, bottom - 1, outline);
                graphics.fill(right - 1, top + 1, right, bottom - 1, outline);

                int handle = Math.round(handleSize(bounds));
                int handleX = Math.round(bounds.x() + bounds.width() - handle * .5F);
                int handleY = Math.round(bounds.y() + bounds.height() - handle * .5F);
                graphics.fill(handleX, handleY, handleX + handle, handleY + handle,
                        alpha(mixColor(0xFF72F7D4, 0xFFFFFFFF, active && resizingHud ? drag : 0.0F),
                                Math.round(255.0F * visibility)));
            }
        } else {
            editorOutlineFrame = 0L;
            EDITOR_OUTLINE_ALPHA.clear();
            EDITOR_DRAG_ALPHA.clear();
        }
        LAST_HUD_BOUNDS.clear();
        LAST_HUD_BOUNDS.addAll(CURRENT_HUD_BOUNDS);
    }

    private static void registerHudBounds(String moduleId, float x, float y, float width, float height, float baseWidth) {
        CURRENT_HUD_BOUNDS.add(new HudBounds(moduleId, x, y, width, height, baseWidth));
    }

    private static HudBounds findHudBounds(List<HudBounds> bounds, String moduleId) {
        for (HudBounds value : bounds) if (value.moduleId().equals(moduleId)) return value;
        return null;
    }

    private static float handleSize(HudBounds bounds) {
        float renderScale = bounds.width() / Math.max(1.0F, bounds.baseWidth());
        return Mth.clamp(Math.round(5.0F * renderScale), 4.0F, 10.0F);
    }

    private static boolean inside(float mouseX, float mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseY >= y && mouseX <= x + width && mouseY <= y + height;
    }

    private record HudBounds(String moduleId, float x, float y, float width, float height, float baseWidth) { }

    private record ConsumableType(String settingName, Item item) { }

    private static float safeScale(float scale) {
        return Math.max(.5F, Math.min(8.0F, scale));
    }

    /** A stored scale of 1.0 is a true 1:1 GUI scale. */
    private static float hudScale(float scale) {
        return safeScale(scale);
    }

    private static int mixColor(int from, int to, float progress) {
        float t = Mth.clamp(progress, 0.0F, 1.0F);
        int r = Math.round(((from >>> 16) & 255) + (((to >>> 16) & 255) - ((from >>> 16) & 255)) * t);
        int g = Math.round(((from >>> 8) & 255) + (((to >>> 8) & 255) - ((from >>> 8) & 255)) * t);
        int b = Math.round((from & 255) + ((to & 255) - (from & 255)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Exact ArmorHud thresholds and vanilla-style colours from 1.21.4. */
    private static int durabilityColor(float remainingRatio) {
        if (remainingRatio > .75F) return 0xFF55FF55;
        if (remainingRatio > .25F) return 0xFFFFAA00;
        return 0xFFFF5555;
    }

    private static float position(float ratio, float screen, float size) {
        return Math.max(0.0F, Math.min(Math.max(0.0F, screen - size), ratio * screen));
    }

    private static int alpha(int color, int alpha) {
        return (Mth.clamp(alpha, 0, 255) << 24) | (color & 0x00FFFFFF);
    }

    private static int mix(int first, int second, float progress) {
        float p = Mth.clamp(progress, 0.0F, 1.0F);
        int a = Math.round(((first >>> 24) & 255) + (((second >>> 24) & 255) - ((first >>> 24) & 255)) * p);
        int r = Math.round(((first >>> 16) & 255) + (((second >>> 16) & 255) - ((first >>> 16) & 255)) * p);
        int g = Math.round(((first >>> 8) & 255) + (((second >>> 8) & 255) - ((first >>> 8) & 255)) * p);
        int b = Math.round((first & 255) + ((second & 255) - (first & 255)) * p);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
