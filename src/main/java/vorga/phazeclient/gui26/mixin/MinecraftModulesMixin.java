package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.PhazeRuntime;

@Mixin(Minecraft.class)
abstract class MinecraftModulesMixin {
    @Shadow private int rightClickDelay;
    private long phaze$lastExperienceThrow;

    @Inject(method = "getFps", at = @At("HEAD"), cancellable = true)
    private void phaze$fakeFps(CallbackInfoReturnable<Integer> cir) {
        if (!PhazeRuntime.enabled("fake_fps")) return;
        int min = (int)Math.round(PhazeRuntime.number("fake_fps", "Min FPS"));
        int max = (int)Math.round(PhazeRuntime.number("fake_fps", "Max FPS"));
        if (max < min) { int swap = min; min = max; max = swap; }
        cir.setReturnValue(min + Math.floorMod((int)(System.nanoTime() / 250_000_000L), Math.max(1, max - min + 1)));
    }

    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void phaze$fastExperience(CallbackInfo ci) {
        Minecraft minecraft = (Minecraft)(Object)this;
        if (!PhazeRuntime.enabled("fast_exp") || minecraft.player == null) return;
        if (!minecraft.player.getMainHandItem().is(Items.EXPERIENCE_BOTTLE)
                && !minecraft.player.getOffhandItem().is(Items.EXPERIENCE_BOTTLE)) return;
        long now = System.currentTimeMillis();
        long delay = Math.max(50L, Math.round(PhazeRuntime.number("fast_exp", "Delay")));
        if (now - phaze$lastExperienceThrow < delay) return;
        phaze$lastExperienceThrow = now;
        rightClickDelay = 0;
    }

}
