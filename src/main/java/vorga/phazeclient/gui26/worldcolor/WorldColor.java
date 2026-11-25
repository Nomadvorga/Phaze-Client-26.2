package vorga.phazeclient.gui26.worldcolor;

import vorga.phazeclient.gui26.PhazeRuntime;

/**
 * Per-target world colour correction, ported from the 1.21.4 client.
 *
 * <p>The arithmetic is byte-identical to the original
 * {@code WorldColorCorrectionController}. What changed is where the factors
 * come from and how they reach the GPU. On 1.21.4 the terrain and entity paths
 * uploaded {@code PhazeBlockColor}/{@code PhazeEntityColor} uniforms through
 * raw {@code glUniform4f} calls. Minecraft 26.2 renders through the abstract
 * GPU device so that the Vulkan backend works, and there is no current GL
 * program to push a uniform into. Every target is therefore corrected on the
 * CPU, at the one point where the colour is still a plain ARGB int.
 *
 * <p>Factors are resolved once per settings revision rather than per vertex.
 * The original went to some length to avoid per-vertex settings reads and this
 * keeps that property: a frame that does not touch the GUI performs a single
 * {@code int} comparison per lookup.
 */
public final class WorldColor {
    public enum Target {
        NONE(null, false),
        BLOCKS("Blocks", false),
        FLUIDS("Fluids", false),
        SKY("Sky", true),
        CLOUDS("Clouds", true),
        PLAYERS("Players", false),
        ENTITIES("Entities", false);

        private final String group;
        private final boolean supportsAlpha;

        Target(String group, boolean supportsAlpha) {
            this.group = group;
            this.supportsAlpha = supportsAlpha;
        }

        public boolean supportsAlpha() {
            return supportsAlpha;
        }
    }

    private static final String MODULE = "color_correction";
    private static final Factors IDENTITY = new Factors(false, 1.0F, 1.0F, 1.0F, 1.0F, 0.0F, 1.0F);

    /**
     * Published as one immutable object so the chunk-build worker threads that
     * tint terrain never observe a half-refreshed table. Recomputing on a
     * stale-but-consistent snapshot is harmless; the next lookup picks up the
     * new revision.
     */
    private static volatile Snapshot snapshot = new Snapshot(Integer.MIN_VALUE, identityTable());

    private static Factors[] identityTable() {
        Factors[] table = new Factors[Target.values().length];
        java.util.Arrays.fill(table, IDENTITY);
        return table;
    }

    private record Snapshot(int revision, Factors[] factors) {
    }

    private WorldColor() {
    }

    /**
     * Resolved sliders for one target. {@code active} mirrors the original
     * {@code isActive()}: a target counts as active when any of its sliders
     * differs from the neutral value, independent of the group's own toggle.
     */
    public record Factors(boolean active, float red, float green, float blue, float alpha,
                          float brightness, float saturation) {
        public boolean needsColorTransform() {
            return active && (red != 1.0F || green != 1.0F || blue != 1.0F
                    || brightness != 0.0F || saturation != 1.0F);
        }

        public boolean needsAlphaTransform() {
            return active && alpha != 1.0F;
        }

        public boolean needsAnyTransform() {
            return needsColorTransform() || needsAlphaTransform();
        }

        /** Matches the original {@code needsBlend}, including its 0.999 threshold. */
        public boolean needsBlend() {
            return active && alpha < 0.999F;
        }
    }

    public static Factors factors(Target target) {
        if (target == null || target == Target.NONE) {
            return IDENTITY;
        }
        return current()[target.ordinal()];
    }

    public static boolean isActive(Target target) {
        return factors(target).active;
    }

    /** True when any target that bakes into chunk geometry is correcting. */
    public static boolean terrainActive() {
        Factors[] factors = current();
        return factors[Target.BLOCKS.ordinal()].active || factors[Target.FLUIDS.ordinal()].active;
    }

    private static Factors[] current() {
        int revision = PhazeRuntime.revision();
        Snapshot local = snapshot;
        // Terrain workers only consume immutable factors published on the client thread.
        if (local.revision() != revision && net.minecraft.client.Minecraft.getInstance().isSameThread()) {
            local = refresh(revision);
        }
        return local.factors();
    }

    private static Snapshot refresh(int revision) {
        boolean moduleOn = PhazeRuntime.enabled(MODULE);
        Target[] targets = Target.values();
        Factors[] resolved = new Factors[targets.length];
        for (Target target : targets) {
            resolved[target.ordinal()] = target.group == null || !moduleOn ? IDENTITY : resolve(target);
        }
        Snapshot updated = new Snapshot(revision, resolved);
        snapshot = updated;
        return updated;
    }

    private static Factors resolve(Target target) {
        float red = slider(target, "Red", 1.0F);
        float green = slider(target, "Green", 1.0F);
        float blue = slider(target, "Blue", 1.0F);
        float alpha = target.supportsAlpha ? slider(target, "Alpha", 1.0F) : 1.0F;
        float brightness = slider(target, "Brightness", 0.0F);
        float saturation = slider(target, "Saturation", 1.0F);
        boolean active = red != 1.0F || green != 1.0F || blue != 1.0F
                || brightness != 0.0F || saturation != 1.0F
                || (target.supportsAlpha && alpha != 1.0F);
        return new Factors(active, red, green, blue, alpha, brightness, saturation);
    }

    private static float slider(Target target, String name, float fallback) {
        Object value = PhazeRuntime.value(MODULE, target.group + "." + name);
        return value instanceof Number number ? number.floatValue() : fallback;
    }

    public static int applyToArgb(Target target, int argb) {
        return applyToArgb(factors(target), argb);
    }

    public static int applyToArgb(Factors factors, int argb) {
        if (!factors.active) {
            return argb;
        }
        int alpha = (argb >>> 24) & 255;
        int correctedAlpha = factors.needsAlphaTransform()
                ? applyAlphaInt(alpha, factors.needsBlend(), factors.alpha)
                : alpha;
        int rgb = factors.needsColorTransform()
                ? applyRgb((argb >>> 16) & 255, (argb >>> 8) & 255, argb & 255, factors)
                : argb & 0x00FFFFFF;
        return (correctedAlpha << 24) | rgb;
    }

    public static int applyRgb(int red, int green, int blue, Factors factors) {
        float r = clamp01(red / 255.0F) * factors.red;
        float g = clamp01(green / 255.0F) * factors.green;
        float b = clamp01(blue / 255.0F) * factors.blue;

        r = clamp01(r);
        g = clamp01(g);
        b = clamp01(b);

        float gray = (r * 0.2126F) + (g * 0.7152F) + (b * 0.0722F);
        r = gray + (r - gray) * factors.saturation;
        g = gray + (g - gray) * factors.saturation;
        b = gray + (b - gray) * factors.saturation;

        r = applyBrightness(r, factors.brightness);
        g = applyBrightness(g, factors.brightness);
        b = applyBrightness(b, factors.brightness);

        return (clamp255(Math.round(r * 255.0F)) << 16)
                | (clamp255(Math.round(g * 255.0F)) << 8)
                | clamp255(Math.round(b * 255.0F));
    }

    public static int applyAlphaInt(int alpha, boolean blend, float alphaMultiplier) {
        return blend ? clamp255(Math.round(alpha * alphaMultiplier)) : clamp255(alpha);
    }

    private static float applyBrightness(float value, float brightness) {
        value = clamp01(value);
        if (brightness > 0.0F) {
            return clamp01(value + (1.0F - value) * brightness);
        }
        if (brightness < 0.0F) {
            return clamp01(value * (1.0F + brightness));
        }
        return value;
    }

    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private static int clamp255(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
