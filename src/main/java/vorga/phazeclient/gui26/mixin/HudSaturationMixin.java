package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.PhazeRuntime;

/** Keeps vanilla air bubbles clear of the optional second hunger row. */
@Mixin(Hud.class)
abstract class HudSaturationMixin {
    @Inject(method = "getAirBubbleYLine", at = @At("RETURN"), cancellable = true)
    private void phaze$makeRoomForSecondHungerRow(int top, int row,
                                                  CallbackInfoReturnable<Integer> cir) {
        if (PhazeRuntime.enabled("saturation")
                && PhazeRuntime.text("saturation", "Style").equalsIgnoreCase("Second Hunger Bar")) {
            cir.setReturnValue(cir.getReturnValue() - 10);
        }
    }
}
