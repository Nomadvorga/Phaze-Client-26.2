package vorga.phazeclient.gui26.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import org.joml.Matrix3x2f;
import org.joml.Quaternionfc;
import org.joml.Vector2f;
import org.joml.Vector3fc;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.pipeline.RenderTarget;
import vorga.phazeclient.gui26.cosmetics.CosmeticThumbnailState;

/** Submission facade for Phaze-owned GUI primitives. */
public final class PhazeCanvas {
    private static long nextFrameId;

    private final GuiGraphicsExtractor graphics;
    private final PhazeMsdfFont regular;
    private final PhazeMsdfFont bold;
    private final long frameId;
    private ScreenRectangle scissor;

    public PhazeCanvas(GuiGraphicsExtractor graphics) {
        this.graphics = graphics;
        this.regular = PhazeMsdfFont.regular();
        this.bold = PhazeMsdfFont.bold();
        this.frameId = ++nextFrameId;
    }

    public void roundedRect(float x, float y, float width, float height, float radius, float softness, int color) {
        roundedGradient(x, y, width, height, radius, color, color, color, color, softness);
    }

    /** One analytic rect with square top corners and rounded bottom corners. */
    public void bottomRoundedRect(float x, float y, float width, float height, float radius, float softness, int color) {
        graphics.guiRenderState.addGuiElement(new RoundedRectState(
                new Matrix3x2f(graphics.pose()), x, y, width, height, -Math.abs(radius), softness,
                color, color, color, color, false, 0, scissor));
    }

    public void roundedGradient(float x, float y, float width, float height, float radius,
                                int topLeft, int bottomLeft, int bottomRight, int topRight) {
        roundedGradient(x, y, width, height, radius, topLeft, bottomLeft, bottomRight, topRight, 1.0F);
    }

    private void roundedGradient(float x, float y, float width, float height, float radius,
                                 int topLeft, int bottomLeft, int bottomRight, int topRight, float softness) {
        graphics.guiRenderState.addGuiElement(new RoundedRectState(
                new Matrix3x2f(graphics.pose()), x, y, width, height, radius, softness,
                topLeft, bottomLeft, bottomRight, topRight, false, 0, scissor));
    }

    public void roundedOutline(float x, float y, float width, float height, float radius, int color) {
        roundedOutline(x, y, width, height, radius, .35F, color);
    }

    public void roundedOutlineThick(float x, float y, float width, float height, float radius, int color) {
        roundedOutline(x, y, width, height, radius, 3.6F, color);
    }

    /** Analytic distance-field circle used by legacy toggle and slider controls. */
    public void circle(float x, float y, float diameter, int color) {
        graphics.guiRenderState.addGuiElement(new CircleState(
                new Matrix3x2f(graphics.pose()), x, y, diameter, color, scissor));
    }

    /** Continuous analytic HSV hue strip; avoids seams between gradient rects. */
    public void hueBar(float x, float y, float width, float height, float radius, int color) {
        graphics.guiRenderState.addGuiElement(new HueBarState(
                new Matrix3x2f(graphics.pose()), x, y, width, height, radius, color, scissor));
    }

    public void roundedOutline(float x, float y, float width, float height, float radius, float thickness, int color) {
        graphics.guiRenderState.addGuiElement(new RoundedRectState(
                new Matrix3x2f(graphics.pose()), x, y, width, height, radius, 1.0F,
                color, color, color, color, true, thickness, scissor));
    }

    public void blur(float x, float y, float width, float height, float radius) {
        blurTinted(x, y, width, height, radius, 1.0F, 0.0F, 1.0F, 0xFFFFFFFF);
    }

    public void blur(float x, float y, float width, float height, float radius, float strength) {
        blurTinted(x, y, width, height, radius, strength, 0.0F, 1.0F, 0xFFFFFFFF);
    }

    public void blur(float x, float y, float width, float height, float radius, float strength, float opacity) {
        blurTinted(x, y, width, height, radius, strength, 0.0F, opacity, 0xFFFFFFFF);
    }

    public void blurTinted(float x, float y, float width, float height, float radius, float strength,
                           float tintOpacity, float transitionAlpha, int tintColor) {
        // Never submit an uninitialised black render target on the first
        // frame after enabling blur or resizing the window.
        if (!BlurSnapshot.isReady()) return;
        graphics.guiRenderState.addGuiElement(new BlurPanelState(
                new Matrix3x2f(graphics.pose()), x, y, width, height, radius,
                Math.max(0.0F, Math.min(1.0F, strength)),
                Math.max(0.0F, Math.min(1.0F, tintOpacity)),
                Math.max(0.0F, Math.min(1.0F, transitionAlpha)), tintColor,
                BlurSnapshot.view(), BlurSnapshot.originalView()));
    }

