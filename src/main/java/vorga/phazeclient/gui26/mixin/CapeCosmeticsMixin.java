package vorga.phazeclient.gui26.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.cosmetics.CosmeticsRenderer;
import vorga.phazeclient.gui26.cosmetics.CosmeticsState;
import vorga.phazeclient.gui26.cosmetics.RecordingBufferSource;
import vorga.phazeclient.gui26.cosmetics.WavyCapeRenderer;
import vorga.phazeclient.gui26.PhazeRuntime;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.world.item.ItemStack;

/**
 * Draws a selected Phaze cape through Minecraft's own cape model.
 *
 * <p>The account does not need a Mojang cape: the layer is taken over entirely
 * whenever a Phaze cape is selected, which also covers the case where a vanilla
 * cape or an elytra would otherwise win the slot.
 */
@Mixin(CapeLayer.class)
abstract class CapeCosmeticsMixin {
    @Shadow
    @Final
    private HumanoidModel<AvatarRenderState> model;

    @Shadow
    private boolean hasLayer(ItemStack stack, EquipmentClientInfo.LayerType type) {
        throw new AssertionError("mixin shadow");
    }

    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private void phaze$submitCustomCape(PoseStack poseStack, SubmitNodeCollector collector,
                                        int lightCoords, AvatarRenderState state,
                                        float yRot, float xRot, CallbackInfo ci) {
        String selection = CosmeticsRenderer.capeSelectionFor(state);
        if (PhazeRuntime.enabled("wave_capes")) {
            boolean custom = CosmeticsState.isCape(selection);
            Identifier texture = custom ? CosmeticsRenderer.capeTexture(selection)
                    : state.skin.cape() == null ? null : state.skin.cape().texturePath();
            if (texture != null) {
                ci.cancel();
                if (state.isInvisible || !state.showCape
                        || (!custom && hasLayer(state.chestEquipment, EquipmentClientInfo.LayerType.WINGS))) return;
                poseStack.pushPose();
                if (hasLayer(state.chestEquipment, EquipmentClientInfo.LayerType.HUMANOID)) {
                    poseStack.translate(0F, -0.053125F, 0.06875F);
                }
                RecordingBufferSource buffers = new RecordingBufferSource();
                WavyCapeRenderer.renderWavyCape(poseStack, buffers, texture, lightCoords, state);
                if (!buffers.isEmpty()) buffers.flush(collector);
                poseStack.popPose();
                return;
            }
        }
        if (!CosmeticsState.isCape(selection)) return;

        ci.cancel();
        if (state.isInvisible || !state.showCape) return;
        Identifier texture = CosmeticsRenderer.capeTexture(selection);
        if (texture == null) return;

        poseStack.pushPose();
        collector.submitModel(this.model, state, poseStack, RenderTypes.entitySolid(texture),
                lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
        poseStack.popPose();
    }
}
