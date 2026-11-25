package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.renderer.debug.ChunkBorderRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.PhazeRuntime;

/** The module submits its grid once through COLLECT_SUBMITS, including when F3+G is on. */
@Mixin(ChunkBorderRenderer.class)
abstract class ChunkBordersMixin {
    @Inject(method = "emitGizmos", at = @At("HEAD"), cancellable = true)
    private void phaze$replaceVanillaBorders(CallbackInfo ci) {
        if (PhazeRuntime.enabled("chunk_borders")) ci.cancel();
    }
}
