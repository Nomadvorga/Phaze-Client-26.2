package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import vorga.phazeclient.gui26.PhazeRuntime;

/** Recolors the real vanilla outline; Filled faces are submitted in WorldModuleRenderer. */
@Mixin(LevelRenderer.class)
abstract class BlockOverlayMixin {
    @ModifyArg(method = "submitBlockOutline", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;submitHitOutline(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/state/level/BlockOutlineRenderState;IFZ)V",
            ordinal = 1), index = 4)
    private int phaze$outlineColor(int vanillaColor) {
        return PhazeRuntime.enabled("block_overlay")
                ? PhazeRuntime.color("block_overlay", "Outline Color", 0xFF000000)
                : vanillaColor;
    }
}
