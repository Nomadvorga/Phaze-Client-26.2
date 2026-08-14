package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.cosmetics.PreviewMarker;

/** Applies the menu open/close alpha to vanilla's deferred entity preview. */
@Mixin(PictureInPictureRenderer.class)
abstract class PictureInPictureFadeMixin {
    @Unique
    private float phaze$previewAlpha = 1.0F;
    @Unique
    private long phaze$lastPreviewRenderNanos;
    @Unique
    private String phaze$lastPreviewSelection;
    @Unique
    private float phaze$lastPreviewYaw = Float.NaN;

    /**
     * Vanilla redraws GUI entities every display frame. At 1000+ FPS that
     * means submitting the player and imported cosmetic hundreds of times for
     * no visible benefit. Reuse the renderer-owned PIP texture between capped
     * updates; yaw changes retain a responsive 120 Hz path.
     */
    @Inject(method = "textureIsReadyToBlit", at = @At("HEAD"), cancellable = true)
    private void phaze$reuseCosmeticPreview(PictureInPictureRenderState state,
                                            CallbackInfoReturnable<Boolean> cir) {
        if (!(state instanceof GuiEntityRenderState entity)
                || !(entity.renderState() instanceof PreviewMarker marker)) return;
        String selection = marker.phaze$previewSelection();
        if (selection == null) return;

        long now = System.nanoTime();
        float yaw = marker.phaze$previewYaw();
        boolean sameSelection = selection.equals(phaze$lastPreviewSelection);
        boolean rotating = !Float.isNaN(phaze$lastPreviewYaw)
                && Math.abs(yaw - phaze$lastPreviewYaw) > 0.001F;
        long interval = rotating ? 8_333_333L : 16_666_667L;
        if (sameSelection && now - phaze$lastPreviewRenderNanos < interval) {
            cir.setReturnValue(true);
            return;
        }
        phaze$lastPreviewSelection = selection;
        phaze$lastPreviewYaw = yaw;
        phaze$lastPreviewRenderNanos = now;
        cir.setReturnValue(false);
    }

    @Inject(method = "blitTexture", at = @At("HEAD"))
    private void phaze$capturePreviewAlpha(PictureInPictureRenderState state,
                                           GuiRenderState guiState, CallbackInfo ci) {
        if (state instanceof GuiEntityRenderState entity
                && entity.renderState() instanceof PreviewMarker marker) {
            phaze$previewAlpha = marker.phaze$previewAlpha();
        } else {
            phaze$previewAlpha = 1.0F;
        }
    }

    @ModifyArg(
            method = "blitTexture",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/state/gui/GuiRenderState;addBlitToCurrentLayer(Lnet/minecraft/client/renderer/state/gui/BlitRenderState;)V"),
            index = 0
    )
    private BlitRenderState phaze$fadePreview(BlitRenderState blit) {
        if (phaze$previewAlpha >= 0.999F) return blit;
        int alpha = Math.round(Math.max(0.0F, Math.min(1.0F, phaze$previewAlpha)) * 255.0F);
        return new BlitRenderState(
                blit.pipeline(), blit.textureSetup(), blit.pose(),
                blit.x0(), blit.y0(), blit.x1(), blit.y1(),
                blit.u0(), blit.u1(), blit.v0(), blit.v1(),
                (alpha << 24) | (alpha << 16) | (alpha << 8) | alpha,
                blit.scissorArea(), blit.bounds());
    }
}
