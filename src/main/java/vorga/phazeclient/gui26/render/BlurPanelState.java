package vorga.phazeclient.gui26.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2fc;

record BlurPanelState(
        Matrix3x2fc pose,
        float x,
        float y,
        float width,
        float height,
        float radius,
        float strength,
        float tintOpacity,
        float transitionAlpha,
        int tintColor,
        GpuTextureView snapshot,
        GpuTextureView original
) implements GuiElementRenderState {
    @Override
    public void buildVertices(VertexConsumer out) {
        vertex(out, x, y, 0, 0);
        vertex(out, x, y + height, 0, height);
        vertex(out, x + width, y + height, width, height);
        vertex(out, x + width, y, width, 0);
    }

    private void vertex(VertexConsumer out, float px, float py, float localX, float localY) {
        int blur = Math.round(strength * 127.0F);
        int tint = Math.round(tintOpacity * 127.0F);
        int packedBlurAndTint = blur | (tint << 7);
        int alpha = Math.round(transitionAlpha * 255.0F);
        out.addVertexWith2DPose(pose, px, py)
                .setColor((alpha << 24) | (tintColor & 0x00FFFFFF))
                .setUv(localX, localY)
                .setUv1(Math.round(width * 16.0F), Math.round(height * 16.0F))
                .setUv2(packedBlurAndTint, Math.round(radius * 16.0F));
    }

    @Override
    public RenderPipeline pipeline() {
        return PhazePipelines.BLUR;
    }

    @Override
    public TextureSetup textureSetup() {
        var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        return TextureSetup.doubleTexture(snapshot, sampler, original, sampler);
    }

    @Override
    public ScreenRectangle scissorArea() {
        return null;
    }

    @Override
    public ScreenRectangle bounds() {
        return new ScreenRectangle(Math.round(x), Math.round(y), Math.round(width), Math.round(height)).transformMaxBounds(pose);
    }
}
