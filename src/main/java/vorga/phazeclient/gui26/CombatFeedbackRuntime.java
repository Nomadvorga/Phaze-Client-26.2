package vorga.phazeclient.gui26;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Kill feedback and low-health warning, ported from the current 1.21.4 modules. */
public final class CombatFeedbackRuntime {
    private static final long ATTACK_WINDOW_MS = 2_500L;
    private static final int MASK_SIZE = 256;
    private static final Identifier VIGNETTE_MASK = Identifier.fromNamespaceAndPath("phaze", "low_health_vignette_mask");
    private static final SoundEvent HEARTBEAT = customSound("heartbeat");
    private static LivingEntity soundTarget;
    private static LivingEntity streakTarget;
    private static long soundHitAt;
    private static long streakHitAt;
    private static int streak;
    private static int highestStreak;
    private static Object world;
    private static boolean vignetteMaskReady;
    private static SimpleSoundInstance heartbeat;
    private static long lastHeartbeatAt;
    private static float heartbeatVolume = -1.0F;

    private CombatFeedbackRuntime() { }

    public static void onAttack(Entity entity) {
        if (!(entity instanceof LivingEntity living) || entity == Minecraft.getInstance().player) return;
        long now = System.currentTimeMillis();
        if (PhazeRuntime.enabled("kill_sounds")) {
            soundTarget = living;
            soundHitAt = now;
        }
        if (PhazeRuntime.enabled("killstreak_hud")) {
            streakTarget = living;
            streakHitAt = now;
        }
    }

    public static void tick(Minecraft minecraft) {
        if (world != minecraft.level) {
            world = minecraft.level;
            soundTarget = streakTarget = null;
            streak = highestStreak = 0;
            stopHeartbeat(minecraft);
        }
        if (minecraft.player == null || minecraft.level == null) {
            soundTarget = streakTarget = null;
            stopHeartbeat(minecraft);
            return;
        }
        long now = System.currentTimeMillis();
        if (!PhazeRuntime.enabled("kill_sounds") || now - soundHitAt > ATTACK_WINDOW_MS) soundTarget = null;
        if (!PhazeRuntime.enabled("killstreak_hud") || now - streakHitAt > ATTACK_WINDOW_MS) streakTarget = null;
        if (minecraft.player.isDeadOrDying()) {
            streak = 0;
            streakTarget = null;
        }
        if (soundTarget != null && killed(soundTarget)) {
            if (!PhazeRuntime.bool("kill_sounds", "Players Only") || soundTarget instanceof Player)
                playKillSound(minecraft);
            soundTarget = null;
        }
        if (streakTarget != null && killed(streakTarget)) {
            if (!PhazeRuntime.bool("killstreak_hud", "Players Only") || streakTarget instanceof Player) {
                streak++;
                highestStreak = Math.max(highestStreak, streak);
            }
            streakTarget = null;
        }
        updateHeartbeat(minecraft, now);
    }

    /** Entity event 3 is a confirmed death, including before the next health update. */
    public static void onDeathEvent(Entity entity) {
        if (entity == null) return;
        Minecraft minecraft = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (entity == minecraft.player) {
            streak = 0;
            streakTarget = null;
        }
        if (entity == soundTarget && PhazeRuntime.enabled("kill_sounds") && now - soundHitAt <= ATTACK_WINDOW_MS) {
            if (!PhazeRuntime.bool("kill_sounds", "Players Only") || entity instanceof Player) playKillSound(minecraft);
            soundTarget = null;
        }
        if (entity == streakTarget && PhazeRuntime.enabled("killstreak_hud") && now - streakHitAt <= ATTACK_WINDOW_MS) {
            if (!PhazeRuntime.bool("killstreak_hud", "Players Only") || entity instanceof Player) {
                streak++;
                highestStreak = Math.max(highestStreak, streak);
            }
            streakTarget = null;
        }
    }

    public static int killStreak() { return streak; }
    public static int highestKillStreak() { return highestStreak; }

    private static boolean killed(LivingEntity entity) {
        return entity.isDeadOrDying() || entity.getHealth() <= 0.0F;
    }

