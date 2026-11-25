package vorga.phazeclient.gui26.mixin;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.UtilityModuleRuntime;
import vorga.phazeclient.gui26.CombatFeedbackRuntime;

@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerModulesMixin {
    @Inject(method = "handleEntityEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
            shift = At.Shift.AFTER))
    private void phaze$totemTracker(ClientboundEntityEventPacket packet, CallbackInfo ci) {
        if (packet.getEventId() != 35 && packet.getEventId() != 3) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;
        Entity entity = packet.getEntity(minecraft.level);
        if (packet.getEventId() == 3) {
            CombatFeedbackRuntime.onDeathEvent(entity);
            return;
        }
        if (entity instanceof net.minecraft.world.entity.LivingEntity living) {
            UtilityModuleRuntime.recordTotemUse(living);
        }
    }

    @Inject(method = "handleTakeItemEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
            shift = At.Shift.AFTER))
    private void phaze$itemPickupLogger(ClientboundTakeItemEntityPacket packet, CallbackInfo ci) {
        if (!PhazeRuntime.enabled("item_pickup_logger")) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || packet.getPlayerId() != minecraft.player.getId()) return;
        Entity entity = minecraft.level.getEntity(packet.getItemId());
        if (!(entity instanceof ItemEntity itemEntity)) return;
        ItemStack stack = itemEntity.getItem();
        if (stack.isEmpty() || (PhazeRuntime.bool("item_pickup_logger", "Only Rare")
                && stack.getRarity() == Rarity.COMMON)) return;
        Component message = Component.literal("[Pickup] ").withStyle(ChatFormatting.GOLD)
                .append(stack.getHoverName()).append(Component.literal(" x" + packet.getAmount())
                        .withStyle(ChatFormatting.GRAY));
        minecraft.gui.hud.getChat().addClientSystemMessage(message);
    }
}