    public void text(String text, float size, float x, float y, int color) {
        submitText(regular, text, size, x, y, color);
    }

    public void bold(String text, float size, float x, float y, int color) {
        submitText(bold, text, size, x, y, color);
    }

    public void icon(String id, float x, float y, float width, float height, int color) {
        icon(id, x, y, width, height, color, false);
    }

    public void iconMirroredX(String id, float x, float y, float width, float height, int color) {
        icon(id, x, y, width, height, color, true);
    }

    private void icon(String id, float x, float y, float width, float height, int color, boolean mirrorX) {
        PhazeIconAtlas atlas = PhazeIconAtlas.get();
        PhazeIconAtlas.Icon icon = atlas.icon(id);
        if (icon == null) return;
        graphics.guiRenderState.addGuiElement(new IconState(
                new Matrix3x2f(graphics.pose()), atlas, icon, x, y, width, height, color, mirrorX, scissor));
    }

    public void clip(float x, float y, float width, float height) {
        ScreenRectangle transformed = new ScreenRectangle(
                Math.round(x), Math.round(y), Math.max(0, Math.round(width)), Math.max(0, Math.round(height)))
                .transformMaxBounds(new Matrix3x2f(graphics.pose()));
        // GuiRenderer consumes GUI-scaled scissors but validates the resulting
        // device rectangle against the active render target. During resize the
        // Window dimensions can lag behind that target for a frame, so derive
        // the limits from the framebuffer that is actually being rendered.
        Minecraft minecraft = Minecraft.getInstance();
        RenderTarget target = minecraft.gameRenderer.mainRenderTarget();
        float guiScale = Math.max(1.0F, minecraft.getWindow().getGuiScale());
        int renderWidth = target == null
                ? Math.max(1, minecraft.getWindow().getGuiScaledWidth())
                : Math.max(1, (int)Math.floor(target.width / guiScale));
        int renderHeight = target == null
                ? Math.max(1, minecraft.getWindow().getGuiScaledHeight())
                : Math.max(1, (int)Math.floor(target.height / guiScale));
        int left = Math.max(0, Math.min(renderWidth, transformed.left()));
        int top = Math.max(0, Math.min(renderHeight, transformed.top()));
        int right = Math.max(left, Math.min(renderWidth, transformed.right()));
        int bottom = Math.max(top, Math.min(renderHeight, transformed.bottom()));
        scissor = new ScreenRectangle(left, top, right - left, bottom - top);
    }

    public void unclip() {
        scissor = null;
    }

    /**
     * Draws a real item icon. This is the one place the canvas hands work to
     * vanilla's GUI renderer rather than submitting a Phaze element, because
     * item models carry their own geometry and transforms.
     */
    public void item(net.minecraft.world.item.ItemStack stack, int x, int y) {
        if (stack == null || stack.isEmpty()) return;
        graphics.item(stack, x, y);
    }

    /** Draws a regular/dynamic texture using normalized UVs. */
    public void texture(net.minecraft.resources.Identifier texture, float x, float y,
                        float width, float height, float u0, float v0, float u1, float v1) {
        if (texture == null || width <= 0 || height <= 0) return;
        graphics.blit(texture, Math.round(x), Math.round(y), Math.round(x + width), Math.round(y + height),
                u0, v0, u1, v1);
    }

