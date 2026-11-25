package vorga.phazeclient.gui26.worldcolor;

import net.minecraft.client.Minecraft;

/**
 * Rebuilds terrain when the blocks or fluids sliders move.
 *
 * <p>Those two targets are baked into chunk geometry rather than pushed to a
 * live uniform, so a slider change is invisible until the affected sections are
 * remeshed. Dragging a slider produces a value every frame, so the rebuild is
 * held back until the value has been still for a moment; otherwise the chunk
 * workers would be asked to remesh the whole view distance dozens of times per
 * second.
 */
public final class WorldColorTerrainSync {
    private static final long SETTLE_NANOS = 250_000_000L;

    private static long signature = Long.MIN_VALUE;
    private static long pendingSince;
    private static boolean pending;
    private static Object activeLevel;

    private WorldColorTerrainSync() {
    }

    public static void tick(Minecraft minecraft) {
        long current = signature();
        if (activeLevel != minecraft.level) {
            activeLevel = minecraft.level;
            signature = current;
            pending = false;
            return;
        }
        if (current != signature) {
            signature = current;
            pending = true;
            pendingSince = System.nanoTime();
            return;
        }
        if (!pending || System.nanoTime() - pendingSince < SETTLE_NANOS) {
            return;
        }
        pending = false;
        if (minecraft.level != null) {
            minecraft.levelExtractor.allChanged();
        }
    }

    private static long signature() {
        long hash = 0x9E3779B97F4A7C15L;
        hash = mix(hash, WorldColor.factors(WorldColor.Target.BLOCKS));
        hash = mix(hash, WorldColor.factors(WorldColor.Target.FLUIDS));
        return hash;
    }

    private static long mix(long hash, WorldColor.Factors factors) {
        hash = hash * 31L + (factors.active() ? 1L : 0L);
        hash = hash * 31L + Float.floatToRawIntBits(factors.red());
        hash = hash * 31L + Float.floatToRawIntBits(factors.green());
        hash = hash * 31L + Float.floatToRawIntBits(factors.blue());
        hash = hash * 31L + Float.floatToRawIntBits(factors.alpha());
        hash = hash * 31L + Float.floatToRawIntBits(factors.brightness());
        hash = hash * 31L + Float.floatToRawIntBits(factors.saturation());
        return hash;
    }
}
