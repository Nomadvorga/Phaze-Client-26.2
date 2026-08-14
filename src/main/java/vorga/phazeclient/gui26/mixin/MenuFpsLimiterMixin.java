package vorga.phazeclient.gui26.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.mainmenu.PhazeMainMenuScreen;

/** Ports the separate out-of-world GUI FPS limiter from 1.21.4. */
@Mixin(FramerateLimitTracker.class)
public abstract class MenuFpsLimiterMixin {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
    private void phaze$menuFps(CallbackInfoReturnable<Integer> cir) {
        if (minecraft.level == null && minecraft.gui.screen() != null && !minecraft.getWindow().isMinimized()) {
            // Vanilla-menu mode is deliberately deterministic at 60 FPS. The
            // configurable limiter remains available in Phaze's own menu.
            int fps = PhazeMainMenuScreen.isEnabled()
                    ? (int)Math.round(PhazeRuntime.globalNumber("menuFps", 60)) : 60;
            cir.setReturnValue(Math.max(10, Math.min(260, fps)));
        }
    }
}
