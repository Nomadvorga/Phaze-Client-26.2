package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import vorga.phazeclient.gui26.hud.HudOverlay;

/** Applies 1.21.4-style motion to vanilla HUD extraction, never redrawing it. */
@Mixin(Hud.class)
abstract class HudAnimationsMixin {
    @Redirect(method = "extractTabList", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/KeyMapping;isDown()Z"))
    private boolean phaze$keepVanillaTabDuringClose(KeyMapping mapping) {
        return mapping.isDown() || HudOverlay.tabShouldKeepRendering();
    }

    @ModifyArg(method = "extractItemHotbar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
            ordinal = 1), index = 2)
    private int phaze$slideVanillaHotbarSelection(int vanillaX) {
        return HudOverlay.animatedHotbarSelectionX(vanillaX);
    }
}
