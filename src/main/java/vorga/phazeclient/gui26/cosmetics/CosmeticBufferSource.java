package vorga.phazeclient.gui26.cosmetics;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * Stands in for the {@code MultiBufferSource} the cosmetic renderers were
 * written against.
 *
 * <p>26.2 removed that interface: entity rendering now collects submit nodes
 * and only hands out a {@link VertexConsumer} once, inside a custom-geometry
 * callback. Keeping the original one-method shape lets every cosmetic renderer
 * stay as it was, with the call site deciding where the buffer comes from —
 * {@code submitCustomGeometry} in world, or a direct buffer for the catalog
 * preview.
 */
@FunctionalInterface
public interface CosmeticBufferSource {
    VertexConsumer getBuffer(RenderType type);
}
