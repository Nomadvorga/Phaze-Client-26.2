package vorga.phazeclient.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.implement.features.modules.hud.ComboCounterHud;

@Mixin(LivingEntity.class)
public class LivingEntityMixin {

    // onDamaged is called on the client too when the entity is damaged (status packet path).
    @Inject(method = "handleDamageEvent", at = @At("HEAD"))
    private void phaze$onDamaged(DamageSource source, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        // 1.21.11: Entity.getWorld() -> getEntityWorld(), and
        // World.isClient is a private field now - use isClient().
        if (!self.level().isClientSide()) return;
        if (!(self instanceof Player)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.equals(self)) return;
        ComboCounterHud.getInstance().onHitByEnemy();
    }
}
