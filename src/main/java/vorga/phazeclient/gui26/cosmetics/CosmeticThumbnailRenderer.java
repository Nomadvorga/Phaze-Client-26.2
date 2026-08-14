package vorga.phazeclient.gui26.cosmetics;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Matrix4fStack;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/**
 * Draws the imported cosmetic model for a catalog card.
 *
 * <p>{@link PictureInPictureRenderer} owns a single texture and re-rasterises
 * it for every state it is handed, which would mean re-drawing every visible
 * model on every menu frame. That was the exact cost 1.21.4 removed with its
 * snapshot cache, so {@link #prepare} is replaced with a per-cosmetic texture
 * cache: a model is rasterised once and later frames only blit it.
 */
public final class CosmeticThumbnailRenderer extends PictureInPictureRenderer<CosmeticThumbnailState> {
    /** Frames a cached thumbnail may go unused before its texture is released. */
    private static final int EVICT_AFTER_FRAMES = 600;
    private static CosmeticThumbnailRenderer instance;

    private final Map<String, Thumbnail> thumbnails = new HashMap<>();
    private final Projection projection = new Projection();
    private final ProjectionMatrixBuffer projectionMatrixBuffer =
            new ProjectionMatrixBuffer("PIP - phaze cosmetic");
    private final SubmitNodeStorage submitNodeStorage = new SubmitNodeStorage();
    private long frame;
    private long rasterFrameId = Long.MIN_VALUE;

    public CosmeticThumbnailRenderer() {
        instance = this;
    }

    /** True once any correctly-sized snapshot for this catalog id exists. */
    public static boolean hasCachedThumbnail(String selection) {
        CosmeticThumbnailRenderer renderer = instance;
        if (renderer == null || selection == null) return false;
        String prefix = selection.toLowerCase(Locale.ROOT) + "@";
        for (Map.Entry<String, Thumbnail> entry : renderer.thumbnails.entrySet()) {
            if (entry.getKey().startsWith(prefix)
                    && entry.getValue().populated
                    && entry.getValue().visible) return true;
        }
        return false;
    }

    @Override
    public Class<CosmeticThumbnailState> getRenderStateClass() {
        return CosmeticThumbnailState.class;
    }

