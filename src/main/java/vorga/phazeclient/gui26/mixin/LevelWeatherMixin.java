package vorga.phazeclient.gui26.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.PhazeRuntime;

@Mixin(Level.class)
abstract class LevelWeatherMixin {
    @Inject(method = "getRainLevel", at = @At("HEAD"), cancellable = true)
    private void phaze$rain(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (PhazeRuntime.enabled("no_render")
                && PhazeRuntime.multiContains("no_render", "Particle Types", "Rain")) {
            cir.setReturnValue(0.0F);
            return;
        }
        if (!PhazeRuntime.enabled("weather_changer")) return;
        String weather = PhazeRuntime.text("weather_changer", "Weather Type");
        float amount = weather.equalsIgnoreCase("Clear") ? 0.0F
                : (float)Math.max(0.0, Math.min(1.0, PhazeRuntime.number("weather_changer",
                weather.equalsIgnoreCase("Snow") ? "Snow Density" : "Rain Density") / 100.0));
        cir.setReturnValue(amount);
    }

    @Inject(method = "getThunderLevel", at = @At("HEAD"), cancellable = true)
    private void phaze$thunder(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (PhazeRuntime.enabled("weather_changer")) {
            float strength = PhazeRuntime.text("weather_changer", "Weather Type").equalsIgnoreCase("Thunder")
                    ? (float)Math.max(0.0, Math.min(1.0, PhazeRuntime.number("weather_changer", "Thunder Strength") / 100.0)) : 0.0F;
            cir.setReturnValue(strength);
        }
    }

    @Inject(method = "precipitationAt", at = @At("HEAD"), cancellable = true)
    private void phaze$snow(BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> cir) {
        if (PhazeRuntime.enabled("weather_changer")
                && PhazeRuntime.text("weather_changer", "Weather Type").equalsIgnoreCase("Snow")) {
            cir.setReturnValue(Biome.Precipitation.SNOW);
        }
    }
}
