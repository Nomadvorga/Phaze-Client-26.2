package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.PhazeRuntime;

@Mixin(LocalPlayer.class)
abstract class LocalPlayerModulesMixin {
    @Inject(method = "drop", at = @At("HEAD"), cancellable = true)
    private void phaze$protectLockedHotbar(boolean entireStack, CallbackInfoReturnable<Boolean> cir) {
        LocalPlayer player = (LocalPlayer)(Object)this;
        int slot = player.getInventory().getSelectedSlot();
        if (PhazeRuntime.enabled("lockslot")
                && PhazeRuntime.multiContains("lockslot", "Locked Slots", "Slot " + (slot + 1))) {
            cir.setReturnValue(false);
        }
    }
}
