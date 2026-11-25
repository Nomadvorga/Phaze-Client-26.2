package vorga.phazeclient.gui26.mixin;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemCooldowns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.CooldownTracker;

@Mixin(ItemCooldowns.class)
abstract class ItemCooldownMixin {
    @Inject(method = "addCooldown(Lnet/minecraft/resources/Identifier;I)V", at = @At("HEAD"))
    private void phaze$rememberDuration(Identifier group, int ticks, CallbackInfo ci) {
        CooldownTracker.started((ItemCooldowns)(Object)this, group, ticks);
    }

    @Inject(method = "onCooldownEnded", at = @At("HEAD"))
    private void phaze$forgetDuration(Identifier group, CallbackInfo ci) {
        CooldownTracker.ended((ItemCooldowns)(Object)this, group);
    }
}
