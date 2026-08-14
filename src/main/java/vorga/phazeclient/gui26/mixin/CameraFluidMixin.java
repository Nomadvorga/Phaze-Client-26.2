package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.Camera;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.PhazeRuntime;

/** 26.2 home of the camera-fluid query used by No Fluid. */
@Mixin(Camera.class)
abstract class CameraFluidMixin {
    @Inject(method = "getFluidInCamera", at = @At("RETURN"), cancellable = true)
    private void phaze$noFluid(CallbackInfoReturnable<FogType> cir) {
        if (!PhazeRuntime.enabled("no_fluid")) return;
        String mode = PhazeRuntime.text("no_fluid", "Mode");
        FogType type = cir.getReturnValue();
        if (type == FogType.WATER && (mode.equalsIgnoreCase("Water") || mode.equalsIgnoreCase("Both"))) {
            cir.setReturnValue(FogType.NONE);
        } else if (type == FogType.LAVA && (mode.equalsIgnoreCase("Lava") || mode.equalsIgnoreCase("Both"))) {
            cir.setReturnValue(FogType.NONE);
        }
    }
}
