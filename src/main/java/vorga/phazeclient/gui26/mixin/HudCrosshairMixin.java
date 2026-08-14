package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.CameraType;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import vorga.phazeclient.gui26.PhazeRuntime;

/** Keeps the complete vanilla crosshair pipeline active in third person. */
@Mixin(Hud.class)
abstract class HudCrosshairMixin {
    @Shadow public abstract boolean isHidden();

    @Redirect(method = "extractCrosshair", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/CameraType;isFirstPerson()Z"))
    private boolean phaze$crosshairInThirdPerson(CameraType cameraType) {
        if (!isHidden() && PhazeRuntime.enabled("crosshair")
                && PhazeRuntime.bool("crosshair", "Show In Third Person")) return true;
        return cameraType.isFirstPerson();
    }
}