    private static SoundEvent customSound(String path) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("phaze", path));
    }

    private static void playKillSound(Minecraft minecraft) {
        SoundEvent sound = switch (PhazeRuntime.text("kill_sounds", "Sound")) {
            case "Laser" -> customSound("kill_laser");
            case "Ding" -> customSound("kill_ding");
            case "Destroy" -> customSound("kill_destroy");
            case "Hit" -> customSound("kill_hit");
            case "Pop" -> customSound("kill_pop");
            case "Crunch" -> customSound("kill_crunch");
            case "Bell" -> SoundEvents.BELL_BLOCK;
            case "Orb XP" -> SoundEvents.EXPERIENCE_ORB_PICKUP;
            case "Level Up" -> SoundEvents.PLAYER_LEVELUP;
            case "Anvil" -> SoundEvents.ANVIL_LAND;
            default -> SoundEvents.NOTE_BLOCK_PLING.value();
        };
        float volume = (float)Mth.clamp(PhazeRuntime.number("kill_sounds", "Volume") / 100.0, .1, 1.0);
        float pitch = (float)Mth.clamp(PhazeRuntime.number("kill_sounds", "Pitch"), .5, 2.0);
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    private static float criticalRatio(Minecraft minecraft) {
        if (!PhazeRuntime.enabled("low_health_warning") || minecraft.player == null
                || minecraft.player.isCreative() || minecraft.player.isSpectator()) return -1.0F;
        float hp = minecraft.player.getHealth();
        float threshold = (float)Math.max(2.0, PhazeRuntime.number("low_health_warning", "Threshold (HP)"));
        return hp <= 0.0F || hp > threshold ? -1.0F : Mth.clamp(hp / threshold, 0.0F, 1.0F);
    }

    private static void updateHeartbeat(Minecraft minecraft, long now) {
        float ratio = criticalRatio(minecraft);
        if (ratio < 0.0F || !PhazeRuntime.bool("low_health_warning", "Heartbeat Sound")) {
            stopHeartbeat(minecraft);
            return;
        }
        long interval = (long)(1_100 - (1.0F - ratio) * 550);
        float volume = (float)Mth.clamp(PhazeRuntime.number("low_health_warning", "Sound Volume") / 100.0, .1, 1.0)
                * (.6F + (1.0F - ratio) * .4F);
        if (heartbeat != null && Math.abs(volume - heartbeatVolume) > .001F) {
            stopHeartbeat(minecraft);
            lastHeartbeatAt = now - interval;
        }
        if ((heartbeat == null || !minecraft.getSoundManager().isActive(heartbeat))
                && now - lastHeartbeatAt >= interval) {
            stopHeartbeat(minecraft);
            lastHeartbeatAt = now;
            heartbeatVolume = volume;
            heartbeat = SimpleSoundInstance.forUI(HEARTBEAT, .95F + (1.0F - ratio) * .25F, volume);
            minecraft.getSoundManager().play(heartbeat);
        }
    }

    public static void stopHeartbeat(Minecraft minecraft) {
        if (heartbeat != null) minecraft.getSoundManager().stop(heartbeat);
        heartbeat = null;
        lastHeartbeatAt = 0L;
        heartbeatVolume = -1.0F;
    }

    /** Render before other HUD elements; true means the custom warning is visible. */
    public static boolean renderLowHealth(GuiGraphicsExtractor graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        float ratio = criticalRatio(minecraft);
        if (ratio < 0.0F) return false;
        double speed = PhazeRuntime.number("low_health_warning", "Pulse Speed") * (1.0F + (1.0F - ratio) * .8F);
        double time = System.currentTimeMillis() / 1_000.0 * speed;
        float pulse = (float)((Math.sin(time * Math.PI * 2.0) + 1.0) * .5);
        int argb = PhazeRuntime.color("low_health_warning", "Color", 0xD9FF1111);
        int alpha = Math.round((.4F + .6F * pulse) * (argb >>> 24));
        if (alpha <= 0) return false;
        ensureVignetteMask(minecraft);
        graphics.blit(RenderPipelines.GUI_TEXTURED, VIGNETTE_MASK, 0, 0, 0.0F, 0.0F,
                graphics.guiWidth(), graphics.guiHeight(), MASK_SIZE, MASK_SIZE, MASK_SIZE, MASK_SIZE,
                alpha << 24 | argb & 0xFFFFFF);
        return true;
    }

    private static void ensureVignetteMask(Minecraft minecraft) {
        if (vignetteMaskReady) return;
        NativeImage image = new NativeImage(MASK_SIZE, MASK_SIZE, false);
        float center = (MASK_SIZE - 1) / 2.0F;
        for (int y = 0; y < MASK_SIZE; y++) {
            for (int x = 0; x < MASK_SIZE; x++) {
                float dx = (x - center) / center;
                float dy = (y - center) / center;
                float distance = Mth.clamp((float)Math.sqrt(dx * dx + dy * dy), 0.0F, 1.0F);
                int alpha = Math.round(Mth.clamp((distance - .42F) / .58F, 0.0F, 1.0F) * 255);
                image.setPixel(x, y, alpha << 24 | 0xFFFFFF);
            }
        }
        DynamicTexture texture = new VignetteTexture(image);
        minecraft.getTextureManager().register(VIGNETTE_MASK, texture);
        vignetteMaskReady = true;
    }

    private static final class VignetteTexture extends DynamicTexture {
        private VignetteTexture(NativeImage image) {
            super(() -> "Phaze low health vignette", image);
            sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }
    }

    /** Matches the reference config migration from Intensity to the color's alpha. */
    public static JsonObject migrateLegacySettings(JsonObject settings) {
        if (!settings.has("Intensity")) return settings;
        JsonObject migrated = settings.deepCopy();
        migrated.remove("Intensity");
        try {
            float intensity = settings.get("Intensity").getAsFloat();
            if (!Float.isFinite(intensity)) return migrated;
            int color = settings.has("Color") ? settings.get("Color").getAsInt() : 0xFFFF1111;
            int alpha = Math.round((color >>> 24) * Mth.clamp(intensity, 0.0F, 1.0F));
            migrated.addProperty("Color", alpha << 24 | color & 0xFFFFFF);
        } catch (RuntimeException ignored) { }
        return migrated;
    }
}
