package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.render.ChunkAnimatorRuntime;

/** Starts vanilla animation when a section first becomes drawable. */
@Mixin(SectionRenderDispatcher.RenderSection.class)
abstract class VanillaRenderSectionAnimatorMixin {
    @Inject(method = "setSectionNode", at = @At("TAIL"))
    private void phaze$armColumn(long sectionNode, CallbackInfo ci) {
        ChunkAnimatorRuntime.armVanillaSection(sectionNode);
    }

    @Inject(method = "setSectionMesh", at = @At("HEAD"))
    private void phaze$startWhenMeshIsReady(SectionMesh mesh,
                                             CallbackInfoReturnable<SectionMesh> cir) {
        SectionRenderDispatcher.RenderSection self =
                (SectionRenderDispatcher.RenderSection)(Object)this;
        ChunkAnimatorRuntime.vanillaMeshReady(self.getRenderOrigin());
    }
}
