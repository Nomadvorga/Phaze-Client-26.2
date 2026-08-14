package vorga.phazeclient.gui26.cosmetics;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

/**
 * One cosmetic catalog thumbnail queued for the picture-in-picture pass.
 *
 * <p>1.21.4 drew the imported model straight into GUI space through a
 * {@code DrawContext} and an immediate entity buffer. 26.2 resolves GUI
 * geometry long after a screen has finished extracting, so a model can only be
 * drawn through the picture-in-picture path: the model is rasterised into its
 * own small texture and that texture is blitted back into the card.
 */
public record CosmeticThumbnailState(
        String selection,
        int x0,
        int y0,
        int x1,
        int y1,
        float alpha,
        float scale,
        long frameId,
        Matrix3x2f pose,
        @Nullable ScreenRectangle scissorArea,
        @Nullable ScreenRectangle bounds
) implements PictureInPictureRenderState {
    public CosmeticThumbnailState(String selection, int x0, int y0, int x1, int y1,
                                  float alpha, long frameId, Matrix3x2f pose,
                                  @Nullable ScreenRectangle scissorArea) {
        this(selection, x0, y0, x1, y1, alpha, 1.0F, frameId, pose, scissorArea,
                bounds(x0, y0, x1, y1, pose, scissorArea));
    }

    private static @Nullable ScreenRectangle bounds(int x0, int y0, int x1, int y1,
                                                     Matrix3x2fc pose,
                                                     @Nullable ScreenRectangle scissorArea) {
        ScreenRectangle transformed = new ScreenRectangle(x0, y0, x1 - x0, y1 - y0)
                .transformMaxBounds(pose);
        return scissorArea == null ? transformed : scissorArea.intersection(transformed);
    }
}
