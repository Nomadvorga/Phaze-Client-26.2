package vorga.phazeclient.gui26.render;

/** Render-thread context used while vanilla submits living-entity feature layers. */
public final class HitColorContext {
    private static int[] overlays = new int[4];
    private static int depth;

    private HitColorContext() {
    }

    public static void begin(int packedOverlay) {
        if (depth == overlays.length) overlays = java.util.Arrays.copyOf(overlays, depth * 2);
        overlays[depth++] = packedOverlay;
    }

    public static void end() {
        if (depth > 0) depth--;
    }

    public static boolean active() {
        return depth > 0;
    }

    public static int overlay() {
        return depth > 0 ? overlays[depth - 1] : net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
    }
}
