package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.cosmetics.ThreeDSkinsRenderer;

@Mixin(PlayerModel.class)
abstract class PlayerSkinLayersMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void phaze$hideReplacedSkinLayers(AvatarRenderState state, CallbackInfo ci) {
        ThreeDSkinsRenderer.hideFlatLayers((PlayerModel) (Object) this, state);
    }
}
