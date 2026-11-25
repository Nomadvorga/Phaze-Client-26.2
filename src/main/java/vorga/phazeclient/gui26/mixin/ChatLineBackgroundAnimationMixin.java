package vorga.phazeclient.gui26.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vorga.phazeclient.gui26.ClientModuleHooks;

/** Moves only the newest line's vanilla background, together with its text. */
@Mixin(ChatComponent.class)
abstract class ChatLineBackgroundAnimationMixin {
    @WrapOperation(method = "lambda$extractRenderState$1", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;fill(IIIII)V"))
    private static void phaze$moveNewestBackground(
            ChatComponent.ChatGraphicsAccess graphics, int x1, int y1, int x2, int y2, int color,
            Operation<Void> original, int chatBottom, int entryHeight,
            ChatComponent.ChatGraphicsAccess ignored, int width, float opacity,
            GuiMessage.Line line, int lineIndex, float alpha) {
        if (!ClientModuleHooks.animateChatLine(line)) {
            original.call(graphics, x1, y1, x2, y2, color);
            return;
        }
        float dx = ClientModuleHooks.chatOffsetX();
        float dy = ClientModuleHooks.chatOffsetY();
        graphics.updatePose(matrix -> matrix.translate(dx, dy));
        try {
            original.call(graphics, x1, y1, x2, y2, color);
        } finally {
            graphics.updatePose(matrix -> matrix.translate(-dx, -dy));
        }
    }
}
