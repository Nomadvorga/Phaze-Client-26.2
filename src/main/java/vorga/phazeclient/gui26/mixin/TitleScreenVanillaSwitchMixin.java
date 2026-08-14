package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.mainmenu.PhazeMainMenuScreen;
import vorga.phazeclient.gui26.render.PhazeCanvas;

/** Keeps the original 1.21.4 escape hatch visible while vanilla TitleScreen is selected. */
@Mixin(TitleScreen.class)
public abstract class TitleScreenVanillaSwitchMixin extends Screen {
    private static final float PHAZE_SWITCH_SIZE = 20.0F;
    private static final float PHAZE_SWITCH_RIGHT = 8.0F;
    private static final float PHAZE_SWITCH_TOP = 8.0F;
    @Unique private float phaze$switchHover;
    @Unique private long phaze$lastSwitchFrame = System.nanoTime();

    protected TitleScreenVanillaSwitchMixin(Component title) {
        super(title);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void phaze$renderSwitchBack(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (PhazeMainMenuScreen.isEnabled()) return;
        float x = this.width - PHAZE_SWITCH_RIGHT - PHAZE_SWITCH_SIZE;
        float y = PHAZE_SWITCH_TOP;
        boolean hover = mouseX >= x && mouseX <= x + PHAZE_SWITCH_SIZE
                && mouseY >= y && mouseY <= y + PHAZE_SWITCH_SIZE;
        long now = System.nanoTime();
        float frameDelta = Math.min(0.05F, Math.max(0.000001F,
                (now - phaze$lastSwitchFrame) / 1_000_000_000.0F));
        phaze$lastSwitchFrame = now;
        float factor = 1.0F - (float)Math.exp(-14.0F * frameDelta);
        phaze$switchHover += ((hover ? 1.0F : 0.0F) - phaze$switchHover) * factor;
        PhazeCanvas canvas = new PhazeCanvas(graphics);
        canvas.roundedRect(x, y, PHAZE_SWITCH_SIZE, PHAZE_SWITCH_SIZE, 5, 1,
                phaze$mix(0xD8090F1C, 0xE8101827, phaze$switchHover));
        canvas.roundedOutline(x, y, PHAZE_SWITCH_SIZE, PHAZE_SWITCH_SIZE, 5, .5F,
                phaze$mix(0xFF27324A, 0xFF344157, phaze$switchHover));
        canvas.icon("phaze:textures/menu/vanilla_main_menu.png", x - 1, y - 1, 22, 22, 0xFFFFFFFF);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void phaze$switchBack(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (PhazeMainMenuScreen.isEnabled() || event.button() != 0) return;
        float x = this.width - PHAZE_SWITCH_RIGHT - PHAZE_SWITCH_SIZE;
        float y = PHAZE_SWITCH_TOP;
        if (event.x() >= x && event.x() <= x + PHAZE_SWITCH_SIZE
                && event.y() >= y && event.y() <= y + PHAZE_SWITCH_SIZE) {
            PhazeMainMenuScreen.setEnabled(true);
            this.minecraft.gui.setScreen(new PhazeMainMenuScreen());
            cir.setReturnValue(true);
        }
    }

    @Unique
    private static int phaze$mix(int from, int to, float progress) {
        float t = Math.max(0.0F, Math.min(1.0F, progress));
        int fa = from >>> 24, fr = from >>> 16 & 255, fg = from >>> 8 & 255, fb = from & 255;
        int ta = to >>> 24, tr = to >>> 16 & 255, tg = to >>> 8 & 255, tb = to & 255;
        return Math.round(fa + (ta - fa) * t) << 24
                | Math.round(fr + (tr - fr) * t) << 16
                | Math.round(fg + (tg - fg) * t) << 8
                | Math.round(fb + (tb - fb) * t);
    }
}
