package vorga.phazeclient.gui26;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.sounds.SoundEvents;

import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.util.Locale;
import java.util.UUID;
import java.util.IdentityHashMap;
import java.util.Map;

/** Lightweight tick/input state shared by the 26.2 module mixins. */
public final class ClientModuleHooks {
    private static boolean zoomKeyDown;
    private static boolean zoomActive;
    private static double zoomDivisor = 1.0;
    private static double zoomTarget = 1.0;
    private static double zoomLevel = 1.0;
    private static double zoomAnimationTarget = 1.0;
    private static double zoomAnimationFrom = 1.0;
    private static long zoomAnimationStarted;
    private static boolean zoomWasActive;
    private static boolean zoomIsZoomingIn;
    private static long lastZoomFrameNanos;
    private static float cinematicSmoothX;
    private static float cinematicSmoothY;
    private static float cinematicFrameAlpha = 1.0F;
    private static long lastLookNanos;
    private static long lastTickNanos;
    private static boolean wasDead;
    private static long autoGgAt;
    private static String autoGgMessage;
    private static String lastChat = "";
    private static long lastChatAt;
    private static Component lastChatStyled;
    private static String lastCollapsedRaw;
    private static int lastChatCount;
    private static long lastIncomingChatNanos;
    private static volatile int latestChatLineTick = Integer.MIN_VALUE;
    private static boolean changeHandKeyDown;
    private static final Map<Player, Long> RECENT_ATTACKS = new IdentityHashMap<>();
    private static Object attackWorld;
    private static LivingEntity healthTarget;
    private static long attackedAt;
    private static boolean sprintControlled;

    private ClientModuleHooks() {
    }

    public static void tick(Minecraft minecraft) {
        long now = System.nanoTime();
        double dt = lastTickNanos == 0L ? 0.05 : Math.min(0.1, (now - lastTickNanos) / 1_000_000_000.0);
        lastTickNanos = now;
        updateZoom(minecraft, dt);
        updateDeathCoords(minecraft);
        updateChangeHand(minecraft);
        updateAutoSprint(minecraft);
        updateAttackedPlayer(minecraft, now);
        DiscordPresence.tick(minecraft);
        if (autoGgAt != 0L && now >= autoGgAt && minecraft.getConnection() != null) {
            minecraft.getConnection().sendChat(autoGgMessage == null ? "GG" : autoGgMessage);
            autoGgAt = 0L;
            autoGgMessage = null;
        }
    }

    private static void updateAutoSprint(Minecraft minecraft) {
        if (minecraft.options == null) return;
        if (!PhazeRuntime.enabled("auto_sprint") || minecraft.player == null) {
            if (sprintControlled) minecraft.options.keySprint.setDown(false);
            sprintControlled = false;
            return;
        }
        minecraft.options.keySprint.setDown(true);
        sprintControlled = true;
        if (minecraft.player.input != null
                && minecraft.player.input.hasForwardImpulse()
                && !minecraft.player.isSprinting()
                && !minecraft.player.isShiftKeyDown()
                && !minecraft.player.isUsingItem()
                && minecraft.player.getFoodData().getFoodLevel() > 6) {
            minecraft.player.setSprinting(true);
        }
    }

    private static void updateChangeHand(Minecraft minecraft) {
        if (!PhazeRuntime.enabled("changehand") || minecraft.player == null) {
            changeHandKeyDown = false;
            return;
        }
        boolean uponImpact = PhazeRuntime.bool("changehand", "Upon Impact");
        if (uponImpact) {
            changeHandKeyDown = false;
            return;
        }
        if (minecraft.gui.screen() != null) {
            changeHandKeyDown = false;
            return;
        }
        int key = (int)Math.round(PhazeRuntime.number("changehand", "Bind"));
        boolean down = BindKeyUtil.down(minecraft, key);
        boolean trigger = down && !changeHandKeyDown;
        changeHandKeyDown = down;
        if (trigger) flipMainArm(minecraft);
    }

