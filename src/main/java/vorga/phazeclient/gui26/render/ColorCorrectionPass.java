package vorga.phazeclient.gui26.render;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;
import vorga.phazeclient.gui26.PhazeRuntime;

import java.nio.ByteBuffer;
import java.util.Optional;

/** One fullscreen world-only color-correction pass, shared by every setting. */
public final class ColorCorrectionPass {
    private static final int CONFIG_SIZE = 32;
    private static final BindGroupLayout LAYOUT = BindGroupLayout.builder()
            .withSampler("Sampler0")
            .withUniform("ColorCorrectionConfig", UniformType.UNIFORM_BUFFER)
            .build();
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                    .withLocation(id("pipeline/color_correction"))
                    .withVertexShader(Identifier.fromNamespaceAndPath("minecraft", "core/screenquad"))
                    .withFragmentShader(id("core/color_correction"))
                    .withBindGroupLayout(LAYOUT)
                    .withCull(false)
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .build());

    private static TextureTarget input;
    private static GpuBuffer config;

    private ColorCorrectionPass() { }

    public static void apply() {
        Minecraft minecraft = Minecraft.getInstance();
        if (!PhazeRuntime.enabled("color_correction") || minecraft.level == null) return;
        RenderTarget main = minecraft.gameRenderer.mainRenderTarget();
        GpuTexture source = main.getColorTexture();
        if (source == null) return;
        ensure(source);
        GpuTexture copy = input.getColorTexture();
        if (copy == null) return;

        int width = Math.min(source.getWidth(0), copy.getWidth(0));
        int height = Math.min(source.getHeight(0), copy.getHeight(0));
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                source, copy, 0, 0, 0, 0, 0, width, height);
        writeConfig();

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "phaze/color correction", main.getColorTextureView(), Optional.empty())) {
            pass.setPipeline(PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("ColorCorrectionConfig", config.slice());
            pass.bindTexture("Sampler0", input.getColorTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.draw(3, 1, 0, 0);
        }
    }

    private static void ensure(GpuTexture source) {
        int width = source.getWidth(0);
        int height = source.getHeight(0);
        if (input == null) {
            input = new TextureTarget("phaze/color correction input", width, height, false, source.getFormat());
        } else if (input.width != width || input.height != height) {
            input.resize(width, height);
        }
        if (config == null || config.isClosed()) {
            config = RenderSystem.getDevice().createBuffer(() -> "phaze/color correction config",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, CONFIG_SIZE);
        }
    }

    private static void writeConfig() {
        float brightness = (float)PhazeRuntime.number("color_correction", "Brightness");
        float contrast = (float)PhazeRuntime.number("color_correction", "Contrast");
        float saturation = (float)PhazeRuntime.number("color_correction", "Saturation");
        float hue = (float)PhazeRuntime.number("color_correction", "Hue");
        float gamma = Math.max(.05F, (float)PhazeRuntime.number("color_correction", "Gamma"));
        float temperature = (float)PhazeRuntime.number("color_correction", "Temperature");
        float vibrance = (float)PhazeRuntime.number("color_correction", "Vibrance");
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, CONFIG_SIZE)
                    .putVec4(brightness, contrast, saturation, hue)
                    .putVec4(gamma, temperature, vibrance, 0.0F)
                    .get();
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(config.slice(), data);
        }
    }

    public static void close() {
        if (input != null) input.destroyBuffers();
        input = null;
        if (config != null) config.close();
        config = null;
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("phaze", path);
    }
}
