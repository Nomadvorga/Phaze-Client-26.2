package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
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
        return HudOverlay.tabRequestedOpen() || HudOverlay.tabShouldKeepRendering();
    }

    @WrapOperation(method = "extractItemHotbar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
            ordinal = 1))
    private void phaze$slideVanillaHotbarSelection(GuiGraphicsExtractor graphics, RenderPipeline pipeline,
                                                   Identifier sprite, int x, int y, int width, int height,
                                                   Operation<Void> original) {
        int animatedX = HudOverlay.animatedHotbarSelectionX(x);
        int mirror = HudOverlay.hotbarMirrorOffset();
        if (mirror == 0) {
            original.call(graphics, pipeline, sprite, animatedX, y, width, height);
            return;
        }
        int left = graphics.guiWidth() / 2 - 91;
        graphics.enableScissor(left, graphics.guiHeight() - 22, left + 182, graphics.guiHeight());
        try {
            original.call(graphics, pipeline, sprite, animatedX, y, width, height);
            original.call(graphics, pipeline, sprite, animatedX + mirror, y, width, height);
        } finally {
            graphics.disableScissor();
        }
    }
}
