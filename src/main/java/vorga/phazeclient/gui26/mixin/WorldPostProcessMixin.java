package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.render.BlurSnapshot;
import vorga.phazeclient.gui26.render.ColorCorrectionPass;

/** Captures the final resolved world immediately before GUI rendering. */
@Mixin(GameRenderer.class)
abstract class WorldPostProcessMixin {
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V",
            shift = At.Shift.BEFORE))
    private void phaze$postProcessAndCaptureWorld(DeltaTracker delta, boolean advanceGameTime, CallbackInfo ci) {
        // renderLevel RETURN is too early on 26.2: entity outlines and the
        // active vanilla/Sodium post chain are resolved afterwards. Capturing
        // there can therefore copy an intermediate (and on Vulkan sometimes
        // cleared) attachment. This invocation is the stable boundary after
        // every world pass and directly before GuiRenderer consumes the main
        // target, which is the 26.2 equivalent of the old InGameHud pre-Phaze
        // capture point.
        ColorCorrectionPass.apply();
        BlurSnapshot.capture();
    }
}
