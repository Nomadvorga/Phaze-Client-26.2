package vorga.phazeclient.gui26.mixin;

import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.worldcolor.WorldColor;

/**
 * Blocks world colour, applied to chunk geometry as it is built.
 *
 * <p>1.21.4 pushed the block factors into the terrain shader as a uniform, so
 * moving a slider recoloured already-built chunks immediately. 26.2 compiles
 * terrain through the abstract pipeline and there is no per-frame uniform we
 * can add without owning the vanilla chunk shaders and their bind group
 * layout, which would not survive Sodium or Iris replacing that pipeline. The
 * correction is therefore baked into the vertex colours here, exactly like the
 * Sodium path already did on 1.21.4, and
 * {@link vorga.phazeclient.gui26.worldcolor.WorldColorTerrainSync} rebuilds
 * terrain when the sliders change.
 *
 * <p>Runs on chunk-build worker threads, so it only touches the immutable
 * factor snapshot.
 */
@Mixin(ModelBlockRenderer.class)
abstract class TerrainBlockWorldColorMixin {
    @Shadow @Final private QuadInstance quadInstance;

    @Inject(method = "putQuadWithTint", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/BlockQuadOutput;put(FFFLnet/minecraft/client/resources/model/geometry/BakedQuad;Lcom/mojang/blaze3d/vertex/QuadInstance;)V"))
    private void phaze$tintTerrainQuad(CallbackInfo ci) {
        WorldColor.Factors factors = WorldColor.factors(WorldColor.Target.BLOCKS);
        if (!factors.needsAnyTransform()) {
            return;
        }
        for (int vertex = 0; vertex < 4; vertex++) {
            this.quadInstance.setColor(vertex, WorldColor.applyToArgb(factors, this.quadInstance.getColor(vertex)));
        }
    }
}
