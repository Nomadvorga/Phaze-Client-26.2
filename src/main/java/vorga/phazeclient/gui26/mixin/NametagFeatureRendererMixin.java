package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.renderer.feature.NameTagFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import vorga.phazeclient.gui26.PhazeRuntime;

/** Restores the source Nametag Text Shadow toggle in 26.2's extracted feature renderer. */
@Mixin(NameTagFeatureRenderer.class)
abstract class NametagFeatureRendererMixin {
    @ModifyArg(method = "prepareText", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Font;prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;"),
            index = 4)
    private static boolean phaze$nametagShadow(boolean vanilla) {
        return PhazeRuntime.enabled("nametag_hud")
                ? PhazeRuntime.bool("nametag_hud", "Nametag Text Shadow")
                : vanilla;
    }
}
