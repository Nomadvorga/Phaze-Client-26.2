package vorga.phazeclient.api.system.draw;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.ScissorState;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import net.minecraft.client.Minecraft;

/**
 * Low-level draw for the cases {@link net.minecraft.client.renderer.rendertype.RenderType}
 * cannot express.
 *
 * <p>A {@code RenderLayer} declares its sampler through
 * {@code RenderSetup.texture(String, Identifier)} - it can only bind a
 * registered resource. Phaze also has to sample raw framebuffer colour
 * attachments (HUD cache, card snapshots, blur ping-pong), which have no
 * Identifier, so those draws go through the explicit
 * GpuDevice -> CommandEncoder -> RenderPass path here.
 *
 * <p>Everything below was verified against the remapped 1.21.11 jar,
 * including the argument order of {@code drawIndexed}, which reads
 * {@code (baseVertex, firstIndex, indexCount, instanceCount)} - confirmed
 * from {@code GlCommandEncoder.drawObjectWithRenderPass} emitting
 * {@code glDrawElementsInstancedBaseVertex}.
 */
public final class GpuDraw {

    private GpuDraw() {
    }

    /**
     * Draws {@code built} with {@code pipeline}, binding {@code textureView}
     * as the pipeline's {@code samplerName} sampler.
     *
     * @param textureView may be null when the pipeline declares no sampler.
     *                    Prefer a view the framebuffer owns
     *                    ({@code Framebuffer.getColorAttachmentView()}) -
     *                    {@code GpuDevice.createTextureView} hands back an
     *                    owned AutoCloseable and leaks if made per frame.
     * @param modelView   value for the {@code DynamicTransforms} UBO.
     *                    {@code bindDefaultUniforms} does NOT supply this one.
     * @param tint        colour modulator; {@code (1,1,1,1)} for none.
     */
    /**
     * As {@link #draw}, plus a second sampler and a custom std140 block.
     *
     * <p>Exists for the blur composite, which binds the blurred surface and
     * the previous frame at once (for the temporal mix) and carries its eight
     * former loose uniforms in a block of its own.
     *
     * @param sampler1Name second sampler's name, or null for none
     * @param uniformName  std140 block declared by the pipeline, or null
     */
    public static void drawWithUniforms(RenderPipeline pipeline,
                                        MeshData built,
                                        String samplerName,
                                        GpuTextureView textureView,
                                        String sampler1Name,
                                        GpuTextureView texture1View,
                                        FilterMode filter,
                                        Matrix4f modelView,
                                        Vector4f tint,
                                        String uniformName,
                                        GpuBuffer uniformData) {
        drawInternal(pipeline, built, samplerName, textureView, filter, modelView, tint,
                sampler1Name, texture1View, uniformName, uniformData);
    }

    public static void draw(RenderPipeline pipeline,
                            MeshData built,
                            String samplerName,
                            GpuTextureView textureView,
                            FilterMode filter,
                            Matrix4f modelView,
                            Vector4f tint) {
        drawInternal(pipeline, built, samplerName, textureView, filter, modelView, tint,
                null, null, null, null);
    }

    private static void drawInternal(RenderPipeline pipeline,
                                     MeshData built,
                                     String samplerName,
                                     GpuTextureView textureView,
                                     FilterMode filter,
                                     Matrix4f modelView,
                                     Vector4f tint,
                                     String sampler1Name,
                                     GpuTextureView texture1View,
                                     String uniformName,
                                     GpuBuffer uniformData) {
        RenderSystem.assertOnRenderThread();
        if (built == null) {
            return;
        }

        MeshData.DrawState params = built.drawState();
        if (params.indexCount() == 0) {
            return;
        }

        RenderTarget framebuffer = Minecraft.getInstance().getMainRenderTarget();
        GpuTextureView colorView = framebuffer.getColorTextureView();
        GpuTextureView depthView = framebuffer.useDepth
                ? framebuffer.getDepthTextureView()
                : null;

        VertexFormat format = pipeline.getVertexFormat();
        GpuBuffer vertexBuffer = format.uploadImmediateVertexBuffer(built.vertexBuffer());

        // getSortedBuffer() is only non-null after an explicit sortQuads().
        ByteBuffer sorted = built.indexBuffer();
        GpuBuffer indexBuffer;
        VertexFormat.IndexType indexType;
        if (sorted == null) {
            RenderSystem.AutoStorageIndexBuffer shape = RenderSystem.getSequentialBuffer(params.mode());
            // Order matters: grow() inside getIndexBuffer writes the index
            // type, so reading it first can yield a stale SHORT on a batch
            // with more than 65535 indices.
            indexBuffer = shape.getBuffer(params.indexCount());
            indexType = shape.type();
        } else {
            indexBuffer = format.uploadImmediateIndexBuffer(sorted);
            indexType = params.indexType();
        }

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(modelView, tint, new Vector3f(), new Matrix4f());

        // Samplers come from the shared cache and must never be closed -
        // SamplerCache owns all of them.
        GpuSampler sampler = textureView != null
                ? RenderSystem.getSamplerCache().getClampToEdge(filter)
                : null;

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        try (RenderPass pass = encoder.createRenderPass(
                () -> "phaze/draw",
                colorView,
                OptionalInt.empty(),      // empty = preserve, do not clear
                depthView,
                OptionalDouble.empty())) {

            pass.setPipeline(pipeline);

            ScissorState scissor = RenderSystem.getScissorStateForRenderTypeDraws();
            if (scissor.enabled()) {
                pass.enableScissor(scissor.x(), scissor.y(), scissor.width(), scissor.height());
            }

            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", dynamicTransforms);
            pass.setVertexBuffer(0, vertexBuffer);
            if (uniformName != null && uniformData != null) {
                pass.setUniform(uniformName, uniformData.slice());
            }
            if (textureView != null) {
                // A mistyped sampler name is silently skipped and shows up as
                // black output, never as an exception.
                pass.bindTexture(samplerName, textureView, sampler);
            }
            if (sampler1Name != null && texture1View != null) {
                pass.bindTexture(sampler1Name, texture1View,
                        RenderSystem.getSamplerCache().getClampToEdge(filter));
            }
            pass.setIndexBuffer(indexBuffer, indexType);
            pass.drawIndexed(0, 0, params.indexCount(), 1);
        }
    }

    /** Convenience overload: no tint, identity model-view. */
    public static void draw(RenderPipeline pipeline,
                            MeshData built,
                            String samplerName,
                            GpuTextureView textureView,
                            FilterMode filter,
                            Matrix4f modelView) {
        draw(pipeline, built, samplerName, textureView, filter, modelView, new Vector4f(1.0F, 1.0F, 1.0F, 1.0F));
    }
}
