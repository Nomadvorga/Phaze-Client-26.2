package vorga.phazeclient.gui26.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.render.ChunkAnimatorRuntime;

/** Safe camera state used by both vanilla and alternate chunk renderers. */
@Mixin(LevelRenderer.class)
abstract class ChunkCameraMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void phaze$captureChunkCamera(GraphicsResourceAllocator allocator, DeltaTracker delta,
                                           boolean blockOutline, CameraRenderState camera,
                                           Matrix4fc matrix, GpuBufferSlice fog, Vector4f fogColor,
                                           boolean renderSky, CallbackInfo ci) {
        ChunkAnimatorRuntime.camera(camera.pos);
    }
}
