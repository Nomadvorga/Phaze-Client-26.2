package vorga.phazeclient.gui26.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.util.Optional;

/** Backend-neutral separable Gaussian snapshot (full-res GUI, fast half-res HUD). */
public final class BlurSnapshot {
    private static final int GAUSSIAN_UBO_SIZE = 32;
    private static final int KAWASE_UBO_SIZE = 16;
    private static final int GUI_GAUSSIAN_SUPPORT = 64;
    private static final int GUI_MAX_KERNEL_SUPPORT = 18;
    private static final float GUI_MAX_REQUESTED_RADIUS = 201.6F;

    private static final BindGroupLayout GAUSSIAN_LAYOUT = BindGroupLayout.builder()
            .withSampler("Sampler0")
            .withUniform("GaussianConfig", UniformType.UNIFORM_BUFFER)
            .build();

    private static final RenderPipeline GAUSSIAN_PIPELINE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withLocation(id("pipeline/gui26_blur_gaussian"))
            .withVertexShader(id("core/blur_gaussian"))
            .withFragmentShader(id("core/blur_gaussian"))
            .withBindGroupLayout(GAUSSIAN_LAYOUT)
            .withCull(false)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build());

    private static final BindGroupLayout KAWASE_LAYOUT = BindGroupLayout.builder()
            .withSampler("Sampler0")
            .withUniform("DualKawaseConfig", UniformType.UNIFORM_BUFFER)
            .build();

    private static final RenderPipeline KAWASE_PIPELINE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withLocation(id("pipeline/gui26_blur_dual_kawase"))
            .withVertexShader(id("core/blur_dual_kawase"))
            .withFragmentShader(id("core/blur_dual_kawase"))
            .withBindGroupLayout(KAWASE_LAYOUT)
            .withCull(false)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build());

    private static TextureTarget input;
    private static TextureTarget ping;
    private static TextureTarget pong;
    private static GpuBuffer gaussianUbo;
    private static GpuBuffer kawaseUbo;
    private static float radiusPixels;
    private static boolean ready;
    private static boolean fastHudPath;
    private static long lastHudCaptureNanos;

    private BlurSnapshot() {
    }

    public static void setRadiusPixels(float radius) {
        radiusPixels = Math.max(radiusPixels, Math.max(0.0F, Math.min(201.6F, radius)));
    }

    public static void ensure() {
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        GpuTexture source = main.getColorTexture();
        if (source == null) throw new IllegalStateException("Main color texture is unavailable");

        // Keep the capture and final surface at native resolution. The old
        // shader-blit capture was the source of the fully black HUD panels on
        // some backends. A same-size GPU texture copy is deterministic on both
        // Vulkan and OpenGL; only the actual Kawase working level is half-res.
        int width = Math.max(1, source.getWidth(0));
        int height = Math.max(1, source.getHeight(0));
        // GUI blur must not change render-target resolution while its slider
        // moves. The old threshold near 6.6 resized pong to half resolution;
        // on the following deferred GUI draw that snapshot could be invalid,
        // making the background blur disappear entirely.
        boolean halfResolutionWork = fastHudPath;
        int workWidth = halfResolutionWork ? Math.max(1, width / 2) : width;
        int workHeight = halfResolutionWork ? Math.max(1, height / 2) : height;
        int outputWidth = width;
        int outputHeight = height;
        if (input == null) {
            GpuFormat format = source.getFormat();
            input = new TextureTarget("phaze/gui26 gaussian input", width, height, false, format);
            ping = new TextureTarget("phaze/gui26 gaussian horizontal", workWidth, workHeight, false, format);
            pong = new TextureTarget("phaze/gui26 gaussian vertical", outputWidth, outputHeight, false, format);
            ready = false;
        } else if (input.width != width || input.height != height
                || ping.width != workWidth || ping.height != workHeight
                || pong.width != outputWidth || pong.height != outputHeight) {
            input.resize(width, height);
            ping.resize(workWidth, workHeight);
            pong.resize(outputWidth, outputHeight);
            ready = false;
        }
        if (gaussianUbo == null || gaussianUbo.isClosed()) {
            gaussianUbo = RenderSystem.getDevice().createBuffer(
                    () -> "phaze/gui26 gaussian config",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    GAUSSIAN_UBO_SIZE);
        }
        if (kawaseUbo == null || kawaseUbo.isClosed()) {
            kawaseUbo = RenderSystem.getDevice().createBuffer(
                    () -> "phaze/gui26 dual kawase config",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    KAWASE_UBO_SIZE);
        }
    }

    public static void capture() {
        boolean guiOpen = Minecraft.getInstance().gui.screen() instanceof vorga.phazeclient.gui26.PhazeGuiScreen;
        if (!guiOpen
                && !vorga.phazeclient.gui26.hud.HudOverlay.requiresBlur()) return;
        fastHudPath = !guiOpen;
        float requestedRadius = radiusPixels;
        radiusPixels = 0.0F;

        // The 1.21.4 HUD optimizer refreshes the expensive world snapshot at
        // its own rate while the already extracted HUD stays responsive. Do
        // the same before allocating/encoding either Kawase pass. GUI blur is
        // deliberately never throttled, otherwise dragging its radius slider
        // would show stale frames.
        if (fastHudPath && vorga.phazeclient.gui26.PhazeRuntime.enabled("hudoptimizer") && ready) {
            int fps = Math.max(10, Math.min(360, (int)Math.round(
                    vorga.phazeclient.gui26.PhazeRuntime.number(
                            "hudoptimizer", "Blur Background FPS"))));
            long now = System.nanoTime();
            long interval = 1_000_000_000L / fps;
            if (lastHudCaptureNanos != 0L && now - lastHudCaptureNanos < interval) return;
            lastHudCaptureNanos = now;
        } else if (!fastHudPath) {
            lastHudCaptureNanos = 0L;
        }

        ensure();
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        copySameSize(main, input);

        if (requestedRadius <= 0.01F) {
            copySameSize(input, pong);
            ready = true;
            return;
        }

        // Full-resolution horizontal + vertical Gaussian. Keeping both passes
        // at native resolution removes the half-res stair stepping/banding that
        // was visible on dark GUI gradients with the old Dual Kawase snapshot.
        float sigma = Math.max(.35F, requestedRadius / 3.0F);
        if (fastHudPath) {
            // The HUD uses the original two-stage Dual Kawase path: one
            // weighted downsample followed by one eight-tap upsample. It is
            // backend-neutral (RenderPipeline + UBO only), avoids a per-card
            // framebuffer capture and keeps Vulkan cost stable at high blur.
            float offset = .5F + Math.min(8.0F, requestedRadius / 7.0F);
            runKawase(input, ping, offset, true);
            runKawase(ping, pong, offset, false);
        } else {
            // A Gaussian must retain its complete 3-sigma support. The previous
            // huge sigma was truncated at 64 taps, flattening the weights into
            // a box-like glow. Map the GUI slider onto the largest complete
            // native-resolution kernel instead.
            float normalizedRadius = Math.min(1.0F, requestedRadius / GUI_MAX_REQUESTED_RADIUS);
            float desiredSigma = Math.max(.35F,
                    normalizedRadius * (GUI_GAUSSIAN_SUPPORT / 3.0F));
            // Keep the exact Gaussian curve but spread its taps farther apart
            // once the complete kernel would exceed 18 pixels. Linear texture
            // filtering fills the intervals, preserving the wide visual radius
            // without the old 64-tap FPS collapse or a resolution switch.
            float maxKernelSigma = GUI_MAX_KERNEL_SUPPORT / 3.0F;
            float sampleScale = Math.max(1.0F, desiredSigma / maxKernelSigma);
            sigma = desiredSigma / sampleScale;
            int support = Math.min(GUI_MAX_KERNEL_SUPPORT,
                    Math.max(1, (int)Math.ceil(sigma * 3.0F)));
            runGaussian(input, ping, 1.0F, 0.0F, sigma, support, sampleScale);
            runGaussian(ping, pong, 0.0F, 1.0F, sigma, support, sampleScale);
        }
        ready = true;
    }

    public static boolean isReady() {
        return ready;
    }

    public static GpuTextureView view() {
        return pong.getColorTextureView();
    }

    public static GpuTextureView originalView() {
        return input.getColorTextureView();
    }

    private static void copySameSize(RenderTarget source, RenderTarget target) {
        GpuTexture sourceTexture = source.getColorTexture();
        GpuTexture targetTexture = target.getColorTexture();
        if (sourceTexture == null || targetTexture == null) return;
        int width = Math.min(sourceTexture.getWidth(0), targetTexture.getWidth(0));
        int height = Math.min(sourceTexture.getHeight(0), targetTexture.getHeight(0));
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                sourceTexture, targetTexture, 0, 0, 0, 0, 0, width, height);
    }

    private static void runGaussian(RenderTarget source, RenderTarget target,
                                    float directionX, float directionY, float sigma, int support,
                                    float sampleScale) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, GAUSSIAN_UBO_SIZE)
                    .putVec2(directionX, directionY)
                    .putVec2(sampleScale / Math.max(1, source.width),
                            sampleScale / Math.max(1, source.height))
                    .putFloat(sigma)
                    .putFloat(1.0F)
                    .putInt(support)
                    .get();
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(gaussianUbo.slice(), data);
        }
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "phaze/gui26 gaussian", target.getColorTextureView(), Optional.empty())) {
            pass.setPipeline(GAUSSIAN_PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("GaussianConfig", gaussianUbo.slice());
            pass.bindTexture("Sampler0", source.getColorTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.draw(3, 1, 0, 0);
        }
    }

    private static void runKawase(RenderTarget source, RenderTarget target, float offset, boolean downsample) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, KAWASE_UBO_SIZE)
                    .putVec2(1.0F / Math.max(1, source.width), 1.0F / Math.max(1, source.height))
                    .putFloat(offset)
                    .putInt(downsample ? 1 : 0)
                    .get();
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(kawaseUbo.slice(), data);
        }
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "phaze/gui26 dual kawase", target.getColorTextureView(), Optional.empty())) {
            pass.setPipeline(KAWASE_PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DualKawaseConfig", kawaseUbo.slice());
            pass.bindTexture("Sampler0", source.getColorTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.draw(3, 1, 0, 0);
        }
    }

    public static void close() {
        if (input != null) input.destroyBuffers();
        if (ping != null) ping.destroyBuffers();
        if (pong != null) pong.destroyBuffers();
        input = ping = pong = null;
        ready = false;
        lastHudCaptureNanos = 0L;
        if (gaussianUbo != null) gaussianUbo.close();
        gaussianUbo = null;
        if (kawaseUbo != null) kawaseUbo.close();
        kawaseUbo = null;
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("phaze", path);
    }
}
