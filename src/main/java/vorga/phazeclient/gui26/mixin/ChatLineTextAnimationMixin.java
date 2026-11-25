package vorga.phazeclient.gui26.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import vorga.phazeclient.gui26.ClientModuleHooks;

/** Applies the same newest-line transform to text and tags. */
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$1")
abstract class ChatLineTextAnimationMixin {
    @Shadow @Final private ChatComponent.ChatGraphicsAccess val$graphics;

    @WrapOperation(method = "accept", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;handleMessage(IFLnet/minecraft/util/FormattedCharSequence;)Z"))
    private boolean phaze$moveNewestText(ChatComponent.ChatGraphicsAccess graphics, int y, float opacity,
                                         FormattedCharSequence text, Operation<Boolean> original,
                                         GuiMessage.Line line, int lineIndex, float alpha) {
        if (!ClientModuleHooks.animateChatLine(line)) return original.call(graphics, y, opacity, text);
        float dx = ClientModuleHooks.chatOffsetX();
        float dy = ClientModuleHooks.chatOffsetY();
        val$graphics.updatePose(matrix -> matrix.translate(dx, dy));
        try {
            return original.call(graphics, y, opacity, text);
        } finally {
            val$graphics.updatePose(matrix -> matrix.translate(-dx, -dy));
        }
    }
}
