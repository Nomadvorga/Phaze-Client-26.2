package vorga.phazeclient.gui26.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2fc;

record MsdfTextState(
        Matrix3x2fc pose,
        PhazeMsdfFont font,
        String text,
        float size,
        float x,
        float y,
        int color,
        ScreenRectangle scissor
) implements GuiElementRenderState {
    @Override
    public void buildVertices(VertexConsumer out) {
        float cursor = x;
        float baseline = y + size * 0.80F;
        for (int index = 0; index < text.length();) {
            int codePoint = text.codePointAt(index);
            index += Character.charCount(codePoint);
            PhazeMsdfFont.Glyph glyph = font.glyph(codePoint);
            if (glyph == null) continue;
            PhazeMsdfFont.Bounds plane = glyph.plane();
            PhazeMsdfFont.Bounds atlas = glyph.atlas();
            if (plane != null && atlas != null) {
                float x0 = cursor + plane.left() * size;
                float x1 = cursor + plane.right() * size;
                float y0 = baseline - plane.top() * size;
                float y1 = baseline - plane.bottom() * size;
                float u0 = atlas.left() / font.atlasWidth();
                float u1 = atlas.right() / font.atlasWidth();
                float v0 = 1.0F - atlas.top() / font.atlasHeight();
                float v1 = 1.0F - atlas.bottom() / font.atlasHeight();
                vertex(out, x0, y0, u0, v0);
                vertex(out, x0, y1, u0, v1);
                vertex(out, x1, y1, u1, v1);
                vertex(out, x1, y0, u1, v0);
            }
            cursor += glyph.advance() * size;
        }
    }

    private void vertex(VertexConsumer out, float px, float py, float u, float v) {
        out.addVertexWith2DPose(pose, px, py).setUv(u, v).setColor(color);
    }

    @Override
    public RenderPipeline pipeline() {
        return PhazePipelines.MSDF;
    }

    @Override
    public TextureSetup textureSetup() {
        return TextureSetup.singleTexture(font.texture().getTextureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
    }

    @Override
    public ScreenRectangle scissorArea() {
        return scissor;
    }

    @Override
    public ScreenRectangle bounds() {
        return new ScreenRectangle(Math.round(x), Math.round(y),
                Math.max(1, Math.round(font.width(text, size))), Math.max(1, Math.round(size * 1.15F)))
                .transformMaxBounds(pose);
    }
}
