package vorga.phazeclient.api.system.draw;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Matrix4f;
import vorga.phazeclient.base.QuickImports;

import static com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS;
import static com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX_COLOR;

import com.mojang.blaze3d.vertex.BufferBuilder;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DrawEngineImpl implements DrawEngine, QuickImports {

    /**
     * Layer for the self-contained textured quad below.
     *
     * <p>1.21.4 issued this as
     * {@code RenderSystem.setShader(ShaderProgramKeys.POSITION_TEX_COLOR)}
     * followed by {@code BufferRenderer.drawWithGlobalProgram(...)}. Both
     * are gone in 1.21.11; drawing now goes through a {@link RenderType}
     * wrapping a {@link net.minecraft.client.renderer.RenderPipelines} entry,
     * whose {@code draw} performs the GpuDevice / CommandEncoder /
     * RenderPass submission internally.
     *
     * <p>{@code GUI_TEXTURED} is vanilla's position-texture-color pipeline
     * for GUI space, which is what the old POSITION_TEX_COLOR program was
     * being used for here.
     */
    private static final RenderType TEXTURED_QUAD_LAYER = RenderType.create(
            "phaze_textured_quad",
            RenderSetup.builder(RenderPipelines.GUI_TEXTURED).sortOnUpload().createRenderSetup());

    @Override
    public void quad(Matrix4f matrix4f, BufferBuilder buffer, float x, float y, float width, float height) {
        buffer.addVertex(matrix4f, x, y, 0);
        buffer.addVertex(matrix4f, x, y + height, 0);
        buffer.addVertex(matrix4f, x + width, y + height, 0);
        buffer.addVertex(matrix4f, x + width, y, 0);
    }

    @Override
    public void quad(Matrix4f matrix4f, BufferBuilder buffer, float x, float y, float width, float height, int color) {
        buffer.addVertex(matrix4f, x, y, 0).setColor(color);
        buffer.addVertex(matrix4f, x, y + height, 0).setColor(color);
        buffer.addVertex(matrix4f, x + width, y + height, 0).setColor(color);
        buffer.addVertex(matrix4f, x + width, y, 0).setColor(color);
    }

    @Override
    public void quad(Matrix4f matrix4f, float x, float y, float width, float height, int color) {
        BufferBuilder buffer = tessellator().begin(QUADS, POSITION_TEX_COLOR);
        buffer.addVertex(matrix4f, x, y + height, 0).setUv(0, 0).setColor(color);
        buffer.addVertex(matrix4f, x + width, y + height, 0).setUv(0, 1).setColor(color);
        buffer.addVertex(matrix4f, x + width, y, 0).setUv(1, 1).setColor(color);
        buffer.addVertex(matrix4f, x, y, 0).setUv(1, 0).setColor(color);
        // 1.21.11 defers DrawContext work into a GuiRenderState, so this
        // immediate draw runs outside the GUI pass and must install the
        // GUI ortho projection (and its z = -11000 model-view) itself.
        vorga.phazeclient.api.system.draw.GuiProjection.begin();
        try {
            TEXTURED_QUAD_LAYER.draw(buffer.buildOrThrow());
        } finally {
            vorga.phazeclient.api.system.draw.GuiProjection.end();
        }
    }
}
