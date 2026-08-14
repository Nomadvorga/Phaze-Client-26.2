package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.renderer.block.FluidRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vorga.phazeclient.gui26.worldcolor.WorldColor;

/**
 * Fluids world colour. Every fluid vertex funnels through this one helper, so
 * correcting its packed colour covers still water, flowing water and lava
 * alike. Baked at mesh-build time for the same reason as the block path.
 */
@Mixin(FluidRenderer.class)
abstract class TerrainFluidWorldColorMixin {
    @ModifyVariable(method = "vertex", at = @At("HEAD"), argsOnly = true, index = 5)
    private int phaze$tintFluidVertex(int color) {
        WorldColor.Factors factors = WorldColor.factors(WorldColor.Target.FLUIDS);
        return factors.needsAnyTransform() ? WorldColor.applyToArgb(factors, color) : color;
    }
}
