package vorga.phazeclient.gui26.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.render.PhazeItemPhysicsState;

/** 1.21.4 flat-on-ground item physics, stored directly in 26.2 render states. */
@Mixin(ItemEntityRenderer.class)
abstract class ItemPhysicsMixin {
    @Shadow @Final private RandomSource random;

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void phaze$updatePhysics(ItemEntity entity, ItemEntityRenderState state,
                                     float partialTick, CallbackInfo ci) {
        if (!PhazeRuntime.enabled("item_physics")) return;
        PhazeItemPhysicsState physics = (PhazeItemPhysicsState)(Object)state;
        long now = System.nanoTime();
        float dt = physics.phaze$lastPhysicsFrame() == 0L ? 1.0F / 60.0F
                : Mth.clamp((now - physics.phaze$lastPhysicsFrame()) / 1_000_000_000.0F,
                0.0F, .1F);
        physics.phaze$lastPhysicsFrame(now);
        boolean block = state.item.getModelBoundingBox().getZsize() > .0625;
        float xRot = physics.phaze$xRotation();
        if (entity.onGround()) {
            float step = block ? 90.0F : 180.0F;
            xRot = Math.round(xRot / step) * step;
        } else {
            float speed = (float)Mth.clamp(PhazeRuntime.number("item_physics", "Rotation Speed"), .1, 5.0);
            // Original default advances by roughly 30 degrees per second;
            // real delta time keeps that speed identical at every FPS.
            xRot += dt * 30.0F * speed;
        }
        physics.phaze$xRotation(xRot);
        physics.phaze$yRotation(entity.getYRot());
    }

    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private void phaze$submitFlat(ItemEntityRenderState state, PoseStack poseStack,
                                  SubmitNodeCollector collector, CameraRenderState camera,
                                  CallbackInfo ci) {
        if (!PhazeRuntime.enabled("item_physics") || state.item.isEmpty()) return;
        PhazeItemPhysicsState physics = (PhazeItemPhysicsState)(Object)state;
        AABB bounds = state.item.getModelBoundingBox();
        boolean block = bounds.getZsize() > .0625;
        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(physics.phaze$yRotation()));
        if (block) {
            poseStack.translate(0.0F, -.2F, -.08F);
            poseStack.mulPose(Axis.YP.rotationDegrees(physics.phaze$xRotation()));
        } else {
            poseStack.translate(0.0F, 0.0F, -.04F);
            poseStack.mulPose(Axis.YP.rotationDegrees(physics.phaze$xRotation()));
        }
        ItemEntityRenderer.submitMultipleFromCount(
                poseStack, collector, state.lightCoords, state, random, bounds);
        poseStack.popPose();
        ci.cancel();
    }
}
