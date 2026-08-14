package vorga.phazeclient.gui26.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.worldcolor.WorldColor;
import vorga.phazeclient.gui26.worldcolor.WorldColorScope;

/** Brackets every entity submit so the model hook knows player from mob. */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityWorldColorMixin {
    @Inject(method = "submit", at = @At("HEAD"))
    private <S extends EntityRenderState> void phaze$pushWorldColorTarget(
            S renderState, CameraRenderState camera, double x, double y, double z,
            PoseStack poseStack, SubmitNodeCollector collector, CallbackInfo ci) {
        WorldColorScope.push(renderState instanceof AvatarRenderState
                ? WorldColor.Target.PLAYERS
                : WorldColor.Target.ENTITIES);
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private <S extends EntityRenderState> void phaze$popWorldColorTarget(
            S renderState, CameraRenderState camera, double x, double y, double z,
            PoseStack poseStack, SubmitNodeCollector collector, CallbackInfo ci) {
        WorldColorScope.pop();
    }
}
