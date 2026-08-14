package vorga.phazeclient.gui26.cosmetics;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.function.Function;

/** Render layer for imported cosmetics in both world and GUI previews. */
final class CosmeticRenderTypes {
    private static final RenderPipeline FLAT_TRANSLUCENT = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("phaze", "pipeline/cosmetic_flat_translucent"))
                    .withShaderDefine("ALPHA_CUTOUT", 0.1F)
                    // Deliberately omit PER_FACE_LIGHTING. Mirrored authored
                    // wings must not receive opposite directional shades.
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withCull(false)
                    // ENTITY_SNIPPET retains DepthStencilState.DEFAULT, so
                    // later translucent water cannot paint over the model.
                    .build());

    private static final Function<Identifier, RenderType> FLAT = Util.memoize(texture ->
            RenderType.create("phaze_cosmetic_flat_translucent",
                    RenderSetup.builder(FLAT_TRANSLUCENT)
                            .withTexture("Sampler0", texture)
                            .useLightmap()
                            .useOverlay()
                            .affectsCrumbling()
                            .sortOnUpload()
                            .setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE)
                            .createRenderSetup()));

    static RenderType flatTranslucent(Identifier texture) {
        return FLAT.apply(texture);
    }

    private CosmeticRenderTypes() { }
}
