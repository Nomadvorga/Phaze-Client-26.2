package vorga.phazeclient.gui26.mixin;

import net.minecraft.util.Mth;
import net.minecraft.client.Minecraft;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.PhazeRuntime;

@Mixin(EnvironmentAttributeProbe.class)
abstract class EnvironmentModulesMixin {
    @Inject(method = "getValue", at = @At("RETURN"), cancellable = true)
    private <Value> void phaze$environment(EnvironmentAttribute<Value> attribute, float partialTicks,
                                            CallbackInfoReturnable<Value> cir) {
        Object result = cir.getReturnValue();
        if (PhazeRuntime.enabled("time_changer")
                && (attribute == EnvironmentAttributes.SUN_ANGLE || attribute == EnvironmentAttributes.MOON_ANGLE
                || attribute == EnvironmentAttributes.STAR_ANGLE)) {
            float time = (float)PhazeRuntime.number("time_changer", "Time");
            float angle = celestialAngle(time) * 360.0F;
            cir.setReturnValue((Value)Float.valueOf(angle));
            return;
        }
        if (PhazeRuntime.enabled("custom_fog")) {
            float distance = (float)Math.max(2.0, PhazeRuntime.number("custom_fog", "Distance"));
            float density = (float)Mth.clamp(PhazeRuntime.number("custom_fog", "Density"), 0.0, 1.0);
            if (attribute == EnvironmentAttributes.FOG_START_DISTANCE) result = distance * (1.0F - density);
            else if (attribute == EnvironmentAttributes.FOG_END_DISTANCE) result = distance;
            else if (attribute == EnvironmentAttributes.SKY_FOG_END_DISTANCE
                    && PhazeRuntime.bool("custom_fog", "Affect Sky Fog")) result = distance;
            else if (attribute == EnvironmentAttributes.FOG_COLOR
                    && PhazeRuntime.text("custom_fog", "Color Mode").equalsIgnoreCase("Custom")) {
                result = PhazeRuntime.color("custom_fog", "Fog Color", 0xFF6E8297) & 0x00FFFFFF;
            } else if (attribute == EnvironmentAttributes.FOG_COLOR
                    && PhazeRuntime.text("custom_fog", "Color Mode").equalsIgnoreCase("Theme")) {
                result = PhazeRuntime.themeAccent() & 0x00FFFFFF;
            }
        }
        if (attribute == EnvironmentAttributes.SKY_COLOR && PhazeRuntime.enabled("sky_customizer") && result instanceof Integer vanilla) {
            int base = PhazeRuntime.color("sky_customizer", "Base Color", 0xFFF0CA19) & 0x00FFFFFF;
            float intensity = (float)Mth.clamp(PhazeRuntime.number("sky_customizer", "Intensity"), 0.0, 1.0);
            String mode = PhazeRuntime.text("sky_customizer", "Mode");
            if (mode.equalsIgnoreCase("Replace")) result = base;
            else if (mode.equalsIgnoreCase("Gradient")) {
                int night = PhazeRuntime.color("sky_customizer", "Night Color", 0xFF1A1D33) & 0x00FFFFFF;
                Minecraft minecraft = Minecraft.getInstance();
                long ticks = PhazeRuntime.enabled("time_changer")
                        ? Math.round(PhazeRuntime.number("time_changer", "Time"))
                        : minecraft.level == null ? 6000L : minecraft.level.getOverworldClockTime();
                float phase = Math.floorMod(ticks, 24000L) / 24000.0F;
                float daylight = Mth.clamp(.5F + .5F * (float)Math.cos((phase - .25F) * Math.PI * 2.0), 0.0F, 1.0F);
                result = mixRgb(vanilla, mixRgb(night, base, daylight), intensity);
            } else result = mixRgb(vanilla, base, intensity);
        }
        if (attribute == EnvironmentAttributes.SUNRISE_SUNSET_COLOR
                && PhazeRuntime.enabled("sky_customizer") && result instanceof Integer color) {
            float boost = (float)Math.max(1.0, PhazeRuntime.number("sky_customizer", "Sunrise/Sunset Boost"));
            int alpha = Math.min(255, Math.round(((color >>> 24) & 255) * boost));
            int rgb = scaleRgb(color & 0x00FFFFFF, boost);
            result = alpha << 24 | rgb;
        }
        cir.setReturnValue((Value)result);
    }

    private static float celestialAngle(float ticks) {
        float phase = Mth.frac(ticks / 24000.0F - .25F);
        float original = phase;
        phase = 1.0F - (float)((Math.cos(phase * Math.PI) + 1.0) / 2.0);
        return original + (phase - original) / 3.0F;
    }

    private static int mixRgb(int a, int b, float p) {
        int r = Math.round(((a >>> 16) & 255) + (((b >>> 16) & 255) - ((a >>> 16) & 255)) * p);
        int g = Math.round(((a >>> 8) & 255) + (((b >>> 8) & 255) - ((a >>> 8) & 255)) * p);
        int blue = Math.round((a & 255) + ((b & 255) - (a & 255)) * p);
        return r << 16 | g << 8 | blue;
    }

    private static int scaleRgb(int color, float scale) {
        int r = Math.min(255, Math.round(((color >>> 16) & 255) * scale));
        int g = Math.min(255, Math.round(((color >>> 8) & 255) * scale));
        int b = Math.min(255, Math.round((color & 255) * scale));
        return r << 16 | g << 8 | b;
    }
}
