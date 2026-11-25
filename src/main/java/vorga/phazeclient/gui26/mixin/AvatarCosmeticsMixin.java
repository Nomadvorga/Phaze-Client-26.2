package vorga.phazeclient.gui26.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.player.PlayerModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.cosmetics.CosmeticsRenderer;
import vorga.phazeclient.gui26.cosmetics.PreviewMarker;
import vorga.phazeclient.gui26.cosmetics.RecordingBufferSource;
import vorga.phazeclient.gui26.cosmetics.ThreeDSkinsRenderer;
import vorga.phazeclient.gui26.cosmetics.bridge.PhazePulseRenderer;

/**
 * Attaches wings, hats and bodywear to the player.
 *
 * <p>On 1.21.4 these were feature renderers holding a live buffer source. 26.2
 * submits a player once and resolves geometry later, so the cosmetics are
 * recorded against the player's pose and flushed into the same collector the
 * renderer was given.
 *
 * <p>Targets {@code LivingEntityRenderer} rather than {@code AvatarRenderer}:
 * the avatar renderer inherits {@code submit} without overriding it, so there
 * is no method there for an injector to bind to. The render state check keeps
 * the hook limited to players and mannequins.
 */
@Mixin(LivingEntityRenderer.class)
abstract class AvatarCosmeticsMixin {
    @Shadow protected EntityModel<?> model;

    @Inject(
            method = "submit",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V",
                    shift = At.Shift.BEFORE
            )
    )
    private void phaze$submitCosmetics(LivingEntityRenderState renderState, PoseStack poseStack,
                                       SubmitNodeCollector collector, CameraRenderState camera,
                                       CallbackInfo ci) {
        if (!(renderState instanceof AvatarRenderState state)) return;
        if (model instanceof PlayerModel playerModel && PhazeRuntime.enabled("three_d_skins")) {
            RecordingBufferSource skinBuffers = new RecordingBufferSource();
            ThreeDSkinsRenderer.submit(playerModel, state, poseStack, skinBuffers);
            if (!skinBuffers.isEmpty()) skinBuffers.flush(collector);
        }
        if (!PhazeRuntime.globalBoolean("cosmetics", true)) return;
        PreviewMarker marker = renderState instanceof PreviewMarker value ? value : null;
        String preview = marker == null ? null : marker.phaze$previewSelection();
        if (preview == null) {
            phaze$submit(state, poseStack, collector);
            return;
        }
        float yaw = marker.phaze$previewYaw();
        CosmeticsRenderer.renderPreview(preview, marker.phaze$previewAlpha(), yaw,
                () -> phaze$submit(state, poseStack, collector));
    }

    private void phaze$submit(AvatarRenderState state, PoseStack poseStack,
                              SubmitNodeCollector collector) {
        RecordingBufferSource buffers = new RecordingBufferSource();
        // Use the light sampled for the rendered player. Keeping cosmetics at
        // FULL_BRIGHT made wings, pets and hats ignore night-time and shadow.
        // GUI preview states deliberately provide FULL_BRIGHT themselves, so
        // their neutral studio lighting remains unchanged.
        int light = state.lightCoords;
        // The stable lighting pose keeps a cosmetic lit by the body's
        // orientation rather than its own animated one, which is what stopped
        // wings from flickering as they flapped on 1.21.4.
        PoseStack.Pose stableLighting = poseStack.last();
        if (model instanceof PlayerModel playerModel) {
            poseStack.pushPose();
            playerModel.body.translateAndRotate(poseStack);
            CosmeticsRenderer.renderLocalPlayer(poseStack, buffers, state, light, stableLighting);
            PhazePulseRenderer.renderBody(poseStack, buffers, state, light);
            poseStack.popPose();

            poseStack.pushPose();
            playerModel.head.translateAndRotate(poseStack);
            CosmeticsRenderer.renderHeadCosmetic(poseStack, buffers, state, light, stableLighting);
            PhazePulseRenderer.renderHead(poseStack, buffers, state, light);
            poseStack.popPose();
        } else {
            CosmeticsRenderer.renderLocalPlayer(poseStack, buffers, state, light, stableLighting);
        }
        if (!buffers.isEmpty()) buffers.flush(collector);
    }
}
