package vorga.phazeclient.gui26.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2fc;

/** Textured quad clipped by the same analytic SDF used by Phaze cards. */
record RoundedTextureState(
        Matrix3x2fc pose,
        float x,
        float y,
        float width,
        float height,
        float radius,
        int color,
        TextureSetup textureSetup,
        ScreenRectangle scissor
) implements GuiElementRenderState {
    @Override
    public void buildVertices(VertexConsumer out) {
        vertex(out, x, y, 0.0F, 0.0F);
        vertex(out, x, y + height, 0.0F, 1.0F);
        vertex(out, x + width, y + height, 1.0F, 1.0F);
        vertex(out, x + width, y, 1.0F, 0.0F);
    }

    private void vertex(VertexConsumer out, float px, float py, float u, float v) {
        out.addVertexWith2DPose(pose, px, py)
                .setColor(color)
                .setUv(u, v)
                .setUv1(Math.round(width * 16.0F), Math.round(height * 16.0F))
                .setUv2(Math.round(radius * 16.0F), 0);
    }

    @Override public RenderPipeline pipeline() { return PhazePipelines.ROUNDED_TEXTURE; }
    @Override public ScreenRectangle scissorArea() { return scissor; }
    @Override public ScreenRectangle bounds() {
        return new ScreenRectangle(Math.round(x), Math.round(y), Math.round(width), Math.round(height))
                .transformMaxBounds(pose);
    }
}
