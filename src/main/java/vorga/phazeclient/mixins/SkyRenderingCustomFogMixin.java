package vorga.phazeclient.mixins;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.implement.features.modules.other.CustomFog;

/**
 * Stops the sunrise/sunset glow from punching through Custom Fog.
 *
 * <p>The fog hooks in {@link FogRendererCustomFogMixin} cover the fog UBO and
 * the fog colour, which between them tint the sky background and everything
 * blended against it. The dawn/dusk glow is not part of that: vanilla draws it
 * as its own geometry in {@code SkyRendering.renderGlowingSky}, with its own
 * colour, on top of the sky. So with fog on, the horizon went fog-coloured
 * everywhere except a bright wedge around the sun.
 *
 * <p>Suppressing that draw is what makes the fog uniform. It is gated on
 * "Affect Sky" because that is the setting which decides whether Custom Fog
 * owns the sky at all - with it off the sky, and therefore the glow, stays
 * vanilla.
 */
@Mixin(SkyRenderer.class)
public class SkyRenderingCustomFogMixin {

    @Inject(method = "renderSunriseAndSunset", at = @At("HEAD"), cancellable = true, require = 0)
    private void phaze$suppressSunriseGlow(PoseStack matrices, float tickProgress, int color, CallbackInfo ci) {
        CustomFog module = CustomFog.getInstance();
        if (module == null || !module.isEnabled() || !module.isAffectSky()) {
            return;
        }
        // Same carve-outs as the fog hooks: submersion and the blindness /
        // darkness effects are gameplay visibility cues and stay vanilla.
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.gameRenderer == null) {
            return;
        }
        Camera camera = client.gameRenderer.getMainCamera();
        if (camera == null || camera.getFluidInCamera() != FogType.NONE) {
            return;
        }
        Entity entity = camera.entity();
        if (entity instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS)
                    || living.hasEffect(MobEffects.DARKNESS))) {
            return;
        }
        ci.cancel();
    }
}
