package vorga.phazeclient.gui26.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2fc;

record RoundedRectState(
        Matrix3x2fc pose,
        float x,
        float y,
        float width,
        float height,
        float radius,
        float softness,
        int topLeft,
        int bottomLeft,
        int bottomRight,
        int topRight,
        boolean outline,
        float outlineThickness,
        ScreenRectangle scissor
) implements GuiElementRenderState {
    @Override
    public void buildVertices(VertexConsumer out) {
        vertex(out, x, y, 0, 0, topLeft);
        vertex(out, x, y + height, 0, height, bottomLeft);
        vertex(out, x + width, y + height, width, height, bottomRight);
        vertex(out, x + width, y, width, 0, topRight);
    }

    private void vertex(VertexConsumer out, float px, float py, float localX, float localY, int color) {
        out.addVertexWith2DPose(pose, px, py)
                .setColor(color)
                .setUv(localX, localY)
                .setUv1(Math.round(width * 16.0F), Math.round(height * 16.0F))
                .setUv2(Math.round(radius * 16.0F), outline ? -Math.round(outlineThickness * 16.0F) : Math.round(softness * 16.0F));
    }

    @Override
    public RenderPipeline pipeline() {
        return PhazePipelines.ROUND;
    }

    @Override
    public TextureSetup textureSetup() {
        return TextureSetup.noTexture();
    }

    @Override
    public ScreenRectangle scissorArea() {
        return scissor;
    }

    @Override
    public ScreenRectangle bounds() {
        return new ScreenRectangle(Math.round(x), Math.round(y), Math.round(width), Math.round(height)).transformMaxBounds(pose);
    }
}
