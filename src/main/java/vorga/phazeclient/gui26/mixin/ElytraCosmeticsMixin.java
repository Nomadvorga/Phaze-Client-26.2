package vorga.phazeclient.gui26.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.WingsLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.cosmetics.CosmeticsState;
import vorga.phazeclient.gui26.cosmetics.CosmeticsSyncService;
import vorga.phazeclient.gui26.cosmetics.PreviewMarker;

/**
 * Keeps the vanilla elytra mesh from clipping through an equipped back
 * cosmetic. Only the visual layer is skipped; the item and its gameplay are
 * untouched.
 */
@Mixin(WingsLayer.class)
abstract class ElytraCosmeticsMixin {
    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private void phaze$hideElytraBehindCosmetic(PoseStack poseStack, SubmitNodeCollector collector,
                                                int lightCoords, HumanoidRenderState state,
                                                float yRot, float xRot, CallbackInfo ci) {
        CosmeticsState cosmetics = CosmeticsState.getInstance();
        Minecraft client = Minecraft.getInstance();
        if (!(state instanceof AvatarRenderState avatarState)
                || client.player == null || client.level == null
                || !cosmetics.isHideElytra()) return;
        if (avatarState.id == client.player.getId()) {
            String preview = state instanceof PreviewMarker marker ? marker.phaze$previewSelection() : null;
            if (cosmetics.isEquipped() || preview != null) {
                ci.cancel();
            }
            return;
        }
        Entity entity = client.level.getEntity(avatarState.id);
        if (entity instanceof Player player
                && CosmeticsSyncService.getInstance().selectionFor(player.getUUID()) != null) {
            ci.cancel();
        }
    }
}
