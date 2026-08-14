package vorga.phazeclient.gui26.mixin.sodium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vorga.phazeclient.gui26.PhazeRuntime;

/** Makes Sodium's per-section GPU clock use the World Animator duration. */
@Mixin(value = UniformBufferManager.class, remap = false)
public abstract class SodiumUniformBufferAnimatorMixin {
    @ModifyExpressionValue(method = "update", at = @At(value = "INVOKE",
            target = "Ljava/lang/Double;doubleValue()D"), require = 1)
    private double phaze$animationDuration(double originalSeconds) {
        if (!PhazeRuntime.enabled("chunk_animator")) return originalSeconds;
        return Math.max(1.0, PhazeRuntime.number("chunk_animator", "Duration")) / 1000.0;
    }
}
