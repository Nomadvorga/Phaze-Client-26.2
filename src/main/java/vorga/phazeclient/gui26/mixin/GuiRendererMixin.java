package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.render.BlurSnapshot;
import vorga.phazeclient.gui26.render.ColorCorrectionPass;

@Mixin(GuiRenderer.class)
abstract class GuiRendererMixin {
    @Inject(method = "draw", at = @At("HEAD"))
    private void phaze$captureBackgroundBeforeGui(CallbackInfo ci) {
        // In-world post processing is captured at GameRenderer.renderLevel
        // RETURN, while the main color target is guaranteed to contain the
        // resolved world. Keep this fallback only for menu-only screens.
        if (Minecraft.getInstance().level == null) BlurSnapshot.capture();
    }
}
