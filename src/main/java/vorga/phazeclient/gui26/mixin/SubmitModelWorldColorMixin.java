package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.renderer.SubmitNodeCollection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vorga.phazeclient.gui26.worldcolor.WorldColor;
import vorga.phazeclient.gui26.worldcolor.WorldColorScope;

/**
 * Applies player/entity world colour by folding the correction into the tint
 * the model is already submitted with.
 *
 * <p>On 1.21.4 this was a {@code VertexConsumer} wrapper that rewrote every
 * vertex colour. 26.2 multiplies {@code tintedColor} into the model's vertices
 * inside {@code Model.renderToBuffer}, so correcting the single submitted ARGB
 * reaches the same pixels for a fraction of the work and stays on the abstract
 * GPU path that the Vulkan backend needs.
 */
@Mixin(SubmitNodeCollection.class)
abstract class SubmitModelWorldColorMixin {
    @ModifyVariable(method = "submitModel", at = @At("HEAD"), argsOnly = true, index = 7)
    private int phaze$tintSubmittedModel(int tintedColor) {
        WorldColor.Target target = WorldColorScope.current();
        WorldColor.Factors factors = WorldColor.factors(target);
        return factors.needsAnyTransform() ? WorldColor.applyToArgb(factors, tintedColor) : tintedColor;
    }
}
