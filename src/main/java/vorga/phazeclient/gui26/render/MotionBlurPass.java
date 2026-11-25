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
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.system.MemoryStack;
import vorga.phazeclient.gui26.PhazeRuntime;

import java.nio.ByteBuffer;
import java.util.Optional;

/** Depth-reprojected motion blur ported from the 1.21.4 client. */
public final class MotionBlurPass {
    private static final int CONFIG_SIZE = 320;
    private static final int STATIC_FRAMES_TO_SKIP = 8;
    private static final BindGroupLayout LAYOUT = BindGroupLayout.builder()
            .withSampler("MainSampler")
            .withSampler("MainDepthSampler")
            .withUniform("MotionBlurConfig", UniformType.UNIFORM_BUFFER)
            .build();
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                    .withLocation(id("pipeline/motion_blur"))
                    .withVertexShader(Identifier.fromNamespaceAndPath("minecraft", "core/screenquad"))
                    .withFragmentShader(id("core/motion_blur"))
                    .withBindGroupLayout(LAYOUT)
                    .withCull(false)
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .build());

    private static final Matrix4f currentView = new Matrix4f();
    private static final Matrix4f currentProjection = new Matrix4f();
    private static final Matrix4f previousView = new Matrix4f();
    private static final Matrix4f previousProjection = new Matrix4f();
    private static final Matrix4f inverseView = new Matrix4f();
    private static final Matrix4f inverseProjection = new Matrix4f();
    private static final Vector3f currentPosition = new Vector3f();
    private static final Vector3f previousPosition = new Vector3f();
    private static Vec3 currentWorldPosition = Vec3.ZERO;
    private static Vec3 previousWorldPosition = Vec3.ZERO;
    private static Object historyLevel;
    private static Object historyCameraType;
    private static long lastCaptureNanos;
    private static TextureTarget input;
    private static GpuBuffer config;
    private static boolean historyValid;
    private static boolean frameCaptured;
    private static int staticFrames;
    private static long lastFrameNanos = System.nanoTime();
    private static float smoothedFps;

    private MotionBlurPass() { }

    public static void capture(CameraRenderState camera) {
        Minecraft mc = Minecraft.getInstance();
        if (!PhazeRuntime.enabled("motion_blur") || mc.level == null) {
            historyValid = false;
            frameCaptured = false;
            staticFrames = 0;
            return;
        }
        long now = System.nanoTime();
        Object cameraType = mc.gameRenderer.gameRenderState().optionsRenderState.cameraType;
        if (historyLevel != mc.level || historyCameraType != cameraType || now - lastCaptureNanos > 1_000_000_000L
                || currentWorldPosition.distanceToSqr(camera.pos) > 64 * 64) {
            historyValid = false;
            staticFrames = 0;
            lastFrameNanos = now;
            smoothedFps = 0;
        }
        lastCaptureNanos = now;
        historyLevel = mc.level;
        historyCameraType = cameraType;
        currentView.set(camera.viewRotationMatrix);
        currentProjection.set(camera.projectionMatrix);
        currentWorldPosition = camera.pos;
        frameCaptured = true;
        if (!historyValid) {
            previousView.set(currentView);
            previousProjection.set(currentProjection);
            previousWorldPosition = currentWorldPosition;
            historyValid = true;
        }
        boolean still = currentView.equals(previousView)
                && currentProjection.equals(previousProjection)
                && currentWorldPosition.equals(previousWorldPosition);
        staticFrames = still ? Math.min(STATIC_FRAMES_TO_SKIP, staticFrames + 1) : 0;
    }

    public static void applyBeforeHand() {
        if (!frameCaptured || !historyValid || !PhazeRuntime.enabled("motion_blur")) return;
        updateFps();
        float strength = (float)PhazeRuntime.number("motion_blur", "Strength");
        if (strength != 0.0F && staticFrames < STATIC_FRAMES_TO_SKIP) render(strength);
        previousView.set(currentView);
        previousProjection.set(currentProjection);
        previousWorldPosition = currentWorldPosition;
        frameCaptured = false;
    }

    private static void render(float strength) {
        Minecraft minecraft = Minecraft.getInstance();
        RenderTarget main = minecraft.gameRenderer.mainRenderTarget();
        GpuTexture source = main.getColorTexture();
        if (source == null || main.getDepthTextureView() == null) return;
        ensure(source);
        if (!historyValid) return;
        GpuTexture copy = input.getColorTexture();
        if (copy == null) return;
        int width = Math.min(source.getWidth(0), copy.getWidth(0));
        int height = Math.min(source.getHeight(0), copy.getHeight(0));
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                source, copy, 0, 0, 0, 0, 0, width, height);

        int samples = sampleCount((int)Math.round(PhazeRuntime.number("motion_blur", "Quality")));
        float scaledStrength = strength;
        if (PhazeRuntime.bool("motion_blur", "Refresh Rate Scaling")) {
            int refresh = refreshRate();
            scaledStrength *= Math.max(1.0F, smoothedFps / Math.max(1, refresh));
        }
        float handThreshold = (float)PhazeRuntime.number("motion_blur", "Hand Depth Threshold");
        writeConfig(width, height, scaledStrength, samples, handThreshold);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "phaze/motion blur", main.getColorTextureView(), Optional.empty())) {
            pass.setPipeline(PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("MotionBlurConfig", config.slice());
            pass.bindTexture("MainSampler", input.getColorTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.bindTexture("MainDepthSampler", main.getDepthTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.draw(3, 1, 0, 0);
        }
    }

    private static void writeConfig(int width, int height, float strength, int samples, float handThreshold) {
        inverseView.set(currentView).invert();
        inverseProjection.set(currentProjection).invert();
        if (RenderSystem.getDevice().getDeviceInfo().isZZeroToOne()) {
            inverseProjection.translate(0, 0, .5F).scale(1, 1, .5F);
        }
        // Subtract in double precision before uploading. Modulo world coordinates jumped by
        // 30000 blocks at wrap boundaries and lost small movements far from the origin.
        currentPosition.set((float)(currentWorldPosition.x - previousWorldPosition.x),
                (float)(currentWorldPosition.y - previousWorldPosition.y), (float)(currentWorldPosition.z - previousWorldPosition.z));
        previousPosition.zero();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, CONFIG_SIZE)
                    .putMat4f(inverseView)
                    .putMat4f(inverseProjection)
                    .putMat4f(previousView)
                    .putMat4f(previousProjection)
                    .putVec4(currentPosition.x, currentPosition.y, currentPosition.z, strength)
                    .putVec4(previousPosition.x, previousPosition.y, previousPosition.z, 1.0F / samples)
                    // Hands have not been submitted; legacy depth cutoffs are invalid with reversed Z.
                    .putVec4(width, height, 0.0F, 0.0F)
                    .putIVec4(samples, samples / 2, 1, 0)
                    .get();
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(config.slice(), data);
        }
    }

    private static void ensure(GpuTexture source) {
        int width = source.getWidth(0);
        int height = source.getHeight(0);
        if (input == null) input = new TextureTarget("phaze/motion blur input", width, height, false, source.getFormat());
        else if (input.getColorTexture().getFormat() != source.getFormat()) {
            input.destroyBuffers();
            input = new TextureTarget("phaze/motion blur input", width, height, false, source.getFormat());
            historyValid = false;
        } else if (input.width != width || input.height != height) {
            input.resize(width, height);
            historyValid = false;
        }
        if (config == null || config.isClosed()) {
            config = RenderSystem.getDevice().createBuffer(() -> "phaze/motion blur config",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, CONFIG_SIZE);
        }
    }

    private static int sampleCount(int quality) {
        int base = switch (Math.max(0, Math.min(3, quality))) {
            case 0 -> 8;
            case 1 -> 12;
            case 2 -> 16;
            default -> 24;
        };
        if (smoothedFps < 30.0F) return Math.max(6, base / 2);
        if (smoothedFps < 60.0F) return Math.max(8, Math.round(base * .75F));
        if (smoothedFps > 144.0F) return Math.round(base * 1.25F);
        return base;
    }

    private static void updateFps() {
        long now = System.nanoTime();
        float dt = (now - lastFrameNanos) / 1_000_000_000.0F;
        lastFrameNanos = now;
        if (dt <= 0.0F || dt >= 1.0F) return;
        float fps = 1.0F / dt;
        smoothedFps = smoothedFps <= 0.0F ? fps : smoothedFps + (fps - smoothedFps) * .1F;
    }

    private static int refreshRate() {
        long window = Minecraft.getInstance().getWindow().handle();
        long monitor = GLFW.glfwGetWindowMonitor(window);
        if (monitor == 0L) monitor = GLFW.glfwGetPrimaryMonitor();
        GLFWVidMode mode = monitor == 0L ? null : GLFW.glfwGetVideoMode(monitor);
        return mode == null ? 60 : Math.max(1, mode.refreshRate());
    }

    public static void close() {
        if (input != null) input.destroyBuffers();
        input = null;
        if (config != null) config.close();
        config = null;
        historyValid = frameCaptured = false;
        historyLevel = historyCameraType = null;
        staticFrames = 0;
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("phaze", path);
    }
}