    /** Draws a texture region with GUI fade applied to the final blit. */
    public void texture(net.minecraft.resources.Identifier texture, float x, float y,
                        float width, float height, int textureWidth, int textureHeight,
                        int sourceX, int sourceY, int sourceWidth, int sourceHeight,
                        float alpha) {
        if (texture == null || width <= 0 || height <= 0) return;
        int channel = Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F);
        var loaded = Minecraft.getInstance().getTextureManager().getTexture(texture);
        graphics.guiRenderState.addGuiElement(new BlitRenderState(
                RenderPipelines.GUI_TEXTURED,
                TextureSetup.singleTexture(loaded.getTextureView(), loaded.getSampler()),
                new Matrix3x2f(graphics.pose()),
                Math.round(x), Math.round(y), Math.round(x + width), Math.round(y + height),
                sourceX / (float)textureWidth,
                (sourceX + sourceWidth) / (float)textureWidth,
                sourceY / (float)textureHeight,
                (sourceY + sourceHeight) / (float)textureHeight,
                (channel << 24) | 0x00FFFFFF,
                scissor));
    }

    /** Draws a full texture through an analytic rounded-rectangle mask. */
    public void roundedTexture(net.minecraft.resources.Identifier texture, float x, float y,
                               float width, float height, float radius, float alpha) {
        if (texture == null || width <= 0 || height <= 0 || alpha <= 0.0F) return;
        int channel = Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F);
        var loaded = Minecraft.getInstance().getTextureManager().getTexture(texture);
        graphics.guiRenderState.addGuiElement(new RoundedTextureState(
                new Matrix3x2f(graphics.pose()), x, y, width, height, radius,
                (channel << 24) | 0x00FFFFFF,
                TextureSetup.singleTexture(loaded.getTextureView(), loaded.getSampler()), scissor));
    }

    /**
     * Queues the imported 3D model of a cosmetic inside the given rectangle.
     * Rasterising happens in the picture-in-picture pass, so nothing is drawn
     * until the GUI renderer resolves this frame.
     */
    public void cosmeticModel(String selection, float x, float y, float width, float height) {
        cosmeticModel(selection, x, y, width, height, 1.0F);
    }

    public void cosmeticModel(String selection, float x, float y, float width, float height,
                              float alpha) {
        int x0 = Math.round(x);
        int y0 = Math.round(y);
        int x1 = Math.round(x + width);
        int y1 = Math.round(y + height);
        if (x1 <= x0 || y1 <= y0) return;
        graphics.guiRenderState.addPicturesInPictureState(
                new CosmeticThumbnailState(selection, x0, y0, x1, y1, alpha,
                        frameId, new Matrix3x2f(graphics.pose()), scissor));
    }

    /**
     * Queues a live entity, used by the cosmetics preview. The entity carries
     * whatever cosmetic the catalog is previewing through its render state.
     */
    public void entity(EntityRenderState state, float size, Vector3fc translation,
                       Quaternionfc rotation, Quaternionfc cameraAngle,
                       float x, float y, float width, float height) {
        Matrix3x2f pose = new Matrix3x2f(graphics.pose());
        Vector2f a = pose.transformPosition(x, y, new Vector2f());
        Vector2f b = pose.transformPosition(x + width, y + height, new Vector2f());
        int x0 = Math.round(Math.min(a.x, b.x));
        int y0 = Math.round(Math.min(a.y, b.y));
        int x1 = Math.round(Math.max(a.x, b.x));
        int y1 = Math.round(Math.max(a.y, b.y));
        if (x1 <= x0 || y1 <= y0) return;
        float transformScale = (float)Math.sqrt(pose.m00() * pose.m00() + pose.m01() * pose.m01());
        state.lightCoords = 0x00F000F0;
        graphics.guiRenderState.addPicturesInPictureState(new GuiEntityRenderState(
                state, translation, rotation, cameraAngle,
                x0, y0, x1, y1, size * transformScale, scissor));
    }

    public float width(String text, float size) {
        return regular.width(text, size);
    }

    public float boldWidth(String text, float size) {
        return bold.width(text, size);
    }

    /** Places regular MSDF text by its actual visible glyph bounds, not by a guessed baseline. */
    public float centeredTextY(String text, float size, float boxY, float boxHeight) {
        return centeredTextY(regular, text, size, boxY, boxHeight);
    }

    /** Aligns an icon's visual centre with text rendered at {@code textY}. */
    public float iconYForText(String text, float textSize, float textY, float iconSize) {
        PhazeMsdfFont.TextBounds bounds = regular.textBounds(text);
        float visibleCenter = textY + 0.5F + (bounds.top() + bounds.bottom()) * textSize * 0.5F;
        return visibleCenter - iconSize * 0.5F;
    }

    public float iconAspect(String id) {
        PhazeIconAtlas.Icon icon = PhazeIconAtlas.get().icon(id);
        return icon == null ? 1.0F : icon.aspect();
    }

    private static float centeredTextY(PhazeMsdfFont font, String text, float size,
                                       float boxY, float boxHeight) {
        PhazeMsdfFont.TextBounds bounds = font.textBounds(text);
        float visibleCenter = (bounds.top() + bounds.bottom()) * size * 0.5F;
        // submitText adds the shared half-pixel optical offset.
        return boxY + boxHeight * 0.5F - visibleCenter - 0.5F;
    }

    private void submitText(PhazeMsdfFont font, String text, float size, float x, float y, int color) {
        if (text == null || text.isEmpty()) {
            return;
        }
        graphics.guiRenderState.addGuiElement(new MsdfTextState(
                new Matrix3x2f(graphics.pose()), font, text, size, x, y + 0.5F, color, scissor));
    }
}
