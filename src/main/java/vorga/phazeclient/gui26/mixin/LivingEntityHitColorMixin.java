package vorga.phazeclient.gui26.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.render.HitColorContext;

@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityHitColorMixin {
    @Redirect(method = "submit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/EntityRenderState;FF)V"))
    private void phaze$submitLayerWithOverlay(RenderLayer<?, ?> layer, PoseStack poseStack,
                                               SubmitNodeCollector collector, int light,
                                               EntityRenderState rawState, float yRot, float xRot) {
        LivingEntityRenderState state = (LivingEntityRenderState) rawState;
        boolean armorOverlay = PhazeRuntime.enabled("hitcolor")
                && PhazeRuntime.bool("hitcolor", "Show Damage In Armor")
                && state.hasRedOverlay;
        if (armorOverlay) {
            HitColorContext.begin(OverlayTexture.pack(OverlayTexture.u(0.0F), OverlayTexture.RED_OVERLAY_V));
        }
        try {
            //noinspection unchecked,rawtypes
            ((RenderLayer) layer).submit(poseStack, collector, light, state, yRot, xRot);
        } finally {
            if (armorOverlay) HitColorContext.end();
        }
    }
}
