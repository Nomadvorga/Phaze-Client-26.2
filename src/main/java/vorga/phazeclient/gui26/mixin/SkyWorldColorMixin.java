package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vorga.phazeclient.gui26.worldcolor.WorldColor;

/**
 * Sky world colour. The sky disc carries the empty-sky tint that the 1.21.4
 * SKY target recoloured, and it is the one place the colour is still a packed
 * ARGB before it becomes a uniform.
 */
@Mixin(SkyRenderer.class)
abstract class SkyWorldColorMixin {
    @ModifyVariable(method = "renderSkyDisc", at = @At("HEAD"), argsOnly = true, index = 1)
    private int phaze$tintSkyDisc(int skyColor) {
        WorldColor.Factors factors = WorldColor.factors(WorldColor.Target.SKY);
        return factors.needsAnyTransform() ? WorldColor.applyToArgb(factors, skyColor) : skyColor;
    }
}
