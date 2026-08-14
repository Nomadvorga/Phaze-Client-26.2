package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.renderer.SubmitNodeCollection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.TextModuleRuntime;
import net.minecraft.network.chat.Component;

@Mixin(SubmitNodeCollection.class)
abstract class NametagSubmitMixin {
    @ModifyVariable(method = "submitNameTag", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Component phaze$nametagTextModules(Component text) {
        return TextModuleRuntime.decorateNametag(text);
    }

    @ModifyArgs(method = "submitNameTag", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/ARGB;color(FI)I"))
    private void phaze$nametagBackground(Args args) {
        if (!PhazeRuntime.enabled("nametag_hud")) return;
        if (!PhazeRuntime.bool("nametag_hud", "Background")) {
            args.set(0, 0.0F);
            return;
        }
        String preset = PhazeRuntime.text("nametag_hud", "Background Preset");
        float opacity = preset.equalsIgnoreCase("Vanilla") ? .30F
                : Math.min(.30F, Math.max(0.0F, (float)PhazeRuntime.number("nametag_hud", "Background Opacity") / 100.0F * .30F));
        int color = 0x000000;
        if (preset.equalsIgnoreCase("Custom Color")) {
            color = PhazeRuntime.color("nametag_hud", "Custom Background Color", 0xFF203447) & 0x00FFFFFF;
        } else if (preset.equalsIgnoreCase("Gradient")) {
            int a = PhazeRuntime.color("nametag_hud", "Gradient Start Color", 0xFF1B4965);
            int b = PhazeRuntime.color("nametag_hud", "Gradient End Color", 0xFF5FA8D3);
            double speed = Math.max(.1, PhazeRuntime.number("nametag_hud", "Gradient Speed"));
            float blend = .5F + .5F * (float)Math.sin(System.nanoTime() / 1_000_000_000.0 * speed);
            color = mix(a, b, blend) & 0x00FFFFFF;
        } else if (!preset.equalsIgnoreCase("Vanilla")) {
            color = PhazeRuntime.themeAccent() & 0x00FFFFFF;
            float brightness = Math.max(0.0F, Math.min(2.0F,
                    (float)PhazeRuntime.number("nametag_hud", "Color Brightness") / 100.0F));
            color = scale(color, brightness);
        }
        args.set(0, opacity);
        args.set(1, color);
    }

    private static int mix(int a, int b, float p) {
        int r = Math.round(((a >>> 16) & 255) + (((b >>> 16) & 255) - ((a >>> 16) & 255)) * p);
        int g = Math.round(((a >>> 8) & 255) + (((b >>> 8) & 255) - ((a >>> 8) & 255)) * p);
        int blue = Math.round((a & 255) + ((b & 255) - (a & 255)) * p);
        return r << 16 | g << 8 | blue;
    }

    private static int scale(int color, float scale) {
        int r = Math.min(255, Math.round(((color >>> 16) & 255) * scale));
        int g = Math.min(255, Math.round(((color >>> 8) & 255) * scale));
        int b = Math.min(255, Math.round((color & 255) * scale));
        return r << 16 | g << 8 | b;
    }
}
