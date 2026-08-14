package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.renderer.CloudRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vorga.phazeclient.gui26.worldcolor.WorldColor;

/** Clouds world colour. The renderer already takes one packed tint per frame. */
@Mixin(CloudRenderer.class)
abstract class CloudWorldColorMixin {
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, index = 1)
    private int phaze$tintClouds(int color) {
        WorldColor.Factors factors = WorldColor.factors(WorldColor.Target.CLOUDS);
        return factors.needsAnyTransform() ? WorldColor.applyToArgb(factors, color) : color;
    }
}
