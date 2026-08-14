package vorga.phazeclient.gui26.mixin.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.worldcolor.WorldColor;

/**
 * Fluids world colour on Sodium's terrain pipeline.
 *
 * <p>1.21.4 tagged these quads with a reserved alpha of 254 and let a patched
 * chunk shader apply the correction live. Sodium 0.9 dropped its own GL shader
 * layer for the Vulkan-capable pipeline system, so there is no shader source to
 * patch and the marker would just render as near-transparent water. The colour
 * is corrected outright instead, which costs a terrain rebuild when the
 * sliders move but renders identically.
 */
@Mixin(value = DefaultFluidRenderer.class, remap = false)
public abstract class SodiumFluidWorldColorMixin {
    @Shadow @Final private int[] quadColors;

    @Inject(method = "writeQuad", at = @At("HEAD"), require = 0)
    private void phaze$tintSodiumFluidQuad(CallbackInfo ci) {
        WorldColor.Factors factors = WorldColor.factors(WorldColor.Target.FLUIDS);
        if (quadColors == null || !factors.needsAnyTransform()) {
            return;
        }
        for (int vertex = 0; vertex < Math.min(quadColors.length, 4); vertex++) {
            quadColors[vertex] = WorldColor.applyToArgb(factors, quadColors[vertex]);
        }
    }
}
