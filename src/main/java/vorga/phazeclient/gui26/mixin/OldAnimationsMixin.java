package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.PhazeRuntime;

public final class OldAnimationsMixin {
    private OldAnimationsMixin() { }
    @Mixin(Camera.class)
    public static abstract class Sneak {
        @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getEyeHeight()F"))
        private float phaze$classicSneak(Entity entity) {
            return PhazeRuntime.enabled("oldanimations") && PhazeRuntime.bool("oldanimations","1.7 Sneak")
                    && entity.isCrouching() ? 1.54F : entity.getEyeHeight();
        }
    }
    @Mixin(LivingEntity.class)
    public static abstract class Swing {
        @Inject(method = "getCurrentSwingDuration", at = @At("RETURN"), cancellable = true)
        private void phaze$swingSpeed(CallbackInfoReturnable<Integer> cir) {
            if ((Object)this != Minecraft.getInstance().player || !PhazeRuntime.enabled("oldanimations")) return;
            float speed=(float)Math.clamp(PhazeRuntime.number("oldanimations","Swing Speed"),.5,2);
            if (Math.abs(speed-1) > .02F) cir.setReturnValue(Math.max(1,Math.round(cir.getReturnValue()/speed)));
        }
    }
}
