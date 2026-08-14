package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.PhazeRuntime;

/** Adds the short legacy fade-in without replacing vanilla's age fade-out. */
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$AlphaCalculator")
interface ChatFadeMixin {
    @Inject(method = "lambda$timeBased$0", at = @At("RETURN"), cancellable = true)
    private static void phaze$fadeIn(int currentTick, GuiMessage.Line line,
                                     CallbackInfoReturnable<Float> cir) {
        if (!PhazeRuntime.enabled("animations") || !PhazeRuntime.bool("animations", "Chat Fade")) return;
        int age = currentTick - line.addedTime();
        if (age >= 0 && age < 4) cir.setReturnValue(cir.getReturnValue() * ((age + 1) / 4.0F));
    }
}
