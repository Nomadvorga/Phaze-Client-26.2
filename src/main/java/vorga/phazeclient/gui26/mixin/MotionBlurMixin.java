package vorga.phazeclient.gui26.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.render.MotionBlurPass;

public final class MotionBlurMixin {
    private MotionBlurMixin() { }

    @Mixin(LevelRenderer.class)
    public static abstract class LevelCapture {
        @Inject(method = "render", at = @At("HEAD"))
        private void phaze$captureMotionMatrices(GraphicsResourceAllocator allocator, DeltaTracker delta,
                                                  boolean blockOutline, CameraRenderState camera,
                                                  Matrix4fc matrix, GpuBufferSlice fog,
                                                  Vector4f fogColor, boolean renderSky,
                                                  CallbackInfo ci) {
            MotionBlurPass.capture(camera);
        }
    }

    @Mixin(GameRenderer.class)
    public static abstract class BeforeHand {
        @Inject(method = "renderLevel", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;FLorg/joml/Matrix4fc;)V",
                shift = At.Shift.BEFORE))
        private void phaze$applyMotionBlur(DeltaTracker delta, CallbackInfo ci) {
            MotionBlurPass.applyBeforeHand();
        }
    }
}
