package vorga.phazeclient.gui26.render;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

final class PhazePipelines {
    static final VertexFormat ROUND_FORMAT = VertexFormat.builder(0)
            .addAttribute("Position", GpuFormat.RGB32_FLOAT)
            .addAttribute("Color", GpuFormat.RGBA8_UNORM)
            .addAttribute("UV0", GpuFormat.RG32_FLOAT)
            .addAttribute("UV1", GpuFormat.RG16_SINT)
            .addAttribute("UV2", GpuFormat.RG16_SINT)
            .build();

    static final VertexFormat BLUR_FORMAT = VertexFormat.builder(0)
            .addAttribute("Position", GpuFormat.RGB32_FLOAT)
            .addAttribute("Color", GpuFormat.RGBA8_UNORM)
            .addAttribute("UV0", GpuFormat.RG32_FLOAT)
            .addAttribute("UV1", GpuFormat.RG16_SINT)
            .addAttribute("UV2", GpuFormat.RG16_SINT)
            .build();

    static final RenderPipeline ROUND = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
            .withLocation(id("pipeline/gui_round"))
            .withVertexShader(id("core/phaze_gui_round"))
            .withFragmentShader(id("core/phaze_gui_round"))
            .withVertexBinding(0, ROUND_FORMAT)
            .withCull(false)
            .build());

    static final RenderPipeline CIRCLE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
            .withLocation(id("pipeline/gui_circle_sdf"))
            .withVertexShader(id("core/phaze_gui_circle"))
            .withFragmentShader(id("core/phaze_gui_circle"))
            .withVertexBinding(0, ROUND_FORMAT)
            .withCull(false)
            .build());

    static final RenderPipeline HUE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
            .withLocation(id("pipeline/gui_hue_sdf"))
            .withVertexShader(id("core/phaze_gui_hue"))
            .withFragmentShader(id("core/phaze_gui_hue"))
            .withVertexBinding(0, ROUND_FORMAT)
            .withCull(false)
            .build());

    static final RenderPipeline MSDF = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
            .withLocation(id("pipeline/gui_msdf"))
            .withVertexShader(id("core/phaze_gui_msdf"))
            .withFragmentShader(id("core/phaze_gui_msdf"))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withCull(false)
            .build());

    static final RenderPipeline ICON = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
            .withLocation(id("pipeline/gui_icon_msdf"))
            .withVertexShader(id("core/phaze_gui_icon"))
            .withFragmentShader(id("core/phaze_gui_icon"))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withCull(false)
            .build());

    static final RenderPipeline ROUNDED_TEXTURE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
            .withLocation(id("pipeline/gui_rounded_texture"))
            .withVertexShader(id("core/phaze_gui_rounded_texture"))
            .withFragmentShader(id("core/phaze_gui_rounded_texture"))
            .withVertexBinding(0, ROUND_FORMAT)
            .withCull(false)
            .build());

    static final RenderPipeline BLUR = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
            .withLocation(id("pipeline/gui_blur"))
            .withVertexShader(id("core/phaze_gui_blur"))
            .withFragmentShader(id("core/phaze_gui_blur"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withVertexBinding(0, BLUR_FORMAT)
            .withCull(false)
            .build());

    private PhazePipelines() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("phaze", path);
    }
}
