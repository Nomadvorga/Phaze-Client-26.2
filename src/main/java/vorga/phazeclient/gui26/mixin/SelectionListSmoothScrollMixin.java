package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.PhazeRuntime;

/**
 * The 1.21.4 list-scrolling curve, adapted to the 26.2 scroll-area hierarchy.
 * Only vanilla selection lists are affected; edit boxes and other scroll areas
 * keep their native input behaviour.
 */
@Mixin(AbstractScrollArea.class)
abstract class SelectionListSmoothScrollMixin {
    @Shadow private double scrollAmount;

    @Unique private double phaze$targetScroll;
    @Unique private double phaze$displayScroll;
    @Unique private long phaze$lastFrameNanos;
    @Unique private boolean phaze$initialized;
    @Unique private boolean phaze$insideMouseDrag;

    @Unique
    private boolean phaze$isSelectionList() {
        return (Object) this instanceof AbstractSelectionList<?>;
    }

    @Unique
    private boolean phaze$shouldSmooth() {
        return phaze$isSelectionList()
                && PhazeRuntime.enabled("animations")
                && PhazeRuntime.bool("animations", "List Smooth Scroll");
    }

    @Unique
    private void phaze$syncToField() {
        phaze$displayScroll = scrollAmount;
        phaze$targetScroll = scrollAmount;
        phaze$initialized = true;
    }

    @Inject(method = "setScrollAmount", at = @At("TAIL"))
    private void phaze$captureTargetAndRestore(double amount, CallbackInfo ci) {
        if (!phaze$shouldSmooth()) {
            phaze$syncToField();
            return;
        }
        if (phaze$insideMouseDrag) {
            phaze$syncToField();
            return;
        }

        phaze$targetScroll = scrollAmount;
        if (!phaze$initialized) {
            phaze$displayScroll = scrollAmount;
            phaze$initialized = true;
            return;
        }

        // Undo vanilla's instant jump. AbstractSelectionList repositions its
        // rows immediately after this call and therefore observes this eased
        // value in the same extraction pass.
        scrollAmount = phaze$displayScroll;
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), require = 0)
    private void phaze$dragHead(MouseButtonEvent event, double deltaX, double deltaY,
                                CallbackInfoReturnable<Boolean> cir) {
        phaze$insideMouseDrag = true;
    }

    @Inject(method = "mouseDragged", at = @At("RETURN"), require = 0)
    private void phaze$dragTail(MouseButtonEvent event, double deltaX, double deltaY,
                                CallbackInfoReturnable<Boolean> cir) {
        phaze$insideMouseDrag = false;
    }

    @Inject(method = "extractScrollbar", at = @At("HEAD"))
    private void phaze$advanceScroll(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                                     CallbackInfo ci) {
        if (!phaze$shouldSmooth()) return;
        if (!phaze$initialized) {
            phaze$syncToField();
            return;
        }

        long now = System.nanoTime();
        float dt = phaze$lastFrameNanos == 0L
                ? 1.0F / 60.0F
                : Math.min(0.25F, (now - phaze$lastFrameNanos) / 1_000_000_000.0F);
        phaze$lastFrameNanos = now;

        float speed = (float) Math.max(1.0, PhazeRuntime.number("animations", "List Scroll Speed"));
        float smoothness = (float) Math.pow(0.0015F, speed / 5.0F);
        double decay = Math.pow(smoothness, dt);
        phaze$displayScroll = (phaze$displayScroll - phaze$targetScroll) * decay + phaze$targetScroll;
        if (Math.abs(phaze$displayScroll - phaze$targetScroll) < 0.5) {
            phaze$displayScroll = phaze$targetScroll;
        }
        scrollAmount = phaze$displayScroll;
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), require = 0)
    private void phaze$chainWheelTicks(double mouseX, double mouseY, double horizontal, double vertical,
                                       CallbackInfoReturnable<Boolean> cir) {
        if (phaze$shouldSmooth() && phaze$initialized) scrollAmount = phaze$targetScroll;
    }

    @ModifyArg(
            method = "mouseScrolled",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/components/AbstractScrollArea;setScrollAmount(D)V"),
            index = 0,
            require = 0
    )
    private double phaze$applyLinesPerWheelTick(double newScrollAmount) {
        if (!phaze$isSelectionList() || !PhazeRuntime.enabled("animations")) return newScrollAmount;
        int lines = Math.max(1, (int) Math.round(
                PhazeRuntime.number("animations", "List Lines Per Scroll")));
        if (lines == 1) return newScrollAmount;
        double anchor = phaze$initialized ? phaze$targetScroll : scrollAmount;
        return anchor + (newScrollAmount - anchor) * lines;
    }
}
