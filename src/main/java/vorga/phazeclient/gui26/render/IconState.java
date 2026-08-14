package vorga.phazeclient.gui26.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2fc;

record IconState(Matrix3x2fc pose, PhazeIconAtlas atlas, PhazeIconAtlas.Icon icon,
                 float x, float y, float width, float height, int color,
                 boolean mirrorX, ScreenRectangle scissor) implements GuiElementRenderState {
    @Override
    public void buildVertices(VertexConsumer out) {
        float drawW = width;
        float drawH = drawW / icon.aspect();
        if (drawH > height) {
            drawH = height;
            drawW = drawH * icon.aspect();
        }
        float x0 = x + (width - drawW) * .5F;
        float y0 = y + (height - drawH) * .5F;
        float leftU = mirrorX ? icon.maxU() : icon.minU();
        float rightU = mirrorX ? icon.minU() : icon.maxU();
        vertex(out, x0, y0, leftU, icon.minV());
        vertex(out, x0, y0 + drawH, leftU, icon.maxV());
        vertex(out, x0 + drawW, y0 + drawH, rightU, icon.maxV());
        vertex(out, x0 + drawW, y0, rightU, icon.minV());
    }

    private void vertex(VertexConsumer out, float px, float py, float u, float v) {
        out.addVertexWith2DPose(pose, px, py).setUv(u, v).setColor(color);
    }

    @Override public RenderPipeline pipeline() { return PhazePipelines.ICON; }
    @Override public TextureSetup textureSetup() {
        return TextureSetup.singleTexture(atlas.texture().getTextureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
    }
    @Override public ScreenRectangle scissorArea() { return scissor; }
    @Override public ScreenRectangle bounds() {
        return new ScreenRectangle(Math.round(x), Math.round(y), Math.round(width), Math.round(height)).transformMaxBounds(pose);
    }
}