    private static void updateZoom(Minecraft minecraft, double dt) {
        int key = (int)Math.round(PhazeRuntime.number("zoom", "Keybind"));
        boolean pressed = BindKeyUtil.down(minecraft, key);
        boolean blockedByScreen = minecraft.gui.screen() != null;
        if (!PhazeRuntime.enabled("zoom") || minecraft.player == null || blockedByScreen) {
            zoomActive = false;
            // Consume the physical state while a screen is open. Holding the
            // bind in chat/Esc/ClickGUI must not activate zoom on close.
            zoomKeyDown = pressed;
        } else {
            boolean hold = PhazeRuntime.bool("zoom", "Hold");
            if (hold) zoomActive = pressed;
            else if (pressed && !zoomKeyDown) zoomActive = !zoomActive;
            zoomKeyDown = pressed;
        }
        if (zoomActive && !zoomWasActive) {
            if (!PhazeRuntime.bool("zoom", "Resume Zoom") || zoomLevel <= 1.0)
                zoomLevel = Math.max(2.0, PhazeRuntime.number("zoom", "Default Zoom"));
        }
        zoomTarget = zoomActive ? zoomLevel : 1.0;
        advanceZoomAnimation(System.nanoTime());
        zoomWasActive = zoomActive;
    }

    private static void updateDeathCoords(Minecraft minecraft) {
        if (minecraft.player == null) {
            wasDead = false;
            return;
        }
        boolean dead = minecraft.player.isDeadOrDying();
        if (dead && !wasDead && PhazeRuntime.enabled("death_coords")) {
            String prefix = PhazeRuntime.text("death_coords", "Prefix");
            int x = minecraft.player.blockPosition().getX();
            int y = minecraft.player.blockPosition().getY();
            int z = minecraft.player.blockPosition().getZ();
            String dimension = minecraft.level == null ? "unknown" : minecraft.level.dimension().identifier().getPath();
            String format = PhazeRuntime.text("death_coords", "Format");
            String coords = format.equalsIgnoreCase("Short") ? x + " " + y + " " + z
                    : "X: " + x + ", Y: " + y + ", Z: " + z + " (" + dimension + ')';
            String message = (prefix.isBlank() ? "[Death]" : prefix) + ' ' + coords;
            String outputMode = PhazeRuntime.text("death_coords", "Output Mode");
            if (!outputMode.equalsIgnoreCase("Clipboard")) {
                Component component = PhazeRuntime.bool("death_coords", "Color Message")
                        ? Component.literal(message).withStyle(ChatFormatting.RED)
                        : Component.literal(message);
                minecraft.gui.hud.getChat().addClientSystemMessage(component);
            }
            if (outputMode.equalsIgnoreCase("Clipboard") || outputMode.equalsIgnoreCase("Both")) {
                try {
                    String clipboard = x + " " + y + " " + z;
                    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(clipboard), null);
                } catch (Throwable ignored) { }
            }
            if (PhazeRuntime.bool("death_coords", "Play Sound")) {
                minecraft.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, .8F, 1.0F);
            }
        }
        wasDead = dead;
    }

    public static float applyZoom(float fov) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui.screen() != null) {
            resetZoomVisual();
            return fov;
        }
        // calculateFov is called on the render path. Advancing here instead of
        // only in the 20 TPS client tick removes the visible staircase which
        // made an otherwise time-based zoom look like a 10-20 FPS animation.
        advanceZoomAnimation(System.nanoTime());
        return (float)(fov / Math.max(1.0, zoomDivisor));
    }

    private static void advanceZoomAnimation(long now) {
        boolean activeChanged = zoomActive != zoomWasActive;
        boolean targetChanged = zoomActive && Math.abs(zoomAnimationTarget - zoomTarget) > .001;
        if (activeChanged || targetChanged) {
            zoomAnimationFrom = zoomDivisor;
            zoomAnimationTarget = zoomTarget;
            zoomAnimationStarted = now;
            zoomIsZoomingIn = zoomActive;
        }
        double duration = Math.max(0.05, zoomActive
                ? PhazeRuntime.number("zoom", "Zoom In Duration")
                : PhazeRuntime.number("zoom", "Zoom Out Duration"));
        String interpolation = PhazeRuntime.text("zoom",
                zoomIsZoomingIn ? "Zoom In Interpolation" : "Zoom Out Interpolation");
        if (interpolation.equalsIgnoreCase("Default")) {
            double dt = lastZoomFrameNanos == 0L ? 1.0 / 60.0
                    : Math.min(.1, Math.max(0.0, (now - lastZoomFrameNanos) / 1_000_000_000.0));
            double speed = 1.0 / duration;
            if (!zoomIsZoomingIn && zoomDivisor > 50.0)
                speed *= Math.min(zoomDivisor / 50.0, 5.0);
            double factor = Math.min(1.0, .45 * 20.0 * dt * speed);
            zoomDivisor += (zoomAnimationTarget - zoomDivisor) * factor;
            if (Math.abs(zoomAnimationTarget - zoomDivisor) < .0001)
                zoomDivisor = zoomAnimationTarget;
        } else {
            // 1.21.4 scales authored easing durations to the perceived length
            // of its legacy exponential Default curve.
            duration = Math.max(.01, duration * .35);
            double progress = zoomAnimationStarted == 0L ? 1.0
                    : Math.min(1.0, Math.max(0.0,
                    (now - zoomAnimationStarted) / 1_000_000_000.0 / duration));
            double eased = easing(progress, interpolation);
            zoomDivisor = zoomAnimationFrom + (zoomAnimationTarget - zoomAnimationFrom) * eased;
            if (progress >= 1.0) zoomDivisor = zoomAnimationTarget;
        }
        lastZoomFrameNanos = now;
        if (!Double.isFinite(zoomDivisor) || zoomDivisor < 1.0) zoomDivisor = 1.0;
        // Input can flip the bind between client ticks. Commit the direction
        // here on the render path so the next high-FPS frame continues the
        // same curve instead of restarting it until the next 20 TPS tick.
        zoomWasActive = zoomActive;
    }

    public static boolean zoomActive() {
        return zoomActive && Minecraft.getInstance().gui.screen() == null;
    }

    public static void scrollZoom(double scrollY) {
        if (!zoomActive() || scrollY == 0.0) return;
        double multiplier = Math.max(1.0, PhazeRuntime.number("zoom", "Scroll Multiplier"));
        double sensitivity = Math.max(0.05, PhazeRuntime.number("zoom", "Scroll Sensitivity"));
        double next = multiplier <= 1.0001
                ? zoomLevel + scrollY * (zoomLevel / 10.0) * sensitivity
                : zoomLevel * Math.pow(multiplier, scrollY * sensitivity);
        double max = PhazeRuntime.bool("zoom", "Enable Limits")
                ? Math.max(2.0, PhazeRuntime.number("zoom", "Max Zoom")) : 1.0e30;
        if (!Double.isFinite(next)) next = max;
        zoomTarget = Math.max(2.0, Math.min(max, next));
        zoomLevel = zoomTarget;
    }

    public static double zoomLookX(double value) {
        if (!zoomActive()) {
            cinematicSmoothX = cinematicSmoothY = 0.0F;
            lastLookNanos = 0L;
            return value;
        }
        long now = System.nanoTime();
        double dt = lastLookNanos == 0L ? 1.0 / 60.0
                : Math.min(.1, Math.max(0.0, (now - lastLookNanos) / 1_000_000_000.0));
        lastLookNanos = now;
        cinematicFrameAlpha = 1.0F - (float)Math.pow(1.0F - .15F, 60.0 * dt);
        if (!PhazeRuntime.bool("zoom", "Cinematic Camera")) return value / Math.max(2.0, zoomLevel);
        cinematicSmoothX += ((float)value - cinematicSmoothX) * cinematicFrameAlpha;
        return cinematicSmoothX / Math.max(2.0, zoomLevel);
    }

    public static double zoomLookY(double value) {
        if (!zoomActive()) return value;
        if (!PhazeRuntime.bool("zoom", "Cinematic Camera")) return value / Math.max(2.0, zoomLevel);
        cinematicSmoothY += ((float)value - cinematicSmoothY) * cinematicFrameAlpha;
        return cinematicSmoothY / Math.max(2.0, zoomLevel);
    }

    private static void resetZoomVisual() {
        zoomActive = false;
        zoomWasActive = false;
        zoomTarget = zoomAnimationTarget = zoomAnimationFrom = zoomDivisor = 1.0;
        zoomAnimationStarted = 0L;
        lastZoomFrameNanos = 0L;
        cinematicSmoothX = cinematicSmoothY = 0.0F;
        lastLookNanos = 0L;
    }

    public static double currentZoom() {
        return zoomDivisor;
    }

    public static String formattedZoomLevel() {
        double zoom = Math.max(2.0, zoomLevel);
        if (!Double.isFinite(zoom)) return "0x";
        int zeros = (int)Math.max(0, Math.floor(Math.log10(zoom)));
        if (zeros >= 15) return "1e+" + zeros + "x";
        if (Math.abs(zoom - Math.rint(zoom)) < .05)
            return Math.round(zoom) + "x";
        return String.format(Locale.ROOT, "%.1fx", zoom);
    }

    /** Immediate 1.21.4-style keyboard dispatch; returns true when consumed. */
    public static boolean onZoomKey(int key, int action) {
        int bind = (int)Math.round(PhazeRuntime.number("zoom", "Keybind"));
        if (bind < 0 || key != bind) return false;
        Minecraft minecraft = Minecraft.getInstance();
        if (action == org.lwjgl.glfw.GLFW.GLFW_PRESS) {
            if (PhazeRuntime.enabled("zoom") && minecraft.player != null
                    && minecraft.gui.screen() == null) {
                boolean next = PhazeRuntime.bool("zoom", "Hold") || !zoomActive;
                if (next && (!PhazeRuntime.bool("zoom", "Resume Zoom") || zoomLevel < 2.0))
                    zoomLevel = Math.max(2.0, PhazeRuntime.number("zoom", "Default Zoom"));
                zoomActive = next;
            }
            zoomKeyDown = true;
            return true;
        }
        if (action == org.lwjgl.glfw.GLFW.GLFW_RELEASE) {
            if (PhazeRuntime.bool("zoom", "Hold")) zoomActive = false;
            zoomKeyDown = false;
            return true;
        }
        return true;
    }

    public static void onScreenOpened() {
        resetZoomVisual();
    }

    private static double easing(double progress, String interpolation) {
        return AnimationEasing.apply((float)progress, interpolation);
    }

    public static String outgoingChat(String message) {
        if (message == null || message.isEmpty() || message.startsWith("/")
                || !PhazeRuntime.enabled("chat_helper") || !PhazeRuntime.bool("chat_helper", "Anti Caps")) return message;
        int letters = 0;
        int uppercase = 0;
        for (int i = 0; i < message.length(); i++) {
            char c = message.charAt(i);
            if (!Character.isLetter(c)) continue;
            letters++;
            if (Character.isUpperCase(c)) uppercase++;
        }
        return letters > 0 && uppercase >= letters * .75 ? message.toLowerCase(Locale.ROOT) : message;
    }

    public static void onChat(String raw) {
        lastIncomingChatNanos = System.nanoTime();
    }

    public static float chatAnimationProgress() {
        if (!PhazeRuntime.enabled("animations") || !PhazeRuntime.bool("animations", "Message Animation")) return 1.0F;
        double speed = Math.max(1.0, PhazeRuntime.number("animations", "Message Animation Speed"));
        double duration = 0.750 / speed;
        if (PhazeRuntime.text("animations", "Message Animation Type").equalsIgnoreCase("Left")) duration *= 4.0;
        double elapsed = (System.nanoTime() - lastIncomingChatNanos) / 1_000_000_000.0;
        double p = Math.max(0.0, Math.min(1.0, elapsed / duration));
        return (float)p;
    }

    public static void latestChatLine(int addedTime) {
        latestChatLineTick = addedTime;
    }

    public static boolean animateChatLine(net.minecraft.client.multiplayer.chat.GuiMessage.Line line) {
        return line != null && line.addedTime() == latestChatLineTick && chatAnimationProgress() < .999F;
    }

    public static float chatOffsetX() {
        if (!PhazeRuntime.text("animations", "Message Animation Type").equalsIgnoreCase("Left")) return 0.0F;
        float progress = AnimationEasing.apply(chatAnimationProgress(),
                PhazeRuntime.text("animations", "Left Slide Interpolation"));
        Minecraft minecraft = Minecraft.getInstance();
        int width = net.minecraft.client.gui.components.ChatComponent.getWidth(minecraft.options.chatWidth().get());
        return -width * (1.0F - progress);
    }

    public static float chatOffsetY() {
        if (PhazeRuntime.text("animations", "Message Animation Type").equalsIgnoreCase("Left")) return 0.0F;
        return Math.round(9.0F * .2F * (1.0F - chatAnimationProgress()));
    }

    public static void onAttack(Entity target) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && PhazeRuntime.enabled("changehand")
                && PhazeRuntime.bool("changehand", "Upon Impact")) {
            flipMainArm(minecraft);
        }
        if (target instanceof Player player && target != Minecraft.getInstance().player) {
            if (PhazeRuntime.enabled("auto_gg")) RECENT_ATTACKS.put(player, System.nanoTime());
            healthTarget = player;
            attackedAt = System.nanoTime();
        }
    }

    private static void flipMainArm(Minecraft minecraft) {
        HumanoidArm current = minecraft.player.getMainArm();
        minecraft.player.setMainArm(current == HumanoidArm.RIGHT
                ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
    }

    public static LivingEntity healthTarget() {
        if (!PhazeRuntime.enabled("health_indicator") || healthTarget == null || !healthTarget.isAlive()) return null;
        long keepNanos = Math.max(1L, Math.round(PhazeRuntime.number("health_indicator", "Target Delay")))
                * 1_000_000_000L;
        return System.nanoTime() - attackedAt <= keepNanos ? healthTarget : null;
    }

    private static void updateAttackedPlayer(Minecraft minecraft, long now) {
        if (attackWorld != minecraft.level || minecraft.player == null || !PhazeRuntime.enabled("auto_gg")) {
            RECENT_ATTACKS.clear();
            autoGgAt = 0L;
            autoGgMessage = null;
            if (attackWorld != minecraft.level) healthTarget = null;
            attackWorld = minecraft.level;
            return;
        }
        var iterator = RECENT_ATTACKS.entrySet().iterator();
        while (iterator.hasNext()) {
            var attack = iterator.next();
            if (now - attack.getValue() > 5_000_000_000L) {
                iterator.remove();
                continue;
            }
            Player player = attack.getKey();
            if (!player.isRemoved() && player.isAlive() && player.getHealth() > 0.0F) continue;
            if (autoGgAt == 0L) {
                long delayMs = Math.max(0L, Math.round(PhazeRuntime.number("auto_gg", "Delay (ms)")));
                autoGgAt = now + delayMs * 1_000_000L;
                autoGgMessage = PhazeRuntime.text("auto_gg", "Message");
                if (autoGgMessage.isBlank()) autoGgMessage = "GG";
            }
            iterator.remove();
        }
    }

    public static boolean shouldCollapseChat(String raw) {
        if (!PhazeRuntime.enabled("chat_helper") || !PhazeRuntime.bool("chat_helper", "Collapse Repeats")) return false;
        long now = System.nanoTime();
        boolean duplicate = raw.equals(lastChat) && now - lastChatAt < 10_000_000_000L;
        lastChat = raw;
        lastChatAt = now;
        return duplicate;
    }

    /** Call from ChatComponent.addMessage's component modifier with its two backing lists. */
    public static Component collapseChat(Component incoming,
            java.util.List<net.minecraft.client.multiplayer.chat.GuiMessage> messages,
            java.util.List<net.minecraft.client.multiplayer.chat.GuiMessage.Line> visible) {
        if (incoming == null || TranslationService.bypassing()
                || !PhazeRuntime.enabled("chat_helper") || !PhazeRuntime.bool("chat_helper", "Collapse Repeats")) {
            lastChatStyled = null;
            lastChatCount = 0;
            return incoming;
        }
        String raw = incoming.getString().replaceFirst(" \\(\\d+x\\)$", "");
        if (lastChatStyled == null || !raw.equals(lastCollapsedRaw)) {
            lastCollapsedRaw = raw;
            lastChatStyled = incoming;
            lastChatCount = 1;
            return incoming;
        }
        if (messages.isEmpty()) {
            lastChatStyled = incoming;
            lastChatCount = 1;
            return incoming;
        }
        var removed = messages.removeFirst();
        // 26.2 exposes the parent directly, so remove only this message's
        // wrapped rows even when unrelated messages arrived in the same tick.
        visible.removeIf(line -> line.parent() == removed);
        return lastChatStyled.copy().append(Component.literal(" (" + ++lastChatCount + "x)")
                .withStyle(ChatFormatting.RED));
    }
}
