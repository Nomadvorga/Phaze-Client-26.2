package vorga.phazeclient.gui26.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.minecraft.client.renderer.DynamicUniforms;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import vorga.phazeclient.gui26.GlintColorizer26;
import vorga.phazeclient.gui26.PhazeRuntime;

public final class GlintColorizerMixin {
    private GlintColorizerMixin() { }

    @Mixin(TextureTransform.class)
    public static abstract class Clock {
        @ModifyExpressionValue(method = "setupGlintTexturing", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/util/Util;getMillis()J"))
        private static long phaze$glintClock(long realMs) {
            return GlintColorizer26.textureTime(realMs);
        }
    }

    @Mixin(RenderType.class)
    public static abstract class Tint {
        @Redirect(method = "writeDynamicTransforms", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/renderer/DynamicUniforms;writeTransform(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"))
        private GpuBufferSlice phaze$glintUniform(DynamicUniforms uniforms, Matrix4f modelView, Matrix4f texture) {
            if (((RenderType)(Object)this).pipeline() != RenderPipelines.GLINT
                    || !PhazeRuntime.enabled("glint_colorizer")) return uniforms.writeTransform(modelView, texture);
            int color = GlintColorizer26.color();
            // ColorModulator belongs to this draw's uniform slice; no global shader state leaks to later draws.
            return uniforms.writeTransform(modelView, new Vector4f((color >>> 16 & 255) / 255F,
                    (color >>> 8 & 255) / 255F, (color & 255) / 255F, (color >>> 24) / 255F), new Vector3f(), texture);
        }
    }
}
