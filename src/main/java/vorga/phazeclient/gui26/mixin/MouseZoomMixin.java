package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.ClientModuleHooks;
import vorga.phazeclient.gui26.FreeLookRuntime;

@Mixin(MouseHandler.class)
abstract class MouseZoomMixin {
    @Redirect(method = "turnPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void phaze$freeLook(LocalPlayer player, double yaw, double pitch) {
        yaw = ClientModuleHooks.zoomLookX(yaw);
        pitch = ClientModuleHooks.zoomLookY(pitch);
        if (!FreeLookRuntime.consumeLook(yaw, pitch)) player.turn(yaw, pitch);
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void phaze$zoomScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (ClientModuleHooks.zoomActive()
                && net.minecraft.client.Minecraft.getInstance().gui.screen() == null) {
            ClientModuleHooks.scrollZoom(vertical);
            ci.cancel();
        }
    }
}
