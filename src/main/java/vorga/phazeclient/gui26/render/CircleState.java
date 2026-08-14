package vorga.phazeclient.gui26.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2fc;

/** A sub-pixel analytic SDF circle; no bitmap control texture is sampled. */
record CircleState(
        Matrix3x2fc pose,
        float x,
        float y,
        float diameter,
        int color,
        ScreenRectangle scissor
) implements GuiElementRenderState {
    @Override
    public void buildVertices(VertexConsumer out) {
        vertex(out, x, y, 0.0F, 0.0F);
        vertex(out, x, y + diameter, 0.0F, 1.0F);
        vertex(out, x + diameter, y + diameter, 1.0F, 1.0F);
        vertex(out, x + diameter, y, 1.0F, 0.0F);
    }

    private void vertex(VertexConsumer out, float px, float py, float u, float v) {
        out.addVertexWith2DPose(pose, px, py)
                .setColor(color)
                .setUv(u, v)
                .setUv1(Math.round(diameter * 16.0F), Math.round(diameter * 16.0F))
                .setUv2(0, 0);
    }

    @Override
    public RenderPipeline pipeline() {
        return PhazePipelines.CIRCLE;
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
        return new ScreenRectangle(Math.round(x), Math.round(y), Math.round(diameter), Math.round(diameter))
                .transformMaxBounds(pose);
    }
}
