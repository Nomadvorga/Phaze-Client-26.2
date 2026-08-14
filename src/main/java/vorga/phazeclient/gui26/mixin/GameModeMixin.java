package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.ClientModuleHooks;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.UtilityModuleRuntime;
import vorga.phazeclient.gui26.GameplayAutomationRuntime;

@Mixin(MultiPlayerGameMode.class)
abstract class GameModeMixin {
    @Inject(method = "useItem", at = @At("HEAD"))
    private void phaze$trapTimer(Player player, InteractionHand hand,
                                 org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<net.minecraft.world.InteractionResult> cir) {
        UtilityModuleRuntime.onUseItem(player, hand);
    }

    @Inject(method = "attack", at = @At("HEAD"))
    private void phaze$recordAttack(Player attacker, Entity target, CallbackInfo ci) {
        ClientModuleHooks.onAttack(target);
        if (target instanceof Player && target != attacker) GameplayAutomationRuntime.triggerShiftTap();
    }

    @Inject(method = "handleContainerInput", at = @At("HEAD"), cancellable = true)
    private void phaze$protectLockedContainerSlot(int containerId, int slotId, int button,
                                                   ContainerInput input, Player player, CallbackInfo ci) {
        if (!PhazeRuntime.enabled("lockslot") || input != ContainerInput.THROW) return;
        if (slotId >= 36 && slotId <= 44 && lockedHotbar(slotId - 36)) ci.cancel();
        else if (slotId == 45 && PhazeRuntime.multiContains("lockslot", "Locked Slots", "Offhand")) ci.cancel();
    }

    private static boolean lockedHotbar(int slot) {
        return PhazeRuntime.multiContains("lockslot", "Locked Slots", "Slot " + (slot + 1));
    }
}
