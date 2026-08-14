package vorga.phazeclient.gui26.mixin.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import net.caffeinemc.mods.sodium.client.render.model.MutableQuadViewImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.worldcolor.WorldColor;

/**
 * Blocks world colour on Sodium's terrain pipeline.
 *
 * <p>Sodium meshes chunks itself and never calls vanilla's
 * {@code ModelBlockRenderer}, so the vanilla hook does not see these quads.
 * Same transform, same place in the pipeline: after Sodium has applied its own
 * biome tint, before the quad is encoded into the chunk buffer.
 */
@Mixin(value = BlockRenderer.class, remap = false)
public abstract class SodiumBlockWorldColorMixin {
    @Inject(method = "processQuad", at = @At("TAIL"), require = 0)
    private void phaze$tintSodiumBlockQuad(MutableQuadViewImpl quad, CallbackInfo ci) {
        WorldColor.Factors factors = WorldColor.factors(WorldColor.Target.BLOCKS);
        if (!factors.needsAnyTransform()) {
            return;
        }
        for (int vertex = 0; vertex < 4; vertex++) {
            quad.setColor(vertex, WorldColor.applyToArgb(factors, quad.getColor(vertex)));
        }
    }
}
