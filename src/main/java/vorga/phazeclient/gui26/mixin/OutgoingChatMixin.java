package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vorga.phazeclient.gui26.ClientModuleHooks;
import vorga.phazeclient.gui26.TextModuleRuntime;

@Mixin(ClientPacketListener.class)
abstract class OutgoingChatMixin {
    @ModifyVariable(method = "sendChat", at = @At("HEAD"), argsOnly = true)
    private String phaze$antiCaps(String message) {
        String outgoing = ClientModuleHooks.outgoingChat(message);
        TextModuleRuntime.markOutgoing(outgoing);
        return outgoing;
    }
}
