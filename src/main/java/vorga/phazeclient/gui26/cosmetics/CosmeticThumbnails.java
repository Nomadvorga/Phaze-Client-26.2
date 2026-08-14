package vorga.phazeclient.gui26.cosmetics;

import org.jspecify.annotations.Nullable;

/**
 * Hands the cosmetics GUI a way to reach the live thumbnail renderer.
 *
 * <p>The renderer instance itself is owned by {@code GuiRenderer}, which is
 * rebuilt whenever the game renderer is, so the reference is refreshed on
 * construction rather than cached for the process lifetime.
 */
public final class CosmeticThumbnails {
    private static @Nullable CosmeticThumbnailRenderer active;

    private CosmeticThumbnails() { }

    public static CosmeticThumbnailRenderer createRenderer() {
        CosmeticThumbnailRenderer renderer = new CosmeticThumbnailRenderer();
        active = renderer;
        return renderer;
    }

    /** Forces the next frame to re-rasterise a cosmetic's catalog image. */
    public static void invalidate(String selection) {
        CosmeticThumbnailRenderer renderer = active;
        if (renderer != null) renderer.invalidate(selection);
    }
}
