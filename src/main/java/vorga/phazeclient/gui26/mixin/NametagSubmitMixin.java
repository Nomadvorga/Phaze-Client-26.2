package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.renderer.SubmitNodeCollection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.TextModuleRuntime;
import vorga.phazeclient.gui26.hud.HudOverlay;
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
        int color = HudOverlay.nametagBackgroundColor();
        args.set(0, (color >>> 24) / 255.0F);
        args.set(1, color & 0xFFFFFF);
    }
}
