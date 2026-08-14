package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.PhazeRuntime;

@Mixin(LightmapRenderStateExtractor.class)
abstract class LightmapModulesMixin {
    @Inject(method = "extract", at = @At("TAIL"))
    private void phaze$fullBright(LightmapRenderState state, float partialTicks, CallbackInfo ci) {
        if (PhazeRuntime.enabled("full_bright")) {
            state.brightness = Math.max(state.brightness,
                    (float)PhazeRuntime.number("full_bright", "Brightness") * 10.0F);
            state.darknessEffectScale = 0.0F;
        }
    }
}