    @Override
    public void prepare(CosmeticThumbnailState state, GuiRenderState guiRenderState,
                        FeatureRenderDispatcher featureRenderDispatcher, int guiScale) {
        int width = (state.x1() - state.x0()) * guiScale;
        int height = (state.y1() - state.y0()) * guiScale;
        if (width <= 0 || height <= 0) return;

        frame++;
        evictStale();

        String key = state.selection().toLowerCase(Locale.ROOT) + "@" + width + "x" + height;
        Thumbnail thumbnail = thumbnails.get(key);
        if (thumbnail == null) {
            // Model parsing, texture upload and the first PIP raster are the
            // expensive part. Limit them to one catalog entry per GUI frame;
            // otherwise a wheel step exposing a whole row builds several GPU
            // targets at once and produces a visible frametime spike.
            if (rasterFrameId == state.frameId()) return;
            BlockbenchWingModel model = CosmeticsRenderer.thumbnailModel(state.selection());
            if (model == null) return;
            rasterFrameId = state.frameId();
            thumbnail = new Thumbnail(width, height);
            thumbnails.put(key, thumbnail);
            rasterise(state, thumbnail, model, featureRenderDispatcher, width, height);
        }
        thumbnail.lastUsedFrame = frame;

        if (!thumbnail.visible) return;
        // Alpha-zero submissions are cache warmups for rows below the
        // viewport. They must populate the snapshot but need no GUI blit.
        if (state.alpha() <= 0.0F) return;

        guiRenderState.addBlitToCurrentLayer(new BlitRenderState(
                RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA,
                TextureSetup.singleTexture(thumbnail.colorView,
                        RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST)),
                state.pose(),
                state.x0(), state.y0(), state.x1(), state.y1(),
                0.0F, 1.0F, 1.0F, 0.0F,
                premultipliedWhite(state.alpha()),
                state.scissorArea(),
                null));
    }

    private static int premultipliedWhite(float alpha) {
        int channel = Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F);
        // GUI_TEXTURED_PREMULTIPLIED_ALPHA requires RGB to fade together
        // with A. Keeping RGB at 255 leaves a bright model after its panel
        // has already disappeared during the menu close animation.
        return (channel << 24) | (channel << 16) | (channel << 8) | channel;
    }

    private void rasterise(CosmeticThumbnailState state, Thumbnail thumbnail,
                           BlockbenchWingModel model,
                           FeatureRenderDispatcher featureRenderDispatcher, int width, int height) {
        thumbnail.populated = true;
        thumbnail.visible = true;

        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                thumbnail.color, GuiRenderer.CLEAR_COLOR, thumbnail.depth, 0.0);
        projection.setupOrtho(-1000.0F, 1000.0F, width, height, true);
        RenderSystem.setProjectionMatrix(projectionMatrixBuffer.getBuffer(projection),
                ProjectionType.ORTHOGRAPHIC);
        RenderSystem.outputColorTextureOverride = thumbnail.colorView;
        RenderSystem.outputDepthTextureOverride = thumbnail.depthView;
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix();
        try {
            PoseStack poseStack = new PoseStack();
            poseStack.translate(width / 2.0F, height / 2.0F, 0.0F);
            submitModel(model, state.selection(), poseStack, width, height, submitNodeStorage);
            featureRenderDispatcher.renderAllFeatures(submitNodeStorage);
        } finally {
            modelViewStack.popMatrix();
            RenderSystem.outputColorTextureOverride = null;
            RenderSystem.outputDepthTextureOverride = null;
        }
    }

    /**
     * Reproduces the 1.21.4 catalog framing exactly: fit the model's projected
     * bounds into 84% of the card, view it down whichever axis it was authored
     * flat on, and keep the hand-tuned per-model turns.
     */
    private void submitModel(BlockbenchWingModel model, String selection, PoseStack poseStack,
                             float width, float height, SubmitNodeCollector collector) {
        Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
        BlockbenchWingModel.Bounds bounds = model.bounds();
        boolean frontIsXAxis = bounds.frontIsXAxis();
        float projectedWidth = frontIsXAxis ? bounds.depth() : bounds.width();
        float scale = Math.min(width * 0.84F / projectedWidth, height * 0.84F / bounds.height());

        poseStack.scale(scale, -scale, scale);
        if (frontIsXAxis) {
            poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
        } else {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        }
        String lower = selection.toLowerCase(Locale.ROOT);
        if (lower.contains("ally") || lower.contains("birb")) {
            poseStack.mulPose(Axis.YP.rotationDegrees(45.0F));
        } else if (lower.contains("turtle")) {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        }
        if (CosmeticsState.isWing(selection)
                && !CosmeticsState.WIMGS.equalsIgnoreCase(selection)
                && !CosmeticsState.FLUFFY_WINGS.equalsIgnoreCase(selection)) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
        }
        poseStack.translate(-bounds.centerX(), -bounds.centerY(), -bounds.centerZ());

        RecordingBufferSource buffers = new RecordingBufferSource();
        model.renderCatalog(poseStack, buffers, 0x00F000F0, poseStack.last());
        buffers.flush(collector);
    }

    /** Drops a cosmetic's cached image so the next frame re-rasterises it. */
    public void invalidate(String selection) {
        String prefix = selection.toLowerCase(Locale.ROOT) + "@";
        Iterator<Map.Entry<String, Thumbnail>> iterator = thumbnails.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Thumbnail> entry = iterator.next();
            if (!entry.getKey().startsWith(prefix)) continue;
            entry.getValue().close();
            iterator.remove();
        }
    }

    private void evictStale() {
        if ((frame & 63L) != 0L) return;
        Iterator<Map.Entry<String, Thumbnail>> iterator = thumbnails.entrySet().iterator();
        while (iterator.hasNext()) {
            Thumbnail thumbnail = iterator.next().getValue();
            if (frame - thumbnail.lastUsedFrame < EVICT_AFTER_FRAMES) continue;
            thumbnail.close();
            iterator.remove();
        }
    }

    @Override
    protected void renderToTexture(CosmeticThumbnailState state, PoseStack poseStack,
                                   SubmitNodeCollector collector) {
        // Unused: prepare() owns the whole rasterise-and-blit cycle so a
        // thumbnail can be cached per cosmetic rather than per renderer.
    }

    @Override
    protected String getTextureLabel() {
        return "phaze cosmetic";
    }

    @Override
    public void close() {
        super.close();
        thumbnails.values().forEach(Thumbnail::close);
        thumbnails.clear();
        projectionMatrixBuffer.close();
        if (instance == this) instance = null;
    }

    private static final class Thumbnail {
        private final GpuTexture color;
        private final GpuTextureView colorView;
        private final GpuTexture depth;
        private final GpuTextureView depthView;
        private boolean populated;
        private boolean visible;
        private long lastUsedFrame;

        private Thumbnail(int width, int height) {
            GpuDevice device = RenderSystem.getDevice();
            color = device.createTexture(() -> "Phaze cosmetic thumbnail", 13,
                    GpuFormat.RGBA8_UNORM, width, height, 1, 1);
            colorView = device.createTextureView(color);
            depth = device.createTexture(() -> "Phaze cosmetic thumbnail depth", 9,
                    GpuFormat.D32_FLOAT, width, height, 1, 1);
            depthView = device.createTextureView(depth);
        }

        private void close() {
            colorView.close();
            color.close();
            depthView.close();
            depth.close();
        }
    }
}
