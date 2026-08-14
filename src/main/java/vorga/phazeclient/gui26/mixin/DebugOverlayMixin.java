package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.PhazeRuntime;

@Mixin(DebugScreenOverlay.class)
abstract class DebugOverlayMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void phaze$betterF3(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (PhazeRuntime.enabled("better_f3")) ci.cancel();
    }
}
