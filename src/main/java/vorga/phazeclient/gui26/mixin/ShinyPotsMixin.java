package vorga.phazeclient.gui26.mixin;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ThrowablePotionItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.PhazeRuntime;

@Mixin(ItemStack.class)
abstract class ShinyPotsMixin {
    @Inject(method = "hasFoil", at = @At("RETURN"), cancellable = true)
    private void phaze$potionFoil(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() || !PhazeRuntime.enabled("shiny_pots")) return;
        ItemStack stack = (ItemStack)(Object)this;
        if (stack.isEmpty()) return;
        boolean shiny = PhazeRuntime.bool("shiny_pots", "All Potions")
                && (stack.getItem() instanceof PotionItem || stack.getItem() instanceof ThrowablePotionItem
                || stack.has(DataComponents.POTION_CONTENTS));
        shiny |= PhazeRuntime.bool("shiny_pots", "XP Bottles") && stack.is(Items.EXPERIENCE_BOTTLE);
        shiny |= PhazeRuntime.bool("shiny_pots", "Ominous Bottles")
                && (stack.is(Items.OMINOUS_BOTTLE) || stack.has(DataComponents.OMINOUS_BOTTLE_AMPLIFIER));
        if (shiny) cir.setReturnValue(true);
    }
}
