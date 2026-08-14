package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.PhazeRuntime;

/** Exact 1.21.4 Smooth Input Field curve, adapted to the 26.2 render calls. */
@Mixin(ChatScreen.class)
abstract class ChatInputAnimationMixin {
    @Unique private static final float PHAZE_FADE_MS = 170.0F;
    @Unique private static final float PHAZE_OFFSET = 14.0F;
    @Unique private long phaze$openedAt;
    @Unique private float phaze$offset;

    @Unique
    private float phaze$offset() {
        if (!PhazeRuntime.enabled("animations")
                || !PhazeRuntime.bool("animations", "Smooth Input Field")) return 0.0F;
        if (phaze$openedAt == 0L) phaze$openedAt = System.nanoTime();
        Minecraft minecraft = Minecraft.getInstance();
        float screenFactor = minecraft.getWindow().getScreenHeight() / 1080.0F;
        float elapsed = Math.min(PHAZE_FADE_MS, (System.nanoTime() - phaze$openedAt) / 1_000_000.0F);
        float alpha = 1.0F - elapsed / PHAZE_FADE_MS;
        float curved = 1.0F - (1.0F - alpha) * (1.0F - alpha);
        return curved * PHAZE_OFFSET * screenFactor;
    }

    @Inject(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", shift = At.Shift.BEFORE))
    private void phaze$beforeBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        phaze$offset = phaze$offset();
        if (phaze$offset != 0.0F) {
            graphics.pose().pushMatrix();
            graphics.pose().translate(0.0F, phaze$offset);
        }
    }

    @Inject(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", shift = At.Shift.AFTER))
    private void phaze$afterBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (phaze$offset != 0.0F) graphics.pose().popMatrix();
    }

    @Inject(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
            shift = At.Shift.BEFORE))
    private void phaze$beforeInput(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (phaze$offset != 0.0F) {
            graphics.pose().pushMatrix();
            graphics.pose().translate(0.0F, phaze$offset);
        }
    }

    @Inject(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
            shift = At.Shift.AFTER))
    private void phaze$afterInput(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (phaze$offset != 0.0F) graphics.pose().popMatrix();
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void phaze$reset(CallbackInfo ci) {
        phaze$openedAt = 0L;
        phaze$offset = 0.0F;
    }
}
