package vorga.phazeclient.gui26.mixin.sodium;

import net.caffeinemc.mods.sodium.client.gpu.device.context.GLDrawContext;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import vorga.phazeclient.gui26.render.ChunkAnimatorRuntime;

/** Adds per-section World Animator controls to Sodium's OpenGL draw data. */
@Mixin(value = GLDrawContext.class, remap = false)
public abstract class SodiumGlChunkAnimatorMixin {
    @ModifyArg(method = "updateData", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/opengl/GL46C;glUniform1ui(II)V"), index = 1, require = 1)
    private int phaze$packRegionId(int original) {
        return ChunkAnimatorRuntime.packSodiumRegionId(original);
    }
}
