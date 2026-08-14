/*
 * Includes ported logic from the "hitrange" mod by uku3lig (uku),
 * https://github.com/uku3lig/hitrange, MIT License. See per-method
 * comments below for attribution.
 */
package vorga.phazeclient.mixins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.implement.features.modules.hud.NametagHud;
import vorga.phazeclient.implement.features.modules.other.HitColor;
import vorga.phazeclient.implement.features.modules.other.HitRange;
import vorga.phazeclient.implement.hitcolor.OverlayRendered;
import vorga.phazeclient.implement.hitcolor.OverlayReloadListener;
import vorga.phazeclient.implement.hitrange.HitRangeCircleRenderer;

/**
 * Consolidated mixin for {@link LivingEntityRenderer}, merging:
 * <ul>
 *   <li>HitColor overlay-renderer hook (existing class generics
 *       preserved).</li>
 *   <li>NametagHud self-label visibility override.</li>
 *   <li>HitRange per-player circle (ported from
 *       <a href="https://github.com/uku3lig/hitrange">uku's hitrange</a>,
 *       MIT). See per-method comment.</li>
 * </ul>
 *
 * <p>1.21.11: entity rendering is now a two-phase, deferred pipeline.
 * {@code LivingEntityRenderer.render} and {@code FeatureRenderer.render} no
 * longer receive a {@link MultiBufferSource}; they receive an
 * {@link SubmitNodeCollector} that collects draw commands, and
 * {@code LivingEntityRenderer.render} also gained a trailing
 * {@link CameraRenderState}. Both injection descriptors below were re-read
 * from the 1.21.11 bytecode; the surrounding Phaze logic is unchanged.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, S extends LivingEntityRenderState, M extends net.minecraft.client.model.Model> {

    @Shadow
    protected abstract float getWhiteOverlayProgress(S state);

    // ---------------------------------------------------------------
    // HitColor: capture the overlay int into FeatureRenderer instances
    // that implement OverlayRendered.
    // ---------------------------------------------------------------

    @WrapOperation(
            method = {"submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V"},
            at = {@At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/EntityRenderState;FF)V"
            )},
            require = 1
    )
    private void phaze$renderFeatureWithHitColorOverlay(
            RenderLayer<?, ?> featureRenderer,
            PoseStack matrices,
            SubmitNodeCollector queue,
            int light,
            EntityRenderState entityRenderState,
            float limbAngle,
            float limbDistance,
            Operation<Void> original
    ) {
        if (HitColor.getInstance().isEnabled() && featureRenderer instanceof OverlayRendered rendered) {
            @SuppressWarnings("unchecked")
            S livingEntityRenderState = (S) entityRenderState;
            int overlay = LivingEntityRenderer.getOverlayCoords(livingEntityRenderState, this.getWhiteOverlayProgress(livingEntityRenderState));
            rendered.setOverlay(overlay);
            OverlayReloadListener.event();
        }

        original.call(featureRenderer, matrices, queue, light, entityRenderState, limbAngle, limbDistance);
    }

    // ---------------------------------------------------------------
    // NametagHud: force own-nametag visibility under HUD-hidden /
    // perspective constraints.
    // ---------------------------------------------------------------

    @Inject(
            method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private void phaze$forceOwnNametagVisibility(LivingEntity entity, double squaredDistanceToCamera, CallbackInfoReturnable<Boolean> cir) {
        NametagHud module = NametagHud.getInstance();
        if (!module.isEnabled()) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.options == null) {
            return;
        }

        boolean isSelf = entity == client.player || entity == client.getCameraEntity();
        if (!isSelf) {
            return;
        }

        if (module.hideInF1.isValue() && client.options.hideGui) {
            cir.setReturnValue(false);
            return;
        }

        if (!module.thirdPersonNametag.isValue() && !client.options.getCameraType().isFirstPerson()) {
            cir.setReturnValue(false);
            return;
        }

        cir.setReturnValue(true);
    }

    // ---------------------------------------------------------------
    // HitRange (per-player circle) — ported from uku's hitrange (MIT).
    // ---------------------------------------------------------------

    @Inject(
            method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At("TAIL")
    )
    private void phaze$drawHitRange(
            S state,
            PoseStack matrices,
            SubmitNodeCollector queue,
            CameraRenderState cameraState,
            CallbackInfo ci
    ) {
        HitRange config = HitRange.getInstance();
        if (!config.isEnabled()) {
            return;
        }

        if (!(state instanceof AvatarRenderState playerState)) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null) {
            return;
        }

        // Local player goes through WorldRendererMixin's renderEntities
        // TAIL path which knows the camera-relative offset; skip here
        // so Show Self doesn't draw two stacked rings.
        if (player.getId() == playerState.id) {
            return;
        }

        // 1.21.11: Entity.getPos() -> getEntityPos().
        Vec3 pos = new Vec3(state.x, state.y, state.z);
        if (!pos.closerThan(player.position(), config.maxDistance.getInt())) {
            return;
        }

        if (config.nearestOnly.isValue()) {
            if (config.getNearest() == null || config.getNearest().getId() != playerState.id) {
                return;
            }
        }

        if (playerState.deathTime > 0.0f || playerState.isInvisibleToPlayer || playerState.bedOrientation != null) {
            return;
        }

        // 1.21.11: the renderer no longer hands us a VertexConsumerProvider -
        // the OrderedRenderCommandQueue only accepts pre-baked model/label/
        // custom commands, and HitRangeCircleRenderer emits raw POSITION_COLOR
        // geometry across three different RenderLayers, which does not map onto
        // a single submitCustom() callback. Take the same immediate provider
        // WorldRenderer itself uses for entity geometry: this mixin runs inside
        // WorldRenderer.pushEntityRenders, and WorldRenderer flushes that
        // provider (Immediate.draw()) later in the same world pass, after the
        // entity command queue is dispatched - so the ring still lands in the
        // world pass, depth-tested against terrain, as before.
        MultiBufferSource vertexConsumers = client.renderBuffers().bufferSource();
        HitRangeCircleRenderer.drawCircle(matrices, vertexConsumers, playerState);
    }
}
